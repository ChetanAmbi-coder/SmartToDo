package com.smarttodo;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.StickyNote;
import com.smarttodo.model.StickyNoteColor;
import com.smarttodo.model.Task;
import com.smarttodo.repository.StickyNoteRepository;
import com.smarttodo.service.StickyNoteService;
import com.smarttodo.service.TaskService;
import com.smarttodo.util.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class StickyNoteAndValidationTest {
    @TempDir
    Path tempDir;

    private File dbFile;
    private DatabaseManager dbManager;
    private StickyNoteService stickyNoteService;

    @BeforeEach
    void setUp() {
        dbFile = tempDir.resolve("test_stickynotes.db").toFile();
        dbManager = new DatabaseManager("jdbc:sqlite:" + dbFile.getAbsolutePath());
        stickyNoteService = new StickyNoteService(new StickyNoteRepository(dbManager));
    }

    @AfterEach
    void tearDown() {
        if (dbManager != null) {
            dbManager.close();
        }
    }

    @Test
    @DisplayName("Sticky notes support create, pin ordering, color switching, search, update, delete, and restart persistence")
    void testStickyNoteLifecycleAndPersistence() throws SQLException {
        StickyNote n1 = stickyNoteService.createNote(new StickyNote("OOP Notes", "Inheritance and polymorphism", StickyNoteColor.BLUE));
        StickyNote n2 = stickyNoteService.createNote(new StickyNote("Math Formulas", "Quadratic formula and derivatives", StickyNoteColor.YELLOW));

        assertNotNull(n1.getId());
        assertNotNull(n2.getId());
        assertEquals(2, stickyNoteService.countAll());

        // Pin n1 -> appears first
        stickyNoteService.togglePin(n1.getId());
        List<StickyNote> all = stickyNoteService.getAllNotes();
        assertTrue(all.get(0).isPinned());
        assertEquals(n1.getId(), all.get(0).getId());

        // Color change & search
        stickyNoteService.changeColor(n2.getId(), StickyNoteColor.GREEN);
        List<StickyNote> greenMatches = stickyNoteService.searchNotes("Quadratic", StickyNoteColor.GREEN);
        assertEquals(1, greenMatches.size());
        assertEquals(n2.getId(), greenMatches.get(0).getId());

        // Persistence across DB close/reopen
        dbManager.close();
        DatabaseManager reopened = new DatabaseManager("jdbc:sqlite:" + dbFile.getAbsolutePath());
        StickyNoteService reopenedSvc = new StickyNoteService(new StickyNoteRepository(reopened));
        assertEquals(2, reopenedSvc.countAll());
        assertTrue(reopenedSvc.getNoteById(n1.getId()).orElseThrow().isPinned());

        reopenedSvc.deleteNote(n2.getId());
        assertEquals(1, reopenedSvc.countAll());
        reopened.close();
    }

    @Test
    @DisplayName("Empty sticky note is rejected")
    void testEmptyStickyNoteRejected() {
        assertThrows(ValidationException.class, () -> stickyNoteService.createNote(new StickyNote("   ", "   ", StickyNoteColor.YELLOW)));
    }

    @Test
    @DisplayName("Strict title and description format validator enforces meaningful title and description")
    void testTitleAndDescriptionFormatValidation() {
        assertThrows(ValidationException.class, () -> TaskService.validateTitleAndDescriptionFormat("", "Valid description text here"));
        assertThrows(ValidationException.class, () -> TaskService.validateTitleAndDescriptionFormat("123", "Valid description text here"));
        assertThrows(ValidationException.class, () -> TaskService.validateTitleAndDescriptionFormat("Learn Java OOP", ""));
        assertThrows(ValidationException.class, () -> TaskService.validateTitleAndDescriptionFormat("Learn Java OOP", "short"));
        assertThrows(ValidationException.class, () -> TaskService.validateTitleAndDescriptionFormat("Learn Java OOP", "1234567890123"));

        assertDoesNotThrow(() -> TaskService.validateTitleAndDescriptionFormat(
                "Learn Java OOP",
                "Understand classes, objects, inheritance, polymorphism, and encapsulation."
        ));

        Task tTitleOnly = new Task("OOPS2");
        assertTrue(TaskService.hasValidTitle(tTitleOnly));
        assertFalse(TaskService.hasValidDescription(tTitleOnly));
    }
}
