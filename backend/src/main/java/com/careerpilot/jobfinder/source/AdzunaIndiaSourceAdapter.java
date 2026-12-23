package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class AdzunaIndiaSourceAdapter extends AbstractJsonJobSourceAdapter {

    private final JobFinderProperties properties;

    public AdzunaIndiaSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "ADZUNA_INDIA";
    }

    @Override
    public String attribution() {
        return "Adzuna India (adzuna.in)";
    }

    @Override
    public boolean isEnabled() {
        return properties.getAdzuna() != null && properties.getAdzuna().isConfigured();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(
                    sourceName(),
                    attribution(),
                    false,
                    true,
                    "Skipped (ADZUNA_APP_ID / ADZUNA_APP_KEY not configured)",
                    List.of()
            );
        }
        long startNs = System.nanoTime();
        try {
            String queryText = (roleQueries != null && !roleQueries.isEmpty())
                    ? roleQueries.get(0) + " fresher OR junior"
                    : "fresher software engineer";
            String encodedWhat = URLEncoder.encode(queryText, StandardCharsets.UTF_8);
            String uri = String.format(
                    "https://api.adzuna.com/v1/api/jobs/in/search/1?app_id=%s&app_key=%s&results_per_page=30&what=%s&content-type=application/json",
                    URLEncoder.encode(properties.getAdzuna().getAppId().trim(), StandardCharsets.UTF_8),
                    URLEncoder.encode(properties.getAdzuna().getAppKey().trim(), StandardCharsets.UTF_8),
                    encodedWhat
            );

            JsonNode root = getJson(uri);
            JsonNode items = root.path("results");
            List<NormalizedListingDraft> results = new ArrayList<>();
            if (items.isArray()) {
                for (JsonNode node : items) {
                    String title = node.path("title").asText("").trim();
                    String url = node.path("redirect_url").asText("").trim();
                    if (title.isEmpty() || url.isEmpty()) continue;

                    String company = node.path("company").path("display_name").asText("Unknown");
                    String location = node.path("location").path("display_name").asText("India");
                    String salary = formatInr(node.path("salary_min").asDouble(0), node.path("salary_max").asDouble(0));
                    LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("created").asText(null));

                    results.add(buildNormalizedDraft(
                            node.path("id").asText(""),
                            title,
                            company,
                            location,
                            location.toLowerCase().contains("remote"),
                            null,
                            salary,
                            List.of(),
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
                    "Fetched " + results.size() + " India listings", results, latencyMs, 0, null);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            log.warn("Adzuna India fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Adzuna India unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage());
        }
    }

    private static String formatInr(double min, double max) {
        if (min <= 0 && max <= 0) return null;
        if (min > 0 && max > 0) return String.format("INR %.0f - %.0f", min, max);
        return String.format("INR %.0f", min > 0 ? min : max);
    }
}
