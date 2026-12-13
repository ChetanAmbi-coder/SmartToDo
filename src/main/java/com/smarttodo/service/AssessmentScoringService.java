package com.smarttodo.service;

import com.smarttodo.model.AssessmentAnswer;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.util.ValidationException;

import java.util.*;

/**
 * Computes assessment scores and pass/fail verdicts using Kinetra AI's exact 50% passing threshold.
 */
public class AssessmentScoringService {
    public static final double PASSING_THRESHOLD_PERCENTAGE = 50.0;

    public static class ScoringResult {
        private final int totalQuestions;
        private final int correctAnswers;
        private final double scorePercentage;
        private final boolean passed;
        private final List<AssessmentAnswer> gradedAnswers;
        private final String learningSuggestions;

        public ScoringResult(int totalQuestions,
                             int correctAnswers,
                             double scorePercentage,
                             boolean passed,
                             List<AssessmentAnswer> gradedAnswers,
                             String learningSuggestions) {
            this.totalQuestions = totalQuestions;
            this.correctAnswers = correctAnswers;
            this.scorePercentage = scorePercentage;
            this.passed = passed;
            this.gradedAnswers = gradedAnswers;
            this.learningSuggestions = learningSuggestions;
        }

        public int getTotalQuestions() {
            return totalQuestions;
        }

        public int getCorrectAnswers() {
            return correctAnswers;
        }

        public double getScorePercentage() {
            return scorePercentage;
        }

        public boolean isPassed() {
            return passed;
        }

        public List<AssessmentAnswer> getGradedAnswers() {
            return gradedAnswers;
        }

        public String getLearningSuggestions() {
            return learningSuggestions;
        }
    }

    public ScoringResult score(List<AssessmentQuestion> questions, Map<Long, String> selectedAnswersByQuestionId) {
        if (questions == null || questions.isEmpty()) {
            throw new ValidationException("Cannot score an assessment with no questions.");
        }
        Map<Long, String> answersMap = selectedAnswersByQuestionId != null ? selectedAnswersByQuestionId : Collections.emptyMap();

        int correctCount = 0;
        List<AssessmentAnswer> gradedAnswers = new ArrayList<>();
        Set<String> missedTopics = new LinkedHashSet<>();

        for (AssessmentQuestion q : questions) {
            String rawSelected = answersMap.get(q.getId());
            String normalizedSelected = normalizeSelectedAnswer(rawSelected);

            boolean isCorrect = normalizedSelected != null
                    && q.getCorrectAnswer() != null
                    && normalizedSelected.equalsIgnoreCase(q.getCorrectAnswer().trim());

            if (isCorrect) {
                correctCount++;
            } else {
                String topic = q.getTopic() != null && !q.getTopic().isBlank() ? q.getTopic().trim() : "Core Concepts";
                missedTopics.add(topic);
            }

            AssessmentAnswer ans = new AssessmentAnswer(q.getAssessmentId(), q.getId(), normalizedSelected, isCorrect);
            gradedAnswers.add(ans);
        }

        int total = questions.size();
        double percentage = ((double) correctCount / total) * 100.0;
        boolean passed = percentage >= PASSING_THRESHOLD_PERCENTAGE;

        String suggestions = buildLearningSuggestions(passed, correctCount, total, percentage, missedTopics);
        return new ScoringResult(total, correctCount, percentage, passed, gradedAnswers, suggestions);
    }

    private String normalizeSelectedAnswer(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String upper = raw.trim().toUpperCase();
        if (!upper.equals("A") && !upper.equals("B") && !upper.equals("C") && !upper.equals("D")) {
            throw new ValidationException("Invalid selected answer option '" + raw + "'. Must be A, B, C, or D.");
        }
        return upper;
    }

    private String buildLearningSuggestions(boolean passed,
                                            int correctCount,
                                            int total,
                                            double percentage,
                                            Set<String> missedTopics) {
        if (passed) {
            if (missedTopics.isEmpty()) {
                return "Outstanding mastery! You answered every question correctly across all topics.";
            }
            return "Great job passing with " + String.format(Locale.US, "%.0f%%", percentage)
                    + ". Consider briefly reviewing: " + String.join(", ", missedTopics) + ".";
        }
        String topicsText = missedTopics.isEmpty()
                ? "the core concepts in your task description"
                : String.join(", ", missedTopics);
        return String.format(Locale.US,
                "You scored %d/%d (%.0f%%), below the required %.0f%% threshold. Focus your review on: %s. "
                        + "Read through each explanation below before retrying with a fresh set of questions.",
                correctCount, total, percentage, PASSING_THRESHOLD_PERCENTAGE, topicsText);
    }
}
