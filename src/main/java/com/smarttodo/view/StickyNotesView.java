package com.smarttodo.view;

import com.smarttodo.model.StickyNote;
import com.smarttodo.model.StickyNoteColor;
import com.smarttodo.notification.NotificationManager;
import com.smarttodo.service.StickyNoteService;
import com.smarttodo.util.ValidationException;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Full-featured Sticky Notes board inspired by modern desktop/web Sticky Notes:
 * color-coded cards, pinning, live search, quick capture, floating pop-out windows,
 * and one-click conversion into Kinetra AI tasks.
 */
public class StickyNotesView extends ScrollPane {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MMM dd, HH:mm");

    private final StickyNoteService stickyNoteService;
    private final Consumer<StickyNote> onConvertToTask;

    private final TextField searchField = new TextField();
    private final ComboBox<String> colorFilterCombo = new ComboBox<>();

    // Quick capture controls
    private final TextField newTitleField = new TextField();
    private final TextArea newContentArea = new TextArea();
    private StickyNoteColor selectedNewColor = StickyNoteColor.YELLOW;
    private final HBox newColorBar = new HBox(6);

    private final Label pinnedHeader = new Label("📌 Pinned Notes");
    private final FlowPane pinnedGrid = new FlowPane(16, 16);
    private final Label othersHeader = new Label("All Notes");
    private final FlowPane notesGrid = new FlowPane(16, 16);
    private final VBox emptyState = new VBox(10);

    public StickyNotesView(StickyNoteService stickyNoteService, Consumer<StickyNote> onConvertToTask) {
        this.stickyNoteService = stickyNoteService;
        this.onConvertToTask = onConvertToTask;

        setFitToWidth(true);
        setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        VBox content = new VBox(20);
        content.setPadding(new Insets(24));

        // Header
        HBox headerRow = new HBox(12);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        VBox titleBox = new VBox(4);
        Label headerTitle = new Label("📝 Sticky Notes");
        headerTitle.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");
        Label headerSub = new Label("Capture quick study notes, checklists, and ideas — pop out floating notes or convert them into Kinetra AI tasks.");
        headerSub.setStyle("-fx-font-size: 13px; -fx-text-fill: -color-text-muted;");
        titleBox.getChildren().addAll(headerTitle, headerSub);
        HBox.setHgrow(titleBox, Priority.ALWAYS);
        headerRow.getChildren().add(titleBox);

        // Quick Capture Card
        VBox captureCard = new VBox(10);
        captureCard.getStyleClass().add("card");
        captureCard.setPadding(new Insets(14));

        newTitleField.setPromptText("Sticky note title (e.g., OOP Principles Cheat Sheet)...");
        newTitleField.getStyleClass().add("search-field");
        newTitleField.setStyle("-fx-font-weight: 600; -fx-font-size: 13px;");

        newContentArea.setPromptText("Take a note... (Use '- ' for quick bullet points or study reminders)");
        newContentArea.setPrefRowCount(3);
        newContentArea.setWrapText(true);

        HBox captureFooter = new HBox(10);
        captureFooter.setAlignment(Pos.CENTER_LEFT);
        newColorBar.setAlignment(Pos.CENTER_LEFT);
        renderNewColorSwatches();

        Region captureSpacer = new Region();
        HBox.setHgrow(captureSpacer, Priority.ALWAYS);

        Button addNoteBtn = new Button("+ Add Sticky Note");
        addNoteBtn.getStyleClass().add("btn-primary");
        addNoteBtn.setOnAction(e -> handleCreateNote());

        captureFooter.getChildren().addAll(new Label("Color:"), newColorBar, captureSpacer, addNoteBtn);
        captureCard.getChildren().addAll(newTitleField, newContentArea, captureFooter);

        // Search & Filter Bar
        HBox filterBar = new HBox(12);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        searchField.setPromptText("Search sticky notes...");
        searchField.getStyleClass().add("search-field");
        searchField.setPrefWidth(260);
        searchField.textProperty().addListener((obs, o, n) -> refresh());

        colorFilterCombo.setItems(FXCollections.observableArrayList(
                "All Colors", "Amber", "Ocean", "Mint", "Lavender", "Rose", "Graphite"
        ));
        colorFilterCombo.getSelectionModel().select(0);
        colorFilterCombo.setOnAction(e -> refresh());

        filterBar.getChildren().addAll(searchField, colorFilterCombo);

        pinnedHeader.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -color-text-muted;");
        othersHeader.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -color-text-muted;");

        emptyState.setAlignment(Pos.CENTER);
        emptyState.setPadding(new Insets(40));
        Label emptyIcon = new Label("📝");
        emptyIcon.setStyle("-fx-font-size: 36px;");
        Label emptyTitle = new Label("No sticky notes yet");
        emptyTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -color-text-secondary;");
        Label emptySub = new Label("Use the quick note box above to jot down formulas, ideas, or study points.");
        emptySub.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-muted;");
        emptyState.getChildren().addAll(emptyIcon, emptyTitle, emptySub);

        content.getChildren().addAll(headerRow, captureCard, filterBar, pinnedHeader, pinnedGrid, othersHeader, notesGrid, emptyState);
        setContent(content);

        refresh();
    }

