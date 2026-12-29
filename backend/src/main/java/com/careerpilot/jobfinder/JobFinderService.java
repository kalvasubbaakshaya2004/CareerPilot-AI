package com.careerpilot.jobfinder;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.common.JsonUtils;
import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.job.JobDtos;
import com.careerpilot.job.JobStatus;
import com.careerpilot.job.Priority;
import com.careerpilot.job.WorkMode;
import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import com.careerpilot.jobfinder.source.JobSourceAdapter;
import com.careerpilot.jobfinder.source.NormalizedListingDraft;
import com.careerpilot.jobfinder.source.SourceFetchOutcome;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Service
public class JobFinderService {

    private static final Logger log = LoggerFactory.getLogger(JobFinderService.class);
    private static final int DEDUP_LOOKUP_CHUNK_SIZE = 500;
    private static final int MAX_RECHECK_HTTP_CALLS_PER_SOURCE = 3;
    private static final long MIN_RECHECK_REMAINING_MS = 8_000L;

    private final JobFinderProfileRepository profileRepository;
    private final JobListingRepository listingRepository;
    private final JobUserActionRepository actionRepository;
    private final ResumeRepository resumeRepository;
    private final AiCareerService aiCareerService;
    private final JobApplicationService jobApplicationService;
    private final CurrentUserService currentUserService;
    private final List<JobSourceAdapter> sourceAdapters;
    private final JobFreshnessEvaluator freshnessEvaluator;
    private final StrictJobFilterService strictFilterService;
    private final JobMatchingService matchingService;
    private final JobFinderProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private final AtomicBoolean refreshInProgress = new AtomicBoolean(false);

