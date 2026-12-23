package com.careerpilot.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "careerpilot.ai")
public class AiProperties {

    private String provider = "groq";
    private List<String> fallbackProviders = new ArrayList<>(List.of("openrouter", "gemini"));
    private int maxRetries = 2;
    private long retryDelayMs = 500L;
    private int connectTimeoutMs = 8_000;
    private int readTimeoutMs = 20_000;
    private ProviderConfig groq = new ProviderConfig();
    private ProviderConfig openrouter = new ProviderConfig();
    private ProviderConfig gemini = new ProviderConfig();

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public List<String> getFallbackProviders() {
        return fallbackProviders;
    }

    public void setFallbackProviders(List<String> fallbackProviders) {
        this.fallbackProviders = fallbackProviders != null ? fallbackProviders : new ArrayList<>();
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries) {
        this.maxRetries = Math.max(0, maxRetries);
    }

    public long getRetryDelayMs() {
        return retryDelayMs;
    }

    public void setRetryDelayMs(long retryDelayMs) {
        this.retryDelayMs = Math.max(0L, retryDelayMs);
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = Math.max(1_000, connectTimeoutMs);
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = Math.max(1_000, readTimeoutMs);
    }

    public ProviderConfig getGemini() {
        return gemini;
    }

    public void setGemini(ProviderConfig gemini) {
        this.gemini = gemini;
    }

    public ProviderConfig getGroq() {
        return groq;
    }

    public void setGroq(ProviderConfig groq) {
        this.groq = groq;
    }

    public ProviderConfig getOpenrouter() {
        return openrouter;
    }

    public void setOpenrouter(ProviderConfig openrouter) {
        this.openrouter = openrouter;
    }

    public static class ProviderConfig {
        private String apiKey = "";
        private String model = "";
        private String baseUrl = "";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }
    }
}

