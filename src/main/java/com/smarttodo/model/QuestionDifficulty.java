package com.smarttodo.model;

/**
 * Difficulty classification for Kinetra AI assessment questions.
 */
public enum QuestionDifficulty {
    EASY("Easy", "#10B981"),
    MEDIUM("Medium", "#3B82F6"),
    HARD("Hard", "#8B5CF6");

    private final String displayName;
    private final String colorHex;

    QuestionDifficulty(String displayName, String colorHex) {
        this.displayName = displayName;
        this.colorHex = colorHex;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public static QuestionDifficulty fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return MEDIUM;
        }
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "EASY", "BASIC", "BEGINNER", "FOUNDATIONAL" -> EASY;
            case "HARD", "ADVANCED", "CHALLENGING", "EXPERT" -> HARD;
            default -> MEDIUM;
        };
    }
}
