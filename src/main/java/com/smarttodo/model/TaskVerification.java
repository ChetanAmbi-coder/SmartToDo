package com.smarttodo.model;

import java.time.LocalDateTime;

/**
 * Persists the authoritative Kinetra AI verification record for a task.
 */
public class TaskVerification {
    private Long id;
    private Long taskId;
    private Long assessmentId;
    private VerificationStatus verificationStatus = VerificationStatus.UNVERIFIED;
    private String verifiedContentHash;
    private LocalDateTime verifiedAt;
    private LocalDateTime updatedAt;

    public TaskVerification() {
        this.updatedAt = LocalDateTime.now();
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

    public Long getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(Long assessmentId) {
        this.assessmentId = assessmentId;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public void setVerificationStatus(VerificationStatus verificationStatus) {
        this.verificationStatus = verificationStatus != null ? verificationStatus : VerificationStatus.UNVERIFIED;
    }

    public String getVerifiedContentHash() {
        return verifiedContentHash;
    }

    public void setVerifiedContentHash(String verifiedContentHash) {
        this.verifiedContentHash = verifiedContentHash;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