    public JobFinderService(
            JobFinderProfileRepository profileRepository,
            JobListingRepository listingRepository,
            JobUserActionRepository actionRepository,
            ResumeRepository resumeRepository,
            AiCareerService aiCareerService,
            JobApplicationService jobApplicationService,
            CurrentUserService currentUserService,
            List<JobSourceAdapter> sourceAdapters,
            JobFreshnessEvaluator freshnessEvaluator,
            StrictJobFilterService strictFilterService,
            JobMatchingService matchingService,
            JobFinderProperties properties,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.profileRepository = profileRepository;
        this.listingRepository = listingRepository;
        this.actionRepository = actionRepository;
        this.resumeRepository = resumeRepository;
        this.aiCareerService = aiCareerService;
        this.jobApplicationService = jobApplicationService;
        this.currentUserService = currentUserService;
        this.sourceAdapters = sourceAdapters;
        this.freshnessEvaluator = freshnessEvaluator;
        this.strictFilterService = strictFilterService;
        this.matchingService = matchingService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public JobFinderDtos.ProfileResponse extractOrGetProfile(Long resumeId, boolean forceReextract) {
        User user = currentUserService.requireCurrentUser();
        Resume resume = findOwnedResume(resumeId, user.getId());

        JobFinderProfile existing = profileRepository.findByUserIdAndResumeId(user.getId(), resumeId).orElse(null);
        if (existing != null && !forceReextract) {
            return JobFinderDtos.ProfileResponse.from(existing, objectMapper);
        }

        AiCareerService.ExtractedFinderProfile extracted = aiCareerService.extractResumeFinderProfile(resume.getExtractedText());
        JobFinderProfile profile = existing != null ? existing : new JobFinderProfile();
        profile.setUser(user);
        profile.setResume(resume);
        profile.setEducationSummary(JobNormalizerSupport.normalizeEducationSummary(extracted.educationSummary()));
        profile.setSkillsJson(JsonUtils.toJson(objectMapper, extracted.skills()));
        profile.setInternshipsJson(JsonUtils.toJson(objectMapper, extracted.internships()));
        profile.setProjectsJson(JsonUtils.toJson(objectMapper, extracted.projects()));
        profile.setExperienceYears(BigDecimal.valueOf(extracted.experienceYears()));
        profile.setExperienceLevel(extracted.experienceLevel());
        profile.setInferredRolesJson(JsonUtils.toJson(objectMapper, extracted.inferredRoles()));
        profile.setRoleCategoriesJson(JsonUtils.toJson(objectMapper, extracted.roleCategories()));

        return JobFinderDtos.ProfileResponse.from(profileRepository.save(profile), objectMapper);
    }

    @Transactional(readOnly = true)
    public JobFinderDtos.ProfileResponse getProfile(Long resumeId) {
        Long userId = currentUserService.requireCurrentUserId();
        findOwnedResume(resumeId, userId);
        JobFinderProfile profile = profileRepository.findByUserIdAndResumeId(userId, resumeId)
                .orElseThrow(() -> new ResourceNotFoundException("No extracted Job Finder profile saved for resume " + resumeId));
        return JobFinderDtos.ProfileResponse.from(profile, objectMapper);
    }

    @Transactional
    public JobFinderDtos.ProfileResponse updateProfile(JobFinderDtos.ProfileUpdateRequest req) {
        User user = currentUserService.requireCurrentUser();
        Resume resume = findOwnedResume(req.resumeId(), user.getId());
        JobFinderProfile profile = profileRepository.findByUserIdAndResumeId(user.getId(), req.resumeId())
                .orElseGet(() -> {
                    JobFinderProfile created = new JobFinderProfile();
                    created.setUser(user);
                    created.setResume(resume);
                    return created;
                });

        if (req.educationSummary() != null) profile.setEducationSummary(JobNormalizerSupport.normalizeEducationSummary(req.educationSummary()));
        if (req.skills() != null) profile.setSkillsJson(JsonUtils.toJson(objectMapper, cleanList(req.skills())));
        if (req.internships() != null) profile.setInternshipsJson(JsonUtils.toJson(objectMapper, cleanList(req.internships())));
        if (req.projects() != null) profile.setProjectsJson(JsonUtils.toJson(objectMapper, cleanList(req.projects())));
        if (req.experienceYears() != null) profile.setExperienceYears(req.experienceYears());
        if (req.experienceLevel() != null && !req.experienceLevel().isBlank()) {
            profile.setExperienceLevel(req.experienceLevel().trim().toUpperCase(Locale.ROOT));
        }
        if (req.inferredRoles() != null) profile.setInferredRolesJson(JsonUtils.toJson(objectMapper, cleanList(req.inferredRoles())));
        if (req.roleCategories() != null) profile.setRoleCategoriesJson(JsonUtils.toJson(objectMapper, cleanList(req.roleCategories())));
        if (req.preferIndia() != null) profile.setPreferIndia(req.preferIndia());
        if (req.preferRemoteWorldwide() != null) profile.setPreferRemoteWorldwide(req.preferRemoteWorldwide());
        if (req.prioritizeFresher() != null) profile.setPrioritizeFresher(req.prioritizeFresher());

        return JobFinderDtos.ProfileResponse.from(profileRepository.save(profile), objectMapper);
    }

    public JobFinderDtos.SearchResponse search(JobFinderDtos.SearchRequest request) {
        long totalStartNs = System.nanoTime();

        // Step 1: Load owned resume + existing profile in a short read-only transaction (never holds DB conn during AI/HTTP)
        Long userId = readTx.execute(status -> currentUserService.requireCurrentUserId());
        record ResumeAndProfile(Resume resume, JobFinderProfile profile, Optional<LocalDateTime> latestFetchOpt) {}
        ResumeAndProfile initial = readTx.execute(status -> {
            Resume ownedResume = findOwnedResume(request.resumeId(), userId);
            JobFinderProfile existingProfile = profileRepository.findByUserIdAndResumeId(userId, request.resumeId()).orElse(null);
            Optional<LocalDateTime> latestOpt = listingRepository.findTopByOrderByFetchedAtDesc().map(JobListing::getFetchedAt);
            return new ResumeAndProfile(ownedResume, existingProfile, latestOpt);
        });

        JobFinderProfile profile = initial.profile();
        // Read candidate resume text in a short read-only tx so AI call runs outside any transaction
        if (profile == null) {
            String extractedText = readTx.execute(status -> findOwnedResume(request.resumeId(), userId).getExtractedText());
            // Run AI profile extraction outside any database transaction
            AiCareerService.ExtractedFinderProfile extracted =
                    aiCareerService.extractResumeFinderProfile(extractedText);
            profile = writeTx.execute(status -> {
                JobFinderProfile raced = profileRepository.findByUserIdAndResumeId(userId, request.resumeId()).orElse(null);
                if (raced != null) {
                    return raced;
                }
                User user = currentUserService.requireCurrentUser();
                Resume ownedResume = findOwnedResume(request.resumeId(), userId);
                JobFinderProfile created = new JobFinderProfile();
                created.setUser(user);
                created.setResume(ownedResume);
                created.setEducationSummary(JobNormalizerSupport.normalizeEducationSummary(extracted.educationSummary()));
                created.setSkillsJson(JsonUtils.toJson(objectMapper, extracted.skills()));
                created.setInternshipsJson(JsonUtils.toJson(objectMapper, extracted.internships()));
                created.setProjectsJson(JsonUtils.toJson(objectMapper, extracted.projects()));
                created.setExperienceYears(BigDecimal.valueOf(extracted.experienceYears()));
                created.setExperienceLevel(extracted.experienceLevel());
                created.setInferredRolesJson(JsonUtils.toJson(objectMapper, extracted.inferredRoles()));
                created.setRoleCategoriesJson(JsonUtils.toJson(objectMapper, extracted.roleCategories()));
                return profileRepository.save(created);
            });
        }

        List<String> roleQueries = JsonUtils.fromJsonList(objectMapper, profile.getInferredRolesJson());
        LocalDateTime latestFetchBefore = initial.latestFetchOpt().orElse(null);
        boolean cacheEmpty = latestFetchBefore == null;
        boolean cacheStale = latestFetchBefore != null
                && latestFetchBefore.plusMinutes(properties.getCacheTtlMinutes()).isBefore(LocalDateTime.now(clock));

        // Step 2: Cache-first policy — never block initial load on stale cache; only refresh on explicit request or empty cache
        long refreshMs = 0L;
        boolean refreshed = false;
        List<JobFinderDtos.SourceStatusItem> sourceStatuses = new ArrayList<>();
        if (shouldRefreshListings(request.refresh(), cacheEmpty)) {
            if (refreshInProgress.compareAndSet(false, true)) {
                long refreshStartNs = System.nanoTime();
                try {
                    sourceStatuses = refreshAllSources(roleQueries);
                    refreshed = true;
                } finally {
                    refreshInProgress.set(false);
                    refreshMs = elapsedMs(refreshStartNs);
                }
            } else {
                sourceStatuses = buildCachedSourceStatuses(
                        "A live refresh is already in progress; displaying cached listings."
                );
            }
        } else {
            String cacheMsg = cacheStale
                    ? "Using cached listings (older than " + properties.getCacheTtlMinutes()
                            + " min) — click Refresh Live Listings for latest openings."
                    : "Using cached listings";
            sourceStatuses = buildCachedSourceStatuses(cacheMsg);
        }

        // Step 3: Load user actions, metadata & profile DTO once, then stream cached listings in
        // keyset-paginated read-only batches (500 rows/tx) to avoid full-table heap spikes on 512 MB instances.
        long cacheLoadStartNs = System.nanoTime();
        final Long profileId = profile.getId();
        record SearchMeta(
                Map<Long, JobUserAction> actionsByListingId,
                LocalDateTime lastRefreshed,
                JobFinderDtos.ProfileResponse profileResponse,
                JobMatchingService.CandidateProfileContext profileContext,
                JobFinderProfile freshProfile
        ) {}
        SearchMeta meta = readTx.execute(status -> {
            Map<Long, JobUserAction> actions = actionRepository.findAllByUserId(userId).stream()
                    .collect(Collectors.toMap(a -> a.getListing().getId(), a -> a, (a, b) -> a));
            LocalDateTime refreshedAt = listingRepository.findTopByOrderByFetchedAtDesc()
                    .map(JobListing::getFetchedAt)
                    .orElse(null);
            JobFinderProfile freshProfile = profileRepository.findById(profileId).orElseThrow();
            return new SearchMeta(
                    actions,
                    refreshedAt,
                    JobFinderDtos.ProfileResponse.from(freshProfile, objectMapper),
                    matchingService.prepareProfileContext(freshProfile),
                    freshProfile
            );
        });

        Map<Long, JobUserAction> actionsByListingId = meta.actionsByListingId();
        JobMatchingService.CandidateProfileContext profileContext = meta.profileContext();
        JobFinderProfile activeProfile = meta.freshProfile();

        List<ScoredListing> scoredCandidates = new ArrayList<>();
        Map<String, Integer> rejectedByReason = new LinkedHashMap<>();
        int totalCachedListings = 0;
        int cachedIndiaCount = 0;
        int cachedFresherCount = 0;
        int batchCount = 0;
        long totalLoadNs = 0L;
        long totalFilterNs = 0L;
        Long lastId = 0L;
        final int batchSize = 500;
        final PageRequest pageReq = PageRequest.of(0, batchSize);

        while (true) {
            final Long cursorId = lastId;
            long bLoadStart = System.nanoTime();
            List<JobListing> batch = readTx.execute(status -> listingRepository.findBatchAfterId(cursorId, pageReq));
            totalLoadNs += (System.nanoTime() - bLoadStart);
            if (batch == null || batch.isEmpty()) {
                break;
            }
            batchCount++;
            long bFilterStart = System.nanoTime();
            for (JobListing listing : batch) {
                totalCachedListings++;
                if (listing.isIndiaEligible()) {
                    cachedIndiaCount++;
                }
                if ("FRESHER".equalsIgnoreCase(listing.getExperienceLevel())) {
                    cachedFresherCount++;
                }
                String rejectionReason = strictFilterService.explainRejection(listing, request, activeProfile);
                if (rejectionReason == null) {
                    scoredCandidates.add(new ScoredListing(
                            listing,
                            toRecommendationItem(profileContext, listing, actionsByListingId.get(listing.getId()))
                    ));
                } else {
                    rejectedByReason.merge(rejectionReason, 1, Integer::sum);
                }
            }
            totalFilterNs += (System.nanoTime() - bFilterStart);
            lastId = batch.get(batch.size() - 1).getId();
            if (batch.size() < batchSize) {
                break;
            }
        }

        long cacheLoadMs = totalLoadNs / 1_000_000L;
        long filterStartNs = System.nanoTime();
        List<JobFinderDtos.JobRecommendationItem> matchingFilters = deduplicateRecommendationItems(scoredCandidates);
        int dedupCollapsedInSearch = scoredCandidates.size() - matchingFilters.size();

        int recommendedCount = 0;
        int savedCount = 0;
        int dismissedCount = 0;
        int expiredCount = 0;

        for (JobFinderDtos.JobRecommendationItem item : matchingFilters) {
            boolean isClosed = item.availabilityStatus() == AvailabilityStatus.CLOSED;
            if (isClosed) {
                expiredCount++;
            } else if (item.userAction() == UserActionStatus.DISMISSED) {
                dismissedCount++;
            } else {
                recommendedCount++;
                if (item.userAction() == UserActionStatus.SAVED) {
                    savedCount++;
                }
            }
        }

        String view = request.view() != null ? request.view().trim().toUpperCase(Locale.ROOT) : "RECOMMENDED";
        List<JobFinderDtos.JobRecommendationItem> filteredForView = matchingFilters.stream()
                .filter(item -> matchesView(item, view))
                .sorted(buildComparator(request.sortBy()))
                .toList();
        long filterMatchMs = (totalFilterNs / 1_000_000L) + elapsedMs(filterStartNs);

        int refreshDuplicateCollapsed = sourceStatuses.stream()
                .mapToInt(JobFinderDtos.SourceStatusItem::duplicateCount)
                .sum() + dedupCollapsedInSearch;

        JobFinderDtos.SearchDiagnostics diagnostics = new JobFinderDtos.SearchDiagnostics(
                totalCachedListings,
                matchingFilters.size(),
                filteredForView.size(),
                cachedIndiaCount,
                cachedFresherCount,
                refreshDuplicateCollapsed,
                rejectedByReason
        );

        JobFinderDtos.ProfileResponse profileResponse = meta.profileResponse();
        log.info("JobFinder search completed: refreshed={} cacheStale={} batches={} cached={} eligible={} dedupCollapsed={} returned={} refreshMs={} cacheLoadMs={} filterMatchMs={} totalMs={}",
                refreshed, cacheStale, batchCount, totalCachedListings, matchingFilters.size(), dedupCollapsedInSearch, filteredForView.size(),
                refreshMs, cacheLoadMs, filterMatchMs, elapsedMs(totalStartNs));

        return new JobFinderDtos.SearchResponse(
                profileResponse,
                filteredForView,
                sourceStatuses,
                new JobFinderDtos.SearchCounts(recommendedCount, savedCount, dismissedCount, expiredCount),
                meta.lastRefreshed(),
                diagnostics
        );
    }

    @Transactional
    public void setListingAction(Long listingId, UserActionStatus actionStatus) {
        User user = currentUserService.requireCurrentUser();
        JobListing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job listing not found with id: " + listingId));
        JobUserAction action = actionRepository.findByUserIdAndListingId(user.getId(), listingId)
                .orElseGet(() -> {
                    JobUserAction created = new JobUserAction();
                    created.setUser(user);
                    created.setListing(listing);
                    return created;
                });
        action.setActionStatus(actionStatus);
        actionRepository.save(action);
    }

    @Transactional
    public JobFinderDtos.TrackResponse saveToApplicationTracker(Long listingId) {
        User user = currentUserService.requireCurrentUser();
        JobListing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job listing not found with id: " + listingId));

        JobUserAction action = actionRepository.findByUserIdAndListingId(user.getId(), listingId)
                .orElseGet(() -> {
                    JobUserAction created = new JobUserAction();
                    created.setUser(user);
                    created.setListing(listing);
                    return created;
                });

        if (action.getTrackerJobId() != null) {
            return new JobFinderDtos.TrackResponse(listingId, action.getTrackerJobId(), "Already saved in Application Tracker.");
        }

        WorkMode workMode = switch (listing.getRemoteType()) {
            case "HYBRID" -> WorkMode.HYBRID;
            case "ONSITE" -> WorkMode.ONSITE;
            default -> WorkMode.REMOTE;
        };

        String notes = "Source: " + listing.getSourceAttribution()
                + " | Posted: " + freshnessEvaluator.formatPostedLabel(listing.getPostedAt())
                + " | Status: " + freshnessEvaluator.availabilityLabel(listing.getAvailabilityStatus());

        JobDtos.JobRequest jobReq = new JobDtos.JobRequest(
                truncatePlain(listing.getCompany(), 150),
                truncatePlain(listing.getTitle(), 180),
                truncatePlain(listing.getApplyUrl(), 500),
                truncatePlain(listing.getLocation(), 150),
                workMode,
                truncatePlain(listing.getSalaryRange(), 100),
                JobStatus.WISHLIST,
                Priority.MEDIUM,
                null,
                listing.getDeadlineAt() != null ? listing.getDeadlineAt().toLocalDate() : null,
                listing.getDescriptionSnippet(),
                notes
        );

        JobDtos.JobResponse createdJob = jobApplicationService.createJob(jobReq);
        action.setTrackerJobId(createdJob.id());
        if (action.getActionStatus() == UserActionStatus.NONE) {
            action.setActionStatus(UserActionStatus.SAVED);
        }
        actionRepository.save(action);

        return new JobFinderDtos.TrackResponse(
                listingId,
                createdJob.id(),
                "Saved to Application Tracker as Wishlist."
        );
    }

    private boolean shouldRefreshListings(boolean explicitRefresh, boolean cacheEmpty) {
        return explicitRefresh || cacheEmpty;
    }

    private List<JobFinderDtos.SourceStatusItem> buildCachedSourceStatuses(String enabledMessage) {
        List<JobFinderDtos.SourceStatusItem> list = new ArrayList<>(sourceAdapters.size());
        for (JobSourceAdapter adapter : sourceAdapters) {
            list.add(new JobFinderDtos.SourceStatusItem(
                    adapter.sourceName(),
                    adapter.attribution(),
                    adapter.isEnabled(),
                    true,
                    adapter.isEnabled() ? enabledMessage : "Disabled / unconfigured",
                    0
            ));
        }
        return list;
    }

    private List<JobFinderDtos.SourceStatusItem> refreshAllSources(List<String> roleQueries) {
        List<JobFinderDtos.SourceStatusItem> statuses = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(clock);

        List<JobSourceAdapter> enabledAdapters = new ArrayList<>();
        for (JobSourceAdapter adapter : sourceAdapters) {
            if (!adapter.isEnabled()) {
                statuses.add(new JobFinderDtos.SourceStatusItem(
                        adapter.sourceName(),
                        adapter.attribution(),
                        false,
                        true,
                        "Skipped (not enabled / credentials not configured)",
                        0
                ));
            } else {
                enabledAdapters.add(adapter);
            }
        }

        if (enabledAdapters.isEmpty()) {
            return statuses;
        }

        long overallTimeoutMs = Math.max(5_000L, properties.getOverallRefreshTimeoutMs());
        long perSourceTimeoutMs = Math.min(overallTimeoutMs, Math.max(5_000L, properties.getAdapterTimeoutMs()));
        long refreshStartNs = System.nanoTime();
        long deadlineNs = refreshStartNs + TimeUnit.MILLISECONDS.toNanos(overallTimeoutMs);
        int poolSize = Math.min(Math.max(1, properties.getMaxConcurrency()), enabledAdapters.size());

        ExecutorService executor = Executors.newFixedThreadPool(poolSize, r -> {
            Thread t = new Thread(r, "careerpilot-source-fetch");
            t.setDaemon(true);
            return t;
        });

        record AdapterExecution(JobSourceAdapter adapter, SourceFetchOutcome outcome, long measuredLatencyMs) {}
        List<CompletableFuture<AdapterExecution>> futures = new ArrayList<>(enabledAdapters.size());

        try {
            for (JobSourceAdapter adapter : enabledAdapters) {
                long queuedAtNs = System.nanoTime();
                java.util.concurrent.atomic.AtomicLong taskStartNs = new java.util.concurrent.atomic.AtomicLong(0L);
                CompletableFuture<AdapterExecution> future = CompletableFuture
                        .supplyAsync(() -> {
                            taskStartNs.set(System.nanoTime());
                            return adapter.fetchListings(roleQueries);
                        }, executor)
                        .orTimeout(perSourceTimeoutMs, TimeUnit.MILLISECONDS)
                        .exceptionally(ex -> {
                            boolean timedOut = ex instanceof TimeoutException
                                    || com.careerpilot.jobfinder.source.ConcurrentSourceHelper.looksLikeTimeout(ex);
                            long startRef = taskStartNs.get() > 0L ? taskStartNs.get() : queuedAtNs;
                            return new SourceFetchOutcome(
                                    adapter.sourceName(),
                                    adapter.attribution(),
                                    true,
                                    false,
                                    timedOut
                                            ? "Source timed out; cached listings preserved."
                                            : "Source failed; cached listings preserved.",
                                    List.of(),
                                    elapsedMs(startRef),
                                    timedOut ? 0 : 1,
                                    ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(),
                                    timedOut ? SourceFetchOutcome.FetchStatus.TIMED_OUT : SourceFetchOutcome.FetchStatus.FAILED,
                                    timedOut ? 1 : 0,
                                    Set.of(),
                                    false
                            );
                        })
                        .thenApply(outcome -> {
                            long startRef = taskStartNs.get() > 0L ? taskStartNs.get() : queuedAtNs;
                            return new AdapterExecution(
                                    adapter,
                                    outcome,
                                    outcome.latencyMs() > 0L ? outcome.latencyMs() : elapsedMs(startRef)
                            );
                        });
                futures.add(future);
            }

            long waitRemainingMs = Math.max(0L, TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime()));
            try {
                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                        .get(waitRemainingMs, TimeUnit.MILLISECONDS);
            } catch (TimeoutException te) {
                log.warn("JobFinder overall refresh deadline ({}ms) reached; preserving completed sources and cached data.", overallTimeoutMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
                // Individual futures capture failures via exceptionally()
            }

            List<AdapterExecution> completed = new ArrayList<>(enabledAdapters.size());
            for (int i = 0; i < enabledAdapters.size(); i++) {
                JobSourceAdapter adapter = enabledAdapters.get(i);
                CompletableFuture<AdapterExecution> future = futures.get(i);
                if (future.isDone() && !future.isCancelled() && !future.isCompletedExceptionally()) {
                    completed.add(future.getNow(null));
                } else {
                    future.cancel(true);
                    completed.add(new AdapterExecution(
                            adapter,
                            new SourceFetchOutcome(
                                    adapter.sourceName(),
                                    adapter.attribution(),
                                    true,
                                    false,
                                    "Source exceeded overall refresh limit (" + (overallTimeoutMs / 1000) + "s); cached listings preserved.",
                                    List.of(),
                                    elapsedMs(refreshStartNs),
                                    0,
                                    "Overall refresh deadline exceeded (" + overallTimeoutMs + "ms)",
                                    SourceFetchOutcome.FetchStatus.TIMED_OUT,
                                    1,
                                    Set.of(),
                                    false
                            ),
                            elapsedMs(refreshStartNs)
                    ));
                }
            }

            Set<String> refreshBatchDedupKeys = new HashSet<>();
            Set<String> refreshBatchIdentityKeys = new HashSet<>();
            for (AdapterExecution exec : completed) {
                if (exec == null) continue;
                SourceFetchOutcome outcome = exec.outcome();
                int indiaCount = 0;
                int fresherCount = 0;
                int duplicateCount = 0;

                if (outcome.succeeded()) {
                    try {
                        Map<String, NormalizedListingDraft> uniqueByIdentity = new LinkedHashMap<>();
                        Set<String> seenCanonicalUrls = new HashSet<>();
                        Set<String> seenIds = new HashSet<>();
                        for (NormalizedListingDraft draft : outcome.listings()) {
                            if (draft.indiaEligible()) {
                                indiaCount++;
                            }
                            if ("FRESHER".equalsIgnoreCase(draft.experienceLevel())) {
                                fresherCount++;
                            }
                            if (draft.sourceJobId() != null && !draft.sourceJobId().isBlank()) {
                                seenIds.add(truncatePlain(draft.sourceJobId(), 180));
                            }
                            String identityKey = JobNormalizerSupport.buildCanonicalIdentityKey(
                                    draft.sourceName(),
                                    draft.sourceJobId(),
                                    draft.applyUrl()
                            );
                            String canonUrl = JobNormalizerSupport.canonicalizeUrl(draft.applyUrl());
                            String dedupKey = truncatePlain(JobNormalizerSupport.buildDedupKey(
                                    draft.company(),
                                    draft.title(),
                                    draft.location(),
                                    draft.remoteType(),
                                    draft.indiaEligible(),
                                    draft.worldwideRemote(),
                                    canonUrl.isEmpty() ? draft.applyUrl() : canonUrl
                            ), 255);

                            boolean dupInBatch = (!identityKey.isEmpty() && uniqueByIdentity.containsKey(identityKey))
                                    || (!canonUrl.isEmpty() && !seenCanonicalUrls.add(canonUrl));
                            boolean dupCrossSource = !refreshBatchIdentityKeys.add(identityKey)
                                    || !refreshBatchDedupKeys.add(dedupKey);
                            if (dupInBatch || dupCrossSource) {
                                duplicateCount++;
                            }
                            if (!dupInBatch) {
                                uniqueByIdentity.put(identityKey, draft);
                            }
                        }
                        upsertNormalizedListingsBatch(outcome.sourceName(), new ArrayList<>(uniqueByIdentity.values()), now);
                        long remainingMs = Math.max(0L, TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime()));
                        recheckMissingListingsForSource(exec.adapter(), outcome, seenIds, now, remainingMs);
                    } catch (Exception persistEx) {
                        log.warn("JobFinder persistence failed for source {}: {}", outcome.sourceName(), persistEx.getMessage());
                        statuses.add(new JobFinderDtos.SourceStatusItem(
                                outcome.sourceName(),
                                outcome.attribution(),
                                outcome.enabled(),
                                false,
                                "Source fetched listings, but caching failed; previous cached listings preserved.",
                                outcome.listings().size(),
                                indiaCount,
                                fresherCount,
                                duplicateCount,
                                exec.measuredLatencyMs(),
                                truncatePlain(persistEx.getMessage(), 200),
                                SourceFetchOutcome.FetchStatus.FAILED.name(),
                                outcome.timedOutSubSources()
                        ));
                        continue;
                    }
                }

                statuses.add(new JobFinderDtos.SourceStatusItem(
                        outcome.sourceName(),
                        outcome.attribution(),
                        outcome.enabled(),
                        outcome.succeeded(),
                        outcome.message(),
                        outcome.listings().size(),
                        indiaCount,
                        fresherCount,
                        duplicateCount,
                        exec.measuredLatencyMs(),
                        outcome.failureDiagnostic(),
                        outcome.fetchStatus() != null ? outcome.fetchStatus().name() : null,
                        outcome.timedOutSubSources()
                ));
            }
        } finally {
            executor.shutdownNow();
        }
        return statuses;
    }

