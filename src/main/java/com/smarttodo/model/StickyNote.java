package com.smarttodo.model;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Represents a persistent desktop-style sticky note with color, pin state, and optional task link.
 */
public class StickyNote {
    private Long id;
    private String title;
    private String content;
    private StickyNoteColor color = StickyNoteColor.YELLOW;
    private boolean pinned;
    private Long linkedTaskId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public StickyNote() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public StickyNote(String title, String content, StickyNoteColor color) {
        this();
        this.title = title;
        this.content = content != null ? content : "";
        this.color = color != null ? color : StickyNoteColor.YELLOW;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content != null ? content : "";
    }

    public StickyNoteColor getColor() {
        return color;
    }

    public void setColor(StickyNoteColor color) {
        this.color = color != null ? color : StickyNoteColor.YELLOW;
    }

    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    public Long getLinkedTaskId() {
        return linkedTaskId;
    }

    public void setLinkedTaskId(Long linkedTaskId) {
        this.linkedTaskId = linkedTaskId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        StickyNote that = (StickyNote) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
