package com.smarttodo.ai;

/**
 * Typed exception for Kinetra AI provider, network, timeout, and validation errors.
 * Error messages never expose credentials or secret configuration values.
 */
public class AIServiceException extends Exception {
    public enum ErrorType {
        MISSING_API_KEY,
        AUTH_ERROR,
        RATE_LIMIT,
        TIMEOUT,
        NETWORK_ERROR,
        API_ERROR,
        INVALID_RESPONSE
    }

    private final ErrorType errorType;

    public AIServiceException(ErrorType errorType, String message) {
        super(message);
        this.errorType = errorType;
    }

    public AIServiceException(ErrorType errorType, String message, Throwable cause) {
        super(message, cause);
        this.errorType = errorType;
    }

    public ErrorType getErrorType() {
        return errorType;
    }
}