    private void recheckMissingListingsForSource(
            JobSourceAdapter adapter,
            SourceFetchOutcome outcome,
            Set<String> activeSourceIds,
            LocalDateTime now,
            long remainingBudgetMs) {
        SourceFetchOutcome.FetchStatus status = outcome.fetchStatus();
        if (status == SourceFetchOutcome.FetchStatus.FAILED
                || status == SourceFetchOutcome.FetchStatus.TIMED_OUT
                || status == SourceFetchOutcome.FetchStatus.SKIPPED) {
            return;
        }
        Set<String> completeBoards = outcome.completeSubSources() == null
                ? Set.of()
                : outcome.completeSubSources().stream()
                        .filter(b -> b != null && !b.isBlank())
                        .map(b -> b.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toSet());
        if (outcome.subSourceScoped()) {
            // Multi-board ATS adapter: ONLY reconcile listings belonging to completely fetched boards.
            // Cached listings from failed, timed-out, partial, or unrequested boards are never touched.
            if (completeBoards.isEmpty()) {
                return;
            }
        } else if (status != SourceFetchOutcome.FetchStatus.COMPLETE) {
            // Non-scoped feed: skip reconciliation if the fetch was partial.
            return;
        }

        List<JobListing> missing = readTx.execute(txStatus -> {
            List<JobListing> existingFromSource = listingRepository.findBySourceName(adapter.sourceName());
            List<JobListing> missingRows = new ArrayList<>();
            for (JobListing existing : existingFromSource) {
                if (isEligibleForMissingReconciliation(existing, outcome.subSourceScoped(), completeBoards, activeSourceIds)) {
                    missingRows.add(existing);
                }
            }
            return missingRows;
        });

        if (missing == null || missing.isEmpty()) {
            return;
        }

        // Run bounded HTTP rechecks outside any DB transaction, only when deadline budget remains
        Map<String, Boolean> recheckResults = new HashMap<>();
        int recheckBudget = remainingBudgetMs >= MIN_RECHECK_REMAINING_MS ? MAX_RECHECK_HTTP_CALLS_PER_SOURCE : 0;
        for (JobListing row : missing) {
            if (recheckBudget <= 0) {
                break;
            }
            recheckResults.put(row.getSourceJobId(), adapter.recheckListingAvailability(row.getSourceJobId()));
            recheckBudget--;
        }

        writeTx.executeWithoutResult(txStatus -> {
            List<JobListing> existingFromSource = listingRepository.findBySourceName(adapter.sourceName());
            List<JobListing> toSave = new ArrayList<>();
            for (JobListing existing : existingFromSource) {
                if (!isEligibleForMissingReconciliation(existing, outcome.subSourceScoped(), completeBoards, activeSourceIds)) {
                    continue;
                }
                Boolean stillOpen = recheckResults.get(existing.getSourceJobId());
                AvailabilityStatus prevStatus = existing.getAvailabilityStatus();
                Boolean prevActive = existing.getSourceReportedActive();

                if (Boolean.TRUE.equals(stillOpen)) {
                    existing.setSourceReportedActive(Boolean.TRUE);
                    existing.setAvailabilityStatus(freshnessEvaluator.evaluateAvailability(
                            existing.getDeadlineAt(),
                            Boolean.TRUE,
                            existing.getTitle(),
                            existing.getDescriptionSnippet()
                    ));
                } else if (Boolean.FALSE.equals(stillOpen)) {
                    existing.setSourceReportedActive(Boolean.FALSE);
                    existing.setAvailabilityStatus(AvailabilityStatus.CLOSED);
                } else if (Boolean.TRUE.equals(existing.getSourceReportedActive())) {
                    // Authoritative complete board snapshot excluded this ID and individual verification was inconclusive
                    existing.setSourceReportedActive(Boolean.FALSE);
                    existing.setAvailabilityStatus(AvailabilityStatus.CLOSED);
                } else {
                    existing.setAvailabilityStatus(freshnessEvaluator.evaluateAvailability(
                            existing.getDeadlineAt(),
                            existing.getSourceReportedActive(),
                            existing.getTitle(),
                            existing.getDescriptionSnippet()
                    ));
                }

                if (existing.getAvailabilityStatus() != prevStatus || !java.util.Objects.equals(existing.getSourceReportedActive(), prevActive)) {
                    existing.setLastVerifiedAt(now);
                    toSave.add(existing);
                }
            }
            if (!toSave.isEmpty()) {
                listingRepository.saveAll(toSave);
            }
        });
    }

