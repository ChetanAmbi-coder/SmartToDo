package com.smarttodo.ai;

import com.smarttodo.config.AIConfig;

/**
 * Resolves the configured AIProviderClient implementation without coupling callers to one vendor.
 */
public class AIProviderFactory {
    private final AIConfig config;

    public AIProviderFactory(AIConfig config) {
        this.config = config;
    }

    public AIProviderClient createClient() {
        String provider = config.getProvider();
        if ("gemini".equalsIgnoreCase(provider)) {
            return new GeminiProvider(config);
        }
        return new OpenAICompatibleProvider(config);
    }
}