    private void renderNewColorSwatches() {
        newColorBar.getChildren().clear();
        for (StickyNoteColor color : StickyNoteColor.values()) {
            Button swatch = new Button();
            swatch.setPrefSize(18, 18);
            swatch.setMinSize(18, 18);
            swatch.setMaxSize(18, 18);
            swatch.setTooltip(new Tooltip(color.getDisplayName()));
            boolean selected = color == selectedNewColor;
            swatch.setStyle("-fx-background-color: " + color.getAccentHex() + "; -fx-background-radius: 9px; -fx-cursor: hand;"
                    + (selected ? " -fx-border-color: white; -fx-border-width: 2px; -fx-border-radius: 9px;" : ""));
            swatch.setOnAction(e -> {
                selectedNewColor = color;
                renderNewColorSwatches();
            });
            newColorBar.getChildren().add(swatch);
        }
    }

    private void handleCreateNote() {
        try {
            StickyNote note = new StickyNote(newTitleField.getText(), newContentArea.getText(), selectedNewColor);
            stickyNoteService.createNote(note);
            newTitleField.clear();
            newContentArea.clear();
            refresh();
        } catch (ValidationException ve) {
            NotificationManager.getInstance().showNotification(
                    "Empty Sticky Note",
                    ve.getMessage(),
                    com.smarttodo.components.ToastNotification.Type.WARNING
            );
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void refresh() {
        try {
            String query = searchField.getText();
            StickyNoteColor colorFilter = resolveColorFilter();
            List<StickyNote> notes = stickyNoteService.searchNotes(query, colorFilter);

            pinnedGrid.getChildren().clear();
            notesGrid.getChildren().clear();

            int pinnedCount = 0;
            int otherCount = 0;
            for (StickyNote note : notes) {
                VBox card = buildNoteCard(note);
                if (note.isPinned()) {
                    pinnedGrid.getChildren().add(card);
                    pinnedCount++;
                } else {
                    notesGrid.getChildren().add(card);
                    otherCount++;
                }
            }

            boolean hasPinned = pinnedCount > 0;
            pinnedHeader.setVisible(hasPinned);
            pinnedHeader.setManaged(hasPinned);
            pinnedGrid.setVisible(hasPinned);
            pinnedGrid.setManaged(hasPinned);

            boolean hasOthers = otherCount > 0;
            othersHeader.setVisible(hasPinned && hasOthers);
            othersHeader.setManaged(hasPinned && hasOthers);
            notesGrid.setVisible(hasOthers);
            notesGrid.setManaged(hasOthers);

            boolean empty = notes.isEmpty();
            emptyState.setVisible(empty);
            emptyState.setManaged(empty);

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private StickyNoteColor resolveColorFilter() {
        int idx = colorFilterCombo.getSelectionModel().getSelectedIndex();
        if (idx <= 0) return null;
        return StickyNoteColor.values()[idx - 1];
    }

    private VBox buildNoteCard(StickyNote note) {
        StickyNoteColor color = note.getColor() != null ? note.getColor() : StickyNoteColor.YELLOW;

        VBox card = new VBox(10);
        card.getStyleClass().add("sticky-note-card");
        card.setPrefWidth(270);
        card.setMinWidth(240);
        card.setMaxWidth(300);
        card.setStyle(String.format(
                "-fx-background-color: %s; -fx-border-color: %s; -fx-border-width: 3 1 1 1;",
                color.getSurfaceRgba(), color.getAccentHex()
        ));

        // Top action bar
        HBox topBar = new HBox(4);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Button pinBtn = new Button(note.isPinned() ? "📌 Pinned" : "📌");
        pinBtn.getStyleClass().add("btn-icon");
        pinBtn.setStyle(note.isPinned()
                ? "-fx-text-fill: " + color.getAccentHex() + "; -fx-font-weight: bold; -fx-font-size: 11px;"
                : "-fx-text-fill: -color-text-muted; -fx-font-size: 12px;");
        pinBtn.setTooltip(new Tooltip(note.isPinned() ? "Unpin note" : "Pin to top"));
        pinBtn.setOnAction(e -> {
            try {
                stickyNoteService.togglePin(note.getId());
            } catch (SQLException ex) {
                ex.printStackTrace();
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button popOutBtn = new Button("↗");
        popOutBtn.getStyleClass().add("btn-icon");
        popOutBtn.setTooltip(new Tooltip("Pop out as floating Sticky Note window"));
        popOutBtn.setOnAction(e -> new StickyNotePopupWindow(note, stickyNoteService, onConvertToTask).show());

        Button editBtn = new Button("✎");
        editBtn.getStyleClass().add("btn-icon");
        editBtn.setTooltip(new Tooltip("Edit note"));
        editBtn.setOnAction(e -> openEditDialog(note));

        Button delBtn = new Button("🗑");
        delBtn.getStyleClass().add("btn-icon");
        delBtn.setTooltip(new Tooltip("Delete note"));
        delBtn.setOnAction(e -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Delete Sticky Note");
            alert.setHeaderText("Delete this sticky note?");
            alert.setContentText("This action cannot be undone.");
            Optional<ButtonType> res = alert.showAndWait();
            if (res.isPresent() && res.get() == ButtonType.OK) {
                try {
                    stickyNoteService.deleteNote(note.getId());
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
        });

        topBar.getChildren().addAll(pinBtn, spacer, popOutBtn, editBtn, delBtn);

        // Title & Content
        VBox bodyBox = new VBox(6);
        if (note.getTitle() != null && !note.getTitle().isBlank()) {
            Label titleLbl = new Label(note.getTitle());
            titleLbl.setWrapText(true);
            titleLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: -color-text-primary;");
            bodyBox.getChildren().add(titleLbl);
        }

        Label contentLbl = new Label(note.getContent() != null && !note.getContent().isBlank() ? note.getContent() : "(Empty note)");
        contentLbl.setWrapText(true);
        contentLbl.setMinHeight(64);
        contentLbl.setAlignment(Pos.TOP_LEFT);
        contentLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-secondary;");
        bodyBox.getChildren().add(contentLbl);
        bodyBox.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                openEditDialog(note);
            }
        });

        // Bottom color swatches + Convert to Task + Timestamp
        HBox bottomBar = new HBox(6);
        bottomBar.setAlignment(Pos.CENTER_LEFT);

        for (StickyNoteColor swatchColor : StickyNoteColor.values()) {
            Button swatch = new Button();
            swatch.setPrefSize(12, 12);
            swatch.setMinSize(12, 12);
            swatch.setMaxSize(12, 12);
            swatch.setStyle("-fx-background-color: " + swatchColor.getAccentHex() + "; -fx-background-radius: 6px; -fx-cursor: hand; -fx-padding: 0;");
            swatch.setOnAction(e -> {
                try {
                    stickyNoteService.changeColor(note.getId(), swatchColor);
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            });
            bottomBar.getChildren().add(swatch);
        }

        Region bottomSpacer = new Region();
        HBox.setHgrow(bottomSpacer, Priority.ALWAYS);

        Button convertBtn = new Button("→ Task");
        convertBtn.getStyleClass().add("btn-secondary");
        convertBtn.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        convertBtn.setTooltip(new Tooltip("Convert into a Kinetra AI Task"));
        convertBtn.setOnAction(e -> {
            if (onConvertToTask != null) {
                onConvertToTask.accept(note);
            }
        });

        bottomBar.getChildren().addAll(bottomSpacer, convertBtn);

        Label timeLbl = new Label(note.getUpdatedAt() != null ? "Updated " + note.getUpdatedAt().format(DATE_FMT) : "");
        timeLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: -color-text-muted;");

        card.getChildren().addAll(topBar, bodyBox, bottomBar, timeLbl);
        return card;
    }

    private void openEditDialog(StickyNote note) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Edit Sticky Note");
        dialog.setHeaderText("Update Sticky Note");

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        VBox box = new VBox(10);
        box.setPadding(new Insets(10));
        TextField titleInput = new TextField(note.getTitle() != null ? note.getTitle() : "");
        titleInput.setPromptText("Note title...");
        TextArea contentInput = new TextArea(note.getContent() != null ? note.getContent() : "");
        contentInput.setPromptText("Note content...");
        contentInput.setPrefRowCount(6);
        contentInput.setWrapText(true);
        ComboBox<StickyNoteColor> colorCombo = new ComboBox<>(FXCollections.observableArrayList(StickyNoteColor.values()));
        colorCombo.setValue(note.getColor());

        box.getChildren().addAll(new Label("Title:"), titleInput, new Label("Content:"), contentInput, new Label("Color:"), colorCombo);
        dialog.getDialogPane().setContent(box);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == saveType) {
            try {
                note.setTitle(titleInput.getText());
                note.setContent(contentInput.getText());
                note.setColor(colorCombo.getValue());
                stickyNoteService.updateNote(note);
                refresh();
            } catch (Exception ex) {
                NotificationManager.getInstance().showNotification(
                        "Cannot Save Note",
                        ex.getMessage(),
                        com.smarttodo.components.ToastNotification.Type.WARNING
                );
            }
        }
    }
}
