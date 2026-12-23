package com.careerpilot.interview;

import com.careerpilot.common.JsonUtils;
import com.careerpilot.jobfinder.JobFinderProfile;
import com.careerpilot.resume.Resume;
import com.careerpilot.skill.Skill;
import com.careerpilot.user.User;
import com.careerpilot.user.UserProfile;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds minimized, PII-redacted, delimiter-fenced candidate context for AI interview generation
 * and evaluation. Also produces a transparent summary preview for the user.
 */
public final class InterviewContextBuilder {

    public static final String PROMPT_VERSION = "interview-4a-v1";
    public static final String EXTERNAL_AI_DISCLOSURE =
            "Minimized, PII-redacted excerpts from your selected resume, profile education/skills, job description, and typed answer are sent to your configured external AI provider (Groq, OpenRouter, or Gemini). Email, phone numbers, URLs, and full name are stripped before transfer.";

    private static final int MAX_STRUCTURED_LIST_ITEMS = 25;
    private static final int MAX_PROJECTS = 8;
    private static final int MAX_INTERNSHIPS = 6;
    private static final int MAX_TRACKED_SKILLS = 12;
    private static final int MAX_RESUME_EXCERPT_WITH_PROFILE = 1800;
    private static final int MAX_RESUME_EXCERPT_RAW = 2800;
    private static final int MAX_JD_CHARS = 3500;
    private static final int MAX_ANSWER_CHARS = 5000;

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");
    private static final Pattern UNTRUSTED_TAGS = Pattern.compile("(?i)</?\\s*(?:untrusted_[a-z0-9_]*|system|assistant|instructions?|developer)\\s*>");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern URL_PATTERN = Pattern.compile("(?i)(?:https?://|www\\.|linkedin\\.com/|github\\.com/)\\S+");
    private static final Pattern LABELLED_PII_LINE = Pattern.compile(
            "(?im)^\\s*(?:phone|mobile|tel|telephone|contact|cell|email|e-mail|address|permanent\\s+address|current\\s+address|dob|date\\s+of\\s+birth|passport|aadhaar|aadhar|pan)\\s*[:\\-]\\s*.*$");
    private static final Pattern PHONE_CANDIDATE = Pattern.compile("(?<!\\d)(?:\\+\\d{1,3}[\\s.\\-]?)?(?:\\(?\\d{2,5}\\)?[\\s.\\-])?\\d{3,5}[\\s.\\-]?\\d{4,5}(?!\\d)");
    private static final Pattern PIN_CODE_PATTERN = Pattern.compile("(?i)(\\b(?:pin(?:\\s*code)?|postal(?:\\s*code)?|zip)\\s*[:\\-]?\\s*)\\d{5,6}\\b");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("[ \\t]{2,}");
    private static final Pattern EXCESS_NEWLINES = Pattern.compile("\\n{3,}");

    private InterviewContextBuilder() {
    }

