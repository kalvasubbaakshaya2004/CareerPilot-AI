package com.careerpilot.planner;

import com.careerpilot.job.Priority;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class PlannerDtos {

    private PlannerDtos() {
    }

    public record TaskRequest(
            @NotBlank(message = "Task title is required")
            @Size(max = 200)
            String title,

            String description,

            @NotNull(message = "Task date is required")
            LocalDate taskDate,

            PlannerCategory category,
            Priority priority,

            @Min(value = 5, message = "Estimated minutes must be at least 5")
            @Max(value = 480, message = "Estimated minutes cannot exceed 480")
            Integer estimatedMinutes
    ) {}

    public record AiPlanRequest(
            LocalDate taskDate,

            @Min(value = 1, message = "Available hours must be between 1 and 12")
            @Max(value = 12, message = "Available hours must be between 1 and 12")
            Integer availableHours,

            @Size(max = 300)
            String focusGoal
    ) {}

    public record TaskResponse(
            Long id,
            String title,
            String description,
            LocalDate taskDate,
            PlannerCategory category,
            Priority priority,
            Integer estimatedMinutes,
            boolean completed,
            boolean aiGenerated,
            LocalDateTime completedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static TaskResponse from(PlannerTask t) {
            return new TaskResponse(
                    t.getId(),
                    t.getTitle(),
                    t.getDescription(),
                    t.getTaskDate(),
                    t.getCategory(),
                    t.getPriority(),
                    t.getEstimatedMinutes(),
                    t.isCompleted(),
                    t.isAiGenerated(),
                    t.getCompletedAt(),
                    t.getCreatedAt(),
                    t.getUpdatedAt()
            );
        }
    }
}

