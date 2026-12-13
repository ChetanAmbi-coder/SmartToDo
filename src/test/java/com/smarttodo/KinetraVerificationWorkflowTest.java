package com.smarttodo;

import com.smarttodo.ai.AIProviderClient;
import com.smarttodo.ai.AIServiceException;
import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.*;
import com.smarttodo.repository.*;
import com.smarttodo.service.*;
import com.smarttodo.util.VerificationRequiredException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class KinetraVerificationWorkflowTest {
    @TempDir
    Path tempDir;

    private File dbFile;
    private DatabaseManager dbManager;
    private TaskRepository taskRepository;
    private AssessmentRepository assessmentRepository;
    private TaskVerificationRepository verificationRepository;
    private TaskVerificationService verificationService;
    private TaskService taskService;
    private AnalyticsService analyticsService;
    private AssessmentScoringService scoringService;

    @BeforeEach
    void setUp() {
        dbFile = tempDir.resolve("test_kinetra.db").toFile();
        dbManager = new DatabaseManager("jdbc:sqlite:" + dbFile.getAbsolutePath());
        taskRepository = new TaskRepository(dbManager);
        SubtaskRepository subtaskRepository = new SubtaskRepository(dbManager);
        ReminderRepository reminderRepository = new ReminderRepository(dbManager);
        MyDayRepository myDayRepository = new MyDayRepository(dbManager);
        ProjectRepository projectRepository = new ProjectRepository(dbManager);
        FocusSessionRepository focusSessionRepository = new FocusSessionRepository(dbManager);
        assessmentRepository = new AssessmentRepository(dbManager);
        verificationRepository = new TaskVerificationRepository(dbManager);

        verificationService = new TaskVerificationService(
                dbManager, taskRepository, verificationRepository, reminderRepository
        );
        taskService = new TaskService(
                taskRepository, subtaskRepository, reminderRepository, myDayRepository,
                new PriorityEngine(), verificationService
        );
        analyticsService = new AnalyticsService(
                taskRepository, projectRepository, focusSessionRepository,
                assessmentRepository, verificationRepository
        );
        scoringService = new AssessmentScoringService();
    }

    @AfterEach
    void tearDown() {
        if (dbManager != null) {
            dbManager.close();
        }
    }

    private String mockQuestionsJson(int count, String prefix) {
        StringBuilder sb = new StringBuilder("{\"questions\":[");
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(",");
            sb.append(String.format("""
                {
                  "id": "%s-Q%d",
                  "question": "%s Question %d: Explain concept %d?",
                  "options": {
                    "A": "Correct answer %d",
                    "B": "Distractor B %d",
                    "C": "Distractor C %d",
                    "D": "Distractor D %d"
                  },
                  "correctAnswer": "A",
                  "explanation": "Explanation for %s question %d.",
                  "difficulty": "MEDIUM",
                  "topic": "Topic %d"
                }
                """, prefix, i + 1, prefix, i + 1, i + 1, i + 1, i + 1, i + 1, i + 1, prefix, i + 1, i + 1));
        }
        sb.append("]}");
        return sb.toString();
    }

    private AIAssessmentService buildAssessmentService(AIProviderClient client) {
        AIQuestionGenerationService qGen = new AIQuestionGenerationService(client);
        AIAssessmentService service = new AIAssessmentService(
                dbManager, taskRepository, assessmentRepository, qGen, scoringService, verificationService
        );
        service.attachTaskService(taskService);
        return service;
    }

    private Map<Long, String> buildAnswers(Assessment assessment, int correctCount) {
        Map<Long, String> map = new HashMap<>();
        List<AssessmentQuestion> qs = assessment.getQuestions();
        for (int i = 0; i < qs.size(); i++) {
            map.put(qs.get(i).getId(), i < correctCount ? "A" : "B");
        }
        return map;
    }

    @Test
    @DisplayName("Verification bypass prevention: unverified tasks cannot be completed via any service path")
    void testVerificationBypassPrevention() throws SQLException {
        Task task = new Task("Understand Database Normalization");
        task.setDescription("Learn 1NF, 2NF, 3NF, and BCNF.");
        task.setLearningObjective("Eliminate update anomalies using normal forms.");
        Task created = taskService.createTask(task);

        // 1. Direct markComplete must be blocked
        assertThrows(VerificationRequiredException.class, () -> taskService.markComplete(created.getId()));
        assertEquals(TaskStatus.TODO, taskRepository.findById(created.getId()).orElseThrow().getStatus());

        // 2. Direct updateTask to COMPLETED must be blocked
        created.setStatus(TaskStatus.COMPLETED);
        assertThrows(VerificationRequiredException.class, () -> taskService.updateTask(created));
        assertEquals(TaskStatus.TODO, taskRepository.findById(created.getId()).orElseThrow().getStatus());

        // 3. Direct createTask as COMPLETED must be blocked
        Task directCompleted = new Task("Direct Completed Cheat");
        directCompleted.setStatus(TaskStatus.COMPLETED);
        assertThrows(VerificationRequiredException.class, () -> taskService.createTask(directCompleted));

        // 4. Opening an assessment without submitting must NOT unlock completion
        AIAssessmentService assessmentService = buildAssessmentService((sys, usr) -> mockQuestionsJson(5, "DBNorm"));
        try {
            Assessment opened = assessmentService.createAssessmentForTask(created.getId());
            assertEquals(AssessmentStatus.IN_PROGRESS, opened.getStatus());
            assertFalse(verificationService.isTaskVerifiedForCurrentContent(created.getId()));
            assertThrows(VerificationRequiredException.class, () -> taskService.markComplete(created.getId()));
        } catch (AIServiceException e) {
            fail("Unexpected AI exception: " + e.getMessage());
        }
    }

    @Test
    @DisplayName("Failed attempt keeps task incomplete, allows fresh retry, and passing unlocks completion")
    void testFailedAttemptAndRetryToSuccess() throws Exception {
        AtomicInteger callCounter = new AtomicInteger(0);
        List<String> capturedUserPrompts = new ArrayList<>();

        AIProviderClient mockClient = (sys, usr) -> {
            capturedUserPrompts.add(usr);
            int attempt = callCounter.incrementAndGet();
            return mockQuestionsJson(6, "Attempt" + attempt);
        };
        AIAssessmentService assessmentService = buildAssessmentService(mockClient);

        Task task = new Task("Learn Java Multithreading");
        task.setDescription("Threads, synchronization, race conditions, and locks.");
        task.setLearningObjective("Write thread-safe concurrent Java code.");
        task.setRepeatFrequency(RepeatFrequency.DAILY);
        Task created = taskService.createTask(task);

        // Attempt 1: Score 2/6 = 33.3% -> FAIL
        Assessment attempt1 = assessmentService.createAssessmentForTask(created.getId());
        assertEquals(1, attempt1.getAttemptNumber());
        assertEquals(6, attempt1.getTotalQuestions());

        Assessment submitted1 = assessmentService.submitAssessment(attempt1.getId(), buildAnswers(attempt1, 2));
        assertFalse(submitted1.isPassed());
        assertEquals(33.33, submitted1.getScorePercentage(), 0.1);
        assertNotNull(submitted1.getLearningSuggestions());

        Task afterFail = taskRepository.findById(created.getId()).orElseThrow();
        assertEquals(TaskStatus.TODO, afterFail.getStatus());
        assertNull(afterFail.getCompletedAt());
        assertEquals(VerificationStatus.FAILED, afterFail.getVerificationStatus());
        assertThrows(VerificationRequiredException.class, () -> taskService.markComplete(created.getId()));

        // Attempt 2 (Retry): Prompt includes Attempt1 questions; score 3/6 = 50% -> PASS
        Assessment attempt2 = assessmentService.createAssessmentForTask(created.getId());
        assertEquals(2, attempt2.getAttemptNumber());
        assertTrue(capturedUserPrompts.get(1).contains("Attempt1 Question 1"));

        Assessment submitted2 = assessmentService.submitAssessment(attempt2.getId(), buildAnswers(attempt2, 3));
        assertTrue(submitted2.isPassed());
        assertEquals(50.0, submitted2.getScorePercentage(), 0.001);

        Task afterPass = taskRepository.findById(created.getId()).orElseThrow();
        assertEquals(TaskStatus.COMPLETED, afterPass.getStatus());
        assertNotNull(afterPass.getCompletedAt());
        assertEquals(VerificationStatus.VERIFIED, afterPass.getVerificationStatus());

        // Recurring task generated next occurrence
        assertEquals(2, taskService.getAllTasks().size());

        // Analytics separates task completion rate and verification success rate
        AnalyticsService.AnalyticsData analytics = analyticsService.getAnalyticsData();
        assertEquals(1, analytics.totalVerifiedTasks);
        assertEquals(1, analytics.successfulAssessments);
        assertEquals(1, analytics.failedAssessmentAttempts);
        assertEquals(50.0, analytics.verificationSuccessRate, 0.1);
        assertEquals(50.0, analytics.completionPercentage, 0.1); // 1 completed of 2 total tasks (original + next occurrence)
    }

    @Test
    @DisplayName("Bulk completion completes verified tasks only and refuses unverified tasks")
    void testBulkCompletionGuard() throws Exception {
        AIAssessmentService assessmentService = buildAssessmentService((sys, usr) -> mockQuestionsJson(5, "Bulk"));

        Task verifiedTask = taskService.createTask(new Task("Study Economics"));
        Task unverifiedTask = taskService.createTask(new Task("Study Physics"));

        Assessment a = assessmentService.createAssessmentForTask(verifiedTask.getId());
        assessmentService.submitAssessment(a.getId(), buildAnswers(a, 5));
        // Reopen verifiedTask (same content hash remains verified) to test bulk authorization
        taskService.reopenTask(verifiedTask.getId());

        TaskVerificationService.BulkCompletionResult bulk = taskService.completeTasksBulk(
                List.of(verifiedTask.getId(), unverifiedTask.getId())
        );
        assertEquals(List.of(verifiedTask.getId()), bulk.getCompletedTaskIds());
        assertEquals(List.of(unverifiedTask.getId()), bulk.getUnverifiedTaskIds());
        assertEquals(TaskStatus.COMPLETED, taskRepository.findById(verifiedTask.getId()).orElseThrow().getStatus());
        assertEquals(TaskStatus.TODO, taskRepository.findById(unverifiedTask.getId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("Editing task description or learning objective after verification invalidates verification and resets completion")
    void testTaskModificationInvalidatesVerification() throws Exception {
        AIAssessmentService assessmentService = buildAssessmentService((sys, usr) -> mockQuestionsJson(5, "EditInvalidation"));

        Task task = new Task("Learn Digital Marketing");
        task.setDescription("SEO and SEM fundamentals.");
        task.setLearningObjective("Understand search engine bidding.");
        Task created = taskService.createTask(task);

        Assessment a = assessmentService.createAssessmentForTask(created.getId());
        assessmentService.submitAssessment(a.getId(), buildAnswers(a, 4));
        assertTrue(verificationService.isTaskVerifiedForCurrentContent(created.getId()));

        Task completed = taskRepository.findById(created.getId()).orElseThrow();
        assertEquals(TaskStatus.COMPLETED, completed.getStatus());

        // Materially edit description / learning objective
        completed.setDescription("Advanced conversion attribution modeling and programmatic ads.");
        completed.setLearningObjective("Master multi-touch attribution.");
        taskService.updateTask(completed);

        Task afterEdit = taskRepository.findById(created.getId()).orElseThrow();
        assertFalse(verificationService.isTaskVerifiedForCurrentContent(created.getId()));
        assertEquals(VerificationStatus.INVALIDATED, afterEdit.getVerificationStatus());
        assertEquals(TaskStatus.TODO, afterEdit.getStatus());
        assertNull(afterEdit.getCompletedAt());
        assertThrows(VerificationRequiredException.class, () -> taskService.markComplete(created.getId()));
    }

    @Test
    @DisplayName("Assessment history and verification status survive database close and reopen")
    void testAssessmentHistoryPersistenceAcrossRestart() throws Exception {
        AIAssessmentService assessmentService = buildAssessmentService((sys, usr) -> mockQuestionsJson(5, "Persist"));

        Task task = taskService.createTask(new Task("Complete Mathematics Chapter 4"));
        Assessment a = assessmentService.createAssessmentForTask(task.getId());
        assessmentService.submitAssessment(a.getId(), buildAnswers(a, 3));

        dbManager.close();

        DatabaseManager reopenedDb = new DatabaseManager("jdbc:sqlite:" + dbFile.getAbsolutePath());
        AssessmentRepository reopenedAssessmentRepo = new AssessmentRepository(reopenedDb);
        TaskVerificationRepository reopenedVerRepo = new TaskVerificationRepository(reopenedDb);

        List<Assessment> history = reopenedAssessmentRepo.findByTaskId(task.getId());
        assertEquals(1, history.size());
        assertEquals(5, history.get(0).getQuestions().size());
        assertEquals(5, history.get(0).getAnswers().size());
        assertTrue(history.get(0).isPassed());

        TaskVerification ver = reopenedVerRepo.findByTaskId(task.getId()).orElseThrow();
        assertEquals(VerificationStatus.VERIFIED, ver.getVerificationStatus());
        reopenedDb.close();
    }

    @Test
    @DisplayName("AI API failures never authorize completion")
    void testAIApiFailureNeverCompletesTask() throws SQLException {
        Task task = taskService.createTask(new Task("Prepare Economics Exam"));

        AIAssessmentService failingService = buildAssessmentService((sys, usr) -> {
            throw new AIServiceException(AIServiceException.ErrorType.TIMEOUT, "Timed out");
        });

        assertThrows(AIServiceException.class, () -> failingService.createAssessmentForTask(task.getId()));
        Task persisted = taskRepository.findById(task.getId()).orElseThrow();
        assertEquals(TaskStatus.TODO, persisted.getStatus());
        assertFalse(verificationService.isTaskVerifiedForCurrentContent(task.getId()));
    }

    @Test
    @DisplayName("Transaction failure rolls back verification and prevents task completion")
    void testTransactionFailureRollback() throws Exception {
        AIAssessmentService assessmentService = buildAssessmentService((sys, usr) -> mockQuestionsJson(5, "TxRollback"));
        Task task = taskService.createTask(new Task("Physics Assignment"));
        Assessment assessment = assessmentService.createAssessmentForTask(task.getId());

        // Introduce a SQLite trigger that forces failure when updating task_verifications
        Connection conn = dbManager.getConnection();
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                CREATE TRIGGER fail_verification_write
                BEFORE INSERT ON task_verifications
                BEGIN
                    SELECT RAISE(ABORT, 'Simulated transaction failure');
                END;
            """);
        }

        assertThrows(SQLException.class, () ->
                assessmentService.submitAssessment(assessment.getId(), buildAnswers(assessment, 5))
        );

        // Verify rollback left task incomplete and assessment still IN_PROGRESS
        Task afterRollback = taskRepository.findById(task.getId()).orElseThrow();
        assertEquals(TaskStatus.TODO, afterRollback.getStatus());
        assertNull(afterRollback.getCompletedAt());
        assertEquals(AssessmentStatus.IN_PROGRESS,
                assessmentRepository.findByIdWithDetails(assessment.getId()).orElseThrow().getStatus());
    }
}
