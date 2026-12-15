package com.smarttodo;

import com.smarttodo.ai.AIResponseValidator;
import com.smarttodo.ai.AIServiceException;
import com.smarttodo.ai.GeminiProvider;
import com.smarttodo.ai.OpenAICompatibleProvider;
import com.smarttodo.config.AIConfig;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.model.QuestionDifficulty;
import com.smarttodo.model.Subtask;
import com.smarttodo.model.Task;
import com.smarttodo.service.AIQuestionGenerationService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class AIResponseValidatorAndConfigTest {

    private final AIResponseValidator validator = new AIResponseValidator();

    private String buildSampleQuestionsJson(int count, int startIndex) {
        StringBuilder sb = new StringBuilder("{\"questions\":[");
        for (int i = 0; i < count; i++) {
            int n = startIndex + i;
            if (i > 0) sb.append(",");
            sb.append(String.format("""
                {
                  "id": "Q%d",
                  "question": "Conceptual question number %d about Java concurrency?",
                  "options": {
                    "A": "Option A for %d",
                    "B": "Option B for %d",
                    "C": "Option C for %d",
                    "D": "Option D for %d"
                  },
                  "correctAnswer": "B",
                  "explanation": "Option B accurately describes concurrency rule %d.",
                  "difficulty": "%s",
                  "topic": "Synchronization"
                }
                """, n, n, n, n, n, n, n, (i % 3 == 0 ? "EASY" : (i % 3 == 1 ? "MEDIUM" : "HARD"))));
        }
        sb.append("]}");
        return sb.toString();
    }

    @Test
    @DisplayName("Parses valid 5-question and 10-question structured JSON responses")
    void testValidResponseParsing() throws AIServiceException {
        List<AssessmentQuestion> five = validator.parseAndValidate(buildSampleQuestionsJson(5, 1));
        assertEquals(5, five.size());
        assertEquals("B", five.get(0).getCorrectAnswer());
        assertEquals(QuestionDifficulty.EASY, five.get(0).getDifficulty());

        String fencedTen = "```json\n" + buildSampleQuestionsJson(10, 1) + "\n```";
        List<AssessmentQuestion> ten = validator.parseAndValidate(fencedTen);
        assertEquals(10, ten.size());
        assertEquals(9, ten.get(9).getQuestionIndex());
    }

    @Test
    @DisplayName("Rejects invalid JSON, empty responses, and missing questions")
    void testRejectsInvalidJsonAndMissingQuestions() {
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate("not json at all"));
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(""));
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate("{\"questions\":[]}"));
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(buildSampleQuestionsJson(4, 1)));
    }

    @Test
    @DisplayName("Rejects missing answer options and duplicate options")
    void testRejectsBadOptions() {
        String missingOption = """
            {"questions":[
              {"question":"Q1","options":{"A":"1","B":"2","C":"3"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q2","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q3","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q4","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q5","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"}
            ]}
            """;
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(missingOption));

        String duplicateOption = """
            {"questions":[
              {"question":"Q1","options":{"A":"Same","B":"Same","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q2","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q3","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q4","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q5","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"}
            ]}
            """;
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(duplicateOption));
    }

    @Test
    @DisplayName("Rejects duplicate questions within assessment and invalid correct-answer references")
    void testRejectsDuplicateQuestionsAndInvalidCorrectAnswer() {
        String duplicateQuestion = """
            {"questions":[
              {"question":"What is a race condition?","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"What is a race condition?!","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q3","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q4","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q5","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"}
            ]}
            """;
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(duplicateQuestion));

        String invalidAnswer = """
            {"questions":[
              {"question":"Q1","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"E","explanation":"exp"},
              {"question":"Q2","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q3","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q4","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"},
              {"question":"Q5","options":{"A":"1","B":"2","C":"3","D":"4"},"correctAnswer":"A","explanation":"exp"}
            ]}
            """;
        assertThrows(AIServiceException.class, () -> validator.parseAndValidate(invalidAnswer));
    }

    @Test
    @DisplayName("Filters repeated questions from previous attempts and ensures uniqueness")
    void testPreviousQuestionFilteringOnRetry() throws AIServiceException {
        String payload = buildSampleQuestionsJson(6, 1);
        List<String> previous = List.of("Conceptual question number 1 about Java concurrency?");

        List<AssessmentQuestion> filtered = validator.parseAndValidate(payload, previous);
        assertEquals(5, filtered.size());
        assertFalse(filtered.stream()
                .anyMatch(q -> q.getQuestionText().contains("number 1")));
    }

    @Test
    @DisplayName("AIConfig reads from environment lookup and never exposes secrets in summary")
    void testAIConfigSecurityAndDefaults() {
        Map<String, String> env = Map.of(
                AIConfig.ENV_PROVIDER, "gemini",
                AIConfig.ENV_API_KEY, "super-secret-token-value",
                AIConfig.ENV_MODEL, "gemini-2.0-flash"
        );
        AIConfig cfg = new AIConfig(env::get);
        assertTrue(cfg.isConfigured());
        assertEquals("gemini", cfg.getProvider());
        assertEquals("gemini-2.0-flash", cfg.getModel());
        assertFalse(cfg.getConfigurationSummary().contains("super-secret-token-value"));

        AIConfig defaultGeminiCfg = new AIConfig(Map.of(
                AIConfig.ENV_PROVIDER, "gemini",
                AIConfig.ENV_API_KEY, "key"
        )::get);
        assertEquals("gemini-3.5-flash-lite", defaultGeminiCfg.getModel());

        AIConfig emptyCfg = new AIConfig(k -> null);
        assertFalse(emptyCfg.isConfigured());

        OpenAICompatibleProvider openAiNoKey = new OpenAICompatibleProvider(emptyCfg);
        AIServiceException ex1 = assertThrows(AIServiceException.class,
                () -> openAiNoKey.generateStructuredJson("sys", "user"));
        assertEquals(AIServiceException.ErrorType.MISSING_API_KEY, ex1.getErrorType());

        GeminiProvider geminiNoKey = new GeminiProvider(emptyCfg);
        AIServiceException ex2 = assertThrows(AIServiceException.class,
                () -> geminiNoKey.generateStructuredJson("sys", "user"));
        assertEquals(AIServiceException.ErrorType.MISSING_API_KEY, ex2.getErrorType());
    }

    @Test
    @DisplayName("Question generation prompt adapts to task context and complexity")
    void testPromptAdaptationAndCountScaling() {
        AIQuestionGenerationService genService = new AIQuestionGenerationService((sys, usr) -> buildSampleQuestionsJson(5, 1));

        Task simple = new Task("Study Business Communication");
        simple.setEstimatedDuration(20);
        assertEquals(5, genService.determineQuestionCount(simple));

        Task complex = new Task("Learn Java Multithreading");
        complex.setDescription("Understand threads, thread lifecycle, synchronization, race conditions, deadlocks, and executors in depth.");
        complex.setLearningObjective("Master concurrent Java programming and thread safety primitives.");
        complex.setEstimatedDuration(120);
        complex.setNotes("Cover wait/notify, volatile, ReentrantLock, and CompletableFuture.");
        complex.setSubtasks(List.of(
                new Subtask(1L, "Thread lifecycle"),
                new Subtask(1L, "Synchronization"),
                new Subtask(1L, "Locks and atomics")
        ));
        assertTrue(genService.determineQuestionCount(complex) >= 8);
        assertTrue(genService.determineQuestionCount(complex) <= 10);

        String prompt = genService.buildUserPrompt(complex, 9, List.of("Old Q1"), 2);
        assertTrue(prompt.contains("Learn Java Multithreading"));
        assertTrue(prompt.contains("Master concurrent Java programming"));
        assertTrue(prompt.contains("Old Q1"));
    }

    @Test
    @DisplayName("GeminiProvider auto-discovers active Flash model when default model returns HTTP 404")
    void testGemini404AutoModelDiscovery() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            int port = server.getAddress().getPort();
            server.createContext("/v1beta/models", exchange -> {
                String path = exchange.getRequestURI().getPath();
                byte[] respBytes;
                int status;
                if (path.equals("/v1beta/models") && "GET".equals(exchange.getRequestMethod())) {
                    status = 200;
                    respBytes = """
                        {
                          "models": [
                            {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]},
                            {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-3.5-flash-lite", "supportedGenerationMethods": ["generateContent"]}
                          ]
                        }
                        """.getBytes(StandardCharsets.UTF_8);
                } else if (path.endsWith("/retired-model:generateContent") || path.endsWith("/gemini-2.5-flash:generateContent")) {
                    status = 404;
                    respBytes = "{\"error\":{\"message\":\"model is not found\"}}"
                            .getBytes(StandardCharsets.UTF_8);
                } else if (path.endsWith("/gemini-3.5-flash-lite:generateContent")) {
                    status = 200;
                    respBytes = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"questions\\\":[]}\"}]}}]}"
                            .getBytes(StandardCharsets.UTF_8);
                } else {
                    status = 404;
                    respBytes = "{}".getBytes(StandardCharsets.UTF_8);
                }
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, respBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(respBytes);
                }
            });
            server.start();

            AIConfig cfg = new AIConfig(Map.of(
                    AIConfig.ENV_PROVIDER, "gemini",
                    AIConfig.ENV_API_KEY, "test-key",
                    AIConfig.ENV_BASE_URL, "http://127.0.0.1:" + port + "/v1beta/models",
                    AIConfig.ENV_MODEL, "retired-model"
            )::get);

            GeminiProvider provider = new GeminiProvider(cfg);
            String result = provider.generateStructuredJson("sys", "user");
            assertEquals("{\"questions\":[]}", result);
        } finally {
            server.stop(0);
        }
    }
}
