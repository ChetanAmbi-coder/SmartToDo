package com.smarttodo.ai;

/**
 * Replaceable adapter interface for external AI providers capable of returning structured JSON.
 */
public interface AIProviderClient {
    /**
     * Sends a prompt to the configured AI provider and returns the raw structured JSON text payload.
     */
    String generateStructuredJson(String systemPrompt, String userPrompt) throws AIServiceException;
}