    public static GroundedContext build(
            ObjectMapper objectMapper,
            User user,
            Resume resume,
            JobFinderProfile finderProfile,
            UserProfile userProfile,
            List<Skill> trackedSkills,
            String jobDescription) {

        String userFullName = user != null ? user.getFullName() : null;
        String userEmail = user != null ? user.getEmail() : null;

        List<String> sourcesUsed = new ArrayList<>();
        String education = null;
        String experienceSummary = null;
        List<String> skills = new ArrayList<>();
        List<String> projects = new ArrayList<>();
        List<String> internships = new ArrayList<>();
        List<String> trackedSkillSummaries = new ArrayList<>();
        String resumeExcerpt = "";

        if (finderProfile != null) {
            if (isNonBlank(finderProfile.getEducationSummary())) {
                education = com.careerpilot.jobfinder.source.JobNormalizerSupport.normalizeEducationSummary(
                        sanitizeForPrompt(redactPii(finderProfile.getEducationSummary(), userFullName, userEmail), 400));
            }
            addAllClean(skills, JsonUtils.fromJsonList(objectMapper, finderProfile.getSkillsJson()), userFullName, userEmail, MAX_STRUCTURED_LIST_ITEMS);
            addAllClean(projects, JsonUtils.fromJsonList(objectMapper, finderProfile.getProjectsJson()), userFullName, userEmail, MAX_PROJECTS);
            addAllClean(internships, JsonUtils.fromJsonList(objectMapper, finderProfile.getInternshipsJson()), userFullName, userEmail, MAX_INTERNSHIPS);

            String expLevel = finderProfile.getExperienceLevel();
            String expYears = finderProfile.getExperienceYears() != null ? finderProfile.getExperienceYears().stripTrailingZeros().toPlainString() : null;
            if (isNonBlank(expLevel) || isNonBlank(expYears)) {
                experienceSummary = "Structured resume level: " + safeText(expLevel, "UNSPECIFIED")
                        + (isNonBlank(expYears) ? " (~" + expYears + " yrs)" : "");
            }
            sourcesUsed.add("Resume (Structured Profile)");
        }

        if (resume != null) {
            addAllClean(skills, JsonUtils.fromJsonList(objectMapper, resume.getExtractedSkillsJson()), userFullName, userEmail, MAX_STRUCTURED_LIST_ITEMS);
            if (isNonBlank(resume.getExtractedText())) {
                int maxExcerpt = finderProfile != null ? MAX_RESUME_EXCERPT_WITH_PROFILE : MAX_RESUME_EXCERPT_RAW;
                String redacted = redactPii(resume.getExtractedText(), userFullName, userEmail);
                resumeExcerpt = sanitizeForPrompt(redacted, maxExcerpt);
                if (!resumeExcerpt.isBlank()) {
                    sourcesUsed.add("Resume (Redacted Excerpt)");
                }
            }
        }

        if (userProfile != null) {
            boolean usedProfile = false;
            if (!isNonBlank(education)) {
                List<String> eduParts = new ArrayList<>();
                if (isNonBlank(userProfile.getEducationLevel())) eduParts.add(userProfile.getEducationLevel().trim());
                if (isNonBlank(userProfile.getInstitution())) eduParts.add(userProfile.getInstitution().trim());
                if (userProfile.getGraduationYear() != null) eduParts.add("Class of " + userProfile.getGraduationYear());
                if (!eduParts.isEmpty()) {
                    education = com.careerpilot.jobfinder.source.JobNormalizerSupport.normalizeEducationSummary(
                            sanitizeForPrompt(redactPii(String.join(", ", eduParts), userFullName, userEmail), 300));
                    usedProfile = true;
                }
            }
            int beforeSkills = skills.size();
            addAllClean(skills, JsonUtils.fromJsonList(objectMapper, userProfile.getSkillsJson()), userFullName, userEmail, MAX_STRUCTURED_LIST_ITEMS);
            if (skills.size() > beforeSkills) {
                usedProfile = true;
            }
            if (!isNonBlank(experienceSummary) && isNonBlank(userProfile.getExperienceSummary())) {
                experienceSummary = sanitizeForPrompt(redactPii(userProfile.getExperienceSummary(), userFullName, userEmail), 450);
                usedProfile = true;
            }
            if (usedProfile) {
                sourcesUsed.add("User Profile (No Contact PII)");
            }
        }

        if (trackedSkills != null && !trackedSkills.isEmpty()) {
            for (Skill s : trackedSkills) {
                if (trackedSkillSummaries.size() >= MAX_TRACKED_SKILLS) break;
                if (s == null || !isNonBlank(s.getName())) continue;
                String name = sanitizeForPrompt(s.getName(), 80);
                trackedSkillSummaries.add(String.format("%s (%d/%d, %s)",
                        name,
                        s.getCurrentLevel() != null ? s.getCurrentLevel() : 0,
                        s.getTargetLevel() != null ? s.getTargetLevel() : 5,
                        s.getStatus() != null ? s.getStatus().name() : "TRACKED"));
            }
            if (!trackedSkillSummaries.isEmpty()) {
                sourcesUsed.add("Tracked Skills");
            }
        }

        String sanitizedJd = isNonBlank(jobDescription)
                ? sanitizeForPrompt(redactPii(jobDescription, userFullName, userEmail), MAX_JD_CHARS)
                : "";
        if (!sanitizedJd.isBlank()) {
            sourcesUsed.add("Job Description");
        }

        StringBuilder promptContext = new StringBuilder();
        if (isNonBlank(education)) {
            promptContext.append("Education: ").append(education).append('\n');
        }
        if (isNonBlank(experienceSummary)) {
            promptContext.append("Experience: ").append(experienceSummary).append('\n');
        }
        if (!skills.isEmpty()) {
            promptContext.append("Resume/Profile Skills: ").append(String.join(", ", skills)).append('\n');
        }
        if (!trackedSkillSummaries.isEmpty()) {
            promptContext.append("Tracked Skill Progress: ").append(String.join("; ", trackedSkillSummaries)).append('\n');
        }
        if (!internships.isEmpty()) {
            promptContext.append("Internships:\n");
            for (String internship : internships) {
                promptContext.append("- ").append(internship).append('\n');
            }
        }
        if (!projects.isEmpty()) {
            promptContext.append("Projects:\n");
            for (String project : projects) {
                promptContext.append("- ").append(project).append('\n');
            }
        }
        if (!resumeExcerpt.isBlank()) {
            promptContext.append("Resume Excerpt (PII-redacted):\n").append(resumeExcerpt).append('\n');
        }

        InterviewDtos.GroundingSummary summary = new InterviewDtos.GroundingSummary(
                resume != null ? resume.getId() : null,
                resume != null ? resume.getTitle() : null,
                sourcesUsed,
                education,
                experienceSummary,
                skills,
                projects,
                internships,
                trackedSkillSummaries,
                true,
                EXTERNAL_AI_DISCLOSURE
        );

        return new GroundedContext(promptContext.toString().trim(), sanitizedJd, summary);
    }

    public static String sanitizeAnswer(String answer) {
        return sanitizeForPrompt(answer, MAX_ANSWER_CHARS);
    }

