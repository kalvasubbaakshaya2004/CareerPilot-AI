package com.careerpilot.jobfinder;

import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.jobfinder.source.AdzunaIndiaSourceAdapter;
import com.careerpilot.jobfinder.source.GreenhouseSourceAdapter;
import com.careerpilot.jobfinder.source.NormalizedListingDraft;
import com.careerpilot.jobfinder.source.RemotiveSourceAdapter;
import com.careerpilot.jobfinder.source.SourceFetchOutcome;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.security.SecurityProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JobFinderServiceAndControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private ResumeRepository resumeRepository;

    @MockBean
    private GeminiAiClient geminiAiClient;

    @MockBean
    private RemotiveSourceAdapter remotiveAdapter;

    @MockBean
    private GreenhouseSourceAdapter greenhouseAdapter;

    @MockBean
    private AdzunaIndiaSourceAdapter adzunaIndiaAdapter;

    private Cookie registerAndGetCookie(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """, name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie(securityProperties.getCookieName());
    }

    private Long createResumeForCookie(Cookie cookie, String title, String text) throws Exception {
        String json = mockMvc.perform(post("/api/resumes")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new java.util.LinkedHashMap<String, String>() {{
                            put("title", title);
                            put("text", text);
                        }})))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    @Test
    void freshnessEvaluatorFormatsDatesAvailabilityAndMissingDataHonestly() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneId.of("UTC"));
        JobFreshnessEvaluator evaluator = new JobFreshnessEvaluator(fixedClock);

        LocalDateTime now = LocalDateTime.now(fixedClock);
        assertThat(evaluator.formatPostedLabel(now)).isEqualTo("Posted today");
        assertThat(evaluator.formatPostedLabel(now.minusDays(1))).isEqualTo("Posted yesterday");
        assertThat(evaluator.formatPostedLabel(now.minusDays(2))).isEqualTo("Posted 2 days ago");
        assertThat(evaluator.formatPostedLabel(now.minusDays(45))).isEqualTo("Posted 45 days ago");
        assertThat(evaluator.formatPostedLabel(null)).isEqualTo("Posting date unavailable");

        assertThat(evaluator.evaluateAvailability(now.plusDays(10), null, "Java Dev", "Apply now"))
                .isEqualTo(AvailabilityStatus.OPEN);
        assertThat(evaluator.evaluateAvailability(now.plusDays(3), null, "Java Dev", "Closing soon"))
                .isEqualTo(AvailabilityStatus.CLOSING_SOON);
        assertThat(evaluator.evaluateAvailability(now.minusDays(1), Boolean.TRUE, "Java Dev", "Old deadline"))
                .isEqualTo(AvailabilityStatus.CLOSED);
        assertThat(evaluator.evaluateAvailability(null, Boolean.TRUE, "Java Dev", "Active ATS"))
                .isEqualTo(AvailabilityStatus.OPEN);
        assertThat(evaluator.evaluateAvailability(null, null, "Java Dev", "No deadline or open status"))
                .isEqualTo(AvailabilityStatus.UNVERIFIED);
    }

    @Test
    void searchFiltersFreshnessDeduplicatesHandlesSourceFailuresAndTracksToWishlistWithUserIsolation() throws Exception {
        Cookie cookieA = registerAndGetCookie("Aarav User", "aarav.jf@example.com");
        Cookie cookieB = registerAndGetCookie("Priya User", "priya.jf@example.com");

        Long resumeA = createResumeForCookie(cookieA, "ECE & Java Fresher CV",
                "B.Tech ECE 2026 graduate skilled in Java, Spring Boot, MySQL, Embedded C, and REST APIs.");
        createResumeForCookie(cookieB, "Other User CV",
                "Python data analyst experienced with SQL, Pandas, Tableau, and Power BI dashboards.");

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn("""
                {
                  "educationSummary": "B.Tech Electronics & Communication Engineering (2026)",
                  "skills": ["Java", "Spring Boot", "MySQL", "Embedded C"],
                  "internships": ["Backend Intern at DevCraft"],
                  "projects": ["Smart Sensor Telemetry API"],
                  "experienceYears": 0.5,
                  "experienceLevel": "FRESHER",
                  "inferredRoles": ["Junior Java Developer", "Graduate Engineer Trainee"],
                  "roleCategories": ["SOFTWARE", "ECE_CORE"]
                }
                """);

        LocalDateTime now = LocalDateTime.now();

        NormalizedListingDraft openTodayIndia = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse Public Job Boards", "acme:101",
                "Junior Java Backend Developer", "Acme Cloud", "Bengaluru, India", "HYBRID",
                true, false, null, BigDecimal.ZERO, BigDecimal.valueOf(2), "FRESHER", "SOFTWARE",
                "B.Tech CS / ECE", "10-14 LPA", List.of("Java", "Spring Boot", "MySQL"),
                "Hiring fresher backend developers in India.", "https://boards.greenhouse.io/acme/jobs/101",
                "https://boards.greenhouse.io/acme/jobs/101", now, now.plusDays(15), Boolean.TRUE
        );

        // Duplicate of Acme Cloud from Remotive -> should deduplicate cleanly
        NormalizedListingDraft duplicateAcme = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-dup",
                "Junior Java Backend Developer", "Acme Cloud", "India", "REMOTE",
                true, true, null, BigDecimal.ZERO, BigDecimal.valueOf(2), "FRESHER", "SOFTWARE",
                null, null, List.of("Java", "Spring Boot"), "Duplicate feed listing.",
                "https://remotive.com/remote-jobs/acme-101", "https://remotive.com/remote-jobs/acme-101",
                now.minusDays(1), null, null
        );

        // Older open listing (45 days old, closing in 3 days -> CLOSING_SOON, should NOT be discarded!)
        NormalizedListingDraft olderClosingSoon = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse Public Job Boards", "acme:102",
                "Embedded C Trainee", "ChipWorks", "Hyderabad, India", "ONSITE",
                true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "ECE_CORE",
                "B.Tech ECE", null, List.of("Embedded C", "RTOS"),
                "Graduate trainee opportunity.", "https://boards.greenhouse.io/chipworks/102",
                "https://boards.greenhouse.io/chipworks/102", now.minusDays(45), now.plusDays(3), Boolean.TRUE
        );

        // Listing with NO posting date and NO deadline/status -> Posting date unavailable + Availability unverified
        NormalizedListingDraft unverifiedNoDate = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-201",
                "Graduate Software Engineer", "GlobalTech", "Remote Worldwide", "REMOTE",
                false, true, null, BigDecimal.ZERO, BigDecimal.valueOf(2), "JUNIOR", "SOFTWARE",
                null, null, List.of("Java", "SQL"),
                "Open worldwide remote role.", "https://remotive.com/remote-jobs/global-201",
                "https://remotive.com/remote-jobs/global-201", null, null, null
        );

        // US-only restricted job -> must be excluded by default (includeRestricted = false)
        NormalizedListingDraft usRestricted = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-us",
                "Junior Java Developer", "USOnly Corp", "United States Only", "REMOTE",
                false, false, "Restricted geography (not India/global remote)",
                BigDecimal.ZERO, BigDecimal.ONE, "JUNIOR", "SOFTWARE", null, null,
                List.of("Java"), "US work authorization required.", "https://remotive.com/us-only",
                "https://remotive.com/us-only", now, null, null
        );

        // Expired listing -> excluded from RECOMMENDED, shown in EXPIRED tab
        NormalizedListingDraft expiredJob = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse Public Job Boards", "acme:old",
                "Junior Backend Trainee", "PastCorp", "Bengaluru, India", "REMOTE",
                true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                null, null, List.of("Java"), "Expired opening.", "https://boards.greenhouse.io/past/old",
                "https://boards.greenhouse.io/past/old", now.minusDays(20), now.minusDays(2), Boolean.TRUE
        );

        when(greenhouseAdapter.isEnabled()).thenReturn(true);
        when(greenhouseAdapter.sourceName()).thenReturn("GREENHOUSE");
        when(greenhouseAdapter.attribution()).thenReturn("Greenhouse Public Job Boards");
        when(greenhouseAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "GREENHOUSE", "Greenhouse Public Job Boards", true, true, "OK",
                List.of(openTodayIndia, olderClosingSoon, expiredJob)
        ));

        // Simulate Remotive failing on first search? No, test source failure alongside healthy source below!
        when(remotiveAdapter.isEnabled()).thenReturn(true);
        when(remotiveAdapter.sourceName()).thenReturn("REMOTIVE");
        when(remotiveAdapter.attribution()).thenReturn("Remotive (remotive.com)");
        when(remotiveAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "REMOTIVE", "Remotive (remotive.com)", true, true, "OK",
                List.of(duplicateAcme, unverifiedNoDate, usRestricted)
        ));

        when(adzunaIndiaAdapter.isEnabled()).thenReturn(false);
        when(adzunaIndiaAdapter.sourceName()).thenReturn("ADZUNA_INDIA");
        when(adzunaIndiaAdapter.attribution()).thenReturn("Adzuna India (adzuna.in)");

        // 1. User A extracts profile
        mockMvc.perform(post("/api/job-finder/extract-profile")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"forceReextract\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skills", hasItem("Embedded C")))
                .andExpect(jsonPath("$.experienceLevel").value("FRESHER"));

        // 2. User B cannot extract or access User A's resume (strict isolation -> 404)
        mockMvc.perform(post("/api/job-finder/extract-profile")
                        .with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"forceReextract\":false}"))
                .andExpect(status().isNotFound());

        // 3. Search RECOMMENDED (default) -> 3 listings: today's Acme (deduplicated!), older 45d Closing soon, GlobalTech (unverified, no date)
        String searchRes = mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"refresh\":true,\"view\":\"RECOMMENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(3)))
                .andExpect(jsonPath("$.listings[0].company").value("Acme Cloud"))
                .andExpect(jsonPath("$.listings[0].postedLabel").value("Posted today"))
                .andExpect(jsonPath("$.listings[0].availabilityLabel").value("Applications open"))
                .andExpect(jsonPath("$.listings[1].company").value("ChipWorks"))
                .andExpect(jsonPath("$.listings[1].postedLabel").value("Posted 45 days ago"))
                .andExpect(jsonPath("$.listings[1].availabilityLabel").value("Closing soon"))
                .andExpect(jsonPath("$.listings[2].company").value("GlobalTech"))
                .andExpect(jsonPath("$.listings[2].postedLabel").value("Posting date unavailable"))
                .andExpect(jsonPath("$.listings[2].availabilityLabel").value("Availability unverified"))
                .andExpect(jsonPath("$.counts.expired").value(1))
                .andReturn().getResponse().getContentAsString();

        Long acmeListingId = objectMapper.readTree(searchRes).get("listings").get(0).get("listingId").asLong();
        Long chipListingId = objectMapper.readTree(searchRes).get("listings").get(1).get("listingId").asLong();

        // 4. Filter: TODAY -> only Acme Cloud
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"freshnessFilter\":\"TODAY\",\"view\":\"RECOMMENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("Acme Cloud"));

        // 5. Filter: stillAcceptingOnly = true -> excludes UNVERIFIED (GlobalTech), keeps OPEN & CLOSING_SOON
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"stillAcceptingOnly\":true,\"view\":\"RECOMMENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(2)));

        // 6. View: EXPIRED -> returns PastCorp
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"view\":\"EXPIRED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("PastCorp"))
                .andExpect(jsonPath("$.listings[0].availabilityLabel").value("Closed / expired"));

        // 7. Save to Application Tracker as WISHLIST idempotently (exactly 1 row even if clicked twice) for User A only
        mockMvc.perform(post("/api/job-finder/listings/{id}/track", acmeListingId)
                        .with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackerJobId").isNumber());

        mockMvc.perform(post("/api/job-finder/listings/{id}/track", acmeListingId)
                        .with(csrf()).cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Already saved in Application Tracker."));

        mockMvc.perform(get("/api/jobs").cookie(cookieA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("WISHLIST"))
                .andExpect(jsonPath("$[0].company").value("Acme Cloud"));

        mockMvc.perform(get("/api/jobs").cookie(cookieB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Dismiss ChipWorks listing and confirm Saved + Dismissed state persists across refresh=true
        mockMvc.perform(post("/api/job-finder/listings/{id}/dismiss", chipListingId)
                        .with(csrf()).cookie(cookieA))
                .andExpect(status().isOk());

        // 8. Refresh with Greenhouse failing & Remotive re-upserting -> Saved/Dismissed persist and counts stay consistent
        when(greenhouseAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "GREENHOUSE", "Greenhouse Public Job Boards", true, false, "Timeout", List.of()
        ));
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeA + ",\"refresh\":true,\"view\":\"RECOMMENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceStatuses[?(@.sourceName=='GREENHOUSE')].succeeded", hasItem(false)))
                .andExpect(jsonPath("$.counts.saved").value(1))
                .andExpect(jsonPath("$.counts.dismissed").value(1))
                .andExpect(jsonPath("$.listings", hasSize(2)));
    }

    @Test
    void strictExperienceRoleCompanyAndCombinedAndFiltersWorkEndToEnd() throws Exception {
        Cookie cookie = registerAndGetCookie("Kiran Fresher", "kiran.strict@example.com");
        Long resumeId = createResumeForCookie(cookie, "Kiran Java & Data CV",
                "B.Tech CS 2026 fresher skilled in Java, Spring Boot, Python, SQL, and REST APIs.");

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn("""
                {
                  "educationSummary": "B.Tech Computer Science (2026)",
                  "skills": ["Java", "Spring Boot", "Python", "SQL"],
                  "internships": ["Java Intern"],
                  "projects": ["REST API Service"],
                  "experienceYears": 0.0,
                  "experienceLevel": "FRESHER",
                  "inferredRoles": ["Java Developer", "Software Engineer", "Data Analyst"],
                  "roleCategories": ["SOFTWARE", "ANALYTICS"]
                }
                """);

        LocalDateTime now = LocalDateTime.now();

        // 1. Verified fresher Java Developer in India (from Greenhouse)
        NormalizedListingDraft indiaFresherJava = new NormalizedListingDraft(
                "GREENHOUSE", "Greenhouse Public Job Boards", "zoho:1",
                "Junior Java Developer", "Zoho Corp", "Chennai, India", "ONSITE",
                true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                "B.Tech CS", null, List.of("Java", "Spring Boot"),
                "0-1 years fresher opening.", "https://boards.greenhouse.io/zoho/1",
                "https://boards.greenhouse.io/zoho/1", now, now.plusDays(10), Boolean.TRUE
        );

        // 2. Remote JavaScript Developer -> must NOT match "Java Developer"
        NormalizedListingDraft jsDev = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-js",
                "Associate JavaScript Developer", "WebFlow Labs", "Remote Worldwide", "REMOTE",
                false, true, null, BigDecimal.ONE, BigDecimal.valueOf(2), "JUNIOR", "SOFTWARE",
                null, null, List.of("JavaScript", "React"),
                "Frontend role integrating with Java backend services.", "https://remotive.com/js-1",
                "https://remotive.com/js-1", now, null, null
        );

        // 3. QA Engineer mentioning Java in description -> must NOT match roleQuery "Java Developer"
        NormalizedListingDraft qaMentioningJava = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-qa",
                "QA Automation Engineer", "QualityFirst", "India", "REMOTE",
                true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "TESTING_QA",
                null, null, List.of("Java", "Selenium"),
                "Write automated Selenium tests in Java.", "https://remotive.com/qa-1",
                "https://remotive.com/qa-1", now, null, null
        );

        // 4. Experienced Senior Python Developer (5+ yrs) -> excluded from Fresher, Junior, and maxYears=3
        NormalizedListingDraft seniorPython = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-py-sr",
                "Senior Python Developer", "DeepScale", "India", "REMOTE",
                true, false, null, BigDecimal.valueOf(5), BigDecimal.valueOf(8), "SENIOR", "SOFTWARE",
                null, null, List.of("Python", "Django"),
                "5+ years backend Python systems.", "https://remotive.com/py-sr",
                "https://remotive.com/py-sr", now, null, null
        );

        // 5. Business/Data Analyst with unspecified experience in India
        NormalizedListingDraft unspecifiedAnalyst = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-da",
                "Business/Data Analyst", "MetricFlow", "Bengaluru, India", "HYBRID",
                true, false, null, null, null, "UNSPECIFIED", "ANALYTICS",
                null, null, List.of("SQL", "Python"),
                "Analyze product funnel metrics.", "https://remotive.com/da-1",
                "https://remotive.com/da-1", now, null, null
        );

        // 6. Remote worldwide Associate Software Engineer (1-2 yrs -> JUNIOR)
        NormalizedListingDraft remoteAssocSwe = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "rem-swe",
                "Associate Software Engineer", "CloudCore", "Worldwide", "REMOTE",
                false, true, null, BigDecimal.ONE, BigDecimal.valueOf(2), "JUNIOR", "SOFTWARE",
                null, null, List.of("Java", "SQL"),
                "1-2 years early-career backend role.", "https://remotive.com/swe-1",
                "https://remotive.com/swe-1", now, null, null
        );

        when(greenhouseAdapter.isEnabled()).thenReturn(true);
        when(greenhouseAdapter.sourceName()).thenReturn("GREENHOUSE");
        when(greenhouseAdapter.attribution()).thenReturn("Greenhouse Public Job Boards");
        when(greenhouseAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "GREENHOUSE", "Greenhouse Public Job Boards", true, true, "OK",
                List.of(indiaFresherJava)
        ));

        when(remotiveAdapter.isEnabled()).thenReturn(true);
        when(remotiveAdapter.sourceName()).thenReturn("REMOTIVE");
        when(remotiveAdapter.attribution()).thenReturn("Remotive (remotive.com)");
        when(remotiveAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "REMOTIVE", "Remotive (remotive.com)", true, true, "OK",
                List.of(jsDev, qaMentioningJava, seniorPython, unspecifiedAnalyst, remoteAssocSwe)
        ));

        when(adzunaIndiaAdapter.isEnabled()).thenReturn(false);

        // Initial extract
        mockMvc.perform(post("/api/job-finder/extract-profile")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"forceReextract\":true}"))
                .andExpect(status().isOk());

        // Experience: FRESHER + verifiedFresherOnly=true -> excludes Unspecified (MetricFlow), Junior (2 yrs), Senior (5 yrs)
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"refresh\":true,\"experienceFilter\":\"FRESHER\",\"verifiedFresherOnly\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings[*].company", containsInAnyOrder("Zoho Corp", "QualityFirst")))
                .andExpect(jsonPath("$.listings[0].experienceEligibilityLabel").value("Verified fresher eligible"));

        // Experience: FRESHER (allowing eligible unspecified) -> clearly labels MetricFlow as "Experience unspecified"
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"experienceFilter\":\"FRESHER\",\"verifiedFresherOnly\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings[*].company", containsInAnyOrder("Zoho Corp", "QualityFirst", "MetricFlow")))
                .andExpect(jsonPath("$.listings[?(@.company=='MetricFlow')].experienceEligibilityLabel", hasItem("Experience unspecified")));

        // Experience: EXPERIENCED with maxExperienceYears=4 -> excludes 5+ yr Senior Python Developer too
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"experienceFilter\":\"EXPERIENCED\",\"maxExperienceYears\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(0)));

        // Strict Role Filter: "Java Developer" -> matches Zoho Corp ONLY (excludes JavaScript Dev & QA mentioning Java)
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"roleQuery\":\"Java Developer\",\"experienceFilter\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("Zoho Corp"));

        // Strict Role Filter: "Data Analyst" -> matches Business/Data Analyst (MetricFlow)
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"roleQuery\":\"Data Analyst\",\"experienceFilter\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("MetricFlow"));

        // Strict Role Filter: "Software Engineer" -> matches Associate Software Engineer (CloudCore)
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"roleQuery\":\"Software Engineer\",\"experienceFilter\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("CloudCore"));

        // Strict Company Filter: "Remotive" (source provider name, NOT employer!) -> must return 0 matches!
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"companyQuery\":\"Remotive\",\"experienceFilter\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(0)));

        // Strict Company Filter: "Zoho" -> matches Zoho Corp
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"companyQuery\":\"Zoho\",\"experienceFilter\":\"ALL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("Zoho Corp"));

        // Combined AND Filter: FRESHER + "Java Developer" + INDIA -> Zoho Corp; switching to REMOTE_WORLDWIDE -> empty!
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"experienceFilter\":\"FRESHER\",\"roleQuery\":\"Java Developer\",\"locationScope\":\"INDIA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(1)))
                .andExpect(jsonPath("$.listings[0].company").value("Zoho Corp"));

        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"experienceFilter\":\"FRESHER\",\"roleQuery\":\"Java Developer\",\"locationScope\":\"REMOTE_WORLDWIDE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings", hasSize(0)));
    }

    @Test
    void locationAwareDedupPreservesIndiaVsUsRolesAndSourceExceptionDoesNotBreakHealthySources() throws Exception {
        Cookie cookie = registerAndGetCookie("Ananya Dedup", "ananya.dedup@example.com");
        Long resumeId = createResumeForCookie(cookie, "Ananya Software CV",
                "B.Tech CS graduate skilled in Java, Go, Python and distributed systems.");

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn("""
                {
                  "educationSummary": "B.Tech Computer Science",
                  "skills": ["Java", "Python"],
                  "internships": [],
                  "projects": ["API Gateway"],
                  "experienceYears": 0.0,
                  "experienceLevel": "FRESHER",
                  "inferredRoles": ["Software Engineer"],
                  "roleCategories": ["SOFTWARE"]
                }
                """);

        LocalDateTime now = LocalDateTime.now();
        NormalizedListingDraft indiaRole = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "cf-in-1",
                "Graduate Software Engineer", "Cloudflare", "Hybrid - Bengaluru, India", "HYBRID",
                true, false, null, BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                null, null, List.of("Java", "Python"),
                "Bengaluru hybrid fresher opening.", "https://cloudflare.com/jobs/in-1",
                "https://cloudflare.com/jobs/in-1", now, null, Boolean.TRUE
        );
        NormalizedListingDraft usRole = new NormalizedListingDraft(
                "REMOTIVE", "Remotive (remotive.com)", "cf-us-2",
                "Graduate Software Engineer", "Cloudflare", "Hybrid - Austin, US", "HYBRID",
                false, false, "Regionally restricted to US", BigDecimal.ZERO, BigDecimal.ONE, "FRESHER", "SOFTWARE",
                null, null, List.of("Java", "Python"),
                "US hybrid opening.", "https://cloudflare.com/jobs/us-2",
                "https://cloudflare.com/jobs/us-2", now, null, Boolean.TRUE
        );

        when(remotiveAdapter.isEnabled()).thenReturn(true);
        when(remotiveAdapter.sourceName()).thenReturn("REMOTIVE");
        when(remotiveAdapter.attribution()).thenReturn("Remotive (remotive.com)");
        when(remotiveAdapter.fetchListings(anyList())).thenReturn(new SourceFetchOutcome(
                "REMOTIVE", "Remotive (remotive.com)", true, true, "OK", List.of(indiaRole, usRole)
        ));

        when(greenhouseAdapter.isEnabled()).thenReturn(true);
        when(greenhouseAdapter.sourceName()).thenReturn("GREENHOUSE");
        when(greenhouseAdapter.attribution()).thenReturn("Greenhouse Public Job Boards");
        when(greenhouseAdapter.fetchListings(anyList())).thenThrow(new RuntimeException("Simulated network timeout"));

        when(adzunaIndiaAdapter.isEnabled()).thenReturn(false);

        mockMvc.perform(post("/api/job-finder/extract-profile")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"forceReextract\":true}"))
                .andExpect(status().isOk());

        // Location-aware dedup retains both India and US roles (not collapsed together), while failed Greenhouse never blocks Remotive
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf()).cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"refresh\":true,\"locationScope\":\"ALL\",\"experienceFilter\":\"ALL\",\"includeRestricted\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceStatuses[?(@.sourceName=='GREENHOUSE')].succeeded", hasItem(false)))
                .andExpect(jsonPath("$.sourceStatuses[?(@.sourceName=='REMOTIVE')].succeeded", hasItem(true)))
                .andExpect(jsonPath("$.sourceStatuses[?(@.sourceName=='REMOTIVE')].indiaEligibleCount", hasItem(1)))
                .andExpect(jsonPath("$.sourceStatuses[?(@.sourceName=='REMOTIVE')].fresherEntryCount", hasItem(2)))
                .andExpect(jsonPath("$.diagnostics.totalCachedListings").value(2))
                .andExpect(jsonPath("$.diagnostics.indiaEligibleTotal").value(1))
                .andExpect(jsonPath("$.diagnostics.fresherEntryTotal").value(2))
                .andExpect(jsonPath("$.listings", hasSize(2)))
                .andExpect(jsonPath("$.listings[*].location", containsInAnyOrder("Hybrid - Bengaluru, India", "Hybrid - Austin, US")));
    }
}
