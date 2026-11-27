package org.datahive.dao;

import org.datahive.config.Database;
import org.datahive.model.Role;
import org.datahive.model.RunLog;
import org.datahive.model.TrainingExperiment;
import org.datahive.model.TrainingEvaluation;
import org.datahive.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class ExperimentDao {
    public void failInterruptedRuns() throws SQLException {
        List<Long> interrupted = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id FROM training_runs WHERE status IN ('QUEUED', 'RUNNING')");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) interrupted.add(result.getLong(1));
        }
        for (long runId : interrupted) fail(runId,
                "The web application restarted before this local run finished. Start a new run to continue.");
    }

    public TrainingTicket createAndQueue(long projectId, long datasetId, String name, String targetColumn,
                                         String modelType, List<String> features,
                                         int epochs, double learningRate, long userId,
                                         String executionBackend) throws SQLException {
        String sql = "INSERT INTO experiments (project_id, dataset_id, name, model_name, target_column, epochs, " +
                "learning_rate, parameters_json, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                long experimentId;
                try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, projectId);
                    statement.setLong(2, datasetId);
                    statement.setString(3, name);
                    statement.setString(4, org.datahive.service.ModelTrainer.displayName(modelType));
                    statement.setString(5, targetColumn);
                    statement.setInt(6, epochs);
                    statement.setDouble(7, learningRate);
                    statement.setString(8, parametersJson(modelType, features, epochs, learningRate, executionBackend));
                    statement.setLong(9, userId);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Experiment ID was not returned");
                        experimentId = keys.getLong(1);
                    }
                }
                long runId;
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO training_runs (experiment_id, random_seed) VALUES (?, 42)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, experimentId);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Training run ID was not returned");
                        runId = keys.getLong(1);
                    }
                }
                addLog(connection, runId, "INFO", "Queued " + safeLog(org.datahive.service.ModelTrainer.displayName(modelType))
                        + ". Target: '" + safeLog(targetColumn) +
                        "'; selected numeric features: " + safeLog(String.join(", ", features)) +
                        (org.datahive.service.ModelTrainer.DECISION_TREE.equals(modelType)
                                ? "; maximum depth: 6; split criterion: Gini impurity"
                                : "; epochs: " + epochs + "; learning rate: " + learningRate) +
                        "; split: stratified 80/20; seed: 42.");
                connection.commit();
                return new TrainingTicket(experimentId, runId);
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private static void addLog(long runId, String message) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            addLog(connection, runId, "INFO", message);
        }
    }

    public List<TrainingExperiment> listVisible(User user) throws SQLException {
        String sql = selectFrom(user.getRole() == Role.ADMIN) + visibleWhere(user.getRole() == Role.ADMIN) +
                groupBy() + " ORDER BY tr.created_at DESC";
        List<TrainingExperiment> experiments = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (user.getRole() != Role.ADMIN) statement.setLong(1, user.getId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) experiments.add(map(result, List.of()));
            }
        }
        return experiments;
    }

    public TrainingExperiment findVisible(long id, User user) throws SQLException {
        String sql = selectFrom(user.getRole() == Role.ADMIN) + visibleWhere(user.getRole() == Role.ADMIN) +
                (user.getRole() == Role.ADMIN ? " WHERE e.id = ? " : " AND e.id = ? ") + groupBy();
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (user.getRole() == Role.ADMIN) statement.setLong(1, id);
            else { statement.setLong(1, user.getId()); statement.setLong(2, id); }
            long runId;
            TrainingExperiment base;
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return null;
                runId = result.getLong("run_id");
                base = map(result, List.of());
            }
            return new TrainingExperiment(base.getId(), base.getRunId(), base.getProjectId(), base.getProjectTitle(),
                    base.getDatasetName(), base.getName(), base.getModelName(), base.getTargetColumn(),
                    base.getEpochs(), base.getLearningRate(), base.getParametersJson(),
                    base.getStatus(), base.getProgress(), base.getCreatedBy(), base.getCreatedById(), base.getAccuracy(),
                    base.getPrecision(), base.getRecall(), base.getF1(), base.getCreatedAt(),
                    loadEvaluation(connection, runId), loadLogs(connection, runId));
        }
    }

    /** Deletes a finished experiment and its saved run history for its researcher or a platform admin. */
    public boolean deleteFinished(long experimentId, User actor) throws SQLException {
        String ownerCondition = actor.getRole() == Role.ADMIN ? "" : " AND created_by = ?";
        String sql = "DELETE FROM experiments WHERE id = ?" + ownerCondition +
                " AND EXISTS (SELECT 1 FROM training_runs tr WHERE tr.experiment_id = experiments.id)" +
                " AND NOT EXISTS (SELECT 1 FROM training_runs tr WHERE tr.experiment_id = experiments.id " +
                "AND tr.status IN ('QUEUED', 'RUNNING'))";
        try (Connection connection = Database.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, experimentId);
            if (actor.getRole() != Role.ADMIN) statement.setLong(2, actor.getId());
            return statement.executeUpdate() == 1;
        }
    }

    public boolean startRun(long runId) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int changed;
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE training_runs SET status = 'RUNNING', started_at = CURRENT_TIMESTAMP " +
                                "WHERE id = ? AND status = 'QUEUED'")) {
                    statement.setLong(1, runId);
                    changed = statement.executeUpdate();
                }
                if (changed == 1) addLog(connection, runId, "INFO", "Training started. Preparing numeric features and holdout data.");
                connection.commit();
                return changed == 1;
            } catch (SQLException exception) {
                connection.rollback(); throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void updateProgress(long runId, int progress, String message) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE training_runs SET progress_percent = ? WHERE id = ? AND status = 'RUNNING'")) {
                    statement.setInt(1, Math.max(0, Math.min(99, progress)));
                    statement.setLong(2, runId);
                    statement.executeUpdate();
                }
                addLog(connection, runId, "INFO", message);
                connection.commit();
            } catch (SQLException exception) { connection.rollback(); throw exception; }
            finally { connection.setAutoCommit(true); }
        }
    }

    public void complete(long runId, long projectId, long userId, double elapsedSeconds,
                         double accuracy, double precision, double recall, double f1,
                         String positiveClass, int trainRows, int testRows, long parameterCount,
                         TrainingEvaluation evaluation) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE training_runs SET status = 'COMPLETED', progress_percent = 100, " +
                                "finished_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'RUNNING'")) {
                    statement.setLong(1, runId);
                    if (statement.executeUpdate() != 1) throw new SQLException("Training run is no longer active");
                }
                String metricSql = "INSERT INTO run_metrics (training_run_id, metric_name, metric_value) VALUES (?, ?, ?)";
                try (PreparedStatement statement = connection.prepareStatement(metricSql)) {
                    addMetric(statement, runId, "accuracy", accuracy);
                    addMetric(statement, runId, "precision", precision);
                    addMetric(statement, runId, "recall", recall);
                    addMetric(statement, runId, "f1", f1);
                    statement.executeBatch();
                }
                persistEvaluation(connection, runId, evaluation);
                addLog(connection, runId, "INFO", "Holdout results: accuracy " + percent(accuracy) + ", F1 " + percent(f1) +
                        ". Classification summary: '" + safeLog(positiveClass) + "'. Train rows: " + trainRows + "; test rows: " + testRows + ".");
                addLog(connection, runId, "INFO", "Model footprint: " + Math.max(0, parameterCount) + " parameters. Logistic regression counts feature weights and bias; trees count split thresholds and leaf class scores.");
                double rowsPerSecond = (trainRows + (double) testRows) / Math.max(0.001, elapsedSeconds);
                addLog(connection, runId, "INFO", String.format(java.util.Locale.ROOT,
                        "End-to-end training efficiency: %.2f rows/second across %d rows in %.2f seconds.",
                        rowsPerSecond, trainRows + testRows, elapsedSeconds));
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO usage_records (resource_id, project_id, user_id, usage_type, amount) " +
                                "VALUES ((SELECT MIN(id) FROM resources WHERE resource_type = 'COMPUTE' " +
                                "AND status <> 'OFFLINE'), ?, ?, 'COMPUTE_SECONDS', ?)")) {
                    statement.setLong(1, projectId);
                    statement.setLong(2, userId);
                    statement.setDouble(3, Math.max(0.01, elapsedSeconds));
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException exception) { connection.rollback(); throw exception; }
            finally { connection.setAutoCommit(true); }
        }
    }

    public void fail(long runId, String message) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE training_runs SET status = 'FAILED', finished_at = CURRENT_TIMESTAMP, error_message = ? " +
                                "WHERE id = ? AND status IN ('QUEUED', 'RUNNING')")) {
                    String safe = safeLog(message);
                    statement.setString(1, safe.length() > 2000 ? safe.substring(0, 2000) : safe);
                    statement.setLong(2, runId);
                    statement.executeUpdate();
                }
                addLog(connection, runId, "ERROR", "Training failed: " + safeLog(message));
                connection.commit();
            } catch (SQLException exception) { connection.rollback(); throw exception; }
            finally { connection.setAutoCommit(true); }
        }
    }

    private static String selectFrom(boolean admin) {
        return "SELECT e.id, tr.id AS run_id, e.project_id, p.title AS project_title, " +
                "COALESCE(d.name, '(dataset removed)') AS dataset_name, e.name, e.model_name, e.target_column, " +
                "e.epochs, e.learning_rate, e.parameters_json, " +
                "tr.status, tr.progress_percent, u.full_name AS created_by, e.created_by AS created_by_id, " +
                "MAX(CASE WHEN rm.metric_name = 'accuracy' THEN rm.metric_value END) AS accuracy, " +
                "MAX(CASE WHEN rm.metric_name = 'precision' THEN rm.metric_value END) AS metric_precision, " +
                "MAX(CASE WHEN rm.metric_name = 'recall' THEN rm.metric_value END) AS recall, " +
                "MAX(CASE WHEN rm.metric_name = 'f1' THEN rm.metric_value END) AS f1, tr.created_at " +
                "FROM training_runs tr JOIN experiments e ON e.id = tr.experiment_id " +
                "JOIN projects p ON p.id = e.project_id LEFT JOIN datasets d ON d.id = e.dataset_id " +
                "JOIN users u ON u.id = e.created_by LEFT JOIN run_metrics rm ON rm.training_run_id = tr.id " +
                (admin ? "" : "JOIN project_members pm ON pm.project_id = e.project_id ");
    }

    private static String visibleWhere(boolean admin) { return admin ? "" : "WHERE pm.user_id = ? "; }
    private static String groupBy() {
        return "GROUP BY e.id, tr.id, e.project_id, p.title, d.name, e.name, e.model_name, e.target_column, e.epochs, e.learning_rate, e.parameters_json, " +
                "tr.status, tr.progress_percent, u.full_name, e.created_by, tr.created_at ";
    }

    private static List<RunLog> loadLogs(Connection connection, long runId) throws SQLException {
        List<RunLog> logs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT level, message, created_at FROM run_logs WHERE training_run_id = ? ORDER BY created_at, id")) {
            statement.setLong(1, runId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) logs.add(new RunLog(result.getString(1), result.getString(2), result.getString(3)));
            }
        }
        return logs;
    }

    private static void persistEvaluation(Connection connection, long runId,
                                          TrainingEvaluation evaluation) throws SQLException {
        if (evaluation == null || evaluation.getLabels().isEmpty() || evaluation.getLabels().size() > 20) {
            throw new SQLException("The run evaluation is missing or exceeds the supported class limit");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO run_evaluations (training_run_id,train_rows,test_rows,baseline_accuracy) VALUES (?,?,?,?)")) {
            statement.setLong(1, runId);
            statement.setInt(2, evaluation.getTrainRows());
            statement.setInt(3, evaluation.getTestRows());
            statement.setDouble(4, evaluation.getBaselineAccuracy());
            statement.executeUpdate();
        }
        try (PreparedStatement classStatement = connection.prepareStatement(
                    "INSERT INTO run_evaluation_classes (training_run_id,class_index,class_label,actual_support,predicted_count,precision_score,recall_score,f1_score) VALUES (?,?,?,?,?,?,?,?)");
             PreparedStatement cellStatement = connection.prepareStatement(
                    "INSERT INTO run_confusion_cells (training_run_id,actual_class_index,predicted_class_index,cell_count) VALUES (?,?,?,?)")) {
            for (int actual = 0; actual < evaluation.getClasses().size(); actual++) {
                TrainingEvaluation.ClassMetric metric = evaluation.getClasses().get(actual);
                classStatement.setLong(1, runId); classStatement.setInt(2, actual);
                classStatement.setString(3, metric.getLabel()); classStatement.setLong(4, metric.getSupport());
                classStatement.setLong(5, metric.getPredicted()); classStatement.setDouble(6, metric.getPrecision());
                classStatement.setDouble(7, metric.getRecall()); classStatement.setDouble(8, metric.getF1());
                classStatement.addBatch();
                List<TrainingEvaluation.MatrixCell> cells = evaluation.getMatrixRows().get(actual).getCells();
                for (int predicted = 0; predicted < cells.size(); predicted++) {
                    cellStatement.setLong(1, runId); cellStatement.setInt(2, actual);
                    cellStatement.setInt(3, predicted); cellStatement.setLong(4, cells.get(predicted).getCount());
                    cellStatement.addBatch();
                }
            }
            classStatement.executeBatch();
            cellStatement.executeBatch();
        }
        try (PreparedStatement predictionStatement = connection.prepareStatement(
                "INSERT INTO run_test_predictions (training_run_id,case_number,actual_label,predicted_label,confidence) VALUES (?,?,?,?,?)")) {
            for (TrainingEvaluation.TestPrediction testCase : evaluation.getTestCases()) {
                predictionStatement.setLong(1, runId);
                predictionStatement.setInt(2, testCase.caseNumber());
                predictionStatement.setString(3, testCase.actualLabel());
                predictionStatement.setString(4, testCase.predictedLabel());
                if (Double.isFinite(testCase.confidence())) predictionStatement.setDouble(5, testCase.confidence());
                else predictionStatement.setNull(5, java.sql.Types.DOUBLE);
                predictionStatement.addBatch();
            }
            predictionStatement.executeBatch();
        }
    }

    private static TrainingEvaluation loadEvaluation(Connection connection, long runId) throws SQLException {
        int trainRows;
        int testRows;
        double baseline;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT train_rows,test_rows,baseline_accuracy FROM run_evaluations WHERE training_run_id=?")) {
            statement.setLong(1, runId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return null;
                trainRows = result.getInt(1); testRows = result.getInt(2); baseline = result.getDouble(3);
            }
        }
        List<String> labels = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT class_label FROM run_evaluation_classes WHERE training_run_id=? ORDER BY class_index")) {
            statement.setLong(1, runId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) labels.add(result.getString(1));
            }
        }
        if (labels.isEmpty() || labels.size() > 20) return null;
        long[][] matrix = new long[labels.size()][labels.size()];
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT actual_class_index,predicted_class_index,cell_count FROM run_confusion_cells WHERE training_run_id=?")) {
            statement.setLong(1, runId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    int actual = result.getInt(1); int predicted = result.getInt(2);
                    if (actual >= 0 && actual < labels.size() && predicted >= 0 && predicted < labels.size()) {
                        matrix[actual][predicted] = result.getLong(3);
                    }
                }
            }
        }
        List<TrainingEvaluation.TestPrediction> testCases = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT case_number,actual_label,predicted_label,confidence FROM run_test_predictions WHERE training_run_id=? ORDER BY case_number")) {
            statement.setLong(1, runId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    double confidence = result.getDouble("confidence");
                    if (result.wasNull()) confidence = Double.NaN;
                    testCases.add(new TrainingEvaluation.TestPrediction(result.getInt("case_number"),
                            result.getString("actual_label"), result.getString("predicted_label"), confidence));
                }
            }
        }
        return TrainingEvaluation.restore(labels, matrix, trainRows, testRows, baseline, testCases);
    }

    private static void addLog(Connection connection, long runId, String level, String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO run_logs (training_run_id, level, message) VALUES (?, ?, ?)")) {
            statement.setLong(1, runId); statement.setString(2, level);
            statement.setString(3, message.length() > 2000 ? message.substring(0, 2000) : message);
            statement.executeUpdate();
        }
    }

    private static void addMetric(PreparedStatement statement, long runId, String name, double value) throws SQLException {
        statement.setLong(1, runId); statement.setString(2, name); statement.setDouble(3, value); statement.addBatch();
    }
    private static String parametersJson(String modelType, List<String> features,
                                         int epochs, double learningRate, String executionBackend) {
        StringBuilder json = new StringBuilder("{\"model\":\"")
                .append(modelType).append("\",\"backend\":\"").append(executionBackend)
                .append("\",\"seed\":42,\"split\":\"80/20 stratified\"");
        if (org.datahive.service.ModelTrainer.DECISION_TREE.equals(modelType)) {
            json.append(",\"maxDepth\":6,\"criterion\":\"gini\"");
        } else {
            json.append(",\"epochs\":").append(epochs)
                    .append(",\"learningRate\":").append(learningRate);
        }
        json.append(",\"features\":[");
        for (int i = 0; i < features.size(); i++) {
            if (i > 0) json.append(',');
            json.append('"').append(features.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return json.append("]}").toString();
    }
    private static TrainingExperiment map(ResultSet result, List<RunLog> logs) throws SQLException {
        double accuracy = result.getDouble("accuracy"); if (result.wasNull()) accuracy = Double.NaN;
        double precision = result.getDouble("metric_precision"); if (result.wasNull()) precision = Double.NaN;
        double recall = result.getDouble("recall"); if (result.wasNull()) recall = Double.NaN;
        double f1 = result.getDouble("f1"); if (result.wasNull()) f1 = Double.NaN;
        return new TrainingExperiment(result.getLong("id"), result.getLong("run_id"), result.getLong("project_id"),
                result.getString("project_title"), result.getString("dataset_name"), result.getString("name"),
                result.getString("model_name"), result.getString("target_column"), result.getInt("epochs"),
                result.getDouble("learning_rate"), result.getString("parameters_json"), result.getString("status"),
                result.getInt("progress_percent"), result.getString("created_by"), result.getLong("created_by_id"), accuracy, precision, recall, f1,
                result.getString("created_at"), null, logs);
    }
    private static String percent(double value) { return new java.text.DecimalFormat("0.0%").format(value); }
    private static String safeLog(String value) {
        if (value == null || value.isBlank()) return "The CSV could not be used by the training baseline.";
        return value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ").trim();
    }
    public record TrainingTicket(long experimentId, long runId) { }
}
