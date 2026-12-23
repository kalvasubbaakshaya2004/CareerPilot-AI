package com.careerpilot.jobfinder;

import com.careerpilot.common.JsonUtils;
import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class StrictJobFilterService {

    private static final Set<String> SENIOR_TITLE_MARKERS = Set.of(
            "senior", "sr", "staff", "principal", "lead", "leader", "architect", "manager", "director", "head", "vp", "iii", "iv"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "for", "in", "of", "and", "or", "with", "role", "job", "jobs", "position"
    );

    private static final Set<String> ROLE_MODIFIERS = Set.of(
            "junior", "jr", "associate", "graduate", "trainee", "fresher", "intern", "entry", "level", "senior", "sr"
    );

    private final JobFreshnessEvaluator freshnessEvaluator;
    private final ObjectMapper objectMapper;

    public StrictJobFilterService(JobFreshnessEvaluator freshnessEvaluator, ObjectMapper objectMapper) {
        this.freshnessEvaluator = freshnessEvaluator;
        this.objectMapper = objectMapper;
    }

    public boolean matchesAll(JobListing listing, JobFinderDtos.SearchRequest req) {
        return explainRejection(listing, req) == null;
    }

    /**
     * Evaluates all strict eligibility and search filters, returning a diagnostic reason key
     * when the listing is excluded, or {@code null} when it satisfies every active constraint.
     */
    public String explainRejection(JobListing listing, JobFinderDtos.SearchRequest req) {
        return explainRejection(listing, req, null);
    }

    public String explainRejection(JobListing listing, JobFinderDtos.SearchRequest req, JobFinderProfile profile) {
        if (!req.includeRestricted() && !listing.isIndiaEligible() && !listing.isWorldwideRemote()) {
            return "location_restricted";
        }
        String locScope = req.locationScope() != null ? req.locationScope().trim().toUpperCase(Locale.ROOT) : "ALL";
        if ("INDIA".equals(locScope) && !listing.isIndiaEligible()) {
            return "location_scope_mismatch";
        }
        if ("REMOTE_WORLDWIDE".equals(locScope) && !listing.isWorldwideRemote()) {
            return "location_scope_mismatch";
        }

        if (!matchesExperience(listing, req.experienceFilter(), req.maxExperienceYears(), req.verifiedFresherOnly(), profile)) {
            return "experience_mismatch";
        }

        if (!matchesRole(listing, req.roleQuery())) {
            return "role_mismatch";
        }

        if (!matchesCompany(listing, req.companyQuery())) {
            return "company_mismatch";
        }

        if (isExcludedUnwantedSupportOrNonTech(listing, req, profile)) {
            return "non_target_support_or_unrelated_role";
        }

        String roleCat = req.roleCategory() != null ? req.roleCategory().trim().toUpperCase(Locale.ROOT) : "ALL";
        if (!"ALL".equals(roleCat) && !roleCat.equalsIgnoreCase(listing.getRoleCategory())) {
            return "role_category_mismatch";
        }

        if (!freshnessEvaluator.matchesFreshnessFilter(listing.getPostedAt(), req.freshnessFilter())) {
            return "freshness_window_mismatch";
        }

        AvailabilityStatus liveAvailability = freshnessEvaluator.evaluateAvailability(
                listing.getDeadlineAt(),
                listing.getSourceReportedActive(),
                listing.getTitle(),
                listing.getDescriptionSnippet()
        );
        if (!freshnessEvaluator.matchesStillAccepting(liveAvailability, req.stillAcceptingOnly())) {
            return "availability_closed_or_unverified";
        }

        if (req.search() != null && !req.search().isBlank()) {
            String q = req.search().trim().toLowerCase(Locale.ROOT);
            List<String> reqSkills = JsonUtils.fromJsonList(objectMapper, listing.getRequiredSkillsJson());
            String haystack = (listing.getTitle() + " " + listing.getCompany() + " "
                    + (listing.getLocation() != null ? listing.getLocation() : "") + " "
                    + String.join(" ", reqSkills))
                    .toLowerCase(Locale.ROOT);
            if (!haystack.contains(q)) {
                return "search_keyword_mismatch";
            }
        }
        return null;
    }

    public boolean matchesExperience(
            JobListing listing,
            String experienceFilter,
            BigDecimal maxExperienceYears,
            boolean verifiedFresherOnly) {
        return matchesExperience(listing, experienceFilter, maxExperienceYears, verifiedFresherOnly, null);
    }

    public boolean matchesExperience(
            JobListing listing,
            String experienceFilter,
            BigDecimal maxExperienceYears,
            boolean verifiedFresherOnly,
            JobFinderProfile profile) {
        String filter = experienceFilter != null ? experienceFilter.trim().toUpperCase(Locale.ROOT) : "ALL";
        String level = listing.getExperienceLevel() != null ? listing.getExperienceLevel().trim().toUpperCase(Locale.ROOT) : "UNSPECIFIED";
        BigDecimal minYears = listing.getExperienceMinYears();
        String title = listing.getTitle() != null ? listing.getTitle() : "";
        boolean hasSeniorTitle = containsAnyWholeWordLower(title.toLowerCase(Locale.ROOT), SENIOR_TITLE_MARKERS);

        // Hard rule: never show jobs requiring more experience than selected maximum (or candidate's full-time ceiling).
        BigDecimal effectiveMax = maxExperienceYears;
        if (effectiveMax == null && "FRESHER".equals(filter)) {
            effectiveMax = BigDecimal.ONE;
        } else if (effectiveMax == null && ("JUNIOR".equals(filter) || "FRESHER_JUNIOR".equals(filter))) {
            if (profile != null
                    && "FRESHER".equalsIgnoreCase(profile.getExperienceLevel())
                    && (profile.getExperienceYears() == null || profile.getExperienceYears().compareTo(BigDecimal.ONE) < 0)) {
                // Full-time freshers (internships/projects excluded from full-time yrs) should not see mandatory 2+ yr roles
                effectiveMax = BigDecimal.ONE;
            } else {
                effectiveMax = BigDecimal.valueOf(3);
            }
        }

        if (effectiveMax != null && minYears != null && minYears.compareTo(effectiveMax) > 0) {
            return false;
        }

        if (verifiedFresherOnly && "UNSPECIFIED".equals(level)) {
            return false;
        }

        return switch (filter) {
            case "FRESHER" -> {
                if (hasSeniorTitle || "SENIOR".equals(level) || "MID".equals(level) || "JUNIOR".equals(level)) {
                    yield false;
                }
                if ("FRESHER".equals(level)) {
                    yield true;
                }
                // UNSPECIFIED: eligible only if verifiedFresherOnly is false and no minYears > max
                yield !verifiedFresherOnly && (minYears == null || minYears.compareTo(effectiveMax) <= 0);
            }
            case "JUNIOR", "FRESHER_JUNIOR" -> {
                if (hasSeniorTitle || "SENIOR".equals(level) || "MID".equals(level)) {
                    yield false;
                }
                yield List.of("FRESHER", "JUNIOR", "UNSPECIFIED").contains(level);
            }
            case "EXPERIENCED" -> {
                if ("FRESHER".equals(level)) {
                    yield false;
                }
                boolean looksExperienced = "MID".equals(level) || "SENIOR".equals(level) || hasSeniorTitle
                        || (minYears != null && minYears.compareTo(BigDecimal.valueOf(2)) >= 0);
                yield looksExperienced;
            }
            default -> true;
        };
    }

    /**
     * Strict title/role relevance matching: prevents unrelated roles from matching simply because
     * a shared skill keyword appears inside the body description.
     */
    public boolean matchesRole(JobListing listing, String roleQuery) {
        if (roleQuery == null || roleQuery.isBlank()) {
            return true;
        }
        String rawQuery = roleQuery.trim().toLowerCase(Locale.ROOT);
        String title = JobNormalizerSupport.normalizeTitleForRoleMatching(listing.getTitle());
        if (title.isEmpty()) {
            return false;
        }

        if (title.contains(rawQuery) && containsAllTokensAsWholeWords(title, extractTokens(rawQuery))) {
            return true;
        }

        // Canonical multi-word role families
        if (rawQuery.equals("software engineer") || rawQuery.equals("software developer")) {
            return (containsWholeWord(title, "software")
                    && (containsWholeWord(title, "engineer") || containsWholeWord(title, "developer")))
                    || (containsWholeWord(title, "systems") && containsWholeWord(title, "engineer"))
                    || (containsWholeWord(title, "application") && containsWholeWord(title, "developer"))
                    || (containsWholeWord(title, "programmer") && containsWholeWord(title, "analyst"))
                    || isSoftwareTechStack(title)
                    || containsWholeWord(title, "sde")
                    || containsWholeWord(title, "swe");
        }

        if (rawQuery.equals("data analyst") || rawQuery.equals("business analyst")) {
            boolean hasAnalyst = containsWholeWord(title, "analyst");
            boolean hasDataOrBiz = containsWholeWord(title, "data")
                    || containsWholeWord(title, "business")
                    || containsWholeWord(title, "bi")
                    || containsWholeWord(title, "analytics");
            return (hasAnalyst && hasDataOrBiz)
                    || (containsWholeWord(title, "analytics") && containsWholeWord(title, "engineer"));
        }

        if (rawQuery.equals("qa engineer") || rawQuery.equals("qa tester")
                || rawQuery.equals("quality assurance") || rawQuery.equals("test engineer")
                || rawQuery.equals("software tester") || rawQuery.equals("sdet")) {
            return containsWholeWord(title, "qa")
                    || title.contains("quality assurance")
                    || (containsWholeWord(title, "quality") && containsWholeWord(title, "analyst"))
                    || containsWholeWord(title, "sdet")
                    || title.contains("test engineer")
                    || title.contains("software tester")
                    || title.contains("test automation")
                    || title.contains("qa automation")
                    || (containsWholeWord(title, "automation")
                    && containsAnyWholeWord(title, Set.of("qa", "test", "testing", "selenium", "playwright", "cypress", "software", "sdet", "quality")))
                    || title.contains("embedded testing")
                    || (containsWholeWord(title, "embedded")
                    && containsAnyWholeWord(title, Set.of("testing", "tester", "test", "validation", "verification")));
        }

        if (rawQuery.equals("embedded engineer") || rawQuery.equals("ece engineer")
                || rawQuery.equals("ece") || rawQuery.equals("firmware engineer")
                || rawQuery.equals("graduate engineer trainee")) {
            if (rawQuery.equals("graduate engineer trainee")) {
                return (containsWholeWord(title, "graduate") && containsWholeWord(title, "trainee"))
                        || title.contains("graduate engineer trainee")
                        || containsWholeWord(title, "get");
            }
            if (title.contains("asset management") || title.contains("servicenow")) {
                return false;
            }
            return containsAnyWholeWord(title, Set.of("embedded", "firmware", "vlsi", "rtl", "fpga", "asic", "ece", "hardware"))
                    && containsAnyWholeWord(title, Set.of("engineer", "developer", "trainee", "intern", "tester", "testing"));
        }

        List<String> tokens = extractTokens(rawQuery);
        List<String> coreTokens = new ArrayList<>();
        boolean wantsDeveloperOrEngineer = false;
        for (String tok : tokens) {
            if (STOP_WORDS.contains(tok)) continue;
            if (tok.equals("developer") || tok.equals("engineer") || tok.equals("programmer")) {
                wantsDeveloperOrEngineer = true;
                continue;
            }
            if (!ROLE_MODIFIERS.contains(tok) || tokens.size() == 1) {
                coreTokens.add(tok);
            }
        }

        // Any explicit seniority/modifier typed by the user (e.g., "Senior" or "Junior") must also match if typed
        for (String tok : tokens) {
            if (ROLE_MODIFIERS.contains(tok) && !containsWholeWord(title, tok)) {
                return false;
            }
        }

        if (coreTokens.isEmpty()) {
            return containsAllTokensAsWholeWords(title, tokens);
        }

        for (String core : coreTokens) {
            if (!containsWholeWord(title, core)) {
                return false;
            }
        }

        if (wantsDeveloperOrEngineer) {
            return containsAnyWholeWord(title, Set.of(
                    "developer", "engineer", "programmer", "sde", "swe", "intern", "trainee", "architect"
            )) || isSoftwareTechStack(title);
        }

        return true;
    }

    private static boolean isSoftwareTechStack(String normalizedLowerTitle) {
        return containsWholeWord(normalizedLowerTitle, "stack")
                && containsAnyWholeWord(normalizedLowerTitle, Set.of(
                        "full", "python", "java", "react", "node", "mern", "mean",
                        "typescript", "javascript", "net", "angular", "vue", "django",
                        "spring", "backend", "frontend"
                ));
    }

    /**
     * Strict employer filter: checks listing.company ONLY and never sourceName or sourceAttribution.
     */
    private static boolean isExcludedUnwantedSupportOrNonTech(
            JobListing listing,
            JobFinderDtos.SearchRequest req,
            JobFinderProfile profile) {
        // Respect explicit user searches for role, company, keywords, or an explicit role category
        String roleCat = req.roleCategory() != null ? req.roleCategory().trim().toUpperCase(Locale.ROOT) : "ALL";
        if ((req.roleQuery() != null && !req.roleQuery().isBlank())
                || (req.search() != null && !req.search().isBlank())
                || (req.companyQuery() != null && !req.companyQuery().isBlank())
                || !"ALL".equals(roleCat)) {
            return false;
        }
        String filter = req.experienceFilter() != null ? req.experienceFilter().trim().toUpperCase(Locale.ROOT) : "ALL";
        if (!"FRESHER".equals(filter) && !"JUNIOR".equals(filter) && !"FRESHER_JUNIOR".equals(filter)) {
            return false;
        }
        String lowerTitle = JobNormalizerSupport.normalizeTitleForRoleMatching(listing.getTitle()).toLowerCase(Locale.ROOT);
        if (lowerTitle.isBlank()) {
            return false;
        }
        boolean hasTechAnchor = containsAnyWholeWordLower(
                lowerTitle,
                Set.of("engineer", "developer", "programmer", "sde", "swe", "sdet", "architect", "scientist", "devops", "sre")
        ) || lowerTitle.contains("data analyst") || lowerTitle.contains("analytics");

        boolean supportHrRecruiting = lowerTitle.contains("technical support")
                || lowerTitle.contains("customer support")
                || lowerTitle.contains("customer service")
                || lowerTitle.contains("customer success")
                || lowerTitle.contains("product support")
                || lowerTitle.contains("people support")
                || lowerTitle.contains("people operations")
                || lowerTitle.contains("employee relations")
                || lowerTitle.contains("community & belonging")
                || lowerTitle.contains("help desk")
                || lowerTitle.contains("service desk")
                || lowerTitle.contains("recruiter")
                || lowerTitle.contains("talent acquisition")
                || lowerTitle.contains("human resources")
                || lowerTitle.contains("total rewards")
                || containsWholeWord(lowerTitle, "hr");

        boolean salesGtmNonTech = lowerTitle.contains("sales development")
                || lowerTitle.contains("business development")
                || lowerTitle.contains("inside sales")
                || lowerTitle.contains("sales specialist")
                || lowerTitle.contains("sales officer")
                || lowerTitle.contains("territory sales")
                || lowerTitle.contains("retail development")
                || lowerTitle.contains("founding gtm")
                || lowerTitle.contains("go-to-market")
                || (containsWholeWord(lowerTitle, "gtm") && !hasTechAnchor)
                || (containsWholeWord(lowerTitle, "buyer") && !hasTechAnchor);

        boolean marketingContent = (!hasTechAnchor && (
                lowerTitle.contains("digital marketing")
                        || lowerTitle.contains("influencer marketing")
                        || lowerTitle.contains("email marketing")
                        || lowerTitle.contains("marketing coordinator")
                        || lowerTitle.contains("marketing intern")
                        || lowerTitle.contains("marketing specialist")
                        || lowerTitle.contains("marketing associate")
                        || lowerTitle.contains("social media")
                        || lowerTitle.contains("content writer")
                        || lowerTitle.contains("content creator")
                        || lowerTitle.contains("copywriter")
                        || lowerTitle.contains("video editor")
                        || lowerTitle.contains("videoeditor")
                        || lowerTitle.contains("video intern")
        ));

        boolean accountingFinanceLegal = lowerTitle.contains("accounts assistant")
                || lowerTitle.contains("accounting assistant")
                || lowerTitle.contains("accounts receivable")
                || lowerTitle.contains("accounts payable")
                || lowerTitle.contains("accounting analyst")
                || lowerTitle.contains("corporate accounting")
                || lowerTitle.contains("accountant")
                || lowerTitle.contains("bookkeeping")
                || lowerTitle.contains("payroll")
                || lowerTitle.contains("legal entity controller")
                || lowerTitle.contains("legal analyst")
                || lowerTitle.contains("finance systems functional");

        boolean instructionalOrCrowdOrOtherNonTech = lowerTitle.contains("instructional design")
                || lowerTitle.contains("freelance audio")
                || lowerTitle.contains("audio project")
                || lowerTitle.contains("english speakers")
                || lowerTitle.contains("remote freelance project")
                || lowerTitle.contains("transcriptionist")
                || lowerTitle.contains("data rater")
                || lowerTitle.contains("data annotat")
                || lowerTitle.contains("water science")
                || lowerTitle.contains("environmental engineer")
                || lowerTitle.contains("civil engineer")
                || lowerTitle.contains("mechanical engineer")
                || lowerTitle.contains("matchmaker")
                || lowerTitle.contains("firearms")
                || containsWholeWord(lowerTitle, "tutor");

        boolean unwanted = supportHrRecruiting
                || salesGtmNonTech
                || marketingContent
                || accountingFinanceLegal
                || instructionalOrCrowdOrOtherNonTech;
        if (!unwanted) {
            return false;
        }
        // Allow if the candidate's own inferred target roles explicitly ask for these domains.
        if (profile != null && profile.getInferredRolesJson() != null) {
            String rolesLower = profile.getInferredRolesJson().toLowerCase(Locale.ROOT);
            if (lowerTitle.contains("support") && rolesLower.contains("support")) return false;
            if ((lowerTitle.contains("recruiter") || lowerTitle.contains("hr") || lowerTitle.contains("talent") || lowerTitle.contains("people"))
                    && (rolesLower.contains("recruiter") || rolesLower.contains("hr") || rolesLower.contains("people"))) return false;
            if ((lowerTitle.contains("sales") || lowerTitle.contains("gtm") || lowerTitle.contains("retail"))
                    && (rolesLower.contains("sales") || rolesLower.contains("gtm"))) return false;
            if ((lowerTitle.contains("marketing") || lowerTitle.contains("social media")) && rolesLower.contains("marketing")) return false;
            if ((lowerTitle.contains("content") || lowerTitle.contains("copywriter") || lowerTitle.contains("video"))
                    && (rolesLower.contains("content") || rolesLower.contains("writer") || rolesLower.contains("video"))) return false;
            if ((lowerTitle.contains("account") || lowerTitle.contains("bookkeeping") || lowerTitle.contains("payroll") || lowerTitle.contains("legal"))
                    && (rolesLower.contains("account") || rolesLower.contains("finance") || rolesLower.contains("legal"))) return false;
            if (lowerTitle.contains("instructional") && rolesLower.contains("instructional")) return false;
            if ((lowerTitle.contains("audio") || lowerTitle.contains("transcription"))
                    && (rolesLower.contains("audio") || rolesLower.contains("transcription"))) return false;
        }
        return true;
    }

    public boolean matchesCompany(JobListing listing, String companyQuery) {
        if (companyQuery == null || companyQuery.isBlank()) {
            return true;
        }
        String company = listing.getCompany() != null ? listing.getCompany().trim().toLowerCase(Locale.ROOT) : "";
        if (company.isEmpty()) {
            return false;
        }
        return company.contains(companyQuery.trim().toLowerCase(Locale.ROOT));
    }

    public String describeExperienceEligibility(JobListing listing) {
        String level = listing.getExperienceLevel() != null ? listing.getExperienceLevel().toUpperCase(Locale.ROOT) : "UNSPECIFIED";
        return switch (level) {
            case "FRESHER" -> "Verified fresher eligible";
            case "JUNIOR" -> "Junior / Early-career";
            case "MID" -> "Mid-level";
            case "SENIOR" -> "Senior";
            default -> "Experience unspecified";
        };
    }

    private static List<String> extractTokens(String raw) {
        String[] parts = raw.split("[^a-z0-9#+]+");
        List<String> list = new ArrayList<>();
        for (String p : parts) {
            if (!p.isBlank()) {
                list.add(p);
            }
        }
        return list;
    }

    private static boolean containsAllTokensAsWholeWords(String text, List<String> tokens) {
        for (String t : tokens) {
            if (!STOP_WORDS.contains(t) && !containsWholeWord(text, t)) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsAnyWholeWord(String text, Set<String> words) {
        if (text == null || text.isBlank()) return false;
        String lowerText = text.toLowerCase(Locale.ROOT);
        return containsAnyWholeWordLower(lowerText, words);
    }

    private static boolean containsAnyWholeWordLower(String lowerText, Set<String> words) {
        for (String w : words) {
            if (JobNormalizerSupport.containsWholeWordFast(lowerText, w.toLowerCase(Locale.ROOT), false)) {
                return true;
            }
        }
        return false;
    }

    public static boolean containsWholeWord(String text, String token) {
        if (text == null || token == null || token.isBlank()) return false;
        return JobNormalizerSupport.containsWholeWordFast(
                text.toLowerCase(Locale.ROOT),
                token.toLowerCase(Locale.ROOT),
                false
        );
    }
}
