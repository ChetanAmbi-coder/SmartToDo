package com.smarttodo.config;

import java.util.function.Function;

/**
 * Externalized configuration for Kinetra AI providers.
 * Reads secrets exclusively from environment variables (or JVM properties for test overrides).
 * Never hardcodes API keys and never stores secrets in SQLite or logs.
 */
public class AIConfig {
    public static final String ENV_PROVIDER = "KINETRA_AI_PROVIDER";
    public static final String ENV_API_KEY = "KINETRA_AI_API_KEY";
    public static final String ENV_OPENAI_KEY = "OPENAI_API_KEY";
    public static final String ENV_GEMINI_KEY = "GEMINI_API_KEY";
    public static final String ENV_BASE_URL = "KINETRA_AI_BASE_URL";
    public static final String ENV_MODEL = "KINETRA_AI_MODEL";
    public static final String ENV_TIMEOUT_SECONDS = "KINETRA_AI_TIMEOUT_SECONDS";

    public static final String DEFAULT_PROVIDER = "openai";
    public static final String DEFAULT_OPENAI_URL = "https://api.openai.com/v1/chat/completions";
    public static final String DEFAULT_OPENAI_MODEL = "gpt-4o-mini";
    public static final String DEFAULT_GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models";
    public static final String DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite";
    public static final int DEFAULT_TIMEOUT_SECONDS = 30;

    private final Function<String, String> envLookup;

    public AIConfig() {
        this(AIConfig::defaultLookup);
    }

    public AIConfig(Function<String, String> envLookup) {
        this.envLookup = envLookup != null ? envLookup : AIConfig::defaultLookup;
    }

    private static String defaultLookup(String name) {
        String sysProp = System.getProperty(name);
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp.trim();
        }
        String env = System.getenv(name);
        return env != null && !env.isBlank() ? env.trim() : null;
    }

    public String getProvider() {
        String p = envLookup.apply(ENV_PROVIDER);
        return p != null ? p.toLowerCase() : DEFAULT_PROVIDER;
    }

    public String getApiKey() {
        String primary = envLookup.apply(ENV_API_KEY);
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        String provider = getProvider();
        if ("gemini".equals(provider)) {
            return envLookup.apply(ENV_GEMINI_KEY);
        }
        return envLookup.apply(ENV_OPENAI_KEY);
    }

    public boolean isConfigured() {
        String key = getApiKey();
        return key != null && !key.isBlank();
    }

    public String getBaseUrl() {
        String custom = envLookup.apply(ENV_BASE_URL);
        if (custom != null && !custom.isBlank()) {
            return custom;
        }
        return "gemini".equals(getProvider()) ? DEFAULT_GEMINI_URL : DEFAULT_OPENAI_URL;
    }

    public String getModel() {
        String custom = envLookup.apply(ENV_MODEL);
        if (custom != null && !custom.isBlank()) {
            return custom;
        }
        return "gemini".equals(getProvider()) ? DEFAULT_GEMINI_MODEL : DEFAULT_OPENAI_MODEL;
    }

    public int getTimeoutSeconds() {
        String raw = envLookup.apply(ENV_TIMEOUT_SECONDS);
        if (raw == null || raw.isBlank()) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.max(5, Math.min(120, parsed));
        } catch (NumberFormatException e) {
            return DEFAULT_TIMEOUT_SECONDS;
        }
    }

    public String getConfigurationSummary() {
        return String.format("Provider: %s | Model: %s | API Key: %s",
                getProvider(),
                getModel(),
                isConfigured() ? "Configured via environment variable" : "Not configured");
    }
}
