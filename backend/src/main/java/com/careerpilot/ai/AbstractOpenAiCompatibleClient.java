package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * Shared base implementation for OpenAI-compatible chat-completion providers (Groq, OpenRouter).
 */
abstract class AbstractOpenAiCompatibleClient implements AiProviderClient {

    private static final Logger log = LoggerFactory.getLogger(AbstractOpenAiCompatibleClient.class);

    private final RestClient restClient;
    protected final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final AiRetrySupport.Sleeper sleeper;

    protected AbstractOpenAiCompatibleClient(
            RestClient restClient,
            AiProperties properties,
            ObjectMapper objectMapper,
            AiRetrySupport.Sleeper sleeper) {
        this.restClient = restClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.sleeper = sleeper;
    }

    protected abstract AiProperties.ProviderConfig providerConfig();

    protected abstract String defaultBaseUrl();

    protected abstract String defaultModel();

    protected abstract String apiKeyEnvVar();

    protected abstract String placeholderApiKey();

    protected abstract String signupUrl();

    protected void applyExtraHeaders(HttpHeaders headers) {
        // Subclasses may add provider-specific headers such as HTTP-Referer / X-Title.
    }

    @Override
    public boolean isConfigured() {
        String key = providerConfig().getApiKey();
        return key != null && !key.isBlank() && !key.trim().equals(placeholderApiKey());
    }

    @Override
    public String generateJson(String systemPrompt, String userPrompt) {
        return generateJsonWithMetadata(systemPrompt, userPrompt).content();
    }

    @Override
    public AiRawResponse generateJsonWithMetadata(String systemPrompt, String userPrompt) {
        if (!isConfigured()) {
            throw new AiServiceException(
                    apiKeyEnvVar() + " is not configured. Add a free-tier key from " + signupUrl() + " to your .env file.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        AiProperties.ProviderConfig cfg = providerConfig();
        String baseUrl = normalizeBaseUrl(cfg.getBaseUrl(), defaultBaseUrl());
        String model = normalizeModel(cfg.getModel(), defaultModel());
        String apiKey = cfg.getApiKey().trim();
        String url = baseUrl + "/chat/completions";

        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.3,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        String rawResponse = AiRetrySupport.executeWithRetry(
                providerName(),
                properties,
                sleeper,
                () -> restClient.post()
                        .uri(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .headers(this::applyExtraHeaders)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class),
                ex -> mapResponseException(ex, model),
                ex -> new AiServiceException(
                        "Unable to reach " + displayName() + " API (network/timeout). Verify internet connectivity.",
                        HttpStatus.SERVICE_UNAVAILABLE,
                        ex
                )
        );

        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            if (contentNode.isMissingNode() || contentNode.isNull() || contentNode.asText().isBlank()) {
                throw new AiServiceException(displayName() + " returned an empty response.", HttpStatus.BAD_GATEWAY);
            }
            String actualModel = root.path("model").asText("").trim();
            if (actualModel.isEmpty()) {
                actualModel = model;
            }
            return new AiRawResponse(contentNode.asText(), providerName(), actualModel);
        } catch (AiServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiServiceException("Failed to parse " + displayName() + " API response.", HttpStatus.BAD_GATEWAY, ex);
        }
    }

    private AiServiceException mapResponseException(RestClientResponseException ex, String model) {
        int statusCode = ex.getStatusCode().value();
        log.warn("{} API returned status {} for model {}", displayName(), statusCode, model);
        if (statusCode == 429) {
            return new AiServiceException(
                    displayName() + " free-tier rate limit reached (HTTP 429). Please retry shortly.",
                    HttpStatus.TOO_MANY_REQUESTS,
                    ex
            );
        }
        if (statusCode == 401 || statusCode == 403) {
            return new AiServiceException(
                    displayName() + " API rejected the API key (HTTP " + statusCode + "). Check " + apiKeyEnvVar() + ".",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
        if (statusCode == 404) {
            return new AiServiceException(
                    displayName() + " model '" + model + "' was not found or is no longer available (HTTP 404).",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
        if (statusCode == 400) {
            return new AiServiceException(
                    displayName() + " rejected the request payload for model '" + model + "' (HTTP 400).",
                    HttpStatus.BAD_GATEWAY,
                    ex
            );
        }
        if (statusCode == 502 || statusCode == 503 || statusCode == 504) {
            return new AiServiceException(
                    displayName() + " API is temporarily unavailable (HTTP " + statusCode + ").",
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ex
            );
        }
        return new AiServiceException(
                displayName() + " API request failed with status " + statusCode,
                HttpStatus.BAD_GATEWAY,
                ex
        );
    }

    private String displayName() {
        String name = providerName();
        return name.substring(0, 1).toUpperCase() + name.substring(1);
    }

    static String normalizeBaseUrl(String rawBaseUrl, String fallback) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            return fallback;
        }
        String trimmed = rawBaseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    static String normalizeModel(String rawModel, String fallback) {
        if (rawModel == null || rawModel.isBlank()) {
            return fallback;
        }
        String trimmed = rawModel.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }
}
