package com.smarttodo.model;

/**
 * Tracks the Kinetra AI knowledge-verification state for a task.
 */
public enum VerificationStatus {
    UNVERIFIED("Awaiting Verification", "#94A3B8"),
    VERIFIED("Verified", "#10B981"),
    FAILED("Attempt Failed", "#EF4444"),
    INVALIDATED("Re-verification Required", "#F59E0B");

    private final String displayName;
    private final String colorHex;

    VerificationStatus(String displayName, String colorHex) {
        this.displayName = displayName;
        this.colorHex = colorHex;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public static VerificationStatus fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return UNVERIFIED;
        }
        try {
            return VerificationStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return UNVERIFIED;
        }
    }
}
