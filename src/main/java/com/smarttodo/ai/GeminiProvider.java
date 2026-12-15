package com.smarttodo.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Google Gemini REST API adapter using x-goog-api-key header (never exposing key in URL).
 * Automatically discovers and tries active generateContent models if a configured/retired model returns HTTP 404.
 */
public class GeminiProvider implements AIProviderClient {
    private static final List<String> PREFERRED_MODELS = List.of(
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.6-flash",
            "gemini-3.7-flash",
            "gemini-3.8-flash"
    );
    private static final int MAX_FALLBACK_ATTEMPTS = 6;

    private final AIConfig config;
    private final HttpClient httpClient;
    private volatile String resolvedFallbackModel;

    public GeminiProvider(AIConfig config) {
        this(config, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(15, config.getTimeoutSeconds())))
                .build());
    }

    public GeminiProvider(AIConfig config, HttpClient httpClient) {
        this.config = config;
        this.httpClient = httpClient;
    }

    @Override
    public String generateStructuredJson(String systemPrompt, String userPrompt) throws AIServiceException {
        String apiKey = config.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.MISSING_API_KEY,
                    "Kinetra AI API key is not configured. Set KINETRA_AI_API_KEY (or GEMINI_API_KEY) in your environment."
            );
        }

        String baseUrl = config.getBaseUrl().replaceAll("/+$", "");
        String activeModel = resolvedFallbackModel != null
                ? resolvedFallbackModel
                : normalizeModelName(config.getModel());
        JsonObject payload = buildPayload(systemPrompt, userPrompt);

        HttpResponse<String> response = sendGenerateRequest(buildEndpoint(baseUrl, activeModel), apiKey, payload);
        if (response.statusCode() == 404 && !baseUrl.endsWith(":generateContent")) {
            List<String> candidates = buildFallbackCandidates(baseUrl, apiKey, activeModel);
            int tried = 0;
            for (String candidate : candidates) {
                if (tried >= MAX_FALLBACK_ATTEMPTS) {
                    break;
                }
                tried++;
                HttpResponse<String> retryResponse = sendGenerateRequest(buildEndpoint(baseUrl, candidate), apiKey, payload);
                response = retryResponse;
                if (retryResponse.statusCode() != 404) {
                    if (retryResponse.statusCode() >= 200 && retryResponse.statusCode() < 300) {
                        resolvedFallbackModel = candidate;
                    }
                    break;
                }
            }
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

        return extractCandidateText(response.body());
    }

    private JsonObject buildPayload(String systemPrompt, String userPrompt) {
        JsonObject payload = new JsonObject();

        JsonObject sysPart = new JsonObject();
        sysPart.addProperty("text", systemPrompt);
        JsonArray sysParts = new JsonArray();
        sysParts.add(sysPart);
        JsonObject sysInstruction = new JsonObject();
        sysInstruction.add("parts", sysParts);
        payload.add("system_instruction", sysInstruction);

        JsonObject userPart = new JsonObject();
        userPart.addProperty("text", userPrompt);
        JsonArray userParts = new JsonArray();
        userParts.add(userPart);
        JsonObject contentObj = new JsonObject();
        contentObj.add("parts", userParts);
        JsonArray contents = new JsonArray();
        contents.add(contentObj);
        payload.add("contents", contents);

        JsonObject genConfig = new JsonObject();
        genConfig.addProperty("temperature", 0.4);
        genConfig.addProperty("responseMimeType", "application/json");
        payload.add("generationConfig", genConfig);

        return payload;
    }

    private String normalizeModelName(String model) {
        if (model == null) return "";
        return model.trim().replaceFirst("^models/", "");
    }

    private String buildEndpoint(String baseUrl, String model) {
        if (baseUrl.endsWith(":generateContent")) {
            return baseUrl;
        }
        return baseUrl + "/" + normalizeModelName(model) + ":generateContent";
    }

    private HttpResponse<String> sendGenerateRequest(String endpoint, String apiKey, JsonObject payload)
            throws AIServiceException {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new AIServiceException(
                    AIServiceException.ErrorType.API_ERROR,
                    "Invalid Gemini API endpoint URL configuration.",
                    e
            );
        }

        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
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
                    "Unable to reach Kinetra AI service. Check your internet connection.",
                    e
            );
        }
    }

    private List<String> buildFallbackCandidates(String baseUrl, String apiKey, String failedModel) {
        Set<String> ordered = new LinkedHashSet<>();
        List<String> discovered = discoverEligibleModels(baseUrl, apiKey, failedModel);

        // 1. Prefer verified current Flash models if present in discovered list (or when discovery returns empty)
        for (String preferred : PREFERRED_MODELS) {
            if (!preferred.equals(failedModel) && (discovered.isEmpty() || discovered.contains(preferred))) {
                ordered.add(preferred);
            }
        }
        // 2. Any other discovered 3.x+ flash models
        for (String model : discovered) {
            String lower = model.toLowerCase();
            if (lower.contains("flash") && !lower.contains("2.0") && !lower.contains("2.5") && !lower.contains("latest")) {
                ordered.add(model);
            }
        }
        // 3. Remaining discovered eligible models
        ordered.addAll(discovered);
        // 4. Always ensure preferred defaults are available as last resort
        for (String preferred : PREFERRED_MODELS) {
            if (!preferred.equals(failedModel)) {
                ordered.add(preferred);
            }
        }
        return new ArrayList<>(ordered);
    }

    private List<String> discoverEligibleModels(String baseUrl, String apiKey, String failedModel) {
        List<String> eligible = new ArrayList<>();
        try {
            HttpRequest listReq = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl))
                    .timeout(Duration.ofSeconds(Math.min(15, config.getTimeoutSeconds())))
                    .header("x-goog-api-key", apiKey)
                    .GET()
                    .build();
            HttpResponse<String> listResp = httpClient.send(listReq, HttpResponse.BodyHandlers.ofString());
            if (listResp.statusCode() < 200 || listResp.statusCode() >= 300 || listResp.body() == null) {
                return eligible;
            }
            JsonObject root = JsonParser.parseString(listResp.body()).getAsJsonObject();
            JsonArray models = root.getAsJsonArray("models");
            if (models == null || models.isEmpty()) {
                return eligible;
            }

            for (JsonElement elem : models) {
                if (!elem.isJsonObject()) continue;
                JsonObject m = elem.getAsJsonObject();
                String name = m.has("name") ? normalizeModelName(m.get("name").getAsString()) : "";
                if (name.isEmpty() || name.equals(failedModel)) continue;
                if (!supportsGenerateContent(m)) continue;
                String lower = name.toLowerCase();
                if (!lower.contains("gemini")) continue;
                if (lower.contains("embedding") || lower.contains("tts") || lower.contains("image")
                        || lower.contains("audio") || lower.contains("robotics") || lower.contains("live")
                        || lower.contains("transcribe") || lower.contains("computer-use")
                        || lower.contains("deep-research") || lower.contains("nano-banana")) {
                    continue;
                }
                eligible.add(name);
            }
        } catch (Exception ignored) {
        }
        return eligible;
    }

    private boolean supportsGenerateContent(JsonObject modelObj) {
        if (!modelObj.has("supportedGenerationMethods") || !modelObj.get("supportedGenerationMethods").isJsonArray()) {
            return false;
        }
        for (JsonElement method : modelObj.getAsJsonArray("supportedGenerationMethods")) {
            if (method.isJsonPrimitive() && "generateContent".equalsIgnoreCase(method.getAsString())) {
                return true;
            }
        }
        return false;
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

    private String extractCandidateText(String rawBody) throws AIServiceException {
        if (rawBody == null || rawBody.isBlank()) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Empty response from Gemini API.");
        }
        try {
            JsonObject root = JsonParser.parseString(rawBody).getAsJsonObject();
            JsonArray candidates = root.getAsJsonArray("candidates");
            if (candidates == null || candidates.isEmpty()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Gemini response contained no candidates.");
            }
            JsonObject content = candidates.get(0).getAsJsonObject().getAsJsonObject("content");
            JsonArray parts = content.getAsJsonArray("parts");
            if (parts == null || parts.isEmpty()) {
                throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Gemini response parts are missing.");
            }
            return parts.get(0).getAsJsonObject().get("text").getAsString();
        } catch (AIServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new AIServiceException(AIServiceException.ErrorType.INVALID_RESPONSE, "Malformed Gemini response envelope.", e);
        }
    }
}
