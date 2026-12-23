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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class AshbySourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String BASE = "https://api.ashbyhq.com/posting-api/job-board/";
    private final JobFinderProperties properties;
    private final VerifiedEmployerRegistry employerRegistry;

    public AshbySourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        this(jobFinderRestClient, objectMapper, properties, null);
    }

    @Autowired
    public AshbySourceAdapter(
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
        return "ASHBY";
    }

    @Override
    public String attribution() {
        return "Ashby Public Job Boards";
    }

    @Override
    public boolean isEnabled() {
        return !activeBoards().isEmpty();
    }

    private List<String> activeBoards() {
        return employerRegistry != null
                ? employerRegistry.resolveTokens(sourceName(), properties.getAshbyBoards(), properties)
                : (properties.getAshbyBoards() != null ? properties.getAshbyBoards() : List.of());
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        List<String> boards = activeBoards();
        if (boards.isEmpty()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "No Ashby board tokens configured", List.of());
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
                ? "Fetched " + batch.listings().size() + " active ATS postings from " + batch.succeededCount() + " complete Ashby board(s)"
                : "Could not reach configured Ashby boards";
        if (anyOk && hasFailures) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed; cached listings preserved)";
        } else if (!anyOk && batch.timedOutCount() > 0) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed)";
        }
        Set<String> completeKeys = batch.succeededKeys().stream()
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
            JsonNode root = getJson(BASE + board + "?includeCompensation=true");
            JsonNode jobs = root.path("jobs");
            if (!jobs.isArray()) {
                throw new IllegalStateException("Unexpected Ashby payload (missing jobs array)");
            }
            List<NormalizedListingDraft> results = new ArrayList<>();
            for (JsonNode node : jobs) {
                String title = node.path("title").asText("").trim();
                String jobUrl = node.path("jobUrl").asText("").trim();
                String applyUrl = node.path("applyUrl").asText("").trim();
                if (applyUrl.isEmpty()) applyUrl = jobUrl;
                String id = node.path("id").asText("").trim();
                if (title.isEmpty() || applyUrl.isEmpty()) continue;

                String combinedLocation = buildCombinedLocation(node);
                boolean isRemote = node.path("isRemote").asBoolean(false)
                        || combinedLocation.toLowerCase().contains("remote");
                LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("publishedAt").asText(null));
                String rawDesc = node.path("descriptionPlain").asText("").trim();
                if (rawDesc.isEmpty()) {
                    rawDesc = node.path("descriptionHtml").asText("");
                }
                String salary = node.path("compensation").path("compensationTierSummary").asText(null);
                List<String> tags = new ArrayList<>();
                String team = node.path("team").asText("").trim();
                String dept = node.path("department").asText("").trim();
                if (!team.isEmpty()) tags.add(team);
                if (!dept.isEmpty()) tags.add(dept);

                String employerName = employerRegistry != null
                        ? employerRegistry.resolveEmployerName(sourceName(), board, capitalize(board))
                        : capitalize(board);
                results.add(buildNormalizedDraft(
                        board + ":" + id,
                        title,
                        employerName,
                        combinedLocation,
                        isRemote,
                        null,
                        salary,
                        tags,
                        rawDesc,
                        applyUrl,
                        jobUrl.isEmpty() ? applyUrl : jobUrl,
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
            JsonNode root = getJson(BASE + parts[0]);
            JsonNode jobs = root.path("jobs");
            if (!jobs.isArray()) return null;
            for (JsonNode job : jobs) {
                if (parts[1].equals(job.path("id").asText(""))) {
                    return Boolean.TRUE;
                }
            }
            return Boolean.FALSE;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone ex) {
            return Boolean.FALSE;
        } catch (Exception ex) {
            return null;
        }
    }

    static String buildCombinedLocation(JsonNode node) {
        Set<String> parts = new LinkedHashSet<>();
        String primary = node.path("location").asText("").trim();
        if (!primary.isEmpty()) {
            parts.add(primary);
        }
        JsonNode secondary = node.path("secondaryLocations");
        if (secondary.isArray()) {
            for (JsonNode sec : secondary) {
                String loc = sec.path("location").asText("").trim();
                if (!loc.isEmpty()) {
                    parts.add(loc);
                }
            }
        }
        return String.join("; ", parts);
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
