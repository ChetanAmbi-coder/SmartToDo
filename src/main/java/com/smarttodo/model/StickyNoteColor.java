package com.smarttodo.model;

/**
 * Color palette for Sticky Notes, inspired by modern desktop Sticky Notes apps.
 */
public enum StickyNoteColor {
    YELLOW("Amber", "#F59E0B", "rgba(245, 158, 11, 0.16)"),
    BLUE("Ocean", "#3B82F6", "rgba(59, 130, 246, 0.16)"),
    GREEN("Mint", "#10B981", "rgba(16, 185, 129, 0.16)"),
    PURPLE("Lavender", "#8B5CF6", "rgba(139, 92, 246, 0.16)"),
    PINK("Rose", "#EC4899", "rgba(236, 72, 153, 0.16)"),
    SLATE("Graphite", "#64748B", "rgba(100, 116, 139, 0.18)");

    private final String displayName;
    private final String accentHex;
    private final String surfaceRgba;

    StickyNoteColor(String displayName, String accentHex, String surfaceRgba) {
        this.displayName = displayName;
        this.accentHex = accentHex;
        this.surfaceRgba = surfaceRgba;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAccentHex() {
        return accentHex;
    }

    public String getSurfaceRgba() {
        return surfaceRgba;
    }

    public static StickyNoteColor fromString(String value) {
        if (value == null || value.isBlank()) {
            return YELLOW;
        }
        try {
            return StickyNoteColor.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return YELLOW;
        }
    }
}
