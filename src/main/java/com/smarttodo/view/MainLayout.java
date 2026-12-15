package com.smarttodo.view;

import com.smarttodo.config.AIConfig;
import com.smarttodo.config.ThemeManager;
import com.smarttodo.database.DatabaseManager;
import com.smarttodo.model.StickyNote;
import com.smarttodo.model.Task;
import com.smarttodo.model.TaskStatus;
import com.smarttodo.notification.NotificationManager;
import com.smarttodo.repository.FocusSessionRepository;
import com.smarttodo.repository.TaskRepository;
import com.smarttodo.service.*;
import com.smarttodo.util.VerificationRequiredException;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

public class MainLayout extends StackPane {
    private final Stage primaryStage;
    private final DatabaseManager databaseManager;
    private final TaskService taskService;
    private final ProjectService projectService;
    private final CategoryService categoryService;
    private final MyDayService myDayService;
    private final AnalyticsService analyticsService;
    private final PomodoroService pomodoroService;
    private final SearchFilterService searchFilterService;
    private final SettingsService settingsService;
    private final ThemeManager themeManager;
    private final TaskRepository taskRepository;
    private final FocusSessionRepository focusSessionRepository;
    private final AIAssessmentService aiAssessmentService;
    private final TaskVerificationService taskVerificationService;
    private final AIConfig aiConfig;
    private final StickyNoteService stickyNoteService;

    private final BorderPane rootBorderPane = new BorderPane();
    private final SidebarView sidebarView;
    private final TopNavBar topNavBar;

    // View caches
    private DashboardView dashboardView;
    private MyDayView myDayView;
    private TaskListView inboxView;
    private TaskListView allTasksView;
    private TaskListView importantView;
    private TaskListView upcomingView;
    private TaskListView overdueView;
    private TaskListView completedView;
    private CalendarView calendarView;
    private ProjectsView projectsView;
    private StickyNotesView stickyNotesView;
    private FocusModeView focusModeView;
    private AnalyticsView analyticsView;
    private SettingsView settingsView;

    private SidebarView.NavItem currentNavItem = SidebarView.NavItem.DASHBOARD;

    public MainLayout(Stage primaryStage,
                      DatabaseManager databaseManager,
                      TaskService taskService,
                      ProjectService projectService,
                      CategoryService categoryService,
                      MyDayService myDayService,
                      AnalyticsService analyticsService,
                      PomodoroService pomodoroService,
                      SearchFilterService searchFilterService,
                      SettingsService settingsService,
                      ThemeManager themeManager,
                      TaskRepository taskRepository,
                      FocusSessionRepository focusSessionRepository,
                      AIAssessmentService aiAssessmentService,
                      TaskVerificationService taskVerificationService,
                      AIConfig aiConfig,
                      StickyNoteService stickyNoteService) {
        this.primaryStage = primaryStage;
        this.databaseManager = databaseManager;
        this.taskService = taskService;
        this.projectService = projectService;
        this.categoryService = categoryService;
        this.myDayService = myDayService;
        this.analyticsService = analyticsService;
        this.pomodoroService = pomodoroService;
        this.searchFilterService = searchFilterService;
        this.settingsService = settingsService;
        this.themeManager = themeManager;
        this.taskRepository = taskRepository;
        this.focusSessionRepository = focusSessionRepository;
        this.aiAssessmentService = aiAssessmentService;
        this.taskVerificationService = taskVerificationService;
        this.aiConfig = aiConfig;
        this.stickyNoteService = stickyNoteService;

        getStyleClass().add("main-container");

        // Top Navigation Bar
        topNavBar = new TopNavBar(
                themeManager,
                NotificationManager.getInstance(),
                this::handleGlobalSearch,
                this::openCreateTaskDialog,
                settingsService,
                () -> navigateTo(SidebarView.NavItem.SETTINGS)
        );

        // Sidebar Navigation
        sidebarView = new SidebarView(taskRepository, this::navigateTo);

        rootBorderPane.setTop(topNavBar);
        rootBorderPane.setLeft(sidebarView);

        // Initialize default view (Dashboard)
        showDashboard();

        // Listen for data changes across the app
        taskService.addChangeListener(this::handleDataChanged);
        projectService.addListener(this::handleDataChanged);
        categoryService.addListener(this::handleDataChanged);
        if (stickyNoteService != null) {
            stickyNoteService.addListener(() -> Platform.runLater(() -> {
                if (stickyNotesView != null) stickyNotesView.refresh();
            }));
        }

        // Stack toast container on top of root layout
        getChildren().addAll(rootBorderPane, NotificationManager.getInstance().getToastContainer());
    }

