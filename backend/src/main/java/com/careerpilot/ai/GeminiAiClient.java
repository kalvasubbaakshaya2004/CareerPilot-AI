package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Component
public class GeminiAiClient implements AiProviderClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiAiClient.class);
    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";

    private final RestClient restClient;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final AiRetrySupport.Sleeper sleeper;

    @Autowired
    public GeminiAiClient(RestClient aiRestClient, AiProperties properties, ObjectMapper objectMapper) {
        this(aiRestClient, properties, objectMapper, Thread::sleep);
    }

    GeminiAiClient(
            RestClient aiRestClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            AiRetrySupport.Sleeper sleeper) {
        this.restClient = aiRestClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.sleeper = sleeper;
    }

    @Override
    public String providerName() {
        return "gemini";
    }

    @Override
    public boolean isConfigured() {
        String key = properties.getGemini().getApiKey();
        return key != null && !key.isBlank() && !key.trim().equals("your_gemini_api_key_here");
    }

    @Override
    public String generateJson(String systemPrompt, String userPrompt) {
        return generateJsonWithMetadata(systemPrompt, userPrompt).content();
    }

    @Override
    public AiRawResponse generateJsonWithMetadata(String systemPrompt, String userPrompt) {
        if (!isConfigured()) {
            throw new AiServiceException(
                    "GEMINI_API_KEY is not configured. Add a free-tier key from https://aistudio.google.com/apikey to your .env file.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        AiProperties.ProviderConfig cfg = properties.getGemini();
        String baseUrl = normalizeBaseUrl(cfg.getBaseUrl());
        String model = normalizeModel(cfg.getModel());
        String apiKey = cfg.getApiKey().trim();
        String url = String.format("%s/models/%s:generateContent", baseUrl, model);

        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
                "generationConfig", Map.of(
                        "temperature", 0.3,
                        "responseMimeType", "application/json"
                )
        );

        String rawResponse = AiRetrySupport.executeWithRetry(
                providerName(),
                properties,
                sleeper,
                () -> restClient.post()
                        .uri(url)
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class),
                ex -> mapResponseException(ex, model),
                ex -> new AiServiceException("Unable to reach Gemini API (network/timeout). Verify internet connectivity.", HttpStatus.SERVICE_UNAVAILABLE, ex)
        );

        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.isNull() || textNode.asText().isBlank()) {
                throw new AiServiceException("Gemini returned an empty response.", HttpStatus.BAD_GATEWAY);
            }
            String actualModel = root.path("modelVersion").asText("").trim();
            if (actualModel.isEmpty()) {
                actualModel = model;
            }
            return new AiRawResponse(textNode.asText(), providerName(), actualModel);
        } catch (AiServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiServiceException("Failed to parse Gemini API response.", HttpStatus.BAD_GATEWAY, ex);
        }
    }

    private AiServiceException mapResponseException(RestClientResponseException ex, String model) {
        int statusCode = ex.getStatusCode().value();
        log.warn("Gemini API returned status {} for model {}", statusCode, model);
        if (statusCode == 429) {
            return new AiServiceException("Gemini free-tier rate limit reached. Please wait a moment and retry.", HttpStatus.TOO_MANY_REQUESTS, ex);
        }
        if (statusCode == 404) {
            return new AiServiceException(
                    "Gemini model '" + model + "' was not found or is no longer supported (HTTP 404). Update GEMINI_MODEL to a supported model such as " + DEFAULT_MODEL + ".",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
        if (statusCode == 502 || statusCode == 503 || statusCode == 504) {
            return new AiServiceException("Gemini API is temporarily experiencing high demand (HTTP " + statusCode + "). Please wait a moment and retry.", HttpStatus.SERVICE_UNAVAILABLE, ex);
        }
        if (statusCode == 400 || statusCode == 401 || statusCode == 403) {
            return new AiServiceException("Gemini API rejected the request or API key (HTTP " + statusCode + "). Check GEMINI_API_KEY and GEMINI_MODEL.", HttpStatus.BAD_GATEWAY, ex);
        }
        return new AiServiceException("Gemini API request failed with status " + statusCode, HttpStatus.BAD_GATEWAY, ex);
    }

    private static String normalizeBaseUrl(String rawBaseUrl) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = rawBaseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? DEFAULT_BASE_URL : trimmed;
    }

    private static String normalizeModel(String rawModel) {
        if (rawModel == null || rawModel.isBlank()) {
            return DEFAULT_MODEL;
        }
        String trimmed = rawModel.trim();
        if (trimmed.startsWith("models/")) {
            trimmed = trimmed.substring("models/".length());
        }
        return trimmed.isEmpty() ? DEFAULT_MODEL : trimmed;
    }
}

