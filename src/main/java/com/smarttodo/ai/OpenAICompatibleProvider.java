package com.smarttodo.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.smarttodo.config.AIConfig;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

/**
 * OpenAI-compatible Chat Completions client using Java 21 HttpClient.
 * Works with OpenAI, Groq, OpenRouter, Together, Azure OpenAI-compatible gateways, or local Ollama.
 */
public class OpenAICompatibleProvider implements AIProviderClient {
    private final AIConfig config;
    private final HttpClient httpClient;

    public OpenAICompatibleProvider(AIConfig config) {
        this(config, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(15, config.getTimeoutSeconds())))
                .build());
    }

    public OpenAICompatibleProvider(AIConfig config, HttpClient httpClient) {
        this.config = config;
        this.httpClient = httpClient;
    }

    @Override
    public String generateStructuredJson(String systemPrompt, String userPrompt) throws AIServiceException {
        String apiKey = config.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.MISSING_API_KEY,
                    "Kinetra AI API key is not configured. Set KINETRA_AI_API_KEY (or OPENAI_API_KEY) in your environment."
            );
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("model", config.getModel());
        payload.addProperty("temperature", 0.4);

        JsonObject responseFormat = new JsonObject();
        responseFormat.addProperty("type", "json_object");
        payload.add("response_format", responseFormat);

        JsonArray messages = new JsonArray();
        JsonObject sysMsg = new JsonObject();
        sysMsg.addProperty("role", "system");
        sysMsg.addProperty("content", systemPrompt);
        messages.add(sysMsg);

        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userPrompt);
        messages.add(userMsg);
        payload.add("messages", messages);

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(config.getBaseUrl()))
                    .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.API_ERROR,
                    "Invalid Kinetra AI endpoint URL configuration.",
                    e
            );
        }

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException e) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.TIMEOUT,
                    "Kinetra AI request timed out after " + config.getTimeoutSeconds() + " seconds. Please retry.",
                    e
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AIServiceException(
                    AIServiceException.ErrorType.NETWORK_ERROR,
                    "Kinetra AI request was interrupted.",
                    e
            );
        } catch (IOException e) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.NETWORK_ERROR,
                    "Unable to reach Kinetra AI service. Check your internet connection and endpoint settings.",
                    e
            );
        }

        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.AUTH_ERROR,
                    "Kinetra AI authentication failed (HTTP " + status + "). Verify your environment API key."
            );
        }
        if (status == 429) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.RATE_LIMIT,
                    "Kinetra AI rate limit reached (HTTP 429). Please wait a moment and try again."
            );
        }
        if (status < 200 || status >= 300) {
            String detail = extractSafeErrorMessage(response.body());
            throw new AIServiceException(
                    AIServiceException.ErrorType.API_ERROR,
                    "Kinetra AI service returned HTTP status " + status + (detail != null ? ": " + detail : ".")
            );
        }

        return extractAssistantContent(response.body());
    }

    private String extractSafeErrorMessage(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) return null;
        try {
            JsonObject root = JsonParser.parseString(rawBody).getAsJsonObject();
            if (root.has("error") && root.get("error").isJsonObject()) {
                JsonObject err = root.getAsJsonObject("error");
                if (err.has("message") && !err.get("message").isJsonNull()) {
                    return err.get("message").getAsString();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String extractAssistantContent(String rawBody) throws AIServiceException {
        if (rawBody == null || rawBody.isBlank()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Empty response from AI provider.");
        }
        try {
            JsonObject root = JsonParser.parseString(rawBody).getAsJsonObject();
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "AI response contained no choices.");
            }
            JsonObject first = choices.get(0).getAsJsonObject();
            JsonObject message = first.getAsJsonObject("message");
            if (message == null || !message.has("content") || message.get("content").isJsonNull()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "AI response message content is missing.");
            }
            return message.get("content").getAsString();
        } catch (AIServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Malformed AI provider response envelope.", e);
        }
    }
}
