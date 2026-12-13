package com.smarttodo.repository;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Persists Kinetra AI assessments, generated questions, user answers, and analytics queries.
 */
public class AssessmentRepository {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private final DatabaseManager databaseManager;

    public AssessmentRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public Assessment createAssessmentWithQuestions(Assessment assessment) throws SQLException {
        Connection conn = databaseManager.getConnection();
        boolean originalAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);
            Assessment saved = insertAssessment(conn, assessment);
            insertQuestions(conn, saved.getId(), saved.getQuestions());
            conn.commit();
            return saved;
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }
    }

    public Assessment insertAssessment(Connection conn, Assessment assessment) throws SQLException {
        String sql = """
            INSERT INTO assessments (
                task_id, attempt_number, total_questions, correct_answers,
                score_percentage, passed, status, learning_suggestions,
                task_content_hash, created_at, submitted_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        LocalDateTime now = assessment.getCreatedAt() != null ? assessment.getCreatedAt() : LocalDateTime.now();
        assessment.setCreatedAt(now);

        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(1, assessment.getTaskId());
            stmt.setInt(2, assessment.getAttemptNumber());
            stmt.setInt(3, assessment.getTotalQuestions());
            stmt.setInt(4, assessment.getCorrectAnswers());
            stmt.setDouble(5, assessment.getScorePercentage());
            stmt.setInt(6, assessment.isPassed() ? 1 : 0);
            stmt.setString(7, (assessment.getStatus() != null ? assessment.getStatus() : AssessmentStatus.IN_PROGRESS).name());
            stmt.setString(8, assessment.getLearningSuggestions());
            stmt.setString(9, assessment.getTaskContentHash());
            stmt.setString(10, now.format(DT_FMT));
            stmt.setString(11, assessment.getSubmittedAt() != null ? assessment.getSubmittedAt().format(DT_FMT) : null);
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) {
                    assessment.setId(rs.getLong(1));
                }
            }
        }
        return assessment;
    }

    public void insertQuestions(Connection conn, long assessmentId, List<AssessmentQuestion> questions) throws SQLException {
        String sql = """
            INSERT INTO assessment_questions (
                assessment_id, question_index, external_question_id, question_text,
                option_a, option_b, option_c, option_d, correct_answer,
                explanation, difficulty, topic
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;
        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < questions.size(); i++) {
                AssessmentQuestion q = questions.get(i);
                q.setAssessmentId(assessmentId);
                q.setQuestionIndex(i);
                stmt.setLong(1, assessmentId);
                stmt.setInt(2, i);
                stmt.setString(3, q.getExternalQuestionId());
                stmt.setString(4, q.getQuestionText());
                stmt.setString(5, q.getOptionA());
                stmt.setString(6, q.getOptionB());
                stmt.setString(7, q.getOptionC());
                stmt.setString(8, q.getOptionD());
                stmt.setString(9, q.getCorrectAnswer());
                stmt.setString(10, q.getExplanation());
                stmt.setString(11, (q.getDifficulty() != null ? q.getDifficulty() : QuestionDifficulty.MEDIUM).name());
                stmt.setString(12, q.getTopic());
                stmt.executeUpdate();
                try (ResultSet rs = stmt.getGeneratedKeys()) {
                    if (rs.next()) {
                        q.setId(rs.getLong(1));
                    }
                }
            }
        }
    }

    public void updateSubmission(Connection conn, Assessment assessment, List<AssessmentAnswer> answers) throws SQLException {
        String updateSql = """
            UPDATE assessments SET
                correct_answers = ?, score_percentage = ?, passed = ?,
                status = ?, learning_suggestions = ?, submitted_at = ?
            WHERE id = ?
        """;
        LocalDateTime submittedAt = assessment.getSubmittedAt() != null ? assessment.getSubmittedAt() : LocalDateTime.now();
        assessment.setSubmittedAt(submittedAt);

        try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
            stmt.setInt(1, assessment.getCorrectAnswers());
            stmt.setDouble(2, assessment.getScorePercentage());
            stmt.setInt(3, assessment.isPassed() ? 1 : 0);
            stmt.setString(4, (assessment.getStatus() != null ? assessment.getStatus() : AssessmentStatus.SUBMITTED).name());
            stmt.setString(5, assessment.getLearningSuggestions());
            stmt.setString(6, submittedAt.format(DT_FMT));
            stmt.setLong(7, assessment.getId());
            stmt.executeUpdate();
        }

        // Replace any draft answers for this assessment cleanly
        try (PreparedStatement delStmt = conn.prepareStatement("DELETE FROM assessment_answers WHERE assessment_id = ?")) {
            delStmt.setLong(1, assessment.getId());
            delStmt.executeUpdate();
        }

        String ansSql = """
            INSERT INTO assessment_answers (assessment_id, question_id, selected_answer, is_correct)
            VALUES (?, ?, ?, ?)
        """;
        try (PreparedStatement ansStmt = conn.prepareStatement(ansSql, Statement.RETURN_GENERATED_KEYS)) {
            for (AssessmentAnswer ans : answers) {
                ans.setAssessmentId(assessment.getId());
                ansStmt.setLong(1, assessment.getId());
                ansStmt.setLong(2, ans.getQuestionId());
                ansStmt.setString(3, ans.getSelectedAnswer());
                ansStmt.setInt(4, ans.isCorrect() ? 1 : 0);
                ansStmt.executeUpdate();
                try (ResultSet rs = ansStmt.getGeneratedKeys()) {
                    if (rs.next()) {
                        ans.setId(rs.getLong(1));
                    }
                }
            }
        }
    }

    public int getNextAttemptNumber(long taskId) throws SQLException {
        String sql = "SELECT COALESCE(MAX(attempt_number), 0) + 1 FROM assessments WHERE task_id = ?";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, taskId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 1;
            }
        }
    }

    public Optional<Assessment> findByIdWithDetails(long assessmentId) throws SQLException {
        String sql = "SELECT * FROM assessments WHERE id = ?";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, assessmentId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    Assessment a = mapAssessment(rs);
                    a.setQuestions(findQuestionsByAssessmentId(conn, a.getId()));
                    a.setAnswers(findAnswersByAssessmentId(conn, a.getId()));
                    return Optional.of(a);
                }
            }
        }
        return Optional.empty();
    }

    public List<Assessment> findByTaskId(long taskId) throws SQLException {
        List<Assessment> list = new ArrayList<>();
        String sql = "SELECT * FROM assessments WHERE task_id = ? ORDER BY attempt_number DESC";
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, taskId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Assessment a = mapAssessment(rs);
                    a.setQuestions(findQuestionsByAssessmentId(conn, a.getId()));
                    a.setAnswers(findAnswersByAssessmentId(conn, a.getId()));
                    list.add(a);
                }
            }
        }
        return list;
    }

    public List<String> findPreviousQuestionTextsForTask(long taskId) throws SQLException {
        List<String> list = new ArrayList<>();
        String sql = """
            SELECT aq.question_text
            FROM assessment_questions aq
            JOIN assessments a ON aq.assessment_id = a.id
            WHERE a.task_id = ?
            ORDER BY a.attempt_number DESC, aq.question_index ASC
        """;
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, taskId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    list.add(rs.getString("question_text"));
                }
            }
        }
        return list;
    }

    // Analytics queries
    public int countSubmittedAssessments() throws SQLException {
        return executeIntQuery("SELECT COUNT(*) FROM assessments WHERE status = 'SUBMITTED'");
    }

    public int countPassedAssessments() throws SQLException {
        return executeIntQuery("SELECT COUNT(*) FROM assessments WHERE status = 'SUBMITTED' AND passed = 1");
    }

    public int countFailedAssessments() throws SQLException {
        return executeIntQuery("SELECT COUNT(*) FROM assessments WHERE status = 'SUBMITTED' AND passed = 0");
    }

    public double getAverageScorePercentage() throws SQLException {
        String sql = "SELECT AVG(score_percentage) FROM assessments WHERE status = 'SUBMITTED'";
        Connection conn = databaseManager.getConnection();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                double val = rs.getDouble(1);
                return rs.wasNull() ? 0.0 : val;
            }
        }
        return 0.0;
    }

    public Map<LocalDate, Double> getDailyAverageScores(LocalDate startDate, LocalDate endDate) throws SQLException {
        Map<LocalDate, Double> result = new LinkedHashMap<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            result.put(cursor, 0.0);
            cursor = cursor.plusDays(1);
        }
        String sql = """
            SELECT substr(submitted_at, 1, 10) AS day_str, AVG(score_percentage) AS avg_score
            FROM assessments
            WHERE status = 'SUBMITTED'
              AND submitted_at IS NOT NULL
              AND substr(submitted_at, 1, 10) >= ?
              AND substr(submitted_at, 1, 10) <= ?
            GROUP BY day_str
            ORDER BY day_str ASC
        """;
        Connection conn = databaseManager.getConnection();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, startDate.format(DATE_FMT));
            stmt.setString(2, endDate.format(DATE_FMT));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    LocalDate day = LocalDate.parse(rs.getString("day_str"), DATE_FMT);
                    result.put(day, rs.getDouble("avg_score"));
                }
            }
        }
        return result;
    }

    private List<AssessmentQuestion> findQuestionsByAssessmentId(Connection conn, long assessmentId) throws SQLException {
        List<AssessmentQuestion> list = new ArrayList<>();
        String sql = "SELECT * FROM assessment_questions WHERE assessment_id = ? ORDER BY question_index ASC";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, assessmentId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    AssessmentQuestion q = new AssessmentQuestion();
                    q.setId(rs.getLong("id"));
                    q.setAssessmentId(rs.getLong("assessment_id"));
                    q.setQuestionIndex(rs.getInt("question_index"));
                    q.setExternalQuestionId(rs.getString("external_question_id"));
                    q.setQuestionText(rs.getString("question_text"));
                    q.setOptionA(rs.getString("option_a"));
                    q.setOptionB(rs.getString("option_b"));
                    q.setOptionC(rs.getString("option_c"));
                    q.setOptionD(rs.getString("option_d"));
                    q.setCorrectAnswer(rs.getString("correct_answer"));
                    q.setExplanation(rs.getString("explanation"));
                    q.setDifficulty(QuestionDifficulty.fromString(rs.getString("difficulty")));
                    q.setTopic(rs.getString("topic"));
                    list.add(q);
                }
            }
        }
        return list;
    }

    private List<AssessmentAnswer> findAnswersByAssessmentId(Connection conn, long assessmentId) throws SQLException {
        List<AssessmentAnswer> list = new ArrayList<>();
        String sql = "SELECT * FROM assessment_answers WHERE assessment_id = ? ORDER BY id ASC";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, assessmentId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    AssessmentAnswer a = new AssessmentAnswer();
                    a.setId(rs.getLong("id"));
                    a.setAssessmentId(rs.getLong("assessment_id"));
                    a.setQuestionId(rs.getLong("question_id"));
                    a.setSelectedAnswer(rs.getString("selected_answer"));
                    a.setCorrect(rs.getInt("is_correct") == 1);
                    list.add(a);
                }
            }
        }
        return list;
    }

    private int executeIntQuery(String sql) throws SQLException {
        Connection conn = databaseManager.getConnection();
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private Assessment mapAssessment(ResultSet rs) throws SQLException {
        Assessment a = new Assessment();
        a.setId(rs.getLong("id"));
        a.setTaskId(rs.getLong("task_id"));
        a.setAttemptNumber(rs.getInt("attempt_number"));
        a.setTotalQuestions(rs.getInt("total_questions"));
        a.setCorrectAnswers(rs.getInt("correct_answers"));
        a.setScorePercentage(rs.getDouble("score_percentage"));
        a.setPassed(rs.getInt("passed") == 1);
        a.setStatus(AssessmentStatus.fromString(rs.getString("status")));
        a.setLearningSuggestions(rs.getString("learning_suggestions"));
        a.setTaskContentHash(rs.getString("task_content_hash"));
        String created = rs.getString("created_at");
        if (created != null) {
            a.setCreatedAt(LocalDateTime.parse(created, DT_FMT));
        }
        String submitted = rs.getString("submitted_at");
        if (submitted != null) {
            a.setSubmittedAt(LocalDateTime.parse(submitted, DT_FMT));
        }
        return a;
    }
}