    public void navigateTo(SidebarView.NavItem item) {
        this.currentNavItem = item;
        sidebarView.setActiveItem(item);

        switch (item) {
            case DASHBOARD -> showDashboard();
            case MY_DAY -> showMyDay();
            case INBOX -> showInbox();
            case ALL_TASKS -> showAllTasks();
            case IMPORTANT -> showImportant();
            case UPCOMING -> showUpcoming();
            case OVERDUE -> showOverdue();
            case COMPLETED -> showCompleted();
            case CALENDAR -> showCalendar();
            case PROJECTS -> showProjects();
            case STICKY_NOTES -> showStickyNotes();
            case FOCUS_MODE -> showFocusMode();
            case ANALYTICS -> showAnalytics();
            case SETTINGS -> showSettings();
        }
    }

    private void showDashboard() {
        if (dashboardView == null) {
            dashboardView = new DashboardView(
                    taskService, analyticsService, settingsService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask
            );
        } else {
            dashboardView.refresh();
        }
        rootBorderPane.setCenter(dashboardView);
    }

    private void showMyDay() {
        if (myDayView == null) {
            myDayView = new MyDayView(
                    myDayService, taskService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            myDayView.refresh();
        }
        rootBorderPane.setCenter(myDayView);
    }

    private void showInbox() {
        if (inboxView == null) {
            inboxView = new TaskListView(
                    TaskListView.ViewType.INBOX,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            inboxView.refresh();
        }
        rootBorderPane.setCenter(inboxView);
    }

    private void showAllTasks() {
        if (allTasksView == null) {
            allTasksView = new TaskListView(
                    TaskListView.ViewType.ALL_TASKS,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            allTasksView.refresh();
        }
        rootBorderPane.setCenter(allTasksView);
    }

    private void showImportant() {
        if (importantView == null) {
            importantView = new TaskListView(
                    TaskListView.ViewType.IMPORTANT,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            importantView.refresh();
        }
        rootBorderPane.setCenter(importantView);
    }

    private void showUpcoming() {
        if (upcomingView == null) {
            upcomingView = new TaskListView(
                    TaskListView.ViewType.UPCOMING,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            upcomingView.refresh();
        }
        rootBorderPane.setCenter(upcomingView);
    }

    private void showOverdue() {
        if (overdueView == null) {
            overdueView = new TaskListView(
                    TaskListView.ViewType.OVERDUE,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            overdueView.refresh();
        }
        rootBorderPane.setCenter(overdueView);
    }

    private void showCompleted() {
        if (completedView == null) {
            completedView = new TaskListView(
                    TaskListView.ViewType.COMPLETED,
                    taskService, projectService, categoryService, searchFilterService,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask,
                    this::openCreateTaskDialog
            );
        } else {
            completedView.refresh();
        }
        rootBorderPane.setCenter(completedView);
    }

    private void showCalendar() {
        if (calendarView == null) {
            calendarView = new CalendarView(taskService, this::openEditTaskDialog);
        } else {
            calendarView.refresh();
        }
        rootBorderPane.setCenter(calendarView);
    }

    private void showProjects() {
        if (projectsView == null) {
            projectsView = new ProjectsView(
                    projectService, categoryService, taskService, taskRepository,
                    this::openEditTaskDialog,
                    this::handleToggleComplete,
                    this::handleToggleImportant,
                    this::handleToggleMyDay,
                    this::handleDeleteTask
            );
        } else {
            projectsView.refresh();
        }
        rootBorderPane.setCenter(projectsView);
    }

    private void showStickyNotes() {
        if (stickyNotesView == null) {
            stickyNotesView = new StickyNotesView(stickyNoteService, this::convertStickyNoteToTask);
        } else {
            stickyNotesView.refresh();
        }
        rootBorderPane.setCenter(stickyNotesView);
    }

    private void convertStickyNoteToTask(StickyNote note) {
        TaskDialog dialog = new TaskDialog(
                primaryStage,
                null,
                projectService,
                categoryService,
                settingsService.getDefaultPriority(),
                aiAssessmentService,
                settingsService
        );
        dialog.prefillFromStickyNote(note.getTitle(), note.getContent());
        Optional<Task> result = dialog.showDialogAndWait();
        result.ifPresent(task -> {
            try {
                Task created = taskService.createTask(task);
                note.setLinkedTaskId(created.getId());
                stickyNoteService.updateNote(note);
                NotificationManager.getInstance().showNotification(
                        "Converted to Task",
                        "\"" + created.getTitle() + "\" created from Sticky Note.",
                        com.smarttodo.components.ToastNotification.Type.SUCCESS
                );
            } catch (Exception e) {
                NotificationManager.getInstance().showNotification(
                        "Error Creating Task",
                        e.getMessage(),
                        com.smarttodo.components.ToastNotification.Type.ERROR
                );
            }
        });
    }

    private void showFocusMode() {
        if (focusModeView == null) {
            focusModeView = new FocusModeView(pomodoroService, focusSessionRepository, taskService);
        } else {
            focusModeView.refresh();
        }
        rootBorderPane.setCenter(focusModeView);
    }

    private void showAnalytics() {
        if (analyticsView == null) {
            analyticsView = new AnalyticsView(analyticsService);
        } else {
            analyticsView.refresh();
        }
        rootBorderPane.setCenter(analyticsView);
    }

    private void showSettings() {
        if (settingsView == null) {
            settingsView = new SettingsView(
                    settingsService, themeManager, pomodoroService,
                    taskService, projectService, databaseManager, aiConfig
            );
        }
        rootBorderPane.setCenter(settingsView);
    }

    private void handleGlobalSearch(String query) {
        showAllTasks();
        sidebarView.setActiveItem(SidebarView.NavItem.ALL_TASKS);
        allTasksView.setSearchQuery(query);
    }

    public void openCreateTaskDialog() {
        TaskDialog dialog = new TaskDialog(
                primaryStage,
                null,
                projectService,
                categoryService,
                settingsService.getDefaultPriority(),
                aiAssessmentService,
                settingsService
        );
        Optional<Task> result = dialog.showDialogAndWait();
        result.ifPresent(task -> {
            try {
                taskService.createTask(task);
                NotificationManager.getInstance().showNotification(
                        "Task Created",
                        "\"" + task.getTitle() + "\" added successfully.",
                        com.smarttodo.components.ToastNotification.Type.SUCCESS
                );
            } catch (Exception e) {
                NotificationManager.getInstance().showNotification(
                        "Error Creating Task",
                        e.getMessage(),
                        com.smarttodo.components.ToastNotification.Type.ERROR
                );
            }
        });
    }

    public void openEditTaskDialog(Task task) {
        try {
            // Load full details including subtasks
            Optional<Task> fullTaskOpt = taskService.getTaskWithSubtasks(task.getId());
            Task target = fullTaskOpt.orElse(task);
            boolean wasVerified = target.isVerified();

            TaskDialog dialog = new TaskDialog(
                    primaryStage,
                    target,
                    projectService,
                    categoryService,
                    target.getPriority(),
                    aiAssessmentService
            );
            Optional<Task> result = dialog.showDialogAndWait();
            result.ifPresent(updated -> {
                try {
                    taskService.updateTask(updated);
                    if (wasVerified && !taskVerificationService.isTaskVerifiedForCurrentContent(updated.getId())) {
                        NotificationManager.getInstance().showNotification(
                                "Re-verification Required",
                                "Task content changed, so Kinetra AI verification was reset.",
                                com.smarttodo.components.ToastNotification.Type.WARNING
                        );
                    } else {
                        NotificationManager.getInstance().showNotification(
                                "Task Updated",
                                "Changes saved to \"" + updated.getTitle() + "\".",
                                com.smarttodo.components.ToastNotification.Type.INFO
                        );
                    }
                } catch (VerificationRequiredException vre) {
                    NotificationManager.getInstance().showNotification(
                            "Verification Required",
                            vre.getMessage(),
                            com.smarttodo.components.ToastNotification.Type.WARNING
                    );
                } catch (Exception e) {
                    NotificationManager.getInstance().showNotification(
                            "Error Updating Task",
                            e.getMessage(),
                            com.smarttodo.components.ToastNotification.Type.ERROR
                    );
                }
            });
        } catch (SQLException e) {
            NotificationManager.getInstance().showNotification(
                    "Database Error",
                    e.getMessage(),
                    com.smarttodo.components.ToastNotification.Type.ERROR
            );
        }
    }

    private void handleToggleComplete(Task task) {
        try {
            if (task.getStatus() == TaskStatus.COMPLETED) {
                taskService.reopenTask(task.getId());
                return;
            }
            if (taskVerificationService.isTaskVerifiedForCurrentContent(task.getId())) {
                taskVerificationService.authorizeAndCompleteTask(task.getId());
                return;
            }
            // Intercept completion and ensure valid title/description context for Kinetra AI
            Task fullTask = taskService.getTaskWithSubtasks(task.getId()).orElse(task);
            if (!TaskService.hasValidTitle(fullTask)) {
                NotificationManager.getInstance().showNotification(
                        "Title & Description Required",
                        "Please provide a valid task title and description before starting verification.",
                        com.smarttodo.components.ToastNotification.Type.WARNING
                );
                openEditTaskDialog(fullTask);
                return;
            }
            if (!TaskService.hasValidDescription(fullTask)) {
                javafx.scene.control.Alert prompt = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION);
                prompt.initOwner(primaryStage);
                prompt.setTitle("Kinetra AI — Add Task Description");
                prompt.setHeaderText("This task has a title, but no description yet.");
                prompt.setContentText("Adding a description helps Gemini AI ask accurate questions about \"" + fullTask.getTitle()
                        + "\". Would you like to add a description first, or continue using just the task title?");
                javafx.scene.control.ButtonType addDescBtn = new javafx.scene.control.ButtonType("Add Description First");
                javafx.scene.control.ButtonType useTitleBtn = new javafx.scene.control.ButtonType("Continue with Title Only");
                javafx.scene.control.ButtonType cancelBtn = javafx.scene.control.ButtonType.CANCEL;
                prompt.getButtonTypes().setAll(addDescBtn, useTitleBtn, cancelBtn);
                Optional<javafx.scene.control.ButtonType> choice = prompt.showAndWait();
                if (choice.isEmpty() || choice.get() == cancelBtn) {
                    return;
                }
                if (choice.get() == addDescBtn) {
                    openEditTaskDialog(fullTask);
                    fullTask = taskService.getTaskWithSubtasks(task.getId()).orElse(fullTask);
                    if (!TaskService.hasValidDescription(fullTask)) {
                        return;
                    }
                }
            }

            KinetraAssessmentDialog assessmentDialog = new KinetraAssessmentDialog(
                    primaryStage, fullTask, aiAssessmentService
            );
            assessmentDialog.showAndWait();
            handleDataChanged();
        } catch (SQLException e) {
            NotificationManager.getInstance().showNotification(
                    "Verification Error",
                    e.getMessage(),
                    com.smarttodo.components.ToastNotification.Type.ERROR
            );
        }
    }

    private void handleToggleImportant(Task task) {
        try {
            taskService.toggleImportant(task.getId());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void handleToggleMyDay(Task task) {
        try {
            taskService.toggleMyDay(task.getId(), LocalDate.now());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void handleDeleteTask(Task task) {
        try {
            taskService.deleteTask(task.getId());
            NotificationManager.getInstance().showNotification(
                    "Task Deleted",
                    "Task \"" + task.getTitle() + "\" has been deleted.",
                    com.smarttodo.components.ToastNotification.Type.WARNING
            );
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void handleDataChanged() {
        Platform.runLater(() -> {
            sidebarView.refreshBadges();
            if (dashboardView != null) dashboardView.refresh();
            if (myDayView != null) myDayView.refresh();
            if (inboxView != null) inboxView.refresh();
            if (allTasksView != null) allTasksView.refresh();
            if (importantView != null) importantView.refresh();
            if (upcomingView != null) upcomingView.refresh();
            if (overdueView != null) overdueView.refresh();
            if (completedView != null) completedView.refresh();
            if (calendarView != null) calendarView.refresh();
            if (projectsView != null) projectsView.refresh();
            if (focusModeView != null) focusModeView.refresh();
            if (analyticsView != null) analyticsView.refresh();
        });
    }
}