    private static boolean isEligibleForMissingReconciliation(
            JobListing existing,
            boolean subSourceScoped,
            Set<String> completeBoards,
            Set<String> activeSourceIds) {
        String sjid = existing.getSourceJobId();
        if (sjid == null || sjid.isBlank() || activeSourceIds.contains(sjid)) {
            return false;
        }
        if (subSourceScoped) {
            int colon = sjid.indexOf(':');
            if (colon <= 0) {
                return false;
            }
            String boardToken = sjid.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            return completeBoards.contains(boardToken);
        }
        return true;
    }

    private record ScoredListing(JobListing listing, JobFinderDtos.JobRecommendationItem item) {}

    private List<JobFinderDtos.JobRecommendationItem> deduplicateRecommendationItems(List<ScoredListing> candidates) {
        if (candidates.size() <= 1) {
            return candidates.stream().map(ScoredListing::item).toList();
        }
        // Order strongest canonical candidate first so first winner in each group is the best record
        List<ScoredListing> ordered = new ArrayList<>(candidates);
        ordered.sort(this::compareCanonicalWinner);

        Map<String, Integer> winnerIndexById = new HashMap<>();
        Map<String, Integer> winnerIndexByUrl = new HashMap<>();
        Map<String, List<Integer>> winnerIndicesByTitleLoc = new HashMap<>();
        List<ScoredListing> winnerRecords = new ArrayList<>(ordered.size());
        List<JobFinderDtos.JobRecommendationItem> winners = new ArrayList<>(ordered.size());

        for (ScoredListing cand : ordered) {
            JobListing l = cand.listing();
            JobFinderDtos.JobRecommendationItem item = cand.item();
            String idKey = l.getSourceJobId() != null && !l.getSourceJobId().isBlank()
                    ? JobNormalizerSupport.buildCanonicalIdentityKey(l.getSourceName(), l.getSourceJobId(), l.getApplyUrl())
                    : "";
            String canonUrl = JobNormalizerSupport.canonicalizeUrl(l.getApplyUrl());
            String titleLocKey = JobNormalizerSupport.buildDedupKey(
                    l.getCompany(), l.getTitle(), l.getLocation(), l.getRemoteType(),
                    l.isIndiaEligible(), l.isWorldwideRemote(), l.getApplyUrl()
            );

            Integer existingIdx = null;
            if (!idKey.isEmpty()) {
                existingIdx = winnerIndexById.get(idKey);
            }
            if (existingIdx == null && !canonUrl.isEmpty()) {
                Integer urlIdx = winnerIndexByUrl.get(canonUrl);
                if (urlIdx != null && isCompatibleIdentity(winnerRecords.get(urlIdx).listing(), l.getSourceName(), l.getSourceJobId())) {
                    existingIdx = urlIdx;
                }
            }
            if (existingIdx == null) {
                List<Integer> titleMatches = winnerIndicesByTitleLoc.get(titleLocKey);
                if (titleMatches != null) {
                    for (Integer candidateIdx : titleMatches) {
                        if (isCompatibleIdentity(winnerRecords.get(candidateIdx).listing(), l.getSourceName(), l.getSourceJobId())) {
                            existingIdx = candidateIdx;
                            break;
                        }
                    }
                }
            }

            if (existingIdx != null) {
                // Merge saved/dismissed/tracker metadata from duplicate into canonical winner so user state is never lost
                JobFinderDtos.JobRecommendationItem w = winners.get(existingIdx);
                UserActionStatus mergedAction = w.userAction() != UserActionStatus.NONE ? w.userAction() : item.userAction();
                Long mergedTrackerId = w.trackerJobId() != null ? w.trackerJobId() : item.trackerJobId();
                if (mergedAction != w.userAction() || !java.util.Objects.equals(mergedTrackerId, w.trackerJobId())) {
                    winners.set(existingIdx, copyWithUserState(w, mergedAction, mergedTrackerId));
                }
                if (!idKey.isEmpty()) winnerIndexById.putIfAbsent(idKey, existingIdx);
                if (!canonUrl.isEmpty()) winnerIndexByUrl.putIfAbsent(canonUrl, existingIdx);
                winnerIndicesByTitleLoc.computeIfAbsent(titleLocKey, k -> new ArrayList<>()).add(existingIdx);
            } else {
                int idx = winners.size();
                winnerRecords.add(cand);
                winners.add(item);
                if (!idKey.isEmpty()) winnerIndexById.put(idKey, idx);
                if (!canonUrl.isEmpty()) winnerIndexByUrl.put(canonUrl, idx);
                winnerIndicesByTitleLoc.computeIfAbsent(titleLocKey, k -> new ArrayList<>()).add(idx);
            }
        }
        return winners;
    }

