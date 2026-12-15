package com.smarttodo.service;

import com.smarttodo.model.StickyNote;
import com.smarttodo.model.StickyNoteColor;
import com.smarttodo.repository.StickyNoteRepository;
import com.smarttodo.util.ValidationException;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Manages Sticky Notes lifecycle, validation, pinning, colors, search, and UI change listeners.
 */
public class StickyNoteService {
    public interface StickyNoteChangeListener {
        void onStickyNotesChanged();
    }

    private final StickyNoteRepository repository;
    private final List<StickyNoteChangeListener> listeners = new CopyOnWriteArrayList<>();

    public StickyNoteService(StickyNoteRepository repository) {
        this.repository = repository;
    }

    public void addListener(StickyNoteChangeListener listener) {
        listeners.add(listener);
    }

    public void removeListener(StickyNoteChangeListener listener) {
        listeners.remove(listener);
    }

    public void notifyChange() {
        for (StickyNoteChangeListener listener : listeners) {
            try {
                listener.onStickyNotesChanged();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public StickyNote createNote(StickyNote note) throws SQLException {
        validateNote(note);
        StickyNote created = repository.create(note);
        notifyChange();
        return created;
    }

    public void updateNote(StickyNote note) throws SQLException {
        validateNote(note);
        repository.update(note);
        notifyChange();
    }

    public void deleteNote(long id) throws SQLException {
        repository.delete(id);
        notifyChange();
    }

    public void togglePin(long id) throws SQLException {
        Optional<StickyNote> opt = repository.findById(id);
        if (opt.isPresent()) {
            StickyNote note = opt.get();
            note.setPinned(!note.isPinned());
            repository.update(note);
            notifyChange();
        }
    }

    public void changeColor(long id, StickyNoteColor color) throws SQLException {
        Optional<StickyNote> opt = repository.findById(id);
        if (opt.isPresent()) {
            StickyNote note = opt.get();
            note.setColor(color);
            repository.update(note);
            notifyChange();
        }
    }

    public List<StickyNote> getAllNotes() throws SQLException {
        return repository.findAll();
    }

    public List<StickyNote> searchNotes(String query, StickyNoteColor colorFilter) throws SQLException {
        return repository.search(query, colorFilter);
    }

    public Optional<StickyNote> getNoteById(long id) throws SQLException {
        return repository.findById(id);
    }

    public int countAll() throws SQLException {
        return repository.countAll();
    }

    private void validateNote(StickyNote note) {
        if (note == null) {
            throw new ValidationException("Sticky note cannot be null.");
        }
        String title = note.getTitle() != null ? note.getTitle().trim() : "";
        String content = note.getContent() != null ? note.getContent().trim() : "";
        if (title.isEmpty() && content.isEmpty()) {
            throw new ValidationException("Sticky note must have a title or note content.");
        }
    }
}
