package com.careerpilot.interview;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class InterviewPrepPlanDtos {

    private InterviewPrepPlanDtos() {
    }

    public record CreatePlanRequest(
            Long resumeId,
            Long jobApplicationId,
            Long jobListingId,
            @Size(max = 200)
            String title,
            @NotBlank(message = "Target role is required")
            @Size(max = 180)
            String targetRole,
            @Size(max = 60)
            String roleTrack,
            @Size(max = 150)
            String company,
            @Size(max = 40)
            String companyCategory,
            @NotNull(message = "Interview date is required")
            LocalDate interviewDate,
            @NotNull(message = "Daily preparation minutes are required")
            @Min(value = 20, message = "Daily minutes must be at least 20")
            @Max(value = 480, message = "Daily minutes must be 480 or fewer")
            Integer dailyMinutes,
            @Size(max = 8)
            List<@Size(max = 100) String> selectedTopics,
            @Size(max = 12000)
            String jobDescription,
            Boolean jdIsPartial,
            @Size(max = 200)
            String sourceAttribution,
            @Size(max = 64)
            String clientRequestId
    ) {}

    public record UpdatePlanRequest(
            @Size(max = 200)
            String title,
            LocalDate interviewDate,
            @Min(20) @Max(480)
            Integer dailyMinutes,
            @Size(max = 25)
            String status,
            @Size(max = 12)
            List<@Size(max = 200) String> finalChecklist
    ) {}

    public record CreateTaskRequest(
            @NotNull
            LocalDate scheduledDate,
            @NotBlank
            @Size(max = 200)
            String title,
            @Size(max = 1500)
            String description,
            @NotBlank
            @Size(max = 40)
            String taskCategory,
            @NotNull @Min(10) @Max(480)
            Integer estimatedMinutes,
            @Size(max = 20)
            String priority,
            @Size(max = 120)
            String topic
    ) {}

    public record UpdateTaskRequest(
            LocalDate scheduledDate,
            @Size(max = 200)
            String title,
            @Size(max = 1500)
            String description,
            @Size(max = 40)
            String taskCategory,
            @Min(10) @Max(480)
            Integer estimatedMinutes,
            @Size(max = 20)
            String priority,
            @Size(max = 120)
            String topic,
            Boolean completed
    ) {}

    public record SyncPlannerRequest(
            List<Long> taskIds
    ) {}

    public record SyncPlannerResponse(
            Long planId,
            int createdCount,
            int alreadySyncedCount,
            List<Long> syncedTaskIds,
            String message
    ) {}

    public record RevisionTaskRequest(
            @NotBlank
            @Size(max = 120)
            String topic,
            LocalDate targetDate,
            @Min(15) @Max(240)
            Integer estimatedMinutes,
            @Size(max = 500)
            String detail
    ) {}

    public record RevisionTaskResponse(
            Long plannerTaskId,
            boolean created,
            String title,
            LocalDate taskDate,
            String message
    ) {}

    public record TrackSkillRequest(
            @NotBlank
            @Size(max = 120)
            String skillName,
            @Size(max = 40)
            String category
    ) {}

    public record TrackSkillResponse(
            Long skillId,
            String name,
            boolean created,
            String message
    ) {}

    public record JobContextResponse(
            String sourceType,
            Long jobListingId,
            Long jobApplicationId,
            Long resumeId,
            String resumeTitle,
            String title,
            String company,
            String roleCategory,
            String suggestedRoleTrack,
            String suggestedCompanyCategory,
            String description,
            boolean jdIsPartial,
            String jdNotice,
            String sourceName,
            String sourceAttribution,
            String applyUrl,
            List<String> matchedSkills,
            List<String> missingSkills
    ) {}

    public record PlanTaskResponse(
            Long id,
            Long planId,
            int dayNumber,
            LocalDate scheduledDate,
            String title,
            String description,
            String taskCategory,
            int estimatedMinutes,
            String priority,
            String topic,
            boolean completed,
            LocalDateTime completedAt,
            Long plannerTaskId,
            boolean syncedToPlanner,
            LocalDateTime syncedAt,
            int taskOrder
    ) {
        public static PlanTaskResponse from(InterviewPrepPlanTask t) {
            return new PlanTaskResponse(
                    t.getId(),
                    t.getPlan().getId(),
                    t.getDayNumber(),
                    t.getScheduledDate(),
                    t.getTitle(),
                    t.getDescription(),
                    t.getTaskCategory(),
                    t.getEstimatedMinutes(),
                    t.getPriority(),
                    t.getTopic(),
                    t.isCompleted(),
                    t.getCompletedAt(),
                    t.getPlannerTask() != null ? t.getPlannerTask().getId() : null,
                    t.getPlannerTask() != null,
                    t.getSyncedAt(),
                    t.getTaskOrder()
            );
        }
    }

    public record PlanResponse(
            Long id,
            Long resumeId,
            String resumeTitle,
            Long jobApplicationId,
            Long jobListingId,
            String title,
            String targetRole,
            String roleTrack,
            String company,
            String companyCategory,
            LocalDate interviewDate,
            int dailyMinutes,
            List<String> selectedTopics,
            String jobDescription,
            boolean jdIsPartial,
            String sourceAttribution,
            List<String> weakTopicsSnapshot,
            List<String> finalChecklist,
            InterviewDtos.GroundingSummary groundingSummary,
            String status,
            String generationProvider,
            String generationModel,
            String promptVersion,
            int totalTasks,
            int completedTasks,
            int completionPercent,
            int syncedTasksCount,
            int totalMinutesPlanned,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<PlanTaskResponse> tasks
    ) {
        public static PlanResponse from(InterviewPrepPlan p, ObjectMapper mapper) {
            List<PlanTaskResponse> taskResponses = p.getTasks().stream()
                    .map(PlanTaskResponse::from)
                    .toList();
            int total = taskResponses.size();
            int done = (int) taskResponses.stream().filter(PlanTaskResponse::completed).count();
            int synced = (int) taskResponses.stream().filter(PlanTaskResponse::syncedToPlanner).count();
            int pct = total == 0 ? 0 : Math.round((done * 100.0f) / total);
            int totalMins = taskResponses.stream().mapToInt(PlanTaskResponse::estimatedMinutes).sum();

            return new PlanResponse(
                    p.getId(),
                    p.getResume() != null ? p.getResume().getId() : null,
                    p.getResume() != null ? p.getResume().getTitle() : null,
                    p.getJobApplication() != null ? p.getJobApplication().getId() : null,
                    p.getJobListing() != null ? p.getJobListing().getId() : null,
                    p.getTitle(),
                    p.getTargetRole(),
                    p.getRoleTrack(),
                    p.getCompany(),
                    p.getCompanyCategory(),
                    p.getInterviewDate(),
                    p.getDailyMinutes(),
                    JsonUtils.fromJsonList(mapper, p.getSelectedTopicsJson()),
                    p.getJobDescription(),
                    p.isJdIsPartial(),
                    p.getSourceAttribution(),
                    JsonUtils.fromJsonList(mapper, p.getWeakTopicsSnapshotJson()),
                    JsonUtils.fromJsonList(mapper, p.getFinalChecklistJson()),
                    InterviewDtos.GroundingSummary.fromJson(mapper, p.getGroundingSummaryJson()),
                    p.getStatus(),
                    p.getGenerationProvider(),
                    p.getGenerationModel(),
                    p.getPromptVersion(),
                    total,
                    done,
                    pct,
                    synced,
                    totalMins,
                    p.getCreatedAt(),
                    p.getUpdatedAt(),
                    taskResponses
            );
        }
    }
}
