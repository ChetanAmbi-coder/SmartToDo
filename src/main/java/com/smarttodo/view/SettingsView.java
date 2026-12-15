package com.smarttodo.view;

import com.smarttodo.config.AIConfig;
import com.smarttodo.config.ThemeManager;
import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.Priority;
import com.smarttodo.model.Project;
import com.smarttodo.model.Task;
import com.smarttodo.model.Theme;
import com.smarttodo.notification.NotificationManager;
import com.smarttodo.service.*;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;

public class SettingsView extends ScrollPane {
    private final SettingsService settingsService;
    private final ThemeManager themeManager;
    private final PomodoroService pomodoroService;
    private final TaskService taskService;
    private final ProjectService projectService;
    private final DatabaseManager databaseManager;
    private final AIConfig aiConfig;

    // Profile settings
    private final TextField profileNameField = new TextField();
    private final TextField profileRoleField = new TextField();
    private final Spinner<Integer> dailyGoalSpinner = new Spinner<>(1, 50, 5, 1);

    // Appearance & Time Format
    private final ToggleGroup themeGroup = new ToggleGroup();
    private final RadioButton darkRadio = new RadioButton("Dark Navy (Modern Slate)");
    private final RadioButton lightRadio = new RadioButton("Clean Light (Minimalist)");
    private final ComboBox<String> timeFormatCombo = new ComboBox<>();

    // Task Mode & Duration (Hours + Minutes)
    private final ComboBox<Priority> priorityCombo = new ComboBox<>();
    private final ComboBox<SettingsService.TaskMode> taskModeCombo = new ComboBox<>();
    private final Spinner<Integer> taskDefaultHoursSpinner = new Spinner<>(0, 24, 0, 1);
    private final Spinner<Integer> taskDefaultMinutesSpinner = new Spinner<>(0, 55, 30, 5);

    // Pomodoro Focus & Break Settings (Hours + Minutes)
    private final Spinner<Integer> focusHoursSpinner = new Spinner<>(0, 4, 0, 1);
    private final Spinner<Integer> focusMinutesSpinner = new Spinner<>(0, 59, 25, 5);
    private final Spinner<Integer> shortBreakSpinner = new Spinner<>(1, 30, 5, 1);
    private final Spinner<Integer> longBreakSpinner = new Spinner<>(5, 60, 15, 5);

    // Notifications
    private final CheckBox notificationsCheck = new CheckBox("Enable local desktop reminder notifications");
    private final CheckBox soundCheck = new CheckBox("Enable notification sound cues");

    public SettingsView(SettingsService settingsService,
                        ThemeManager themeManager,
                        PomodoroService pomodoroService,
                        TaskService taskService,
                        ProjectService projectService,
                        DatabaseManager databaseManager) {
        this(settingsService, themeManager, pomodoroService, taskService, projectService, databaseManager, new AIConfig());
    }

