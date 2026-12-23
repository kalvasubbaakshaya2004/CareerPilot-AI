package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Optional Jooble India job aggregator adapter enabled strictly when {@code JOOBLE_API_KEY}
 * is supplied via environment configuration. Never sends requests when unconfigured.
 */
@Component
public class JoobleSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String BASE = "https://jooble.org/api/";
    private final JobFinderProperties properties;

    public JoobleSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "JOOBLE_INDIA";
    }

    @Override
    public String attribution() {
        return "Jooble India (jooble.org)";
    }

    @Override
    public boolean isEnabled() {
        return properties.getJooble() != null && properties.getJooble().isConfigured();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(
                    sourceName(),
                    attribution(),
                    false,
                    true,
                    "Skipped (JOOBLE_API_KEY not configured)",
                    List.of()
            );
        }

        long startNs = System.nanoTime();
        try {
            String queryText = (roleQueries != null && !roleQueries.isEmpty())
                    ? roleQueries.get(0) + " fresher OR trainee"
                    : "fresher software engineer graduate trainee";
            String payload = objectMapper.writeValueAsString(Map.of(
                    "keywords", queryText,
                    "location", "India",
                    "page", "1"
            ));
            String raw = restClient.post()
                    .uri(BASE + properties.getJooble().getApiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);

            JsonNode root = (raw == null || raw.isBlank()) ? objectMapper.createObjectNode() : objectMapper.readTree(raw);
            JsonNode jobs = root.path("jobs");
            List<NormalizedListingDraft> results = new ArrayList<>();
            if (jobs.isArray()) {
                for (JsonNode node : jobs) {
                    String title = node.path("title").asText("").trim();
                    String url = node.path("link").asText("").trim();
                    if (title.isEmpty() || url.isEmpty()) continue;

                    String company = node.path("company").asText("Unknown").trim();
                    String location = node.path("location").asText("India").trim();
                    String salary = node.path("salary").asText("").trim();
                    LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("updated").asText(null));
                    String id = node.path("id").asText(url);

                    results.add(buildNormalizedDraft(
                            id,
                            title,
                            company.isEmpty() ? "Unknown" : company,
                            location.isEmpty() ? "India" : location,
                            location.toLowerCase().contains("remote"),
                            null,
                            salary.isEmpty() ? null : salary,
                            List.of(),
                            node.path("snippet").asText(""),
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
                    "Fetched " + results.size() + " India listings", results, latencyMs, 0, null);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            log.warn("Jooble India fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Jooble India unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage());
        }
    }
}
