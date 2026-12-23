package com.careerpilot.interview;

import com.careerpilot.common.JsonUtils;
import com.careerpilot.user.CurrentUserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class InterviewAnalyticsService {

    public static final int MIN_EVIDENCE_FOR_CLASSIFICATION = 2;

    private final InterviewSessionRepository sessionRepository;
    private final CurrentUserService currentUserService;
    private final ObjectMapper objectMapper;

    public InterviewAnalyticsService(
            InterviewSessionRepository sessionRepository,
            CurrentUserService currentUserService,
            ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.currentUserService = currentUserService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public InterviewAnalyticsDtos.AnalyticsResponse getAnalytics(
            LocalDate from,
            LocalDate to,
            String roleTrack,
            String difficulty,
            String company,
            String mode) {

        Long userId = currentUserService.requireCurrentUserId();
        List<InterviewSession> allUserSessions = sessionRepository.findAllByUserIdOrderByCreatedAtDesc(userId);

        // Filter options come from ALL user sessions so dropdowns remain usable while filtering.
        Set<String> optRoles = new LinkedHashSet<>();
        Set<String> optDiffs = new LinkedHashSet<>();
        Set<String> optCompanies = new LinkedHashSet<>();
        Set<String> optModes = new LinkedHashSet<>();
        for (InterviewSession s : allUserSessions) {
            if (isNonBlank(s.getRoleTrack())) optRoles.add(s.getRoleTrack());
            if (isNonBlank(s.getDifficulty())) optDiffs.add(s.getDifficulty());
            if (isNonBlank(s.getCompany())) optCompanies.add(s.getCompany().trim());
            if (isNonBlank(s.getMode())) optModes.add(s.getMode());
        }

        String fRole = normFilter(roleTrack);
        String fDiff = normFilter(difficulty);
        String fComp = company != null && !company.isBlank() ? company.trim().toLowerCase(Locale.ROOT) : null;
        String fMode = normFilter(mode);

        List<InterviewSession> filtered = allUserSessions.stream()
                .filter(s -> {
                    LocalDate createdDate = s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : null;
                    if (from != null && (createdDate == null || createdDate.isBefore(from))) return false;
                    if (to != null && (createdDate == null || createdDate.isAfter(to))) return false;
                    if (fRole != null && !fRole.equalsIgnoreCase(safe(s.getRoleTrack(), "CUSTOM"))) return false;
                    if (fDiff != null
                            && !fDiff.equalsIgnoreCase(safe(s.getDifficulty(), ""))
                            && !fDiff.equalsIgnoreCase(safe(s.getCurrentDifficulty(), ""))) return false;
                    if (fComp != null && !safe(s.getCompany(), "").toLowerCase(Locale.ROOT).contains(fComp)) return false;
                    if (fMode != null && !fMode.equalsIgnoreCase(safe(s.getMode(), "BATCH"))) return false;
                    return true;
                })
                .toList();

        int completed = 0;
        int inProgress = 0;
        int endedEarly = 0;
        int notStarted = 0;

        int totalGenerated = 0;
        int totalEvaluated = 0;
        int aiRubricCount = 0;
        int reEvaluatedCount = 0;
        int legacyCount = 0;
        int totalHintsUsed = 0;

        int mcqTotal = 0;
        int mcqAnswered = 0;
        int mcqCorrect = 0;

        List<Double> allScores = new ArrayList<>();
        List<Double> aiRubricScores = new ArrayList<>();
        List<Double> unassistedScores = new ArrayList<>();
        List<Double> hintAssistedScores = new ArrayList<>();

        List<Integer> corrVals = new ArrayList<>();
        List<Integer> compVals = new ArrayList<>();
        List<Integer> clarVals = new ArrayList<>();
        List<Integer> relVals = new ArrayList<>();

        Map<LocalDate, List<InterviewQuestion>> byDate = new TreeMap<>();
        Map<String, List<InterviewQuestion>> byTopic = new LinkedHashMap<>();
        Map<String, List<InterviewSession>> byRoleTrack = new LinkedHashMap<>();
        Map<String, List<InterviewQuestion>> byFormat = new LinkedHashMap<>();
        Map<String, Integer> missingCounts = new LinkedHashMap<>();
        Map<String, Integer> mistakeCounts = new LinkedHashMap<>();

        List<InterviewSession> chronoSessions = new ArrayList<>(filtered);
        chronoSessions.sort(Comparator.comparing(
                s -> s.getCreatedAt() != null ? s.getCreatedAt() : java.time.LocalDateTime.MIN));

        List<InterviewAnalyticsDtos.SessionTrendPoint> sessionTrends = new ArrayList<>();
        List<InterviewAnalyticsDtos.DifficultyProgressPoint> difficultyProgression = new ArrayList<>();

        for (InterviewSession s : chronoSessions) {
            List<InterviewQuestion> qs = s.getQuestions();
            String status = InterviewAdaptivePolicy.deriveSessionStatus(s, qs);
            switch (status) {
                case "COMPLETED" -> completed++;
                case "ENDED_EARLY" -> endedEarly++;
                case "IN_PROGRESS" -> inProgress++;
                default -> notStarted++;
            }

            byRoleTrack.computeIfAbsent(safe(s.getRoleTrack(), "CUSTOM"), k -> new ArrayList<>()).add(s);

            List<Double> sessScores = new ArrayList<>();
            int sessMcqAns = 0;
            int sessMcqCorrect = 0;

            for (InterviewQuestion q : qs) {
                totalGenerated++;
                int hints = q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0;
                totalHintsUsed += hints;

                String fmt = safe(q.getQuestionType(), "CONCEPTUAL").toUpperCase(Locale.ROOT);
                byFormat.computeIfAbsent(fmt, k -> new ArrayList<>()).add(q);

                String topic = isNonBlank(q.getTopic())
                        ? q.getTopic().trim()
                        : safe(q.getCategory(), "General");
                byTopic.computeIfAbsent(topic, k -> new ArrayList<>()).add(q);

                boolean isMcq = "MCQ".equals(fmt);
                if (isMcq) {
                    mcqTotal++;
                }

                if ((q.getEvaluationCount() != null ? q.getEvaluationCount() : 0) > 1) {
                    reEvaluatedCount++;
                }

                if (q.getAiScore() != null) {
                    totalEvaluated++;
                    double score = q.getAiScore().doubleValue();
                    allScores.add(score);
                    sessScores.add(score);

                    if (hints > 0) {
                        hintAssistedScores.add(score);
                    } else {
                        unassistedScores.add(score);
                    }

                    LocalDate qDate = q.getAnsweredAt() != null
                            ? q.getAnsweredAt().toLocalDate()
                            : (s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : LocalDate.now());
                    byDate.computeIfAbsent(qDate, k -> new ArrayList<>()).add(q);

                    InterviewDtos.RubricScores rubric = InterviewDtos.RubricScores.fromJson(objectMapper, q.getRubricScoresJson());
                    if (isMcq) {
                        mcqAnswered++;
                        sessMcqAns++;
                        if (Boolean.TRUE.equals(q.getCorrect())) {
                            mcqCorrect++;
                            sessMcqCorrect++;
                        }
                    } else if (rubric != null) {
                        aiRubricCount++;
                        aiRubricScores.add(score);
                        corrVals.add(rubric.correctness());
                        compVals.add(rubric.completeness());
                        clarVals.add(rubric.clarity());
                        relVals.add(rubric.relevance());
                    } else {
                        legacyCount++;
                    }

                    for (String mc : JsonUtils.fromJsonList(objectMapper, q.getMissingConceptsJson())) {
                        bumpCount(missingCounts, mc);
                    }
                    for (String mk : JsonUtils.fromJsonList(objectMapper, q.getMistakesJson())) {
                        bumpCount(mistakeCounts, mk);
                    }
                }
            }

            LocalDate sessDate = s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : LocalDate.now();
            sessionTrends.add(new InterviewAnalyticsDtos.SessionTrendPoint(
                    s.getId(),
                    sessDate,
                    s.getTargetRole(),
                    safe(s.getRoleTrack(), "CUSTOM"),
                    s.getCompany(),
                    safe(s.getMode(), "BATCH"),
                    status,
                    sessScores.size(),
                    avg(sessScores),
                    sessMcqAns > 0 ? Math.round((sessMcqCorrect * 100.0f) / sessMcqAns) : null
            ));

            List<InterviewDtos.DifficultyTransition> transitions =
                    InterviewReportBuilder.readDifficultyHistory(objectMapper, s.getDifficultyHistoryJson());
            difficultyProgression.add(new InterviewAnalyticsDtos.DifficultyProgressPoint(
                    s.getId(),
                    sessDate,
                    s.getTargetRole(),
                    safe(s.getDifficulty(), "MID"),
                    safe(s.getCurrentDifficulty(), safe(s.getDifficulty(), "MID")),
                    transitions.size()
            ));
        }

        // Rubric averages ONLY across questions with real rubric scores (never missing/MCQ as 0)
        InterviewDtos.AverageRubricScores rubricAverages = corrVals.isEmpty()
                ? null
                : new InterviewDtos.AverageRubricScores(
                        avgInt(corrVals),
                        avgInt(compVals),
                        avgInt(clarVals),
                        avgInt(relVals)
                );

        List<InterviewAnalyticsDtos.DailyTrendPoint> dailyTrends = new ArrayList<>();
        for (Map.Entry<LocalDate, List<InterviewQuestion>> entry : byDate.entrySet()) {
            List<Double> scores = entry.getValue().stream().map(q -> q.getAiScore().doubleValue()).toList();
            int hints = entry.getValue().stream().mapToInt(q -> q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0).sum();
            dailyTrends.add(new InterviewAnalyticsDtos.DailyTrendPoint(
                    entry.getKey(), entry.getValue().size(), avg(scores), hints
            ));
        }

        List<InterviewAnalyticsDtos.TopicPerformance> topicPerf = new ArrayList<>();
        List<String> strongTopics = new ArrayList<>();
        List<String> weakTopics = new ArrayList<>();
        List<String> insufficientDataTopics = new ArrayList<>();

        for (Map.Entry<String, List<InterviewQuestion>> entry : byTopic.entrySet()) {
            List<InterviewQuestion> items = entry.getValue();
            List<InterviewQuestion> evals = items.stream().filter(q -> q.getAiScore() != null).toList();
            List<Double> scores = evals.stream().map(q -> q.getAiScore().doubleValue()).toList();
            Double topicAvg = avg(scores);
            int hints = items.stream().mapToInt(q -> q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0).sum();

            List<Double> unass = evals.stream()
                    .filter(q -> (q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0) == 0)
                    .map(q -> q.getAiScore().doubleValue()).toList();
            List<Double> ass = evals.stream()
                    .filter(q -> (q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0) > 0)
                    .map(q -> q.getAiScore().doubleValue()).toList();

            String classification;
            if (evals.isEmpty()) {
                classification = "UNANSWERED";
            } else if (evals.size() < MIN_EVIDENCE_FOR_CLASSIFICATION) {
                classification = "INSUFFICIENT_DATA";
                insufficientDataTopics.add(entry.getKey());
            } else if (topicAvg >= 7.5) {
                classification = "STRONG";
                strongTopics.add(entry.getKey());
            } else if (topicAvg <= 5.5) {
                classification = "WEAK";
                weakTopics.add(entry.getKey());
            } else {
                classification = "MIXED";
            }

            topicPerf.add(new InterviewAnalyticsDtos.TopicPerformance(
                    entry.getKey(),
                    items.size(),
                    evals.size(),
                    topicAvg,
                    classification,
                    hints,
                    avg(unass),
                    avg(ass)
            ));
        }
        topicPerf.sort(Comparator.comparing(
                tp -> tp.averageScore() != null ? tp.averageScore() : 99.0));

        List<InterviewAnalyticsDtos.RolePerformance> rolePerf = new ArrayList<>();
        for (Map.Entry<String, List<InterviewSession>> entry : byRoleTrack.entrySet()) {
            List<Double> scores = new ArrayList<>();
            for (InterviewSession s : entry.getValue()) {
                for (InterviewQuestion q : s.getQuestions()) {
                    if (q.getAiScore() != null) scores.add(q.getAiScore().doubleValue());
                }
            }
            rolePerf.add(new InterviewAnalyticsDtos.RolePerformance(
                    entry.getKey(), entry.getValue().size(), scores.size(), avg(scores)
            ));
        }

        List<InterviewAnalyticsDtos.FormatPerformance> formatPerf = new ArrayList<>();
        for (Map.Entry<String, List<InterviewQuestion>> entry : byFormat.entrySet()) {
            List<InterviewQuestion> items = entry.getValue();
            List<InterviewQuestion> evals = items.stream().filter(q -> q.getAiScore() != null).toList();
            List<Double> scores = evals.stream().map(q -> q.getAiScore().doubleValue()).toList();
            int hints = items.stream().mapToInt(q -> q.getHintsUsedCount() != null ? q.getHintsUsedCount() : 0).sum();
            Integer acc = null;
            if ("MCQ".equals(entry.getKey()) && !evals.isEmpty()) {
                long correct = evals.stream().filter(q -> Boolean.TRUE.equals(q.getCorrect())).count();
                acc = Math.round((correct * 100.0f) / evals.size());
            }
            formatPerf.add(new InterviewAnalyticsDtos.FormatPerformance(
                    entry.getKey(), items.size(), evals.size(), avg(scores), acc, hints
            ));
        }

        List<InterviewAnalyticsDtos.FrequencyItem> topMissing = topItems(missingCounts, 10);
        List<InterviewAnalyticsDtos.FrequencyItem> topMistakes = topItems(mistakeCounts, 10);
        Integer mcqAccuracyPct = mcqAnswered > 0 ? Math.round((mcqCorrect * 100.0f) / mcqAnswered) : null;

        List<InterviewAnalyticsDtos.RevisionRecommendation> recommendations = buildRecommendations(
                weakTopics, insufficientDataTopics, topMissing, mcqAccuracyPct,
                avg(unassistedScores), avg(hintAssistedScores), inProgress, endedEarly
        );

        List<String> disclosures = List.of(
                "All scores are normalized onto a 0–10 scale (deterministic MCQ: 0 or 10; AI rubric: 1–10). Rubric averages include only evaluated questions with recorded rubric sub-scores — MCQs and legacy pre-4A evaluations are never counted as 0.",
                "Topics are classified as Strong (≥7.5) or Weak (≤5.5) only after at least " + MIN_EVIDENCE_FOR_CLASSIFICATION + " evaluated questions; topics with 1 evaluation are labeled Insufficient Data.",
                "Re-evaluated questions overwrite the stored answer and score rather than creating independent historical attempts.",
                InterviewCatalog.CODE_EVAL_DISCLAIMER
        );

        return new InterviewAnalyticsDtos.AnalyticsResponse(
                filtered.size(),
                completed,
                inProgress,
                endedEarly,
                notStarted,
                totalGenerated,
                totalEvaluated,
                aiRubricCount,
                reEvaluatedCount,
                legacyCount,
                avg(allScores),
                avg(aiRubricScores),
                corrVals.size(),
                rubricAverages,
                mcqTotal,
                mcqAnswered,
                mcqCorrect,
                mcqAccuracyPct,
                unassistedScores.size(),
                avg(unassistedScores),
                hintAssistedScores.size(),
                avg(hintAssistedScores),
                totalHintsUsed,
                sessionTrends,
                dailyTrends,
                topicPerf,
                rolePerf,
                formatPerf,
                difficultyProgression,
                strongTopics,
                weakTopics,
                insufficientDataTopics,
                topMissing,
                topMistakes,
                recommendations,
                new InterviewAnalyticsDtos.FilterOptions(
                        new ArrayList<>(optRoles),
                        new ArrayList<>(optDiffs),
                        new ArrayList<>(optCompanies),
                        new ArrayList<>(optModes)
                ),
                disclosures
        );
    }

    private static List<InterviewAnalyticsDtos.RevisionRecommendation> buildRecommendations(
            List<String> weakTopics,
            List<String> insufficientTopics,
            List<InterviewAnalyticsDtos.FrequencyItem> topMissing,
            Integer mcqAccuracyPct,
            Double unassistedAvg,
            Double hintAssistedAvg,
            int inProgress,
            int endedEarly) {

        List<InterviewAnalyticsDtos.RevisionRecommendation> list = new ArrayList<>();
        for (String wt : weakTopics) {
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Revise " + wt,
                    wt,
                    "Average score is ≤5.5/10 across at least " + MIN_EVIDENCE_FOR_CLASSIFICATION + " evaluated questions.",
                    "Add a focused revision task to your Career Roadmap or run a Topic Practice drill.",
                    "HIGH"
            ));
            if (list.size() >= 4) break;
        }
        if (!topMissing.isEmpty()) {
            var top = topMissing.get(0);
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Close gap: " + truncate(top.text(), 60),
                    truncate(top.text(), 100),
                    "Flagged as a missing concept in " + top.count() + " evaluated answer(s).",
                    "Review this concept and answer a fresh practice question without hints.",
                    "MEDIUM"
            ));
        }
        if (mcqAccuracyPct != null && mcqAccuracyPct < 70) {
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Boost MCQ accuracy (" + mcqAccuracyPct + "%)",
                    "Fundamentals MCQ",
                    "Deterministic MCQ accuracy is below 70%.",
                    "Run a 5-question Topic Practice MCQ session on core concepts.",
                    "HIGH"
            ));
        }
        if (hintAssistedAvg != null && unassistedAvg != null && hintAssistedAvg + 0.5 < unassistedAvg) {
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Practice unassisted recall",
                    "Unassisted Recall",
                    "Hint-assisted average (" + hintAssistedAvg + ") trails unassisted (" + unassistedAvg + ").",
                    "Retry hinted topics without revealing progressive hints.",
                    "MEDIUM"
            ));
        }
        if (!insufficientTopics.isEmpty() && weakTopics.isEmpty()) {
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Gather more evidence on " + insufficientTopics.get(0),
                    insufficientTopics.get(0),
                    "Only 1 evaluated question recorded so far — too early to classify as strong or weak.",
                    "Answer at least one more question in this topic for reliable tracking.",
                    "LOW"
            ));
        }
        if (inProgress + endedEarly > 0) {
            list.add(new InterviewAnalyticsDtos.RevisionRecommendation(
                    "Resume or close unfinished sessions",
                    "Session Consistency",
                    inProgress + " in-progress and " + endedEarly + " ended-early session(s) in current view.",
                    "Finish an open session to build stronger topic evidence.",
                    "LOW"
            ));
        }
        return list;
    }

    private static void bumpCount(Map<String, Integer> map, String raw) {
        if (raw == null || raw.isBlank()) return;
        String clean = raw.trim();
        map.merge(clean, 1, Integer::sum);
    }

    private static List<InterviewAnalyticsDtos.FrequencyItem> topItems(Map<String, Integer> map, int limit) {
        return map.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .map(e -> new InterviewAnalyticsDtos.FrequencyItem(e.getKey(), e.getValue()))
                .toList();
    }

    private static Double avg(List<Double> values) {
        if (values == null || values.isEmpty()) return null;
        return round1(values.stream().mapToDouble(Double::doubleValue).average().orElse(0));
    }

    private static double avgInt(List<Integer> values) {
        return round1(values.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private static String normFilter(String v) {
        if (v == null || v.isBlank() || "ALL".equalsIgnoreCase(v.trim())) return null;
        return v.trim();
    }

    private static String safe(String v, String fallback) {
        return (v == null || v.isBlank()) ? fallback : v.trim();
    }

    private static boolean isNonBlank(String v) {
        return v != null && !v.isBlank();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1).trim() + "…";
    }
}
