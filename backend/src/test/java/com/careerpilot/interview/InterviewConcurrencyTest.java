package com.careerpilot.interview;

import com.careerpilot.ai.AiProviderClient;
import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.security.SecurityProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Verifies duplicate/concurrent evaluation requests cannot call external AI simultaneously
 * because DB lock claiming runs in an independent short transaction outside the AI call.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InterviewConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecurityProperties securityProperties;

    @MockBean
    private GeminiAiClient geminiAiClient;

    @Test
    void concurrentEvaluationsShouldReturn409AndCallAiOnlyOnce() throws Exception {
        String email = "concurrency-" + UUID.randomUUID() + "@example.com";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Concurrency Tester",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie = reg.getResponse().getCookie(securityProperties.getCookieName());

        AtomicInteger evalAiCalls = new AtomicInteger(0);
        CountDownLatch aiEntered = new CountDownLatch(1);
        CountDownLatch releaseAi = new CountDownLatch(1);

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenAnswer(inv -> {
            String sys = inv.getArgument(0);
            if (sys.contains("Generate exactly")) {
                return new AiProviderClient.AiRawResponse("""
                        {
                          "questions": [
                            {
                              "category": "TECHNICAL",
                              "question": "Explain database indexing trade-offs in MySQL InnoDB.",
                              "guidance": "Mention B-Tree lookups and write amplification."
                            }
                          ]
                        }
                        """, "gemini", "gemini-3.5-flash-lite");
            }
            evalAiCalls.incrementAndGet();
            aiEntered.countDown();
            releaseAi.await(5, TimeUnit.SECONDS);
            return new AiProviderClient.AiRawResponse("""
                    {
                      "overallScore": 8,
                      "rubricScores": {"correctness": 8, "completeness": 8, "clarity": 8, "relevance": 8},
                      "feedback": "Good discussion of B-Tree index lookup vs write overhead.",
                      "strengths": ["Clear trade-off summary"],
                      "improvements": ["Mention covering indexes"],
                      "missingConcepts": ["Clustered index leaf nodes"],
                      "mistakes": [],
                      "actionableFeedback": ["Review InnoDB B+Tree layout"],
                      "sampleAnswer": "InnoDB stores rows in a clustered B+Tree primary index..."
                    }
                    """, "gemini", "gemini-3.5-flash-lite");
        });

        String sessionJson = mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Backend Engineer",
                                  "difficulty": "JUNIOR",
                                  "focusArea": "TECHNICAL",
                                  "questionCount": 3
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long sessionId = objectMapper.readTree(sessionJson).get("id").asLong();
        Long questionId = objectMapper.readTree(sessionJson).get("questions").get(0).get("id").asLong();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = pool.submit(() -> mockMvc.perform(
                    post("/api/interviews/questions/{id}/evaluate", questionId)
                            .with(csrf()).cookie(cookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"answer\":\"Indexes use B+Tree structures to speed up reads at the cost of extra disk space and slower writes.\"}"))
                    .andReturn().getResponse().getStatus());

            assertTrue(aiEntered.await(5, TimeUnit.SECONDS), "First evaluation should enter AI call");

            Future<Integer> second = pool.submit(() -> mockMvc.perform(
                    post("/api/interviews/questions/{id}/evaluate", questionId)
                            .with(csrf()).cookie(cookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"answer\":\"Second overlapping request attempting duplicate evaluation on the same question.\"}"))
                    .andReturn().getResponse().getStatus());

            int secondStatus = second.get(5, TimeUnit.SECONDS);
            assertEquals(409, secondStatus, "Overlapping evaluation must fail fast with HTTP 409 Conflict");

            releaseAi.countDown();
            int firstStatus = first.get(5, TimeUnit.SECONDS);
            assertEquals(200, firstStatus, "First evaluation must succeed with HTTP 200");
            assertEquals(1, evalAiCalls.get(), "External AI should be invoked only once for concurrent requests");

            // Lock must be released so a later sequential re-evaluation succeeds
            mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", questionId)
                            .with(csrf()).cookie(cookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"answer\":\"Sequential re-evaluation with covering index and clustered leaf-node details.\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.evaluationCount").value(2))
                    .andExpect(jsonPath("$.reEvaluated").value(true));
        } finally {
            releaseAi.countDown();
            pool.shutdownNow();
            mockMvc.perform(delete("/api/interviews/sessions/{id}", sessionId).with(csrf()).cookie(cookie))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void concurrentNextQuestionGenerationShouldReturn409AndCallAiOnlyOnce() throws Exception {
        String email = "next-lock-" + UUID.randomUUID() + "@example.com";
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Next Lock Tester",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie = reg.getResponse().getCookie(securityProperties.getCookieName());

        AtomicInteger nextAiCalls = new AtomicInteger(0);
        CountDownLatch nextEntered = new CountDownLatch(1);
        CountDownLatch releaseNext = new CountDownLatch(1);

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenAnswer(inv -> {
            String sys = inv.getArgument(0);
            if (sys.contains("Requested Format:") && sys.contains("Generate ONE fresh")) {
                if (nextAiCalls.incrementAndGet() == 1) {
                    return new AiProviderClient.AiRawResponse("""
                            {
                              "questionType": "CONCEPTUAL",
                              "category": "TECHNICAL",
                              "topic": "Core Java & Collections",
                              "question": "Explain how HashMap handles hash collisions in Java 17.",
                              "guidance": "Cover buckets, linked lists, and treeification threshold.",
                              "progressiveHints": ["Think about bucket data structures.", "Threshold is 8 nodes."],
                              "structuredPayload": {}
                            }
                            """, "gemini", "gemini-3.5-flash-lite");
                }
                nextEntered.countDown();
                releaseNext.await(5, TimeUnit.SECONDS);
                return new AiProviderClient.AiRawResponse("""
                        {
                          "questionType": "CONCEPTUAL",
                          "category": "TECHNICAL",
                          "topic": "JVM & Multithreading",
                          "question": "How does the Java Memory Model enforce visibility with volatile variables?",
                          "guidance": "Cover happens-before edges and CPU cache flushing.",
                          "progressiveHints": ["Consider happens-before rules.", "Visibility vs atomicity."],
                          "structuredPayload": {}
                        }
                        """, "gemini", "gemini-3.5-flash-lite");
            }
            return new AiProviderClient.AiRawResponse("""
                    {
                      "overallScore": 8,
                      "rubricScores": {"correctness": 8, "completeness": 8, "clarity": 8, "relevance": 8},
                      "feedback": "Solid explanation of HashMap collision resolution.",
                      "strengths": ["Clear treeification threshold"],
                      "improvements": ["Mention resizing"],
                      "missingConcepts": [],
                      "mistakes": [],
                      "actionableFeedback": ["Review load factor"],
                      "sampleAnswer": "HashMap converts long bucket chains to red-black trees..."
                    }
                    """, "gemini", "gemini-3.5-flash-lite");
        });

        String sessionJson = mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Java Backend Developer",
                                  "roleTrack": "JAVA_BACKEND",
                                  "companyCategory": "PRODUCT",
                                  "mode": "ADAPTIVE",
                                  "difficulty": "JUNIOR",
                                  "questionTypes": ["CONCEPTUAL"],
                                  "questionCount": 3
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long sessionId = objectMapper.readTree(sessionJson).get("id").asLong();
        Long q1Id = objectMapper.readTree(sessionJson).get("questions").get(0).get("id").asLong();

        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q1Id)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"HashMap uses an array of buckets with linked lists that convert into balanced trees when a bucket exceeds the threshold.\"}"))
                .andExpect(status().isOk());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = pool.submit(() -> mockMvc.perform(
                    post("/api/interviews/sessions/{id}/next", sessionId)
                            .with(csrf()).cookie(cookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"requestFollowUp\": false}"))
                    .andReturn().getResponse().getStatus());

            assertTrue(nextEntered.await(5, TimeUnit.SECONDS), "First next-question request should enter AI call");

            Future<Integer> second = pool.submit(() -> mockMvc.perform(
                    post("/api/interviews/sessions/{id}/next", sessionId)
                            .with(csrf()).cookie(cookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"requestFollowUp\": false}"))
                    .andReturn().getResponse().getStatus());

            int secondStatus = second.get(5, TimeUnit.SECONDS);
            assertEquals(409, secondStatus, "Overlapping next-question generation must return 409 Conflict");

            releaseNext.countDown();
            assertEquals(200, first.get(5, TimeUnit.SECONDS));
            assertEquals(2, nextAiCalls.get(), "AI should be called only once for initial Q1 + once for concurrent Q2");
        } finally {
            releaseNext.countDown();
            pool.shutdownNow();
            mockMvc.perform(delete("/api/interviews/sessions/{id}", sessionId).with(csrf()).cookie(cookie))
                    .andExpect(status().isNoContent());
        }
    }
}