    private int compareCanonicalWinner(ScoredListing a, ScoredListing b) {
        int availA = availabilityRank(a.item().availabilityStatus());
        int availB = availabilityRank(b.item().availabilityStatus());
        int cmp = Integer.compare(availB, availA);
        if (cmp != 0) return cmp;

        boolean actedA = a.item().userAction() != UserActionStatus.NONE || a.item().trackerJobId() != null;
        boolean actedB = b.item().userAction() != UserActionStatus.NONE || b.item().trackerJobId() != null;
        cmp = Boolean.compare(actedB, actedA);
        if (cmp != 0) return cmp;

        int richA = listingRichnessScore(a.listing());
        int richB = listingRichnessScore(b.listing());
        cmp = Integer.compare(richB, richA);
        if (cmp != 0) return cmp;

        LocalDateTime verA = a.listing().getLastVerifiedAt();
        LocalDateTime verB = b.listing().getLastVerifiedAt();
        if (verA != null && verB != null) {
            cmp = verB.compareTo(verA);
            if (cmp != 0) return cmp;
        }
        return Long.compare(b.listing().getId() != null ? b.listing().getId() : 0L,
                a.listing().getId() != null ? a.listing().getId() : 0L);
    }

    private static int availabilityRank(AvailabilityStatus status) {
        if (status == AvailabilityStatus.OPEN || status == AvailabilityStatus.CLOSING_SOON) return 3;
        if (status == AvailabilityStatus.UNVERIFIED) return 2;
        return 1;
    }

