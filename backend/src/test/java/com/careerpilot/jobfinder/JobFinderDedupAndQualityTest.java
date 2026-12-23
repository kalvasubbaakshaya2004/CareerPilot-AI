package com.careerpilot.jobfinder;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.job.JobApplicationService;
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
import org.junit.jupiter.api.AfterEach;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class JobFinderDedupAndQualityTest {

    @Autowired private JobFinderProfileRepository profileRepository;
    @Autowired private JobListingRepository listingRepository;
    @Autowired private JobUserActionRepository actionRepository;
    @Autowired private ResumeRepository resumeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private JobApplicationService jobApplicationService;
    @Autowired private JobFreshnessEvaluator freshnessEvaluator;
    @Autowired private StrictJobFilterService strictFilterService;
    @Autowired private JobMatchingService matchingService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private Clock clock;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockBean private AiCareerService aiCareerService;
    @MockBean private CurrentUserService currentUserService;

    private record Fixture(User user, Resume resume, JobFinderProfile profile) {}

    private Fixture createFresherFixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setFullName("Fresher Quality User");
        user.setEmail("fq." + suffix + "@example.com");
        user.setPasswordHash("bcrypt-placeholder");
        user.setRole("USER");
        user = userRepository.save(user);

        Resume resume = new Resume();
        resume.setUser(user);
        resume.setTitle("ECE Java 2026 CV");
        resume.setFileName("resume.pdf");
        resume.setExtractedText("B.Tech ECE 2026. Skills: Java, SQL, Python. Internship: Backend Intern. Project: REST API.");
        resume = resumeRepository.save(resume);

        JobFinderProfile profile = new JobFinderProfile();
        profile.setUser(user);
        profile.setResume(resume);
        profile.setEducationSummary("B.Tech Electronics & Communication Engineering (Class of 2026)");
        profile.setSkillsJson("[\"Java\",\"SQL\",\"Python\"]");
        profile.setInternshipsJson("[\"Backend Intern (6 months)\"]");
        profile.setProjectsJson("[\"E-Commerce REST API\"]");
        profile.setExperienceYears(BigDecimal.ZERO);
        profile.setExperienceLevel("FRESHER");
        profile.setInferredRolesJson("[\"Java Developer\",\"Software Engineer\"]");
        profile.setRoleCategoriesJson("[\"SOFTWARE\"]");
        profile.setPreferIndia(true);
        profile.setPreferRemoteWorldwide(true);
        profile = profileRepository.save(profile);

        return new Fixture(user, resume, profile);
    }

    private JobFinderService buildService(List<JobSourceAdapter> adapters) {
        return new JobFinderService(
                profileRepository, listingRepository, actionRepository, resumeRepository,
                aiCareerService, jobApplicationService, currentUserService, adapters,
                freshnessEvaluator, strictFilterService, matchingService,
                new JobFinderProperties(), objectMapper, clock, transactionManager
        );
    }

    @AfterEach
    void cleanupSharedH2() {
        actionRepository.deleteAll();
        listingRepository.deleteAll();
    }

    @Test
    void canonicalizeUrlPreservesJobIdsAndStripsTrackingParams() {
        String a = JobNormalizerSupport.canonicalizeUrl(
                "https://DATABRICKS.com/company/careers/open-positions/job/?utm_source=linkedin&gh_jid=4513122002&ref=abc#apply"
        );
        String b = JobNormalizerSupport.canonicalizeUrl(
                "https://databricks.com/company/careers/open-positions/job?gh_jid=4513122002"
        );
        String c = JobNormalizerSupport.canonicalizeUrl(
                "https://databricks.com/company/careers/open-positions/job?gh_jid=9999999999"
        );
        assertThat(a).isEqualTo(b);
        assertThat(a).isNotEqualTo(c);
        assertThat(a).contains("gh_jid=4513122002");
    }

    @Test
    void extractGraduationYearParsesBatchAndEducationContext() {
        assertThat(JobNormalizerSupport.extractGraduationYear("B.Tech ECE, NIT Trichy (2026)")).isEqualTo(2026);
        assertThat(JobNormalizerSupport.extractGraduationYear("B.E. CS, Class of 2025")).isEqualTo(2025);
        assertThat(JobNormalizerSupport.extractGraduationYear("")).isNull();
    }

    @Test
    void upsertUpdatesExistingSourceJobIdOnRenameAndPreservesDistinctJobsWithSameTitle() {
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);

        NormalizedListingDraft glV1 = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse", "gitlab:8987324002",
                "Staff Product Manager, Authentication", "Gitlab", "Remote, UK", "REMOTE",
                false, false, "UK", null, null, "SENIOR", "OTHER", null, null,
                List.of(), "v1", "https://boards.greenhouse.io/gitlab/jobs/8987324002",
                "https://boards.greenhouse.io/gitlab/jobs/8987324002", now.minusDays(2), null, Boolean.TRUE
        );
        NormalizedListingDraft db1 = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse", "databricks:6117756002",
                "Solutions Architect", "Databricks", "United States", "ONSITE",
                false, false, "US", null, null, "MID", "SOFTWARE", null, null,
                List.of("SQL"), "role 1", "https://databricks.com/company/careers/open-positions/job?gh_jid=6117756002",
                "https://databricks.com/company/careers/open-positions/job?gh_jid=6117756002", now, null, Boolean.TRUE
        );
        NormalizedListingDraft db2 = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse", "databricks:6328361002",
                "Solutions Architect", "Databricks", "United States", "ONSITE",
                false, false, "US", null, null, "MID", "SOFTWARE", null, null,
                List.of("SQL"), "role 2", "https://databricks.com/company/careers/open-positions/job?gh_jid=6328361002",
                "https://databricks.com/company/careers/open-positions/job?gh_jid=6328361002", now, null, Boolean.TRUE
        );
        NormalizedListingDraft glV2 = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse", "gitlab:8987324002",
                "Senior Product Manager, Authentication", "GitLab", "Remote, United Kingdom", "REMOTE",
                false, false, "UK", null, null, "SENIOR", "OTHER", null, null,
                List.of(), "v2 renamed", "https://boards.greenhouse.io/gitlab/jobs/8987324002?utm_source=gh",
                "https://boards.greenhouse.io/gitlab/jobs/8987324002", now, null, Boolean.TRUE
        );

        @SuppressWarnings("unchecked")
        final List<NormalizedListingDraft>[] payload = new List[]{List.of(glV1, db1, db2)};
        JobSourceAdapter adapter = new JobSourceAdapter() {
            @Override public String sourceName() { return "GREENHOUSE"; }
            @Override public String attribution() { return "Greenhouse"; }
            @Override public boolean isEnabled() { return true; }
            @Override public SourceFetchOutcome fetchListings(List<String> roleQueries) {
                return new SourceFetchOutcome(
                        "GREENHOUSE", "Greenhouse", true, true, "OK", payload[0],
                        100L, 0, null, SourceFetchOutcome.FetchStatus.COMPLETE, 0,
                        java.util.Set.of("gitlab", "databricks"), true
                );
            }
        };

        JobFinderService service = buildService(List.of(adapter));
        JobFinderDtos.SearchRequest req = new JobFinderDtos.SearchRequest(
                f.resume().getId(), true, "ALL", "ALL", null, false,
                null, null, "ALL", "ALL", false, true, "RECOMMENDED", null, "RECOMMENDED"
        );

        service.search(req);
        assertThat(listingRepository.count()).isEqualTo(3);

        payload[0] = List.of(glV2, db1, db2);
        JobFinderDtos.SearchResponse second = service.search(req);

        assertThat(listingRepository.count()).isEqualTo(3);
        assertThat(second.listings()).hasSize(3);
        assertThat(second.listings())
                .anyMatch(l -> l.title().equals("Senior Product Manager, Authentication") && l.company().equals("GitLab"))
                .noneMatch(l -> l.title().equals("Staff Product Manager, Authentication"));
    }

    @Test
    void searchDeduplicatesHistoricalDuplicatesAndPreservesSavedTrackerState() {
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);

        JobListing oldDup = new JobListing();
        oldDup.setDedupKey("legacy|dup-key");
        oldDup.setSourceName("GREENHOUSE");
        oldDup.setSourceAttribution("Greenhouse");
        oldDup.setSourceJobId("acme:555");
        oldDup.setTitle("Junior Java Developer");
        oldDup.setCompany("Acme");
        oldDup.setLocation("Bengaluru, India");
        oldDup.setRemoteType("HYBRID");
        oldDup.setIndiaEligible(true);
        oldDup.setExperienceLevel("FRESHER");
        oldDup.setRoleCategory("SOFTWARE");
        oldDup.setRequiredSkillsJson("[\"Java\"]");
        oldDup.setApplyUrl("https://boards.greenhouse.io/acme/jobs/555");
        oldDup.setSourceReportedActive(Boolean.FALSE);
        oldDup.setAvailabilityStatus(AvailabilityStatus.CLOSED);
        oldDup.setFetchedAt(now.minusDays(5));
        oldDup.setLastVerifiedAt(now.minusDays(5));
        oldDup = listingRepository.save(oldDup);

        JobUserAction savedAction = new JobUserAction();
        savedAction.setUser(f.user());
        savedAction.setListing(oldDup);
        savedAction.setActionStatus(UserActionStatus.SAVED);
        savedAction.setTrackerJobId(777L);
        actionRepository.save(savedAction);

        JobListing newCanonical = new JobListing();
        newCanonical.setDedupKey("acme|junior-java-developer|india");
        newCanonical.setSourceName("GREENHOUSE");
        newCanonical.setSourceAttribution("Greenhouse");
        newCanonical.setSourceJobId("acme:555");
        newCanonical.setTitle("Junior Java Developer");
        newCanonical.setCompany("Acme");
        newCanonical.setLocation("Bengaluru, India");
        newCanonical.setRemoteType("HYBRID");
        newCanonical.setIndiaEligible(true);
        newCanonical.setExperienceLevel("FRESHER");
        newCanonical.setRoleCategory("SOFTWARE");
        newCanonical.setRequiredSkillsJson("[\"Java\",\"SQL\"]");
        newCanonical.setDescriptionSnippet("Entry-level Java developer opening.");
        newCanonical.setApplyUrl("https://boards.greenhouse.io/acme/jobs/555");
        newCanonical.setSourceReportedActive(Boolean.TRUE);
        newCanonical.setAvailabilityStatus(AvailabilityStatus.OPEN);
        newCanonical.setFetchedAt(now);
        newCanonical.setLastVerifiedAt(now);
        listingRepository.save(newCanonical);

        JobFinderService service = buildService(List.of());
        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "ALL", "FRESHER", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.listings()).hasSize(1);
        JobFinderDtos.JobRecommendationItem winner = res.listings().get(0);
        assertThat(winner.availabilityStatus()).isEqualTo(AvailabilityStatus.OPEN);
        assertThat(winner.userAction()).isEqualTo(UserActionStatus.SAVED);
        assertThat(winner.trackerJobId()).isEqualTo(777L);
        assertThat(res.counts().saved()).isEqualTo(1);
        assertThat(res.counts().expired()).isEqualTo(0);
    }

    @Test
    void recommendationQualityCapsKeywordOnlyMismatchAndExcludesMandatoryExperienceExceedingFresherProfile() {
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);

        JobListing salesWithSqlKeyword = new JobListing();
        salesWithSqlKeyword.setDedupKey("sales-sql-india");
        salesWithSqlKeyword.setSourceName("GREENHOUSE");
        salesWithSqlKeyword.setSourceAttribution("Greenhouse");
        salesWithSqlKeyword.setSourceJobId("sales:1");
        salesWithSqlKeyword.setTitle("Enterprise Account Executive");
        salesWithSqlKeyword.setCompany("QuotaCorp");
        salesWithSqlKeyword.setLocation("Mumbai, India");
        salesWithSqlKeyword.setRemoteType("HYBRID");
        salesWithSqlKeyword.setIndiaEligible(true);
        salesWithSqlKeyword.setExperienceLevel("FRESHER");
        salesWithSqlKeyword.setRoleCategory("OTHER");
        salesWithSqlKeyword.setEducationRequirement("Bachelor's degree");
        salesWithSqlKeyword.setRequiredSkillsJson("[\"SQL\",\"Python\"]");
        salesWithSqlKeyword.setDescriptionSnippet("Enterprise quota-carrying sales role using SQL and Python dashboards.");
        salesWithSqlKeyword.setApplyUrl("https://example.com/sales-1");
        salesWithSqlKeyword.setSourceReportedActive(Boolean.TRUE);
        salesWithSqlKeyword.setAvailabilityStatus(AvailabilityStatus.OPEN);
        salesWithSqlKeyword.setPostedAt(now);
        salesWithSqlKeyword.setFetchedAt(now);
        salesWithSqlKeyword.setLastVerifiedAt(now);
        listingRepository.save(salesWithSqlKeyword);

        JobListing mandatoryTwoYrJunior = new JobListing();
        mandatoryTwoYrJunior.setDedupKey("jr-2yr-india");
        mandatoryTwoYrJunior.setSourceName("GREENHOUSE");
        mandatoryTwoYrJunior.setSourceAttribution("Greenhouse");
        mandatoryTwoYrJunior.setSourceJobId("dev:2");
        mandatoryTwoYrJunior.setTitle("Junior Java Developer");
        mandatoryTwoYrJunior.setCompany("TwoYrCorp");
        mandatoryTwoYrJunior.setLocation("Bengaluru, India");
        mandatoryTwoYrJunior.setRemoteType("HYBRID");
        mandatoryTwoYrJunior.setIndiaEligible(true);
        mandatoryTwoYrJunior.setExperienceMinYears(BigDecimal.valueOf(2));
        mandatoryTwoYrJunior.setExperienceMaxYears(BigDecimal.valueOf(3));
        mandatoryTwoYrJunior.setExperienceLevel("JUNIOR");
        mandatoryTwoYrJunior.setRoleCategory("SOFTWARE");
        mandatoryTwoYrJunior.setRequiredSkillsJson("[\"Java\",\"SQL\"]");
        mandatoryTwoYrJunior.setApplyUrl("https://example.com/dev-2");
        mandatoryTwoYrJunior.setSourceReportedActive(Boolean.TRUE);
        mandatoryTwoYrJunior.setAvailabilityStatus(AvailabilityStatus.OPEN);
        mandatoryTwoYrJunior.setPostedAt(now);
        mandatoryTwoYrJunior.setFetchedAt(now);
        mandatoryTwoYrJunior.setLastVerifiedAt(now);
        listingRepository.save(mandatoryTwoYrJunior);

        JobListing fresherGrad2026 = new JobListing();
        fresherGrad2026.setDedupKey("grad-2026-india");
        fresherGrad2026.setSourceName("GREENHOUSE");
        fresherGrad2026.setSourceAttribution("Greenhouse");
        fresherGrad2026.setSourceJobId("dev:3");
        fresherGrad2026.setTitle("Graduate Java Developer 2026");
        fresherGrad2026.setCompany("FreshTech");
        fresherGrad2026.setLocation("Hyderabad, India");
        fresherGrad2026.setRemoteType("HYBRID");
        fresherGrad2026.setIndiaEligible(true);
        fresherGrad2026.setExperienceMinYears(BigDecimal.ZERO);
        fresherGrad2026.setExperienceMaxYears(BigDecimal.ONE);
        fresherGrad2026.setExperienceLevel("FRESHER");
        fresherGrad2026.setRoleCategory("SOFTWARE");
        fresherGrad2026.setEducationRequirement("B.Tech CS / ECE");
        fresherGrad2026.setRequiredSkillsJson("[\"Java\",\"SQL\"]");
        fresherGrad2026.setDescriptionSnippet("Hiring 2026 graduates for Java & SQL backend engineering.");
        fresherGrad2026.setApplyUrl("https://example.com/dev-3");
        fresherGrad2026.setSourceReportedActive(Boolean.TRUE);
        fresherGrad2026.setAvailabilityStatus(AvailabilityStatus.OPEN);
        fresherGrad2026.setPostedAt(now.minusDays(2));
        fresherGrad2026.setFetchedAt(now);
        fresherGrad2026.setLastVerifiedAt(now);
        listingRepository.save(fresherGrad2026);

        JobFinderService service = buildService(List.of());

        // In default JUNIOR filter for 0-year fresher, mandatory 2+ yr role must be EXCLUDED
        JobFinderDtos.SearchResponse juniorRes = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));
        assertThat(juniorRes.listings()).extracting(JobFinderDtos.JobRecommendationItem::company)
                .doesNotContain("TwoYrCorp");
        assertThat(juniorRes.listings().get(0).company()).isEqualTo("FreshTech");
        assertThat(juniorRes.listings().get(0).matchScore()).isGreaterThanOrEqualTo(90);
        assertThat(juniorRes.listings().get(0).matchReasons())
                .anyMatch(r -> r.contains("2026"))
                .anyMatch(r -> r.contains("not full-time experience"));

        // Sales role with overlapping SQL/Python keywords must be capped <= 35%
        JobFinderDtos.JobRecommendationItem salesItem = juniorRes.listings().stream()
                .filter(l -> "QuotaCorp".equals(l.company()))
                .findFirst().orElseThrow();
        assertThat(salesItem.matchScore()).isLessThanOrEqualTo(35);
        assertThat(salesItem.missingRequirements())
                .anyMatch(r -> r.toLowerCase().contains("capped at 35%"));

        // Even under explicit ALL filter, TwoYrCorp must be flagged ineligible for 0-year fresher
        JobFinderDtos.SearchResponse allRes = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "ALL", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));
        JobFinderDtos.JobRecommendationItem twoYrItem = allRes.listings().stream()
                .filter(l -> "TwoYrCorp".equals(l.company()))
                .findFirst().orElseThrow();
        assertThat(twoYrItem.eligible()).isFalse();
        assertThat(twoYrItem.eligibilityLabel()).contains("2+ yrs");
        assertThat(allRes.profile().graduationYear()).isEqualTo(2026);
    }

    @Test
    void excludesUnwantedSupportRecruitingAccountingAndLeaderRolesFromDefaultJuniorRecommendations() {
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);

        String[][] unwanted = {
                {"u1", "Technical Support Engineer 2", "Twilio", "SOFTWARE"},
                {"u2", "Recruiter, R&D (APJ)", "GitLab", "OTHER"},
                {"u3", "Accounts Assistant", "Business Financial Group", "SOFTWARE"},
                {"u4", "Artemis AI Data Rater - English (UK)", "Welo Global", "OTHER"},
                {"u5", "Leader, Cybersecurity 2", "Genpact", "SOFTWARE"},
                {"u6", "Business Development Representative", "Ignitvio", "OTHER"},
        };
        for (String[] row : unwanted) {
            JobListing l = new JobListing();
            l.setDedupKey("unwanted-" + row[0]);
            l.setSourceName("GREENHOUSE");
            l.setSourceAttribution("Greenhouse");
            l.setSourceJobId("gh:" + row[0]);
            l.setTitle(row[1]);
            l.setCompany(row[2]);
            l.setLocation("Bengaluru, India");
            l.setRemoteType("HYBRID");
            l.setIndiaEligible(true);
            l.setExperienceLevel("FRESHER");
            l.setRoleCategory(row[3]);
            l.setRequiredSkillsJson("[]");
            l.setApplyUrl("https://example.com/" + row[0]);
            l.setSourceReportedActive(Boolean.TRUE);
            l.setAvailabilityStatus(AvailabilityStatus.OPEN);
            l.setPostedAt(now);
            l.setFetchedAt(now);
            l.setLastVerifiedAt(now);
            listingRepository.save(l);
        }

        JobListing goodSwe = new JobListing();
        goodSwe.setDedupKey("good-swe-newgrad");
        goodSwe.setSourceName("GREENHOUSE");
        goodSwe.setSourceAttribution("Greenhouse");
        goodSwe.setSourceJobId("stripe:100");
        goodSwe.setTitle("Software Engineer, New Grad");
        goodSwe.setCompany("Stripe");
        goodSwe.setLocation("Bengaluru, India");
        goodSwe.setRemoteType("HYBRID");
        goodSwe.setIndiaEligible(true);
        goodSwe.setExperienceMinYears(BigDecimal.ZERO);
        goodSwe.setExperienceLevel("FRESHER");
        goodSwe.setRoleCategory("SOFTWARE");
        goodSwe.setRequiredSkillsJson("[\"Java\",\"SQL\"]");
        goodSwe.setApplyUrl("https://stripe.com/jobs/100");
        goodSwe.setSourceReportedActive(Boolean.TRUE);
        goodSwe.setAvailabilityStatus(AvailabilityStatus.OPEN);
        goodSwe.setPostedAt(now.minusDays(1));
        goodSwe.setFetchedAt(now);
        goodSwe.setLastVerifiedAt(now);
        listingRepository.save(goodSwe);

        assertThat(JobNormalizerSupport.classifyRoleCategory(
                "Accounts Assistant", List.of(), "Work with accounting software and Excel spreadsheets."))
                .isEqualTo("OTHER");
        assertThat(JobNormalizerSupport.classifyRoleCategory(
                "Technical Support Engineer 2", List.of(), "Help customers debug software integrations."))
                .isEqualTo("OTHER");

        JobFinderService service = buildService(List.of());
        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.listings()).extracting(JobFinderDtos.JobRecommendationItem::company)
                .containsExactly("Stripe");
    }

    @Test
    void excludesMarketingContentSalesAccountingInstructionalAndAudioFreelanceUnlessExplicitlyRequested() {
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);

        String[][] nonTech = {
                {"n1", "Digital Marketing Intern", "Rezifi", "OTHER"},
                {"n2", "Fresher Content Writer", "Rezifi", "OTHER"},
                {"n3", "Email Marketing Agency Founder (Remote)", "Arkscale Ventures", "OTHER"},
                {"n4", "Founding GTM (Europe)", "HypeOn AI", "OTHER"},
                {"n5", "Retail Development Specialist", "Continental", "OTHER"},
                {"n6", "Junior Instructional Designer", "TransPerfect", "OTHER"},
                {"n7", "Accounts Receivable (AR) Executive - US Night Shift", "ISHIR", "OTHER"},
                {"n8", "Native British English Speakers - Remote Freelance Audio Project", "Deccan AI", "OTHER"},
                {"n9", "Social Media and Video Intern", "Rezifi", "OTHER"},
                {"n10", "Freelance Transcriptionist - Hindi (India)", "Perle", "OTHER"},
                {"n11", "Product Support Specialist (Bengaluru, India)", "Figma", "OTHER"},
                {"n12", "Accounting Analyst", "Stripe", "OTHER"},
        };
        for (String[] row : nonTech) {
            JobListing l = new JobListing();
            l.setDedupKey("nt-" + row[0]);
            l.setSourceName("GREENHOUSE");
            l.setSourceAttribution("Greenhouse");
            l.setSourceJobId("nt:" + row[0]);
            l.setTitle(row[1]);
            l.setCompany(row[2]);
            l.setLocation("Bengaluru, India");
            l.setRemoteType("HYBRID");
            l.setIndiaEligible(true);
            l.setExperienceLevel("FRESHER");
            l.setRoleCategory(row[3]);
            l.setRequiredSkillsJson("[]");
            l.setApplyUrl("https://example.com/" + row[0]);
            l.setSourceReportedActive(Boolean.TRUE);
            l.setAvailabilityStatus(AvailabilityStatus.OPEN);
            l.setPostedAt(now);
            l.setFetchedAt(now);
            l.setLastVerifiedAt(now);
            listingRepository.save(l);
        }

        // Relevant technical internships, developer, AI/ML, and marketing analytics roles MUST remain
        String[][] keepTech = {
                {"t1", "Software Engineering Intern", "Google", "SOFTWARE"},
                {"t2", "AI/ML Engineering Intern", "OpenLabs", "ANALYTICS"},
                {"t3", "Marketing Analytics Engineer", "MetricCorp", "ANALYTICS"},
        };
        for (String[] row : keepTech) {
            JobListing l = new JobListing();
            l.setDedupKey("kt-" + row[0]);
            l.setSourceName("GREENHOUSE");
            l.setSourceAttribution("Greenhouse");
            l.setSourceJobId("kt:" + row[0]);
            l.setTitle(row[1]);
            l.setCompany(row[2]);
            l.setLocation("Bengaluru, India");
            l.setRemoteType("HYBRID");
            l.setIndiaEligible(true);
            l.setExperienceMinYears(BigDecimal.ZERO);
            l.setExperienceLevel("FRESHER");
            l.setRoleCategory(row[3]);
            l.setRequiredSkillsJson("[\"Python\",\"SQL\"]");
            l.setApplyUrl("https://example.com/" + row[0]);
            l.setSourceReportedActive(Boolean.TRUE);
            l.setAvailabilityStatus(AvailabilityStatus.OPEN);
            l.setPostedAt(now);
            l.setFetchedAt(now);
            l.setLastVerifiedAt(now);
            listingRepository.save(l);
        }

        assertThat(JobNormalizerSupport.isExplicitlyNonTechTitle("digital marketing intern")).isTrue();
        assertThat(JobNormalizerSupport.isExplicitlyNonTechTitle("junior instructional designer")).isTrue();
        assertThat(JobNormalizerSupport.isExplicitlyNonTechTitle("accounts receivable (ar) executive")).isTrue();
        assertThat(JobNormalizerSupport.isExplicitlyNonTechTitle("native british english speakers - remote freelance audio project")).isTrue();
        assertThat(JobNormalizerSupport.isExplicitlyNonTechTitle("software engineering intern")).isFalse();

        JobFinderService service = buildService(List.of());
        JobFinderDtos.SearchResponse defaultRes = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));
        assertThat(defaultRes.listings())
                .extracting(JobFinderDtos.JobRecommendationItem::title)
                .containsExactlyInAnyOrder(
                        "Software Engineering Intern",
                        "AI/ML Engineering Intern",
                        "Marketing Analytics Engineer"
                );

        // Explicit roleQuery overrides default technical exclusion
        JobFinderDtos.SearchResponse explicitRes = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                "Content Writer", null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));
        assertThat(explicitRes.listings())
                .extracting(JobFinderDtos.JobRecommendationItem::title)
                .containsExactly("Fresher Content Writer");

        // Explicit OTHER roleCategory also allows viewing non-tech postings
        JobFinderDtos.SearchResponse otherCatRes = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                null, null, "OTHER", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));
        assertThat(otherCatRes.listings()).hasSize(12);
    }

    @Test
    void normalizesEducationSummaryAndFiltersMalformedSourceTagsFromSkillsAndMatching() {
        assertThat(JobNormalizerSupport.normalizeEducationSummary("B.Tech, ECE, , 2026"))
                .isEqualTo("B.Tech, ECE, 2026");
        assertThat(JobNormalizerSupport.normalizeEducationSummary(" , B.E. , , Computer Science , , , 2025 , "))
                .isEqualTo("B.E., Computer Science, 2025");
        assertThat(JobNormalizerSupport.normalizeEducationSummary("B.Tech, ECE, (), 2026"))
                .isEqualTo("B.Tech, ECE, 2026");
        assertThat(JobNormalizerSupport.normalizeEducationSummary("")).isEmpty();
        assertThat(JobNormalizerSupport.normalizeEducationSummary(null)).isEmpty();

        List<String> noisyTags = List.of(
                "EMEA Engineering",
                "Software Engineering - Industry",
                "Solutions Engineering (EMEA)",
                "BH: Energy & Climate Protection",
                "bachelor's degree",
                "Team Leader",
                "M&A",
                "Data Engineer",
                "Customer Success Management",
                "Marketing Effectiveness & Intelligence",
                "Engineering",
                "Product",
                "java",
                "golang",
                "k8s",
                "react.js",
                "embedded-c"
        );
        List<String> extracted = JobNormalizerSupport.extractSkills(
                "Backend Engineer", noisyTags, "Build services using Spring Boot and PostgreSQL."
        );
        assertThat(extracted)
                .contains("Java", "Go", "Kubernetes", "React", "Embedded C", "Spring Boot", "PostgreSQL")
                .doesNotContain(
                        "EMEA Engineering",
                        "Software Engineering - Industry",
                        "Solutions Engineering (EMEA)",
                        "BH: Energy & Climate Protection",
                        "bachelor's degree",
                        "Team Leader",
                        "M&A",
                        "Data Engineer",
                        "Customer Success Management",
                        "Marketing Effectiveness & Intelligence",
                        "Engineering",
                        "Product"
                );

        // Also ensure historical cached rows with noisy tags are filtered at match time
        Fixture f = createFresherFixture();
        when(currentUserService.requireCurrentUserId()).thenReturn(f.user().getId());
        when(currentUserService.requireCurrentUser()).thenReturn(f.user());

        listingRepository.deleteAll();
        LocalDateTime now = LocalDateTime.now(clock);
        JobListing noisyCached = new JobListing();
        noisyCached.setDedupKey("noisy-cached-1");
        noisyCached.setSourceName("ARBEITNOW");
        noisyCached.setSourceAttribution("Arbeitnow");
        noisyCached.setSourceJobId("ab:noisy1");
        noisyCached.setTitle("Junior Java Engineer");
        noisyCached.setCompany("CleanCorp");
        noisyCached.setLocation("Bengaluru, India");
        noisyCached.setRemoteType("HYBRID");
        noisyCached.setIndiaEligible(true);
        noisyCached.setExperienceLevel("FRESHER");
        noisyCached.setRoleCategory("SOFTWARE");
        noisyCached.setRequiredSkillsJson(
                "[\"Java\",\"EMEA Engineering\",\"bachelor's degree\",\"Software Engineering - Industry\",\"Docker\",\"Team Leader\"]"
        );
        noisyCached.setApplyUrl("https://example.com/noisy1");
        noisyCached.setSourceReportedActive(Boolean.TRUE);
        noisyCached.setAvailabilityStatus(AvailabilityStatus.OPEN);
        noisyCached.setPostedAt(now);
        noisyCached.setFetchedAt(now);
        noisyCached.setLastVerifiedAt(now);
        listingRepository.save(noisyCached);

        JobFinderProfile messyProfile = f.profile();
        messyProfile.setEducationSummary("B.Tech, ECE, , 2026");
        profileRepository.save(messyProfile);

        JobFinderService service = buildService(List.of());
        JobFinderDtos.SearchResponse res = service.search(new JobFinderDtos.SearchRequest(
                f.resume().getId(), false, "INDIA", "JUNIOR", null, false,
                null, null, "ALL", "ALL", false, false, "RECOMMENDED", null, "RECOMMENDED"
        ));

        assertThat(res.profile().educationSummary()).isEqualTo("B.Tech, ECE, 2026");
        assertThat(res.listings()).hasSize(1);
        assertThat(res.listings().get(0).matchedSkills()).containsExactly("Java");
        assertThat(res.listings().get(0).missingSkills()).containsExactly("Docker");
    }
}
