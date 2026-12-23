package com.careerpilot.jobfinder.source;

import com.careerpilot.jobfinder.JobFinderProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class GreenhouseSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String BASE = "https://boards-api.greenhouse.io/v1/boards/";
    private final JobFinderProperties properties;
    private final VerifiedEmployerRegistry employerRegistry;

    public GreenhouseSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        this(jobFinderRestClient, objectMapper, properties, null);
    }

    @Autowired
    public GreenhouseSourceAdapter(
            RestClient jobFinderRestClient,
            ObjectMapper objectMapper,
            JobFinderProperties properties,
            VerifiedEmployerRegistry employerRegistry) {
        super(jobFinderRestClient, objectMapper);
        this.properties = properties;
        this.employerRegistry = employerRegistry;
    }

    @Override
    public String sourceName() {
        return "GREENHOUSE";
    }

    @Override
    public String attribution() {
        return "Greenhouse Public Job Boards";
    }

    @Override
    public boolean isEnabled() {
        return !activeBoards().isEmpty();
    }

    private List<String> activeBoards() {
        return employerRegistry != null
                ? employerRegistry.resolveTokens(sourceName(), properties.getGreenhouseBoards(), properties)
                : (properties.getGreenhouseBoards() != null ? properties.getGreenhouseBoards() : List.of());
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        List<String> boards = activeBoards();
        if (boards.isEmpty()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "No Greenhouse board tokens configured", List.of());
        }
        long batchDeadlineMs = Math.max(
                properties.getPerBoardTimeoutMs(),
                Math.min(40_000L, properties.getOverallRefreshTimeoutMs() - 8_000L)
        );
        ConcurrentSourceHelper.BatchResult batch = ConcurrentSourceHelper.executeBatch(
                boards,
                properties.getBoardConcurrency(),
                properties.getPerBoardTimeoutMs(),
                batchDeadlineMs,
                this::fetchSingleBoard
        );
        boolean anyOk = batch.succeededCount() > 0;
        boolean hasFailures = batch.failedCount() > 0 || batch.timedOutCount() > 0;
        SourceFetchOutcome.FetchStatus status = anyOk
                ? (hasFailures ? SourceFetchOutcome.FetchStatus.PARTIAL : SourceFetchOutcome.FetchStatus.COMPLETE)
                : (batch.timedOutCount() > 0 ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED);
        String msg = anyOk
                ? "Fetched " + batch.listings().size() + " active ATS postings from " + batch.succeededCount() + " complete board(s)"
                : "Could not reach configured Greenhouse boards";
        if (anyOk && hasFailures) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed; cached listings preserved)";
        } else if (!anyOk && batch.timedOutCount() > 0) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed)";
        }
        java.util.Set<String> completeKeys = batch.succeededKeys().stream()
                .map(k -> k.trim().toLowerCase(java.util.Locale.ROOT))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new SourceFetchOutcome(
                sourceName(),
                attribution(),
                true,
                anyOk,
                msg,
                batch.listings(),
                batch.latencyMs(),
                batch.failedCount(),
                batch.diagnosticSummary(),
                status,
                batch.timedOutCount(),
                completeKeys,
                true
        );
    }

    private List<NormalizedListingDraft> fetchSingleBoard(String board) {
        try {
            String suffix = properties.isGreenhouseIncludeContent() ? "/jobs?content=true" : "/jobs";
            JsonNode root = getJson(BASE + board + suffix);
            JsonNode jobs = root.path("jobs");
            if (!jobs.isArray()) {
                throw new IllegalStateException("Unexpected Greenhouse payload (missing jobs array)");
            }
            List<NormalizedListingDraft> results = new ArrayList<>();
            for (JsonNode node : jobs) {
                String title = node.path("title").asText("").trim();
                String url = node.path("absolute_url").asText("").trim();
                String id = node.path("id").asText("").trim();
                if (title.isEmpty() || url.isEmpty()) continue;

                String location = buildCombinedLocation(node);
                LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("updated_at").asText(null));
                List<String> tags = new ArrayList<>();
                JsonNode depts = node.path("departments");
                if (depts.isArray()) {
                    for (JsonNode d : depts) {
                        String name = d.path("name").asText("").trim();
                        if (!name.isEmpty()) tags.add(name);
                    }
                }
                String employerName = employerRegistry != null
                        ? employerRegistry.resolveEmployerName(sourceName(), board, capitalize(board))
                        : capitalize(board);
                results.add(buildNormalizedDraft(
                        board + ":" + id,
                        title,
                        employerName,
                        location,
                        location.toLowerCase().contains("remote"),
                        null,
                        null,
                        tags,
                        node.path("content").asText(""),
                        url,
                        url,
                        postedAt,
                        null,
                        Boolean.TRUE
                ));
            }
            return results;
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(ex.getMessage(), ex);
        }
    }

    @Override
    public Boolean recheckListingAvailability(String sourceJobId) {
        if (sourceJobId == null || !sourceJobId.contains(":")) return null;
        String[] parts = sourceJobId.split(":", 2);
        try {
            JsonNode node = getJson(BASE + parts[0] + "/jobs/" + parts[1]);
            return node.hasNonNull("id") ? Boolean.TRUE : Boolean.FALSE;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone ex) {
            return Boolean.FALSE;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String buildCombinedLocation(JsonNode node) {
        java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<>();
        String primary = node.path("location").path("name").asText("").trim();
        if (!primary.isEmpty()) {
            parts.add(primary);
        }
        JsonNode offices = node.path("offices");
        if (offices.isArray()) {
            for (JsonNode office : offices) {
                String officeName = office.path("name").asText("").trim();
                String officeLoc = office.path("location").asText("").trim();
                if (!officeName.isEmpty()) {
                    parts.add(officeName);
                }
                if (!officeLoc.isEmpty()) {
                    parts.add(officeLoc);
                }
            }
        }
        return String.join("; ", parts);
    }
}
