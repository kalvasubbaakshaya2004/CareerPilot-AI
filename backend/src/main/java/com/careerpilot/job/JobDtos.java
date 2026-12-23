package com.careerpilot.job;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

public final class JobDtos {

    private JobDtos() {
    }

    public record JobRequest(
            @NotBlank(message = "Company name is required")
            @Size(max = 150, message = "Company name must be at most 150 characters")
            String company,

            @NotBlank(message = "Role title is required")
            @Size(max = 180, message = "Role title must be at most 180 characters")
            String roleTitle,

            @Size(max = 500, message = "Job URL must be at most 500 characters")
            String jobUrl,

            @Size(max = 150, message = "Location must be at most 150 characters")
            String location,

            WorkMode workMode,

            @Size(max = 100, message = "Salary range must be at most 100 characters")
            String salaryRange,

            JobStatus status,
            Priority priority,
            LocalDate appliedDate,
            LocalDate deadlineDate,
            String jobDescription,
            String notes
    ) {}

    public record StatusUpdateRequest(
            @NotNull(message = "Status is required")
            JobStatus status
    ) {}

    public record JobResponse(
            Long id,
            String company,
            String roleTitle,
            String jobUrl,
            String location,
            WorkMode workMode,
            String salaryRange,
            JobStatus status,
            Priority priority,
            LocalDate appliedDate,
            LocalDate deadlineDate,
            String jobDescription,
            String notes,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static JobResponse from(JobApplication entity) {
            return new JobResponse(
                    entity.getId(),
                    entity.getCompany(),
                    entity.getRoleTitle(),
                    entity.getJobUrl(),
                    entity.getLocation(),
                    entity.getWorkMode(),
                    entity.getSalaryRange(),
                    entity.getStatus(),
                    entity.getPriority(),
                    entity.getAppliedDate(),
                    entity.getDeadlineDate(),
                    entity.getJobDescription(),
                    entity.getNotes(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }

    public record JobStatsResponse(
            long total,
            Map<String, Long> byStatus,
            long activeApplications,
            long interviews,
            long offers
    ) {}
}

