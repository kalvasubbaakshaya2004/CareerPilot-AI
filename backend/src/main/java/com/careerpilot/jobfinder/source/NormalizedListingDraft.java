package com.careerpilot.jobfinder.source;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record NormalizedListingDraft(
        String sourceName,
        String sourceAttribution,
        String sourceJobId,
        String title,
        String company,
        String location,
        String remoteType,
        boolean indiaEligible,
        boolean worldwideRemote,
        String locationRestrictionNote,
        BigDecimal experienceMinYears,
        BigDecimal experienceMaxYears,
        String experienceLevel,
        String roleCategory,
        String educationRequirement,
        String salaryRange,
        List<String> requiredSkills,
        String descriptionSnippet,
        String applyUrl,
        String sourceUrl,
        LocalDateTime postedAt,
        LocalDateTime deadlineAt,
        Boolean sourceReportedActive
) {}
