package com.careerpilot.jobfinder;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.job.JobApplicationService;
import com.careerpilot.jobfinder.source.ConcurrentSourceHelper;
import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import com.careerpilot.jobfinder.source.JobSourceAdapter;
import com.careerpilot.jobfinder.source.NormalizedListingDraft;
import com.careerpilot.jobfinder.source.SourceFetchOutcome;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class JobFinderTimeoutAndCacheTest {

    @Autowired
    private JobFinderProfileRepository profileRepository;

    @Autowired
    private JobListingRepository listingRepository;

    @Autowired
    private JobUserActionRepository actionRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JobApplicationService jobApplicationService;

    @Autowired
    private JobFreshnessEvaluator freshnessEvaluator;

    @Autowired
    private StrictJobFilterService strictFilterService;

    @Autowired
    private JobMatchingService matchingService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Clock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockBean
    private AiCareerService aiCareerService;

    @MockBean
    private CurrentUserService currentUserService;

    private record Fixture(User user, Resume resume, JobFinderProfile profile) {}

    private Fixture createUserFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setFullName("Cache Test User");
        user.setEmail("cache.test." + suffix + "@example.com");
        user.setPasswordHash("bcrypt-placeholder");
        user.setRole("USER");
        user = userRepository.save(user);

        Resume resume = new Resume();
        resume.setUser(user);
        resume.setTitle("Test Resume " + suffix);
        resume.setFileName("resume.txt");
        resume.setExtractedText("B.Tech CS 2026 fresher skilled in Java, Spring Boot, SQL.");
        resume = resumeRepository.save(resume);

        JobFinderProfile profile = new JobFinderProfile();
        profile.setUser(user);
        profile.setResume(resume);
        profile.setEducationSummary("B.Tech CS 2026");
        profile.setSkillsJson("[\"Java\",\"Spring Boot\",\"SQL\"]");
        profile.setInferredRolesJson("[\"Java Developer\"]");
        profile.setRoleCategoriesJson("[\"SOFTWARE\"]");
        profile.setExperienceYears(BigDecimal.ZERO);
        profile.setExperienceLevel("FRESHER");
        profile.setPreferIndia(true);
        profile.setPreferRemoteWorldwide(true);
        profile = profileRepository.save(profile);

        return new Fixture(user, resume, profile);
    }

    private JobFinderService buildService(List<JobSourceAdapter> adapters, JobFinderProperties props) {
        return new JobFinderService(
                profileRepository,
                listingRepository,
                actionRepository,
                resumeRepository,
                aiCareerService,
                jobApplicationService,
                currentUserService,
                adapters,
                freshnessEvaluator,
                strictFilterService,
                matchingService,
                props,
                objectMapper,
                clock,
                transactionManager
        );
    }

    private NormalizedListingDraft sampleDraft(String source, String id, String company, String title) {
        return new NormalizedListingDraft(
                source,
                source + " Attribution",
                id,
                title,
                company,
                "Bengaluru, India",
                "HYBRID",
                true,
                false,
                null,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                "FRESHER",
                "SOFTWARE",
                "B.Tech CS",
                "8-12 LPA",
                List.of("Java", "Spring Boot"),
                "Entry-level backend role.",
                "https://example.com/" + id,
                "https://example.com/" + id,
                LocalDateTime.now(clock).minusDays(1),
                LocalDateTime.now(clock).plusDays(15),
                Boolean.TRUE
        );
    }

    @Test
    void staleCacheReturnsImmediatelyWithoutCallingAdaptersOrMutatingManagedEntity() {
        Fixture f = createUserFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        // Seed stale listing (fetched 2 days ago, expired deadline while stored status is still OPEN)
        listingRepository.deleteAll();
        JobListing stale = new JobListing();
        stale.setDedupKey("stale-key-1");
        stale.setSourceName("FAST");
        stale.setSourceAttribution("Fast Source");
        stale.setSourceJobId("stale-1");
        stale.setTitle("Junior Java Developer");
        stale.setCompany("StaleCorp");
        stale.setLocation("Bengaluru, India");
        stale.setRemoteType("HYBRID");
        stale.setIndiaEligible(true);
        stale.setWorldwideRemote(false);
        stale.setExperienceLevel("FRESHER");
        stale.setRoleCategory("SOFTWARE");
        stale.setRequiredSkillsJson("[\"Java\"]");
        stale.setDescriptionSnippet("Cached fresher role");
        stale.setApplyUrl("https://example.com/stale-1");
        stale.setPostedAt(LocalDateTime.now(clock).minusDays(3));
        stale.setDeadlineAt(LocalDateTime.now(clock).minusDays(1));
        stale.setSourceReportedActive(Boolean.TRUE);
        stale.setAvailabilityStatus(AvailabilityStatus.OPEN);
        stale.setFetchedAt(LocalDateTime.now(clock).minusHours(48));
        stale.setLastVerifiedAt(LocalDateTime.now(clock).minusHours(48));
        stale = listingRepository.save(stale);

        JobSourceAdapter failingIfCalled = new JobSourceAdapter() {
            @Override public String sourceName() { return "FAST"; }
            @Override public String attribution() { return "Fast Source"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                throw new AssertionError("Adapter must NOT be called when cached listings exist and refresh=false");
            }
        };

        JobFinderProperties props = new JobFinderProperties();
        props.setCacheTtlMinutes(180);
        JobFinderService service = buildService(List.of(failingIfCalled), props);

        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, false, "EXPIRED", null, "RECOMMENDED"
        ));

        assertThat(res.listings()).hasSize(1);
        assertThat(res.listings().get(0).company()).isEqualTo("StaleCorp");
        assertThat(res.listings().get(0).availabilityStatus()).isEqualTo(AvailabilityStatus.CLOSED);
        assertThat(res.sourceStatuses().get(0).message()).contains("Using cached listings");
        assertThat(res.sourceStatuses().get(0).message()).contains("Refresh Live Listings");

        // Confirm read path did NOT dirty-flush the stored DB entity
        JobListing reloaded = listingRepository.findById(stale.getId()).orElseThrow();
        assertThat(reloaded.getAvailabilityStatus()).isEqualTo(AvailabilityStatus.OPEN);
    }

    @Test
    void overallRefreshDeadlinePreservesHealthySourceCancelsSlowSourceAndSingleFlightBlocksDuplicates() throws Exception {
        Fixture f = createUserFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        // Seed one cached row so concurrent refresh returns cached data immediately instead of empty
        JobListing seed = new JobListing();
        seed.setDedupKey("seed-key-1");
        seed.setSourceName("SEED");
        seed.setSourceAttribution("Seed Source");
        seed.setSourceJobId("seed-1");
        seed.setTitle("Graduate Engineer Trainee");
        seed.setCompany("SeedCorp");
        seed.setLocation("India");
        seed.setRemoteType("ONSITE");
        seed.setIndiaEligible(true);
        seed.setWorldwideRemote(false);
        seed.setExperienceLevel("FRESHER");
        seed.setRoleCategory("SOFTWARE");
        seed.setRequiredSkillsJson("[\"Java\"]");
        seed.setApplyUrl("https://example.com/seed-1");
        seed.setAvailabilityStatus(AvailabilityStatus.OPEN);
        seed.setSourceReportedActive(Boolean.TRUE);
        seed.setFetchedAt(LocalDateTime.now(clock));
        seed.setLastVerifiedAt(LocalDateTime.now(clock));
        listingRepository.save(seed);

        CountDownLatch slowEntered = new CountDownLatch(1);
        AtomicInteger fastCalls = new AtomicInteger(0);

        JobSourceAdapter fastAdapter = new JobSourceAdapter() {
            @Override public String sourceName() { return "FAST"; }
            @Override public String attribution() { return "Fast Source"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                fastCalls.incrementAndGet();
                // Include intra-batch duplicate to verify bulk upsert deduplication
                NormalizedListingDraft d1 = sampleDraft("FAST", "f-1", "FastCorp", "Junior Java Developer");
                NormalizedListingDraft dDup = sampleDraft("FAST", "f-1-dup", "FastCorp", "Junior Java Developer");
                return new SourceFetchOutcome("FAST", "Fast Source", true, true, "OK", List.of(d1, dDup));
            }
        };

        JobSourceAdapter slowAdapter = new JobSourceAdapter() {
            @Override public String sourceName() { return "SLOW"; }
            @Override public String attribution() { return "Slow Source"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                slowEntered.countDown();
                try {
                    Thread.sleep(15_000L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                return new SourceFetchOutcome("SLOW", "Slow Source", true, true, "Too late", List.of());
            }
        };

        JobFinderProperties props = new JobFinderProperties();
        props.setOverallRefreshTimeoutMs(5000);
        props.setAdapterTimeoutMs(5000);
        props.setMaxConcurrency(2);
        JobFinderService service = buildService(List.of(fastAdapter, slowAdapter), props);

        JobFinderDtos.SearchRequest refreshReq = new JobFinderDtos.SearchRequest(
                f.resume().getId(), true, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        );

        long startNs = System.nanoTime();
        CompletableFuture<JobFinderDtos.SearchResponse> firstFuture =
                CompletableFuture.supplyAsync(() -> service.search(refreshReq));

        assertThat(slowEntered.await(3, TimeUnit.SECONDS)).isTrue();

        // While first live refresh is running, second refresh=true must return cached immediately without stacking
        long secondStart = System.nanoTime();
        JobFinderDtos.SearchResponse secondRes = service.search(refreshReq);
        long secondMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - secondStart);
        assertThat(secondMs).isLessThan(1500L);
        assertThat(secondRes.sourceStatuses())
                .allMatch(s -> s.message().contains("already in progress"));

        JobFinderDtos.SearchResponse firstRes = firstFuture.get(8, TimeUnit.SECONDS);
        long totalFirstMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
        assertThat(totalFirstMs).isLessThan(7500L);
        assertThat(fastCalls.get()).isEqualTo(1);
        assertThat(firstRes.listings().stream().map(JobFinderDtos.JobRecommendationItem::company))
                .contains("FastCorp", "SeedCorp");
        assertThat(firstRes.sourceStatuses())
                .anyMatch(s -> s.sourceName().equals("FAST") && s.succeeded() && s.fetchedCount() == 2)
                .anyMatch(s -> s.sourceName().equals("SLOW") && !s.succeeded());
    }

    @Test
    void concurrentSourceHelperIsolatesTimedOutBoardAndRespectsOverallBatchDeadline() {
        long startNs = System.nanoTime();
        ConcurrentSourceHelper.BatchResult result = ConcurrentSourceHelper.executeBatch(
                List.of("slow-1", "fast-1", "fast-2", "fast-3"),
                2,
                2000L,
                3200L,
                key -> {
                    if ("slow-1".equals(key)) {
                        try {
                            Thread.sleep(10_000L);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                        }
                        return List.of();
                    }
                    return List.of(sampleDraft("GH", key, "Co-" + key, "Software Engineer"));
                }
        );
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);

        assertThat(elapsedMs).isLessThan(4500L);
        assertThat(result.succeededCount()).isEqualTo(3);
        assertThat(result.failedCount()).isEqualTo(0);
        assertThat(result.timedOutCount()).isEqualTo(1);
        assertThat(result.timedOutKeys()).containsExactly("slow-1");
        assertThat(result.listings()).hasSize(3);
        assertThat(result.diagnosticSummary()).contains("slow-1");
    }

    @Test
    void zeroRegexWordBoundaryMatchingPreservesExactPrecision() {
        assertThat(JobNormalizerSupport.containsExactSkill("embedded c firmware on arm stm32 with git", "C")).isTrue();
        assertThat(JobNormalizerSupport.containsExactSkill("modern c++ and c# services", "C")).isFalse();
        assertThat(JobNormalizerSupport.containsExactSkill("modern c++ and c# services", "C++")).isTrue();
        assertThat(JobNormalizerSupport.containsExactSkill("modern c++ and c# services", "C#")).isTrue();
        assertThat(JobNormalizerSupport.containsExactSkill("digital farm alarm analytics", "ARM")).isFalse();
        assertThat(JobNormalizerSupport.containsExactSkill("legitimate software engineering", "Git")).isFalse();
        assertThat(StrictJobFilterService.containsWholeWord("Associate JavaScript Developer", "java")).isFalse();
        assertThat(StrictJobFilterService.containsWholeWord("Junior Java Developer", "java")).isTrue();
    }

    @Test
    void oversizedLocationRestrictionNoteIsTruncatedCleanlyDuringBulkUpsert() {
        Fixture f = createUserFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        String longNote = "Location restricted to United States, Canada, United Kingdom, Germany, France, Netherlands, Ireland, Spain, Italy, Poland, Sweden, Norway, Denmark, Finland, Switzerland, Austria, Belgium, Portugal, Australia, New Zealand, Singapore, Japan, South Korea, Brazil, Mexico, Argentina, Colombia, Chile";
        NormalizedListingDraft oversized = new NormalizedListingDraft(
                "HIMALAYAS", "Himalayas", "him-long-1",
                "Junior Software Engineer", "WideCorp", longNote, "REMOTE",
                false, false, longNote, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                "B.Tech CS", null, List.of("Java"), "Remote role with long note",
                "https://example.com/him-1", "https://example.com/him-1",
                LocalDateTime.now(clock), null, Boolean.TRUE
        );

        JobSourceAdapter adapter = new JobSourceAdapter() {
            @Override public String sourceName() { return "HIMALAYAS"; }
            @Override public String attribution() { return "Himalayas"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                return new SourceFetchOutcome("HIMALAYAS", "Himalayas", true, true, "OK", List.of(oversized));
            }
        };

        JobFinderProperties props = new JobFinderProperties();
        JobFinderService service = buildService(List.of(adapter), props);

        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), true, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, true, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.sourceStatuses()).anyMatch(s -> s.sourceName().equals("HIMALAYAS") && s.succeeded());
        assertThat(res.listings()).anyMatch(l -> l.company().equals("WideCorp")
                && l.locationRestrictionNote().length() == 255
                && l.location().length() == 220);
    }

    private JobListing seedOpenListing(String source, String sourceJobId, String dedupKey, String company, String title) {
        JobListing row = new JobListing();
        row.setDedupKey(dedupKey);
        row.setSourceName(source);
        row.setSourceAttribution(source + " Attribution");
        row.setSourceJobId(sourceJobId);
        row.setTitle(title);
        row.setCompany(company);
        row.setLocation("Bengaluru, India");
        row.setRemoteType("HYBRID");
        row.setIndiaEligible(true);
        row.setWorldwideRemote(false);
        row.setExperienceLevel("FRESHER");
        row.setRoleCategory("SOFTWARE");
        row.setRequiredSkillsJson("[\"Java\"]");
        row.setApplyUrl("https://example.com/" + dedupKey);
        row.setSourceReportedActive(Boolean.TRUE);
        row.setAvailabilityStatus(AvailabilityStatus.OPEN);
        row.setFetchedAt(LocalDateTime.now(clock).minusHours(4));
        row.setLastVerifiedAt(LocalDateTime.now(clock).minusHours(4));
        return listingRepository.save(row);
    }

    @Test
    void partialBoardRefreshPreservesTimedOutAndUnrequestedBoardsAndReconcilesOnlyCompleteBoards() {
        Fixture f = createUserFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        JobListing completeKeep = seedOpenListing("GREENHOUSE", "complete-board:1", "gh-c-1", "CompleteCo", "Java Developer");
        JobListing completeGone = seedOpenListing("GREENHOUSE", "complete-board:2", "gh-c-2", "CompleteCo", "Backend Trainee");
        JobListing timedOutKeep = seedOpenListing("GREENHOUSE", "timeout-board:99", "gh-t-99", "Cloudflare", "Systems Engineer");
        JobListing legacyKeep = seedOpenListing("GREENHOUSE", "legacy-board:50", "gh-l-50", "LegacyCo", "Graduate Engineer");

        NormalizedListingDraft refreshedKeep = sampleDraft("GREENHOUSE", "complete-board:1", "CompleteCo", "Java Developer");

        JobSourceAdapter partialGh = new JobSourceAdapter() {
            @Override public String sourceName() { return "GREENHOUSE"; }
            @Override public String attribution() { return "Greenhouse Public Job Boards"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                return new SourceFetchOutcome(
                        "GREENHOUSE",
                        "Greenhouse Public Job Boards",
                        true,
                        true,
                        "Fetched 1 active ATS postings from 1 complete board(s) (1 timed out, 0 failed; cached listings preserved)",
                        List.of(refreshedKeep),
                        1200L,
                        0,
                        "timeout-board: Timed out after 18000ms",
                        SourceFetchOutcome.FetchStatus.PARTIAL,
                        1,
                        java.util.Set.of("complete-board"),
                        true
                );
            }
            @Override public Boolean recheckListingAvailability(String sourceJobId) {
                return "complete-board:2".equals(sourceJobId) ? Boolean.FALSE : Boolean.TRUE;
            }
        };

        JobFinderService service = buildService(List.of(partialGh), new JobFinderProperties());
        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), true, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, true, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.sourceStatuses())
                .anyMatch(s -> s.sourceName().equals("GREENHOUSE")
                        && s.succeeded()
                        && "PARTIAL".equals(s.fetchStatus())
                        && s.timedOutSubSources() == 1);

        assertThat(listingRepository.findById(completeKeep.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.OPEN);
        assertThat(listingRepository.findById(completeGone.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.CLOSED);
        assertThat(listingRepository.findById(timedOutKeep.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.OPEN);
        assertThat(listingRepository.findById(legacyKeep.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.OPEN);
    }

    @Test
    void nonScopedPartialFeedAndTimedOutSourceNeverCloseCachedListings() {
        Fixture f = createUserFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        JobListing arbCached = seedOpenListing("ARBEITNOW", "arb-1", "arb-key-1", "ArbCo", "Junior Engineer");
        JobListing levCached = seedOpenListing("LEVER", "palantir:1", "lev-key-1", "Palantir", "Software Engineer");

        JobSourceAdapter partialArb = new JobSourceAdapter() {
            @Override public String sourceName() { return "ARBEITNOW"; }
            @Override public String attribution() { return "Arbeitnow"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                return new SourceFetchOutcome(
                        "ARBEITNOW", "Arbeitnow", true, true, "Partial page fetch",
                        List.of(sampleDraft("ARBEITNOW", "arb-2", "ArbCo2", "Backend Engineer")),
                        900L, 1, "page 2 failed",
                        SourceFetchOutcome.FetchStatus.PARTIAL, 0, java.util.Set.of(), false
                );
            }
        };

        JobSourceAdapter timedOutLever = new JobSourceAdapter() {
            @Override public String sourceName() { return "LEVER"; }
            @Override public String attribution() { return "Lever"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                return new SourceFetchOutcome(
                        "LEVER", "Lever", true, false, "Timed out",
                        List.of(), 18000L, 0, "Timed out after 18000ms",
                        SourceFetchOutcome.FetchStatus.TIMED_OUT, 1, java.util.Set.of(), true
                );
            }
        };

        JobFinderService service = buildService(List.of(partialArb, timedOutLever), new JobFinderProperties());
        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), true, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, true, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.sourceStatuses())
                .anyMatch(s -> s.sourceName().equals("ARBEITNOW") && "PARTIAL".equals(s.fetchStatus()))
                .anyMatch(s -> s.sourceName().equals("LEVER") && "TIMED_OUT".equals(s.fetchStatus()) && s.timedOutSubSources() == 1);
        assertThat(listingRepository.findById(arbCached.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.OPEN);
        assertThat(listingRepository.findById(levCached.getId()).orElseThrow().getAvailabilityStatus())
                .isEqualTo(AvailabilityStatus.OPEN);
    }

    @Test
    void concurrentSourceHelperDistinguishesTimeoutFromNonTimeoutFailure() {
        ConcurrentSourceHelper.BatchResult result = ConcurrentSourceHelper.executeBatch(
                List.of("ok", "err", "slow"),
                3,
                2000L,
                2500L,
                key -> {
                    if ("err".equals(key)) {
                        throw new IllegalStateException("HTTP 500 server error");
                    }
                    if ("slow".equals(key)) {
                        try {
                            Thread.sleep(10_000L);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                        }
                        return List.of();
                    }
                    return List.of(sampleDraft("GH", key, "OkCo", "Engineer"));
                }
        );

        assertThat(result.succeededKeys()).containsExactly("ok");
        assertThat(result.failedKeys()).containsExactly("err");
        assertThat(result.timedOutKeys()).containsExactly("slow");
        assertThat(result.succeededCount()).isEqualTo(1);
        assertThat(result.failedCount()).isEqualTo(1);
        assertThat(result.timedOutCount()).isEqualTo(1);
    }

    @Test
    void smartRecruitersMarksTruncatedPaginationCompanyPartialAndCompleteCompanyComplete() {
        org.springframework.web.client.RestClient.Builder builder = org.springframework.web.client.RestClient.builder();
        org.springframework.test.web.client.MockRestServiceServer server =
                org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setVerifiedRegistryEnabled(false);
        props.setSmartrecruitersCompanies(List.of("FullCo", "PartialCo"));
        props.setBoardConcurrency(1);
        props.setSmartrecruitersIndiaMaxPages(1);

        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://api.smartrecruiters.com/v1/companies/FullCo/postings?limit=100&offset=0&country=in"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {
                          "totalFound": 1,
                          "content": [
                            { "id": "1", "name": "Junior Engineer", "company": { "name": "FullCo" }, "location": { "city": "Bengaluru", "country": "in" } }
                          ]
                        }
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://api.smartrecruiters.com/v1/companies/FullCo/postings?limit=100&offset=0"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {
                          "totalFound": 1,
                          "content": [
                            { "id": "1", "name": "Junior Engineer", "company": { "name": "FullCo" }, "location": { "city": "Bengaluru", "country": "in" } }
                          ]
                        }
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://api.smartrecruiters.com/v1/companies/PartialCo/postings?limit=100&offset=0&country=in"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {
                          "totalFound": 1,
                          "content": [
                            { "id": "2", "name": "Graduate Analyst", "company": { "name": "PartialCo" }, "location": { "city": "Pune", "country": "in" } }
                          ]
                        }
                        """, org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://api.smartrecruiters.com/v1/companies/PartialCo/postings?limit=100&offset=0"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                        {
                          "totalFound": 150,
                          "content": [
                            { "id": "2", "name": "Graduate Analyst", "company": { "name": "PartialCo" }, "location": { "city": "Pune", "country": "in" } }
                          ]
                        }
                        """, org.springframework.http.MediaType.APPLICATION_JSON));

        com.careerpilot.jobfinder.source.SmartRecruitersSourceAdapter adapter =
                new com.careerpilot.jobfinder.source.SmartRecruitersSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.fetchStatus()).isEqualTo(SourceFetchOutcome.FetchStatus.PARTIAL);
        assertThat(outcome.completeSubSources()).containsExactly("fullco");
        assertThat(outcome.subSourceScoped()).isTrue();
    }
}
