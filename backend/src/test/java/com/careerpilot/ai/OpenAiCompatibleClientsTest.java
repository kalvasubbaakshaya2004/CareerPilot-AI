package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiCompatibleClientsTest {

    @Test
    void groqShouldRejectPlaceholderKeyWithoutCallingApi() {
        AiProperties props = new AiProperties();
        props.getGroq().setApiKey("your_groq_api_key_here");
        RestClient restClient = RestClient.builder()
                .requestFactory(new SimpleClientHttpRequestFactory())
                .build();
        GroqAiClient client = new GroqAiClient(restClient, props, new ObjectMapper());

        assertFalse(client.isConfigured());
        AiServiceException ex = assertThrows(AiServiceException.class, () -> client.generateJson("sys", "user"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("GROQ_API_KEY"));
    }

    @Test
    void groqShouldSendJsonObjectRequestAndRetry503WithBackoff() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(150);
        props.getGroq().setApiKey("gsk-test-key");
        props.getGroq().setBaseUrl("https://api.groq.com/openai/v1/");
        props.getGroq().setModel("openai/gpt-oss-120b");

        String endpoint = "https://api.groq.com/openai/v1/chat/completions";
        server.expect(requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer gsk-test-key"))
                .andExpect(jsonPath("$.model").value("openai/gpt-oss-120b"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(endpoint))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":\"{\\\"atsScore\\\":88}\"}}]}",
                        MediaType.APPLICATION_JSON
                ));

        List<Long> delays = new ArrayList<>();
        GroqAiClient client = new GroqAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        String result = client.generateJson("sys", "user");

        assertEquals("{\"atsScore\":88}", result);
        assertEquals(List.of(150L), delays);
        server.verify();
    }

    @Test
    void groqShouldNotRetryOn401Or404() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(100);
        props.getGroq().setApiKey("bad-key");
        props.getGroq().setBaseUrl("https://api.groq.com/openai/v1");
        props.getGroq().setModel("openai/gpt-oss-120b");

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        List<Long> delays = new ArrayList<>();
        GroqAiClient client = new GroqAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        AiServiceException ex = assertThrows(AiServiceException.class, () -> client.generateJson("sys", "user"));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertTrue(ex.getMessage().contains("GROQ_API_KEY"));
        assertTrue(delays.isEmpty());
        server.verify();
    }

    @Test
    void openRouterShouldSendAttributionHeadersAndRetry502And504() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AiProperties props = new AiProperties();
        props.setMaxRetries(2);
        props.setRetryDelayMs(100);
        props.getOpenrouter().setApiKey("or-test-key");
        props.getOpenrouter().setBaseUrl("https://openrouter.ai/api/v1");
        props.getOpenrouter().setModel("openrouter/free");

        String endpoint = "https://openrouter.ai/api/v1/chat/completions";
        server.expect(requestTo(endpoint))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer or-test-key"))
                .andExpect(header("HTTP-Referer", "http://localhost:8501"))
                .andExpect(header("X-Title", "CareerPilot AI"))
                .andExpect(jsonPath("$.model").value("openrouter/free"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        server.expect(requestTo(endpoint))
                .andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));
        server.expect(requestTo(endpoint))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":\"{\\\"matchScore\\\":81}\"}}]}",
                        MediaType.APPLICATION_JSON
                ));

        List<Long> delays = new ArrayList<>();
        OpenRouterAiClient client = new OpenRouterAiClient(builder.build(), props, new ObjectMapper(), delays::add);
        String result = client.generateJson("sys", "user");

        assertEquals("{\"matchScore\":81}", result);
        assertEquals(List.of(100L, 200L), delays);
        server.verify();
    }
}