    private static int listingRichnessScore(JobListing l) {
        int score = 0;
        if (l.getRequiredSkillsJson() != null && l.getRequiredSkillsJson().length() > 4) score += 2;
        if (l.getDescriptionSnippet() != null && l.getDescriptionSnippet().length() > 40) score += 2;
        if (l.getSalaryRange() != null && !l.getSalaryRange().isBlank()) score += 1;
        if (l.getPostedAt() != null) score += 1;
        return score;
    }

    private static JobFinderDtos.JobRecommendationItem copyWithUserState(
            JobFinderDtos.JobRecommendationItem item,
            UserActionStatus action,
            Long trackerJobId) {
        return new JobFinderDtos.JobRecommendationItem(
                item.listingId(), item.sourceName(), item.sourceAttribution(),
                item.title(), item.company(), item.location(), item.remoteType(),
                item.indiaEligible(), item.worldwideRemote(), item.locationRestrictionNote(),
                item.experienceLevel(), item.experienceMinYears(), item.experienceMaxYears(),
                item.experienceEligibilityLabel(), item.verifiedFresherEligible(),
                item.roleCategory(), item.educationRequirement(), item.salaryRange(),
                item.descriptionSnippet(), item.applyUrl(), item.sourceUrl(),
                item.postedAt(), item.daysSincePosted(), item.postedLabel(), item.deadlineAt(),
                item.availabilityStatus(), item.availabilityLabel(), item.fetchedAt(), item.lastVerifiedAt(),
                item.matchScore(), item.eligible(), item.eligibilityLabel(),
                item.matchedSkills(), item.missingSkills(), item.matchReasons(),
                item.missingRequirements(), item.breakdown(), action, trackerJobId
        );
    }

