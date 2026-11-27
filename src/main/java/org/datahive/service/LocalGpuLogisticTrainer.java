package org.datahive.service;

import org.datahive.model.TrainingEvaluation;
import org.jocl.CL;
import org.jocl.CLException;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_device_id;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_platform_id;
import org.jocl.cl_program;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.jocl.CL.*;

/** Local OpenCL implementation of binary logistic regression for available GPU devices. */
public final class LocalGpuLogisticTrainer {
    public static final String BACKEND = "LOCAL_GPU";

    private static final String KERNEL_SOURCE = """
            __kernel void calculate_errors(__global const float *features,
                                           __global const float *labels,
                                           __global const float *parameters,
                                           __global float *errors,
                                           const int rows,
                                           const int columns) {
                const int row = get_global_id(0);
                if (row >= rows) return;
                float score = parameters[columns];
                for (int column = 0; column < columns; column++) {
                    score += features[row * columns + column] * parameters[column];
                }
                const float bounded = clamp(score, -40.0f, 40.0f);
                const float probability = 1.0f / (1.0f + exp(-bounded));
                errors[row] = probability - labels[row];
            }

            __kernel void update_parameters(__global const float *features,
                                            __global const float *errors,
                                            __global float *parameters,
                                            const int rows,
                                            const int columns,
                                            const float learning_rate) {
                const int parameter = get_global_id(0);
                if (parameter > columns) return;
                float gradient = 0.0f;
                for (int row = 0; row < rows; row++) {
                    const float input = parameter == columns
                            ? 1.0f
                            : features[row * columns + parameter];
                    gradient += errors[row] * input;
                }
                gradient /= (float) rows;
                if (parameter == columns) {
                    parameters[parameter] -= learning_rate * gradient;
                } else {
                    parameters[parameter] -= learning_rate * (gradient + 0.001f * parameters[parameter]);
                }
            }
            """;

    /** Returns the first detected OpenCL GPU, preferring the order supplied by the driver. */
    public Status status() {
        try {
            Device device = firstDevice();
            return device == null
                    ? new Status(false, "", "No OpenCL GPU was found. Install a GPU vendor driver with OpenCL support.")
                    : new Status(true, device.name(), "Local OpenCL GPU is ready.", device.memoryBytes());
        } catch (LinkageError | RuntimeException exception) {
            return new Status(false, "", "OpenCL is unavailable on this server. Install a compatible GPU driver to enable local GPU training.");
        }
    }

    public BinaryLogisticTrainer.Result train(CsvProfiler.Table table, String targetName,
                                              List<String> featureNames, int seed, int epochs,
                                              double learningRate,
                                              BinaryLogisticTrainer.ProgressListener progress)
            throws IOException {
        if (epochs < 20 || epochs > 500 || !Double.isFinite(learningRate)
                || learningRate < 0.005 || learningRate > 0.5) {
            throw new IOException("Training parameters are outside the supported range");
        }
        new BinaryLogisticTrainer().validate(table, targetName, featureNames);
        PreparedData data = prepare(table, targetName, featureNames, seed);
        Device device = firstDevice();
        if (device == null) throw new IOException("No local OpenCL GPU is available for this run");

        float[] trainingFeatures = flatten(data.features, data.trainRows);
        float[] trainingLabels = labels(data.outcomes, data.trainRows);
        float[] parameters = new float[data.features[0].length + 1];
        trainOnDevice(device, trainingFeatures, trainingLabels, parameters,
                data.trainRows.length, data.features[0].length, epochs, (float) learningRate,
                progress);

        long[][] confusion = new long[2][2];
        List<TrainingEvaluation.TestPrediction> testCases = new ArrayList<>();
        int caseNumber = 1;
        for (int index : data.testRows) {
            double score = parameters[parameters.length - 1];
            for (int column = 0; column < data.features[index].length; column++) {
                score += parameters[column] * data.features[index][column];
            }
            double probability = sigmoid(score);
            int predicted = probability >= 0.5 ? 1 : 0;
            confusion[data.outcomes[index]][predicted]++;
            if (testCases.size() < 100) testCases.add(new TrainingEvaluation.TestPrediction(caseNumber,
                    data.labels.get(data.outcomes[index]), data.labels.get(predicted), Math.max(probability, 1 - probability)));
            caseNumber++;
        }
        int[] trainingClassCounts = new int[data.labels.size()];
        for (int index : data.trainRows) trainingClassCounts[data.outcomes[index]]++;
        TrainingEvaluation evaluation = TrainingEvaluation.from(data.labels, confusion,
                trainingClassCounts, data.trainRows.length, data.testRows.length, testCases);
        progress.onProgress(95, "Evaluated " + data.testRows.length + " held-out rows on " + device.name() + ".");
        return new BinaryLogisticTrainer.Result(evaluation.getAccuracy(), evaluation.getMacroPrecision(),
                evaluation.getMacroRecall(), evaluation.getMacroF1(), data.trainRows.length,
                data.testRows.length, data.labels.get(1), featureNames, evaluation);
    }

