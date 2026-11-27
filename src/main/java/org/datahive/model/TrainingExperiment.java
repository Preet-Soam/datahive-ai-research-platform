package org.datahive.model;

import java.util.List;

public final class TrainingExperiment {
    private final long id;
    private final long runId;
    private final long projectId;
    private final String projectTitle;
    private final String datasetName;
    private final String name;
    private final String modelName;
    private final String targetColumn;
    private final int epochs;
    private final double learningRate;
    private final String parametersJson;
    private final String status;
    private final int progress;
    private final String createdBy;
    private final long createdById;
    private final double accuracy;
    private final double precision;
    private final double recall;
    private final double f1;
    private final String createdAt;
    private final TrainingEvaluation evaluation;
    private final List<RunLog> logs;

    public TrainingExperiment(long id, long runId, long projectId, String projectTitle, String datasetName,
                              String name, String modelName, String targetColumn, int epochs, double learningRate,
                              String parametersJson, String status, int progress,
                              String createdBy, long createdById, double accuracy, double precision, double recall, double f1,
                              String createdAt, TrainingEvaluation evaluation, List<RunLog> logs) {
        this.id = id; this.runId = runId; this.projectId = projectId; this.projectTitle = projectTitle;
        this.datasetName = datasetName; this.name = name; this.modelName = modelName;
        this.targetColumn = targetColumn; this.epochs = epochs; this.learningRate = learningRate;
        this.parametersJson = parametersJson;
        this.status = status; this.progress = progress;
        this.createdBy = createdBy; this.createdById = createdById; this.accuracy = accuracy; this.precision = precision;
        this.recall = recall; this.f1 = f1; this.createdAt = createdAt;
        this.evaluation = evaluation;
        this.logs = logs == null ? List.of() : List.copyOf(logs);
    }
    public long getId() { return id; }
    public long getRunId() { return runId; }
    public long getProjectId() { return projectId; }
    public String getProjectTitle() { return projectTitle; }
    public String getDatasetName() { return datasetName; }
    public String getName() { return name; }
    public String getModelName() { return modelName; }
    public String getTargetColumn() { return targetColumn; }
    public int getEpochs() { return epochs; }
    public double getLearningRate() { return learningRate; }
    public String getParametersJson() { return parametersJson; }
    public String getLearningRateLabel() { return new java.text.DecimalFormat("0.00").format(learningRate); }
    public String getStatus() { return status; }
    public String getStatusLabel() { return status == null ? "unknown" : status.toLowerCase(java.util.Locale.ROOT); }
    public int getProgress() { return progress; }
    public boolean isLive() { return "QUEUED".equals(status) || "RUNNING".equals(status); }
    public String getCreatedBy() { return createdBy; }
    public long getCreatedById() { return createdById; }
    public double getAccuracy() { return accuracy; }
    public double getPrecision() { return precision; }
    public double getRecall() { return recall; }
    public double getF1() { return f1; }
    public String getCreatedAt() { return createdAt; }
    public TrainingEvaluation getEvaluation() { return evaluation; }
    public List<RunLog> getLogs() { return logs; }
    public String getAccuracyPercent() { return metric(accuracy); }
    public String getPrecisionPercent() { return metric(precision); }
    public String getRecallPercent() { return metric(recall); }
    public String getF1Percent() { return metric(f1); }
    /** Exact learned coefficient count for logistic regression; trees are described by split structure instead. */
    public long getParameterCount() {
        if ("Decision tree classifier".equals(modelName)) {
            for (RunLog log : logs) {
                java.util.regex.Matcher saved = java.util.regex.Pattern.compile("Model footprint: (\\d+) parameters").matcher(log.getMessage());
                if (saved.find()) return Long.parseLong(saved.group(1));
            }
            return -1;
        }
        if (!"Binary logistic regression".equals(modelName) || parametersJson == null) return -1;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\\"features\\\"\\s*:\\s*\\[(.*?)\\]").matcher(parametersJson);
        if (!matcher.find()) return -1;
        java.util.regex.Matcher names = java.util.regex.Pattern.compile("\\\"(?:\\\\.|[^\\\"\\\\])*\\\"").matcher(matcher.group(1));
        long count = 1; // Intercept/bias coefficient.
        while (names.find()) count++;
        return count;
    }
    public String getParameterCountLabel() {
        long count = getParameterCount();
        if (count < 0) return "Not recorded for this saved run";
        String formatted = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(count);
        return "Decision tree classifier".equals(modelName) ? formatted + " structural parameters" : formatted + " learned coefficients";
    }
    public String getFeatureCountLabel() {
        if (parametersJson == null) return "Not recorded";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\\"features\\\"\\s*:\\s*\\[(.*?)\\]").matcher(parametersJson);
        if (!matcher.find()) return "Not recorded";
        java.util.regex.Matcher names = java.util.regex.Pattern.compile("\\\"(?:\\\\.|[^\"\\\\])*\\\"").matcher(matcher.group(1));
        int count = 0;
        while (names.find()) count++;
        return count + (count == 1 ? " selected feature" : " selected features");
    }
    public String getTrainingThroughputLabel() {
        for (RunLog log : logs) {
            java.util.regex.Matcher saved = java.util.regex.Pattern.compile("End-to-end training efficiency: ([0-9]+(?:\\.[0-9]+)?) rows/second").matcher(log.getMessage());
            if (saved.find()) return saved.group(1) + " rows / sec";
        }
        return "Not recorded for this saved run";
    }
    private static String metric(double value) {
        return Double.isNaN(value) ? "-" : new java.text.DecimalFormat("0.0%").format(value);
    }
}
