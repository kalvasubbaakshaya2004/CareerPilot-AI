package com.careerpilot.interview;

import com.careerpilot.ai.AiProviderClient;
import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationRepository;
import com.careerpilot.jobfinder.JobFinderProfile;
import com.careerpilot.jobfinder.JobFinderProfileRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.security.SecurityProperties;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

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
class InterviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private JobFinderProfileRepository jobFinderProfileRepository;

    @Autowired
    private JobApplicationRepository jobApplicationRepository;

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
    void groundedCreateRubricEvalReEvalFailurePreservationAndMetricsShouldWork() throws Exception {
        Cookie cookie = registerAndGetCookie("Ananya Rao", "ananya@example.com");
        User user = userRepository.findByEmailIgnoreCase("ananya@example.com").orElseThrow();

        Resume resume = new Resume();
        resume.setUser(user);
        resume.setTitle("Java Fresher Resume");
        resume.setExtractedSkillsJson("[\"Java\", \"Spring Boot\", \"MySQL\"]");
        resume.setExtractedText("Ananya Rao | Phone: +91 9876501234 | ananya@example.com | Built Payroll REST API in Spring Boot.");
        resume = resumeRepository.save(resume);

        JobFinderProfile fp = new JobFinderProfile();
        fp.setUser(user);
        fp.setResume(resume);
        fp.setEducationSummary("B.Tech CS, NIT Surathkal, 2026");
        fp.setSkillsJson("[\"Java\", \"JPA\"]");
        fp.setProjectsJson("[\"Payroll REST API using Spring Boot & MySQL\"]");
        fp.setInternshipsJson("[\"Software Intern at FinLabs\"]");
        fp.setExperienceLevel("FRESHER");
        fp.setExperienceYears(BigDecimal.ZERO);
        jobFinderProfileRepository.save(fp);

        // Grounding preview must disclose external AI transfer and strip PII
        mockMvc.perform(get("/api/interviews/grounding-preview")
                        .param("resumeId", String.valueOf(resume.getId()))
                        .cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeTitle").value("Java Fresher Resume"))
                .andExpect(jsonPath("$.piiRedacted").value(true))
                .andExpect(jsonPath("$.projectsIncluded[0]").value("Payroll REST API using Spring Boot & MySQL"))
                .andExpect(jsonPath("$.internshipsIncluded[0]").value("Software Intern at FinLabs"))
                .andExpect(jsonPath("$.externalAiDisclosure").exists());

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenReturn(
                new AiProviderClient.AiRawResponse("""
                        {
                          "questions": [
                            {
                              "category": "TECHNICAL",
                              "question": "In your Payroll REST API, how does Spring Boot transaction propagation work?",
                              "guidance": "Explain REQUIRED vs REQUIRES_NEW and proxy behavior."
                            },
                            {
                              "category": "SYSTEM_DESIGN",
                              "question": "How would you design rate limiting for the Payroll REST API?",
                              "guidance": "Discuss token bucket and shared state."
                            }
                          ]
                        }
                        """, "gemini", "gemini-3.5-flash-lite-actual"),
                new AiProviderClient.AiRawResponse("""
                        {
                          "overallScore": 8,
                          "rubricScores": {
                            "correctness": 8,
                            "completeness": 7,
                            "clarity": 9,
                            "relevance": 8
                          },
                          "feedback": "Solid written explanation of @Transactional proxy behavior.",
                          "strengths": ["Mentioned REQUIRED vs REQUIRES_NEW"],
                          "improvements": ["Add rollback behavior on checked exceptions"],
                          "missingConcepts": ["Self-invocation bypasses Spring AOP proxy"],
                          "mistakes": [],
                          "actionableFeedback": ["Review proxy self-invocation in Spring docs"],
                          "sampleAnswer": "Spring creates a dynamic proxy around @Transactional beans..."
                        }
                        """, "gemini", "gemini-3.5-flash-lite-actual"),
                // Next eval fails with invalid JSON / missing rubric -> must preserve previous answer & score
                new AiProviderClient.AiRawResponse("""
                        {"overallScore": 5}
                        """, "gemini", "gemini-3.5-flash-lite-actual"),
                // Re-evaluation succeeds -> evaluationCount becomes 2
                new AiProviderClient.AiRawResponse("""
                        {
                          "overallScore": 9,
                          "rubricScores": {
                            "correctness": 9,
                            "completeness": 9,
                            "clarity": 9,
                            "relevance": 9
                          },
                          "feedback": "Comprehensive explanation covering proxy self-invocation and rollback rules.",
                          "strengths": ["Explained AOP proxy limitation accurately"],
                          "improvements": ["Add a short code example"],
                          "missingConcepts": [],
                          "mistakes": [],
                          "actionableFeedback": ["Practice explaining isolation levels next"],
                          "sampleAnswer": "Spring AOP proxies intercept external calls only..."
                        }
                        """, "gemini", "gemini-3.5-flash-lite-actual")
        );

        String sessionJson = mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": %d,
                                  "targetRole": "Java Backend Engineer",
                                  "company": "FinTech Corp",
                                  "difficulty": "FRESHER",
                                  "focusArea": "MIXED",
                                  "questionCount": 5,
                                  "jobDescription": "Spring Boot, MySQL, REST APIs"
                                }
                                """.formatted(resume.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resumeId").value(resume.getId()))
                .andExpect(jsonPath("$.generationProvider").value("gemini"))
                .andExpect(jsonPath("$.generationModel").value("gemini-3.5-flash-lite-actual"))
                .andExpect(jsonPath("$.promptVersion").value(InterviewContextBuilder.PROMPT_VERSION))
                .andExpect(jsonPath("$.totalQuestions").value(2))
                .andExpect(jsonPath("$.answeredCount").value(0))
                .andExpect(jsonPath("$.completionPercent").value(0))
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.completionStatus").value("NOT_STARTED"))
                .andReturn().getResponse().getContentAsString();

        JsonNode sessionNode = objectMapper.readTree(sessionJson);
        Long sessionId = sessionNode.get("id").asLong();
        Long q1Id = sessionNode.get("questions").get(0).get("id").asLong();

        // Confirm prompt received grounded resume details and zero PII
        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(geminiAiClient, times(1)).generateJsonWithMetadata(anyString(), userPromptCaptor.capture());
        String genPrompt = userPromptCaptor.getValue();
        assertTrue(genPrompt.contains("Payroll REST API"));
        assertTrue(genPrompt.contains("FinLabs"));
        assertTrue(genPrompt.contains("NIT Surathkal"));
        assertFalse(genPrompt.contains("9876501234"));
        assertFalse(genPrompt.contains("ananya@example.com"));
        assertFalse(genPrompt.contains("Ananya Rao"));

        // Evaluate Q1 -> session must be IN_PROGRESS (1/2 = 50%), NOT COMPLETED
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q1Id)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"@Transactional uses Spring AOP proxies with REQUIRED as the default propagation mode, while REQUIRES_NEW suspends the current transaction.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiScore").value(8))
                .andExpect(jsonPath("$.rubricScores.correctness").value(8))
                .andExpect(jsonPath("$.rubricScores.completeness").value(7))
                .andExpect(jsonPath("$.rubricScores.clarity").value(9))
                .andExpect(jsonPath("$.rubricScores.relevance").value(8))
                .andExpect(jsonPath("$.missingConcepts[0]").value("Self-invocation bypasses Spring AOP proxy"))
                .andExpect(jsonPath("$.actionableFeedback[0]").value("Review proxy self-invocation in Spring docs"))
                .andExpect(jsonPath("$.evaluationProvider").value("gemini"))
                .andExpect(jsonPath("$.evaluationModel").value("gemini-3.5-flash-lite-actual"))
                .andExpect(jsonPath("$.evaluationCount").value(1))
                .andExpect(jsonPath("$.reEvaluated").value(false));

        mockMvc.perform(get("/api/interviews/sessions/{id}", sessionId).cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredCount").value(1))
                .andExpect(jsonPath("$.completionPercent").value(50))
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.completionStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.averageRubric.correctness").value(8.0));

        // Verify evaluation prompt contained session context (company, difficulty, JD, resume)
        verify(geminiAiClient, times(2)).generateJsonWithMetadata(anyString(), userPromptCaptor.capture());
        String evalPrompt = userPromptCaptor.getAllValues().get(1);
        assertTrue(evalPrompt.contains("FinTech Corp"));
        assertTrue(evalPrompt.contains("FRESHER"));
        assertTrue(evalPrompt.contains("Payroll REST API"));
        assertTrue(evalPrompt.contains("Spring Boot, MySQL, REST APIs"));

        // Failed evaluation must reject (502) and preserve previous answer & score verbatim
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q1Id)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Completely different draft answer that should not overwrite saved result.\"}"))
                .andExpect(status().is(HttpStatus.BAD_GATEWAY.value()));

        mockMvc.perform(get("/api/interviews/sessions/{id}", sessionId).cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].aiScore").value(8))
                .andExpect(jsonPath("$.questions[0].evaluationCount").value(1))
                .andExpect(jsonPath("$.questions[0].evaluationInProgress").value(false))
                .andExpect(jsonPath("$.questions[0].userAnswer").value("@Transactional uses Spring AOP proxies with REQUIRED as the default propagation mode, while REQUIRES_NEW suspends the current transaction."));

        // Re-evaluation succeeds and honestly increments evaluationCount to 2 (reEvaluated = true)
        mockMvc.perform(post("/api/interviews/questions/{id}/evaluate", q1Id)
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Spring AOP proxies intercept external calls only; self-invocation bypasses @Transactional, and unchecked exceptions trigger rollback by default.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiScore").value(9))
                .andExpect(jsonPath("$.evaluationCount").value(2))
                .andExpect(jsonPath("$.reEvaluated").value(true));
    }

    @Test
    void shouldEnforceCrossUserOwnershipAndInputValidationWithoutCallingAi() throws Exception {
        Cookie cookieA = registerAndGetCookie("Owner User", "owner@example.com");
        Cookie cookieB = registerAndGetCookie("Other User", "other@example.com");
        User userA = userRepository.findByEmailIgnoreCase("owner@example.com").orElseThrow();

        Resume resumeA = new Resume();
        resumeA.setUser(userA);
        resumeA.setTitle("Owner Private Resume");
        resumeA.setExtractedText("Owner private resume text over 30 characters.");
        resumeA = resumeRepository.save(resumeA);

        JobApplication jobA = new JobApplication();
        jobA.setUser(userA);
        jobA.setCompany("SecretCorp");
        jobA.setRoleTitle("Platform Engineer");
        jobA = jobApplicationRepository.save(jobA);

        // User B cannot preview or generate with User A's resume or job application
        mockMvc.perform(get("/api/interviews/grounding-preview")
                        .param("resumeId", String.valueOf(resumeA.getId()))
                        .cookie(cookieB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": %d,
                                  "targetRole": "Java Engineer",
                                  "difficulty": "JUNIOR",
                                  "focusArea": "MIXED"
                                }
                                """.formatted(resumeA.getId())))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobApplicationId": %d,
                                  "targetRole": "Platform Engineer",
                                  "difficulty": "MID",
                                  "focusArea": "TECHNICAL"
                                }
                                """.formatted(jobA.getId())))
                .andExpect(status().isNotFound());

        // Invalid difficulty / focusArea / questionCount rejected cleanly with 400
        mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Backend Engineer",
                                  "difficulty": "INVALID_LEVEL",
                                  "focusArea": "MIXED"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Backend Engineer",
                                  "difficulty": "JUNIOR",
                                  "focusArea": "UNKNOWN_AREA"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/interviews/sessions")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "targetRole": "Backend Engineer",
                                  "difficulty": "JUNIOR",
                                  "focusArea": "MIXED",
                                  "questionCount": 20
                                }
                                """))
                .andExpect(status().isBadRequest());

        // External AI must never have been called for rejected ownership/validation requests
        verifyNoInteractions(geminiAiClient);
    }
}
