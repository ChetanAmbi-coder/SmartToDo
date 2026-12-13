package com.smarttodo.service;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.*;
import com.smarttodo.repository.ReminderRepository;
import com.smarttodo.repository.TaskRepository;
import com.smarttodo.repository.TaskVerificationRepository;
import com.smarttodo.util.TaskContentHasher;
import com.smarttodo.util.VerificationRequiredException;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Centralized authority for Kinetra AI task verification and authorized task completion.
 * Ensures no UI screen, bulk action, or edit operation can complete an unverified task.
 */
public class TaskVerificationService {
    public static class BulkCompletionResult {
        private final List<Long> completedTaskIds = new ArrayList<>();
        private final List<Long> unverifiedTaskIds = new ArrayList<>();

        public List<Long> getCompletedTaskIds() {
            return completedTaskIds;
        }

        public List<Long> getUnverifiedTaskIds() {
            return unverifiedTaskIds;
        }

        public boolean allCompleted() {
            return unverifiedTaskIds.isEmpty();
        }
    }

    private final DatabaseManager databaseManager;
    private final TaskRepository taskRepository;
    private final TaskVerificationRepository verificationRepository;
    private final ReminderRepository reminderRepository;
    private TaskService taskService;

    public TaskVerificationService(DatabaseManager databaseManager,
                                   TaskRepository taskRepository,
                                   TaskVerificationRepository verificationRepository,
                                   ReminderRepository reminderRepository) {
        this.databaseManager = databaseManager;
        this.taskRepository = taskRepository;
        this.verificationRepository = verificationRepository;
        this.reminderRepository = reminderRepository;
    }

