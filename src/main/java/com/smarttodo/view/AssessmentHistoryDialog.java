package com.smarttodo.view;

import com.smarttodo.config.ThemeManager;
import com.smarttodo.model.Assessment;
import com.smarttodo.model.AssessmentAnswer;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.model.Task;
import com.smarttodo.service.AIAssessmentService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Displays persisted Kinetra AI assessment attempt history and detailed question explanations for a task.
 */
public class AssessmentHistoryDialog extends Stage {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm");

    public AssessmentHistoryDialog(Stage owner, Task task, AIAssessmentService assessmentService) {
        if (owner != null) {
            initOwner(owner);
        }
        initModality(Modality.APPLICATION_MODAL);
        setTitle("KINETRA AI — Assessment History");
        setMinWidth(640);
        setMinHeight(500);

        VBox root = new VBox(16);
        root.getStyleClass().add("main-container");
        ThemeManager themeManager = ThemeManager.getInstance();
        root.getStyleClass().add(themeManager != null ? themeManager.getCurrentTheme().getCssClass() : "dark-theme");
        root.setPadding(new Insets(20));

        Label header = new Label("Assessment History — " + task.getTitle());
        header.setWrapText(true);
        header.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");

        VBox listContainer = new VBox(12);
        try {
            List<Assessment> history = assessmentService.getAssessmentHistory(task.getId());
            if (history.isEmpty()) {
                Label empty = new Label("No Kinetra AI assessments have been attempted for this task yet.");
                empty.setStyle("-fx-text-fill: -color-text-muted; -fx-padding: 16;");
                listContainer.getChildren().add(empty);
            } else {
                for (Assessment a : history) {
                    listContainer.getChildren().add(buildAttemptCard(a));
                }
            }
        } catch (SQLException e) {
            Label err = new Label("Failed to load assessment history: " + e.getMessage());
            err.setStyle("-fx-text-fill: -color-danger;");
            listContainer.getChildren().add(err);
        }

        ScrollPane scroll = new ScrollPane(listContainer);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Button closeBtn = new Button("Close");
        closeBtn.getStyleClass().add("btn-secondary");
        closeBtn.setOnAction(e -> close());
        HBox footer = new HBox(closeBtn);
        footer.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(header, scroll, footer);

        Scene scene = new Scene(root, 720, 580);
        var cssUrl = getClass().getResource("/css/style.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        setScene(scene);
    }

    private VBox buildAttemptCard(Assessment a) {
        VBox card = new VBox(8);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(14));

        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label attemptLbl = new Label("Attempt #" + a.getAttemptNumber());
        attemptLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: -color-text-primary;");

        Label statusPill = new Label(a.isPassed() ? "PASSED" : a.getStatus().name());
        statusPill.getStyleClass().add("badge");
        statusPill.setStyle(a.isPassed()
                ? "-fx-background-color: rgba(16, 185, 129, 0.2); -fx-text-fill: #10B981;"
                : "-fx-background-color: rgba(239, 68, 68, 0.2); -fx-text-fill: #EF4444;");

        Label scoreLbl = new Label(String.format("%d/%d (%.0f%%)",
                a.getCorrectAnswers(), a.getTotalQuestions(), a.getScorePercentage()));
        scoreLbl.setStyle("-fx-font-weight: 600; -fx-text-fill: -color-text-secondary;");
        HBox.setHgrow(scoreLbl, Priority.ALWAYS);

        String dateStr = a.getSubmittedAt() != null
                ? a.getSubmittedAt().format(DT_FMT)
                : (a.getCreatedAt() != null ? a.getCreatedAt().format(DT_FMT) : "");
        Label dateLbl = new Label(dateStr);
        dateLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-text-muted;");

        topRow.getChildren().addAll(attemptLbl, statusPill, scoreLbl, dateLbl);
        card.getChildren().add(topRow);

        if (a.getLearningSuggestions() != null && !a.getLearningSuggestions().isBlank()) {
            Label sugg = new Label(a.getLearningSuggestions());
            sugg.setWrapText(true);
            sugg.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-secondary;");
            card.getChildren().add(sugg);
        }

        if (!a.getQuestions().isEmpty()) {
            Map<Long, AssessmentAnswer> ansMap = new HashMap<>();
            for (AssessmentAnswer ans : a.getAnswers()) {
                ansMap.put(ans.getQuestionId(), ans);
            }
            VBox details = new VBox(6);
            for (int i = 0; i < a.getQuestions().size(); i++) {
                AssessmentQuestion q = a.getQuestions().get(i);
                AssessmentAnswer ans = ansMap.get(q.getId());
                boolean correct = ans != null && ans.isCorrect();
                String line = String.format("%s Q%d: %s (Correct: %s)",
                        correct ? "✓" : "✕", i + 1, q.getQuestionText(), q.getCorrectAnswer());
                Label qLbl = new Label(line);
                qLbl.setWrapText(true);
                qLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: " + (correct ? "#10B981" : "-color-text-secondary") + ";");
                Label expLbl = new Label("   → " + q.getExplanation());
                expLbl.setWrapText(true);
                expLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-text-muted;");
                details.getChildren().addAll(qLbl, expLbl);
            }
            TitledPane pane = new TitledPane("Review Questions & Explanations", details);
            pane.setExpanded(false);
            card.getChildren().add(pane);
        }

        return card;
    }
}
