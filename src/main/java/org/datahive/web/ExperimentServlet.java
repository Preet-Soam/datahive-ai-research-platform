package org.datahive.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.datahive.dao.DatasetDao;
import org.datahive.dao.ExperimentDao;
import org.datahive.dao.ProjectDao;
import org.datahive.config.AppStorage;
import org.datahive.model.ColumnProfile;
import org.datahive.model.Dataset;
import org.datahive.model.Project;
import org.datahive.model.Role;
import org.datahive.model.TrainingExperiment;
import org.datahive.model.User;
import org.datahive.service.TrainingService;
import org.datahive.service.ActivityLogger;
import org.datahive.service.CsvProfiler;
import org.datahive.service.ModelTrainer;
import org.datahive.service.LocalGpuLogisticTrainer;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

@WebServlet(name = "ExperimentServlet", urlPatterns = "/experiments")
public final class ExperimentServlet extends HttpServlet {
    private final DatasetDao datasetDao = new DatasetDao();
    private final ProjectDao projectDao = new ProjectDao();
    private final ExperimentDao experimentDao = new ExperimentDao();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        User user = (User) request.getAttribute("currentUser");
        if (user.getRole() == Role.ADMIN) {
            response.sendRedirect(request.getContextPath() + "/admin?tab=activity");
            return;
        }
        try {
            if ("report".equals(request.getParameter("download"))) {
                TrainingExperiment report = experimentDao.findVisible(positiveId(request.getParameter("view")), user);
                if (report == null) { response.sendError(HttpServletResponse.SC_NOT_FOUND, "Experiment not found"); return; }
                if (!"COMPLETED".equals(report.getStatus())) {
                    response.sendError(HttpServletResponse.SC_CONFLICT, "Only completed experiments have a report");
                    return;
                }
                writeReport(report, response);
                return;
            }
            if ("manifest".equals(request.getParameter("download"))) {
                TrainingExperiment manifest = experimentDao.findVisible(positiveId(request.getParameter("view")), user);
                if (manifest == null) { response.sendError(HttpServletResponse.SC_NOT_FOUND, "Experiment not found"); return; }
                if (!"COMPLETED".equals(manifest.getStatus())) {
                    response.sendError(HttpServletResponse.SC_CONFLICT, "Only completed experiments have a reproducibility manifest");
                    return;
                }
                writeManifest(manifest, response);
                return;
            }
            HttpSession session = request.getSession(false);
            if (session != null) {
                Object preflightError = session.getAttribute("trainingPreflightError");
                if (preflightError != null) {
                    request.setAttribute("trainingPreflightError", preflightError);
                    session.removeAttribute("trainingPreflightError");
                }
            }
            request.setAttribute("datasets", datasetDao.findVisibleTo(user));
            request.setAttribute("localGpuStatus", new LocalGpuLogisticTrainer().status());
            List<TrainingExperiment> experiments = experimentDao.listVisible(user);
            request.setAttribute("experiments", experiments);
            request.setAttribute("activePage", "experiments");
            request.setAttribute("initials", initials(user.getFullName()));
            if ("selected".equals(request.getParameter("compare"))) {
                String[] requestedIds = request.getParameterValues("compareId");
                Set<Long> selectedIds = new LinkedHashSet<>();
                boolean invalidId = false;
                if (requestedIds != null) for (String requestedId : requestedIds) {
                    try { selectedIds.add(positiveId(requestedId)); }
                    catch (NumberFormatException exception) { invalidId = true; }
                }
                List<TrainingExperiment> selectedRuns = experiments.stream()
                        .filter(run -> selectedIds.contains(run.getId()))
                        .filter(run -> "COMPLETED".equals(run.getStatus())).toList();
                if (invalidId || selectedIds.size() < 2 || selectedIds.size() > 4 || selectedRuns.size() != selectedIds.size()) {
                    request.setAttribute("comparisonError", "Choose two to four completed runs. Each run needs saved evaluation metrics.");
                } else {
                    request.setAttribute("comparisonExperiments", selectedRuns);
                }
            }
            String view = request.getParameter("view");
            if (view != null && !view.isBlank()) {
                TrainingExperiment selected = experimentDao.findVisible(positiveId(view), user);
                if (selected == null) { response.sendError(HttpServletResponse.SC_NOT_FOUND, "Experiment not found"); return; }
                request.setAttribute("selectedExperiment", selected);
            }
            request.getRequestDispatcher("/WEB-INF/views/experiments.jsp").forward(request, response);
        } catch (NumberFormatException exception) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid experiment identifier");
        } catch (SQLException exception) {
            throw new ServletException("Could not load experiments", exception);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        User user = (User) request.getAttribute("currentUser");
        if (user.getRole() == Role.ADMIN) {
            response.sendRedirect(request.getContextPath() + "/admin?tab=activity");
            return;
        }
        if (!validCsrf(request)) { response.sendError(HttpServletResponse.SC_BAD_REQUEST, "The request could not be verified"); return; }
        try {
            String action = clean(request.getParameter("action"));
            if ("delete".equals(action)) {
                long experimentId = positiveId(request.getParameter("experimentId"));
                if (!experimentDao.deleteFinished(experimentId, user)) {
                    response.sendError(HttpServletResponse.SC_CONFLICT,
                            "Only finished experiments you own can be deleted. Active runs must finish first.");
                    return;
                }
                ActivityLogger.record(user, "EXPERIMENT_DELETED", "Experiment", experimentId,
                        "Deleted finished experiment #" + experimentId + " and its saved run history.");
                response.sendRedirect(request.getContextPath() + "/experiments?notice=deleted");
                return;
            }
            if (user.getRole() != org.datahive.model.Role.RESEARCHER) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN,
                        "Only researchers can submit training runs. Administrators can review platform runs.");
                return;
            }
            String name = clean(request.getParameter("name"));
            String target = clean(request.getParameter("targetColumn"));
            String modelType = clean(request.getParameter("modelType"));
            String executionBackend = clean(request.getParameter("executionBackend"));
            boolean localGpuBackend = LocalGpuLogisticTrainer.BACKEND.equals(executionBackend);
            int epochs = Integer.parseInt(request.getParameter("epochs"));
            double learningRate = Double.parseDouble(request.getParameter("learningRate"));
            Dataset dataset = datasetDao.findVisibleById(positiveId(request.getParameter("datasetId")), user).orElse(null);
            if (dataset == null || name.length() < 3 || name.length() > 160 || target.isBlank() || target.length() > 190 ||
                    (!ModelTrainer.LOGISTIC.equals(modelType) && !ModelTrainer.DECISION_TREE.equals(modelType)) ||
                    (!"LOCAL_CPU".equals(executionBackend) && !localGpuBackend) ||
                    (epochs != 60 && epochs != 120 && epochs != 180) ||
                    !Double.isFinite(learningRate) || (learningRate != 0.05 && learningRate != 0.12 && learningRate != 0.2)) {
                response.sendRedirect(request.getContextPath() + "/experiments?error=validation"); return;
            }
            if (localGpuBackend && !ModelTrainer.LOGISTIC.equals(modelType)) {
                response.sendRedirect(request.getContextPath() + "/experiments?error=gpuModel"); return;
            }
            if (localGpuBackend) {
                LocalGpuLogisticTrainer.Status status = new LocalGpuLogisticTrainer().status();
                if (!status.available()) {
                    request.getSession(true).setAttribute("trainingPreflightError", status.message());
                    response.sendRedirect(request.getContextPath() + "/experiments?error=localGpuUnavailable");
                    return;
                }
            }
            Project project = projectDao.findVisibleById(dataset.getProjectId(), user).orElse(null);
            if (project == null || !"ACTIVE".equals(project.getStatus())) {
                response.sendRedirect(request.getContextPath() + "/experiments?error=project"); return;
            }
            boolean targetExists = dataset.getColumns().stream().anyMatch(column -> column.getName().equals(target));
            List<String> availableFeatures = dataset.getColumns().stream()
                    .filter(column -> !column.getName().equals(target))
                    .filter(ExperimentServlet::isNumeric)
                    .map(ColumnProfile::getName).toList();
            String[] submittedFeatures = request.getParameterValues("featureColumns");
            List<String> features = submittedFeatures == null ? availableFeatures :
                    Arrays.stream(submittedFeatures).map(ExperimentServlet::clean).filter(value -> !value.isBlank()).distinct().toList();
            if (features.stream().anyMatch(feature -> !availableFeatures.contains(feature))) {
                response.sendRedirect(request.getContextPath() + "/experiments?error=features"); return;
            }
            if (!targetExists || features.isEmpty()) {
                response.sendRedirect(request.getContextPath() + "/experiments?error=features"); return;
            }
            Path uploadRoot = AppStorage.uploadDirectory();
            Path datasetFile = uploadRoot.resolve(dataset.getStoredFilename()).normalize();
            if (!datasetFile.startsWith(uploadRoot)) {
                throw new IOException("The saved dataset path is invalid");
            }
            try {
                CsvProfiler.Table table = new CsvProfiler().readTable(datasetFile);
                new ModelTrainer().validate(modelType, table, target, features);
            } catch (IOException exception) {
                request.getSession(true).setAttribute("trainingPreflightError", exception.getMessage());
                response.sendRedirect(request.getContextPath() + "/experiments?error=trainingData");
                return;
            }
            ExperimentDao.TrainingTicket ticket = experimentDao.createAndQueue(project.getId(), dataset.getId(),
                    name, target, modelType, features, epochs, learningRate, user.getId(), executionBackend);
            TrainingService service = TrainingService.from(getServletContext());
            if (service == null) {
                experimentDao.fail(ticket.runId(), "The local training queue is unavailable.");
                throw new ServletException("Training service was not initialized");
            }
            try {
                service.enqueue(ticket.runId(), project.getId(), dataset.getId(), user.getId(), dataset,
                        modelType, target, features, epochs, learningRate, executionBackend);
            }
            catch (java.util.concurrent.RejectedExecutionException | IllegalArgumentException exception) {
                experimentDao.fail(ticket.runId(), "The training queue is full. Please try again shortly.");
                response.sendRedirect(request.getContextPath() + "/experiments?error=queue"); return;
            }
            ActivityLogger.record(user, "TRAINING_QUEUED", "Training run", ticket.runId(),
                    "Queued experiment '" + name + "' using dataset '" + dataset.getName() + "' from project '" + project.getTitle() +
                    "'. Execution: " + executionBackend + ". Target: " + target + "; numeric features: " + String.join(", ", features) +
                            "; epochs: " + epochs + "; learning rate: " + learningRate + ".");
            response.sendRedirect(request.getContextPath() + "/experiments?view=" + ticket.experimentId() + "&notice=queued" +
                    (localGpuBackend ? "&backend=localgpu" : ""));
        } catch (NumberFormatException exception) {
            response.sendRedirect(request.getContextPath() + "/experiments?error=validation");
        } catch (SQLException exception) {
            throw new ServletException("Could not start the experiment", exception);
        }
    }

    private static boolean isNumeric(ColumnProfile column) {
        return "INTEGER".equals(column.getInferredType()) || "DECIMAL".equals(column.getInferredType());
    }
    private static boolean validCsrf(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(AuthFilter.CSRF_SESSION_KEY);
        return expected != null && expected.equals(request.getParameter("csrfToken"));
    }
    private static long positiveId(String value) { long id = Long.parseLong(value); if (id < 1) throw new NumberFormatException(); return id; }
    private static String clean(String value) { return value == null ? "" : value.trim(); }
    private static void writeReport(TrainingExperiment report, HttpServletResponse response) throws IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv");
        response.setHeader("Content-Disposition", "attachment; filename=\"datahive-run-" + report.getRunId() + ".csv\"");
        StringBuilder csv = new StringBuilder("field,value\r\n");
        appendCsvRow(csv, "Run ID", Long.toString(report.getRunId()));
        appendCsvRow(csv, "Experiment", report.getName());
        appendCsvRow(csv, "Project", report.getProjectTitle());
        appendCsvRow(csv, "Dataset", report.getDatasetName());
        appendCsvRow(csv, "Model", report.getModelName());
        appendCsvRow(csv, "Target", report.getTargetColumn());
        appendCsvRow(csv, "Status", report.getStatus());
        appendCsvRow(csv, "Accuracy", Double.toString(report.getAccuracy()));
        appendCsvRow(csv, "Precision", Double.toString(report.getPrecision()));
        appendCsvRow(csv, "Recall", Double.toString(report.getRecall()));
        appendCsvRow(csv, "F1", Double.toString(report.getF1()));
        if (report.getEvaluation() != null) {
            appendCsvRow(csv, "Training rows", Integer.toString(report.getEvaluation().getTrainRows()));
            appendCsvRow(csv, "Held-out rows", Integer.toString(report.getEvaluation().getTestRows()));
            appendCsvRow(csv, "Majority-class baseline accuracy", Double.toString(report.getEvaluation().getBaselineAccuracy()));
            for (int index = 0; index < report.getEvaluation().getClasses().size(); index++) {
                var metric = report.getEvaluation().getClasses().get(index);
                appendCsvRow(csv, "Class " + metric.getLabel() + " support", Long.toString(metric.getSupport()));
                appendCsvRow(csv, "Class " + metric.getLabel() + " precision", Double.toString(metric.getPrecision()));
                appendCsvRow(csv, "Class " + metric.getLabel() + " recall", Double.toString(metric.getRecall()));
                appendCsvRow(csv, "Class " + metric.getLabel() + " F1", Double.toString(metric.getF1()));
                List<org.datahive.model.TrainingEvaluation.MatrixCell> cells = report.getEvaluation().getMatrixRows().get(index).getCells();
                for (int predicted = 0; predicted < cells.size(); predicted++) {
                    appendCsvRow(csv, "Actual " + metric.getLabel() + " predicted " + report.getEvaluation().getLabels().get(predicted),
                            Long.toString(cells.get(predicted).getCount()));
                }
            }
        }
        appendCsvRow(csv, "Created at", report.getCreatedAt());
        response.getWriter().write(csv.toString());
    }

    private static void writeManifest(TrainingExperiment run, HttpServletResponse response) throws IOException {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Content-Disposition", "attachment; filename=\"datahive-run-" + run.getRunId() + "-manifest.json\"");
        StringBuilder json = new StringBuilder(2048);
        json.append("{\n  \"manifestVersion\": 1,\n  \"platform\": \"DataHive\",\n  \"run\": {\n")
                .append("    \"id\": ").append(run.getRunId()).append(",\n")
                .append("    \"experiment\": ").append(jsonString(run.getName())).append(",\n")
                .append("    \"project\": ").append(jsonString(run.getProjectTitle())).append(",\n")
                .append("    \"dataset\": ").append(jsonString(run.getDatasetName())).append(",\n")
                .append("    \"model\": ").append(jsonString(run.getModelName())).append(",\n")
                .append("    \"target\": ").append(jsonString(run.getTargetColumn())).append(",\n")
                .append("    \"status\": ").append(jsonString(run.getStatus())).append(",\n")
                .append("    \"createdAt\": ").append(jsonString(run.getCreatedAt())).append("\n  },\n")
                .append("  \"configuration\": {\n    \"epochs\": ").append(run.getEpochs()).append(",\n")
                .append("    \"learningRate\": ").append(finiteNumber(run.getLearningRate())).append(",\n")
                .append("    \"trainingParameters\": ").append(run.getParametersJson() == null ? "{}" : run.getParametersJson())
                .append("\n  },\n")
                .append("  \"metrics\": {\n    \"accuracy\": ").append(finiteNumber(run.getAccuracy())).append(",\n")
                .append("    \"precision\": ").append(finiteNumber(run.getPrecision())).append(",\n")
                .append("    \"recall\": ").append(finiteNumber(run.getRecall())).append(",\n")
                .append("    \"f1\": ").append(finiteNumber(run.getF1())).append("\n  },\n");
        var evaluation = run.getEvaluation();
        if (evaluation == null) {
            json.append("  \"evaluation\": null,\n");
        } else {
            json.append("  \"evaluation\": {\n    \"trainRows\": ").append(evaluation.getTrainRows())
                    .append(",\n    \"holdoutRows\": ").append(evaluation.getTestRows())
                    .append(",\n    \"baselineAccuracy\": ").append(finiteNumber(evaluation.getBaselineAccuracy()))
                    .append(",\n    \"classMetrics\": [");
            for (int i = 0; i < evaluation.getClasses().size(); i++) {
                var metric = evaluation.getClasses().get(i);
                if (i > 0) json.append(',');
                json.append("\n      {\"label\": ").append(jsonString(metric.getLabel()))
                        .append(", \"support\": ").append(metric.getSupport())
                        .append(", \"precision\": ").append(finiteNumber(metric.getPrecision()))
                        .append(", \"recall\": ").append(finiteNumber(metric.getRecall()))
                        .append(", \"f1\": ").append(finiteNumber(metric.getF1())).append('}');
            }
            json.append("\n    ],\n    \"confusionMatrix\": [");
            for (int i = 0; i < evaluation.getMatrixRows().size(); i++) {
                var row = evaluation.getMatrixRows().get(i);
                if (i > 0) json.append(',');
                json.append("\n      {\"actual\": ").append(jsonString(row.getActualLabel())).append(", \"predictedCounts\": [");
                for (int j = 0; j < row.getCells().size(); j++) {
                    if (j > 0) json.append(", ");
                    json.append(row.getCells().get(j).getCount());
                }
                json.append("]}");
            }
            json.append("\n    ]\n  },\n");
        }
        json.append("  \"runLog\": [");
        for (int i = 0; i < run.getLogs().size(); i++) {
            var entry = run.getLogs().get(i);
            if (i > 0) json.append(',');
            json.append("\n    {\"at\": ").append(jsonString(entry.getCreatedAt()))
                    .append(", \"level\": ").append(jsonString(entry.getLevel()))
                    .append(", \"message\": ").append(jsonString(entry.getMessage())).append('}');
        }
        json.append("\n  ]\n}\n");
        response.getWriter().write(json.toString());
    }

    private static String finiteNumber(double value) {
        return Double.isFinite(value) ? Double.toString(value) : "null";
    }

    private static String jsonString(String value) {
        if (value == null) return "null";
        StringBuilder escaped = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (character < 0x20) escaped.append(String.format(Locale.ROOT, "\\u%04x", (int) character));
                    else escaped.append(character);
                }
            }
        }
        return escaped.append('"').toString();
    }
    private static void appendCsvRow(StringBuilder csv, String key, String value) {
        csv.append(csvCell(key)).append(',').append(csvCell(value)).append("\r\n");
    }
    private static String csvCell(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
    private static String initials(String name) {
        if (name == null || name.isBlank()) return "DH";
        String[] parts = name.trim().split("\\s+");
        return (parts[0].substring(0, 1) + (parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : ""))
                .toUpperCase(Locale.ROOT);
    }
}
