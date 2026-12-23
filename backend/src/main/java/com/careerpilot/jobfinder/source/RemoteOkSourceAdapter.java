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
public class RemoteOkSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String ENDPOINT = "https://remoteok.com/api";
    private final JobFinderProperties properties;

    public RemoteOkSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "REMOTE_OK";
    }

    @Override
    public String attribution() {
        return "Remote OK (remoteok.com)";
    }

    @Override
    public boolean isEnabled() {
        return properties.isRemoteokEnabled();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "Disabled via configuration", List.of());
        }
        long startNs = System.nanoTime();
        try {
            JsonNode root = getJson(ENDPOINT);
            List<NormalizedListingDraft> results = new ArrayList<>();
            if (root.isArray()) {
                for (JsonNode node : root) {
                    // Index 0 in Remote OK feed is legal/attribution metadata without position/id.
                    String title = node.path("position").asText("").trim();
                    String url = node.path("url").asText("").trim();
                    if (title.isEmpty() || url.isEmpty()) continue;

                    List<String> tags = new ArrayList<>();
                    if (node.path("tags").isArray()) {
                        node.path("tags").forEach(t -> tags.add(t.asText("")));
                    }
                    LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("date").asText(null));
                    if (postedAt == null && node.hasNonNull("epoch")) {
                        postedAt = JobNormalizerSupport.parseEpochSecondsNullable(node.path("epoch").asLong(0));
                    }
                    String applyUrl = node.path("apply_url").asText("").trim();
                    if (applyUrl.isEmpty()) applyUrl = url;

                    String salary = formatSalary(node.path("salary_min").asLong(0), node.path("salary_max").asLong(0));
                    results.add(buildNormalizedDraft(
                            node.path("id").asText(""),
                            title,
                            node.path("company").asText("Unknown"),
                            node.path("location").asText("Remote"),
                            true,
                            null,
                            salary,
                            tags,
                            node.path("description").asText(""),
                            applyUrl,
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
            log.warn("Remote OK fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Remote OK unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage());
        }
    }

    private static String formatSalary(long min, long max) {
        if (min <= 0 && max <= 0) return null;
        if (min > 0 && max > 0) return "$" + min + " - $" + max;
        return "$" + (min > 0 ? min : max);
    }
}