    private static void trainOnDevice(Device device, float[] features, float[] labels, float[] parameters,
                                      int rows, int columns, int epochs, float learningRate,
                                      BinaryLogisticTrainer.ProgressListener progress) throws IOException {
        cl_context context = null;
        cl_command_queue queue = null;
        cl_program program = null;
        cl_kernel errorKernel = null;
        cl_kernel updateKernel = null;
        cl_mem featureBuffer = null;
        cl_mem labelBuffer = null;
        cl_mem parameterBuffer = null;
        cl_mem errorBuffer = null;
        try {
            context = clCreateContext(null, 1, new cl_device_id[]{device.device}, null, null, null);
            queue = clCreateCommandQueue(context, device.device, 0, null);
            program = clCreateProgramWithSource(context, 1, new String[]{KERNEL_SOURCE}, null, null);
            int buildCode = clBuildProgram(program, 0, null, "-cl-std=CL1.2", null, null);
            if (buildCode != CL_SUCCESS) {
                throw new IOException("OpenCL could not compile the local training kernels: " + buildLog(program, device.device));
            }
            errorKernel = clCreateKernel(program, "calculate_errors", null);
            updateKernel = clCreateKernel(program, "update_parameters", null);
            featureBuffer = clCreateBuffer(context, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                    (long) features.length * Sizeof.cl_float, Pointer.to(features), null);
            labelBuffer = clCreateBuffer(context, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                    (long) labels.length * Sizeof.cl_float, Pointer.to(labels), null);
            parameterBuffer = clCreateBuffer(context, CL_MEM_READ_WRITE | CL_MEM_COPY_HOST_PTR,
                    (long) parameters.length * Sizeof.cl_float, Pointer.to(parameters), null);
            errorBuffer = clCreateBuffer(context, CL_MEM_READ_WRITE,
                    (long) rows * Sizeof.cl_float, null, null);

            clSetKernelArg(errorKernel, 0, Sizeof.cl_mem, Pointer.to(featureBuffer));
            clSetKernelArg(errorKernel, 1, Sizeof.cl_mem, Pointer.to(labelBuffer));
            clSetKernelArg(errorKernel, 2, Sizeof.cl_mem, Pointer.to(parameterBuffer));
            clSetKernelArg(errorKernel, 3, Sizeof.cl_mem, Pointer.to(errorBuffer));
            clSetKernelArg(errorKernel, 4, Sizeof.cl_int, Pointer.to(new int[]{rows}));
            clSetKernelArg(errorKernel, 5, Sizeof.cl_int, Pointer.to(new int[]{columns}));

            clSetKernelArg(updateKernel, 0, Sizeof.cl_mem, Pointer.to(featureBuffer));
            clSetKernelArg(updateKernel, 1, Sizeof.cl_mem, Pointer.to(errorBuffer));
            clSetKernelArg(updateKernel, 2, Sizeof.cl_mem, Pointer.to(parameterBuffer));
            clSetKernelArg(updateKernel, 3, Sizeof.cl_int, Pointer.to(new int[]{rows}));
            clSetKernelArg(updateKernel, 4, Sizeof.cl_int, Pointer.to(new int[]{columns}));
            clSetKernelArg(updateKernel, 5, Sizeof.cl_float, Pointer.to(new float[]{learningRate}));

            long[] errorWorkItems = {rows};
            long[] parameterWorkItems = {columns + 1L};
            int updateInterval = Math.max(1, epochs / 30);
            for (int epoch = 0; epoch < epochs; epoch++) {
                clEnqueueNDRangeKernel(queue, errorKernel, 1, null, errorWorkItems, null, 0, null, null);
                clEnqueueNDRangeKernel(queue, updateKernel, 1, null, parameterWorkItems, null, 0, null, null);
                if (epoch % updateInterval == 0 || epoch == epochs - 1) {
                    clFinish(queue);
                    progress.onProgress((epoch + 1) * 80 / epochs,
                            "OpenCL GPU epoch " + (epoch + 1) + " of " + epochs + " on " + rows + " rows.");
                }
            }
            clEnqueueReadBuffer(queue, parameterBuffer, CL_TRUE, 0,
                    (long) parameters.length * Sizeof.cl_float, Pointer.to(parameters), 0, null, null);
        } catch (CLException | LinkageError exception) {
            throw new IOException("Local OpenCL GPU training failed: " + exception.getMessage(), exception);
        } finally {
            if (errorBuffer != null) clReleaseMemObject(errorBuffer);
            if (parameterBuffer != null) clReleaseMemObject(parameterBuffer);
            if (labelBuffer != null) clReleaseMemObject(labelBuffer);
            if (featureBuffer != null) clReleaseMemObject(featureBuffer);
            if (updateKernel != null) clReleaseKernel(updateKernel);
            if (errorKernel != null) clReleaseKernel(errorKernel);
            if (program != null) clReleaseProgram(program);
            if (queue != null) clReleaseCommandQueue(queue);
            if (context != null) clReleaseContext(context);
        }
    }

