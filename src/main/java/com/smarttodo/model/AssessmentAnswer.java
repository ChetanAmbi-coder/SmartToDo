package com.smarttodo.model;

/**
 * Represents a user's selected answer to an AssessmentQuestion.
 */
public class AssessmentAnswer {
    private Long id;
    private Long assessmentId;
    private Long questionId;
    private String selectedAnswer; // "A", "B", "C", "D", or null if unanswered
    private boolean correct;

    public AssessmentAnswer() {
    }

    public AssessmentAnswer(Long assessmentId, Long questionId, String selectedAnswer, boolean correct) {
        this.assessmentId = assessmentId;
        this.questionId = questionId;
        this.selectedAnswer = selectedAnswer;
        this.correct = correct;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(Long assessmentId) {
        this.assessmentId = assessmentId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public String getSelectedAnswer() {
        return selectedAnswer;
    }

    public void setSelectedAnswer(String selectedAnswer) {
        this.selectedAnswer = selectedAnswer != null ? selectedAnswer.trim().toUpperCase() : null;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }
}
