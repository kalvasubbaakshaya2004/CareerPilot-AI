package com.careerpilot.ai;

public interface AiProviderClient {
    String providerName();
    boolean isConfigured();
    String generateJson(String systemPrompt, String userPrompt);

    default AiRawResponse generateJsonWithMetadata(String systemPrompt, String userPrompt) {
        return new AiRawResponse(generateJson(systemPrompt, userPrompt), providerName(), null);
    }

    record AiRawResponse(String content, String provider, String model) {}
}

