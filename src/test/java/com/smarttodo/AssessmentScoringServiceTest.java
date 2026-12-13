package com.smarttodo;

import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.service.AssessmentScoringService;
import com.smarttodo.util.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class AssessmentScoringServiceTest {

    private final AssessmentScoringService scoringService = new AssessmentScoringService();

    private List<AssessmentQuestion> createQuestions(int count) {
        List<AssessmentQuestion> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            AssessmentQuestion q = new AssessmentQuestion();
            q.setId((long) (i + 1));
            q.setAssessmentId(100L);
            q.setQuestionIndex(i);
            q.setQuestionText("Question " + (i + 1));
            q.setOptionA("Alpha");
            q.setOptionB("Beta");
            q.setOptionC("Gamma");
            q.setOptionD("Delta");
            q.setCorrectAnswer("A");
            q.setExplanation("Alpha is correct.");
            q.setTopic("Topic " + (i + 1));
            list.add(q);
        }
        return list;
    }

    private Map<Long, String> buildAnswers(int total, int correctCount) {
        Map<Long, String> map = new HashMap<>();
        for (int i = 0; i < total; i++) {
            map.put((long) (i + 1), i < correctCount ? "A" : "B");
        }
        return map;
    }

    @Test
    @DisplayName("5 questions: 3/5 = 60% passes; 2/5 = 40% fails")
    void testFiveQuestionScoring() {
        List<AssessmentQuestion> questions = createQuestions(5);

        AssessmentScoringService.ScoringResult pass = scoringService.score(questions, buildAnswers(5, 3));
        assertEquals(3, pass.getCorrectAnswers());
        assertEquals(60.0, pass.getScorePercentage(), 0.001);
        assertTrue(pass.isPassed());

        AssessmentScoringService.ScoringResult fail = scoringService.score(questions, buildAnswers(5, 2));
        assertEquals(2, fail.getCorrectAnswers());
        assertEquals(40.0, fail.getScorePercentage(), 0.001);
        assertFalse(fail.isPassed());
    }

    @Test
    @DisplayName("Exact 50% threshold passes on 6, 8, and 10 question assessments")
    void testExactFiftyPercentThresholdPasses() {
        // 6 questions: 3/6 = 50% -> PASS
        AssessmentScoringService.ScoringResult r6 = scoringService.score(createQuestions(6), buildAnswers(6, 3));
        assertEquals(50.0, r6.getScorePercentage(), 0.001);
        assertTrue(r6.isPassed());

        // 8 questions: 4/8 = 50% -> PASS
        AssessmentScoringService.ScoringResult r8 = scoringService.score(createQuestions(8), buildAnswers(8, 4));
        assertEquals(50.0, r8.getScorePercentage(), 0.001);
        assertTrue(r8.isPassed());

        // 10 questions: 5/10 = 50% -> PASS
        AssessmentScoringService.ScoringResult r10Pass = scoringService.score(createQuestions(10), buildAnswers(10, 5));
        assertEquals(50.0, r10Pass.getScorePercentage(), 0.001);
        assertTrue(r10Pass.isPassed());

        // 10 questions: 4/10 = 40% -> FAIL
        AssessmentScoringService.ScoringResult r10Fail = scoringService.score(createQuestions(10), buildAnswers(10, 4));
        assertEquals(40.0, r10Fail.getScorePercentage(), 0.001);
        assertFalse(r10Fail.isPassed());
    }

    @Test
    @DisplayName("Invalid answer selection throws ValidationException")
    void testAnswerValidationRejectsInvalidLetter() {
        List<AssessmentQuestion> questions = createQuestions(5);
        Map<Long, String> invalid = Map.of(1L, "Z");
        assertThrows(ValidationException.class, () -> scoringService.score(questions, invalid));
    }
}
