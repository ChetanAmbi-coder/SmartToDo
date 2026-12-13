package com.smarttodo.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a Kinetra AI knowledge-verification assessment attempt for a task.
 */
public class Assessment {
    private Long id;
    private Long taskId;
    private int attemptNumber;
    private int totalQuestions;
    private int correctAnswers;
    private double scorePercentage;
    private boolean passed;
    private AssessmentStatus status = AssessmentStatus.IN_PROGRESS;
    private String learningSuggestions;
    private String taskContentHash;
    private LocalDateTime createdAt;
    private LocalDateTime submittedAt;

    private List<AssessmentQuestion> questions = new ArrayList<>();
    private List<AssessmentAnswer> answers = new ArrayList<>();

    public Assessment() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public void setTaskId(Long taskId) {
        this.taskId = taskId;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public void setAttemptNumber(int attemptNumber) {
        this.attemptNumber = attemptNumber;
    }

    public int getTotalQuestions() {
        return totalQuestions;
    }

    public void setTotalQuestions(int totalQuestions) {
        this.totalQuestions = totalQuestions;
    }

    public int getCorrectAnswers() {
        return correctAnswers;
    }

    public void setCorrectAnswers(int correctAnswers) {
        this.correctAnswers = correctAnswers;
    }

    public double getScorePercentage() {
        return scorePercentage;
    }

    public void setScorePercentage(double scorePercentage) {
        this.scorePercentage = scorePercentage;
    }

    public boolean isPassed() {
        return passed;
    }

    public void setPassed(boolean passed) {
        this.passed = passed;
    }

    public AssessmentStatus getStatus() {
        return status;
    }

    public void setStatus(AssessmentStatus status) {
        this.status = status != null ? status : AssessmentStatus.IN_PROGRESS;
    }

    public String getLearningSuggestions() {
        return learningSuggestions;
    }

    public void setLearningSuggestions(String learningSuggestions) {
        this.learningSuggestions = learningSuggestions;
    }

    public String getTaskContentHash() {
        return taskContentHash;
    }

    public void setTaskContentHash(String taskContentHash) {
        this.taskContentHash = taskContentHash;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public List<AssessmentQuestion> getQuestions() {
        return questions;
    }

    public void setQuestions(List<AssessmentQuestion> questions) {
        this.questions = questions != null ? questions : new ArrayList<>();
    }

    public List<AssessmentAnswer> getAnswers() {
        return answers;
    }

    public void setAnswers(List<AssessmentAnswer> answers) {
        this.answers = answers != null ? answers : new ArrayList<>();
    }
}
