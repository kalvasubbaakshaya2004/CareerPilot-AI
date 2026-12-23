package com.careerpilot.interview;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Deterministic adaptive interview rules: difficulty adjustment, bounded follow-up gating,
 * anti-repetition check, and consistent session completion rules.
 */
public final class InterviewAdaptivePolicy {

    private static final double DUPLICATE_JACCARD_THRESHOLD = 0.72;
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "that", "this", "from", "your", "how", "what", "why",
            "when", "where", "would", "could", "should", "have", "does", "into", "about", "explain",
            "describe", "design", "write", "give", "using", "used", "will", "you", "are", "was", "were",
            "been", "being", "their", "there", "which", "while", "also", "more", "most", "some", "any"
    );

    private InterviewAdaptivePolicy() {
    }

    public static DifficultyDecision adjustDifficulty(
            String currentDifficulty,
            int score,
            int hintsUsed,
            boolean isMcq,
            Boolean isCorrect,
            int afterQuestionOrder) {

        String current = normalizeOrDefault(currentDifficulty);
        String next = current;
        String reason;

        if (isMcq) {
            if (Boolean.TRUE.equals(isCorrect)) {
                if (hintsUsed == 0) {
                    next = InterviewCatalog.stepDifficultyUp(current);
                    reason = next.equals(current)
                            ? "Correct MCQ without hints at maximum difficulty (" + current + ")."
                            : "Correct MCQ answered without hints — stepped up to " + next + ".";
                } else {
                    reason = "Correct MCQ with " + hintsUsed + " hint(s) — holding at " + current + ".";
                }
            } else {
                next = InterviewCatalog.stepDifficultyDown(current);
                reason = next.equals(current)
                        ? "Incorrect MCQ at entry difficulty (" + current + ")."
                        : "Incorrect MCQ — stepped down to " + next + " to reinforce fundamentals.";
            }
        } else if (score <= 4) {
            next = InterviewCatalog.stepDifficultyDown(current);
            reason = next.equals(current)
                    ? "Score " + score + "/10 at entry difficulty (" + current + ")."
                    : "Score " + score + "/10 — stepped down to " + next + " to focus on core fundamentals.";
        } else if (score >= 8) {
            if (hintsUsed == 0 || (score >= 9 && hintsUsed <= 1)) {
                next = InterviewCatalog.stepDifficultyUp(current);
                reason = next.equals(current)
                        ? "Strong score (" + score + "/10) at maximum difficulty (" + current + ")."
                        : "Strong score (" + score + "/10, " + hintsUsed + " hint(s)) — stepped up to " + next + ".";
            } else {
                reason = "Strong score (" + score + "/10) but hint-assisted (" + hintsUsed + " hint(s)) — holding at " + current + ".";
            }
        } else {
            reason = "Score " + score + "/10 — holding difficulty at " + current + ".";
        }

        return new DifficultyDecision(afterQuestionOrder, current, next, score, hintsUsed, reason, !next.equals(current));
    }

    public static FollowUpEligibility evaluateFollowUpEligibility(
            InterviewSession session,
            List<InterviewQuestion> questions,
            InterviewQuestion lastQuestion,
            List<String> lastMissingConcepts,
            List<String> lastMistakes) {

        if (!"ADAPTIVE".equalsIgnoreCase(session.getMode())) {
            return new FollowUpEligibility(false, "Follow-up questions are available only in Adaptive mode.");
        }
        int maxPerQ = session.getMaxFollowUpsPerQuestion() != null ? session.getMaxFollowUpsPerQuestion() : 1;
        int maxTotal = session.getMaxTotalFollowUps() != null ? session.getMaxTotalFollowUps() : 3;

        if (maxPerQ <= 0 || maxTotal <= 0) {
            return new FollowUpEligibility(false, "Follow-up questions are disabled for this session.");
        }
        if (lastQuestion == null || lastQuestion.getAiScore() == null) {
            return new FollowUpEligibility(false, "Evaluate the current question before requesting a follow-up.");
        }
        long totalFollowUps = questions.stream().filter(q -> Boolean.TRUE.equals(q.getFollowUp())).count();
        if (totalFollowUps >= maxTotal) {
            return new FollowUpEligibility(false, "Session follow-up cap reached (" + totalFollowUps + "/" + maxTotal + ").");
        }

        int chainDepth = followUpChainDepth(lastQuestion, questions);
        if (chainDepth >= maxPerQ) {
            return new FollowUpEligibility(false, "Follow-up limit reached for this question thread (" + chainDepth + "/" + maxPerQ + ").");
        }

        // Check direct children count of parent root
        Long rootId = Boolean.TRUE.equals(lastQuestion.getFollowUp()) && lastQuestion.getParentQuestionId() != null
                ? lastQuestion.getParentQuestionId()
                : lastQuestion.getId();
        long threadFollowUps = questions.stream()
                .filter(q -> Boolean.TRUE.equals(q.getFollowUp()) && rootId.equals(q.getParentQuestionId()))
                .count();
        if (threadFollowUps >= maxPerQ) {
            return new FollowUpEligibility(false, "Follow-up limit reached for this question thread (" + threadFollowUps + "/" + maxPerQ + ").");
        }

        boolean hasWeakness = !lastMistakes.isEmpty()
                || !lastMissingConcepts.isEmpty()
                || Boolean.FALSE.equals(lastQuestion.getCorrect())
                || lastQuestion.getAiScore() <= 6;
        String suggestedReason = !lastMistakes.isEmpty()
                ? "Clarify misconception: " + truncate(lastMistakes.get(0), 180)
                : !lastMissingConcepts.isEmpty()
                ? "Probe missing concept: " + truncate(lastMissingConcepts.get(0), 180)
                : Boolean.FALSE.equals(lastQuestion.getCorrect())
                ? "Reinforce concept after incorrect MCQ answer"
                : hasWeakness
                ? "Deepen understanding after score " + lastQuestion.getAiScore() + "/10"
                : "Probe edge cases or deeper trade-offs";

        return new FollowUpEligibility(true, suggestedReason, hasWeakness);
    }

    public static String deriveSessionStatus(InterviewSession session, List<InterviewQuestion> questions) {
        if ("ENDED_EARLY".equalsIgnoreCase(session.getSessionStatus())) {
            return "ENDED_EARLY";
        }
        int total = questions.size();
        int answered = (int) questions.stream().filter(q -> q.getAiScore() != null).count();
        int target = session.getTargetQuestionCount() != null ? session.getTargetQuestionCount() : Math.max(total, 1);

        if (answered == 0) {
            return "NOT_STARTED";
        }
        if ("ADAPTIVE".equalsIgnoreCase(session.getMode())) {
            int unanswered = total - answered;
            int coreAnswered = (int) questions.stream()
                    .filter(q -> q.getAiScore() != null && !Boolean.TRUE.equals(q.getFollowUp()))
                    .count();
            if (coreAnswered >= target && unanswered == 0) {
                return "COMPLETED";
            }
            return "IN_PROGRESS";
        }
        return (total > 0 && answered >= total) ? "COMPLETED" : "IN_PROGRESS";
    }

    public static boolean isNearDuplicate(String candidateText, List<String> existingTexts) {
        Set<String> candidateTokens = tokenize(candidateText);
        if (candidateTokens.size() < 4 || existingTexts == null || existingTexts.isEmpty()) {
            return false;
        }
        for (String existing : existingTexts) {
            Set<String> existingTokens = tokenize(existing);
            if (existingTokens.size() < 4) {
                continue;
            }
            int intersection = 0;
            for (String token : candidateTokens) {
                if (existingTokens.contains(token)) {
                    intersection++;
                }
            }
            int union = candidateTokens.size() + existingTokens.size() - intersection;
            if (union > 0 && ((double) intersection / union) >= DUPLICATE_JACCARD_THRESHOLD) {
                return true;
            }
        }
        return false;
    }

    public static int followUpChainDepth(InterviewQuestion q, List<InterviewQuestion> all) {
        int depth = 0;
        Long currentParent = Boolean.TRUE.equals(q.getFollowUp()) ? q.getParentQuestionId() : null;
        int guard = 0;
        while (currentParent != null && guard < 10) {
            depth++;
            guard++;
            Long pid = currentParent;
            currentParent = all.stream()
                    .filter(item -> pid.equals(item.getId()) && Boolean.TRUE.equals(item.getFollowUp()))
                    .map(InterviewQuestion::getParentQuestionId)
                    .findFirst()
                    .orElse(null);
        }
        return depth;
    }

    public static int coreQuestionsCount(List<InterviewQuestion> questions) {
        return (int) questions.stream().filter(q -> !Boolean.TRUE.equals(q.getFollowUp())).count();
    }

    public static int totalFollowUpsCount(List<InterviewQuestion> questions) {
        return (int) questions.stream().filter(q -> Boolean.TRUE.equals(q.getFollowUp())).count();
    }

    private static Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(t -> t.length() >= 3 && !STOP_WORDS.contains(t))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private static String normalizeOrDefault(String diff) {
        if (diff == null || diff.isBlank()) {
            return "MID";
        }
        String up = diff.trim().toUpperCase(Locale.ROOT);
        return InterviewCatalog.VALID_DIFFICULTIES.contains(up) ? up : "MID";
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1).trim() + "…";
    }

    public record DifficultyDecision(
            int afterQuestionOrder,
            String fromDifficulty,
            String toDifficulty,
            int score,
            int hintsUsed,
            String reason,
            boolean changed
    ) {}

    public record FollowUpEligibility(
            boolean allowed,
            String reason,
            boolean autoRecommended
    ) {
        public FollowUpEligibility(boolean allowed, String reason) {
            this(allowed, reason, false);
        }
    }
}
