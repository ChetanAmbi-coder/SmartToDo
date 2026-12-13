package com.smarttodo.util;

import com.smarttodo.model.Task;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Computes a deterministic SHA-256 fingerprint of a task's learning-relevant content
 * (title, description, learning objective, and category) so material edits after
 * verification invalidate stale verifications.
 */
public final class TaskContentHasher {
    private TaskContentHasher() {
    }

    public static String computeHash(Task task) {
        if (task == null) {
            return "";
        }
        String normalized = String.join("|",
                normalize(task.getTitle()),
                normalize(task.getDescription()),
                normalize(task.getLearningObjective()),
                task.getCategoryId() != null ? String.valueOf(task.getCategoryId()) : ""
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static String normalize(String value) {
        if (value == null) return "";
        return value.trim().replaceAll("\\s+", " ");
    }
}
