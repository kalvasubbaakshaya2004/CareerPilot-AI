package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ArbeitnowSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String ENDPOINT = "https://www.arbeitnow.com/api/job-board-api";
    private final JobFinderProperties properties;

    public ArbeitnowSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "ARBEITNOW";
    }

    @Override
    public String attribution() {
        return "Arbeitnow (arbeitnow.com)";
    }

    @Override
    public boolean isEnabled() {
        return properties.isArbeitnowEnabled();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "Disabled via configuration", List.of());
        }
        long startNs = System.nanoTime();
        int maxPages = Math.max(1, Math.min(5, properties.getArbeitnowMaxPages()));
        Map<String, NormalizedListingDraft> collectedBySlug = new LinkedHashMap<>();
        String nextUrl = ENDPOINT + "?page=1";
        int pagesFetched = 0;

        try {
            for (int page = 1; page <= maxPages && nextUrl != null && !nextUrl.isBlank(); page++) {
                JsonNode root = getJson(nextUrl);
                JsonNode data = root.path("data");
                if (!data.isArray() || data.isEmpty()) {
                    break;
                }
                pagesFetched++;
                for (JsonNode node : data) {
                    String title = node.path("title").asText("").trim();
                    String url = node.path("url").asText("").trim();
                    if (title.isEmpty() || url.isEmpty()) continue;

                    String slug = node.path("slug").asText(url).trim();
                    List<String> tags = new ArrayList<>();
                    if (node.path("tags").isArray()) {
                        node.path("tags").forEach(t -> tags.add(t.asText("")));
                    }
                    LocalDateTime postedAt = node.hasNonNull("created_at")
                            ? JobNormalizerSupport.parseEpochSecondsNullable(node.path("created_at").asLong(0))
                            : null;
                    collectedBySlug.putIfAbsent(slug, buildNormalizedDraft(
                            slug,
                            title,
                            node.path("company_name").asText("Unknown"),
                            node.path("location").asText(""),
                            node.path("remote").asBoolean(false),
                            null,
                            null,
                            tags,
                            node.path("description").asText(""),
                            url,
                            url,
                            postedAt,
                            null,
                            null
                    ));
                }
                String candidateNext = root.path("links").path("next").asText("").trim();
                nextUrl = candidateNext.isEmpty() ? null : candidateNext;
            }
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            return new SourceFetchOutcome(sourceName(), attribution(), true, true,
                    "Fetched " + collectedBySlug.size() + " listings across " + pagesFetched + " page(s)",
                    new ArrayList<>(collectedBySlug.values()), latencyMs, 0, null,
                    SourceFetchOutcome.FetchStatus.COMPLETE, 0, java.util.Set.of(), false);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            boolean timedOut = ConcurrentSourceHelper.looksLikeTimeout(ex);
            if (!collectedBySlug.isEmpty()) {
                return new SourceFetchOutcome(sourceName(), attribution(), true, true,
                        "Fetched " + collectedBySlug.size() + " listings (" + pagesFetched + " page(s); later page failed: " + ex.getMessage() + ")",
                        new ArrayList<>(collectedBySlug.values()), latencyMs, 1, ex.getMessage(),
                        SourceFetchOutcome.FetchStatus.PARTIAL, timedOut ? 1 : 0, java.util.Set.of(), false);
            }
            log.warn("Arbeitnow fetch failed: {}", ex.getMessage());
            return new SourceFetchOutcome(sourceName(), attribution(), true, false,
                    "Arbeitnow unavailable: " + ex.getMessage(), List.of(), latencyMs, 1, ex.getMessage(),
                    timedOut ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED,
                    timedOut ? 1 : 0, java.util.Set.of(), false);
        }
    }
}