    private static String buildLog(cl_program program, cl_device_id device) {
        long[] bytes = new long[1];
        clGetProgramBuildInfo(program, device, CL_PROGRAM_BUILD_LOG, 0, null, bytes);
        if (bytes[0] <= 1 || bytes[0] > Integer.MAX_VALUE) return "OpenCL build failed";
        byte[] log = new byte[(int) bytes[0]];
        clGetProgramBuildInfo(program, device, CL_PROGRAM_BUILD_LOG, bytes[0], Pointer.to(log), null);
        return new String(log, StandardCharsets.UTF_8).trim();
    }

    private static Device firstDevice() {
        CL.setExceptionsEnabled(true);
        int[] platformCount = new int[1];
        clGetPlatformIDs(0, null, platformCount);
        if (platformCount[0] == 0) return null;
        cl_platform_id[] platforms = new cl_platform_id[platformCount[0]];
        clGetPlatformIDs(platforms.length, platforms, null);
        for (cl_platform_id platform : platforms) {
            int[] deviceCount = new int[1];
            try {
                clGetDeviceIDs(platform, CL_DEVICE_TYPE_GPU, 0, null, deviceCount);
            } catch (CLException ignored) {
                continue;
            }
            if (deviceCount[0] == 0) continue;
            cl_device_id[] devices = new cl_device_id[deviceCount[0]];
            clGetDeviceIDs(platform, CL_DEVICE_TYPE_GPU, devices.length, devices, null);
            for (cl_device_id device : devices) {
                long[] nameBytes = new long[1];
                clGetDeviceInfo(device, CL_DEVICE_NAME, 0, null, nameBytes);
                if (nameBytes[0] <= 1 || nameBytes[0] > Integer.MAX_VALUE) continue;
                byte[] name = new byte[(int) nameBytes[0]];
                clGetDeviceInfo(device, CL_DEVICE_NAME, nameBytes[0], Pointer.to(name), null);
                long[] memoryBytes = new long[1];
                try { clGetDeviceInfo(device, CL_DEVICE_GLOBAL_MEM_SIZE, Sizeof.cl_long, Pointer.to(memoryBytes), null); }
                catch (CLException ignored) { memoryBytes[0] = 0; }
                return new Device(platform, device, new String(name, StandardCharsets.UTF_8).trim(), memoryBytes[0]);
            }
        }
        return null;
    }