    private void upsertNormalizedListingsBatch(
            String sourceName,
            List<NormalizedListingDraft> drafts,
            LocalDateTime now) {
        if (drafts.isEmpty()) {
            return;
        }
        writeTx.executeWithoutResult(status -> {
            List<String> sourceJobIds = drafts.stream()
                    .map(d -> truncatePlain(d.sourceJobId(), 180))
                    .filter(id -> id != null && !id.isBlank())
                    .distinct()
                    .toList();
            List<String> rawUrls = drafts.stream()
                    .map(d -> truncatePlain(d.applyUrl(), 600))
                    .filter(u -> u != null && !u.isBlank())
                    .distinct()
                    .toList();
            List<String> baseDedupKeys = drafts.stream()
                    .map(d -> truncatePlain(JobNormalizerSupport.buildDedupKey(
                            d.company(), d.title(), d.location(), d.remoteType(),
                            d.indiaEligible(), d.worldwideRemote(), d.applyUrl()
                    ), 255))
                    .distinct()
                    .toList();

            Map<String, JobListing> existingByIdentity = new HashMap<>();
            Map<String, JobListing> existingByCanonUrl = new HashMap<>();
            Map<String, JobListing> existingByDedupKey = new HashMap<>();
            Map<String, Long> dedupKeyOwnerId = new HashMap<>();

            // 1. Primary lookup by authoritative (source_name, source_job_id)
            for (int i = 0; i < sourceJobIds.size(); i += DEDUP_LOOKUP_CHUNK_SIZE) {
                List<String> chunk = sourceJobIds.subList(i, Math.min(i + DEDUP_LOOKUP_CHUNK_SIZE, sourceJobIds.size()));
                for (JobListing existing : listingRepository.findAllBySourceNameAndSourceJobIdIn(sourceName, chunk)) {
                    String idKey = JobNormalizerSupport.buildCanonicalIdentityKey(
                            existing.getSourceName(), existing.getSourceJobId(), existing.getApplyUrl());
                    existingByIdentity.putIfAbsent(idKey, existing);
                    String cUrl = JobNormalizerSupport.canonicalizeUrl(existing.getApplyUrl());
                    if (!cUrl.isEmpty()) existingByCanonUrl.putIfAbsent(cUrl, existing);
                    existingByDedupKey.putIfAbsent(existing.getDedupKey(), existing);
                    dedupKeyOwnerId.putIfAbsent(existing.getDedupKey(), existing.getId());
                }
            }
            // 2. Secondary lookup by canonical apply_url
            for (int i = 0; i < rawUrls.size(); i += DEDUP_LOOKUP_CHUNK_SIZE) {
                List<String> chunk = rawUrls.subList(i, Math.min(i + DEDUP_LOOKUP_CHUNK_SIZE, rawUrls.size()));
                for (JobListing existing : listingRepository.findAllByApplyUrlIn(chunk)) {
                    String cUrl = JobNormalizerSupport.canonicalizeUrl(existing.getApplyUrl());
                    if (!cUrl.isEmpty()) existingByCanonUrl.putIfAbsent(cUrl, existing);
                    existingByDedupKey.putIfAbsent(existing.getDedupKey(), existing);
                    dedupKeyOwnerId.putIfAbsent(existing.getDedupKey(), existing.getId());
                }
            }
            // 3. Tertiary lookup by legacy company|title|locBucket dedup_key (cross-source dedup)
            for (int i = 0; i < baseDedupKeys.size(); i += DEDUP_LOOKUP_CHUNK_SIZE) {
                List<String> chunk = baseDedupKeys.subList(i, Math.min(i + DEDUP_LOOKUP_CHUNK_SIZE, baseDedupKeys.size()));
                for (JobListing existing : listingRepository.findAllByDedupKeyIn(chunk)) {
                    existingByDedupKey.putIfAbsent(existing.getDedupKey(), existing);
                    dedupKeyOwnerId.putIfAbsent(existing.getDedupKey(), existing.getId());
                }
            }

            Set<Long> claimedIds = new HashSet<>();
            Set<String> assignedDedupKeys = new HashSet<>();
            List<JobListing> toSave = new ArrayList<>(drafts.size());

            for (NormalizedListingDraft draft : drafts) {
                String safeSourceJobId = truncatePlain(draft.sourceJobId(), 180);
                String safeApplyUrl = truncatePlain(draft.applyUrl(), 600);
                String identityKey = JobNormalizerSupport.buildCanonicalIdentityKey(draft.sourceName(), safeSourceJobId, safeApplyUrl);
                String canonUrl = JobNormalizerSupport.canonicalizeUrl(safeApplyUrl);
                String baseDedupKey = truncatePlain(JobNormalizerSupport.buildDedupKey(
                        draft.company(), draft.title(), draft.location(), draft.remoteType(),
                        draft.indiaEligible(), draft.worldwideRemote(), canonUrl.isEmpty() ? safeApplyUrl : canonUrl
                ), 255);

                JobListing entity = existingByIdentity.get(identityKey);
                if (entity == null && !canonUrl.isEmpty()) {
                    JobListing byUrl = existingByCanonUrl.get(canonUrl);
                    if (byUrl != null && !claimedIds.contains(byUrl.getId()) && isCompatibleIdentity(byUrl, draft.sourceName(), safeSourceJobId)) {
                        entity = byUrl;
                    }
                }
                if (entity == null) {
                    JobListing byKey = existingByDedupKey.get(baseDedupKey);
                    if (byKey != null && !claimedIds.contains(byKey.getId()) && isCompatibleIdentity(byKey, draft.sourceName(), safeSourceJobId)) {
                        entity = byKey;
                    }
                }

                boolean isNew = entity == null;
                if (isNew) {
                    entity = new JobListing();
                } else {
                    if (claimedIds.contains(entity.getId())) {
                        continue;
                    }
                    claimedIds.add(entity.getId());
                }

                String chosenDedupKey = resolveCollisionSafeDedupKey(
                        baseDedupKey,
                        entity,
                        safeSourceJobId,
                        dedupKeyOwnerId,
                        assignedDedupKeys
                );
                assignedDedupKeys.add(chosenDedupKey);
                if (!isNew && entity.getId() != null) {
                    dedupKeyOwnerId.put(chosenDedupKey, entity.getId());
                }

                entity.setDedupKey(chosenDedupKey);
                entity.setSourceName(truncatePlain(draft.sourceName(), 60));
                entity.setSourceAttribution(truncatePlain(draft.sourceAttribution(), 200));
                entity.setSourceJobId(safeSourceJobId);
                entity.setTitle(truncatePlain(draft.title(), 220));
                entity.setCompany(truncatePlain(draft.company(), 180));
                entity.setLocation(truncatePlain(draft.location(), 220));
                entity.setRemoteType(truncatePlain(draft.remoteType(), 40));
                entity.setIndiaEligible(draft.indiaEligible());
                entity.setWorldwideRemote(draft.worldwideRemote());
                entity.setLocationRestrictionNote(truncatePlain(draft.locationRestrictionNote(), 255));
                entity.setExperienceMinYears(draft.experienceMinYears());
                entity.setExperienceMaxYears(draft.experienceMaxYears());
                entity.setExperienceLevel(truncatePlain(draft.experienceLevel(), 60));
                entity.setRoleCategory(truncatePlain(draft.roleCategory(), 80));
                entity.setEducationRequirement(truncatePlain(draft.educationRequirement(), 200));
                entity.setSalaryRange(truncatePlain(draft.salaryRange(), 160));
                entity.setRequiredSkillsJson(JsonUtils.toJson(objectMapper, draft.requiredSkills()));
                entity.setDescriptionSnippet(draft.descriptionSnippet());
                entity.setApplyUrl(safeApplyUrl);
                entity.setSourceUrl(truncatePlain(draft.sourceUrl(), 600));
                // Preserve existing source-provided postedAt if present; never substitute fetch timestamp
                if (draft.postedAt() != null) {
                    entity.setPostedAt(draft.postedAt());
                } else if (isNew) {
                    entity.setPostedAt(null);
                }
                entity.setDeadlineAt(draft.deadlineAt());
                entity.setSourceReportedActive(draft.sourceReportedActive());
                entity.setAvailabilityStatus(freshnessEvaluator.evaluateAvailability(
                        draft.deadlineAt(),
                        draft.sourceReportedActive(),
                        draft.title(),
                        draft.descriptionSnippet()
                ));
                entity.setFetchedAt(now);
                entity.setLastVerifiedAt(now);
                toSave.add(entity);
            }
            listingRepository.saveAll(toSave);
        });
    }

