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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class SmartRecruitersSourceAdapter extends AbstractJsonJobSourceAdapter {

    private static final String BASE = "https://api.smartrecruiters.com/v1/companies/";
    private static final int PAGE_LIMIT = 100;
    private final JobFinderProperties properties;
    private final VerifiedEmployerRegistry employerRegistry;

    public SmartRecruitersSourceAdapter(RestClient jobFinderRestClient, ObjectMapper objectMapper, JobFinderProperties properties) {
        this(jobFinderRestClient, objectMapper, properties, null);
    }

    @Autowired
    public SmartRecruitersSourceAdapter(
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
        return "SMARTRECRUITERS";
    }

    @Override
    public String attribution() {
        return "SmartRecruiters Public Postings";
    }

    @Override
    public boolean isEnabled() {
        return !activeCompanies().isEmpty();
    }

    private List<String> activeCompanies() {
        return employerRegistry != null
                ? employerRegistry.resolveTokens(sourceName(), properties.getSmartrecruitersCompanies(), properties)
                : (properties.getSmartrecruitersCompanies() != null ? properties.getSmartrecruitersCompanies() : List.of());
    }

    @Override
    public SourceFetchOutcome fetchListings(List<String> roleQueries) {
        List<String> companies = activeCompanies();
        if (companies.isEmpty()) {
            return new SourceFetchOutcome(sourceName(), attribution(), false, true, "No SmartRecruiters company IDs configured", List.of());
        }

        java.util.Set<String> partialCompanies = java.util.concurrent.ConcurrentHashMap.newKeySet();
        long batchDeadlineMs = Math.max(
                properties.getPerBoardTimeoutMs(),
                Math.min(40_000L, properties.getOverallRefreshTimeoutMs() - 8_000L)
        );
        ConcurrentSourceHelper.BatchResult batch = ConcurrentSourceHelper.executeBatch(
                companies,
                properties.getBoardConcurrency(),
                properties.getPerBoardTimeoutMs(),
                batchDeadlineMs,
                companyId -> fetchSingleCompany(companyId, partialCompanies)
        );

        java.util.Set<String> completeKeys = batch.succeededKeys().stream()
                .map(k -> k.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(k -> !partialCompanies.contains(k))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        int partialCount = (int) batch.succeededKeys().stream()
                .map(k -> k.trim().toLowerCase(java.util.Locale.ROOT))
                .filter(partialCompanies::contains)
                .count();

        boolean anyOk = batch.succeededCount() > 0;
        boolean hasIncomplete = batch.failedCount() > 0 || batch.timedOutCount() > 0 || partialCount > 0;
        SourceFetchOutcome.FetchStatus status = anyOk
                ? (hasIncomplete ? SourceFetchOutcome.FetchStatus.PARTIAL : SourceFetchOutcome.FetchStatus.COMPLETE)
                : (batch.timedOutCount() > 0 ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED);
        String msg = anyOk
                ? "Fetched " + batch.listings().size() + " active postings across " + batch.succeededCount() + " SmartRecruiters board(s)"
                : "Could not reach configured SmartRecruiters company boards";
        if (anyOk && hasIncomplete) {
            msg += " (" + partialCount + " partial, " + batch.timedOutCount() + " timed out, "
                    + batch.failedCount() + " failed; cached listings preserved)";
        } else if (!anyOk && batch.timedOutCount() > 0) {
            msg += " (" + batch.timedOutCount() + " timed out, " + batch.failedCount() + " failed)";
        }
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

    private List<NormalizedListingDraft> fetchSingleCompany(String companyId, java.util.Set<String> partialCompanies) {
        Map<String, NormalizedListingDraft> seenPerCompany = new LinkedHashMap<>();
        int maxIndiaPages = Math.max(1, Math.min(10, properties.getSmartrecruitersIndiaMaxPages()));
        boolean fetchedAnyIndia = false;
        boolean indiaIncomplete = false;
        int offset = 0;

        for (int page = 0; page < maxIndiaPages; page++) {
            PageFetchResult pageResult = fetchPage(
                    companyId,
                    BASE + companyId + "/postings?limit=" + PAGE_LIMIT + "&offset=" + offset + "&country=in",
                    seenPerCompany
            );
            if (!pageResult.succeeded()) {
                indiaIncomplete = true;
                break;
            }
            fetchedAnyIndia = true;
            if (pageResult.returnedCount() < PAGE_LIMIT) {
                break;
            }
            offset += pageResult.returnedCount();
            if (pageResult.totalFound() > 0 && offset >= pageResult.totalFound()) {
                break;
            }
            if (page == maxIndiaPages - 1 && (pageResult.totalFound() == 0 || offset < pageResult.totalFound())) {
                indiaIncomplete = true;
            }
        }

        PageFetchResult globalFirst = fetchPage(
                companyId,
                BASE + companyId + "/postings?limit=" + PAGE_LIMIT + "&offset=0",
                seenPerCompany
        );
        boolean globalIncomplete = !globalFirst.succeeded()
                || (globalFirst.totalFound() > globalFirst.returnedCount())
                || (globalFirst.returnedCount() >= PAGE_LIMIT && globalFirst.totalFound() == 0);

        if (!fetchedAnyIndia && !globalFirst.succeeded()) {
            throw new IllegalStateException("SmartRecruiters API unreachable for " + companyId);
        }
        if (indiaIncomplete || globalIncomplete) {
            partialCompanies.add(companyId.trim().toLowerCase(java.util.Locale.ROOT));
        }
        return new ArrayList<>(seenPerCompany.values());
    }

    private record PageFetchResult(boolean succeeded, int returnedCount, int totalFound) {}

    private PageFetchResult fetchPage(String companyId, String uri, Map<String, NormalizedListingDraft> collector) {
        try {
            JsonNode root = getJson(uri);
            JsonNode content = root.path("content");
            if (!content.isArray()) {
                return new PageFetchResult(false, 0, 0);
            }
            int totalFound = root.path("totalFound").asInt(0);
            int returnedCount = content.size();
            for (JsonNode node : content) {
                String id = node.path("id").asText("").trim();
                String title = node.path("name").asText("").trim();
                if (id.isEmpty() || title.isEmpty()) continue;

                String companyName = node.path("company").path("name").asText("").trim();
                if (companyName.isEmpty()) {
                    companyName = employerRegistry != null
                            ? employerRegistry.resolveEmployerName(sourceName(), companyId, companyId)
                            : companyId;
                }

                JsonNode locNode = node.path("location");
                String fullLoc = buildLocationString(locNode);
                boolean remoteFlag = locNode.path("remote").asBoolean(false);
                String expLevel = node.path("experienceLevel").path("label").asText(null);
                String functionLabel = node.path("function").path("label").asText("");
                String industryLabel = node.path("industry").path("label").asText("");

                List<String> tags = new ArrayList<>();
                if (!functionLabel.isBlank()) tags.add(functionLabel.trim());
                if (!industryLabel.isBlank()) tags.add(industryLabel.trim());

                String applyUrl = "https://jobs.smartrecruiters.com/" + companyId + "/" + id;
                LocalDateTime postedAt = JobNormalizerSupport.parseDateTimeNullable(node.path("releasedDate").asText(null));
                String syntheticDesc = String.join(" ",
                        functionLabel,
                        industryLabel,
                        node.path("typeOfEmployment").path("label").asText(""),
                        expLevel != null ? expLevel : ""
                ).trim();

                collector.putIfAbsent(id, buildNormalizedDraft(
                        companyId + ":" + id,
                        title,
                        companyName,
                        fullLoc,
                        remoteFlag,
                        expLevel,
                        null,
                        tags,
                        syntheticDesc,
                        applyUrl,
                        applyUrl,
                        postedAt,
                        null,
                        Boolean.TRUE
                ));
            }
            return new PageFetchResult(true, returnedCount, totalFound);
        } catch (Exception ex) {
            log.debug("SmartRecruiters query '{}' failed: {}", uri, ex.getMessage());
            return new PageFetchResult(false, 0, 0);
        }
    }

    @Override
    public Boolean recheckListingAvailability(String sourceJobId) {
        if (sourceJobId == null || !sourceJobId.contains(":")) return null;
        String[] parts = sourceJobId.split(":", 2);
        try {
            JsonNode node = getJson(BASE + parts[0] + "/postings/" + parts[1]);
            return node.hasNonNull("id") ? Boolean.TRUE : Boolean.FALSE;
        } catch (HttpClientErrorException.NotFound | HttpClientErrorException.Gone ex) {
            return Boolean.FALSE;
        } catch (Exception ex) {
            return null;
        }
    }

    static String buildLocationString(JsonNode locNode) {
        if (locNode == null || locNode.isMissingNode()) return "";
        String full = locNode.path("fullLocation").asText("").replace(", ,", ",").trim();
        if (!full.isEmpty()) {
            return full;
        }
        List<String> parts = new ArrayList<>();
        String city = locNode.path("city").asText("").trim();
        String country = locNode.path("country").asText("").trim();
        if (!city.isEmpty()) parts.add(city);
        if (!country.isEmpty()) parts.add("in".equalsIgnoreCase(country) ? "India" : country.toUpperCase());
        return String.join(", ", parts);
    }
}
