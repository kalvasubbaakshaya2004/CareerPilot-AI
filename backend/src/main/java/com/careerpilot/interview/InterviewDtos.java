package com.careerpilot.interview;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class InterviewDtos {

    private InterviewDtos() {
    }

    public record CreateSessionRequest(
            Long jobApplicationId,
            Long resumeId,
            @NotBlank(message = "Target role is required")
            @Size(max = 180, message = "Target role must be 180 characters or fewer")
            String targetRole,
            @Size(max = 150, message = "Company must be 150 characters or fewer")
            String company,
            @Size(max = 30, message = "Difficulty must be 30 characters or fewer")
            String difficulty,
            @Size(max = 40, message = "Focus area must be 40 characters or fewer")
            String focusArea,
            @Size(max = 12000, message = "Job description must be 12,000 characters or fewer")
            String jobDescription,
            @Min(value = 1, message = "Question count must be between 1 and 10")
            @Max(value = 10, message = "Question count must be between 1 and 10")
            Integer questionCount,
            // Phase 4B optional fields (defaulted cleanly for backward compatibility)
            @Size(max = 30)
            String mode,
            @Size(max = 60)
            String roleTrack,
            @Size(max = 40)
            String companyCategory,
            @Size(max = 8)
            List<@Size(max = 100) String> topics,
            @Size(max = 8)
            List<@Size(max = 40) String> questionTypes,
            @Min(value = 0)
            @Max(value = 2)
            Integer maxFollowUpsPerQuestion,
            @Min(value = 0)
            @Max(value = 5)
            Integer maxTotalFollowUps
    ) {
        public CreateSessionRequest(
                Long jobApplicationId,
                Long resumeId,
                String targetRole,
                String company,
                String difficulty,
                String focusArea,
                String jobDescription,
                Integer questionCount) {
            this(jobApplicationId, resumeId, targetRole, company, difficulty, focusArea, jobDescription,
                    questionCount, null, null, null, null, null, null, null);
        }
    }

    public record EvaluateAnswerRequest(
            @Size(max = 8000, message = "Answer must be 8,000 characters or fewer")
            String answer,
            @Size(max = 20, message = "Selected option ID must be 20 characters or fewer")
            String selectedOptionId
    ) {}

    public record NextQuestionRequest(
            Boolean requestFollowUp,
            @Size(max = 40)
            String preferredFormat,
            @Size(max = 120)
            String preferredTopic
    ) {}

    public record CompleteSessionRequest(
            Boolean endEarly
    ) {}

    public record HintResponse(
            Long questionId,
            int hintsUsedCount,
            int totalHints,
            List<String> revealedHints,
            boolean hintLimitReached
    ) {}

    public record DifficultyTransition(
            int afterQuestionOrder,
            String fromDifficulty,
            String toDifficulty,
            int score,
            int hintsUsed,
            String reason
    ) {}

    public record BreakdownEntry(
            String label,
            int totalQuestions,
            int answeredQuestions,
            Double averageScore,
            int hintsUsed
    ) {}

    public record RubricScores(
            int correctness,
            int completeness,
            int clarity,
            int relevance
    ) {
        public static RubricScores fromJson(ObjectMapper mapper, String json) {
            if (json == null || json.isBlank()) {
                return null;
            }
            try {
                return mapper.readValue(json, RubricScores.class);
            } catch (Exception e) {
                return null;
            }
        }
    }

    public record AverageRubricScores(
            double correctness,
            double completeness,
            double clarity,
            double relevance
    ) {}

    public record GroundingSummary(
            Long resumeId,
            String resumeTitle,
            List<String> sourcesUsed,
            String educationIncluded,
            String experienceIncluded,
            List<String> skillsIncluded,
            List<String> projectsIncluded,
            List<String> internshipsIncluded,
            List<String> trackedSkillsIncluded,
            boolean piiRedacted,
            String externalAiDisclosure
    ) {
        public static GroundingSummary fromJson(ObjectMapper mapper, String json) {
            if (json == null || json.isBlank()) {
                return null;
            }
            try {
                return mapper.readValue(json, GroundingSummary.class);
            } catch (Exception e) {
                return null;
            }
        }
    }

    public record QuestionResponse(
            Long id,
            Integer questionOrder,
            String category,
            String questionType,
            String topic,
            String difficulty,
            boolean followUp,
            Long parentQuestionId,
            String followUpReason,
            String questionText,
            String guidance,
            JsonNode structuredPayload,
            String selectedOptionId,
            Boolean correct,
            int hintsUsedCount,
            int totalHints,
            List<String> revealedHints,
            String generationProvider,
            String generationModel,
            String evaluationMethod,
            String userAnswer,
            Integer aiScore,
            String aiFeedback,
            List<String> strengths,
            List<String> improvements,
            String sampleAnswer,
            LocalDateTime answeredAt,
            RubricScores rubricScores,
            List<String> missingConcepts,
            List<String> mistakes,
            List<String> actionableFeedback,
            String evaluationProvider,
            String evaluationModel,
            int evaluationCount,
            boolean reEvaluated,
            boolean evaluationInProgress
    ) {
        public static QuestionResponse from(InterviewQuestion q, ObjectMapper mapper) {
            int evalCount = q.getEvaluationCount() != null ? q.getEvaluationCount() : (q.getAiScore() != null ? 1 : 0);
            boolean inProgress = q.getEvaluationInProgressSince() != null
                    && q.getEvaluationInProgressSince().isAfter(LocalDateTime.now().minusMinutes(3));
            boolean isSubmitted = q.getAiScore() != null;

            JsonNode safePayload = sanitizeStructuredPayload(mapper, q.getQuestionType(), q.getStructuredPayloadJson(), isSubmitted);

            List<String> allHints = JsonUtils.fromJsonList(mapper, q.getProgressiveHintsJson());
            int usedHints = Math.max(0, Math.min(q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0, allHints.size()));
            List<String> revealed = usedHints > 0 ? new ArrayList<>(allHints.subList(0, usedHints)) : List.of();

            return new QuestionResponse(
                    q.getId(),
                    q.getQuestionOrder(),
                    q.getCategory(),
                    q.getQuestionType() != null ? q.getQuestionType() : "CONCEPTUAL",
                    q.getTopic(),
                    q.getDifficulty(),
                    Boolean.TRUE.equals(q.getFollowUp()),
                    q.getParentQuestionId(),
                    q.getFollowUpReason(),
                    q.getQuestionText(),
                    q.getGuidance(),
                    safePayload,
                    q.getSelectedOptionId(),
                    q.getCorrect(),
                    usedHints,
                    allHints.size(),
                    revealed,
                    q.getGenerationProvider(),
                    q.getGenerationModel(),
                    q.getEvaluationMethod(),
                    q.getUserAnswer(),
                    q.getAiScore(),
                    q.getAiFeedback(),
                    JsonUtils.fromJsonList(mapper, q.getStrengthsJson()),
                    JsonUtils.fromJsonList(mapper, q.getImprovementsJson()),
                    q.getSampleAnswer(),
                    q.getAnsweredAt(),
                    RubricScores.fromJson(mapper, q.getRubricScoresJson()),
                    JsonUtils.fromJsonList(mapper, q.getMissingConceptsJson()),
                    JsonUtils.fromJsonList(mapper, q.getMistakesJson()),
                    JsonUtils.fromJsonList(mapper, q.getActionableFeedbackJson()),
                    q.getEvaluationProvider(),
                    q.getEvaluationModel(),
                    evalCount,
                    evalCount > 1,
                    inProgress
            );
        }

        /**
         * Security guarantee: NEVER expose MCQ correctOptionId or explanation before submission.
         */
        private static JsonNode sanitizeStructuredPayload(
                ObjectMapper mapper,
                String questionType,
                String rawJson,
                boolean isSubmitted) {
            if (rawJson == null || rawJson.isBlank()) {
                return null;
            }
            try {
                JsonNode node = mapper.readTree(rawJson);
                if ("MCQ".equalsIgnoreCase(questionType) && !isSubmitted && node instanceof ObjectNode obj) {
                    ObjectNode copy = obj.deepCopy();
                    copy.remove("correctOptionId");
                    copy.remove("explanation");
                    return copy;
                }
                return node;
            } catch (Exception e) {
                return null;
            }
        }
    }

    public record SessionResponse(
            Long id,
            Long jobApplicationId,
            Long resumeId,
            String resumeTitle,
            String targetRole,
            String company,
            String companyCategory,
            String roleTrack,
            String mode,
            List<String> selectedTopics,
            List<String> selectedFormats,
            String difficulty,
            String currentDifficulty,
            List<DifficultyTransition> difficultyHistory,
            int targetQuestionCount,
            int maxFollowUpsPerQuestion,
            int maxTotalFollowUps,
            int followUpCount,
            boolean followUpAllowed,
            String followUpStatusMessage,
            boolean generationInProgress,
            String focusArea,
            String jobDescription,
            LocalDateTime createdAt,
            LocalDateTime completedAt,
            String generationProvider,
            String generationModel,
            String promptVersion,
            GroundingSummary groundingSummary,
            int totalQuestions,
            int answeredCount,
            int completionPercent,
            boolean complete,
            String completionStatus,
            Double averageScore,
            AverageRubricScores averageRubric,
            int totalHintsUsed,
            SessionReportResponse report,
            List<QuestionResponse> questions
    ) {
        public static SessionResponse from(InterviewSession s, ObjectMapper mapper) {
            List<InterviewQuestion> entities = s.getQuestions();
            List<QuestionResponse> questionResponses = entities.stream()
                    .map(q -> QuestionResponse.from(q, mapper))
                    .toList();

            int total = questionResponses.size();
            List<QuestionResponse> evaluated = questionResponses.stream()
                    .filter(q -> q.aiScore() != null)
                    .toList();
            int answered = evaluated.size();
            String mode = s.getMode() != null ? s.getMode() : "BATCH";
            int targetCount = s.getTargetQuestionCount() != null ? s.getTargetQuestionCount() : Math.max(total, 1);

            String status = InterviewAdaptivePolicy.deriveSessionStatus(s, entities);
            boolean complete = "COMPLETED".equals(status);

            int progressDenom = "ADAPTIVE".equalsIgnoreCase(mode)
                    ? Math.max(targetCount, InterviewAdaptivePolicy.coreQuestionsCount(entities))
                    : Math.max(total, 1);
            int coreAnswered = "ADAPTIVE".equalsIgnoreCase(mode)
                    ? (int) entities.stream().filter(q -> q.getAiScore() != null && !Boolean.TRUE.equals(q.getFollowUp())).count()
                    : answered;
            int completionPercent = progressDenom == 0 ? 0 : Math.min(100, Math.round((coreAnswered * 100.0f) / progressDenom));

            Double avgScore = evaluated.isEmpty()
                    ? null
                    : Math.round((evaluated.stream().mapToInt(QuestionResponse::aiScore).average().orElse(0.0)) * 10.0) / 10.0;

            List<RubricScores> rubrics = new ArrayList<>();
            for (QuestionResponse qr : evaluated) {
                if (qr.rubricScores() != null) {
                    rubrics.add(qr.rubricScores());
                }
            }
            AverageRubricScores avgRubric = rubrics.isEmpty()
                    ? null
                    : new AverageRubricScores(
                            round1(rubrics.stream().mapToInt(RubricScores::correctness).average().orElse(0.0)),
                            round1(rubrics.stream().mapToInt(RubricScores::completeness).average().orElse(0.0)),
                            round1(rubrics.stream().mapToInt(RubricScores::clarity).average().orElse(0.0)),
                            round1(rubrics.stream().mapToInt(RubricScores::relevance).average().orElse(0.0))
                    );

            int totalHintsUsed = questionResponses.stream().mapToInt(QuestionResponse::hintsUsedCount).sum();
            int followUpCount = InterviewAdaptivePolicy.totalFollowUpsCount(entities);

            InterviewQuestion lastQ = entities.isEmpty() ? null : entities.get(entities.size() - 1);
            List<String> lastMissing = lastQ != null ? JsonUtils.fromJsonList(mapper, lastQ.getMissingConceptsJson()) : List.of();
            List<String> lastMistakes = lastQ != null ? JsonUtils.fromJsonList(mapper, lastQ.getMistakesJson()) : List.of();
            InterviewAdaptivePolicy.FollowUpEligibility fuElig = InterviewAdaptivePolicy.evaluateFollowUpEligibility(
                    s, entities, lastQ, lastMissing, lastMistakes
            );

            boolean genInProgress = s.getGenerationInProgressSince() != null
                    && s.getGenerationInProgressSince().isAfter(LocalDateTime.now().minusMinutes(3));

            GroundingSummary grounding = GroundingSummary.fromJson(mapper, s.getGroundingSummaryJson());
            String resumeTitle = s.getResume() != null
                    ? s.getResume().getTitle()
                    : (grounding != null ? grounding.resumeTitle() : null);
            Long resumeId = s.getResume() != null
                    ? s.getResume().getId()
                    : (grounding != null ? grounding.resumeId() : null);

            SessionReportResponse storedReport = null;
            if (s.getCompletionReportJson() != null && !s.getCompletionReportJson().isBlank()) {
                try {
                    storedReport = mapper.readValue(s.getCompletionReportJson(), SessionReportResponse.class);
                } catch (Exception ignored) {
                    storedReport = null;
                }
            }

            return new SessionResponse(
                    s.getId(),
                    s.getJobApplication() != null ? s.getJobApplication().getId() : null,
                    resumeId,
                    resumeTitle,
                    s.getTargetRole(),
                    s.getCompany(),
                    s.getCompanyCategory() != null ? s.getCompanyCategory() : "GENERAL",
                    s.getRoleTrack() != null ? s.getRoleTrack() : "CUSTOM",
                    mode,
                    JsonUtils.fromJsonList(mapper, s.getSelectedTopicsJson()),
                    JsonUtils.fromJsonList(mapper, s.getSelectedFormatsJson()),
                    s.getDifficulty(),
                    s.getCurrentDifficulty() != null ? s.getCurrentDifficulty() : s.getDifficulty(),
                    InterviewReportBuilder.readDifficultyHistory(mapper, s.getDifficultyHistoryJson()),
                    targetCount,
                    s.getMaxFollowUpsPerQuestion() != null ? s.getMaxFollowUpsPerQuestion() : 1,
                    s.getMaxTotalFollowUps() != null ? s.getMaxTotalFollowUps() : 3,
                    followUpCount,
                    fuElig.allowed(),
                    fuElig.reason(),
                    genInProgress,
                    s.getFocusArea(),
                    s.getJobDescription(),
                    s.getCreatedAt(),
                    s.getCompletedAt(),
                    s.getGenerationProvider(),
                    s.getGenerationModel(),
                    s.getPromptVersion(),
                    grounding,
                    total,
                    answered,
                    completionPercent,
                    complete,
                    status,
                    avgScore,
                    avgRubric,
                    totalHintsUsed,
                    storedReport,
                    questionResponses
            );
        }

        private static double round1(double val) {
            return Math.round(val * 10.0) / 10.0;
        }
    }

    public record SessionReportResponse(
            Long sessionId,
            String mode,
            String sessionStatus,
            String roleTrack,
            String companyCategory,
            int targetQuestionCount,
            int questionsGenerated,
            int questionsEvaluated,
            int unansweredCount,
            int completionPercent,
            Double overallAverageScore,
            int unassistedCount,
            Double unassistedAverageScore,
            int hintAssistedCount,
            Double hintAssistedAverageScore,
            int totalHintsUsed,
            int questionsWithHintsCount,
            int mcqTotal,
            int mcqAnswered,
            int mcqCorrect,
            Integer mcqAccuracyPercent,
            int followUpCount,
            String startingDifficulty,
            String endingDifficulty,
            List<DifficultyTransition> difficultyTrajectory,
            AverageRubricScores averageRubric,
            List<BreakdownEntry> formatBreakdown,
            List<BreakdownEntry> topicBreakdown,
            List<String> strongTopics,
            List<String> weakTopics,
            List<String> topMissingConcepts,
            List<String> topMistakes,
            List<String> recommendedNextSteps,
            int reEvaluatedCount,
            LocalDateTime completedAt,
            List<String> disclosures
    ) {}
}
