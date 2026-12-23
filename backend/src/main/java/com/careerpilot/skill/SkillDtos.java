package com.careerpilot.skill;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class SkillDtos {

    private SkillDtos() {
    }

    public record SkillRequest(
            @NotBlank(message = "Skill name is required")
            @Size(max = 120)
            String name,

            SkillCategory category,

            @Min(value = 1, message = "Current level must be between 1 and 5")
            @Max(value = 5, message = "Current level must be between 1 and 5")
            Integer currentLevel,

            @Min(value = 1, message = "Target level must be between 1 and 5")
            @Max(value = 5, message = "Target level must be between 1 and 5")
            Integer targetLevel,

            SkillStatus status,

            @DecimalMin(value = "0.5", message = "Target hours must be at least 0.5")
            @DecimalMax(value = "1000.0")
            BigDecimal targetHours,

            String resources
    ) {}

    public record LogProgressRequest(
            @NotNull(message = "Hours spent is required")
            @DecimalMin(value = "0.1", message = "Hours spent must be at least 0.1")
            @DecimalMax(value = "24.0", message = "Hours spent cannot exceed 24 in one log")
            BigDecimal hoursSpent,

            @NotBlank(message = "Topic is required")
            @Size(max = 200)
            String topic,

            String notes,
            LocalDate loggedDate
    ) {}

    public record SkillResponse(
            Long id,
            String name,
            SkillCategory category,
            Integer currentLevel,
            Integer targetLevel,
            SkillStatus status,
            BigDecimal hoursLogged,
            BigDecimal targetHours,
            String resources,
            String aiRoadmap,
            LocalDate lastPracticedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static SkillResponse from(Skill s) {
            return new SkillResponse(
                    s.getId(),
                    s.getName(),
                    s.getCategory(),
                    s.getCurrentLevel(),
                    s.getTargetLevel(),
                    s.getStatus(),
                    s.getHoursLogged(),
                    s.getTargetHours(),
                    s.getResources(),
                    s.getAiRoadmap(),
                    s.getLastPracticedAt(),
                    s.getCreatedAt(),
                    s.getUpdatedAt()
            );
        }
    }

    public record LearningLogResponse(
            Long id,
            Long skillId,
            BigDecimal hoursSpent,
            String topic,
            String notes,
            LocalDate loggedDate,
            LocalDateTime createdAt
    ) {
        public static LearningLogResponse from(LearningLog log) {
            return new LearningLogResponse(
                    log.getId(),
                    log.getSkill().getId(),
                    log.getHoursSpent(),
                    log.getTopic(),
                    log.getNotes(),
                    log.getLoggedDate(),
                    log.getCreatedAt()
            );
        }
    }
}

