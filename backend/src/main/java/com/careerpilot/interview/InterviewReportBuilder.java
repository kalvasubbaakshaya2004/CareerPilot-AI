package com.careerpilot.interview;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic completion report computed strictly from persisted session questions,
 * evaluations, deterministic MCQ outcomes, hint usage, and recorded difficulty transitions.
 */
public final class InterviewReportBuilder {

    private static final TypeReference<List<InterviewDtos.DifficultyTransition>> TRANSITION_LIST = new TypeReference<>() {};

    private InterviewReportBuilder() {
    }

    public static InterviewDtos.SessionReportResponse build(
            InterviewSession session,
            List<InterviewQuestion> questions,
            ObjectMapper mapper) {

        String status = InterviewAdaptivePolicy.deriveSessionStatus(session, questions);
        int generated = questions.size();
        List<InterviewQuestion> evaluated = questions.stream().filter(q -> q.getAiScore() != null).toList();
        int answered = evaluated.size();
        int unanswered = generated - answered;
        int target = session.getTargetQuestionCount() != null ? session.getTargetQuestionCount() : Math.max(generated, 1);

        int denominator = "ADAPTIVE".equalsIgnoreCase(session.getMode())
                ? Math.max(target, InterviewAdaptivePolicy.coreQuestionsCount(questions))
                : Math.max(generated, 1);
        int coreAnswered = "ADAPTIVE".equalsIgnoreCase(session.getMode())
                ? (int) evaluated.stream().filter(q -> !Boolean.TRUE.equals(q.getFollowUp())).count()
                : answered;
        int completionPercent = denominator == 0 ? 0 : Math.min(100, Math.round((coreAnswered * 100.0f) / denominator));

        Double overallAvg = averageScore(evaluated);

        // Separate unassisted vs hint-assisted performance honestly
        List<InterviewQuestion> unassisted = evaluated.stream()
                .filter(q -> safeInt(q.getHintsUsedCount()) == 0)
                .toList();
        List<InterviewQuestion> hintAssisted = evaluated.stream()
                .filter(q -> safeInt(q.getHintsUsedCount()) > 0)
                .toList();
        int totalHintsUsed = questions.stream().mapToInt(q -> safeInt(q.getHintsUsedCount())).sum();
        int questionsWithHints = (int) questions.stream().filter(q -> safeInt(q.getHintsUsedCount()) > 0).count();

        // MCQ accuracy
        List<InterviewQuestion> mcqs = questions.stream()
                .filter(q -> "MCQ".equalsIgnoreCase(q.getQuestionType()))
                .toList();
        List<InterviewQuestion> answeredMcqs = mcqs.stream().filter(q -> q.getAiScore() != null).toList();
        int mcqCorrect = (int) answeredMcqs.stream().filter(q -> Boolean.TRUE.equals(q.getCorrect())).count();
        Integer mcqAccuracyPct = answeredMcqs.isEmpty()
                ? null
                : Math.round((mcqCorrect * 100.0f) / answeredMcqs.size());

        // Rubric average ONLY across questions with real AI rubric sub-scores (never MCQs or legacy null rubrics)
        List<InterviewDtos.RubricScores> rubrics = new ArrayList<>();
        for (InterviewQuestion q : evaluated) {
            InterviewDtos.RubricScores rs = InterviewDtos.RubricScores.fromJson(mapper, q.getRubricScoresJson());
            if (rs != null) {
                rubrics.add(rs);
            }
        }
        InterviewDtos.AverageRubricScores avgRubric = rubrics.isEmpty()
                ? null
                : new InterviewDtos.AverageRubricScores(
                        round1(rubrics.stream().mapToInt(InterviewDtos.RubricScores::correctness).average().orElse(0)),
                        round1(rubrics.stream().mapToInt(InterviewDtos.RubricScores::completeness).average().orElse(0)),
                        round1(rubrics.stream().mapToInt(InterviewDtos.RubricScores::clarity).average().orElse(0)),
                        round1(rubrics.stream().mapToInt(InterviewDtos.RubricScores::relevance).average().orElse(0))
                );

        // Format and Topic breakdowns
        Map<String, List<InterviewQuestion>> byFormat = new LinkedHashMap<>();
        Map<String, List<InterviewQuestion>> byTopic = new LinkedHashMap<>();
        Set<String> missingConcepts = new LinkedHashSet<>();
        Set<String> mistakes = new LinkedHashSet<>();
        int reEvaluatedCount = 0;

        for (InterviewQuestion q : questions) {
            String fmt = q.getQuestionType() != null && !q.getQuestionType().isBlank() ? q.getQuestionType() : "CONCEPTUAL";
            byFormat.computeIfAbsent(fmt, k -> new ArrayList<>()).add(q);

            String topic = q.getTopic() != null && !q.getTopic().isBlank() ? q.getTopic() : (q.getCategory() != null ? q.getCategory() : "General");
            byTopic.computeIfAbsent(topic, k -> new ArrayList<>()).add(q);

            if (safeInt(q.getEvaluationCount()) > 1) {
                reEvaluatedCount++;
            }
            if (q.getAiScore() != null) {
                for (String mc : JsonUtils.fromJsonList(mapper, q.getMissingConceptsJson())) {
                    if (missingConcepts.size() < 10) missingConcepts.add(mc);
                }
                for (String mk : JsonUtils.fromJsonList(mapper, q.getMistakesJson())) {
                    if (mistakes.size() < 10) mistakes.add(mk);
                }
            }
        }

        List<InterviewDtos.BreakdownEntry> formatBreakdown = buildBreakdown(byFormat);
        List<InterviewDtos.BreakdownEntry> topicBreakdown = buildBreakdown(byTopic);

        List<String> strongTopics = topicBreakdown.stream()
                .filter(e -> e.averageScore() != null && e.averageScore() >= 7.5)
                .map(InterviewDtos.BreakdownEntry::label)
                .toList();
        List<String> weakTopics = topicBreakdown.stream()
                .filter(e -> e.averageScore() != null && e.averageScore() <= 5.5)
                .map(InterviewDtos.BreakdownEntry::label)
                .toList();

        List<InterviewDtos.DifficultyTransition> trajectory = readDifficultyHistory(mapper, session.getDifficultyHistoryJson());
        int followUpCount = InterviewAdaptivePolicy.totalFollowUpsCount(questions);

        List<String> nextSteps = new ArrayList<>();
        if (!weakTopics.isEmpty()) {
            nextSteps.add("Drill weak topic(s) first: " + String.join(", ", weakTopics) + ".");
        }
        if (!missingConcepts.isEmpty()) {
            nextSteps.add("Review missing concepts flagged in evaluations (" + Math.min(missingConcepts.size(), 3) + " top items listed below).");
        }
        if (mcqAccuracyPct != null && mcqAccuracyPct < 70) {
            nextSteps.add("MCQ accuracy is " + mcqAccuracyPct + "% — revisit fundamentals with a focused Topic Practice MCQ drill.");
        }
        if (!hintAssisted.isEmpty()) {
            Double unassistedAvg = averageScore(unassisted);
            Double assistedAvg = averageScore(hintAssisted);
            if (unassisted.isEmpty()) {
                nextSteps.add("All evaluated questions used hints — try an unassisted round to gauge independent recall.");
            } else if (assistedAvg != null && unassistedAvg != null && assistedAvg < unassistedAvg) {
                nextSteps.add("Hint-assisted average (" + assistedAvg + ") trails unassisted (" + unassistedAvg + ") — re-practice hinted topics without hints.");
            }
        }
        if ("ENDED_EARLY".equals(status) || "IN_PROGRESS".equals(status)) {
            nextSteps.add("Session is unfinished (" + status + ") — resume remaining questions or start a shorter target count.");
        }
        if (nextSteps.isEmpty() && answered > 0) {
            nextSteps.add("Solid session performance — try raising starting difficulty or mixing in Debugging / Scenario formats.");
        }

        List<String> disclosures = List.of(
                InterviewCatalog.COMPANY_DISCLAIMER,
                InterviewCatalog.CODE_EVAL_DISCLAIMER,
                InterviewCatalog.WRITTEN_ONLY_DISCLAIMER,
                "MCQs are graded deterministically without AI calls. Re-evaluations overwrite previous stored answers rather than creating independent attempt history."
        );

        return new InterviewDtos.SessionReportResponse(
                session.getId(),
                session.getMode(),
                status,
                session.getRoleTrack(),
                session.getCompanyCategory(),
                target,
                generated,
                answered,
                unanswered,
                completionPercent,
                overallAvg,
                unassisted.size(),
                averageScore(unassisted),
                hintAssisted.size(),
                averageScore(hintAssisted),
                totalHintsUsed,
                questionsWithHints,
                mcqs.size(),
                answeredMcqs.size(),
                mcqCorrect,
                mcqAccuracyPct,
                followUpCount,
                session.getDifficulty(),
                session.getCurrentDifficulty(),
                trajectory,
                avgRubric,
                formatBreakdown,
                topicBreakdown,
                strongTopics,
                weakTopics,
                new ArrayList<>(missingConcepts),
                new ArrayList<>(mistakes),
                nextSteps,
                reEvaluatedCount,
                session.getCompletedAt(),
                disclosures
        );
    }

