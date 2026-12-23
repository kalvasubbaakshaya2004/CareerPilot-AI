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
import java.util.Locale;
import java.util.Map;

/**
 * Integrates the public no-auth Himalayas API ({@code himalayas.app/jobs/api/search})
 * querying India-eligible and worldwide entry-level postings while preserving
 * Himalayas attribution, exact {@code applicationLink}, {@code pubDate}, and {@code expiryDate}.
 */
@Component
public class HimalayasSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String SEARCH_BASE = "https://himalayas.app/jobs/api/search";
    private final JobFinderProperties properties;

    public HimalayasSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "HIMALAYAS";
    }

    @Override
    public String attribution() {
        return "Himalayas (himalayas.app)";
    }

    @Override
    public boolean isEnabled() {
        return properties.isHimalayasEnabled();
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        if (!isEnabled()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "Disabled via configuration", List.of());
        }

        int limit = Math.max(10, Math.min(50, properties.getHimalayasLimitPerQuery()));
        List<String> queryUrls = List.of(
                SEARCH_BASE + "?country=IN&seniority=Entry-level&limit=" + limit,
                SEARCH_BASE + "?country=IN&limit=" + limit,
                SEARCH_BASE + "?worldwide=true&seniority=Entry-level&limit=" + limit
        );

        ConcurrentSourceHelper.BatchResult batch = ConcurrentSourceHelper.executeBatch(
                queryUrls,
                Math.min(3, Math.max(1, properties.getBoardConcurrency())),
                properties.getPerBoardTimeoutMs(),
                this::fetchFeedUrl
        );

        Map<String, NormalizedListingDraft> deduplicatedByKey = new LinkedHashMap<>();
        for (NormalizedListingDraft draft : batch.listings()) {
            String key = (draft.sourceJobId() != null && !draft.sourceJobId().isBlank())
                    ? draft.sourceJobId()
                    : draft.applyUrl();
            deduplicatedByKey.putIfAbsent(key, draft);
        }

        boolean anyOk = batch.succeededCount() > 0;
        boolean hasFailures = batch.failedCount() > 0 || batch.timedOutCount() > 0;
        SourceFetchOutcome.FetchStatus status = anyOk
                ? (hasFailures ? SourceFetchOutcome.FetchStatus.PARTIAL : SourceFetchOutcome.FetchStatus.COMPLETE)
                : (batch.timedOutCount() > 0 ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED);
        List<NormalizedListingDraft> results = new ArrayList<>(deduplicatedByKey.values());
        String msg = anyOk
                ? "Fetched " + results.size() + " remote/India listings across " + batch.succeededCount() + " Himalayas feed(s)"
                : "Could not reach Himalayas public job feed";
        if (anyOk && hasFailures) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed; cached listings preserved)";
        }
        // Himalayas queries are capped search slices, never complete authoritative board snapshots
        return new SourceFetchOutcome(
                sourceName(),
                attribution(),
                true,
                anyOk,
                msg,
                results,
                batch.latencyMs(),
                batch.failedCount(),
                batch.diagnosticSummary(),
                status,
                batch.timedOutCount(),
                java.util.Set.of(),
                true
        );
    }

    private List<NormalizedListingDraft> fetchFeedUrl(String url) {
        try {
            JsonNode root = getJson(url);
            JsonNode jobs = root.path("jobs");
            if (!jobs.isArray()) {
                throw new IllegalStateException("Unexpected Himalayas payload (missing jobs array)");
            }
            boolean requestedIndia = url.contains("country=IN");
            boolean requestedWorldwide = url.contains("worldwide=true");

            List<NormalizedListingDraft> results = new ArrayList<>();
            for (JsonNode node : jobs) {
                String title = node.path("title").asText("").trim();
                String applyUrl = node.path("applicationLink").asText("").trim();
                String guid = node.path("guid").asText("").trim();
                if (title.isEmpty() || applyUrl.isEmpty() || isSpamOrAdultTitle(title)) {
                    continue;
                }

                String company = node.path("companyName").asText("Unknown").trim();
                List<String> locations = readTextList(node.path("locationRestrictions"));
                String locationStr;
                boolean remoteHint = true;
                if (!locations.isEmpty()) {
                    locationStr = String.join(", ", locations);
                } else if (requestedIndia && !requestedWorldwide) {
                    locationStr = "Remote (India / Unrestricted)";
                } else {
                    locationStr = "Remote Worldwide";
                }

                List<String> seniorityList = readTextList(node.path("seniority"));
                String explicitLevel = deriveExplicitLevel(seniorityList);

                List<String> tags = new ArrayList<>();
                tags.addAll(readTextList(node.path("categories")));
                tags.addAll(readTextList(node.path("parentCategories")));

                String salary = formatSalary(
                        node.path("minSalary").asLong(0),
                        node.path("maxSalary").asLong(0),
                        node.path("currency").asText(""),
                        node.path("salaryPeriod").asText("")
                );

                String rawDesc = node.path("description").asText("").trim();
                if (rawDesc.isEmpty()) {
                    rawDesc = node.path("excerpt").asText("");
                }

                LocalDateTime postedAt = node.hasNonNull("pubDate")
                        ? JobNormalizerSupport.parseEpochSecondsNullable(node.path("pubDate").asLong(0))
                        : null;
                LocalDateTime deadlineAt = node.hasNonNull("expiryDate")
                        ? JobNormalizerSupport.parseEpochSecondsNullable(node.path("expiryDate").asLong(0))
                        : null;

                String sourceUrl = guid.startsWith("http") ? guid : "https://himalayas.app/jobs";
                String sourceId = !guid.isEmpty() ? guid : applyUrl;

                results.add(buildNormalizedDraft(
                        sourceId,
                        title,
                        company,
                        locationStr,
                        remoteHint,
                        explicitLevel,
                        salary,
                        tags,
                        rawDesc,
                        applyUrl,
                        sourceUrl,
                        postedAt,
                        deadlineAt,
                        null
                ));
            }
            return results;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    private static String deriveExplicitLevel(List<String> seniority) {
        if (seniority == null || seniority.isEmpty()) {
            return null;
        }
        boolean hasEntry = false;
        boolean hasHigher = false;
        for (String s : seniority) {
            String lower = s.toLowerCase(Locale.ROOT);
            if (lower.contains("entry") || lower.contains("intern") || lower.contains("junior")) {
                hasEntry = true;
            }
            if (lower.contains("senior") || lower.contains("manager") || lower.contains("director") || lower.contains("executive")) {
                hasHigher = true;
            }
        }
        // Only treat Entry-level tag as explicit fresher signal when listing isn't overloaded with Senior/Manager tiers
        if (hasEntry && !hasHigher) {
            boolean hasMid = seniority.stream().anyMatch(s -> s.toLowerCase(Locale.ROOT).contains("mid"));
            return hasMid ? null : "Entry Level";
        }
        return null;
    }

    private static boolean isSpamOrAdultTitle(String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.contains("(18+)") || lower.contains("18+") || lower.contains("fan chat") || lower.contains("onlyfans");
    }

    private static List<String> readTextList(JsonNode arrayNode) {
        List<String> out = new ArrayList<>();
        if (arrayNode != null && arrayNode.isArray()) {
            for (JsonNode item : arrayNode) {
                String text = item.asText("").trim();
                if (!text.isEmpty()) {
                    out.add(text);
                }
            }
        }
        return out;
    }

    private static String formatSalary(long min, long max, String currency, String period) {
        if (min <= 0 && max <= 0) {
            return null;
        }
        String curr = (currency == null || currency.isBlank()) ? "USD" : currency.trim();
        String base = (min > 0 && max > 0)
                ? curr + " " + min + " - " + max
                : curr + " " + (min > 0 ? min : max);
        if (period != null && !period.isBlank()) {
            return base + " / " + period.trim().toLowerCase(Locale.ROOT);
        }
        return base;
    }
}
