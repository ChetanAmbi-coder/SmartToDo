package com.smarttodo.repository;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.TaskVerification;
import com.smarttodo.model.VerificationStatus;

import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Repository managing authoritative Kinetra AI task verification records.
 */
public class TaskVerificationRepository {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final DatabaseManager databaseManager;

    public TaskVerificationRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void upsert(TaskVerification verification) throws SQLException {
        Connection conn = databaseManager.getConnection();
        upsert(conn, verification);
    }

    public void upsert(Connection conn, TaskVerification verification) throws SQLException {
        String sql = """
            INSERT INTO task_verifications (
                task_id, assessment_id, verification_status, verified_content_hash, verified_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(task_id) DO UPDATE SET
                assessment_id = excluded.assessment_id,
                verification_status = excluded.verification_status,
                verified_content_hash = excluded.verified_content_hash,
                verified_at = excluded.verified_at,
                updated_at = excluded.updated_at
        """;
        LocalDateTime now = LocalDateTime.now();
        verification.setUpdatedAt(now);

        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(1, verification.getTaskId());
            if (verification.getAssessmentId() != null) {
                stmt.setLong(2, verification.getAssessmentId());
            } else {
                stmt.setNull(2, Types.INTEGER);
            }
            stmt.setString(3, verification.getVerificationStatus().name());
            stmt.setString(4, verification.getVerifiedContentHash());
            stmt.setString(5, verification.getVerifiedAt() != null ? verification.getVerifiedAt().format(DT_FMT) : null);
            stmt.setString(6, now.format(DT_FMT));
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    verification.setId(rs.getLong(1));
                }
            }
        }
    }

    public Optional<TaskVerification> findByTaskId(long taskId) throws SQLException {
        String sql = "SELECT * FROM task_verifications WHERE task_id = ?";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, taskId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public int countVerifiedTasks() throws SQLException {
        return executeCount("SELECT COUNT(*) FROM task_verifications WHERE verification_status = 'VERIFIED'");
    }

    public int countTasksAwaitingVerification() throws SQLException {
        String sql = """
            SELECT COUNT(*) FROM tasks t
            LEFT JOIN task_verifications tv ON tv.task_id = t.id
            WHERE t.status != 'COMPLETED'
              AND (tv.verification_status IS NULL OR tv.verification_status != 'VERIFIED')
        """;
        return executeCount(sql);
    }

    private int executeCount(String sql) throws SQLException {
        Connection conn = databaseManager.getConnection();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private TaskVerification mapResultSet(ResultSet rs) throws SQLException {
        TaskVerification tv = new TaskVerification();
        tv.setId(rs.getLong("id"));
        tv.setTaskId(rs.getLong("task_id"));
        long assessmentId = rs.getLong("assessment_id");
        if (!rs.wasNull()) {
            tv.setAssessmentId(assessmentId);
        }
        tv.setVerificationStatus(VerificationStatus.fromString(rs.getString("verification_status")));
        tv.setVerifiedContentHash(rs.getString("verified_content_hash"));
        String verifiedAt = rs.getString("verified_at");
        if (verifiedAt != null) {
            tv.setVerifiedAt(LocalDateTime.parse(verifiedAt, DT_FMT));
        }
        String updatedAt = rs.getString("updated_at");
        if (updatedAt != null) {
            tv.setUpdatedAt(LocalDateTime.parse(updatedAt, DT_FMT));
        }
        return tv;
    }
}
