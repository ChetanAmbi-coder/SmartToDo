package com.smarttodo.view;

import com.smarttodo.config.ThemeManager;
import com.smarttodo.model.StickyNote;
import com.smarttodo.model.StickyNoteColor;
import com.smarttodo.notification.NotificationManager;
import com.smarttodo.service.StickyNoteService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.util.function.Consumer;

/**
 * Floating desktop-style Sticky Note window (supports Always-on-Top, live editing,
 * color switching, and converting to a Kinetra AI-verified task).
 */
public class StickyNotePopupWindow extends Stage {
    private final StickyNote note;
    private final StickyNoteService stickyNoteService;
    private final Consumer<StickyNote> onConvertToTask;

    private final VBox root = new VBox(10);
    private final TextField titleField = new TextField();
    private final TextArea contentArea = new TextArea();
    private final ToggleButton alwaysOnTopBtn = new ToggleButton("On Top");

    public StickyNotePopupWindow(StickyNote note,
                                 StickyNoteService stickyNoteService,
                                 Consumer<StickyNote> onConvertToTask) {
        this.note = note;
        this.stickyNoteService = stickyNoteService;
        this.onConvertToTask = onConvertToTask;

        setTitle("Sticky Note" + (note.getTitle() != null && !note.getTitle().isBlank() ? " — " + note.getTitle() : ""));
        setMinWidth(280);
        setMinHeight(260);

        root.getStyleClass().add("main-container");
        ThemeManager themeManager = ThemeManager.getInstance();
        root.getStyleClass().add(themeManager != null ? themeManager.getCurrentTheme().getCssClass() : "dark-theme");
        root.setPadding(new Insets(12));
        applyColorTheme(note.getColor());

        // Toolbar row
        HBox toolbar = new HBox(6);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        for (StickyNoteColor color : StickyNoteColor.values()) {
            Button swatch = new Button();
            swatch.setPrefSize(14, 14);
            swatch.setMinSize(14, 14);
            swatch.setMaxSize(14, 14);
            swatch.setTooltip(new Tooltip(color.getDisplayName()));
            swatch.setStyle("-fx-background-color: " + color.getAccentHex() + "; -fx-background-radius: 7px; -fx-cursor: hand; -fx-padding: 0;");
            swatch.setOnAction(e -> {
                note.setColor(color);
                applyColorTheme(color);
                saveQuietly();
            });
            toolbar.getChildren().add(swatch);
        }

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        alwaysOnTopBtn.getStyleClass().add("btn-secondary");
        alwaysOnTopBtn.setStyle("-fx-font-size: 11px; -fx-padding: 3 8 3 8;");
        alwaysOnTopBtn.setOnAction(e -> setAlwaysOnTop(alwaysOnTopBtn.isSelected()));

        Button toTaskBtn = new Button("→ Task");
        toTaskBtn.getStyleClass().add("btn-secondary");
        toTaskBtn.setStyle("-fx-font-size: 11px; -fx-padding: 3 8 3 8;");
        toTaskBtn.setTooltip(new Tooltip("Convert this Sticky Note into a Kinetra AI Task"));
        toTaskBtn.setOnAction(e -> {
            saveQuietly();
            if (onConvertToTask != null) {
                onConvertToTask.accept(note);
            }
        });

        toolbar.getChildren().addAll(spacer, alwaysOnTopBtn, toTaskBtn);

        titleField.setText(note.getTitle() != null ? note.getTitle() : "");
        titleField.setPromptText("Note title...");
        titleField.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-background-color: transparent; -fx-border-color: transparent transparent -color-border transparent;");

        contentArea.setText(note.getContent() != null ? note.getContent() : "");
        contentArea.setPromptText("Write a quick note, checklist, or study reminder...");
        contentArea.setWrapText(true);
        contentArea.setStyle("-fx-background-color: transparent; -fx-font-size: 13px;");
        VBox.setVgrow(contentArea, Priority.ALWAYS);

        Button saveBtn = new Button("Save Note");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setStyle("-fx-font-size: 11px; -fx-padding: 5 12 5 12;");
        saveBtn.setOnAction(e -> {
            if (saveQuietly()) {
                NotificationManager.getInstance().showNotification(
                        "Sticky Note Saved",
                        "Changes synced to your Sticky Notes board.",
                        com.smarttodo.components.ToastNotification.Type.SUCCESS
                );
            }
        });

        HBox footer = new HBox(saveBtn);
        footer.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(toolbar, titleField, contentArea, footer);

        setOnCloseRequest(e -> saveQuietly());

        Scene scene = new Scene(root, 340, 340);
        var cssUrl = getClass().getResource("/css/style.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        setScene(scene);
    }

    private void applyColorTheme(StickyNoteColor color) {
        StickyNoteColor c = color != null ? color : StickyNoteColor.YELLOW;
        root.setStyle("-fx-border-color: " + c.getAccentHex() + "; -fx-border-width: 3 0 0 0;");
    }

    private boolean saveQuietly() {
        String title = titleField.getText() != null ? titleField.getText().trim() : "";
        String content = contentArea.getText() != null ? contentArea.getText().trim() : "";
        if (title.isEmpty() && content.isEmpty()) {
            return false;
        }
        note.setTitle(title);
        note.setContent(contentArea.getText());
        setTitle("Sticky Note" + (!title.isEmpty() ? " — " + title : ""));
        try {
            stickyNoteService.updateNote(note);
            return true;
        } catch (SQLException ex) {
            ex.printStackTrace();
            return false;
        }
    }
}
