package com.smarttodo.service;

import com.smarttodo.ai.AIServiceException;
import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.*;
import com.smarttodo.repository.AssessmentRepository;
import com.smarttodo.repository.TaskRepository;
import com.smarttodo.util.TaskContentHasher;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * Orchestrates Kinetra AI assessment creation, retry generation, scoring,
 * transactional persistence, and task completion authorization.
 */
public class AIAssessmentService {
    private final DatabaseManager databaseManager;
    private final TaskRepository taskRepository;
    private final AssessmentRepository assessmentRepository;
    private final AIQuestionGenerationService questionGenerationService;
    private final AssessmentScoringService scoringService;
    private final TaskVerificationService verificationService;
    private TaskService taskService;

    public AIAssessmentService(DatabaseManager databaseManager,
                               TaskRepository taskRepository,
                               AssessmentRepository assessmentRepository,
                               AIQuestionGenerationService questionGenerationService,
                               AssessmentScoringService scoringService,
                               TaskVerificationService verificationService) {
        this.databaseManager = databaseManager;
        this.taskRepository = taskRepository;
        this.assessmentRepository = assessmentRepository;
        this.questionGenerationService = questionGenerationService;
        this.scoringService = scoringService;
        this.verificationService = verificationService;
    }

    public void attachTaskService(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * Generates a fresh contextual assessment for the given task and persists it in SQLite.
     * Task status remains unchanged until a passing submission succeeds.
     */
    public Assessment createAssessmentForTask(long taskId) throws AIServiceException, SQLException {
        Task task = loadFullTask(taskId);
        int attemptNumber = assessmentRepository.getNextAttemptNumber(taskId);
        List<String> previousQuestions = assessmentRepository.findPreviousQuestionTextsForTask(taskId);

        List<AssessmentQuestion> generated = questionGenerationService.generateQuestions(
                task, previousQuestions, attemptNumber
        );

        Assessment assessment = new Assessment();
        assessment.setTaskId(taskId);
        assessment.setAttemptNumber(attemptNumber);
        assessment.setTotalQuestions(generated.size());
        assessment.setStatus(AssessmentStatus.IN_PROGRESS);
        assessment.setTaskContentHash(TaskContentHasher.computeHash(task));
        assessment.setQuestions(generated);

        return assessmentRepository.createAssessmentWithQuestions(assessment);
    }

    public CompletableFuture<Assessment> createAssessmentForTaskAsync(long taskId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return createAssessmentForTask(taskId);
            } catch (AIServiceException | SQLException e) {
                throw new CompletionException(e);
            }
        });
    }

    /**
     * Evaluates submitted answers, persists results + verification record + task completion atomically
     * inside a single SQLite transaction. If the transaction fails, the task is never marked completed.
     */
    public Assessment submitAssessment(long assessmentId, Map<Long, String> selectedAnswersByQuestionId)
            throws SQLException {
        Assessment assessment = assessmentRepository.findByIdWithDetails(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));

        if (assessment.getStatus() == AssessmentStatus.SUBMITTED) {
            throw new IllegalStateException("Assessment " + assessmentId + " has already been submitted.");
        }

        Task task = taskRepository.findById(assessment.getTaskId())
                .orElseThrow(() -> new IllegalArgumentException("Associated task not found: " + assessment.getTaskId()));

        AssessmentScoringService.ScoringResult result = scoringService.score(
                assessment.getQuestions(), selectedAnswersByQuestionId
        );

        assessment.setCorrectAnswers(result.getCorrectAnswers());
        assessment.setScorePercentage(result.getScorePercentage());
        assessment.setPassed(result.isPassed());
        assessment.setStatus(AssessmentStatus.SUBMITTED);
        assessment.setLearningSuggestions(result.getLearningSuggestions());
        assessment.setSubmittedAt(LocalDateTime.now());
        assessment.setAnswers(result.getGradedAnswers());

        Connection conn = databaseManager.getConnection();
        boolean originalAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);

            assessmentRepository.updateSubmission(conn, assessment, result.getGradedAnswers());
            verificationService.recordAssessmentOutcomeInTransaction(conn, task, assessment);

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                e.addSuppressed(rollbackEx);
            }
            throw e;
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }

        if (taskService != null) {
            taskService.notifyChange();
        }
        return assessment;
    }

    public List<Assessment> getAssessmentHistory(long taskId) throws SQLException {
        return assessmentRepository.findByTaskId(taskId);
    }

    public Optional<Assessment> getAssessmentDetails(long assessmentId) throws SQLException {
        return assessmentRepository.findByIdWithDetails(assessmentId);
    }

    private Task loadFullTask(long taskId) throws SQLException {
        if (taskService != null) {
            return taskService.getTaskWithSubtasks(taskId)
                    .orElseThrow(() -> new IllegalArgumentException("Task not found: " + taskId));
        }
        return taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Task not found: " + taskId));
    }
}
