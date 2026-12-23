package com.careerpilot.jobfinder;

import com.careerpilot.common.JsonUtils;
import com.careerpilot.jobfinder.source.JobNormalizerSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class JobMatchingService {

    private static final Set<String> GENERIC_ROLE_TOKENS = Set.of(
            "and", "the", "for", "with", "engineer", "developer", "analyst", "associate",
            "junior", "senior", "lead", "graduate", "trainee", "fresher", "intern",
            "entry", "level", "specialist", "executive", "coordinator", "member", "staff",
            "data", "business", "systems", "technical", "support", "account", "accounts",
            "sales", "product", "cloud", "manager", "representative", "consultant", "assistant"
    );

    private static final Map<String, List<String>> ROLE_FAMILY_SYNONYMS = Map.of(
            "SOFTWARE", List.of(
                    "software engineer", "software developer", "sde", "swe", "application developer",
                    "backend developer", "backend engineer", "frontend developer", "frontend engineer",
                    "full stack", "full-stack", "java developer", "python developer", "web developer",
                    "mobile developer", "programmer"
            ),
            "ANALYTICS", List.of(
                    "data analyst", "business analyst", "bi analyst", "analytics engineer",
                    "reporting analyst", "product analyst", "data scientist", "data engineer",
                    "machine learning", "ml engineer", "business intelligence"
            ),
            "TESTING_QA", List.of(
                    "qa engineer", "quality assurance", "sdet", "test engineer", "software tester",
                    "automation engineer", "test automation", "qa analyst", "quality engineer",
                    "manual tester"
            ),
            "ECE_CORE", List.of(
                    "embedded engineer", "embedded software", "embedded systems", "embedded developer",
                    "firmware engineer", "vlsi", "rtl", "fpga", "asic", "hardware engineer",
                    "pcb", "electronics engineer", "ece engineer", "iot engineer",
                    "silicon validation", "verification engineer", "microcontroller"
            ),
            "DEVOPS_CLOUD", List.of(
                    "devops", "site reliability", "sre", "cloud engineer", "platform engineer",
                    "infrastructure engineer"
            )
    );

    private final ObjectMapper objectMapper;
    private final JobFreshnessEvaluator freshnessEvaluator;

    public JobMatchingService(ObjectMapper objectMapper, JobFreshnessEvaluator freshnessEvaluator) {
        this.objectMapper = objectMapper;
        this.freshnessEvaluator = freshnessEvaluator;
    }

    public record MatchAssessment(
            int matchScore,
            boolean eligible,
            String eligibilityLabel,
            List<String> matchedSkills,
            List<String> missingSkills,
            List<String> matchReasons,
            List<String> missingRequirements,
            List<JobFinderDtos.MatchBreakdownItem> breakdown
    ) {}

    public record CandidateProfileContext(
            List<String> candidateSkills,
            List<String> candidateRolesLower,
            List<String> candidateCategories,
            List<String> internships,
            List<String> projects,
            String backgroundLower,
            Set<String> declaredSkillLower,
            Set<String> backgroundSkillLower,
            Set<String> candidateFamilies,
            Set<String> backgroundFamilies,
            double candYears,
            String candLevel,
            boolean candFresher,
            boolean candJuniorOrFresher,
            boolean preferIndia,
            boolean preferRemoteWorldwide,
            String educationSummaryLower,
            Integer graduationYear
    ) {}

    public CandidateProfileContext prepareProfileContext(JobFinderProfile profile) {
        List<String> candidateSkills = JsonUtils.fromJsonList(objectMapper, profile.getSkillsJson());
        List<String> candidateRoles = JsonUtils.fromJsonList(objectMapper, profile.getInferredRolesJson());
        List<String> candidateRolesLower = candidateRoles.stream()
                .filter(r -> r != null && !r.isBlank())
                .map(r -> r.toLowerCase(Locale.ROOT))
                .toList();
        List<String> candidateCategories = JsonUtils.fromJsonList(objectMapper, profile.getRoleCategoriesJson());
        List<String> internships = JsonUtils.fromJsonList(objectMapper, profile.getInternshipsJson());
        List<String> projects = JsonUtils.fromJsonList(objectMapper, profile.getProjectsJson());

        String backgroundText = joinNonBlank(internships) + " " + joinNonBlank(projects);
        String backgroundLower = backgroundText.toLowerCase(Locale.ROOT).trim();
        List<String> backgroundSkills = backgroundLower.isEmpty()
                ? List.of()
                : JobNormalizerSupport.extractSkills(null, List.of(), backgroundText);

        Set<String> declaredSkillLower = normalizeSet(candidateSkills);
        Set<String> backgroundSkillLower = normalizeSet(backgroundSkills);
        Set<String> candidateFamilies = resolveCandidateFamilies(candidateRoles, candidateCategories);
        Set<String> backgroundFamilies = resolveTextFamilies(backgroundLower);

        double candYears = profile.getExperienceYears() != null ? profile.getExperienceYears().doubleValue() : 0.0;
        String candLevel = profile.getExperienceLevel() != null ? profile.getExperienceLevel().toUpperCase(Locale.ROOT) : "FRESHER";
        boolean candFresher = "FRESHER".equals(candLevel) || candYears < 1.0;
        boolean candJuniorOrFresher = candYears <= 2.5 || "FRESHER".equals(candLevel) || "JUNIOR".equals(candLevel);
        String eduLower = profile.getEducationSummary() != null ? profile.getEducationSummary().toLowerCase(Locale.ROOT) : "";
        Integer gradYear = JobNormalizerSupport.extractGraduationYear(profile.getEducationSummary());

        return new CandidateProfileContext(
                candidateSkills,
                candidateRolesLower,
                candidateCategories,
                internships,
                projects,
                backgroundLower,
                declaredSkillLower,
                backgroundSkillLower,
                candidateFamilies,
                backgroundFamilies,
                candYears,
                candLevel,
                candFresher,
                candJuniorOrFresher,
                profile.isPreferIndia(),
                profile.isPreferRemoteWorldwide(),
                eduLower,
                gradYear
        );
    }

    public MatchAssessment evaluate(JobFinderProfile profile, JobListing listing) {
        return evaluate(prepareProfileContext(profile), listing, listing.getAvailabilityStatus());
    }

    public MatchAssessment evaluate(
            CandidateProfileContext ctx,
            JobListing listing,
            AvailabilityStatus effectiveAvailability) {
        List<String> jobSkills = JobNormalizerSupport.filterKnownSkills(
                JsonUtils.fromJsonList(objectMapper, listing.getRequiredSkillsJson()));
        List<String> internships = ctx.internships();
        List<String> projects = ctx.projects();
        String backgroundLower = ctx.backgroundLower();
        Set<String> declaredSkillLower = ctx.declaredSkillLower();
        Set<String> backgroundSkillLower = ctx.backgroundSkillLower();
        AvailabilityStatus availability = effectiveAvailability != null ? effectiveAvailability : listing.getAvailabilityStatus();

        // 1. Skill overlap (max 40) - never award positive points when listing omits skills
        List<String> matchedSkills = new ArrayList<>();
        List<String> matchedFromBackground = new ArrayList<>();
        List<String> missingSkills = new ArrayList<>();
        for (String js : jobSkills) {
            if (skillMatches(js, declaredSkillLower)) {
                matchedSkills.add(js);
            } else if (skillMatches(js, backgroundSkillLower)
                    || JobNormalizerSupport.containsExactSkill(backgroundLower, js)) {
                matchedSkills.add(js);
                matchedFromBackground.add(js);
            } else {
                missingSkills.add(js);
            }
        }
        int skillScore = 0;
        String skillReason;
        if (jobSkills.isEmpty()) {
            skillReason = "Source did not list structured required skills (0/40)";
        } else {
            double ratio = (double) matchedSkills.size() / jobSkills.size();
            skillScore = (int) Math.round(ratio * 40.0);
            String baseReason = matchedSkills.size() + " of " + jobSkills.size()
                    + " identified skills match your profile";
            skillReason = matchedFromBackground.isEmpty()
                    ? baseReason
                    : baseReason + " (supported by internships/projects: "
                    + String.join(", ", matchedFromBackground.stream().limit(4).toList()) + ")";
        }

        // 2. Role relevance (max 25) using explicit titles + role-family synonyms + internship/project signals
        String titleLower = listing.getTitle() != null
                ? JobNormalizerSupport.normalizeTitleForRoleMatching(listing.getTitle()).toLowerCase(Locale.ROOT)
                : "";
        String listingCategory = listing.getRoleCategory() != null ? listing.getRoleCategory().toUpperCase(Locale.ROOT) : "OTHER";
        Set<String> candidateFamilies = ctx.candidateFamilies();
        Set<String> backgroundFamilies = ctx.backgroundFamilies();
        Set<String> titleFamilies = resolveTextFamilies(titleLower);

        boolean nonTechExcluded = JobNormalizerSupport.isExplicitlyNonTechTitle(titleLower)
                && ctx.candidateRolesLower().stream().noneMatch(r ->
                        (titleLower.contains("support") && r.contains("support"))
                                || (titleLower.contains("sales") && r.contains("sales"))
                                || ((titleLower.contains("recruiter") || titleLower.contains("hr")) && (r.contains("recruiter") || r.contains("hr"))));

        int roleScore = 0;
        String roleReason = nonTechExcluded
                ? "Non-target role title relative to your inferred roles"
                : "Role does not directly match inferred titles";

        if (!nonTechExcluded) {
            boolean specificRoleMatch = ctx.candidateRolesLower().stream()
                    .anyMatch(r -> hasSpecificRoleOrSynonymMatch(r, titleLower, titleFamilies));
            boolean synonymFamilyMatch = titleFamilies.stream().anyMatch(candidateFamilies::contains)
                    || (titleFamilies.isEmpty() && !"OTHER".equals(listingCategory) && candidateFamilies.contains(listingCategory));
            boolean categoryOverlap = !"OTHER".equals(listingCategory) && ctx.candidateCategories().stream()
                    .anyMatch(c -> c != null && c.equalsIgnoreCase(listingCategory));
            boolean backgroundFamilyMatch = titleFamilies.stream().anyMatch(backgroundFamilies::contains)
                    || (titleFamilies.isEmpty() && backgroundFamilies.contains(listingCategory));

            if (specificRoleMatch) {
                roleScore = 25;
                roleReason = "Strong alignment with inferred target role (" + listingCategory + ")";
            } else if (synonymFamilyMatch) {
                roleScore = 21;
                roleReason = "Matches related role family (" + listingCategory + ")";
            } else if (categoryOverlap) {
                roleScore = 17;
                roleReason = "Matches suitable career track (" + listingCategory + ")";
            } else if (backgroundFamilyMatch) {
                roleScore = 14;
                roleReason = "Aligns with domain shown in your internships/projects (" + listingCategory + ")";
            }
        }

        // 3. Experience fit (max 15) - missing/unspecified experience does not award positive score
        double candYears = ctx.candYears();
        boolean candFresher = ctx.candFresher();
        boolean candJuniorOrFresher = ctx.candJuniorOrFresher();
        double jobMinYears = listing.getExperienceMinYears() != null ? listing.getExperienceMinYears().doubleValue() : 0.0;
        String jobExp = listing.getExperienceLevel() != null ? listing.getExperienceLevel().toUpperCase(Locale.ROOT) : "UNSPECIFIED";
        int expScore = 0;
        String expReason;
        boolean expCompatible = true;

        if ("FRESHER".equals(jobExp)) {
            if (candFresher) {
                expScore = 15;
                expReason = !internships.isEmpty() || !projects.isEmpty()
                        ? "Fresher / graduate fit (internships & academic projects counted as supporting skills, not full-time experience)"
                        : "Fresher / graduate entry-level friendly";
            } else if (candJuniorOrFresher) {
                expScore = 14;
                expReason = "Entry-level friendly (" + jobExp + ")";
            } else {
                expScore = 10;
                expReason = "Entry-level role (" + jobExp + ")";
            }
        } else if ("JUNIOR".equals(jobExp)) {
            if (candFresher && jobMinYears > candYears + 1.0) {
                expCompatible = false;
                expScore = 0;
                expReason = "Requires " + stripTrailingZero(jobMinYears) + "+ years full-time experience (exceeds your "
                        + stripTrailingZero(candYears) + " yrs)";
            } else if (candJuniorOrFresher) {
                expScore = 15;
                expReason = "Junior / early-career friendly (" + jobExp + ")";
            } else {
                expScore = 10;
                expReason = "Early-career role (" + jobExp + ")";
            }
        } else if ("MID".equals(jobExp)) {
            if (candYears >= 2.0) {
                expScore = 15;
                expReason = "Matches your experience level";
            } else if (!candFresher && candYears >= 1.5) {
                expScore = 7;
                expReason = "Mid-level role; you may need stronger project proof";
            } else {
                expCompatible = false;
                expScore = 0;
                expReason = "Requires mid-level experience (" + (jobMinYears > 0 ? stripTrailingZero(jobMinYears) + "+ years" : "2+ years") + ")";
            }
        } else if ("SENIOR".equals(jobExp)) {
            expCompatible = candYears >= 4.0;
            expScore = expCompatible ? 15 : 0;
            expReason = expCompatible ? "Senior experience aligns" : "Requires senior-level experience";
        } else {
            expReason = "Experience requirement not specified by source (0/15)";
        }

        // 4. Location eligibility (max 15)
        boolean locationEligible = (ctx.preferIndia() && listing.isIndiaEligible())
                || (ctx.preferRemoteWorldwide() && listing.isWorldwideRemote());
        int locScore = locationEligible ? 15 : 0;
        String locReason = locationEligible
                ? (listing.isIndiaEligible() ? "Eligible in India" : "Remote worldwide eligible")
                : (listing.getLocationRestrictionNote() != null ? listing.getLocationRestrictionNote() : "Location not confirmed for India or Remote Worldwide");

        // 5. Education fit (max 5) - never award positive points when education requirement missing
        int eduScore = 0;
        String eduReason = "Education requirement not specified by source (0/5)";
        if (listing.getEducationRequirement() != null && !listing.getEducationRequirement().isBlank()) {
            String candEdu = ctx.educationSummaryLower();
            if (!candEdu.isBlank() && (candEdu.contains("b.tech") || candEdu.contains("b.e") || candEdu.contains("bachelor")
                    || candEdu.contains("mca") || candEdu.contains("m.tech") || candEdu.contains("degree")
                    || candEdu.contains("ece") || candEdu.contains("electronics") || candEdu.contains("computer"))) {
                eduScore = 5;
                eduReason = "Education aligns (" + listing.getEducationRequirement() + ")";
            } else {
                eduReason = "Check degree requirement: " + listing.getEducationRequirement();
            }
        }

        int total = Math.min(100, Math.max(0, skillScore + roleScore + expScore + locScore + eduScore));
        boolean roleMismatchCapApplied = false;
        if (roleScore == 0 && total > 35) {
            // Avoid misleading high match percentages from keyword/location overlap alone on unrelated titles
            total = 35;
            roleMismatchCapApplied = true;
        }

        List<String> reasons = new ArrayList<>();
        if (skillScore > 0) reasons.add(skillReason);
        if (roleScore > 0) reasons.add(roleReason);
        if (expScore > 0) reasons.add(expReason);
        if (locScore > 0) reasons.add(locReason);
        if (eduScore > 0) reasons.add(eduReason);
        if (ctx.graduationYear() != null) {
            String gradStr = String.valueOf(ctx.graduationYear());
            String listingText = ((listing.getTitle() != null ? listing.getTitle() : "") + " "
                    + (listing.getDescriptionSnippet() != null ? listing.getDescriptionSnippet() : "")).toLowerCase(Locale.ROOT);
            if (listingText.contains(gradStr)) {
                reasons.add("Mentions your graduation year (" + gradStr + ")");
            }
        }

        List<String> missingReqs = new ArrayList<>();
        if (roleScore == 0) {
            missingReqs.add(roleMismatchCapApplied
                    ? "Role title does not match your target roles/tracks (score capped at 35% to avoid misleading keyword overlap)"
                    : "Role title does not match your target roles/tracks");
        }
        if (!missingSkills.isEmpty()) {
            missingReqs.add("Missing skills: " + String.join(", ", missingSkills.stream().limit(6).toList()));
        }
        if (jobSkills.isEmpty()) {
            missingReqs.add("Limited listing detail: required skills not structured in listing");
        }
        if (!expCompatible) {
            missingReqs.add("SENIOR".equals(jobExp)
                    ? "Listed as Senior experience level"
                    : "Requires " + (jobMinYears > 0 ? stripTrailingZero(jobMinYears) + "+ years" : "2+ years") + " full-time experience");
        }
        if (!locationEligible) {
            missingReqs.add(locReason);
        }
        if (availability == AvailabilityStatus.UNVERIFIED) {
            missingReqs.add("Application deadline/status not provided by source");
        }
        if (listing.getSalaryRange() == null || listing.getSalaryRange().isBlank()) {
            missingReqs.add("Compensation not specified by source");
        }

        String eligibilityLabel;
        boolean overallEligible = locationEligible && expCompatible && availability != AvailabilityStatus.CLOSED;
        if (availability == AvailabilityStatus.CLOSED) {
            eligibilityLabel = "Closed / expired";
        } else if (!locationEligible) {
            eligibilityLabel = "Location restricted";
        } else if (!expCompatible) {
            if ("SENIOR".equals(jobExp)) {
                eligibilityLabel = "Senior experience mismatch";
            } else if ("MID".equals(jobExp)) {
                eligibilityLabel = "Mid-level experience mismatch";
            } else {
                eligibilityLabel = "Requires " + (jobMinYears > 0 ? stripTrailingZero(jobMinYears) + "+ yrs" : "2+ yrs") + " experience";
            }
        } else if (listing.isIndiaEligible() && listing.isWorldwideRemote()) {
            eligibilityLabel = "India & Remote eligible";
        } else if (listing.isIndiaEligible()) {
            eligibilityLabel = "India eligible";
        } else {
            eligibilityLabel = "Remote worldwide eligible";
        }

        List<JobFinderDtos.MatchBreakdownItem> breakdown = List.of(
                new JobFinderDtos.MatchBreakdownItem("Skill Overlap", skillScore, 40, skillReason),
                new JobFinderDtos.MatchBreakdownItem("Role Relevance", roleScore, 25, roleReason),
                new JobFinderDtos.MatchBreakdownItem("Experience Fit", expScore, 15, expReason),
                new JobFinderDtos.MatchBreakdownItem("Location Eligibility", locScore, 15, locReason),
                new JobFinderDtos.MatchBreakdownItem("Education Match", eduScore, 5, eduReason)
        );

        return new MatchAssessment(
                total,
                overallEligible,
                eligibilityLabel,
                matchedSkills,
                missingSkills,
                reasons,
                missingReqs,
                breakdown
        );
    }

    public int compareDefaultPriority(JobFinderDtos.JobRecommendationItem a, JobFinderDtos.JobRecommendationItem b) {
        // 1. Eligible before ineligible
        int eligCmp = Boolean.compare(b.eligible(), a.eligible());
        if (eligCmp != 0) return eligCmp;

        // 2. Verified accepting applications (OPEN / CLOSING_SOON) prioritized over UNVERIFIED
        boolean aOpen = a.availabilityStatus() == AvailabilityStatus.OPEN || a.availabilityStatus() == AvailabilityStatus.CLOSING_SOON;
        boolean bOpen = b.availabilityStatus() == AvailabilityStatus.OPEN || b.availabilityStatus() == AvailabilityStatus.CLOSING_SOON;
        int openCmp = Boolean.compare(bOpen, aOpen);
        if (openCmp != 0) return openCmp;

        // 3. Role relevance tier (prefer candidate's target roles/tracks ahead of unrelated fresh jobs)
        int roleTierA = roleAlignmentTier(breakdownScore(a, "Role Relevance"));
        int roleTierB = roleAlignmentTier(breakdownScore(b, "Role Relevance"));
        int roleCmp = Integer.compare(roleTierB, roleTierA);
        if (roleCmp != 0) return roleCmp;

        // 4. Preferred location match
        int locCmp = Integer.compare(
                breakdownScore(b, "Location Eligibility") > 0 ? 1 : 0,
                breakdownScore(a, "Location Eligibility") > 0 ? 1 : 0
        );
        if (locCmp != 0) return locCmp;

        // 5. Recent posting priority
        int tierA = freshnessEvaluator.freshnessPriorityTier(a.postedAt());
        int tierB = freshnessEvaluator.freshnessPriorityTier(b.postedAt());
        int freshCmp = Integer.compare(tierB, tierA);
        if (freshCmp != 0) return freshCmp;

        // 6. Higher match score
        int scoreCmp = Integer.compare(b.matchScore(), a.matchScore());
        if (scoreCmp != 0) return scoreCmp;

        // 7. Newer exact posted timestamp
        if (a.postedAt() != null && b.postedAt() != null) {
            return b.postedAt().compareTo(a.postedAt());
        }
        return a.postedAt() != null ? -1 : (b.postedAt() != null ? 1 : 0);
    }

    private static int roleAlignmentTier(int roleScore) {
        if (roleScore >= 21) return 2;
        if (roleScore >= 14) return 1;
        return 0;
    }

    private static int breakdownScore(JobFinderDtos.JobRecommendationItem item, String criterion) {
        if (item == null || item.breakdown() == null) return 0;
        for (JobFinderDtos.MatchBreakdownItem b : item.breakdown()) {
            if (criterion.equals(b.criterion())) {
                return b.score();
            }
        }
        return 0;
    }

    private static String joinNonBlank(Collection<String> items) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            if (item != null && !item.isBlank()) {
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(item.trim());
            }
        }
        return sb.toString();
    }

    private static String stripTrailingZero(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static Set<String> normalizeSet(List<String> items) {
        Set<String> set = new LinkedHashSet<>();
        for (String item : items) {
            if (item != null && !item.isBlank()) {
                set.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return set;
    }

    private static boolean skillMatches(String jobSkill, Set<String> candidateLower) {
        if (jobSkill == null || jobSkill.isBlank()) {
            return false;
        }
        String jsLower = jobSkill.trim().toLowerCase(Locale.ROOT);
        if (candidateLower.contains(jsLower)) {
            return true;
        }
        for (String cand : candidateLower) {
            if (JobNormalizerSupport.containsExactSkill(cand, jsLower)
                    || JobNormalizerSupport.containsExactSkill(jsLower, cand)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> resolveCandidateFamilies(List<String> candidateRoles, List<String> candidateCategories) {
        Set<String> families = new LinkedHashSet<>();
        if (candidateCategories != null) {
            for (String category : candidateCategories) {
                if (category != null && !category.isBlank()) {
                    families.add(category.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        if (candidateRoles != null) {
            for (String role : candidateRoles) {
                if (role != null && !role.isBlank()) {
                    families.addAll(resolveTextFamilies(role.toLowerCase(Locale.ROOT)));
                }
            }
        }
        return families;
    }

    private static Set<String> resolveTextFamilies(String lowerText) {
        Set<String> families = new LinkedHashSet<>();
        if (lowerText == null || lowerText.isBlank()) {
            return families;
        }
        for (Map.Entry<String, List<String>> entry : ROLE_FAMILY_SYNONYMS.entrySet()) {
            for (String phrase : entry.getValue()) {
                if (lowerText.contains(phrase)) {
                    families.add(entry.getKey());
                    break;
                }
            }
        }
        return families;
    }

    private static boolean hasSpecificRoleOrSynonymMatch(String roleLower, String titleLower, Set<String> titleFamilies) {
        if (roleLower.isBlank() || titleLower.isBlank()) {
            return false;
        }
        if (titleLower.contains(roleLower) || roleLower.contains(titleLower)) {
            return true;
        }
        Set<String> roleFamilies = resolveTextFamilies(roleLower);
        if (!roleFamilies.isEmpty() && titleFamilies.stream().anyMatch(roleFamilies::contains)) {
            return true;
        }
        String[] tokens = roleLower.split("[^a-z0-9]+");
        int specificMatches = 0;
        for (String tok : tokens) {
            if (tok.length() >= 3 && !GENERIC_ROLE_TOKENS.contains(tok)
                    && JobNormalizerSupport.containsExactSkill(titleLower, tok)) {
                specificMatches++;
            }
        }
        return specificMatches >= 1;
    }
}
