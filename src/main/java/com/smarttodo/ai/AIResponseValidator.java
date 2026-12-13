package com.smarttodo.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.smarttodo.model.AssessmentQuestion;
import com.smarttodo.model.QuestionDifficulty;

import java.util.*;

/**
 * Validates and parses structured JSON responses from external AI providers into
 * verified AssessmentQuestion models. Never trusts unvalidated AI output.
 */
public class AIResponseValidator {
    public static final int MIN_QUESTIONS = 5;
    public static final int MAX_QUESTIONS = 10;

    public List<AssessmentQuestion> parseAndValidate(String rawResponse) throws AIServiceException {
        return parseAndValidate(rawResponse, Collections.emptyList());
    }

    public List<AssessmentQuestion> parseAndValidate(String rawResponse, List<String> previousQuestions)
            throws AIServiceException {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "AI returned an empty response.");
        }

        String cleaned = stripMarkdownFences(rawResponse.trim());
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(cleaned);
        } catch (JsonSyntaxException e) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "AI response was not valid JSON.", e);
        }

        JsonArray questionsArray = extractQuestionsArray(parsed);
        if (questionsArray == null || questionsArray.isEmpty()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "AI response did not contain any assessment questions.");
        }

        Set<String> previousNormalized = new HashSet<>();
        if (previousQuestions != null) {
            for (String prev : previousQuestions) {
                if (prev != null && !prev.isBlank()) {
                    previousNormalized.add(normalizeForDuplicateCheck(prev));
                }
            }
        }

        List<AssessmentQuestion> validated = new ArrayList<>();
        Set<String> seenInAssessment = new HashSet<>();

        for (int i = 0; i < questionsArray.size(); i++) {
            JsonElement elem = questionsArray.get(i);
            if (!elem.isJsonObject()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                        "Question at index " + i + " is not a JSON object.");
            }
            AssessmentQuestion q = parseSingleQuestion(elem.getAsJsonObject(), i);
            String normText = normalizeForDuplicateCheck(q.getQuestionText());

            if (!seenInAssessment.add(normText)) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                        "AI generated duplicate question: \"" + q.getQuestionText() + "\".");
            }

            if (previousNormalized.contains(normText)) {
                // Skip repeated questions from prior attempts if enough remain, otherwise reject
                continue;
            }

            validated.add(q);
            if (validated.size() == MAX_QUESTIONS) {
                break;
            }
        }

        if (validated.size() < MIN_QUESTIONS) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "AI generated " + validated.size() + " valid unique questions, but at least "
                            + MIN_QUESTIONS + " are required.");
        }

        for (int i = 0; i < validated.size(); i++) {
            validated.get(i).setQuestionIndex(i);
        }

        return validated;
    }

    private JsonArray extractQuestionsArray(JsonElement parsed) throws AIServiceException {
        if (parsed.isJsonArray()) {
            return parsed.getAsJsonArray();
        }
        if (parsed.isJsonObject()) {
            JsonObject obj = parsed.getAsJsonObject();
            if (obj.has("questions") && obj.get("questions").isJsonArray()) {
                return obj.getAsJsonArray("questions");
            }
        }
        throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                "AI JSON must contain a 'questions' array.");
    }

    private AssessmentQuestion parseSingleQuestion(JsonObject obj, int index) throws AIServiceException {
        String extId = getOptionalString(obj, "id", "questionId", "question_id");
        if (extId == null || extId.isBlank()) {
            extId = "Q" + (index + 1);
        }

        String questionText = getRequiredString(obj, index, "question", "questionText", "question_text");
        String[] options = extractFourOptions(obj, index);
        String correctAnswer = extractCorrectAnswer(obj, index);
        String explanation = getRequiredString(obj, index, "explanation", "rationale");
        String difficultyRaw = getOptionalString(obj, "difficulty");
        if (difficultyRaw == null || difficultyRaw.isBlank()) {
            difficultyRaw = "MEDIUM";
        }
        String topic = getOptionalString(obj, "topic", "subject");
        if (topic == null || topic.isBlank()) {
            topic = "Core Concept";
        }

        AssessmentQuestion q = new AssessmentQuestion();
        q.setQuestionIndex(index);
        q.setExternalQuestionId(extId);
        q.setQuestionText(questionText);
        q.setOptionA(options[0]);
        q.setOptionB(options[1]);
        q.setOptionC(options[2]);
        q.setOptionD(options[3]);
        q.setCorrectAnswer(correctAnswer);
        q.setExplanation(explanation);
        q.setDifficulty(QuestionDifficulty.fromString(difficultyRaw));
        q.setTopic(topic);
        return q;
    }

    private String[] extractFourOptions(JsonObject obj, int index) throws AIServiceException {
        String a = null, b = null, c = null, d = null;

        if (obj.has("options") && !obj.get("options").isJsonNull()) {
            JsonElement optElem = obj.get("options");
            if (optElem.isJsonObject()) {
                JsonObject optObj = optElem.getAsJsonObject();
                a = getOptionalString(optObj, "A", "a");
                b = getOptionalString(optObj, "B", "b");
                c = getOptionalString(optObj, "C", "c");
                d = getOptionalString(optObj, "D", "d");
            } else if (optElem.isJsonArray()) {
                JsonArray arr = optElem.getAsJsonArray();
                if (arr.size() != 4) {
                    throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                            "Question " + (index + 1) + " must provide exactly 4 answer options.");
                }
                a = arr.get(0).isJsonNull() ? null : arr.get(0).getAsString();
                b = arr.get(1).isJsonNull() ? null : arr.get(1).getAsString();
                c = arr.get(2).isJsonNull() ? null : arr.get(2).getAsString();
                d = arr.get(3).isJsonNull() ? null : arr.get(3).getAsString();
            }
        } else {
            a = getOptionalString(obj, "optionA", "option_a");
            b = getOptionalString(obj, "optionB", "option_b");
            c = getOptionalString(obj, "optionC", "option_c");
            d = getOptionalString(obj, "optionD", "option_d");
        }

        String[] opts = {a, b, c, d};
        Set<String> uniqueCheck = new HashSet<>();
        for (int i = 0; i < 4; i++) {
            if (opts[i] == null || opts[i].trim().isEmpty()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                        "Question " + (index + 1) + " has a missing or empty answer option.");
            }
            opts[i] = opts[i].trim();
            if (!uniqueCheck.add(opts[i].toLowerCase())) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                        "Question " + (index + 1) + " has duplicate answer options.");
            }
        }
        return opts;
    }

    private String extractCorrectAnswer(JsonObject obj, int index) throws AIServiceException {
        String raw = getRequiredString(obj, index, "correctAnswer", "correct_answer", "answer");
        String normalized = raw.trim().toUpperCase();
        if (!normalized.equals("A") && !normalized.equals("B")
                && !normalized.equals("C") && !normalized.equals("D")) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "Question " + (index + 1) + " has an invalid correct answer reference: '" + raw + "'. Expected A, B, C, or D.");
        }
        return normalized;
    }

    private String getRequiredString(JsonObject obj, int index, String... keys) throws AIServiceException {
        String value = getOptionalString(obj, keys);
        if (value == null || value.trim().isEmpty()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE,
                    "Question " + (index + 1) + " is missing required field '" + keys[0] + "'.");
        }
        return value.trim();
    }

    private String getOptionalString(JsonObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                JsonElement el = obj.get(key);
                if (el.isJsonPrimitive()) {
                    return el.getAsString();
                }
            }
        }
        return null;
    }

    private String stripMarkdownFences(String raw) {
        String text = raw.trim();
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline > 0) {
                text = text.substring(firstNewline + 1);
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
        }
        return text.trim();
    }

    public static String normalizeForDuplicateCheck(String text) {
        if (text == null) return "";
        return text.toLowerCase().replaceAll("[^a-z0-9\\s]", "").replaceAll("\\s+", " ").trim();
    }
}
