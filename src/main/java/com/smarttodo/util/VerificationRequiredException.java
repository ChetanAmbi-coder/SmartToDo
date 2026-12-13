package com.smarttodo.util;

/**
 * Thrown when an operation attempts to complete a task without a valid Kinetra AI verification.
 */
public class VerificationRequiredException extends ValidationException {
    private final Long taskId;

    public VerificationRequiredException(Long taskId, String message) {
        super(message);
        this.taskId = taskId;
    }

    public Long getTaskId() {
        return taskId;
    }
}
