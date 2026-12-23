package com.careerpilot.interview;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InterviewAdaptivePolicyTest {

    @Test
    void adjustDifficultyShouldScaleBasedOnScoreHintsAndMcq() {
        var up = InterviewAdaptivePolicy.adjustDifficulty("JUNIOR", 9, 0, false, null, 1);
        assertEquals("MID", up.toDifficulty());
        assertTrue(up.changed());

        var holdHintAssisted = InterviewAdaptivePolicy.adjustDifficulty("JUNIOR", 8, 2, false, null, 2);
        assertEquals("JUNIOR", holdHintAssisted.toDifficulty());
        assertFalse(holdHintAssisted.changed());
        assertTrue(holdHintAssisted.reason().toLowerCase().contains("hint"));

        var down = InterviewAdaptivePolicy.adjustDifficulty("MID", 3, 0, false, null, 3);
        assertEquals("JUNIOR", down.toDifficulty());
        assertTrue(down.changed());

        var clampTop = InterviewAdaptivePolicy.adjustDifficulty("SENIOR", 10, 0, false, null, 4);
        assertEquals("SENIOR", clampTop.toDifficulty());

        var clampBottom = InterviewAdaptivePolicy.adjustDifficulty("FRESHER", 2, 0, false, null, 5);
        assertEquals("FRESHER", clampBottom.toDifficulty());

        var mcqRightNoHint = InterviewAdaptivePolicy.adjustDifficulty("FRESHER", 10, 0, true, true, 6);
        assertEquals("JUNIOR", mcqRightNoHint.toDifficulty());

        var mcqRightWithHint = InterviewAdaptivePolicy.adjustDifficulty("FRESHER", 10, 1, true, true, 7);
        assertEquals("FRESHER", mcqRightWithHint.toDifficulty());

        var mcqWrong = InterviewAdaptivePolicy.adjustDifficulty("MID", 0, 0, true, false, 8);
        assertEquals("JUNIOR", mcqWrong.toDifficulty());
    }

    @Test
    void antiRepetitionShouldFlagNearDuplicatesAndAllowDistinctQuestions() {
        List<String> existing = List.of(
                "How does Spring Boot transaction propagation handle REQUIRED versus REQUIRES_NEW modes?",
                "Explain database indexing trade-offs for write-heavy relational tables."
        );

        assertTrue(InterviewAdaptivePolicy.isNearDuplicate(
                "How does Spring Boot transaction propagation handle REQUIRED versus REQUIRES_NEW?",
                existing
        ));
        assertFalse(InterviewAdaptivePolicy.isNearDuplicate(
                "How do UART, SPI, and I2C differ in clock synchronization and wiring complexity?",
                existing
        ));
    }

    @Test
    void followUpEligibilityAndSessionStatusShouldRespectCapsAndMode() {
        InterviewSession batch = new InterviewSession();
        batch.setMode("BATCH");
        InterviewQuestion q1 = new InterviewQuestion();
        q1.setId(1L);
        q1.setAiScore(4);
        assertFalse(InterviewAdaptivePolicy.evaluateFollowUpEligibility(batch, List.of(q1), q1, List.of("gap"), List.of()).allowed());

        InterviewSession adaptive = new InterviewSession();
        adaptive.setMode("ADAPTIVE");
        adaptive.setTargetQuestionCount(2);
        adaptive.setMaxFollowUpsPerQuestion(1);
        adaptive.setMaxTotalFollowUps(2);
        assertTrue(InterviewAdaptivePolicy.evaluateFollowUpEligibility(adaptive, List.of(q1), q1, List.of("gap"), List.of()).allowed());
        assertEquals("IN_PROGRESS", InterviewAdaptivePolicy.deriveSessionStatus(adaptive, List.of(q1)));

        InterviewQuestion fu1 = new InterviewQuestion();
        fu1.setId(2L);
        fu1.setFollowUp(true);
        fu1.setParentQuestionId(1L);
        fu1.setAiScore(6);
        assertFalse(InterviewAdaptivePolicy.evaluateFollowUpEligibility(adaptive, List.of(q1, fu1), fu1, List.of("gap"), List.of()).allowed());

        InterviewQuestion q2 = new InterviewQuestion();
        q2.setId(3L);
        q2.setFollowUp(false);
        q2.setAiScore(8);
        assertEquals("COMPLETED", InterviewAdaptivePolicy.deriveSessionStatus(adaptive, List.of(q1, fu1, q2)));

        adaptive.setSessionStatus("ENDED_EARLY");
        assertEquals("ENDED_EARLY", InterviewAdaptivePolicy.deriveSessionStatus(adaptive, List.of(q1)));
    }
}
