package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AiCareerServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void statusShouldReportActiveFallbackWhenPrimaryUnconfigured() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("openrouter", "gemini"));
        props.getGroq().setModel("openai/gpt-oss-120b");
        props.getOpenrouter().setModel("openrouter/free");
        props.getGemini().setModel("gemini-3.5-flash-lite");

        AiProviderClient groq = stubClient("groq", false, (s, u) -> "{}");
        AiProviderClient openrouter = stubClient("openrouter", true, (s, u) -> "{}");
        AiProviderClient gemini = stubClient("gemini", true, (s, u) -> "{}");

        AiCareerService service = new AiCareerService(List.of(groq, openrouter, gemini), props, objectMapper);
        AiCareerService.AiStatus status = service.status();

        assertEquals("openrouter", status.provider());
        assertEquals("openrouter/free", status.model());
        assertTrue(status.configured());
        assertEquals("groq", status.primaryProvider());
        assertEquals(List.of("gemini"), status.fallbackProviders());
    }

    @Test
    void shouldFallbackAcrossAllSixFeaturesWhenPrimaryFailsOrReturnsInvalidJson() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("openrouter", "gemini"));

        AtomicInteger groqCalls = new AtomicInteger();
        AtomicInteger openRouterCalls = new AtomicInteger();
        AtomicInteger geminiCalls = new AtomicInteger();

        // Groq fails with 503; OpenRouter returns invalid JSON on odd calls and valid fenced JSON on even calls;
        // Gemini succeeds whenever OpenRouter fails JSON parsing.
        AiProviderClient groq = stubClient("groq", true, (sys, usr) -> {
            groqCalls.incrementAndGet();
            throw new AiServiceException("Groq temporarily unavailable", HttpStatus.SERVICE_UNAVAILABLE);
        });
        AiProviderClient openrouter = stubClient("openrouter", true, (sys, usr) -> {
            int n = openRouterCalls.incrementAndGet();
            if (n % 2 == 1) {
                return "not-valid-json";
            }
            if (sys.contains("ATS matcher")) {
                return """
                        ```json
                        {"matchScore": 84, "summary": "Good fit", "matchedSkills": ["Java"], "missingSkills": ["Kafka"], "keywordGaps": ["DDD"], "tailoringAdvice": ["Add metrics"], "coverLetterPoints": "- Solid Java"}
                        ```
                        """;
            }
            if (sys.contains("interview coach")) {
                return "{\"score\": 8, \"feedback\": \"Strong answer\", \"strengths\": [\"Clear\"], \"improvements\": [\"Add metrics\"], \"sampleAnswer\": \"Example\"}";
            }
            return """
                    {"tasks": [{"title": "Practice SQL", "description": "Window functions", "category": "CODING_PRACTICE", "priority": "HIGH", "estimatedMinutes": 45}]}
                    """;
        });
        AiProviderClient gemini = stubClient("gemini", true, (sys, usr) -> {
            geminiCalls.incrementAndGet();
            if (sys.contains("ATS resume analyst")) {
                return "{\"atsScore\": 91, \"summary\": \"Great backend resume\", \"strengths\": [\"Spring Boot\"], \"weaknesses\": [\"No metrics\"], \"suggestions\": [\"Quantify latency\"], \"extractedSkills\": [\"Java\", \"Spring Boot\"]}";
            }
            if (sys.contains("Generate 5 high-signal interview questions")) {
                return "{\"questions\": [{\"category\": \"TECHNICAL\", \"question\": \"Explain Spring AOP\", \"guidance\": \"Proxies\"}]}";
            }
            return "{\"overview\": \"Learn Kafka\", \"milestones\": [\"Topics\"], \"freeResources\": [\"Kafka docs\"], \"practiceProject\": \"Order events\"}";
        });

        AiCareerService service = new AiCareerService(List.of(groq, openrouter, gemini), props, objectMapper);

        // 1. Resume analysis (groq 503 -> openrouter invalid JSON -> gemini valid JSON)
        AiCareerService.ResumeAnalysisResult resume = service.analyzeResume("Java Spring Boot developer", "Backend Engineer");
        assertEquals(91, resume.atsScore());
        assertTrue(resume.extractedSkills().contains("Spring Boot"));

        // 2. Resume vs JD (groq 503 -> openrouter valid fenced JSON)
        AiCareerService.ResumeComparisonResult cmp = service.compareResumeWithJd("Java", "Java and Kafka backend", "Backend", "Acme");
        assertEquals(84, cmp.matchScore());

        // 3. Interview questions (groq 503 -> openrouter invalid JSON -> gemini valid JSON)
        List<AiCareerService.GeneratedQuestion> questions = service.generateInterviewQuestions("Backend", "Acme", "MID", "TECHNICAL", "Spring");
        assertEquals(1, questions.size());

        // 4. Answer evaluation (groq 503 -> openrouter valid JSON)
        AiCareerService.AnswerEvaluation eval = service.evaluateInterviewAnswer("Backend", "Explain AOP", "Spring uses dynamic proxies.");
        assertEquals(8, eval.score());

        // 5. Skill roadmap (groq 503 -> openrouter invalid JSON -> gemini valid JSON)
        String roadmap = service.generateSkillRoadmap("Kafka", "FRAMEWORK", 1, 4);
        assertTrue(roadmap.contains("Learn Kafka"));

        // 6. Daily plan (groq 503 -> openrouter valid JSON)
        List<AiCareerService.GeneratedPlanTask> plan = service.generateDailyPlan("2 interviews", 3, "Backend prep");
        assertEquals(1, plan.size());
        assertEquals("Practice SQL", plan.get(0).title());

        assertEquals(6, groqCalls.get());
        assertEquals(6, openRouterCalls.get());
        assertEquals(3, geminiCalls.get());
    }

    @Test
    void shouldFailCleanlyWhenNoProvidersConfigured() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("openrouter", "gemini"));

        AiCareerService service = new AiCareerService(
                List.of(
                        stubClient("groq", false, (s, u) -> "{}"),
                        stubClient("openrouter", false, (s, u) -> "{}"),
                        stubClient("gemini", false, (s, u) -> "{}")
                ),
                props,
                objectMapper
        );

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> service.analyzeResume("Resume text", "Engineer")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("GROQ_API_KEY"));
    }

    @Test
    void shouldAggregateErrorsWhenAllConfiguredProvidersFail() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("openrouter", "gemini"));

        AiCareerService service = new AiCareerService(
                List.of(
                        stubClient("groq", true, (s, u) -> {
                            throw new AiServiceException("rate limit", HttpStatus.TOO_MANY_REQUESTS);
                        }),
                        stubClient("openrouter", true, (s, u) -> {
                            throw new AiServiceException("upstream unavailable", HttpStatus.SERVICE_UNAVAILABLE);
                        }),
                        stubClient("gemini", true, (s, u) -> {
                            throw new AiServiceException("high demand 503", HttpStatus.SERVICE_UNAVAILABLE);
                        })
                ),
                props,
                objectMapper
        );

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> service.analyzeResume("Resume text", "Engineer")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertTrue(ex.getMessage().contains("groq:"));
        assertTrue(ex.getMessage().contains("openrouter:"));
        assertTrue(ex.getMessage().contains("gemini:"));
    }

    @Test
    void strictRubricValidationShouldFallbackOnInvalidOrInconsistentScoresAndReportActualModel() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("openrouter", "gemini"));

        // Groq misses rubricScores -> rejected without fabricating default score 6
        AiProviderClient groq = stubMetaClient("groq", true,
                "{\"overallScore\": 7, \"feedback\": \"Missing rubric object completely.\"}",
                "groq-configured");
        // OpenRouter returns inconsistent overallScore (9 vs rubric mean 2.5) -> rejected
        AiProviderClient openrouter = stubMetaClient("openrouter", true,
                """
                {
                  "overallScore": 9,
                  "rubricScores": {"correctness": 2, "completeness": 2, "clarity": 3, "relevance": 3},
                  "feedback": "Inconsistent score payload that should be rejected.",
                  "strengths": [],
                  "improvements": ["Study basics"],
                  "missingConcepts": ["Core concept"],
                  "mistakes": ["Wrong answer"],
                  "actionableFeedback": ["Review docs"],
                  "sampleAnswer": "This is a proper sample answer explaining the core concept."
                }
                """,
                "routed-bad-model");
        // Gemini returns strictly valid rubric + actual routed modelVersion
        AiProviderClient gemini = stubMetaClient("gemini", true,
                """
                {
                  "overallScore": 8,
                  "rubricScores": {"correctness": 8, "completeness": 7, "clarity": 9, "relevance": 8},
                  "feedback": "Clear, accurate written explanation with minor omissions.",
                  "strengths": ["Accurate core concepts"],
                  "improvements": ["Add edge-case handling"],
                  "missingConcepts": ["Thread-safety consideration"],
                  "mistakes": [],
                  "actionableFeedback": ["Read concurrency chapter"],
                  "sampleAnswer": "A complete answer covers core behavior plus thread-safety edge cases."
                }
                """,
                "gemini-3.5-flash-lite-002");

        AiCareerService service = new AiCareerService(List.of(groq, openrouter, gemini), props, objectMapper);

        AiCareerService.RubricEvaluationResult result = service.evaluateInterviewAnswerWithRubric(
                "Backend Engineer", "Acme", "JUNIOR", "TECHNICAL", "TECHNICAL",
                "Explain HashMap internals", "Discuss hashing and collisions",
                "Skills: Java", "Java Developer JD",
                "HashMap uses buckets backed by linked lists and red-black trees after collisions.",
                "interview-4a-v1"
        );

        assertEquals("gemini", result.provider());
        assertEquals("gemini-3.5-flash-lite-002", result.model());
        assertEquals("interview-4a-v1", result.promptVersion());
        assertEquals(8, result.evaluation().overallScore());
        assertEquals(7, result.evaluation().completeness());
        assertEquals(List.of("Thread-safety consideration"), result.evaluation().missingConcepts());
        assertEquals(List.of("Read concurrency chapter"), result.evaluation().actionableFeedback());
    }

    @Test
    void strictRubricValidationShouldThrowInsteadOfFabricatingDefaultScoreWhenAllFail() {
        AiProperties props = new AiProperties();
        props.setProvider("groq");
        props.setFallbackProviders(List.of("gemini"));

        AiProviderClient groq = stubMetaClient("groq", true, "{\"feedback\": \"No scores at all.\"}", "llama");
        AiProviderClient gemini = stubMetaClient("gemini", true, "{\"overallScore\": 15}", "gemini-model");

        AiCareerService service = new AiCareerService(List.of(groq, gemini), props, objectMapper);

        AiServiceException ex = assertThrows(
                AiServiceException.class,
                () -> service.evaluateInterviewAnswerWithRubric(
                        "Java Developer", null, "FRESHER", "MIXED", "TECHNICAL",
                        "What is polymorphism?", "Cover compile-time and runtime",
                        "", "", "Polymorphism allows one interface with multiple implementations.",
                        "interview-4a-v1"
                )
        );
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertTrue(ex.getMessage().contains("failed validation"));
    }

    private static AiProviderClient stubMetaClient(String name, boolean configured, String content, String model) {
        return new AiProviderClient() {
            @Override
            public String providerName() {
                return name;
            }

            @Override
            public boolean isConfigured() {
                return configured;
            }

            @Override
            public String generateJson(String systemPrompt, String userPrompt) {
                return content;
            }

            @Override
            public AiRawResponse generateJsonWithMetadata(String systemPrompt, String userPrompt) {
                return new AiRawResponse(content, name, model);
            }
        };
    }

    @FunctionalInterface
    private interface Generator {
        String apply(String systemPrompt, String userPrompt);
    }

    private static AiProviderClient stubClient(String name, boolean configured, Generator fn) {
        return new AiProviderClient() {
            @Override
            public String providerName() {
                return name;
            }

            @Override
            public boolean isConfigured() {
                return configured;
            }

            @Override
            public String generateJson(String systemPrompt, String userPrompt) {
                return fn.apply(systemPrompt, userPrompt);
            }
        };
    }
}
