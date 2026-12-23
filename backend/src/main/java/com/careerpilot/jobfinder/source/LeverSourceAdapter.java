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
public class LeverSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String BASE = "https://api.lever.co/v0/postings/";
    private final JobFinderProperties properties;
    private final VerifiedEmployerRegistry employerRegistry;

    public LeverSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        this(jobFinderRestClient, objectMapper, properties, null);
    }

    @Autowired
    public LeverSourceAdapter(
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
        return "LEVER";
    }

    @Override
    public String attribution() {
        return "Lever Public Postings";
    }

    @Override
    public boolean isEnabled() {
        return !activeSites().isEmpty();
    }

    private List<String> activeSites() {
        return employerRegistry != null
                ? employerRegistry.resolveTokens(sourceName(), properties.getLeverSites(), properties)
                : (properties.getLeverSites() != null ? properties.getLeverSites() : List.of());
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        List<String> sites = activeSites();
        if (sites.isEmpty()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "No Lever sites configured", List.of());
        }
        long batchDeadlineMs = Math.max(
                properties.getPerBoardTimeoutMs(),
                Math.min(40_000L, properties.getOverallRefreshTimeoutMs() - 8_000L)
        );
        ConcurrentSourceHelper.BatchResult batch = ConcurrentSourceHelper.executeBatch(
                sites,
                properties.getBoardConcurrency(),
                properties.getPerBoardTimeoutMs(),
                batchDeadlineMs,
                this::fetchSingleSite
        );
        boolean anyOk = batch.succeededCount() > 0;
        boolean hasFailures = batch.failedCount() > 0 || batch.timedOutCount() > 0;
        SourceFetchOutcome.FetchStatus status = anyOk
                ? (hasFailures ? SourceFetchOutcome.FetchStatus.PARTIAL : SourceFetchOutcome.FetchStatus.COMPLETE)
                : (batch.timedOutCount() > 0 ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED);
        String msg = anyOk
                ? "Fetched " + batch.listings().size() + " active ATS postings from " + batch.succeededCount() + " complete site(s)"
                : "Could not reach configured Lever sites";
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

    private List<NormalizedListingDraft> fetchSingleSite(String site) {
        try {
            JsonNode postings = getJson(BASE + site + "?mode=json");
            if (!postings.isArray()) {
                throw new IllegalStateException("Unexpected Lever payload (expected array)");
            }
            List<NormalizedListingDraft> results = new ArrayList<>();
            for (JsonNode node : postings) {
                String title = node.path("text").asText("").trim();
                String url = node.path("hostedUrl").asText("").trim();
                String id = node.path("id").asText("").trim();
                if (title.isEmpty() || url.isEmpty()) continue;

                String applyUrl = node.path("applyUrl").asText("").trim();
                if (applyUrl.isEmpty()) applyUrl = url;
                String location = node.path("categories").path("location").asText("");
                String team = node.path("categories").path("team").asText("");
                LocalDateTime postedAt = node.hasNonNull("createdAt")
                        ? JobNormalizerSupport.parseEpochMillisNullable(node.path("createdAt").asLong(0))
                        : null;

                String employerName = employerRegistry != null
                        ? employerRegistry.resolveEmployerName(sourceName(), site, capitalize(site))
                        : capitalize(site);
                results.add(buildNormalizedDraft(
                        site + ":" + id,
                        title,
                        employerName,
                        location,
                        "remote".equalsIgnoreCase(node.path("workplaceType").asText("")) || location.toLowerCase().contains("remote"),
                        null,
                        null,
                        team.isBlank() ? List.of() : List.of(team),
                        node.path("descriptionPlain").asText(node.path("description").asText("")),
                        applyUrl,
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
            JsonNode node = getJson(BASE + parts[0] + "/" + parts[1]);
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
}
