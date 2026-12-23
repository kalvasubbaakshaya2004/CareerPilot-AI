package com.careerpilot.interview;

import com.careerpilot.ai.AiProviderClient;
import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationRepository;
import com.careerpilot.jobfinder.JobListing;
import com.careerpilot.jobfinder.JobListingRepository;
import com.careerpilot.planner.PlannerTaskRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.security.SecurityProperties;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
class InterviewPhase4CIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private UserRepository userRepository;
    @Autowired private ResumeRepository resumeRepository;
    @Autowired private InterviewSessionRepository sessionRepository;
    @Autowired private JobListingRepository jobListingRepository;
    @Autowired private JobApplicationRepository jobApplicationRepository;
    @Autowired private PlannerTaskRepository plannerTaskRepository;

    @MockBean private GeminiAiClient geminiAiClient;

    private Cookie registerAndGetCookie(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"%s","email":"%s","password":"Password123!","confirmPassword":"Password123!"}
                                """.formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie(securityProperties.getCookieName());
    }

    @Test
    void analyticsShouldNormalizeScalesExcludeMissingRubricFromAverageEnforceEvidenceThresholdAndFilter() throws Exception {
        Cookie cookieA = registerAndGetCookie("Analytics A", "ana-a@example.com");
        Cookie cookieB = registerAndGetCookie("Analytics B", "ana-b@example.com");
        User userA = userRepository.findByEmailIgnoreCase("ana-a@example.com").orElseThrow();

        InterviewSession s = new InterviewSession();
        s.setUser(userA);
        s.setTargetRole("Java Backend Developer");
        s.setRoleTrack("JAVA_BACKEND");
        s.setCompany("AcmeFin");
        s.setDifficulty("JUNIOR");
        s.setCurrentDifficulty("MID");
        s.setMode("ADAPTIVE");
        s.setSessionStatus("COMPLETED");
        s.setTargetQuestionCount(4);

        // Q1: AI_RUBRIC, SQL (weak), hint-assisted, re-evaluated
        InterviewQuestion q1 = new InterviewQuestion();
        q1.setSession(s);
        q1.setQuestionOrder(1);
        q1.setQuestionType("SQL");
        q1.setTopic("SQL Joins");
        q1.setQuestionText("Explain LEFT vs INNER JOIN.");
        q1.setAiScore(4);
        q1.setEvaluationMethod("AI_RUBRIC");
        q1.setRubricScoresJson("{\"correctness\":4,\"completeness\":4,\"clarity\":4,\"relevance\":4}");
        q1.setMissingConceptsJson("[\"NULL handling\"]");
        q1.setMistakesJson("[\"Confused join filtering\"]");
        q1.setHintsUsedCount(1);
        q1.setEvaluationCount(2);
        q1.setAnsweredAt(LocalDateTime.now());

        // Q2: AI_RUBRIC, SQL (weak -> 2 evals avg 4.5 -> WEAK)
        InterviewQuestion q2 = new InterviewQuestion();
        q2.setSession(s);
        q2.setQuestionOrder(2);
        q2.setQuestionType("SQL");
        q2.setTopic("SQL Joins");
        q2.setQuestionText("Write a self join query.");
        q2.setAiScore(5);
        q2.setEvaluationMethod("AI_RUBRIC");
        q2.setRubricScoresJson("{\"correctness\":5,\"completeness\":5,\"clarity\":5,\"relevance\":5}");
        q2.setMissingConceptsJson("[\"NULL handling\"]");
        q2.setHintsUsedCount(0);
        q2.setEvaluationCount(1);
        q2.setAnsweredAt(LocalDateTime.now());

        // Q3: DETERMINISTIC_MCQ (10, NO rubric -> must NOT count rubric as 0!)
        InterviewQuestion q3 = new InterviewQuestion();
        q3.setSession(s);
        q3.setQuestionOrder(3);
        q3.setQuestionType("MCQ");
        q3.setTopic("Java Streams");
        q3.setQuestionText("Which stream op is terminal?");
        q3.setAiScore(10);
        q3.setCorrect(true);
        q3.setEvaluationMethod("DETERMINISTIC_MCQ");
        q3.setRubricScoresJson(null);
        q3.setHintsUsedCount(0);
        q3.setEvaluationCount(1);
        q3.setAnsweredAt(LocalDateTime.now());

        // Q4: Legacy pre-4A evaluation (no rubric -> must be counted as legacy, NOT rubric 0!)
        InterviewQuestion q4 = new InterviewQuestion();
        q4.setSession(s);
        q4.setQuestionOrder(4);
        q4.setQuestionType("CONCEPTUAL");
        q4.setTopic("Spring AOP");
        q4.setQuestionText("What is AOP?");
        q4.setAiScore(9);
        q4.setRubricScoresJson(null);
        q4.setHintsUsedCount(0);
        q4.setEvaluationCount(1);
        q4.setAnsweredAt(LocalDateTime.now());

        s.getQuestions().addAll(java.util.List.of(q1, q2, q3, q4));
        sessionRepository.save(s);

        mockMvc.perform(get("/api/interviews/analytics").cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(1))
                .andExpect(jsonPath("$.completedSessions").value(1))
                .andExpect(jsonPath("$.totalEvaluatedQuestions").value(4))
                .andExpect(jsonPath("$.aiRubricEvaluatedCount").value(2))
                .andExpect(jsonPath("$.reEvaluatedQuestionsCount").value(1))
                .andExpect(jsonPath("$.legacyEvaluatedQuestionsCount").value(1))
                .andExpect(jsonPath("$.rubricSampleCount").value(2))
                // Rubric avg across ONLY q1(4) and q2(5) == 4.5 (NOT dragged down by MCQ/legacy as 0!)
                .andExpect(jsonPath("$.rubricAverages.correctness").value(4.5))
                .andExpect(jsonPath("$.mcqAccuracyPercent").value(100))
                .andExpect(jsonPath("$.hintAssistedCount").value(1))
                .andExpect(jsonPath("$.hintAssistedAverageScore").value(4.0))
                .andExpect(jsonPath("$.unassistedCount").value(3))
                .andExpect(jsonPath("$.unassistedAverageScore").value(8.0))
                .andExpect(jsonPath("$.weakTopics[0]").value("SQL Joins"))
                // Single-eval topics MUST be INSUFFICIENT_DATA, never STRONG/WEAK!
                .andExpect(jsonPath("$.strongTopics", hasSize(0)))
                .andExpect(jsonPath("$.insufficientDataTopics", hasSize(2)))
                .andExpect(jsonPath("$.frequentMissingConcepts[0].text").value("NULL handling"))
                .andExpect(jsonPath("$.frequentMissingConcepts[0].count").value(2));

        // Company filter miss -> 0 sessions
        mockMvc.perform(get("/api/interviews/analytics").param("company", "NoSuchCo").cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(0));

        // User B sees 0 sessions (strict isolation)
        mockMvc.perform(get("/api/interviews/analytics").cookie(cookieB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSessions").value(0));
    }

    @Test
    void prepPlanBudgetValidationIdempotentCreateRegenPreservesCompletedAndSyncIsIdempotent() throws Exception {
        Cookie cookieA = registerAndGetCookie("Plan A", "plan-a@example.com");
        Cookie cookieB = registerAndGetCookie("Plan B", "plan-b@example.com");
        User userA = userRepository.findByEmailIgnoreCase("plan-a@example.com").orElseThrow();

        Resume resume = new Resume();
        resume.setUser(userA);
        resume.setTitle("Java Resume");
        resume.setExtractedSkillsJson("[\"Java\", \"Spring Boot\"]");
        resume.setExtractedText("Built REST APIs with Java and Spring Boot.");
        resume = resumeRepository.save(resume);

        LocalDate interviewDate = LocalDate.now().plusDays(2);

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenReturn(
                // 1) Over-budget response (Day 1 = 100 min > 60 min limit) -> MUST be rejected so fallback/retry runs!
                new AiProviderClient.AiRawResponse("""
                        {
                          "tasks": [
                            {"dayNumber": 1, "title": "Huge DSA block", "description": "Too long", "taskCategory": "CODING_DSA", "estimatedMinutes": 100, "priority": "HIGH", "topic": "DSA"}
                          ],
                          "finalChecklist": ["Sleep well"]
                        }
                        """, "gemini", "gemini-3.5-flash-lite"),
                // 2) Valid response fitting 60 min/day budget
                new AiProviderClient.AiRawResponse("""
                        {
                          "tasks": [
                            {"dayNumber": 1, "title": "Revise Spring DI", "description": "Constructor injection", "taskCategory": "TECHNICAL_CONCEPTS", "estimatedMinutes": 30, "priority": "HIGH", "topic": "Spring"},
                            {"dayNumber": 1, "title": "Solve 2 array problems", "description": "Edge cases", "taskCategory": "CODING_DSA", "estimatedMinutes": 30, "priority": "HIGH", "topic": "Arrays"},
                            {"dayNumber": 2, "title": "Run SQL practice", "description": "Joins and CTEs", "taskCategory": "SQL_PRACTICE", "estimatedMinutes": 30, "priority": "MEDIUM", "topic": "SQL"},
                            {"dayNumber": 3, "title": "Final mock & checklist", "description": "Review projects", "taskCategory": "FINAL_CHECKLIST", "estimatedMinutes": 30, "priority": "HIGH", "topic": "Checklist"}
                          ],
                          "finalChecklist": ["Verify meeting link", "Review project metrics", "Test mic"]
                        }
                        """, "gemini", "gemini-3.5-flash-lite")
        );

        // Over-budget attempt fails cleanly (502)
        mockMvc.perform(post("/api/interviews/prep-plans")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": %d,
                                  "targetRole": "Java Developer",
                                  "roleTrack": "JAVA_BACKEND",
                                  "interviewDate": "%s",
                                  "dailyMinutes": 60
                                }
                                """.formatted(resume.getId(), interviewDate)))
                .andExpect(status().isBadGateway());

        // Valid creation with clientRequestId
        String planJson = mockMvc.perform(post("/api/interviews/prep-plans")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": %d,
                                  "targetRole": "Java Developer",
                                  "roleTrack": "JAVA_BACKEND",
                                  "interviewDate": "%s",
                                  "dailyMinutes": 60,
                                  "clientRequestId": "req-abc-123"
                                }
                                """.formatted(resume.getId(), interviewDate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalTasks").value(4))
                .andReturn().getResponse().getContentAsString();

        JsonNode planNode = objectMapper.readTree(planJson);
        Long planId = planNode.get("id").asLong();
        Long task1Id = planNode.get("tasks").get(0).get("id").asLong();

        // Duplicate create with same clientRequestId -> returns same plan ID without calling AI again
        mockMvc.perform(post("/api/interviews/prep-plans")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resumeId": %d,
                                  "targetRole": "Java Developer",
                                  "roleTrack": "JAVA_BACKEND",
                                  "interviewDate": "%s",
                                  "dailyMinutes": 60,
                                  "clientRequestId": "req-abc-123"
                                }
                                """.formatted(resume.getId(), interviewDate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(planId));
        verify(geminiAiClient, times(2)).generateJsonWithMetadata(anyString(), anyString());

        // Cross-user isolation on prep plans
        mockMvc.perform(get("/api/interviews/prep-plans/{id}", planId).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/interviews/prep-plans/{p}/tasks/{t}/toggle", planId, task1Id).with(csrf()).cookie(cookieB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interviews/prep-plans/{id}/sync-planner", planId).with(csrf()).cookie(cookieB))
                .andExpect(status().isNotFound());

        // Mark Task 1 completed before regenerating unfinished tasks
        mockMvc.perform(patch("/api/interviews/prep-plans/{p}/tasks/{t}/toggle", planId, task1Id).with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        // Regenerate unfinished -> Day 1 only has 30 min remaining (60 - 30 completed)
        when(geminiAiClient.generateJsonWithMetadata(anyString(), anyString())).thenReturn(
                new AiProviderClient.AiRawResponse("""
                        {
                          "tasks": [
                            {"dayNumber": 1, "title": "Fresh Day 1 drill", "description": "Fits 30 min remaining", "taskCategory": "MCQ_DRILL", "estimatedMinutes": 25, "priority": "MEDIUM", "topic": "Java"}
                          ],
                          "finalChecklist": ["Updated checklist"]
                        }
                        """, "gemini", "gemini-3.5-flash-lite")
        );

        mockMvc.perform(post("/api/interviews/prep-plans/{id}/regenerate", planId).with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                // Completed task #1 preserved + 1 regenerated task = 2 total tasks
                .andExpect(jsonPath("$.totalTasks").value(2))
                .andExpect(jsonPath("$.completedTasks").value(1))
                .andExpect(jsonPath("$.tasks[0].title").value("Revise Spring DI"))
                .andExpect(jsonPath("$.tasks[0].completed").value(true));

        // Idempotent sync to Career Roadmap twice -> ZERO duplicates created!
        long beforeCount = plannerTaskRepository.findByUserIdAndTaskDateBetweenOrderByTaskDateAscPriorityDesc(
                userA.getId(), LocalDate.now().minusDays(1), interviewDate.plusDays(1)).size();

        mockMvc.perform(post("/api/interviews/prep-plans/{id}/sync-planner", planId).with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.alreadySyncedCount").value(0));

        mockMvc.perform(post("/api/interviews/prep-plans/{id}/sync-planner", planId).with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.alreadySyncedCount").value(1));

        long afterCount = plannerTaskRepository.findByUserIdAndTaskDateBetweenOrderByTaskDateAscPriorityDesc(
                userA.getId(), LocalDate.now().minusDays(1), interviewDate.plusDays(1)).size();
        assertEquals(beforeCount + 1, afterCount);

        // One-click weak-topic revision task & track-weak-skill idempotency
        mockMvc.perform(post("/api/interviews/analytics/revision-task").with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"SQL Joins\",\"estimatedMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(true));
        mockMvc.perform(post("/api/interviews/analytics/revision-task").with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"SQL Joins\",\"estimatedMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false));

        mockMvc.perform(post("/api/interviews/analytics/track-skill").with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"SQL Joins\",\"category\":\"DATABASE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(true));
        mockMvc.perform(post("/api/interviews/analytics/track-skill").with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"skillName\":\"SQL Joins\",\"category\":\"DATABASE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false));
    }

    @Test
    void jobContextShouldFlagPartialSnippetsComputeRealSkillDiffAndEnforceOwnership() throws Exception {
        Cookie cookieA = registerAndGetCookie("Ctx A", "ctx-a@example.com");
        Cookie cookieB = registerAndGetCookie("Ctx B", "ctx-b@example.com");
        User userA = userRepository.findByEmailIgnoreCase("ctx-a@example.com").orElseThrow();

        Resume resumeA = new Resume();
        resumeA.setUser(userA);
        resumeA.setTitle("Backend CV");
        resumeA.setExtractedSkillsJson("[\"Java\", \"MySQL\"]");
        resumeA.setExtractedText("Java MySQL Spring developer.");
        resumeA = resumeRepository.save(resumeA);

        JobListing listing = new JobListing();
        listing.setDedupKey("phase4c-test-" + System.nanoTime());
        listing.setSourceName("GREENHOUSE");
        listing.setSourceAttribution("Greenhouse Public Board");
        listing.setTitle("Junior Java Developer");
        listing.setCompany("SampleCo");
        listing.setRoleCategory("SOFTWARE");
        listing.setRequiredSkillsJson("[\"Java\", \"Docker\"]");
        listing.setDescriptionSnippet("Short snippet mentioning Java and Docker.");
        listing.setApplyUrl("https://example.com/apply/1");
        listing.setFetchedAt(LocalDateTime.now());
        listing.setLastVerifiedAt(LocalDateTime.now());
        listing = jobListingRepository.save(listing);

        JobApplication appA = new JobApplication();
        appA.setUser(userA);
        appA.setCompany("TrackedCo");
        appA.setRoleTitle("Embedded Engineer");
        appA.setJobDescription("Short JD");
        appA = jobApplicationRepository.save(appA);

        mockMvc.perform(get("/api/interviews/job-context")
                        .param("jobListingId", String.valueOf(listing.getId()))
                        .param("resumeId", String.valueOf(resumeA.getId()))
                        .cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jdIsPartial").value(true))
                .andExpect(jsonPath("$.sourceAttribution").value("Greenhouse Public Board"))
                .andExpect(jsonPath("$.matchedSkills[0]").value("Java"))
                .andExpect(jsonPath("$.missingSkills[0]").value("Docker"))
                .andExpect(jsonPath("$.suggestedRoleTrack").value("JAVA_BACKEND"));

        // User B cannot access User A's resume or application context
        mockMvc.perform(get("/api/interviews/job-context")
                        .param("jobListingId", String.valueOf(listing.getId()))
                        .param("resumeId", String.valueOf(resumeA.getId()))
                        .cookie(cookieB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/interviews/job-context")
                        .param("jobApplicationId", String.valueOf(appA.getId()))
                        .cookie(cookieB))
                .andExpect(status().isNotFound());
    }
}
