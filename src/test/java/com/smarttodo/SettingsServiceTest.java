package com.smarttodo;

import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.Priority;
import com.smarttodo.model.Theme;
import com.smarttodo.repository.SettingsRepository;
import com.smarttodo.service.SettingsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class SettingsServiceTest {
    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Profile, task mode, duration (hours/minutes), time format, and theme persist across restarts")
    void testSettingsPersistenceAndListeners() throws SQLException {
        File dbFile = tempDir.resolve("test_settings.db").toFile();
        String url = "jdbc:sqlite:" + dbFile.getAbsolutePath();

        DatabaseManager db1 = new DatabaseManager(url);
        SettingsService svc1 = new SettingsService(new SettingsRepository(db1));

        AtomicInteger listenerCalls = new AtomicInteger(0);
        svc1.addListener(listenerCalls::incrementAndGet);

        svc1.setProfileName("Harish");
        svc1.setProfileRole("Java & AI Developer");
        svc1.setDailyTaskGoal(8);
        svc1.setTheme(Theme.LIGHT);
        svc1.setDefaultPriority(Priority.HIGH);
        svc1.setDefaultTaskMode(SettingsService.TaskMode.MY_DAY);
        svc1.setDefaultTaskDurationMinutes(90); // 1 hr 30 min
        svc1.setTimeFormat("12H");
        svc1.setPomodoroFocusMinutes(75); // 1 hr 15 min
        svc1.setPomodoroShortBreakMinutes(10);
        svc1.setPomodoroLongBreakMinutes(20);

        assertEquals(11, listenerCalls.get());
        db1.close();

        // Reopen DB to verify SQLite persistence
        DatabaseManager db2 = new DatabaseManager(url);
        SettingsService svc2 = new SettingsService(new SettingsRepository(db2));
        assertEquals("Harish", svc2.getProfileName());
        assertEquals("Java & AI Developer", svc2.getProfileRole());
        assertEquals(8, svc2.getDailyTaskGoal());
        assertEquals(Theme.LIGHT, svc2.getTheme());
        assertEquals(Priority.HIGH, svc2.getDefaultPriority());
        assertEquals(SettingsService.TaskMode.MY_DAY, svc2.getDefaultTaskMode());
        assertEquals(90, svc2.getDefaultTaskDurationMinutes());
        assertEquals("12H", svc2.getTimeFormat());
        assertEquals(75, svc2.getPomodoroFocusMinutes());
        assertEquals(10, svc2.getPomodoroShortBreakMinutes());
        assertEquals(20, svc2.getPomodoroLongBreakMinutes());
        db2.close();
    }
}