    private static PreparedData prepare(CsvProfiler.Table table, String targetName,
                                        List<String> featureNames, int seed) throws IOException {
        int targetIndex = table.headers().indexOf(targetName);
        List<Integer> featureIndexes = featureNames.stream().map(table.headers()::indexOf).toList();
        Set<String> labels = new HashSet<>();
        for (List<String> row : table.rows()) {
            String label = row.get(targetIndex).trim();
            if (!label.isEmpty()) labels.add(label);
        }
        List<String> orderedLabels = labels.stream().sorted(Comparator.naturalOrder()).toList();
        List<double[]> values = new ArrayList<>();
        List<Integer> outcomes = new ArrayList<>();
        for (List<String> row : table.rows()) {
            String label = row.get(targetIndex).trim();
            if (label.isEmpty()) continue;
            double[] features = new double[featureIndexes.size()];
            boolean valid = true;
            for (int j = 0; j < featureIndexes.size(); j++) {
                String raw = row.get(featureIndexes.get(j)).trim();
                if (raw.isEmpty()) features[j] = Double.NaN;
                else {
                    try { features[j] = Double.parseDouble(raw); }
                    catch (NumberFormatException exception) { throw new IOException("Feature '" + featureNames.get(j) + "' contains a non-numeric value"); }
                    if (!Double.isFinite(features[j])) valid = false;
                }
            }
            if (valid) {
                values.add(features);
                outcomes.add(orderedLabels.indexOf(label));
            }
        }

        List<Integer> train = new ArrayList<>();
        List<Integer> test = new ArrayList<>();
        Random random = new Random(seed);
        for (int label = 0; label < 2; label++) {
            List<Integer> classRows = new ArrayList<>();
            for (int i = 0; i < outcomes.size(); i++) if (outcomes.get(i) == label) classRows.add(i);
            java.util.Collections.shuffle(classRows, random);
            int heldOut = Math.max(1, (int) Math.round(classRows.size() * 0.2));
            if (heldOut >= classRows.size()) heldOut = classRows.size() - 1;
            test.addAll(classRows.subList(0, heldOut));
            train.addAll(classRows.subList(heldOut, classRows.size()));
        }
        java.util.Collections.shuffle(train, random);

        int dimensions = featureIndexes.size();
        double[] means = new double[dimensions];
        double[] scales = new double[dimensions];
        for (int index : train) for (int j = 0; j < dimensions; j++) {
            if (!Double.isNaN(values.get(index)[j])) means[j] += values.get(index)[j];
        }
        for (int j = 0; j < dimensions; j++) {
            long observed = 0;
            for (int index : train) if (!Double.isNaN(values.get(index)[j])) observed++;
            if (observed == 0) throw new IOException("A selected feature column contains no numeric values");
            means[j] /= observed;
        }
        for (int index : train) for (int j = 0; j < dimensions; j++) {
            double value = Double.isNaN(values.get(index)[j]) ? means[j] : values.get(index)[j];
            scales[j] += (value - means[j]) * (value - means[j]);
        }
        for (int j = 0; j < dimensions; j++) {
            scales[j] = Math.sqrt(scales[j] / train.size());
            if (scales[j] < 1e-9) scales[j] = 1;
        }
        double[][] normalized = new double[values.size()][dimensions];
        for (int i = 0; i < values.size(); i++) for (int j = 0; j < dimensions; j++) {
            double value = Double.isNaN(values.get(i)[j]) ? means[j] : values.get(i)[j];
            normalized[i][j] = (value - means[j]) / scales[j];
        }
        return new PreparedData(normalized, outcomes.stream().mapToInt(Integer::intValue).toArray(),
                train.stream().mapToInt(Integer::intValue).toArray(), test.stream().mapToInt(Integer::intValue).toArray(),
                orderedLabels);
    }

    private static float[] flatten(double[][] values, int[] indexes) {
        int columns = values[0].length;
        float[] flattened = new float[indexes.length * columns];
        for (int r = 0; r < indexes.length; r++) for (int c = 0; c < columns; c++) {
            flattened[r * columns + c] = (float) values[indexes[r]][c];
        }
        return flattened;
    }

    private static float[] labels(int[] values, int[] indexes) {
        float[] labels = new float[indexes.length];
        for (int i = 0; i < indexes.length; i++) labels[i] = values[indexes[i]];
        return labels;
    }

    private static double sigmoid(double value) {
        if (value >= 0) return 1 / (1 + Math.exp(-Math.min(value, 40)));
        double exp = Math.exp(Math.max(value, -40));
        return exp / (1 + exp);
    }

    public record Status(boolean available, String deviceName, String message, long memoryBytes) {
        public Status(boolean available, String deviceName, String message) { this(available, deviceName, message, 0); }
        public boolean isAvailable() { return available; }
        public String getDeviceName() { return deviceName; }
        public String getMessage() { return message; }
        public long getMemoryBytes() { return memoryBytes; }
    }

    private record Device(cl_platform_id platform, cl_device_id device, String name, long memoryBytes) { }
    private record PreparedData(double[][] features, int[] outcomes, int[] trainRows,
                               int[] testRows, List<String> labels) { }
}
