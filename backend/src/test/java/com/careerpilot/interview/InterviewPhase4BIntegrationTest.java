package com.careerpilot.interview;

import com.careerpilot.ai.AiProviderClient;
import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.security.SecurityProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InterviewPhase4BIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecurityProperties securityProperties;

    @MockBean
    private GeminiAiClient geminiAiClient;

    private Cookie registerAndGetCookie(String fullName, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """.formatted(fullName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie(securityProperties.getCookieName());
    }

    @Test
    void catalogShouldExposeAllApprovedTracksArchetypesFormatsAndDisclaimers() throws Exception {
        Cookie cookie = registerAndGetCookie("Catalog User", "catalog@example.com");

        mockMvc.perform(get("/api/interviews/catalog").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modes", hasSize(3)))
                .andExpect(jsonPath("$.roleTracks", hasSize(13)))
                .andExpect(jsonPath("$.companyArchetypes", hasSize(6)))
                .andExpect(jsonPath("$.questionFormats", hasSize(8)))
                .andExpect(jsonPath("$.companyDisclaimer").exists())
                .andExpect(jsonPath("$.codeEvaluationDisclaimer").exists())
                .andExpect(jsonPath("$.writtenEvaluationDisclaimer").exists());
    }

    @Test
    void adaptiveFlowShouldGenerateOneQuestionTrackHintsFollowUpAdjustDifficultyAndProduceReport() throws Exception {
        Cookie cookieA = registerAndGetCookie("Adaptive User", "adaptive@example.com");
        Cookie cookieB = registerAndGetCookie("Other Adaptive", "otheradaptive@example.com");

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenReturn(
                // 1) Initial Q1
                new AiProviderClient.AiRawResponse("""
                        {
                          "questionType": "CONCEPTUAL",
                          "category": "TECHNICAL",
                          "topic": "Spring Boot & DI",
                          "question": "Explain how HikariCP connection pooling interacts with @Transactional in Spring Boot.",
                          "guidance": "Mention pool sizing and holding connections across long IO calls.",
                          "progressiveHints": [
                            "Think about when a JDBC connection is acquired and returned during a transaction.",
                            "Consider what happens if an external HTTP call runs inside @Transactional."
                          ],
                          "structuredPayload": {}
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 2) Evaluate Q1 (score 5, missing concept) -> difficulty holds at JUNIOR
                new AiProviderClient.AiRawResponse("""
                        {
                          "overallScore": 5,
                          "rubricScores": {"correctness": 5, "completeness": 4, "clarity": 6, "relevance": 5},
                          "feedback": "Partial answer covering transactions but missed connection exhaustion risks.",
                          "strengths": ["Basic transaction idea correct"],
                          "improvements": ["Connect transaction scope to pool occupancy"],
                          "missingConcepts": ["Connection pool starvation under slow external calls"],
                          "mistakes": [],
                          "actionableFeedback": ["Keep external HTTP calls outside @Transactional"],
                          "sampleAnswer": "Holding a JDBC connection open during slow HTTP IO can exhaust HikariCP."
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 3) Follow-up Q2
                new AiProviderClient.AiRawResponse("""
                        {
                          "questionType": "CONCEPTUAL",
                          "category": "TECHNICAL",
                          "topic": "Spring Boot & DI",
                          "question": "How would you restructure a payment method that calls an external gateway so it does not cause connection pool starvation?",
                          "guidance": "Separate external HTTP calls from database write transactions.",
                          "progressiveHints": [
                            "Split the workflow into phases around the database write.",
                            "Use TransactionTemplate or move the HTTP call before the transaction starts."
                          ],
                          "structuredPayload": {}
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 4) Evaluate Q2 (unassisted score 9) -> difficulty steps UP JUNIOR -> MID
                new AiProviderClient.AiRawResponse("""
                        {
                          "overallScore": 9,
                          "rubricScores": {"correctness": 9, "completeness": 9, "clarity": 9, "relevance": 9},
                          "feedback": "Excellent decomposition keeping gateway HTTP outside the DB transaction.",
                          "strengths": ["Clear separation of external IO and DB commit"],
                          "improvements": ["Mention idempotency keys"],
                          "missingConcepts": [],
                          "mistakes": [],
                          "actionableFeedback": ["Add idempotency check pattern to notes"],
                          "sampleAnswer": "Call the gateway first, then open a short transaction to persist state."
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 5) Next core Q3 (now at MID difficulty)
                new AiProviderClient.AiRawResponse("""
                        {
                          "questionType": "SQL",
                          "category": "PROBLEM_SOLVING",
                          "topic": "MySQL & Transactions",
                          "question": "Write a query to find the top 2 highest-paid employees per department handling ties cleanly.",
                          "guidance": "Use DENSE_RANK window function partitioned by department.",
                          "progressiveHints": [
                            "Consider window functions instead of GROUP BY.",
                            "Compare ROW_NUMBER vs RANK vs DENSE_RANK for ties."
                          ],
                          "structuredPayload": {
                            "dialect": "MySQL",
                            "schemaSql": "CREATE TABLE employees (id INT, dept_id INT, salary INT);",
                            "sampleData": "(1, 10, 100), (2, 10, 100), (3, 10, 90)",
                            "expectedOutputNote": "Return id, dept_id, salary"
                          }
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 6) Evaluate Q3 (unassisted score 8) -> core 2/2 reached -> COMPLETED!
                new AiProviderClient.AiRawResponse("""
                        {
                          "overallScore": 8,
                          "rubricScores": {"correctness": 8, "completeness": 8, "clarity": 8, "relevance": 8},
                          "feedback": "Accurate DENSE_RANK logic for ties (assessed logically without SQL execution).",
                          "strengths": ["Correct window partition and ordering"],
                          "improvements": ["Filter NULL salaries explicitly"],
                          "missingConcepts": ["NULL salary ordering"],
                          "mistakes": [],
                          "actionableFeedback": ["Practice composite index support for partition queries"],
                          "sampleAnswer": "WITH ranked AS (SELECT *, DENSE_RANK() OVER (...) r FROM employees) SELECT * FROM ranked WHERE r <= 2;"
                        }
                        """, "gemini", "gemini-3.5-flash-lite")
        );

        String createdJson = mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Java Backend Developer",
                                  "roleTrack": "JAVA_BACKEND",
                                  "company": "FinTech Practice",
                                  "companyCategory": "PRODUCT",
                                  "difficulty": "JUNIOR",
                                  "mode": "ADAPTIVE",
                                  "questionCount": 2,
                                  "selectedFormats": ["CONCEPTUAL"],
                                  "questionTypes": ["CONCEPTUAL", "SQL"],
                                  "maxFollowUpsPerQuestion": 1,
                                  "maxTotalFollowUps": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mode").value("ADAPTIVE"))
                .andExpect(jsonPath("$.roleTrack").value("JAVA_BACKEND"))
                .andExpect(jsonPath("$.companyCategory").value("PRODUCT"))
                .andExpect(jsonPath("$.currentDifficulty").value("JUNIOR"))
                .andExpect(jsonPath("$.completionStatus").value("NOT_STARTED"))
                .andExpect(jsonPath("$.questions", hasSize(1)))
                // Hints must NOT leak before reveal
                .andExpect(jsonPath("$.questions[0].revealedHints", hasSize(0)))
                .andExpect(jsonPath("$.questions[0].totalHints").value(2))
                .andReturn().getResponse().getContentAsString();

        JsonNode sessNode = objectMapper.readTree(createdJson);
        Long sessionId = sessNode.get("id").asLong();
        Long q1Id = sessNode.get("questions").get(0).get("id").asLong();

        // User B isolation check on all Phase 4B endpoints
        mockMvc.perform(post("/api/interviews/questions/{id}/hint", q1Id).with(csrf()).cookie(cookieB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interviews/sessions/{id}/next", sessionId).with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/interviews/sessions/{id}/report", sessionId).cookie(cookieB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interviews/sessions/{id}/complete", sessionId).with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"endEarly\":true}"))
                .andExpect(status().isNotFound());

        // Reveal progressive hint 1 -> only 1 hint returned
        mockMvc.perform(post("/api/interviews/questions/{id}/hint", q1Id).with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hintsUsedCount").value(1))
                .andExpect(jsonPath("$.totalHints").value(2))
                .andExpect(jsonPath("$.revealedHints", hasSize(1)))
                .andExpect(jsonPath("$.hintLimitReached").value(false));

        // Evaluate Q1 (hint-assisted)
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q1Id)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"@Transactional starts a transaction and borrows a connection from the pool until commit or rollback.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiScore").value(5))
                .andExpect(jsonPath("$.hintsUsedCount").value(1))
                .andExpect(jsonPath("$.evaluationMethod").value("AI_RUBRIC"));

        // Request contextual follow-up Q2
        String afterFu = mockMvc.perform(post("/api/interviews/sessions/{id}/next", sessionId)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFollowUp\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(2)))
                .andExpect(jsonPath("$.questions[1].followUp").value(true))
                .andExpect(jsonPath("$.questions[1].parentQuestionId").value(q1Id))
                .andReturn().getResponse().getContentAsString();

        Long q2Id = objectMapper.readTree(afterFu).get("questions").get(1).get("id").asLong();

        // Evaluate Q2 (unassisted, score 9 -> steps difficulty UP JUNIOR -> MID)
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q2Id)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Call the external payment gateway before opening a short TransactionTemplate block so JDBC connections are never held during network IO.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiScore").value(9));

        // Attempt second follow-up on same thread -> blocked by maxFollowUpsPerQuestion=1 (409)
        mockMvc.perform(post("/api/interviews/sessions/{id}/next", sessionId)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFollowUp\": true}"))
                .andExpect(status().isConflict());

        // Advance to next core question (Q3 SQL at MID difficulty)
        String afterQ3 = mockMvc.perform(post("/api/interviews/sessions/{id}/next", sessionId)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestFollowUp\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentDifficulty").value("MID"))
                .andExpect(jsonPath("$.questions", hasSize(3)))
                .andExpect(jsonPath("$.questions[2].questionType").value("SQL"))
                .andExpect(jsonPath("$.questions[2].difficulty").value("MID"))
                .andReturn().getResponse().getContentAsString();

        Long q3Id = objectMapper.readTree(afterQ3).get("questions").get(2).get("id").asLong();

        // Calling complete without endEarly while Q3 unanswered must fail (400)
        mockMvc.perform(post("/api/interviews/sessions/{id}/complete", sessionId)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endEarly\": false}"))
                .andExpect(status().isBadRequest());

        // Evaluate Q3 -> auto-completes session (core 2/2, 0 unanswered) + populates report
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q3Id)
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"WITH ranked AS (SELECT id, dept_id, salary, DENSE_RANK() OVER (PARTITION BY dept_id ORDER BY salary DESC) AS r FROM employees) SELECT id, dept_id, salary FROM ranked WHERE r <= 2;\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiScore").value(8));

        // Verify finalized report separates unassisted vs hint-assisted scores cleanly
        mockMvc.perform(get("/api/interviews/sessions/{id}/report", sessionId).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.hintAssistedCount").value(1))
                .andExpect(jsonPath("$.hintAssistedAverageScore").value(5.0))
                .andExpect(jsonPath("$.unassistedCount").value(2))
                .andExpect(jsonPath("$.unassistedAverageScore").value(8.5))
                .andExpect(jsonPath("$.followUpCount").value(1))
                .andExpect(jsonPath("$.startingDifficulty").value("JUNIOR"))
                .andExpect(jsonPath("$.endingDifficulty").value("SENIOR"))
                .andExpect(jsonPath("$.difficultyTrajectory", hasSize(3)));

        // Verify follow-up prompt received parent missing concept context
        ArgumentCaptor<String> userPrompts = ArgumentCaptor.forClass(String.class);
        verify(geminiAiClient, times(6)).generateJsonWithMetadata(anyString(), userPrompts.capture());
        assertTrue(userPrompts.getAllValues().get(2).contains("Connection pool starvation"));
    }

    @Test
    void mcqShouldNeverLeakAnswerBeforeSubmitGradeDeterministicallyWithoutAiAndSupportEndEarly() throws Exception {
        Cookie cookie = registerAndGetCookie("MCQ User", "mcq@example.com");

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenReturn(
                new AiProviderClient.AiRawResponse("""
                        {
                          "questions": [
                            {
                              "questionType": "MCQ",
                              "category": "TECHNICAL",
                              "topic": "Embedded C",
                              "question": "Which C keyword prevents the compiler from caching a hardware register value in a CPU register?",
                              "guidance": "Consider memory-mapped I/O semantics.",
                              "progressiveHints": ["Think about compiler optimizations.", "Starts with v."],
                              "structuredPayload": {
                                "options": [
                                  {"id": "A", "text": "static"},
                                  {"id": "B", "text": "volatile"},
                                  {"id": "C", "text": "const"},
                                  {"id": "D", "text": "extern"}
                                ],
                                "correctOptionId": "B",
                                "explanation": "volatile forces the compiler to re-read from memory on every access."
                              }
                            },
                            {
                              "questionType": "ECE_EMBEDDED",
                              "category": "TECHNICAL",
                              "topic": "UART / SPI / I2C",
                              "question": "Why does I2C require pull-up resistors on SDA and SCL lines?",
                              "guidance": "Explain open-drain drivers.",
                              "progressiveHints": ["Think about bus driver architecture.", "Multiple masters share the line."],
                              "structuredPayload": {
                                "domain": "Protocols",
                                "diagramNote": "Two devices sharing SDA/SCL bus lines."
                              }
                            }
                          ]
                        }
                        """, "gemini", "gemini-3.5-flash-lite")
        );

        String createdJson = mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Embedded Systems Engineer",
                                  "roleTrack": "EMBEDDED_SYSTEMS",
                                  "companyCategory": "CORE_ELECTRONICS",
                                  "difficulty": "FRESHER",
                                  "mode": "TOPIC_PRACTICE",
                                  "questionTypes": ["MCQ", "ECE_EMBEDDED"],
                                  "topics": ["Embedded C", "UART / SPI / I2C"],
                                  "questionCount": 2
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions[0].structuredPayload.options", hasSize(4)))
                // CRITICAL SECURITY: correctOptionId and explanation MUST NOT be exposed before submission
                .andExpect(jsonPath("$.questions[0].structuredPayload.correctOptionId").doesNotExist())
                .andExpect(jsonPath("$.questions[0].structuredPayload.explanation").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        JsonNode sessNode = objectMapper.readTree(createdJson);
        Long sessionId = sessNode.get("id").asLong();
        Long mcqId = sessNode.get("questions").get(0).get("id").asLong();

        // Clear invocations so we PROVE deterministic MCQ grading makes ZERO external AI calls!
        reset(geminiAiClient);

        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", mcqId)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"selectedOptionId\":\"B\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.aiScore").value(10))
                .andExpect(jsonPath("$.evaluationMethod").value("DETERMINISTIC_MCQ"))
                .andExpect(jsonPath("$.evaluationProvider").value("system"))
                .andExpect(jsonPath("$.evaluationModel").value("deterministic-mcq-v1"))
                .andExpect(jsonPath("$.rubricScores").doesNotExist())
                .andExpect(jsonPath("$.structuredPayload.correctOptionId").value("B"))
                .andExpect(jsonPath("$.structuredPayload.explanation").exists());

        verifyNoInteractions(geminiAiClient);

        // End unfinished session early -> status MUST be ENDED_EARLY, NOT COMPLETED
        mockMvc.perform(post("/api/interviews/sessions/{id}/complete", sessionId)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endEarly\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completionStatus").value("ENDED_EARLY"))
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.report.sessionStatus").value("ENDED_EARLY"))
                .andExpect(jsonPath("$.report.mcqAccuracyPercent").value(100))
                .andExpect(jsonPath("$.report.unansweredCount").value(1));
    }
}
