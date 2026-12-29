package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class AiDeadlineAndCooldownTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void retryOnRateLimitFalseShouldFailFastWithoutSleeping() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(500);
        props.setRetryOnRateLimit(false);
        props.getGroq().setApiKey("gsk-test");
        props.getGroq().setBaseUrl("https://api.groq.com/openai/v1");
        props.getGroq().setModel("openai/gpt-oss-120b");

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        List<Long> delays = new ArrayList<>();
        GroqAiClient client = new GroqAiClient(builder.build(), props, objectMapper, delays::add);

        AiServiceException ex = assertThrows(AiServiceException.class, () -> client.generateJson("sys", "user"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertTrue(delays.isEmpty(), "HTTP 429 must not retry on same provider when retryOnRateLimit=false");
        server.verify();
    }

    @Test
    void providerCooldownShouldSkipRateLimitedPrimaryOnSubsequentRequest() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("gemini"));
        props.setProviderCooldownSeconds(60);

        AtomicInteger groqCalls = new AtomicInteger();
        AtomicInteger geminiCalls = new AtomicInteger();

        AiProviderClient groq = new AiProviderClient() {
            @Override public String providerName() { return "groq"; }
            @Override public boolean isConfigured() { return true; }
            @Override public String generateJson(String s, String u) {
                groqCalls.incrementAndGet();
                throw new AiServiceException("Groq 429", HttpStatus.TOO_MANY_REQUESTS);
            }
        };
        AiProviderClient gemini = new AiProviderClient() {
            @Override public String providerName() { return "gemini"; }
            @Override public boolean isConfigured() { return true; }
            @Override public String generateJson(String s, String u) {
                geminiCalls.incrementAndGet();
                return "{\"atsScore\":85,\"summary\":\"ok\",\"strengths\":[\"Java\"],\"weaknesses\":[],\"suggestions\":[],\"extractedSkills\":[\"Java\"]}";
            }
        };

        AiCareerService service = new AiCareerService(List.of(groq, gemini), props, objectMapper);
        assertEquals(85, service.analyzeResume("Java resume", "SWE").atsScore());
        assertEquals(85, service.analyzeResume("Java resume", "SWE").atsScore());

        assertEquals(1, groqCalls.get(), "Rate-limited provider should be skipped during cooldown");
        assertEquals(2, geminiCalls.get());
    }
}
