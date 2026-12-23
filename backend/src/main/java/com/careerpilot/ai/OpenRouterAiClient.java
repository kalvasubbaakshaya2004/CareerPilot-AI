package com.careerpilot.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * OpenRouter free-tier AI client using OpenAI-compatible chat completions.
 */
@Component
public class OpenRouterAiClient extends AbstractOpenAiCompatibleClient {

    private static final String DEFAULT_BASE_URL = "https://openrouter.ai/api/v1";
    private static final String DEFAULT_MODEL = "openrouter/free";

    @Autowired
    public OpenRouterAiClient(RestClient aiRestClient, AiProperties properties, ObjectMapper objectMapper) {
        this(aiRestClient, properties, objectMapper, Thread::sleep);
    }

    OpenRouterAiClient(
            RestClient aiRestClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            AiRetrySupport.Sleeper sleeper) {
        super(aiRestClient, properties, objectMapper, sleeper);
    }

    @Override
    public String providerName() {
        return "openrouter";
    }

    @Override
    protected AiProperties.ProviderConfig providerConfig() {
        return properties.getOpenrouter();
    }

    @Override
    protected String defaultBaseUrl() {
        return DEFAULT_BASE_URL;
    }

    @Override
    protected String defaultModel() {
        return DEFAULT_MODEL;
    }

    @Override
    protected String apiKeyEnvVar() {
        return "OPENROUTER_API_KEY";
    }

    @Override
    protected String placeholderApiKey() {
        return "your_openrouter_api_key_here";
    }

    @Override
    protected String signupUrl() {
        return "https://openrouter.ai/keys";
    }

    @Override
    protected void applyExtraHeaders(HttpHeaders headers) {
        headers.set("HTTP-Referer", "http://localhost:8501");
        headers.set("X-Title", "CareerPilot AI");
    }
}
