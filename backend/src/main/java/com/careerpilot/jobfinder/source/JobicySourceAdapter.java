package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class JobicySourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String ENDPOINT = "https://jobicy.com/api/v2/remote-jobs?count=50";
    private final JobFinderProperties properties;

    public JobicySourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "JOBICY";
    }

    @Override
    public String attribution() {
        return "Jobicy (jobicy.com)";
    }

    @Override
    public boolean isEnabled() {
        return properties.isJobicyEnabled();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "Disabled via configuration", List.of());
        }
        long startNs = System.nanoTime();
        try {
            JsonNode root = getJson(ENDPOINT);
            JsonNode jobs = root.path("jobs");
            List<NormalizedListingDraft> results = new ArrayList<>();
            if (jobs.isArray()) {
                for (JsonNode node : jobs) {
                    String url = node.path("url").asText("").trim();
                    String title = node.path("jobTitle").asText("").trim();
                    if (url.isEmpty() || title.isEmpty()) continue;

                    List<String> tags = new ArrayList<>();
                    if (node.path("jobIndustry").isArray()) {
                        node.path("jobIndustry").forEach(t -> tags.add(t.asText("")));
                    }
                    String salary = formatSalary(node.path("annualSalaryMin").asText(""), node.path("annualSalaryMax").asText(""), node.path("salaryCurrency").asText(""));
                    LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("pubDate").asText(null));
                    results.add(buildNormalizedDraft(
                            node.path("id").asText(""),
                            title,
                            node.path("companyName").asText("Unknown"),
                            node.path("jobGeo").asText(""),
                            true,
                            node.path("jobLevel").asText(null),
                            salary,
                            tags,
                            node.path("jobDescription").asText(node.path("jobExcerpt").asText("")),
                            url,
                            url,
                            postedAt,
                            null,
                            null
                    ));
                }
            }
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            return new SourceFetchOutcome(sourceName(), attribution(), true, true,
                    "Fetched " + results.size() + " listings", results, latencyMs, 0, null);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            log.warn("Jobicy fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Jobicy unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage());
        }
    }

    private static String formatSalary(String min, String max, String currency) {
        if ((min == null || min.isBlank() || "0".equals(min)) && (max == null || max.isBlank() || "0".equals(max))) {
            return null;
        }
        String prefix = currency == null || currency.isBlank() ? "" : currency + " ";
        if (!min.isBlank() && !max.isBlank()) return prefix + min + " - " + max;
        return prefix + (min.isBlank() ? max : min);
    }
}
