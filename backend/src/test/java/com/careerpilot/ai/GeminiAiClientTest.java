package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiAiClientTest {

    @Test
    void shouldFailGracefullyWhenApiKeyMissing() {
        AiProperties props = new AiProperties();
        props.getGemini().setApiKey("your_gemini_api_key_here");
        RestClient restClient = RestClient.builder()
                .requestFactory(new SimpleClientHttpRequestFactory())
                .build();
        GeminiAiClient client = new GeminiAiClient(restClient, props, new ObjectMapper());

        assertFalse(client.isConfigured());
        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.generateJson("sys", "user")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("GEMINI_API_KEY"));
    }

    @Test
    void shouldCallGenerateContentWithNormalizedUrlAndParseResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(0);
        props.getGemini().setApiKey("test-api-key");
        props.getGemini().setBaseUrl("https://generativelanguage.googleapis.com/v1beta/");
        props.getGemini().setModel("models/gemini-3.5-flash-lite");

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-api-key"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("sys"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("user"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andRespond(withSuccess(
                        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"atsScore\\\":90}\"}]}}]}",
                        MediaType.APPLICATION_JSON
                ));

        GeminiAiClient client = new GeminiAiClient(builder.build(), props, new ObjectMapper(), millis -> {});
        String result = client.generateJson("sys", "user");

        assertEquals("{\"atsScore\":90}", result);
        server.verify();
    }

    @Test
    void shouldNotRetryOn404ModelNotFound() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(100);
        props.getGemini().setApiKey("test-api-key");
        props.getGemini().setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        props.getGemini().setModel("gemini-2.5-flash");

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        List<Long> delays = new ArrayList<>();
        GeminiAiClient client = new GeminiAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.generateJson("sys", "user")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertTrue(ex.getMessage().contains("HTTP 404"));
        assertTrue(delays.isEmpty(), "Should not retry 404 errors");
        server.verify();
    }

    @Test
    void shouldNotRetryOnAuthFailure401() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(100);
        props.getGemini().setApiKey("bad-key");
        props.getGemini().setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        props.getGemini().setModel("gemini-3.5-flash-lite");

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        List<Long> delays = new ArrayList<>();
        GeminiAiClient client = new GeminiAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.generateJson("sys", "user")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertTrue(delays.isEmpty(), "Should not retry 401 auth errors");
        server.verify();
    }

    @Test
    void shouldRetryTransient503And429WithExponentialBackoffAndSucceed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(200);
        props.getGemini().setApiKey("test-api-key");
        props.getGemini().setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        props.getGemini().setModel("gemini-3.5-flash-lite");

        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
        server.expect(requestTo(endpoint)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(endpoint)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(endpoint)).andRespond(withSuccess(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"ok\\\":true}\"}]}}]}",
                MediaType.APPLICATION_JSON
        ));

        List<Long> delays = new ArrayList<>();
        GeminiAiClient client = new GeminiAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        String result = client.generateJson("sys", "user");

        assertEquals("{\"ok\":true}", result);
        assertEquals(List.of(200L, 400L), delays);
        server.verify();
    }

    @Test
    void shouldRetryNetworkTimeoutAndExhaustToServiceUnavailable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(100);
        props.getGemini().setApiKey("test-api-key");
        props.getGemini().setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        props.getGemini().setModel("gemini-3.5-flash-lite");

        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(endpoint)).andRespond(req -> {
                throw new ResourceAccessException("Read timed out", new IOException("Read timed out"));
            });
        }

        List<Long> delays = new ArrayList<>();
        GeminiAiClient client = new GeminiAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> client.generateJson("sys", "user")
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals(List.of(100L, 200L), delays);
        server.verify();
    }
}

