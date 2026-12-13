package com.smarttodo.view;

import com.smarttodo.ai.AIServiceException;
import com.smarttodo.config.ThemeManager;
import com.smarttodo.model.Assessment;
import com.smarttodo.model.AssessmentAnswer;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.model.Task;
import com.smarttodo.notification.NotificationManager;
import com.smarttodo.service.AIAssessmentService;
import com.smarttodo.service.AssessmentScoringService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;

/**
 * Dedicated Kinetra AI Knowledge Verification window.
 * Guides the user through loading, interactive MCQ assessment, confirmation,
 * scoring, explanation review, and unlimited fresh retries.
 */
public class KinetraAssessmentDialog extends Stage {
    private static final String INTRO_MESSAGE =
            "Before completing this task, let's verify what you've learned. Kinetra AI has prepared a short assessment based on your task.";
    private static final String SUCCESS_MESSAGE =
            "Well done! You've successfully demonstrated your understanding. Kinetra AI has verified your progress, and your task is now completed.";
    private static final String FAILURE_MESSAGE =
            "You're making progress! However, your assessment score is below the required threshold. Review the explanations and try again. Your task remains incomplete.";

    private final Task task;
    private final AIAssessmentService assessmentService;

    private final BorderPane rootPane = new BorderPane();
    private final StackPane contentArea = new StackPane();
    private final Label attemptBadge = new Label("Attempt #1");

    private Assessment currentAssessment;
    private int currentQuestionIndex = 0;
    private final Map<Long, String> selectedAnswers = new HashMap<>();

    public KinetraAssessmentDialog(Stage owner, Task task, AIAssessmentService assessmentService) {
        this.task = task;
        this.assessmentService = assessmentService;

        if (owner != null) {
            initOwner(owner);
        }
        initModality(Modality.APPLICATION_MODAL);
        setTitle("KINETRA AI — Task Knowledge Verification");
        setMinWidth(700);
        setMinHeight(580);

        rootPane.getStyleClass().add("main-container");
        ThemeManager themeManager = ThemeManager.getInstance();
        rootPane.getStyleClass().add(themeManager != null ? themeManager.getCurrentTheme().getCssClass() : "dark-theme");
        rootPane.setPadding(new Insets(20));

        rootPane.setTop(buildHeader());
        rootPane.setCenter(contentArea);

        Scene scene = new Scene(rootPane, 820, 720);
        var cssUrl = getClass().getResource("/css/style.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        setScene(scene);

        startGeneration();
    }

    private VBox buildHeader() {
        VBox headerWrapper = new VBox(12);
        headerWrapper.setPadding(new Insets(0, 0, 14, 0));

        HBox brandRow = new HBox(10);
        brandRow.setAlignment(Pos.CENTER_LEFT);

        Label brandPill = new Label("KINETRA AI");
        brandPill.getStyleClass().add("kinetra-brand-pill");

        Label titleLbl = new Label("Knowledge Verification");
        titleLbl.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");
        HBox.setHgrow(titleLbl, Priority.ALWAYS);

        attemptBadge.getStyleClass().addAll("badge", "badge-recommendation");
        brandRow.getChildren().addAll(brandPill, titleLbl, attemptBadge);

        VBox contextCard = new VBox(4);
        contextCard.getStyleClass().add("card");
        contextCard.setPadding(new Insets(12, 14, 12, 14));

        Label taskTitleLbl = new Label(task.getTitle());
        taskTitleLbl.setWrapText(true);
        taskTitleLbl.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");
        contextCard.getChildren().add(taskTitleLbl);

        if (task.getDescription() != null && !task.getDescription().isBlank()) {
            Label descLbl = new Label(task.getDescription().trim());
            descLbl.setWrapText(true);
            descLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-secondary;");
            contextCard.getChildren().add(descLbl);
        }

        if (task.getLearningObjective() != null && !task.getLearningObjective().isBlank()) {
            Label objLbl = new Label("Objective: " + task.getLearningObjective().trim());
            objLbl.setWrapText(true);
            objLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-accent; -fx-font-weight: 600;");
            contextCard.getChildren().add(objLbl);
        }

        headerWrapper.getChildren().addAll(brandRow, contextCard);
        return headerWrapper;
    }

    private void startGeneration() {
        currentAssessment = null;
        currentQuestionIndex = 0;
        selectedAnswers.clear();
        showLoadingScreen();

        assessmentService.createAssessmentForTaskAsync(task.getId())
                .whenComplete((assessment, throwable) -> Platform.runLater(() -> {
                    if (throwable != null) {
                        Throwable cause = (throwable instanceof CompletionException && throwable.getCause() != null)
                                ? throwable.getCause()
                                : throwable;
                        showErrorScreen(cause);
                    } else {
                        this.currentAssessment = assessment;
                        attemptBadge.setText("Attempt #" + assessment.getAttemptNumber());
                        showQuestionScreen();
                    }
                }));
    }

    private void showLoadingScreen() {
        VBox box = new VBox(18);
        box.getStyleClass().add("card");
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(36));

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(48, 48);

        Label introLbl = new Label(INTRO_MESSAGE);
        introLbl.setWrapText(true);
        introLbl.setMaxWidth(560);
        introLbl.setStyle("-fx-font-size: 14px; -fx-text-alignment: center; -fx-text-fill: -color-text-primary; -fx-font-weight: 500;");

        Label statusLbl = new Label("Analyzing task context and generating tailored questions...");
        statusLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-muted;");

        Button cancelBtn = new Button("Cancel (Keep Task Incomplete)");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> close());

