package com.smarttodo.service;

import com.smarttodo.ai.AIProviderClient;
import com.smarttodo.ai.AIResponseValidator;
import com.smarttodo.ai.AIServiceException;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.model.Subtask;
import com.smarttodo.model.Task;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Generates contextual, subject-adaptive multiple-choice assessments using an external AI provider.
 * Always executes asynchronously when requested by the UI layer and strictly validates AI output.
 */
public class AIQuestionGenerationService {
    private static final ExecutorService AI_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "kinetra-ai-worker");
        t.setDaemon(true);
        return t;
    });

    private final AIProviderClient providerClient;
    private final AIResponseValidator responseValidator;

    public AIQuestionGenerationService(AIProviderClient providerClient) {
        this(providerClient, new AIResponseValidator());
    }

    public AIQuestionGenerationService(AIProviderClient providerClient, AIResponseValidator responseValidator) {
        this.providerClient = providerClient;
        this.responseValidator = responseValidator;
    }

    /**
     * Determines an appropriate question count between 5 and 10 based on task complexity and available context.
     */
    public int determineQuestionCount(Task task) {
        if (task == null) {
            return AIResponseValidator.MIN_QUESTIONS;
        }
        int score = 0;
        if (task.getDescription() != null && task.getDescription().trim().length() > 60) {
            score += 2;
        } else if (task.getDescription() != null && !task.getDescription().trim().isEmpty()) {
            score += 1;
        }
        if (task.getLearningObjective() != null && !task.getLearningObjective().trim().isEmpty()) {
            score += 2;
        }
        if (task.getSubtasks() != null && task.getSubtasks().size() >= 3) {
            score += 2;
        } else if (task.getSubtasks() != null && !task.getSubtasks().isEmpty()) {
            score += 1;
        }
        if (task.getEstimatedDuration() >= 90) {
            score += 2;
        } else if (task.getEstimatedDuration() >= 45) {
            score += 1;
        }
        if (task.getNotes() != null && task.getNotes().trim().length() > 40) {
            score += 1;
        }

        int count = 5 + (int) Math.round(score / 2.0);
        return Math.max(AIResponseValidator.MIN_QUESTIONS, Math.min(AIResponseValidator.MAX_QUESTIONS, count));
    }

    public List<AssessmentQuestion> generateQuestions(Task task, List<String> previousQuestions, int attemptNumber)
            throws AIServiceException {
        if (task == null || task.getTitle() == null || task.getTitle().isBlank()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "Task title is required to generate an assessment.");
        }

        int targetCount = determineQuestionCount(task);
        String systemPrompt = buildSystemPrompt();
        String userPrompt = buildUserPrompt(task, targetCount, previousQuestions, attemptNumber);

        String rawResponse = providerClient.generateStructuredJson(systemPrompt, userPrompt);
        return responseValidator.parseAndValidate(rawResponse,
                previousQuestions != null ? previousQuestions : Collections.emptyList());
    }

    public CompletableFuture<List<AssessmentQuestion>> generateQuestionsAsync(Task task,
                                                                            List<String> previousQuestions,
                                                                            int attemptNumber) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return generateQuestions(task, previousQuestions, attemptNumber);
            } catch (AIServiceException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, AI_EXECUTOR);
    }

    public String buildSystemPrompt() {
        return """
            You are Kinetra AI, an expert subject-agnostic educational assessor.
            Your role is to verify whether a learner genuinely understands the topic of their task
            across ANY discipline (computer science, mathematics, physics, economics, finance, marketing,
            history, business communication, languages, medicine, etc.).

            Rules:
            1. Generate multiple-choice questions strictly tailored to the task's actual subject and context.
            2. Never generate generic productivity or unrelated trivia questions.
            3. Cover diverse subtopics, combining conceptual and practical understanding.
            4. Every question must be grammatically clear, unambiguous, and have exactly 4 distinct options (A, B, C, D) and 1 correct answer.
            5. Include a difficulty ('EASY', 'MEDIUM', or 'HARD'), a short topic label, and a concise explanation of why the correct answer is right.
            6. Do NOT repeat questions from earlier attempts if previous questions are provided.
            7. Output ONLY valid JSON matching this schema:
            {
              "questions": [
                {
                  "id": "Q1",
                  "question": "...",
                  "options": {
                    "A": "...",
                    "B": "...",
                    "C": "...",
                    "D": "..."
                  },
                  "correctAnswer": "A",
                  "explanation": "...",
                  "difficulty": "MEDIUM",
                  "topic": "..."
                }
              ]
            }
            """;
    }

    public String buildUserPrompt(Task task, int targetCount, List<String> previousQuestions, int attemptNumber) {
        StringBuilder sb = new StringBuilder();
        sb.append("Generate exactly ").append(targetCount)
          .append(" unique multiple-choice questions (must be between 5 and 10) for attempt #")
          .append(attemptNumber).append(".\n\n");

        sb.append("Task Title: ").append(task.getTitle()).append("\n");
        if (task.getDescription() != null && !task.getDescription().isBlank()) {
            sb.append("Description: ").append(task.getDescription().trim()).append("\n");
        }
        if (task.getLearningObjective() != null && !task.getLearningObjective().isBlank()) {
            sb.append("Learning Objective / Focus Topics: ").append(task.getLearningObjective().trim()).append("\n");
        }
        if (task.getCategory() != null && task.getCategory().getName() != null) {
            sb.append("Category / Domain: ").append(task.getCategory().getName()).append("\n");
        }
        if (task.getProject() != null && task.getProject().getName() != null) {
            sb.append("Project Context: ").append(task.getProject().getName()).append("\n");
        }
        if (task.getNotes() != null && !task.getNotes().isBlank()) {
            sb.append("Additional Notes: ").append(task.getNotes().trim()).append("\n");
        }
        if (task.getSubtasks() != null && !task.getSubtasks().isEmpty()) {
            sb.append("Subtasks covered:\n");
            for (Subtask s : task.getSubtasks()) {
                sb.append("- ").append(s.getTitle()).append("\n");
            }
        }
        if (previousQuestions != null && !previousQuestions.isEmpty()) {
            sb.append("\nPreviously asked questions (DO NOT repeat or closely paraphrase these):\n");
            int limit = Math.min(previousQuestions.size(), 25);
            for (int i = 0; i < limit; i++) {
                sb.append("- ").append(previousQuestions.get(i)).append("\n");
            }
        }
        return sb.toString();
    }
}
