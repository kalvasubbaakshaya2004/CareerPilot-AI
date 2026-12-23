package com.careerpilot.jobfinder;

import com.careerpilot.common.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class JobFinderDtos {

    private JobFinderDtos() {
    }

    public record ExtractProfileRequest(
            @NotNull(message = "Resume ID is required")
            Long resumeId,
            boolean forceReextract
    ) {}

    public record ProfileUpdateRequest(
            @NotNull(message = "Resume ID is required")
            Long resumeId,
            @Size(max = 2000)
            String educationSummary,
            List<@Size(max = 80) String> skills,
            List<@Size(max = 300) String> internships,
            List<@Size(max = 300) String> projects,
            @DecimalMin("0.0")
            @DecimalMax("40.0")
            BigDecimal experienceYears,
            @Size(max = 60)
            String experienceLevel,
            List<@Size(max = 120) String> inferredRoles,
            List<@Size(max = 60) String> roleCategories,
            Boolean preferIndia,
            Boolean preferRemoteWorldwide,
            Boolean prioritizeFresher
    ) {}

    public record ProfileResponse(
            Long id,
            Long resumeId,
            String resumeTitle,
            String educationSummary,
            Integer graduationYear,
            List<String> skills,
            List<String> internships,
            List<String> projects,
            BigDecimal experienceYears,
            String experienceLevel,
            List<String> inferredRoles,
            List<String> roleCategories,
            boolean preferIndia,
            boolean preferRemoteWorldwide,
            boolean prioritizeFresher,
            LocalDateTime updatedAt
    ) {
        public static ProfileResponse from(JobFinderProfile p, ObjectMapper mapper) {
            return new ProfileResponse(
                    p.getId(),
                    p.getResume().getId(),
                    p.getResume().getTitle(),
                    com.careerpilot.jobfinder.source.JobNormalizerSupport.normalizeEducationSummary(p.getEducationSummary()),
                    com.careerpilot.jobfinder.source.JobNormalizerSupport.extractGraduationYear(p.getEducationSummary()),
                    JsonUtils.fromJsonList(mapper, p.getSkillsJson()),
                    JsonUtils.fromJsonList(mapper, p.getInternshipsJson()),
                    JsonUtils.fromJsonList(mapper, p.getProjectsJson()),
                    p.getExperienceYears(),
                    p.getExperienceLevel(),
                    JsonUtils.fromJsonList(mapper, p.getInferredRolesJson()),
                    JsonUtils.fromJsonList(mapper, p.getRoleCategoriesJson()),
                    p.isPreferIndia(),
                    p.isPreferRemoteWorldwide(),
                    p.isPrioritizeFresher(),
                    p.getUpdatedAt()
            );
        }
    }

    public record SearchRequest(
            @NotNull(message = "Resume ID is required")
            Long resumeId,
            boolean refresh,
            String locationScope,
            String experienceFilter,
            BigDecimal maxExperienceYears,
            boolean verifiedFresherOnly,
            String roleQuery,
            String companyQuery,
            String roleCategory,
            String freshnessFilter,
            boolean stillAcceptingOnly,
            boolean includeRestricted,
            String view,
            String search,
            String sortBy
    ) {}

    public record MatchBreakdownItem(
            String criterion,
            int score,
            int maxScore,
            String detail
    ) {}

    public record JobRecommendationItem(
            Long listingId,
            String sourceName,
            String sourceAttribution,
            String title,
            String company,
            String location,
            String remoteType,
            boolean indiaEligible,
            boolean worldwideRemote,
            String locationRestrictionNote,
            String experienceLevel,
            BigDecimal experienceMinYears,
            BigDecimal experienceMaxYears,
            String experienceEligibilityLabel,
            boolean verifiedFresherEligible,
            String roleCategory,
            String educationRequirement,
            String salaryRange,
            String descriptionSnippet,
            String applyUrl,
            String sourceUrl,
            LocalDateTime postedAt,
            Long daysSincePosted,
            String postedLabel,
            LocalDateTime deadlineAt,
            AvailabilityStatus availabilityStatus,
            String availabilityLabel,
            LocalDateTime fetchedAt,
            LocalDateTime lastVerifiedAt,
            int matchScore,
            boolean eligible,
            String eligibilityLabel,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> matchReasons,
            List<String> missingRequirements,
            List<MatchBreakdownItem> breakdown,
            UserActionStatus userAction,
            Long trackerJobId
    ) {}

    public record SourceStatusItem(
            String sourceName,
            String attribution,
            boolean enabled,
            boolean succeeded,
            String message,
            int fetchedCount,
            int indiaEligibleCount,
            int fresherEntryCount,
            int duplicateCount,
            long latencyMs,
            String failureDiagnostic,
            String fetchStatus,
            int timedOutSubSources
    ) {
        public SourceStatusItem(
                String sourceName,
                String attribution,
                boolean enabled,
                boolean succeeded,
                String message,
                int fetchedCount) {
            this(sourceName, attribution, enabled, succeeded, message, fetchedCount, 0, 0, 0, 0L, null,
                    !enabled ? "SKIPPED" : (succeeded ? "COMPLETE" : "FAILED"), 0);
        }

        public SourceStatusItem(
                String sourceName,
                String attribution,
                boolean enabled,
                boolean succeeded,
                String message,
                int fetchedCount,
                int indiaEligibleCount,
                int fresherEntryCount,
                int duplicateCount,
                long latencyMs,
                String failureDiagnostic) {
            this(sourceName, attribution, enabled, succeeded, message, fetchedCount,
                    indiaEligibleCount, fresherEntryCount, duplicateCount, latencyMs, failureDiagnostic,
                    !enabled ? "SKIPPED" : (succeeded ? "COMPLETE" : "FAILED"), 0);
        }
    }

    public record SearchCounts(
            int recommended,
            int saved,
            int dismissed,
            int expired
    ) {}

    public record SearchDiagnostics(
            int totalCachedListings,
            int eligibleBeforeViewCount,
            int returnedCount,
            int indiaEligibleTotal,
            int fresherEntryTotal,
            int duplicateCollapsedDuringRefresh,
            java.util.Map<String, Integer> rejectedByReason
    ) {}

    public record SearchResponse(
            ProfileResponse profile,
            List<JobRecommendationItem> listings,
            List<SourceStatusItem> sourceStatuses,
            SearchCounts counts,
            LocalDateTime lastRefreshedAt,
            SearchDiagnostics diagnostics
    ) {
        public SearchResponse(
                ProfileResponse profile,
                List<JobRecommendationItem> listings,
                List<SourceStatusItem> sourceStatuses,
                SearchCounts counts,
                LocalDateTime lastRefreshedAt) {
            this(profile, listings, sourceStatuses, counts, lastRefreshedAt, null);
        }
    }

    public record TrackResponse(
            Long listingId,
            Long trackerJobId,
            String message
    ) {}
}
