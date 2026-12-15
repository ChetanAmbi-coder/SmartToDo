package com.smarttodo.service;

import com.smarttodo.model.Priority;
import com.smarttodo.model.Theme;
import com.smarttodo.repository.SettingsRepository;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class SettingsService {
    public enum TaskMode {
        STANDARD("Standard (To Do)"),
        IN_PROGRESS("Active Study (In Progress)"),
        MY_DAY("Daily Focus (Auto-add to My Day)");

        private final String displayName;

        TaskMode(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }

        public static TaskMode fromString(String value) {
            if (value == null || value.isBlank()) return STANDARD;
            try {
                return TaskMode.valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return STANDARD;
            }
        }
    }

    private final SettingsRepository settingsRepository;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public SettingsService(SettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    private void notifyListeners() {
        for (Runnable r : listeners) {
            try {
                r.run();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public Theme getTheme() {
        try {
            return Theme.fromString(settingsRepository.get("theme", "DARK"));
        } catch (SQLException e) {
            return Theme.DARK;
        }
    }

    public void setTheme(Theme theme) throws SQLException {
        settingsRepository.set("theme", theme.name());
        notifyListeners();
    }

    public String getProfileName() {
        try {
            return settingsRepository.get("profile_name", "");
        } catch (SQLException e) {
            return "";
        }
    }

    public void setProfileName(String name) throws SQLException {
        settingsRepository.set("profile_name", name != null ? name.trim() : "");
        notifyListeners();
    }

    public String getProfileRole() {
        try {
            return settingsRepository.get("profile_role", "");
        } catch (SQLException e) {
            return "";
        }
    }

    public void setProfileRole(String role) throws SQLException {
        settingsRepository.set("profile_role", role != null ? role.trim() : "");
        notifyListeners();
    }

    public int getDailyTaskGoal() {
        try {
            return Math.max(1, Integer.parseInt(settingsRepository.get("profile_daily_goal", "5")));
        } catch (Exception e) {
            return 5;
        }
    }

    public void setDailyTaskGoal(int goal) throws SQLException {
        settingsRepository.set("profile_daily_goal", String.valueOf(Math.max(1, Math.min(50, goal))));
        notifyListeners();
    }

    public Priority getDefaultPriority() {
        try {
            return Priority.fromString(settingsRepository.get("default_priority", "MEDIUM"));
        } catch (SQLException e) {
            return Priority.MEDIUM;
        }
    }

    public void setDefaultPriority(Priority priority) throws SQLException {
        settingsRepository.set("default_priority", priority.name());
        notifyListeners();
    }

    public TaskMode getDefaultTaskMode() {
        try {
            return TaskMode.fromString(settingsRepository.get("default_task_mode", "STANDARD"));
        } catch (SQLException e) {
            return TaskMode.STANDARD;
        }
    }

    public void setDefaultTaskMode(TaskMode mode) throws SQLException {
        settingsRepository.set("default_task_mode", (mode != null ? mode : TaskMode.STANDARD).name());
        notifyListeners();
    }

    public int getDefaultTaskDurationMinutes() {
        try {
            int mins = Integer.parseInt(settingsRepository.get("default_task_duration_minutes", "30"));
            return Math.max(0, Math.min(1440, mins));
        } catch (Exception e) {
            return 30;
        }
    }

    public void setDefaultTaskDurationMinutes(int minutes) throws SQLException {
        int clamped = Math.max(0, Math.min(1440, minutes));
        settingsRepository.set("default_task_duration_minutes", String.valueOf(clamped));
        notifyListeners();
    }

    public String getTimeFormat() {
        try {
            String fmt = settingsRepository.get("time_format", "24H");
            return "12H".equalsIgnoreCase(fmt) ? "12H" : "24H";
        } catch (SQLException e) {
            return "24H";
        }
    }

    public void setTimeFormat(String timeFormat) throws SQLException {
        settingsRepository.set("time_format", "12H".equalsIgnoreCase(timeFormat) ? "12H" : "24H");
        notifyListeners();
    }

    public int getPomodoroFocusMinutes() {
        try {
            return Integer.parseInt(settingsRepository.get("pomodoro_focus_minutes", "25"));
        } catch (Exception e) {
            return 25;
        }
    }

    public void setPomodoroFocusMinutes(int minutes) throws SQLException {
        settingsRepository.set("pomodoro_focus_minutes", String.valueOf(Math.max(1, minutes)));
        notifyListeners();
    }

    public int getPomodoroShortBreakMinutes() {
        try {
            return Integer.parseInt(settingsRepository.get("pomodoro_short_break_minutes", "5"));
        } catch (Exception e) {
            return 5;
        }
    }

    public void setPomodoroShortBreakMinutes(int minutes) throws SQLException {
        settingsRepository.set("pomodoro_short_break_minutes", String.valueOf(Math.max(1, minutes)));
        notifyListeners();
    }

    public int getPomodoroLongBreakMinutes() {
        try {
            return Integer.parseInt(settingsRepository.get("pomodoro_long_break_minutes", "15"));
        } catch (Exception e) {
            return 15;
        }
    }

    public void setPomodoroLongBreakMinutes(int minutes) throws SQLException {
        settingsRepository.set("pomodoro_long_break_minutes", String.valueOf(Math.max(1, minutes)));
        notifyListeners();
    }

    public boolean isNotificationsEnabled() {
        try {
            return Boolean.parseBoolean(settingsRepository.get("notifications_enabled", "true"));
        } catch (SQLException e) {
            return true;
        }
    }

    public void setNotificationsEnabled(boolean enabled) throws SQLException {
        settingsRepository.set("notifications_enabled", String.valueOf(enabled));
    }

    public boolean isSoundEnabled() {
        try {
            return Boolean.parseBoolean(settingsRepository.get("sound_enabled", "true"));
        } catch (SQLException e) {
            return true;
        }
    }

    public void setSoundEnabled(boolean enabled) throws SQLException {
        settingsRepository.set("sound_enabled", String.valueOf(enabled));
    }
}
