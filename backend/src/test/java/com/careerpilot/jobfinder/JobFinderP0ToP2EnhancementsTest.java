package com.careerpilot.jobfinder;

import com.careerpilot.jobfinder.source.ArbeitnowSourceAdapter;
import com.careerpilot.jobfinder.source.AshbySourceAdapter;
import com.careerpilot.jobfinder.source.ConcurrentSourceHelper;
import com.careerpilot.jobfinder.source.GreenhouseSourceAdapter;
import com.careerpilot.jobfinder.source.HimalayasSourceAdapter;
import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import com.careerpilot.jobfinder.source.JoobleSourceAdapter;
import com.careerpilot.jobfinder.source.LeverSourceAdapter;
import com.careerpilot.jobfinder.source.NormalizedListingDraft;
import com.careerpilot.jobfinder.source.SmartRecruitersSourceAdapter;
import com.careerpilot.jobfinder.source.SourceFetchOutcome;
import com.careerpilot.jobfinder.source.VerifiedEmployerRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class JobFinderP0ToP2EnhancementsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneId.systemDefault());
    private final JobFreshnessEvaluator freshnessEvaluator = new JobFreshnessEvaluator(fixedClock);

    // ---- P0 TESTS ----

    @Test
    void stripHtmlDecodesDoubleEncodedEntitiesBeforeStrippingTags() {
        String raw = "&amp;lt;p&amp;gt;Build &lt;strong&gt;Java &amp;amp; Spring Boot&lt;/strong&gt; APIs.&amp;lt;/p&amp;gt;"
                + "&amp;lt;li&amp;gt;0-1 years experience&amp;lt;/li&amp;gt;";

        String cleaned = JobNormalizerSupport.stripHtml(raw);

        assertThat(cleaned)
                .doesNotContain("<", ">", "&lt;", "&gt;", "&amp;")
                .contains("Build Java & Spring Boot APIs.")
                .contains("0-1 years experience");
    }

    @Test
    void skillExtractionBlocksArmGitAndCFalsePositives() {
        String falsePositiveProse = "Working on digital farm alarm analytics with legitimate C++ services and crystal clear reports.";
        List<String> extracted = JobNormalizerSupport.extractSkills("Software Engineer", List.of(), falsePositiveProse);

        assertThat(extracted)
                .contains("C++")
                .doesNotContain("ARM", "Git", "C");

        String truePositiveProse = "Develop Embedded C firmware on ARM STM32 microcontrollers and manage source in Git alongside C++ tools.";
        List<String> trueExtracted = JobNormalizerSupport.extractSkills("Firmware Engineer", List.of(), truePositiveProse);

        assertThat(trueExtracted).contains("Embedded C", "ARM", "STM32", "Git", "C++");
    }

    @Test
    void classificationUsesFullDescriptionPastSnippetTruncationLimit() {
        String padding = "Collaborate with cross-functional teams on cloud platform improvements. ".repeat(10); // > 650 chars
        String longHtml = "<p>" + padding + "</p><p>Graduate Engineer Trainee program for 0-1 years freshers in Embedded C and Verilog.</p>";

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setGreenhouseBoards(List.of("acmecore"));

        server.expect(once(), requestTo("https://boards-api.greenhouse.io/v1/boards/acmecore/jobs?content=true"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": 991,
                              "title": "Trainee Engineer",
                              "absolute_url": "https://boards.greenhouse.io/acmecore/jobs/991",
                              "location": { "name": "Hybrid" },
                              "offices": [
                                { "name": "Bengaluru, India", "location": "India" }
                              ],
                              "content": "%s",
                              "updated_at": "2026-06-15T09:00:00Z"
                            }
                          ]
                        }
                        """.formatted(longHtml.replace("\"", "\\\"")), MediaType.APPLICATION_JSON));

        GreenhouseSourceAdapter adapter = new GreenhouseSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        NormalizedListingDraft draft = outcome.listings().get(0);
        assertThat(draft.indiaEligible()).isTrue();
        assertThat(draft.experienceLevel()).isEqualTo("FRESHER");
        assertThat(draft.roleCategory()).isEqualTo("ECE_CORE");
        assertThat(draft.requiredSkills()).contains("Embedded C", "Verilog");
        assertThat(draft.descriptionSnippet().length()).isLessThanOrEqualTo(603);
        assertThat(draft.descriptionSnippet()).doesNotContain("Verilog");
    }

    @Test
    void locationAwareDedupKeepsIndiaAndUsRolesSeparateAndRejectsRegionalRemoteAsWorldwide() {
        String indiaKey = JobNormalizerSupport.buildDedupKey(
                "Cloudflare", "Software Engineer", "Hybrid - Bengaluru, India", "HYBRID", true, false, "https://example.com/1");
        String usKey = JobNormalizerSupport.buildDedupKey(
                "Cloudflare", "Software Engineer", "Hybrid - Austin, US", "HYBRID", false, false, "https://example.com/2");
        String sameIndiaKey = JobNormalizerSupport.buildDedupKey(
                "Cloudflare", "Software Engineer", "Hybrid - Bengaluru, India", "HYBRID", true, false, "https://example.com/3");

        assertThat(indiaKey).isNotEqualTo(usKey);
        assertThat(indiaKey).isEqualTo(sameIndiaKey);

        JobNormalizerSupport.LocationClassification euRemote = JobNormalizerSupport.classifyLocation(
                "Remote - European Union", "Must reside in an EU country.", true);
        JobNormalizerSupport.LocationClassification usRemote = JobNormalizerSupport.classifyLocation(
                "Remote, US", "Applicants must be based in the United States.", true);
        JobNormalizerSupport.LocationClassification globalRemote = JobNormalizerSupport.classifyLocation(
                "Remote Worldwide", "Work from anywhere in the world.", true);

        assertThat(euRemote.worldwideRemote()).isFalse();
        assertThat(euRemote.indiaEligible()).isFalse();
        assertThat(usRemote.worldwideRemote()).isFalse();
        assertThat(globalRemote.worldwideRemote()).isTrue();
    }

    // ---- P1 SOURCE ADAPTER TESTS ----

    @Test
    void ashbyAdapterParsesJobsSecondaryLocationsCompensationAndRecheck() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setAshbyBoards(List.of("linear"));

        server.expect(once(), requestTo("https://api.ashbyhq.com/posting-api/job-board/linear?includeCompensation=true"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": "ash-101",
                              "title": "Junior Backend Engineer",
                              "location": "Remote",
                              "secondaryLocations": [
                                { "location": "Bengaluru, India" }
                              ],
                              "isRemote": true,
                              "publishedAt": "2026-06-14T12:00:00Z",
                              "descriptionPlain": "Graduate friendly role using Java, Spring Boot and PostgreSQL.",
                              "jobUrl": "https://jobs.ashbyhq.com/linear/ash-101",
                              "applyUrl": "https://jobs.ashbyhq.com/linear/ash-101/application",
                              "team": "Platform",
                              "department": "Engineering",
                              "compensation": {
                                "compensationTierSummary": "$80K - $110K"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://api.ashbyhq.com/posting-api/job-board/linear"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        AshbySourceAdapter adapter = new AshbySourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());
        Boolean activeAfterDelete = adapter.recheckListingAvailability("linear:ash-101");

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        NormalizedListingDraft job = outcome.listings().get(0);
        assertThat(job.sourceName()).isEqualTo("ASHBY");
        assertThat(job.indiaEligible()).isTrue();
        assertThat(job.salaryRange()).isEqualTo("$80K - $110K");
        assertThat(job.requiredSkills()).contains("Java", "Spring Boot", "PostgreSQL");
        assertThat(activeAfterDelete).isFalse();
    }

    @Test
    void smartRecruitersAdapterFetchesIndiaAndGlobalPostingsAndRechecksClosed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setSmartrecruitersCompanies(List.of("BoschGroup"));

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings?limit=100&offset=0&country=in"))
                .andRespond(withSuccess("""
                        {
                          "totalFound": 1,
                          "content": [
                            {
                              "id": "sr-777",
                              "name": "Graduate Embedded Software Engineer",
                              "company": { "name": "Bosch Global Software Technologies" },
                              "location": { "city": "Bengaluru", "country": "in", "fullLocation": "Bengaluru, India", "remote": false },
                              "experienceLevel": { "label": "Entry Level" },
                              "releasedDate": "2026-06-15T08:00:00Z",
                              "function": { "label": "Engineering" },
                              "department": { "label": "Embedded" }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings?limit=100&offset=0"))
                .andRespond(withSuccess("""
                        {
                          "totalFound": 1,
                          "content": [
                            {
                              "id": "sr-777",
                              "name": "Graduate Embedded Software Engineer",
                              "company": { "name": "Bosch Global Software Technologies" },
                              "location": { "city": "Bengaluru", "country": "in", "fullLocation": "Bengaluru, India", "remote": false },
                              "experienceLevel": { "label": "Entry Level" },
                              "releasedDate": "2026-06-15T08:00:00Z",
                              "function": { "label": "Engineering" },
                              "department": { "label": "Embedded" }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings/sr-777"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        SmartRecruitersSourceAdapter adapter = new SmartRecruitersSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());
        Boolean active = adapter.recheckListingAvailability("BoschGroup:sr-777");

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        NormalizedListingDraft draft = outcome.listings().get(0);
        assertThat(draft.sourceName()).isEqualTo("SMARTRECRUITERS");
        assertThat(draft.company()).isEqualTo("Bosch Global Software Technologies");
        assertThat(draft.indiaEligible()).isTrue();
        assertThat(draft.applyUrl()).isEqualTo("https://jobs.smartrecruiters.com/BoschGroup/sr-777");
        assertThat(active).isFalse();
    }

    @Test
    void arbeitnowAdapterPaginatesAcrossPagesUsingLinksNext() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setArbeitnowEnabled(true);
        props.setArbeitnowMaxPages(2);

        server.expect(once(), requestTo("https://www.arbeitnow.com/api/job-board-api?page=1"))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {
                              "slug": "job-1",
                              "title": "Junior Java Developer",
                              "company_name": "Alpha",
                              "location": "Remote Worldwide",
                              "remote": true,
                              "tags": ["Java"],
                              "description": "Work from anywhere.",
                              "url": "https://arbeitnow.com/jobs/1",
                              "created_at": 1781510400
                            }
                          ],
                          "links": {
                            "next": "https://www.arbeitnow.com/api/job-board-api?page=2"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://www.arbeitnow.com/api/job-board-api?page=2"))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            {
                              "slug": "job-2",
                              "title": "Graduate QA Engineer",
                              "company_name": "Beta",
                              "location": "Bengaluru, India",
                              "remote": false,
                              "tags": ["Selenium"],
                              "description": "Testing fresher role.",
                              "url": "https://arbeitnow.com/jobs/2",
                              "created_at": 1781510400
                            }
                          ],
                          "links": {
                            "next": null
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        ArbeitnowSourceAdapter adapter = new ArbeitnowSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(2);
        assertThat(outcome.message()).contains("2 page(s)");
    }

    // ---- P2 MATCHING TESTS ----

    @Test
    void matchingIncludesInternshipsAndProjectsRoleSynonymsAndRejectsMidLevelForFreshers() {
        JobMatchingService matchingService = new JobMatchingService(objectMapper, freshnessEvaluator);

        JobFinderProfile fresher = new JobFinderProfile();
        fresher.setEducationSummary("B.Tech Electronics and Communication Engineering (ECE)");
        fresher.setSkillsJson("[\"C\", \"Python\"]");
        fresher.setInternshipsJson("[\"Embedded Firmware Intern working on STM32, RTOS and Git repositories\"]");
        fresher.setProjectsJson("[\"Automated QA test suite using Selenium and Java for telemetry validation\"]");
        fresher.setExperienceYears(BigDecimal.ZERO);
        fresher.setExperienceLevel("FRESHER");
        fresher.setInferredRolesJson("[\"Embedded Engineer\", \"QA Engineer\"]");
        fresher.setRoleCategoriesJson("[\"ECE_CORE\", \"TESTING_QA\"]");
        fresher.setPreferIndia(true);
        fresher.setPreferRemoteWorldwide(true);

        // 1. Firmware Engineer synonym + internship skill proof (STM32, RTOS, Git)
        JobListing firmwareJob = new JobListing();
        firmwareJob.setTitle("Graduate Firmware Engineer");
        firmwareJob.setRoleCategory("ECE_CORE");
        firmwareJob.setExperienceLevel("FRESHER");
        firmwareJob.setExperienceMinYears(BigDecimal.ZERO);
        firmwareJob.setIndiaEligible(true);
        firmwareJob.setEducationRequirement("Bachelor's / B.Tech / B.E. (CS / ECE / Engineering)");
        firmwareJob.setRequiredSkillsJson("[\"C\", \"STM32\", \"RTOS\", \"Git\"]");
        firmwareJob.setAvailabilityStatus(AvailabilityStatus.OPEN);

        JobMatchingService.MatchAssessment firmwareMatch = matchingService.evaluate(fresher, firmwareJob);
        assertThat(firmwareMatch.eligible()).isTrue();
        assertThat(firmwareMatch.matchedSkills()).containsExactlyInAnyOrder("C", "STM32", "RTOS", "Git");
        assertThat(firmwareMatch.matchScore()).isGreaterThanOrEqualTo(90);
        assertThat(String.join(" ", firmwareMatch.matchReasons())).contains("internships/projects");

        // 2. Role synonym: SDET matches QA Engineer without inventing unrelated matches
        JobListing sdetJob = new JobListing();
        sdetJob.setTitle("Junior SDET");
        sdetJob.setRoleCategory("TESTING_QA");
        sdetJob.setExperienceLevel("FRESHER");
        sdetJob.setExperienceMinYears(BigDecimal.ZERO);
        sdetJob.setIndiaEligible(true);
        sdetJob.setRequiredSkillsJson("[\"Java\", \"Selenium\"]");
        sdetJob.setAvailabilityStatus(AvailabilityStatus.OPEN);

        JobMatchingService.MatchAssessment sdetMatch = matchingService.evaluate(fresher, sdetJob);
        assertThat(sdetMatch.eligible()).isTrue();
        assertThat(sdetMatch.matchedSkills()).containsExactlyInAnyOrder("Java", "Selenium");
        assertThat(sdetMatch.breakdown().stream()
                .filter(b -> "Role Relevance".equals(b.criterion()))
                .findFirst().orElseThrow().score()).isEqualTo(25);

        // 3. Mid-level 3+ yr job must NOT be marked eligible for a 0-yr fresher
        JobListing midLevelJob = new JobListing();
        midLevelJob.setTitle("Firmware Engineer II");
        midLevelJob.setRoleCategory("ECE_CORE");
        midLevelJob.setExperienceLevel("MID");
        midLevelJob.setExperienceMinYears(BigDecimal.valueOf(3));
        midLevelJob.setIndiaEligible(true);
        midLevelJob.setRequiredSkillsJson("[\"C\", \"RTOS\"]");
        midLevelJob.setAvailabilityStatus(AvailabilityStatus.OPEN);

        JobMatchingService.MatchAssessment midMatch = matchingService.evaluate(fresher, midLevelJob);
        assertThat(midMatch.eligible()).isFalse();
        assertThat(midMatch.eligibilityLabel()).isEqualTo("Mid-level experience mismatch");
    }

    // ---- PHASE 1 RELIABILITY & PAGINATION TESTS ----

    @Test
    void concurrentBatchIsolatesSlowOrFailingBoardWithoutDroppingHealthyBoards() {
        NormalizedListingDraft okDraft = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse", "ok:1", "Software Engineer", "Stripe", "Bengaluru, India",
                "HYBRID", true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                null, null, List.of("Java"), "Entry-level backend.", "https://boards.greenhouse.io/stripe/1",
                "https://boards.greenhouse.io/stripe/1", null, null, Boolean.TRUE
        );

        ConcurrentSourceHelper.BatchResult batch = ConcurrentSourceHelper.executeBatch(
                List.of("slowboard", "failingboard", "healthyboard"),
                3,
                2000L,
                key -> {
                    if ("slowboard".equals(key)) {
                        try {
                            Thread.sleep(3500L);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        return List.of();
                    }
                    if ("failingboard".equals(key)) {
                        throw new IllegalStateException("HTTP 503 board error");
                    }
                    return List.of(okDraft);
                }
        );

        assertThat(batch.succeededCount()).isEqualTo(1);
        assertThat(batch.failedCount()).isEqualTo(1);
        assertThat(batch.timedOutCount()).isEqualTo(1);
        assertThat(batch.succeededKeys()).containsExactly("healthyboard");
        assertThat(batch.failedKeys()).containsExactly("failingboard");
        assertThat(batch.timedOutKeys()).containsExactly("slowboard");
        assertThat(batch.listings()).hasSize(1);
        assertThat(batch.diagnosticSummary()).contains("failingboard").contains("slowboard");
    }

    @Test
    void greenhousePartialBoardFailureStillReturnsHealthyBoardWithDiagnostics() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setBoardConcurrency(1);
        props.setGreenhouseBoards(List.of("brokenboard", "stripe"));

        server.expect(once(), requestTo("https://boards-api.greenhouse.io/v1/boards/brokenboard/jobs?content=true"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        server.expect(once(), requestTo("https://boards-api.greenhouse.io/v1/boards/stripe/jobs?content=true"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": 501,
                              "title": "Software Engineer",
                              "absolute_url": "https://boards.greenhouse.io/stripe/jobs/501",
                              "location": { "name": "Bengaluru, India" },
                              "content": "<p>0-1 years fresher backend opening in Java.</p>",
                              "updated_at": "2026-06-15T09:00:00Z"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        GreenhouseSourceAdapter adapter = new GreenhouseSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        assertThat(outcome.failedSubSources()).isEqualTo(1);
        assertThat(outcome.failureDiagnostic()).contains("brokenboard");
    }

    @Test
    void smartRecruitersPaginatesIndiaPostingsBeyondFirstPage() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setBoardConcurrency(1);
        props.setSmartrecruitersIndiaMaxPages(3);
        props.setSmartrecruitersCompanies(List.of("BoschGroup"));

        StringBuilder page1Items = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            if (i > 0) page1Items.append(",");
            page1Items.append("""
                    {
                      "id": "p1-%d",
                      "name": "Software Role %d",
                      "company": { "name": "Bosch Group" },
                      "location": { "city": "Bengaluru", "country": "in", "fullLocation": "Bengaluru, India", "remote": false },
                      "experienceLevel": { "label": "Entry Level" },
                      "releasedDate": "2026-06-15T08:00:00Z"
                    }
                    """.formatted(i, i));
        }

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings?limit=100&offset=0&country=in"))
                .andRespond(withSuccess("{\"totalFound\": 101, \"content\": [" + page1Items + "]}", MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings?limit=100&offset=100&country=in"))
                .andRespond(withSuccess("""
                        {
                          "totalFound": 101,
                          "content": [
                            {
                              "id": "p2-101",
                              "name": "Graduate Embedded Trainee",
                              "company": { "name": "Bosch Group" },
                              "location": { "city": "Coimbatore", "country": "in", "fullLocation": "Coimbatore, India", "remote": false },
                              "experienceLevel": { "label": "Entry Level" },
                              "releasedDate": "2026-06-15T08:00:00Z"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://api.smartrecruiters.com/v1/companies/BoschGroup/postings?limit=100&offset=0"))
                .andRespond(withSuccess("{\"totalFound\": 101, \"content\": []}", MediaType.APPLICATION_JSON));

        SmartRecruitersSourceAdapter adapter = new SmartRecruitersSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(101);
        assertThat(outcome.listings().stream().anyMatch(j -> "p2-101".equals(j.sourceJobId().split(":")[1]))).isTrue();
    }

    // ---- PHASE 2 FRESHER ACCURACY REGRESSION TESTS ----

    @Test
    void phase2RecognizesNewGradUniversityGradCampusEntryLevelAndBlocksFalseInternMatches() {
        assertThat(JobNormalizerSupport.classifyExperience("Software Engineer, New Grad", "Build APIs.", null).level())
                .isEqualTo("FRESHER");
        assertThat(JobNormalizerSupport.classifyExperience("University Grad Backend Developer", "", null).level())
                .isEqualTo("FRESHER");
        assertThat(JobNormalizerSupport.classifyExperience("Software Role", "Platform team.", "Entry Level").level())
                .isEqualTo("FRESHER");
        assertThat(JobNormalizerSupport.classifyExperience("Graduate Trainee - ECE", "", null).level())
                .isEqualTo("FRESHER");

        // Regression: "Internal" and "International" must NOT trigger false intern fresher classification
        assertThat(JobNormalizerSupport.classifyExperience("Internal Audit Analyst", "Audit compliance workflows.", null).level())
                .isEqualTo("UNSPECIFIED");
        assertThat(JobNormalizerSupport.classifyExperience("International Risk Specialist", "Risk monitoring.", null).level())
                .isEqualTo("UNSPECIFIED");

        // Regression: bare "intern" or "graduate" inside body prose must NOT mark a listing FRESHER
        assertThat(JobNormalizerSupport.classifyExperience(
                "Platform Systems Engineer",
                "Collaborate with intern cohorts and university graduate researchers across teams.",
                null).level()).isEqualTo("UNSPECIFIED");
    }

    @Test
    void phase2SeparatesRequiredVsPreferredYearsCorrectsAssociateAndChecksIndiaCities() {
        // Company age + preferred years must not shadow required 0-1 years
        JobNormalizerSupport.ExperienceClassification reqVsPref = JobNormalizerSupport.classifyExperience(
                "Backend Developer",
                "Founded 15 years ago. 0-1 years experience required in Java. 3+ years Kubernetes preferred.",
                null);
        assertThat(reqVsPref.level()).isEqualTo("FRESHER");
        assertThat(reqVsPref.minYears()).isEqualByComparingTo("0");

        // Senior/Mid jobs labeled Associate by SmartRecruiters must follow actual title/years
        assertThat(JobNormalizerSupport.classifyExperience(
                "Senior Data Analyst", "Analyze business intelligence pipelines.", "Associate").level())
                .isEqualTo("SENIOR");
        assertThat(JobNormalizerSupport.classifyExperience(
                "Embedded Testing Developer", "5 to 7 years of automotive validation.", "Associate").level())
                .isEqualTo("SENIOR");
        assertThat(JobNormalizerSupport.classifyExperience(
                "Associate Software Engineer", "1-2 years Java experience.", "Associate").level())
                .isEqualTo("JUNIOR");

        // Expanded India Tier-1/2 city & remote description detection
        assertThat(JobNormalizerSupport.classifyLocation("Coimbatore", "", false).indiaEligible()).isTrue();
        assertThat(JobNormalizerSupport.classifyLocation("Bangalore, IND", "", false).indiaEligible()).isTrue();
        assertThat(JobNormalizerSupport.classifyLocation("Remote", "Open to engineers based in India.", true).indiaEligible()).isTrue();
        assertThat(JobNormalizerSupport.classifyLocation("Indiana, US", "Must reside in the US.", true).indiaEligible()).isFalse();
    }

    @Test
    void phase2StrictRoleSynonymsSupportQaEmbeddedAndSystemsWhileRemainingStrict() {
        StrictJobFilterService filter = new StrictJobFilterService(freshnessEvaluator, objectMapper);

        JobListing qualityAssurance = new JobListing();
        qualityAssurance.setTitle("Quality Assurance Engineer");
        JobListing sdet = new JobListing();
        sdet.setTitle("Junior SDET");
        JobListing firmware = new JobListing();
        firmware.setTitle("Graduate Firmware Engineer");
        JobListing systems = new JobListing();
        systems.setTitle("Systems Engineer");
        JobListing jsDev = new JobListing();
        jsDev.setTitle("JavaScript Developer");

        assertThat(filter.matchesRole(qualityAssurance, "QA Engineer")).isTrue();
        assertThat(filter.matchesRole(sdet, "QA Engineer")).isTrue();
        assertThat(filter.matchesRole(firmware, "Embedded Engineer")).isTrue();
        assertThat(filter.matchesRole(systems, "Software Engineer")).isTrue();
        // Existing strict boundary preserved: "Java Developer" must still reject JavaScript
        assertThat(filter.matchesRole(jsDev, "Java Developer")).isFalse();
    }

    // ---- PHASE 3 EMPLOYER EXPANSION & AGGREGATOR TESTS ----

    @Test
    void phase3VerifiedEmployerRegistryResolvesVerifiedIndianAndGlobalTokensAndNames() {
        VerifiedEmployerRegistry registry = new VerifiedEmployerRegistry(objectMapper);
        JobFinderProperties props = new JobFinderProperties();
        props.setVerifiedRegistryEnabled(true);

        List<String> ghTokens = registry.resolveTokens("GREENHOUSE", List.of(), props);
        List<String> leverTokens = registry.resolveTokens("LEVER", List.of(), props);
        List<String> ashbyTokens = registry.resolveTokens("ASHBY", List.of(), props);
        List<String> srTokens = registry.resolveTokens("SMARTRECRUITERS", List.of(), props);

        assertThat(ghTokens).contains("stripe", "mongodb", "okta", "zscaler", "highradius", "groww", "inmobi", "samsara");
        assertThat(ghTokens).doesNotContain("tcs"); // Prevents UK healthcare slug collision
        assertThat(leverTokens).contains("paytm", "meesho", "cred");
        assertThat(ashbyTokens).contains("snowflake", "notion", "zapier");
        assertThat(srTokens).contains("BoschGroup", "swiggy", "freshworks", "continental");

        assertThat(registry.resolveEmployerName("LEVER", "paytm", "paytm")).isEqualTo("Paytm");
        assertThat(registry.resolveEmployerName("GREENHOUSE", "observeai", "observeai")).isEqualTo("Observe.AI");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        props.setBoardConcurrency(1);
        props.setVerifiedRegistryEnabled(false);
        props.setLeverSites(List.of("paytm"));

        server.expect(once(), requestTo("https://api.lever.co/v0/postings/paytm?mode=json"))
                .andRespond(withSuccess("""
                        [
                          {
                            "id": "paytm-01",
                            "text": "Graduate Software Engineer",
                            "hostedUrl": "https://jobs.lever.co/paytm/paytm-01",
                            "applyUrl": "https://jobs.lever.co/paytm/paytm-01/apply",
                            "workplaceType": "onsite",
                            "createdAt": 1781510400000,
                            "categories": { "location": "Noida, India", "team": "Engineering" },
                            "descriptionPlain": "0-1 years Java and Spring Boot role."
                          }
                        ]
                        """, MediaType.APPLICATION_JSON));

        LeverSourceAdapter leverAdapter = new LeverSourceAdapter(builder.build(), objectMapper, props, registry);
        SourceFetchOutcome outcome = leverAdapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        assertThat(outcome.listings().get(0).company()).isEqualTo("Paytm");
        assertThat(outcome.listings().get(0).indiaEligible()).isTrue();
        assertThat(outcome.listings().get(0).experienceLevel()).isEqualTo("FRESHER");
    }

    @Test
    void phase3HimalayasPreservesAttributionLinksExpiryDatesAndFiltersMultiLevelSpam() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        JobFinderProperties props = new JobFinderProperties();
        props.setHimalayasEnabled(true);
        props.setHimalayasLimitPerQuery(20);
        props.setBoardConcurrency(1);

        server.expect(once(), requestTo("https://himalayas.app/jobs/api/search?country=IN&seniority=Entry-level&limit=20"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "title": "QA Automation Engineer",
                              "companyName": "Velocix Solutions USA Inc.",
                              "seniority": ["Entry-level"],
                              "locationRestrictions": ["India"],
                              "categories": ["Testing", "QA"],
                              "description": "<p>Test web services using Selenium and Java.</p>",
                              "pubDate": 1781510400,
                              "expiryDate": 1802693081,
                              "applicationLink": "https://velocix.example.com/apply/qa-1",
                              "guid": "https://himalayas.app/companies/velocix/jobs/qa-automation"
                            },
                            {
                              "title": "Fan Chat Specialist (18+)",
                              "companyName": "VBuzz",
                              "seniority": ["Entry-level", "Mid-level"],
                              "locationRestrictions": [],
                              "applicationLink": "https://example.com/spam",
                              "guid": "https://himalayas.app/jobs/spam"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://himalayas.app/jobs/api/search?country=IN&limit=20"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "title": "Remote Freelance Annotator",
                              "companyName": "Deccan AI",
                              "seniority": ["Entry-level", "Mid-level", "Senior", "Manager"],
                              "locationRestrictions": ["India"],
                              "description": "Flexible evaluation work.",
                              "pubDate": 1781510400,
                              "expiryDate": 1802693081,
                              "applicationLink": "https://deccan.example.com/apply",
                              "guid": "https://himalayas.app/companies/deccan/jobs/annotator"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://himalayas.app/jobs/api/search?worldwide=true&seniority=Entry-level&limit=20"))
                .andRespond(withSuccess("{\"jobs\": []}", MediaType.APPLICATION_JSON));

        HimalayasSourceAdapter adapter = new HimalayasSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = adapter.fetchListings(List.of());

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.attribution()).isEqualTo("Himalayas (himalayas.app)");
        assertThat(outcome.listings()).hasSize(2);

        NormalizedListingDraft qaJob = outcome.listings().stream()
                .filter(j -> "QA Automation Engineer".equals(j.title()))
                .findFirst().orElseThrow();
        assertThat(qaJob.indiaEligible()).isTrue();
        assertThat(qaJob.experienceLevel()).isEqualTo("FRESHER");
        assertThat(qaJob.applyUrl()).isEqualTo("https://velocix.example.com/apply/qa-1");
        assertThat(qaJob.sourceUrl()).isEqualTo("https://himalayas.app/companies/velocix/jobs/qa-automation");
        assertThat(qaJob.postedAt()).isNotNull();
        assertThat(qaJob.deadlineAt()).isNotNull();

        NormalizedListingDraft multiLevel = outcome.listings().stream()
                .filter(j -> "Deccan AI".equals(j.company()))
                .findFirst().orElseThrow();
        // Spam listing tagged with Entry+Mid+Senior+Manager must NOT be classified as FRESHER
        assertThat(multiLevel.experienceLevel()).isEqualTo("UNSPECIFIED");
    }

    @Test
    void phase3JoobleSkipsWithoutKeyAndParsesIndiaPostingsWhenKeyConfigured() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JobFinderProperties props = new JobFinderProperties();

        JoobleSourceAdapter disabledAdapter = new JoobleSourceAdapter(builder.build(), objectMapper, props);
        assertThat(disabledAdapter.isEnabled()).isFalse();
        assertThat(disabledAdapter.fetchListings(List.of()).enabled()).isFalse();

        props.getJooble().setApiKey("test-jooble-key");
        server.expect(once(), requestTo("https://jooble.org/api/test-jooble-key"))
                .andRespond(withSuccess("""
                        {
                          "jobs": [
                            {
                              "id": "jbl-42",
                              "title": "Graduate Engineer Trainee",
                              "company": "Tata Elxsi Partner",
                              "location": "Bengaluru, India",
                              "salary": "4-6 LPA",
                              "snippet": "Fresher ECE & Embedded C opportunity.",
                              "link": "https://jooble.org/desc/jbl-42",
                              "updated": "2026-06-15T10:00:00"
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        JoobleSourceAdapter enabledAdapter = new JoobleSourceAdapter(builder.build(), objectMapper, props);
        SourceFetchOutcome outcome = enabledAdapter.fetchListings(List.of("Embedded Engineer"));

        server.verify();
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.listings()).hasSize(1);
        assertThat(outcome.listings().get(0).indiaEligible()).isTrue();
        assertThat(outcome.listings().get(0).experienceLevel()).isEqualTo("FRESHER");
    }

    @Test
    void auditDefectRegressionsFixRomanNumeralTiersCampusAssociatesAndRoleFalsePositives() {
        // Reproducible defect fixes: SDE III / SDE IV / SDET II / Campus Associates
        assertThat(JobNormalizerSupport.classifyExperience("SDE III - Data Engineering", "", null).level())
                .isEqualTo("SENIOR");
        assertThat(JobNormalizerSupport.classifyExperience("SDE IV - GPU Engineer", "", null).level())
                .isEqualTo("SENIOR");
        assertThat(JobNormalizerSupport.classifyExperience("SDET II (Japan Market)", "", null).level())
                .isEqualTo("MID");
        assertThat(JobNormalizerSupport.classifyExperience("Campus Associates - FY'27 - Hyderabad", "", null).level())
                .isEqualTo("FRESHER");

        StrictJobFilterService filter = new StrictJobFilterService(freshnessEvaluator, objectMapper);

        JobListing sde3 = new JobListing();
        sde3.setTitle("SDE III - Data Engineering");
        sde3.setExperienceLevel("SENIOR");
        assertThat(filter.matchesExperience(sde3, "FRESHER", null, false)).isFalse();

        JobListing serviceNowHam = new JobListing();
        serviceNowHam.setTitle("ServiceNow Developer - Hardware Asset Management (HAM)");
        assertThat(filter.matchesRole(serviceNowHam, "Embedded Engineer")).isFalse();
        assertThat(filter.matchesRole(serviceNowHam, "ECE")).isFalse();

        JobListing embeddedEng = new JobListing();
        embeddedEng.setTitle("Embedded software developer");
        assertThat(filter.matchesRole(embeddedEng, "ECE")).isTrue();

        JobListing taxReporting = new JobListing();
        taxReporting.setTitle("Tax Senior Analyst, Foreign Compliance and Reporting");
        assertThat(filter.matchesRole(taxReporting, "Data Analyst")).isFalse();

        JobListing qualityAnalyst = new JobListing();
        qualityAnalyst.setTitle("Quality Analyst");
        assertThat(filter.matchesRole(qualityAnalyst, "QA Engineer")).isTrue();
    }

    @Test
    void finalPolishFixesPlcAutomationCamelCasePythonStackAndEmbeddedTesting() {
        StrictJobFilterService filter = new StrictJobFilterService(freshnessEvaluator, objectMapper);

        // 1. PLC Automation Engineer must be excluded from QA Engineer while QA Test Automation is preserved
        JobListing plcAutomation = new JobListing();
        plcAutomation.setTitle("PLC Automation Engineer-ECF2");
        assertThat(filter.matchesRole(plcAutomation, "QA Engineer")).isFalse();

        JobListing qaAutomation = new JobListing();
        qaAutomation.setTitle("QA Test Automation Engineer");
        JobListing seleniumAuto = new JobListing();
        seleniumAuto.setTitle("Selenium Automation Engineer");
        assertThat(filter.matchesRole(qaAutomation, "QA Engineer")).isTrue();
        assertThat(filter.matchesRole(seleniumAuto, "QA Engineer")).isTrue();

        // 2. CamelCase normalization ("TestEngineer") matches both QA and Embedded while Java Developer keeps rejecting JavaScript
        JobListing camelCaseTestEng = new JobListing();
        camelCaseTestEng.setTitle("ECT2_Embedded-IoT-TestEngineer_Kadi");
        assertThat(filter.matchesRole(camelCaseTestEng, "QA Engineer")).isTrue();
        assertThat(filter.matchesRole(camelCaseTestEng, "Embedded Engineer")).isTrue();

        JobListing jsDev = new JobListing();
        jsDev.setTitle("JavaScript Developer");
        assertThat(filter.matchesRole(jsDev, "Java Developer")).isFalse();

        // 3. Python/React Stack matches Software Engineer and Python Developer without weakening Java exclusions
        JobListing pythonStack = new JobListing();
        pythonStack.setTitle("BGSW_2026_React & Python Stack");
        assertThat(filter.matchesRole(pythonStack, "Software Engineer")).isTrue();
        assertThat(filter.matchesRole(pythonStack, "Python Developer")).isTrue();
        assertThat(filter.matchesRole(pythonStack, "Java Developer")).isFalse();

        // 4. Embedded Testing matches Embedded Engineer, ECE, and QA Engineer, while 3-6Y / 5-7Y stay excluded from Fresher searches
        JobNormalizerSupport.ExperienceClassification emb3to6 = JobNormalizerSupport.classifyExperience(
                "EBH1_Embedded Testing_3 to 6Y_OEM Testing-(R)", "", null);
        JobNormalizerSupport.ExperienceClassification emb5to7 = JobNormalizerSupport.classifyExperience(
                "EBH1_Embedded Testing_5 to 7Y_NaOS-Prj-New", "", null);

        assertThat(emb3to6.level()).isEqualTo("MID");
        assertThat(emb3to6.minYears()).isEqualByComparingTo("3");
        assertThat(emb5to7.level()).isEqualTo("SENIOR");
        assertThat(emb5to7.minYears()).isEqualByComparingTo("5");

        JobListing embeddedTestingMid = new JobListing();
        embeddedTestingMid.setTitle("EBH1_Embedded Testing_3 to 6Y_OEM Testing-(R)");
        embeddedTestingMid.setExperienceLevel(emb3to6.level());
        embeddedTestingMid.setExperienceMinYears(emb3to6.minYears());
        embeddedTestingMid.setExperienceMaxYears(emb3to6.maxYears());
        embeddedTestingMid.setIndiaEligible(true);

        assertThat(filter.matchesRole(embeddedTestingMid, "Embedded Engineer")).isTrue();
        assertThat(filter.matchesRole(embeddedTestingMid, "ECE")).isTrue();
        assertThat(filter.matchesRole(embeddedTestingMid, "QA Engineer")).isTrue();
        assertThat(filter.matchesExperience(embeddedTestingMid, "FRESHER", null, false)).isFalse();
        assertThat(filter.matchesExperience(embeddedTestingMid, "JUNIOR", null, false)).isFalse();
        assertThat(filter.matchesExperience(embeddedTestingMid, "EXPERIENCED", null, false)).isTrue();
    }
}