    public SettingsView(SettingsService settingsService,
                        ThemeManager themeManager,
                        PomodoroService pomodoroService,
                        TaskService taskService,
                        ProjectService projectService,
                        DatabaseManager databaseManager,
                        AIConfig aiConfig) {
        this.settingsService = settingsService;
        this.themeManager = themeManager;
        this.pomodoroService = pomodoroService;
        this.taskService = taskService;
        this.projectService = projectService;
        this.databaseManager = databaseManager;
        this.aiConfig = aiConfig != null ? aiConfig : new AIConfig();

        setFitToWidth(true);
        setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        VBox content = new VBox(24);
        content.setPadding(new Insets(24));
        content.setMaxWidth(760);

        // Header
        Label headerTitle = new Label("Preferences & Settings");
        headerTitle.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");
        Label headerSubtitle = new Label("Manage your profile, light/dark mode, task mode, hour & minute defaults, timers, and Kinetra AI.");
        headerSubtitle.setStyle("-fx-font-size: 13px; -fx-text-fill: -color-text-muted;");
        VBox headerBox = new VBox(4, headerTitle, headerSubtitle);

        // Section 1: Profile Settings
        VBox profileCard = new VBox(12);
        profileCard.getStyleClass().add("card");
        Label profileTitle = new Label("👤 Profile Settings");
        profileTitle.getStyleClass().add("card-title");

        profileNameField.setPromptText("Enter your display name (e.g., Alex)");
        profileNameField.setText(settingsService.getProfileName());
        profileNameField.setPrefWidth(260);

        profileRoleField.setPromptText("Study track or role (e.g., CS Student, Product Manager)");
        profileRoleField.setText(settingsService.getProfileRole());
        profileRoleField.setPrefWidth(260);

        dailyGoalSpinner.getValueFactory().setValue(settingsService.getDailyTaskGoal());
        dailyGoalSpinner.setPrefWidth(90);

        Button saveProfileBtn = new Button("Save Profile");
        saveProfileBtn.getStyleClass().add("btn-primary");
        saveProfileBtn.setOnAction(e -> saveProfileSettings());

        GridPane profileGrid = new GridPane();
        profileGrid.setHgap(14);
        profileGrid.setVgap(10);
        profileGrid.add(new Label("Display Name:"), 0, 0);
        profileGrid.add(profileNameField, 1, 0);
        profileGrid.add(new Label("Role / Learning Focus:"), 0, 1);
        profileGrid.add(profileRoleField, 1, 1);
        profileGrid.add(new Label("Daily Completed Goal:"), 0, 2);
        HBox goalBox = new HBox(10, dailyGoalSpinner, new Label("tasks / day"));
        goalBox.setAlignment(Pos.CENTER_LEFT);
        profileGrid.add(goalBox, 1, 2);

        HBox profileActions = new HBox(saveProfileBtn);
        profileActions.setAlignment(Pos.CENTER_RIGHT);
        profileCard.getChildren().addAll(profileTitle, profileGrid, profileActions);

        // Section 2: Appearance & Time Display Mode
        VBox themeCard = new VBox(12);
        themeCard.getStyleClass().add("card");
        Label themeTitle = new Label("🎨 Appearance & Time Mode");
        themeTitle.getStyleClass().add("card-title");

        darkRadio.setToggleGroup(themeGroup);
        lightRadio.setToggleGroup(themeGroup);
        syncThemeRadios(themeManager.getCurrentTheme());

        themeGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == darkRadio && themeManager.getCurrentTheme() != Theme.DARK) {
                themeManager.setTheme(Theme.DARK);
            } else if (newVal == lightRadio && themeManager.getCurrentTheme() != Theme.LIGHT) {
                themeManager.setTheme(Theme.LIGHT);
            }
        });
        themeManager.addListener(theme -> Platform.runLater(() -> syncThemeRadios(theme)));

        HBox radioBox = new HBox(20, darkRadio, lightRadio);

        timeFormatCombo.setItems(FXCollections.observableArrayList("24-Hour (14:30)", "12-Hour (02:30 PM)"));
        timeFormatCombo.getSelectionModel().select("12H".equals(settingsService.getTimeFormat()) ? 1 : 0);
        timeFormatCombo.setOnAction(e -> {
            try {
                String fmt = timeFormatCombo.getSelectionModel().getSelectedIndex() == 1 ? "12H" : "24H";
                settingsService.setTimeFormat(fmt);
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });
        HBox timeFmtRow = new HBox(12, new Label("Clock Display Format:"), timeFormatCombo);
        timeFmtRow.setAlignment(Pos.CENTER_LEFT);

        themeCard.getChildren().addAll(themeTitle, radioBox, timeFmtRow);

        // Section 3: Task Mode & Duration Defaults (Hours & Minutes)
        VBox defaultsCard = new VBox(12);
        defaultsCard.getStyleClass().add("card");
        Label defTitle = new Label("⚡ Task Mode & Duration Settings");
        defTitle.getStyleClass().add("card-title");

        priorityCombo.setItems(FXCollections.observableArrayList(Priority.values()));
        priorityCombo.setValue(settingsService.getDefaultPriority());
        priorityCombo.setOnAction(e -> {
            try {
                settingsService.setDefaultPriority(priorityCombo.getValue());
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });

        taskModeCombo.setItems(FXCollections.observableArrayList(SettingsService.TaskMode.values()));
        taskModeCombo.setValue(settingsService.getDefaultTaskMode());
        taskModeCombo.setOnAction(e -> {
            try {
                settingsService.setDefaultTaskMode(taskModeCombo.getValue());
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });

        int defaultTotalMins = settingsService.getDefaultTaskDurationMinutes();
        taskDefaultHoursSpinner.getValueFactory().setValue(defaultTotalMins / 60);
        taskDefaultMinutesSpinner.getValueFactory().setValue((defaultTotalMins % 60 / 5) * 5);
        taskDefaultHoursSpinner.setPrefWidth(80);
        taskDefaultMinutesSpinner.setPrefWidth(80);
        taskDefaultHoursSpinner.valueProperty().addListener((obs, o, n) -> saveDefaultTaskDuration());
        taskDefaultMinutesSpinner.valueProperty().addListener((obs, o, n) -> saveDefaultTaskDuration());

        GridPane taskDefaultsGrid = new GridPane();
        taskDefaultsGrid.setHgap(14);
        taskDefaultsGrid.setVgap(10);
        taskDefaultsGrid.add(new Label("Default Task Mode:"), 0, 0);
        taskDefaultsGrid.add(taskModeCombo, 1, 0);
        taskDefaultsGrid.add(new Label("Default Priority:"), 0, 1);
        taskDefaultsGrid.add(priorityCombo, 1, 1);
        taskDefaultsGrid.add(new Label("Default Task Duration:"), 0, 2);
        HBox taskDurBox = new HBox(8, taskDefaultHoursSpinner, new Label("hr"), taskDefaultMinutesSpinner, new Label("min"));
        taskDurBox.setAlignment(Pos.CENTER_LEFT);
        taskDefaultsGrid.add(taskDurBox, 1, 2);

        defaultsCard.getChildren().addAll(defTitle, taskDefaultsGrid);

        // Section 4: Pomodoro Focus & Break Settings (Hours & Minutes)
        VBox pomoCard = new VBox(12);
        pomoCard.getStyleClass().add("card");
        Label pomoTitle = new Label("⏱ Focus Timer Intervals (Hours & Minutes)");
        pomoTitle.getStyleClass().add("card-title");

        int focusTotalMins = settingsService.getPomodoroFocusMinutes();
        focusHoursSpinner.getValueFactory().setValue(focusTotalMins / 60);
        focusMinutesSpinner.getValueFactory().setValue(focusTotalMins % 60);
        shortBreakSpinner.getValueFactory().setValue(settingsService.getPomodoroShortBreakMinutes());
        longBreakSpinner.getValueFactory().setValue(settingsService.getPomodoroLongBreakMinutes());

        focusHoursSpinner.setPrefWidth(80);
        focusMinutesSpinner.setPrefWidth(80);
        shortBreakSpinner.setPrefWidth(80);
        longBreakSpinner.setPrefWidth(80);

        focusHoursSpinner.valueProperty().addListener((obs, oldVal, newVal) -> savePomoSettings());
        focusMinutesSpinner.valueProperty().addListener((obs, oldVal, newVal) -> savePomoSettings());
        shortBreakSpinner.valueProperty().addListener((obs, oldVal, newVal) -> savePomoSettings());
        longBreakSpinner.valueProperty().addListener((obs, oldVal, newVal) -> savePomoSettings());

        GridPane pomoGrid = new GridPane();
        pomoGrid.setHgap(14);
        pomoGrid.setVgap(10);
        pomoGrid.add(new Label("Focus Duration:"), 0, 0);
        HBox focusDurBox = new HBox(8, focusHoursSpinner, new Label("hr"), focusMinutesSpinner, new Label("min"));
        focusDurBox.setAlignment(Pos.CENTER_LEFT);
        pomoGrid.add(focusDurBox, 1, 0);

        pomoGrid.add(new Label("Short Break:"), 0, 1);
        HBox sbBox = new HBox(8, shortBreakSpinner, new Label("min"));
        sbBox.setAlignment(Pos.CENTER_LEFT);
        pomoGrid.add(sbBox, 1, 1);

        pomoGrid.add(new Label("Long Break:"), 0, 2);
        HBox lbBox = new HBox(8, longBreakSpinner, new Label("min"));
        lbBox.setAlignment(Pos.CENTER_LEFT);
        pomoGrid.add(lbBox, 1, 2);

        pomoCard.getChildren().addAll(pomoTitle, pomoGrid);

        // Section 5: Notifications
        VBox notifCard = new VBox(12);
        notifCard.getStyleClass().add("card");
        Label notifTitle = new Label("🔔 Notifications & Reminders");
        notifTitle.getStyleClass().add("card-title");

        notificationsCheck.setSelected(settingsService.isNotificationsEnabled());
        notificationsCheck.setOnAction(e -> {
            try {
                settingsService.setNotificationsEnabled(notificationsCheck.isSelected());
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });

        soundCheck.setSelected(settingsService.isSoundEnabled());
        soundCheck.setOnAction(e -> {
            try {
                settingsService.setSoundEnabled(soundCheck.isSelected());
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });

        notifCard.getChildren().addAll(notifTitle, notificationsCheck, soundCheck);

        // Section 6: Database & Sample Data
        VBox storageCard = new VBox(12);
        storageCard.getStyleClass().add("card");
        Label storageTitle = new Label("💾 Persistent Storage");
        storageTitle.getStyleClass().add("card-title");

        Label dbPathLabel = new Label("Database location: " + databaseManager.getDbUrl());
        dbPathLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-family: monospace; -fx-font-size: 11px;");

        HBox sampleBox = new HBox(12);
        sampleBox.setAlignment(Pos.CENTER_LEFT);
        Button seedBtn = new Button("Load Sample Data");
        seedBtn.getStyleClass().add("btn-secondary");
        seedBtn.setOnAction(e -> seedSampleData());

        Label seedNote = new Label("Populates realistic projects, categories, and tasks for demonstration.");
        seedNote.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11px;");
        sampleBox.getChildren().addAll(seedBtn, seedNote);

        storageCard.getChildren().addAll(storageTitle, dbPathLabel, sampleBox);

        // Section 7: Kinetra AI Provider Status (read-only from environment variables; secrets never stored in SQLite)
        VBox aiCard = new VBox(10);
        aiCard.getStyleClass().add("card");
        Label aiTitle = new Label("🧠 Kinetra AI Engine Configuration");
        aiTitle.getStyleClass().add("card-title");

        Label aiStatusLabel = new Label(aiConfig.getConfigurationSummary());
        aiStatusLabel.setStyle("-fx-font-weight: 600; -fx-text-fill: " +
                (aiConfig.isConfigured() ? "-color-success;" : "-color-warning;"));

        Label aiEnvHint = new Label(
                "Configured securely via environment variables (API keys are never stored in SQLite):\n" +
                "• KINETRA_AI_PROVIDER (openai | gemini)  • KINETRA_AI_API_KEY (or OPENAI_API_KEY / GEMINI_API_KEY)\n" +
                "• KINETRA_AI_MODEL  • KINETRA_AI_BASE_URL  • KINETRA_AI_TIMEOUT_SECONDS"
        );
        aiEnvHint.setWrapText(true);
        aiEnvHint.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11px;");
        aiCard.getChildren().addAll(aiTitle, aiStatusLabel, aiEnvHint);

        content.getChildren().addAll(
                headerBox, profileCard, themeCard, defaultsCard, pomoCard, notifCard, storageCard, aiCard
        );
        setContent(content);
    }

    private void syncThemeRadios(Theme theme) {
        if (theme == Theme.LIGHT) {
            lightRadio.setSelected(true);
        } else {
            darkRadio.setSelected(true);
        }
    }

    private void saveProfileSettings() {
        try {
            settingsService.setProfileName(profileNameField.getText());
            settingsService.setProfileRole(profileRoleField.getText());
            settingsService.setDailyTaskGoal(dailyGoalSpinner.getValue());
            NotificationManager.getInstance().showNotification(
                    "Profile Updated",
                    "Your profile settings have been saved.",
                    com.smarttodo.components.ToastNotification.Type.SUCCESS
            );
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void saveDefaultTaskDuration() {
        try {
            int totalMins = (taskDefaultHoursSpinner.getValue() * 60) + taskDefaultMinutesSpinner.getValue();
            settingsService.setDefaultTaskDurationMinutes(totalMins);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void savePomoSettings() {
        try {
            int focus = Math.max(1, (focusHoursSpinner.getValue() * 60) + focusMinutesSpinner.getValue());
            int sBreak = shortBreakSpinner.getValue();
            int lBreak = longBreakSpinner.getValue();
            settingsService.setPomodoroFocusMinutes(focus);
            settingsService.setPomodoroShortBreakMinutes(sBreak);
            settingsService.setPomodoroLongBreakMinutes(lBreak);
            pomodoroService.setDurations(focus, sBreak, lBreak);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void seedSampleData() {
        try {
            Project proj1 = projectService.createProject(new Project("Product Launch Q1", "Deliver core features for v1.0 release", "#3B82F6", "rocket"));
            Project proj2 = projectService.createProject(new Project("Health & Fitness", "Daily workouts and marathon preparation", "#10B981", "heart"));

            LocalDate today = LocalDate.now();

            Task t1 = new Task("Finalize API specification & database migrations");
            t1.setDescription("Review SQLite foreign keys, indexes, and write unit tests.");
            t1.setPriority(Priority.CRITICAL);
            t1.setImportant(true);
            t1.setDueDate(today.minusDays(1));
            t1.setDueTime(LocalTime.of(16, 0));
            t1.setProjectId(proj1.getId());
            t1.setEstimatedDuration(60);
            taskService.createTask(t1);

            Task t2 = new Task("Sprint planning meeting with architecture team");
            t2.setDescription("Align on priority recommendation algorithm and UI layout.");
            t2.setPriority(Priority.HIGH);
            t2.setImportant(true);
            t2.setDueDate(today);
            t2.setDueTime(LocalTime.of(15, 30));
            t2.setInMyDay(true);
            t2.setProjectId(proj1.getId());
            t2.setEstimatedDuration(45);
            taskService.createTask(t2);

            Task t3 = new Task("5km Morning tempo run");
            t3.setDescription("Complete interval pacing warm-up, 5km steady tempo run, and post-run hydration.");
            t3.setPriority(Priority.MEDIUM);
            t3.setDueDate(today.plusDays(1));
            t3.setDueTime(LocalTime.of(7, 0));
            t3.setProjectId(proj2.getId());
            t3.setEstimatedDuration(30);
            taskService.createTask(t3);

            Task t4 = new Task("Review customer feedback and survey results");
            t4.setDescription("Analyze NPS survey responses, categorize top user pain points, and summarize action items.");
            t4.setPriority(Priority.LOW);
            t4.setDueDate(today.plusDays(3));
            t4.setEstimatedDuration(45);
            taskService.createTask(t4);

            taskService.notifyChange();

            NotificationManager.getInstance().showNotification(
                    "Sample Data Added",
                    "Realistic projects and tasks have been added to your database.",
                    com.smarttodo.components.ToastNotification.Type.SUCCESS
            );
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