    public static List<InterviewDtos.DifficultyTransition> readDifficultyHistory(ObjectMapper mapper, String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<InterviewDtos.DifficultyTransition> list = mapper.readValue(json, TRANSITION_LIST);
            return list != null ? list : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    private static List<InterviewDtos.BreakdownEntry> buildBreakdown(Map<String, List<InterviewQuestion>> grouped) {
        List<InterviewDtos.BreakdownEntry> entries = new ArrayList<>();
        for (Map.Entry<String, List<InterviewQuestion>> e : grouped.entrySet()) {
            List<InterviewQuestion> items = e.getValue();
            List<InterviewQuestion> evals = items.stream().filter(q -> q.getAiScore() != null).toList();
            int hints = items.stream().mapToInt(q -> safeInt(q.getHintsUsedCount())).sum();
            entries.add(new InterviewDtos.BreakdownEntry(
                    e.getKey(),
                    items.size(),
                    evals.size(),
                    averageScore(evals),
                    hints
            ));
        }
        return entries;
    }

    private static Double averageScore(List<InterviewQuestion> evaluated) {
        if (evaluated == null || evaluated.isEmpty()) {
            return null;
        }
        return round1(evaluated.stream().mapToInt(InterviewQuestion::getAiScore).average().orElse(0));
    }

    private static int safeInt(Integer v) {
        return v != null ? v : 0;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
