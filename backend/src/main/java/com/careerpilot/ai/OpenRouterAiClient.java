package com.careerpilot.ai;

import com.careerpilot.security.SecurityProperties;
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
    private static final String DEFAULT_REFERER = "http://localhost:8501";

    private final String httpReferer;

    @Autowired
    public OpenRouterAiClient(
            RestClient aiRestClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            SecurityProperties securityProperties) {
        super(aiRestClient, properties, objectMapper, Thread::sleep);
        String configured = securityProperties != null ? securityProperties.getFrontendBaseUrl() : null;
        this.httpReferer = (configured != null && !configured.isBlank()) ? configured.trim() : DEFAULT_REFERER;
    }

    OpenRouterAiClient(
            RestClient aiRestClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            AiRetrySupport.Sleeper sleeper) {
        super(aiRestClient, properties, objectMapper, sleeper);
        this.httpReferer = DEFAULT_REFERER;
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
        headers.set("HTTP-Referer", httpReferer);
        headers.set("X-Title", "CareerPilot AI");
    }
}