    private static boolean isCompatibleIdentity(JobListing existing, String incomingSource, String incomingSourceJobId) {
        if (existing.getSourceName() == null || !existing.getSourceName().equalsIgnoreCase(incomingSource)) {
            // Different source: allow cross-source dedup collapsing
            return true;
        }
        String existingJobId = existing.getSourceJobId();
        if (existingJobId == null || existingJobId.isBlank() || incomingSourceJobId == null || incomingSourceJobId.isBlank()) {
            return true;
        }
        return existingJobId.equalsIgnoreCase(incomingSourceJobId);
    }

    private static String resolveCollisionSafeDedupKey(
            String baseDedupKey,
            JobListing entity,
            String sourceJobId,
            Map<String, Long> dedupKeyOwnerId,
            Set<String> assignedDedupKeys) {
        Long ownerId = dedupKeyOwnerId.get(baseDedupKey);
        boolean baseTakenByOther = (ownerId != null && (entity.getId() == null || !ownerId.equals(entity.getId())))
                || assignedDedupKeys.contains(baseDedupKey);
        if (!baseTakenByOther) {
            return truncatePlain(baseDedupKey, 255);
        }
        if (entity.getId() != null && entity.getDedupKey() != null && !assignedDedupKeys.contains(entity.getDedupKey())) {
            return truncatePlain(entity.getDedupKey(), 255);
        }
        String suffix = "|" + JobNormalizerSupport.shortHash(sourceJobId != null ? sourceJobId : String.valueOf(System.nanoTime()));
        int maxBase = 255 - suffix.length();
        return truncatePlain(baseDedupKey, maxBase) + suffix;
    }

    private static long elapsedMs(long startNs) {
        return Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
    }

    private JobFinderDtos.JobRecommendationItem toRecommendationItem(
            JobMatchingService.CandidateProfileContext profileContext,
            JobListing listing,
            JobUserAction action) {
        AvailabilityStatus liveAvailability = freshnessEvaluator.evaluateAvailability(
                listing.getDeadlineAt(),
                listing.getSourceReportedActive(),
                listing.getTitle(),
                listing.getDescriptionSnippet()
        );
        // Never mutate managed JobListing entity on read path — compute liveAvailability into DTO only
        JobMatchingService.MatchAssessment assessment = matchingService.evaluate(profileContext, listing, liveAvailability);
        String expLabel = strictFilterService.describeExperienceEligibility(listing);
        boolean isVerifiedFresher = "FRESHER".equalsIgnoreCase(listing.getExperienceLevel());

        return new JobFinderDtos.JobRecommendationItem(
                listing.getId(),
                listing.getSourceName(),
                listing.getSourceAttribution(),
                listing.getTitle(),
                listing.getCompany(),
                listing.getLocation(),
                listing.getRemoteType(),
                listing.isIndiaEligible(),
                listing.isWorldwideRemote(),
                listing.getLocationRestrictionNote(),
                listing.getExperienceLevel(),
                listing.getExperienceMinYears(),
                listing.getExperienceMaxYears(),
                expLabel,
                isVerifiedFresher,
                listing.getRoleCategory(),
                listing.getEducationRequirement(),
                listing.getSalaryRange(),
                listing.getDescriptionSnippet(),
                listing.getApplyUrl(),
                listing.getSourceUrl(),
                listing.getPostedAt(),
                freshnessEvaluator.daysSincePosted(listing.getPostedAt()),
                freshnessEvaluator.formatPostedLabel(listing.getPostedAt()),
                listing.getDeadlineAt(),
                liveAvailability,
                freshnessEvaluator.availabilityLabel(liveAvailability),
                listing.getFetchedAt(),
                listing.getLastVerifiedAt(),
                assessment.matchScore(),
                assessment.eligible(),
                assessment.eligibilityLabel(),
                assessment.matchedSkills(),
                assessment.missingSkills(),
                assessment.matchReasons(),
                assessment.missingRequirements(),
                assessment.breakdown(),
                action != null ? action.getActionStatus() : UserActionStatus.NONE,
                action != null ? action.getTrackerJobId() : null
        );
    }

    private static boolean matchesView(JobFinderDtos.JobRecommendationItem item, String view) {
        boolean isClosed = item.availabilityStatus() == AvailabilityStatus.CLOSED;
        return switch (view) {
            case "EXPIRED" -> isClosed;
            case "SAVED" -> !isClosed && item.userAction() == UserActionStatus.SAVED;
            case "DISMISSED" -> !isClosed && item.userAction() == UserActionStatus.DISMISSED;
            default -> !isClosed && item.userAction() != UserActionStatus.DISMISSED;
        };
    }

    private Comparator<JobFinderDtos.JobRecommendationItem> buildComparator(String sortBy) {
        if ("NEWEST".equalsIgnoreCase(sortBy)) {
            return (a, b) -> {
                if (a.postedAt() != null && b.postedAt() != null) {
                    int cmp = b.postedAt().compareTo(a.postedAt());
                    if (cmp != 0) return cmp;
                } else if (a.postedAt() != null || b.postedAt() != null) {
                    return a.postedAt() != null ? -1 : 1;
                }
                return Integer.compare(b.matchScore(), a.matchScore());
            };
        }
        if ("MATCH_SCORE".equalsIgnoreCase(sortBy)) {
            return Comparator.comparingInt(JobFinderDtos.JobRecommendationItem::matchScore).reversed()
                    .thenComparing(matchingService::compareDefaultPriority);
        }
        return matchingService::compareDefaultPriority;
    }

    private Resume findOwnedResume(Long resumeId, Long userId) {
        return resumeRepository.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found with id: " + resumeId));
    }

    private static List<String> cleanList(List<String> input) {
        return input.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private static String truncatePlain(String value, int maxLen) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }
}