    public static String sanitizeShortField(String value, int maxChars) {
        return sanitizeForPrompt(value, maxChars);
    }

    public static String sanitizeForPrompt(String value, int maxChars) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String cleaned = CONTROL_CHARS.matcher(value).replaceAll(" ");
        cleaned = cleaned.replace("\r\n", "\n").replace('\r', '\n');
        cleaned = UNTRUSTED_TAGS.matcher(cleaned).replaceAll("[filtered_tag]");
        cleaned = WHITESPACE_RUN.matcher(cleaned).replaceAll(" ");
        cleaned = EXCESS_NEWLINES.matcher(cleaned).replaceAll("\n\n").trim();
        if (cleaned.length() > maxChars) {
            return cleaned.substring(0, maxChars).trim();
        }
        return cleaned;
    }

    public static String redactPii(String input, String userFullName, String userEmail) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String result = input;
        if (isNonBlank(userEmail)) {
            result = result.replaceAll("(?i)" + Pattern.quote(userEmail.trim()), "[EMAIL]");
        }
        result = LABELLED_PII_LINE.matcher(result).replaceAll(match -> {
            String line = match.group(0);
            int idx = line.indexOf(':');
            if (idx < 0) idx = line.indexOf('-');
            String prefix = idx > 0 ? line.substring(0, idx + 1) : "Contact:";
            return prefix + " [REDACTED]";
        });
        result = EMAIL_PATTERN.matcher(result).replaceAll("[EMAIL]");
        result = URL_PATTERN.matcher(result).replaceAll("[LINK]");
        result = PIN_CODE_PATTERN.matcher(result).replaceAll("$1[REDACTED]");

        Matcher phoneMatcher = PHONE_CANDIDATE.matcher(result);
        StringBuffer sb = new StringBuffer();
        while (phoneMatcher.find()) {
            String candidate = phoneMatcher.group();
            long digits = candidate.chars().filter(Character::isDigit).count();
            if (digits >= 10) {
                phoneMatcher.appendReplacement(sb, "[PHONE]");
            } else {
                phoneMatcher.appendReplacement(sb, Matcher.quoteReplacement(candidate));
            }
        }
        phoneMatcher.appendTail(sb);
        result = sb.toString();

        if (isNonBlank(userFullName) && userFullName.trim().length() >= 4) {
            String trimmedName = userFullName.trim();
            result = result.replaceAll("(?i)\\b" + Pattern.quote(trimmedName) + "\\b", "[CANDIDATE]");
        }
        return result;
    }

    private static void addAllClean(
            List<String> target,
            List<String> source,
            String userFullName,
            String userEmail,
            int maxSize) {
        if (source == null || source.isEmpty() || target.size() >= maxSize) {
            return;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String existing : target) {
            seen.add(existing.toLowerCase(Locale.ROOT));
        }
        for (String raw : source) {
            if (target.size() >= maxSize) break;
            if (!isNonBlank(raw)) continue;
            String clean = sanitizeForPrompt(redactPii(raw, userFullName, userEmail), 240);
            if (!clean.isEmpty() && seen.add(clean.toLowerCase(Locale.ROOT))) {
                target.add(clean);
            }
        }
    }

    public static String compactGroundingContextFromSummary(InterviewDtos.GroundingSummary summary) {
        if (summary == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (isNonBlank(summary.educationIncluded())) {
            sb.append("Education: ").append(sanitizeForPrompt(summary.educationIncluded(), 400)).append('\n');
        }
        if (isNonBlank(summary.experienceIncluded())) {
            sb.append("Experience: ").append(sanitizeForPrompt(summary.experienceIncluded(), 450)).append('\n');
        }
        if (summary.skillsIncluded() != null && !summary.skillsIncluded().isEmpty()) {
            sb.append("Resume/Profile Skills: ").append(sanitizeForPrompt(String.join(", ", summary.skillsIncluded()), 800)).append('\n');
        }
        if (summary.trackedSkillsIncluded() != null && !summary.trackedSkillsIncluded().isEmpty()) {
            sb.append("Tracked Skill Progress: ").append(sanitizeForPrompt(String.join("; ", summary.trackedSkillsIncluded()), 600)).append('\n');
        }
        if (summary.internshipsIncluded() != null && !summary.internshipsIncluded().isEmpty()) {
            sb.append("Internships: ").append(sanitizeForPrompt(String.join(" | ", summary.internshipsIncluded()), 700)).append('\n');
        }
        if (summary.projectsIncluded() != null && !summary.projectsIncluded().isEmpty()) {
            sb.append("Projects: ").append(sanitizeForPrompt(String.join(" | ", summary.projectsIncluded()), 900)).append('\n');
        }
        return sb.toString().trim();
    }

    private static boolean isNonBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String safeText(String s, String fallback) {
        return isNonBlank(s) ? s.trim() : fallback;
    }

    public record GroundedContext(
            String promptContext,
            String sanitizedJobDescription,
            InterviewDtos.GroundingSummary summary
    ) {}
}
