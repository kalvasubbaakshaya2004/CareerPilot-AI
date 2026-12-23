package com.careerpilot.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class GroqAiClient extends AbstractOpenAiCompatibleClient {

    private static final String DEFAULT_BASE_URL = "https://api.groq.com/openai/v1";
    private static final String DEFAULT_MODEL = "openai/gpt-oss-120b";

    @Autowired
    public GroqAiClient(RestClient aiRestClient, AiProperties properties, ObjectMapper objectMapper) {
        this(aiRestClient, properties, objectMapper, Thread::sleep);
    }

    GroqAiClient(
            RestClient aiRestClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            AiRetrySupport.Sleeper sleeper) {
        super(aiRestClient, properties, objectMapper, sleeper);
    }

    @Override
    public String providerName() {
        return "groq";
    }

    @Override
    protected AiProperties.ProviderConfig providerConfig() {
        return properties.getGroq();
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
        return "GROQ_API_KEY";
    }

    @Override
    protected String placeholderApiKey() {
        return "your_groq_api_key_here";
    }

    @Override
    protected String signupUrl() {
        return "https://console.groq.com/keys";
    }
}

