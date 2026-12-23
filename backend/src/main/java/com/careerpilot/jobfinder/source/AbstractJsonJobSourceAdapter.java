package com.careerpilot.jobfinder.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.List;

public abstract class AbstractJsonJobSourceAdapter implements JobSourceAdapter {

    protected final Logger log = LoggerFactory.getLogger(getClass());
    protected final RestClient restClient;
    protected final ObjectMapper objectMapper;

    protected AbstractJsonJobSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper) {
        this.restClient = jobFinderRestClient;
        this.objectMapper = objectMapper;
    }

    protected JsonNode getJson(String uri) throws Exception {
        String raw = restClient.get()
                .uri(uri)
                .retrieve()
                .body(String.class);
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        return objectMapper.readTree(raw);
    }

    protected NormalizedListingDraft buildNormalizedDraft(
            String sourceJobId,
            String title,
            String company,
            String location,
            Boolean remoteHint,
            String explicitLevel,
            String salaryRange,
            List<String> tags,
            String rawDescription,
            String applyUrl,
            String sourceUrl,
            LocalDateTime postedAt,
            LocalDateTime deadlineAt,
            Boolean sourceReportedActive) {
        String cleanDesc = JobNormalizerSupport.stripHtml(rawDescription);
        JobNormalizerSupport.LocationClassification locInfo =
                JobNormalizerSupport.classifyLocation(location, cleanDesc, remoteHint);
        JobNormalizerSupport.ExperienceClassification expInfo =
                JobNormalizerSupport.classifyExperience(title, cleanDesc, explicitLevel);
        String roleCategory = JobNormalizerSupport.classifyRoleCategory(title, tags, cleanDesc);
        List<String> skills = JobNormalizerSupport.extractSkills(title, tags, cleanDesc);
        String eduReq = JobNormalizerSupport.extractEducationRequirement(cleanDesc);

        Boolean activeSignal = sourceReportedActive;
        if (JobNormalizerSupport.containsClosedSignals(title, cleanDesc)) {
            activeSignal = Boolean.FALSE;
        }

        return new NormalizedListingDraft(
                sourceName(),
                attribution(),
                sourceJobId,
                JobNormalizerSupport.truncate(title != null ? title.trim() : "Untitled Role", 215),
                JobNormalizerSupport.truncate(company != null ? company.trim() : "Unknown Company", 175),
                JobNormalizerSupport.truncate(location != null ? location.trim() : "", 215),
                locInfo.remoteType(),
                locInfo.indiaEligible(),
                locInfo.worldwideRemote(),
                locInfo.restrictionNote(),
                expInfo.minYears(),
                expInfo.maxYears(),
                expInfo.level(),
                roleCategory,
                eduReq,
                salaryRange != null && !salaryRange.isBlank() ? JobNormalizerSupport.truncate(salaryRange.trim(), 155) : null,
                skills,
                JobNormalizerSupport.truncate(cleanDesc, 600),
                applyUrl,
                sourceUrl != null && !sourceUrl.isBlank() ? sourceUrl : applyUrl,
                postedAt,
                deadlineAt,
                activeSignal
        );
    }
}
