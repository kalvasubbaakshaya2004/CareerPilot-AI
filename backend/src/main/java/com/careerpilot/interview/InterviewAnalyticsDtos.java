package com.careerpilot.interview;

import java.time.LocalDate;
import java.util.List;

public final class InterviewAnalyticsDtos {

    private InterviewAnalyticsDtos() {
    }

    public record AnalyticsResponse(
            int totalSessions,
            int completedSessions,
            int inProgressSessions,
            int endedEarlySessions,
            int notStartedSessions,
            int totalQuestionsGenerated,
            int totalEvaluatedQuestions,
            int aiRubricEvaluatedCount,
            int reEvaluatedQuestionsCount,
            int legacyEvaluatedQuestionsCount,
            Double overallAverageScore,
            Double aiRubricAverageScore,
            int rubricSampleCount,
            InterviewDtos.AverageRubricScores rubricAverages,
            int mcqTotal,
            int mcqAnswered,
            int mcqCorrect,
            Integer mcqAccuracyPercent,
            int unassistedCount,
            Double unassistedAverageScore,
            int hintAssistedCount,
            Double hintAssistedAverageScore,
            int totalHintsUsed,
            List<SessionTrendPoint> sessionTrends,
            List<DailyTrendPoint> dailyTrends,
            List<TopicPerformance> topicPerformance,
            List<RolePerformance> roleTrackPerformance,
            List<FormatPerformance> formatPerformance,
            List<DifficultyProgressPoint> difficultyProgression,
            List<String> strongTopics,
            List<String> weakTopics,
            List<String> insufficientDataTopics,
            List<FrequencyItem> frequentMissingConcepts,
            List<FrequencyItem> recurringMistakes,
            List<RevisionRecommendation> revisionRecommendations,
            FilterOptions filterOptions,
            List<String> disclosures
    ) {}

    public record SessionTrendPoint(
            Long sessionId,
            LocalDate date,
            String targetRole,
            String roleTrack,
            String company,
            String mode,
            String status,
            int answeredCount,
            Double averageScore,
            Integer mcqAccuracyPercent
    ) {}

    public record DailyTrendPoint(
            LocalDate date,
            int evaluatedCount,
            Double averageScore,
            int hintsUsed
    ) {}

    public record TopicPerformance(
            String topic,
            int totalQuestions,
            int evaluatedCount,
            Double averageScore,
            String classification,
            int hintsUsed,
            Double unassistedAverageScore,
            Double hintAssistedAverageScore
    ) {}

    public record RolePerformance(
            String roleTrack,
            int sessionCount,
            int evaluatedQuestions,
            Double averageScore
    ) {}

    public record FormatPerformance(
            String questionType,
            int totalQuestions,
            int evaluatedCount,
            Double averageScore,
            Integer mcqAccuracyPercent,
            int hintsUsed
    ) {}

    public record DifficultyProgressPoint(
            Long sessionId,
            LocalDate date,
            String targetRole,
            String startingDifficulty,
            String endingDifficulty,
            int transitionCount
    ) {}

    public record FrequencyItem(String text, int count) {}

    public record RevisionRecommendation(
            String title,
            String topic,
            String reason,
            String suggestedAction,
            String priority
    ) {}

    public record FilterOptions(
            List<String> roleTracks,
            List<String> difficulties,
            List<String> companies,
            List<String> modes
    ) {}
}
