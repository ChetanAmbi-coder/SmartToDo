package com.smarttodo.model;

/**
 * Lifecycle state of an individual Kinetra AI assessment attempt.
 */
public enum AssessmentStatus {
    IN_PROGRESS,
    SUBMITTED,
    ABANDONED;

    public static AssessmentStatus fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return IN_PROGRESS;
        }
        try {
            return AssessmentStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return IN_PROGRESS;
        }
    }
}
