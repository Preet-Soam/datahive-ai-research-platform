package org.datahive.dao;

import org.datahive.config.Database;
import org.datahive.model.SupportRequest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class SupportDao {
    public String create(String reference, String name, String email, String category,
                         String subject, String message) throws SQLException {
        String sql = "INSERT INTO support_requests (reference_code, requester_name, requester_email, " +
                "category, subject, message) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, reference);
            statement.setString(2, name);
            statement.setString(3, email);
            statement.setString(4, category);
            statement.setString(5, subject);
            statement.setString(6, message);
            statement.executeUpdate();
            return reference;
        }
    }

    public List<SupportRequest> listLatest() throws SQLException {
        List<SupportRequest> requests = new ArrayList<>();
        String sql = "SELECT id, reference_code, requester_name, requester_email, category, subject, " +
                "message, status, created_at FROM support_requests ORDER BY " +
                "CASE status WHEN 'OPEN' THEN 0 WHEN 'IN_PROGRESS' THEN 1 ELSE 2 END, created_at DESC";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                requests.add(new SupportRequest(result.getLong("id"), result.getString("reference_code"),
                        result.getString("requester_name"), result.getString("requester_email"),
                        result.getString("category"), result.getString("subject"), result.getString("message"),
                        result.getString("status"), result.getTimestamp("created_at").toLocalDateTime()));
            }
        }
        return requests;
    }

    public long countOpen() throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM support_requests WHERE status = 'OPEN'");
             ResultSet result = statement.executeQuery()) {
            return result.next() ? result.getLong(1) : 0;
        }
    }

    public boolean updateStatus(long id, String status, long adminId) throws SQLException {
        String sql = "UPDATE support_requests SET status = ?, handled_by = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status);
            statement.setLong(2, adminId);
            statement.setLong(3, id);
            return statement.executeUpdate() == 1;
        }
    }
}
