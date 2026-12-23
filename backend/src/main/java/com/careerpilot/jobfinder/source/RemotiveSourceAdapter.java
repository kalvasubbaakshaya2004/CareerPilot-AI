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
public class RemotiveSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String ENDPOINT = "https://remotive.com/api/remote-jobs?limit=60";
    private final JobFinderProperties properties;

    public RemotiveSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "REMOTIVE";
    }

    @Override
    public String attribution() {
        return "Remotive (remotive.com)";
    }

    @Override
    public boolean isEnabled() {
        return properties.isRemotiveEnabled();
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
                    String title = node.path("title").asText("").trim();
                    if (url.isEmpty() || title.isEmpty()) continue;

                    List<String> tags = new ArrayList<>();
                    if (node.path("tags").isArray()) {
                        node.path("tags").forEach(t -> tags.add(t.asText("")));
                    }
                    LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("publication_date").asText(null));
                    results.add(buildNormalizedDraft(
                            node.path("id").asText(""),
                            title,
                            node.path("company_name").asText("Unknown"),
                            node.path("candidate_required_location").asText(""),
                            true,
                            null,
                            node.path("salary").asText(null),
                            tags,
                            node.path("description").asText(""),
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
                    "Fetched " + results.size() + " remote listings", results, latencyMs, 0, null);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            log.warn("Remotive fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Remotive unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage());
        }
    }
}