    public void attachTaskService(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * Returns true ONLY if the task has a VERIFIED record matching its current material content hash.
     */
    public boolean isTaskVerifiedForCurrentContent(long taskId) throws SQLException {
        Optional<Task> taskOpt = taskRepository.findById(taskId);
        if (taskOpt.isEmpty()) {
            return false;
        }
        Task task = taskOpt.get();
        Optional<TaskVerification> verOpt = verificationRepository.findByTaskId(taskId);
        if (verOpt.isEmpty()) {
            return false;
        }
        TaskVerification ver = verOpt.get();
        if (ver.getVerificationStatus() != VerificationStatus.VERIFIED) {
            return false;
        }
        String currentHash = TaskContentHasher.computeHash(task);
        return currentHash.equals(ver.getVerifiedContentHash());
    }

    public VerificationStatus getVerificationStatus(long taskId) throws SQLException {
        Optional<Task> taskOpt = taskRepository.findById(taskId);
        if (taskOpt.isEmpty()) {
            return VerificationStatus.UNVERIFIED;
        }
        Optional<TaskVerification> verOpt = verificationRepository.findByTaskId(taskId);
        if (verOpt.isEmpty()) {
            return VerificationStatus.UNVERIFIED;
        }
        TaskVerification ver = verOpt.get();
        if (ver.getVerificationStatus() == VerificationStatus.VERIFIED) {
            String currentHash = TaskContentHasher.computeHash(taskOpt.get());
            if (!currentHash.equals(ver.getVerifiedContentHash())) {
                return VerificationStatus.INVALIDATED;
            }
        }
        return ver.getVerificationStatus();
    }

    public Optional<TaskVerification> getVerificationRecord(long taskId) throws SQLException {
        return verificationRepository.findByTaskId(taskId);
    }

    /**
     * Authorizes and completes a task ONLY if it holds a valid Kinetra AI verification for its current content.
     */
    public void authorizeAndCompleteTask(long taskId) throws SQLException {
        Optional<Task> taskOpt = taskRepository.findById(taskId);
        if (taskOpt.isEmpty()) {
            throw new IllegalArgumentException("Task not found: " + taskId);
        }
        if (!isTaskVerifiedForCurrentContent(taskId)) {
            throw new VerificationRequiredException(taskId,
                    "Task \"" + taskOpt.get().getTitle() + "\" requires passing a Kinetra AI verification assessment before completion.");
        }
        performAuthorizedCompletion(taskOpt.get());
    }

    /**
     * Bulk completion guard: completes ONLY verified tasks and refuses to bypass unverified ones.
     */
    public BulkCompletionResult completeTasksBulk(List<Long> taskIds) throws SQLException {
        BulkCompletionResult result = new BulkCompletionResult();
        if (taskIds == null || taskIds.isEmpty()) {
            return result;
        }
        for (Long id : taskIds) {
            if (id == null) continue;
            if (isTaskVerifiedForCurrentContent(id)) {
                taskRepository.findById(id).ifPresent(task -> {
                    try {
                        performAuthorizedCompletion(task);
                        result.getCompletedTaskIds().add(id);
                    } catch (SQLException e) {
                        throw new RuntimeException(e);
                    }
                });
            } else {
                result.getUnverifiedTaskIds().add(id);
            }
        }
        return result;
    }

    /**
     * Records verification outcome and (if passed) completes the task within the caller's active SQLite transaction.
     */
    public void recordAssessmentOutcomeInTransaction(Connection conn,
                                                     Task task,
                                                     Assessment assessment) throws SQLException {
        TaskVerification verification = verificationRepository.findByTaskId(task.getId())
                .orElseGet(TaskVerification::new);
        verification.setTaskId(task.getId());
        verification.setAssessmentId(assessment.getId());

        if (assessment.isPassed()) {
            LocalDateTime now = LocalDateTime.now();
            verification.setVerificationStatus(VerificationStatus.VERIFIED);
            verification.setVerifiedContentHash(TaskContentHasher.computeHash(task));
            verification.setVerifiedAt(now);
            verificationRepository.upsert(conn, verification);

            boolean wasCompleted = task.getStatus() == TaskStatus.COMPLETED;
            task.setStatus(TaskStatus.COMPLETED);
            task.setCompletedAt(now);
            taskRepository.update(task);
            reminderRepository.deleteByTaskId(task.getId());

            if (!wasCompleted && task.getRepeatFrequency() != null && task.getRepeatFrequency() != RepeatFrequency.NONE) {
                createNextOccurrence(task);
            }
        } else {
            verification.setVerificationStatus(VerificationStatus.FAILED);
            verification.setVerifiedContentHash(null);
            verification.setVerifiedAt(null);
            verificationRepository.upsert(conn, verification);
            // Explicitly ensure failed verification NEVER completes the task
        }
    }

    /**
     * Re-evaluates verification when a task's title, description, learning objective, or category materially changes.
     */
    public boolean handlePotentialContentChange(Task previousTask, Task updatedTask) throws SQLException {
        if (previousTask == null || updatedTask == null || updatedTask.getId() == null) {
            return false;
        }
        String prevHash = TaskContentHasher.computeHash(previousTask);
        String nextHash = TaskContentHasher.computeHash(updatedTask);
        if (prevHash.equals(nextHash)) {
            return false;
        }

        Optional<TaskVerification> existingVer = verificationRepository.findByTaskId(updatedTask.getId());
        if (existingVer.isPresent() && existingVer.get().getVerificationStatus() == VerificationStatus.VERIFIED) {
            TaskVerification ver = existingVer.get();
            ver.setVerificationStatus(VerificationStatus.INVALIDATED);
            ver.setVerifiedAt(null);
            verificationRepository.upsert(ver);

            // A verified/completed task whose material content changed must be re-verified
            if (updatedTask.getStatus() == TaskStatus.COMPLETED || previousTask.getStatus() == TaskStatus.COMPLETED) {
                updatedTask.setStatus(TaskStatus.TODO);
                updatedTask.setCompletedAt(null);
            }
            return true;
        }
        return false;
    }

    private void performAuthorizedCompletion(Task task) throws SQLException {
        Connection conn = databaseManager.getConnection();
        boolean originalAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);
            boolean wasCompleted = task.getStatus() == TaskStatus.COMPLETED;
            task.setStatus(TaskStatus.COMPLETED);
            if (task.getCompletedAt() == null) {
                task.setCompletedAt(LocalDateTime.now());
            }
            taskRepository.update(task);
            reminderRepository.deleteByTaskId(task.getId());
            if (!wasCompleted && task.getRepeatFrequency() != null && task.getRepeatFrequency() != RepeatFrequency.NONE) {
                createNextOccurrence(task);
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }
        if (taskService != null) {
            taskService.notifyChange();
        }
    }

    private void createNextOccurrence(Task original) throws SQLException {
        Task next = new Task();
        next.setTitle(original.getTitle());
        next.setDescription(original.getDescription());
        next.setLearningObjective(original.getLearningObjective());
        next.setPriority(original.getPriority());
        next.setStatus(TaskStatus.TODO);
        next.setImportant(original.isImportant());
        next.setProjectId(original.getProjectId());
        next.setCategoryId(original.getCategoryId());
        next.setEstimatedDuration(original.getEstimatedDuration());
        next.setRepeatFrequency(original.getRepeatFrequency());
        next.setNotes(original.getNotes());

        LocalDate originalDue = original.getDueDate() != null ? original.getDueDate() : LocalDate.now();
        LocalDate nextDue = switch (original.getRepeatFrequency()) {
            case DAILY -> originalDue.plusDays(1);
            case WEEKLY -> originalDue.plusWeeks(1);
            case MONTHLY -> originalDue.plusMonths(1);
            default -> originalDue;
        };

        next.setDueDate(nextDue);
        next.setDueTime(original.getDueTime());
        if (original.getStartDate() != null) {
            long daysDiff = original.getDueDate() != null ?
                    java.time.temporal.ChronoUnit.DAYS.between(original.getStartDate(), original.getDueDate()) : 0;
            next.setStartDate(nextDue.minusDays(Math.max(0, daysDiff)));
        }
        taskRepository.create(next);
    }
}