        box.getChildren().addAll(spinner, introLbl, statusLbl, cancelBtn);
        contentArea.getChildren().setAll(box);
    }

    private void showErrorScreen(Throwable error) {
        VBox box = new VBox(16);
        box.getStyleClass().add("card");
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(32));

        Label icon = new Label("⚠");
        icon.setStyle("-fx-font-size: 32px; -fx-text-fill: -color-warning;");

        Label title = new Label("Unable to Generate Kinetra AI Assessment");
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");

        String message = error instanceof AIServiceException
                ? error.getMessage()
                : "An unexpected error occurred while preparing your assessment. Please try again.";
        Label detail = new Label(message);
        detail.setWrapText(true);
        detail.setMaxWidth(560);
        detail.setStyle("-fx-font-size: 13px; -fx-text-fill: -color-text-secondary; -fx-text-alignment: center;");

        Label guardNote = new Label("Your task remains incomplete. Task completion requires passing Kinetra AI verification.");
        guardNote.setWrapText(true);
        guardNote.setStyle("-fx-font-size: 11px; -fx-text-fill: -color-text-muted;");

        HBox actions = new HBox(12);
        actions.setAlignment(Pos.CENTER);

        Button retryBtn = new Button("Retry Generation");
        retryBtn.getStyleClass().add("btn-primary");
        retryBtn.setOnAction(e -> startGeneration());

        Button closeBtn = new Button("Close");
        closeBtn.getStyleClass().add("btn-secondary");
        closeBtn.setOnAction(e -> close());

        actions.getChildren().addAll(retryBtn, closeBtn);
        box.getChildren().addAll(icon, title, detail, guardNote, actions);
        contentArea.getChildren().setAll(box);
    }

    private void showQuestionScreen() {
        List<AssessmentQuestion> questions = currentAssessment.getQuestions();
        AssessmentQuestion q = questions.get(currentQuestionIndex);
        int total = questions.size();
        int answeredCount = (int) questions.stream()
                .filter(item -> selectedAnswers.containsKey(item.getId()))
                .count();

        VBox wrapper = new VBox(16);

        // Progress header
        VBox progressCard = new VBox(8);
        progressCard.getStyleClass().add("card");
        progressCard.setPadding(new Insets(12, 16, 12, 16));

        HBox metaRow = new HBox(10);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        Label qCountLbl = new Label(String.format("Question %d of %d", currentQuestionIndex + 1, total));
        qCountLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: -color-text-primary;");

        Label answeredLbl = new Label(String.format("Answered: %d / %d", answeredCount, total));
        answeredLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-accent; -fx-font-weight: 600;");
        HBox.setHgrow(answeredLbl, Priority.ALWAYS);

        Label diffBadge = new Label(q.getDifficulty().getDisplayName());
        diffBadge.getStyleClass().add("badge");
        diffBadge.setStyle("-fx-background-color: " + q.getDifficulty().getColorHex()
                + "2A; -fx-text-fill: " + q.getDifficulty().getColorHex() + ";");

        Label topicBadge = new Label(q.getTopic() != null ? q.getTopic() : "Topic");
        topicBadge.getStyleClass().add("badge");
        topicBadge.setStyle("-fx-background-color: -color-bg-input; -fx-text-fill: -color-text-secondary;");

        metaRow.getChildren().addAll(qCountLbl, answeredLbl, topicBadge, diffBadge);

        ProgressBar progressBar = new ProgressBar((double) answeredCount / total);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(8);
        progressBar.setStyle("-fx-accent: -color-accent;");

        // Question quick-jump pills
        FlowPane navDots = new FlowPane(6, 6);
        for (int i = 0; i < total; i++) {
            final int idx = i;
            AssessmentQuestion item = questions.get(i);
            boolean isCurrent = (i == currentQuestionIndex);
            boolean isAnswered = selectedAnswers.containsKey(item.getId());

            Button dotBtn = new Button(String.valueOf(i + 1));
            dotBtn.setPrefSize(30, 26);
            if (isCurrent) {
                dotBtn.setStyle("-fx-background-color: -color-accent; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 6px; -fx-cursor: hand;");
            } else if (isAnswered) {
                dotBtn.setStyle("-fx-background-color: rgba(16, 185, 129, 0.22); -fx-text-fill: #10B981; -fx-border-color: #10B981; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: bold; -fx-cursor: hand;");
            } else {
                dotBtn.setStyle("-fx-background-color: -color-bg-input; -fx-text-fill: -color-text-muted; -fx-border-color: -color-border; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-cursor: hand;");
            }
            dotBtn.setOnAction(e -> {
                currentQuestionIndex = idx;
                showQuestionScreen();
            });
            navDots.getChildren().add(dotBtn);
        }

        progressCard.getChildren().addAll(metaRow, progressBar, navDots);

        // Question & Options Card
        VBox questionCard = new VBox(14);
        questionCard.getStyleClass().add("card");
        questionCard.setPadding(new Insets(20));

        Label questionLbl = new Label((currentQuestionIndex + 1) + ". " + q.getQuestionText());
        questionLbl.setWrapText(true);
        questionLbl.setStyle("-fx-font-size: 15px; -fx-font-weight: 600; -fx-text-fill: -color-text-primary;");

        ToggleGroup toggleGroup = new ToggleGroup();
        VBox optionsBox = new VBox(10);
        String previouslySelected = selectedAnswers.get(q.getId());

        String[][] optionEntries = {
                {"A", q.getOptionA()},
                {"B", q.getOptionB()},
                {"C", q.getOptionC()},
                {"D", q.getOptionD()}
        };

        for (String[] entry : optionEntries) {
            String letter = entry[0];
            String text = entry[1];

            HBox optionRow = new HBox(10);
            optionRow.setAlignment(Pos.CENTER_LEFT);
            optionRow.getStyleClass().add("kinetra-option-card");

            RadioButton rb = new RadioButton();
            rb.setToggleGroup(toggleGroup);
            rb.setUserData(letter);

            Label letterLbl = new Label(letter + ".");
            letterLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: -color-accent; -fx-min-width: 20px;");

            Label optionTextLbl = new Label(text);
            optionTextLbl.setWrapText(true);
            optionTextLbl.setStyle("-fx-text-fill: -color-text-primary; -fx-font-size: 13px;");
            HBox.setHgrow(optionTextLbl, Priority.ALWAYS);

            if (letter.equals(previouslySelected)) {
                rb.setSelected(true);
                optionRow.getStyleClass().add("kinetra-option-selected");
            }

            Runnable selectAction = () -> {
                rb.setSelected(true);
                selectedAnswers.put(q.getId(), letter);
                showQuestionScreen();
            };

            rb.setOnAction(e -> selectAction.run());
            optionRow.setOnMouseClicked(e -> selectAction.run());

            optionRow.getChildren().addAll(rb, letterLbl, optionTextLbl);
            optionsBox.getChildren().add(optionRow);
        }

        questionCard.getChildren().addAll(questionLbl, optionsBox);

        ScrollPane scrollPane = new ScrollPane(questionCard);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // Navigation Footer
        HBox navFooter = new HBox(12);
        navFooter.setAlignment(Pos.CENTER_LEFT);
        navFooter.setPadding(new Insets(6, 0, 0, 0));

        Button prevBtn = new Button("← Previous Question");
        prevBtn.getStyleClass().add("btn-secondary");
        prevBtn.setDisable(currentQuestionIndex == 0);
        prevBtn.setOnAction(e -> {
            if (currentQuestionIndex > 0) {
                currentQuestionIndex--;
                showQuestionScreen();
            }
        });

        Button nextBtn = new Button("Next Question →");
        nextBtn.getStyleClass().add("btn-secondary");
        nextBtn.setDisable(currentQuestionIndex >= total - 1);
        nextBtn.setOnAction(e -> {
            if (currentQuestionIndex < total - 1) {
                currentQuestionIndex++;
                showQuestionScreen();
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button submitBtn = new Button("Submit Assessment");
        submitBtn.getStyleClass().add("btn-primary");
        submitBtn.setOnAction(e -> handleConfirmAndSubmit());

        navFooter.getChildren().addAll(prevBtn, nextBtn, spacer, submitBtn);

        wrapper.getChildren().addAll(progressCard, scrollPane, navFooter);
        contentArea.getChildren().setAll(wrapper);
    }

    private void handleConfirmAndSubmit() {
        int total = currentAssessment.getQuestions().size();
        int answered = (int) currentAssessment.getQuestions().stream()
                .filter(q -> selectedAnswers.containsKey(q.getId()))
                .count();

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(this);
        confirm.setTitle("Confirm Assessment Submission");
        confirm.setHeaderText("Submit Kinetra AI Assessment?");
        String content = answered < total
                ? String.format("You have answered %d of %d questions (%d unanswered). Unanswered questions count as incorrect. Submit now?",
                answered, total, total - answered)
                : String.format("You have answered all %d questions. Submit your assessment for verification?", total);
        confirm.setContentText(content);

        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                Assessment submitted = assessmentService.submitAssessment(currentAssessment.getId(), selectedAnswers);
                this.currentAssessment = submitted;
                showResultScreen(submitted);
            } catch (Exception ex) {
                Alert err = new Alert(Alert.AlertType.ERROR);
                err.initOwner(this);
                err.setTitle("Submission Error");
                err.setHeaderText("Could not record assessment submission");
                err.setContentText(ex.getMessage());
                err.showAndWait();
            }
        }
    }

    private void showResultScreen(Assessment submitted) {
        boolean passed = submitted.isPassed();

        VBox wrapper = new VBox(16);

        // Outcome Banner Card
        VBox summaryCard = new VBox(10);
        summaryCard.getStyleClass().add("card");
        summaryCard.setPadding(new Insets(18));
        summaryCard.setStyle(passed
                ? "-fx-border-color: #10B981; -fx-border-width: 1.5px;"
                : "-fx-border-color: #F59E0B; -fx-border-width: 1.5px;");

        HBox topSummaryRow = new HBox(12);
        topSummaryRow.setAlignment(Pos.CENTER_LEFT);

        Label statusPill = new Label(passed ? "✓ VERIFIED" : "✕ VERIFICATION INCOMPLETE");
        statusPill.getStyleClass().add("badge");
        statusPill.setStyle(passed
                ? "-fx-background-color: rgba(16, 185, 129, 0.2); -fx-text-fill: #10B981; -fx-font-size: 12px; -fx-padding: 4 10 4 10;"
                : "-fx-background-color: rgba(245, 158, 11, 0.2); -fx-text-fill: #F59E0B; -fx-font-size: 12px; -fx-padding: 4 10 4 10;");

        Label scoreLbl = new Label(String.format("Score: %d / %d (%.0f%%)",
                submitted.getCorrectAnswers(), submitted.getTotalQuestions(), submitted.getScorePercentage()));
        scoreLbl.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -color-text-primary;");
        HBox.setHgrow(scoreLbl, Priority.ALWAYS);

        Label thresholdLbl = new Label(String.format("Required: %.0f%%", AssessmentScoringService.PASSING_THRESHOLD_PERCENTAGE));
        thresholdLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-muted; -fx-font-weight: 600;");

        topSummaryRow.getChildren().addAll(statusPill, scoreLbl, thresholdLbl);

        Label outcomeMsg = new Label(passed ? SUCCESS_MESSAGE : FAILURE_MESSAGE);
        outcomeMsg.setWrapText(true);
        outcomeMsg.setStyle("-fx-font-size: 13px; -fx-text-fill: -color-text-secondary;");

        summaryCard.getChildren().addAll(topSummaryRow, outcomeMsg);

        if (submitted.getLearningSuggestions() != null && !submitted.getLearningSuggestions().isBlank()) {
            Label suggTitle = new Label(passed ? "Kinetra AI Feedback" : "Learning Suggestions");
            suggTitle.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -color-accent;");
            Label suggBody = new Label(submitted.getLearningSuggestions());
            suggBody.setWrapText(true);
            suggBody.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-primary;");
            summaryCard.getChildren().addAll(new Separator(), suggTitle, suggBody);
        }

        // Question-by-question explanation review
        VBox reviewList = new VBox(10);
        Map<Long, AssessmentAnswer> answerMap = new HashMap<>();
        for (AssessmentAnswer ans : submitted.getAnswers()) {
            answerMap.put(ans.getQuestionId(), ans);
        }

        List<AssessmentQuestion> questions = submitted.getQuestions();
        for (int i = 0; i < questions.size(); i++) {
            AssessmentQuestion q = questions.get(i);
            AssessmentAnswer ans = answerMap.get(q.getId());
            boolean isCorrect = ans != null && ans.isCorrect();
            String selectedLetter = ans != null ? ans.getSelectedAnswer() : null;

            VBox itemCard = new VBox(6);
            itemCard.getStyleClass().add("card");
            itemCard.setPadding(new Insets(12, 14, 12, 14));

            HBox qHeader = new HBox(8);
            qHeader.setAlignment(Pos.CENTER_LEFT);

            Label badge = new Label(isCorrect ? "✓ Correct" : "✕ Incorrect");
            badge.getStyleClass().add("badge");
            badge.setStyle(isCorrect
                    ? "-fx-background-color: rgba(16, 185, 129, 0.18); -fx-text-fill: #10B981;"
                    : "-fx-background-color: rgba(239, 68, 68, 0.18); -fx-text-fill: #EF4444;");

            Label qTitle = new Label("Q" + (i + 1) + ". " + q.getQuestionText());
            qTitle.setWrapText(true);
            qTitle.setStyle("-fx-font-weight: 600; -fx-text-fill: -color-text-primary;");
            HBox.setHgrow(qTitle, Priority.ALWAYS);

            qHeader.getChildren().addAll(badge, qTitle);

            String selectedText = selectedLetter != null
                    ? selectedLetter + ": " + q.getOptionByLetter(selectedLetter)
                    : "Not answered";
            Label yourAnsLbl = new Label("Your Answer: " + selectedText);
            yourAnsLbl.setWrapText(true);
            yourAnsLbl.setStyle(isCorrect
                    ? "-fx-font-size: 12px; -fx-text-fill: #10B981;"
                    : "-fx-font-size: 12px; -fx-text-fill: #EF4444;");

            Label correctAnsLbl = new Label("Correct Answer: " + q.getCorrectAnswer() + ": " + q.getOptionByLetter(q.getCorrectAnswer()));
            correctAnsLbl.setWrapText(true);
            correctAnsLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: #10B981; -fx-font-weight: 600;");

            Label explLbl = new Label("Explanation: " + q.getExplanation());
            explLbl.setWrapText(true);
            explLbl.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-text-secondary;");

            itemCard.getChildren().addAll(qHeader, yourAnsLbl);
            if (!isCorrect) {
                itemCard.getChildren().add(correctAnsLbl);
            }
            itemCard.getChildren().add(explLbl);
            reviewList.getChildren().add(itemCard);
        }

        ScrollPane reviewScroll = new ScrollPane(reviewList);
        reviewScroll.setFitToWidth(true);
        reviewScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(reviewScroll, Priority.ALWAYS);

        // Action Bar
        HBox actionBar = new HBox(12);
        actionBar.setAlignment(Pos.CENTER_RIGHT);

        if (passed) {
            NotificationManager.getInstance().showNotification(
                    "Task Verified & Completed",
                    "\"" + task.getTitle() + "\" passed Kinetra AI verification (" +
                            String.format("%.0f%%", submitted.getScorePercentage()) + ").",
                    com.smarttodo.components.ToastNotification.Type.SUCCESS
            );
            Button doneBtn = new Button("Done — Return to Workspace");
            doneBtn.getStyleClass().add("btn-primary");
            doneBtn.setOnAction(e -> close());
            actionBar.getChildren().add(doneBtn);
        } else {
            Button closeBtn = new Button("Close (Keep Task Incomplete)");
            closeBtn.getStyleClass().add("btn-secondary");
            closeBtn.setOnAction(e -> close());

            Button retryBtn = new Button("Retry Assessment (New Questions)");
            retryBtn.getStyleClass().add("btn-primary");
            retryBtn.setOnAction(e -> startGeneration());

            actionBar.getChildren().addAll(closeBtn, retryBtn);
        }

        wrapper.getChildren().addAll(summaryCard, reviewScroll, actionBar);
        contentArea.getChildren().setAll(wrapper);
    }
}
