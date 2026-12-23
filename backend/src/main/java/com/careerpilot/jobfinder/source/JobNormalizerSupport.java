package com.careerpilot.jobfinder.source;

import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JobNormalizerSupport {

    private static final Pattern BLOCK_HTML_TAG_PATTERN = Pattern.compile("</?(?:p|br|div|li|ul|ol|h[1-6]|tr|td|th)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern CAMEL_ROLE_SUFFIX_PATTERN = Pattern.compile(
            "([a-z0-9])((?:Engineer|Developer|Tester|Testing|Analyst|Stack|Trainee|Intern|Associate|Automation|Architect|Specialist|Manager)(?![a-z]))"
    );
    private static final Pattern YEARS_RANGE_PATTERN = Pattern.compile("(\\d{1,2})\\s*(?:-|to)\\s*(\\d{1,2})\\s*\\+?\\s*(?:years|yrs|y(?![a-z0-9]))", Pattern.CASE_INSENSITIVE);
    private static final Pattern YEARS_MIN_PATTERN = Pattern.compile("(\\d{1,2})\\s*\\+?\\s*(?:years|yrs)(?:\\s+(?:of\\s+)?experience)?", Pattern.CASE_INSENSITIVE);

    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Spring Boot", "Spring", "Spring Security", "Hibernate", "JPA", "Maven", "Gradle",
            "Python", "Django", "Flask", "FastAPI",
            "JavaScript", "TypeScript", "React", "Angular", "Vue", "Node.js", "Next.js", "Express.js", "NestJS",
            "HTML", "CSS", "Tailwind CSS", "Bootstrap",
            "Go", "Rust", "Kotlin", "Scala", "Ruby", "Ruby on Rails", "PHP", "Swift", "Dart", "Flutter",
            "C", "C++", "C#", ".NET", "Embedded C", "RTOS", "Verilog", "SystemVerilog", "VHDL", "VLSI", "FPGA", "ASIC", "RTL",
            "STM32", "ARM", "IoT", "PCB", "MATLAB", "CAN Bus", "UART", "SPI", "I2C", "AUTOSAR", "Arduino", "Raspberry Pi", "Microcontroller",
            "SQL", "MySQL", "PostgreSQL", "Oracle", "SQLite", "MongoDB", "Redis", "Kafka", "RabbitMQ", "Elasticsearch",
            "Docker", "Kubernetes", "AWS", "Azure", "GCP", "Terraform", "Ansible", "Jenkins", "GitHub Actions", "CI/CD",
            "Linux", "Bash", "Git",
            "Selenium", "Playwright", "Cypress", "JUnit", "Mockito", "TestNG", "Appium", "JMeter", "Postman", "Jira", "API Testing", "Manual Testing",
            "REST API", "GraphQL", "gRPC", "Microservices",
            "Power BI", "Tableau", "Looker", "Excel", "Pandas", "NumPy", "Scikit-learn", "Machine Learning",
            "Deep Learning", "NLP", "Computer Vision", "TensorFlow", "PyTorch",
            "Snowflake", "Databricks", "Apache Spark", "Airflow", "dbt"
    );

    private static final java.util.Set<String> AMBIGUOUS_DESCRIPTION_SKILLS = java.util.Set.of("Go");

    private static final java.util.Map<String, String> KNOWN_SKILL_ALIASES = buildKnownSkillAliases();

    private static java.util.Map<String, String> buildKnownSkillAliases() {
        java.util.Map<String, String> map = new java.util.LinkedHashMap<>();
        for (String skill : KNOWN_SKILLS) {
            map.put(skill.toLowerCase(Locale.ROOT), skill);
        }
        map.put("golang", "Go");
        map.put("spring-boot", "Spring Boot");
        map.put("springboot", "Spring Boot");
        map.put("node", "Node.js");
        map.put("nodejs", "Node.js");
        map.put("next", "Next.js");
        map.put("nextjs", "Next.js");
        map.put("react.js", "React");
        map.put("reactjs", "React");
        map.put("angular.js", "Angular");
        map.put("angularjs", "Angular");
        map.put("vue.js", "Vue");
        map.put("vuejs", "Vue");
        map.put("express", "Express.js");
        map.put("expressjs", "Express.js");
        map.put("postgres", "PostgreSQL");
        map.put("k8s", "Kubernetes");
        map.put("csharp", "C#");
        map.put("dotnet", ".NET");
        map.put("cpp", "C++");
        map.put("js", "JavaScript");
        map.put("ts", "TypeScript");
        map.put("html5", "HTML");
        map.put("css3", "CSS");
        map.put("tailwind", "Tailwind CSS");
        map.put("rest", "REST API");
        map.put("rest apis", "REST API");
        map.put("restful", "REST API");
        map.put("restful api", "REST API");
        map.put("cicd", "CI/CD");
        map.put("github-actions", "GitHub Actions");
        map.put("powerbi", "Power BI");
        map.put("embedded-c", "Embedded C");
        map.put("can-bus", "CAN Bus");
        map.put("api-testing", "API Testing");
        map.put("manual-testing", "Manual Testing");
        map.put("machine-learning", "Machine Learning");
        map.put("deep-learning", "Deep Learning");
        map.put("computer-vision", "Computer Vision");
        map.put("scikit learn", "Scikit-learn");
        map.put("sklearn", "Scikit-learn");
        map.put("spark", "Apache Spark");
        map.put("rails", "Ruby on Rails");
        return java.util.Collections.unmodifiableMap(map);
    }

    private static final Set<String> INDIA_TOKENS = Set.of(
            "india", "bengaluru", "bangalore", "hyderabad", "pune", "mumbai",
            "chennai", "noida", "gurugram", "gurgaon", "delhi", "kolkata", "kochi", "ahmedabad",
            "coimbatore", "thiruvananthapuram", "trivandrum", "jaipur", "indore", "chandigarh",
            "bhubaneswar", "mysuru", "mysore", "nagpur", "visakhapatnam", "mohali", "vadodara", "surat"
    );

    private static final Set<String> NON_INDIA_COUNTRY_OR_REGION_TOKENS = Set.of(
            "united states", "usa", "u.s.", "us", "canada", "uk", "united kingdom", "london",
            "europe", "european union", "eu", "emea", "latam", "north america", "south america",
            "americas", "germany", "berlin", "munich", "france", "paris", "spain", "madrid",
            "barcelona", "netherlands", "amsterdam", "poland", "brazil", "mexico", "australia",
            "sydney", "melbourne", "singapore", "japan", "ireland", "dublin", "sweden", "switzerland"
    );

    private JobNormalizerSupport() {
    }

    private static final Set<String> TRACKING_QUERY_PARAMS = Set.of(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "utm_id", "ref", "source", "trk", "fbclid", "gclid", "mc_cid", "mc_eid", "gh_src"
    );
    private static final Pattern GRAD_YEAR_CONTEXT_PATTERN = Pattern.compile(
            "(?:graduat\\w*|class\\s+of|batch|pass(?:ing|ed)?\\s+out)[^0-9]{0,20}(20[1-3]\\d)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(20[1-3]\\d)\\b");

    public static String canonicalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        int hashIdx = trimmed.indexOf('#');
        if (hashIdx >= 0) {
            trimmed = trimmed.substring(0, hashIdx);
        }
        try {
            java.net.URI uri = java.net.URI.create(trimmed);
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "https";
            String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.ROOT) : "";
            int port = uri.getPort();
            boolean defaultPort = port == -1 || ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
            String path = uri.getRawPath() != null ? uri.getRawPath() : "";
            while (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            String rawQuery = uri.getRawQuery();
            String normalizedQuery = "";
            if (rawQuery != null && !rawQuery.isBlank()) {
                List<String> kept = new ArrayList<>();
                for (String pair : rawQuery.split("&")) {
                    if (pair.isBlank()) continue;
                    int eq = pair.indexOf('=');
                    String key = (eq >= 0 ? pair.substring(0, eq) : pair).trim().toLowerCase(Locale.ROOT);
                    if (TRACKING_QUERY_PARAMS.contains(key)) {
                        continue;
                    }
                    kept.add(pair);
                }
                kept.sort(String::compareTo);
                normalizedQuery = String.join("&", kept);
            }
            if (host.isEmpty()) {
                return trimmed.replaceAll("/+$", "").toLowerCase(Locale.ROOT);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(scheme).append("://").append(host);
            if (!defaultPort) {
                sb.append(':').append(port);
            }
            sb.append(path);
            if (!normalizedQuery.isEmpty()) {
                sb.append('?').append(normalizedQuery);
            }
            return sb.toString();
        } catch (Exception ex) {
            return trimmed.replaceAll("/+$", "").toLowerCase(Locale.ROOT);
        }
    }

    public static String buildCanonicalIdentityKey(String sourceName, String sourceJobId, String applyUrl) {
        String src = sourceName != null ? sourceName.trim().toUpperCase(Locale.ROOT) : "";
        if (sourceJobId != null && !sourceJobId.isBlank()) {
            return src + "::" + sourceJobId.trim().toLowerCase(Locale.ROOT);
        }
        String canonUrl = canonicalizeUrl(applyUrl);
        return canonUrl.isEmpty() ? "" : "URL::" + canonUrl;
    }

    public static String shortHash(String input) {
        return sha256Hex(input == null ? "" : input).substring(0, 10);
    }

    public static Integer extractGraduationYear(String educationSummary) {
        if (educationSummary == null || educationSummary.isBlank()) {
            return null;
        }
        Matcher ctxMatcher = GRAD_YEAR_CONTEXT_PATTERN.matcher(educationSummary);
        if (ctxMatcher.find()) {
            return Integer.parseInt(ctxMatcher.group(1));
        }
        Matcher anyMatcher = YEAR_PATTERN.matcher(educationSummary);
        Integer latest = null;
        while (anyMatcher.find()) {
            int yr = Integer.parseInt(anyMatcher.group(1));
            if (latest == null || yr > latest) {
                latest = yr;
            }
        }
        return latest;
    }

    public static String buildDedupKey(String company, String title, String applyUrl) {
        return buildDedupKey(company, title, null, null, false, false, applyUrl);
    }

    public static String buildDedupKey(
            String company,
            String title,
            String location,
            String remoteType,
            boolean indiaEligible,
            boolean worldwideRemote,
            String applyUrl) {
        String c = normalizeToken(company);
        String t = normalizeToken(title);
        if (c.isEmpty() || t.isEmpty()) {
            String urlKey = normalizeToken(applyUrl);
            return urlKey.length() <= 240 ? urlKey : sha256Hex(urlKey);
        }

        String locBucket = resolveLocationBucket(location, remoteType, indiaEligible, worldwideRemote);
        String raw = c + "|" + t + "|" + locBucket;
        if (raw.length() <= 240) {
            return raw;
        }
        return sha256Hex(raw);
    }

    private static String resolveLocationBucket(
            String location,
            String remoteType,
            boolean indiaEligible,
            boolean worldwideRemote) {
        if (indiaEligible) {
            return "india";
        }
        if (worldwideRemote) {
            return "worldwide-remote";
        }
        String rt = (remoteType != null && !remoteType.isBlank()) ? remoteType.trim().toLowerCase(Locale.ROOT) : "unknown";
        String locNorm = normalizeToken(location);
        return locNorm.isEmpty() ? rt : locNorm + "-" + rt;
    }

    public static String normalizeToken(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim()
                .replace(" ", "-");
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            return Integer.toHexString(input.hashCode());
        }
    }

    public static LocalDateTime parseDateTimeNullable(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return OffsetDateTime.parse(trimmed).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
        }
        try {
            return ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
        }
        try {
            return LocalDateTime.parse(trimmed);
        } catch (Exception ignored) {
        }
        try {
            return LocalDate.parse(trimmed).atStartOfDay();
        } catch (Exception ignored) {
        }
        try {
            return Instant.parse(trimmed).atZone(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) {
        }
        return null;
    }

    public static LocalDateTime parseEpochSecondsNullable(Long seconds) {
        if (seconds == null || seconds <= 0) {
            return null;
        }
        return Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    public static LocalDateTime parseEpochMillisNullable(Long millis) {
        if (millis == null || millis <= 0) {
            return null;
        }
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    public record LocationClassification(
            String remoteType,
            boolean indiaEligible,
            boolean worldwideRemote,
            String restrictionNote
    ) {}

    public static LocationClassification classifyLocation(String location, String description, Boolean remoteHint) {
        String locLower = location == null ? "" : location.toLowerCase(Locale.ROOT);
        String descLower = description == null ? "" : description.toLowerCase(Locale.ROOT);

        boolean indiaMentioned = INDIA_TOKENS.stream().anyMatch(tok -> containsWholeWord(locLower, tok))
                || containsWholeWord(locLower, "ind")
                || containsExplicitIndiaDescription(descLower);
        boolean globalKeywordsInLoc = locLower.contains("anywhere")
                || locLower.contains("worldwide")
                || locLower.contains("global");
        boolean globalKeywordsInDesc = descLower.contains("work from anywhere")
                || descLower.contains("remote worldwide")
                || descLower.contains("anywhere in the world");

        boolean descRestriction = containsExplicitRestrictionPhrase(descLower);
        boolean countryPinnedWithoutGlobalOrIndia = !indiaMentioned && !globalKeywordsInLoc
                && containsRestrictedLocationCountry(locLower);

        boolean restrictedRegion = descRestriction || countryPinnedWithoutGlobalOrIndia;

        boolean looksRemote = Boolean.TRUE.equals(remoteHint)
                || locLower.contains("remote")
                || globalKeywordsInLoc;

        boolean purelyGenericRemoteLoc = locLower.isBlank()
                || locLower.equals("remote")
                || locLower.equals("worldwide")
                || locLower.equals("anywhere")
                || globalKeywordsInLoc;

        boolean globalRemote = !restrictedRegion && (globalKeywordsInLoc
                || globalKeywordsInDesc
                || (looksRemote && purelyGenericRemoteLoc));

        String remoteType = looksRemote
                ? "REMOTE"
                : (locLower.contains("hybrid") ? "HYBRID" : (locLower.isBlank() ? "UNKNOWN" : "ONSITE"));

        String note = null;
        if (restrictedRegion && !indiaMentioned) {
            note = location != null && !location.isBlank()
                    ? "Restricted geography: " + location.trim()
                    : "Restricted geography (not India/global remote)";
        } else if (!indiaMentioned && !globalRemote) {
            note = location != null && !location.isBlank()
                    ? "Location: " + location.trim()
                    : "Eligibility location not specified";
        }

        return new LocationClassification(
                remoteType,
                indiaMentioned,
                globalRemote,
                note
        );
    }

    private static boolean containsRestrictedLocationCountry(String locLower) {
        if (locLower.isBlank()) {
            return false;
        }
        if (containsExplicitRestrictionPhrase(locLower)) {
            return true;
        }
        for (String region : NON_INDIA_COUNTRY_OR_REGION_TOKENS) {
            if (containsWholeWordFast(locLower, region, false)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsExplicitIndiaDescription(String descLower) {
        if (descLower == null || descLower.isBlank()) {
            return false;
        }
        return descLower.contains("based in india")
                || descLower.contains("located in india")
                || descLower.contains("hiring in india")
                || descLower.contains("hiring across india")
                || descLower.contains("work from anywhere in india")
                || descLower.contains("remote - india")
                || descLower.contains("remote (india)");
    }

    private static boolean containsExplicitRestrictionPhrase(String text) {
        return text.contains("us only")
                || text.contains("usa only")
                || text.contains("u.s. only")
                || text.contains("united states only")
                || text.contains("must be located in the us")
                || text.contains("must reside in the us")
                || text.contains("authorized to work in the united states")
                || text.contains("authorized to work in the us")
                || text.contains("uk only")
                || text.contains("eu only")
                || text.contains("europe only")
                || text.contains("european union only")
                || text.contains("canada only")
                || text.contains("emea only")
                || text.contains("latam only")
                || text.contains("north america only")
                || text.contains("americas only")
                || text.contains("excluding india");
    }

    public record ExperienceClassification(
            BigDecimal minYears,
            BigDecimal maxYears,
            String level
    ) {}

    private record ExtractedYears(BigDecimal minYears, BigDecimal maxYears) {}

    public static ExperienceClassification classifyExperience(String title, String description, String explicitLevel) {
        String titleLower = normalizeTitleForRoleMatching(title);
        String explicitLower = explicitLevel == null ? "" : explicitLevel.toLowerCase(Locale.ROOT);
        String descLower = description == null ? "" : description.toLowerCase(Locale.ROOT);
        String combinedText = (titleLower + " " + explicitLower + " " + descLower).trim();

        ExtractedYears extracted = extractRequiredYears(combinedText);
        BigDecimal minYears = extracted.minYears();
        BigDecimal maxYears = extracted.maxYears();

        boolean seniorTitle = containsWholeWord(titleLower, "senior")
                || containsWholeWord(titleLower, "staff")
                || containsWholeWord(titleLower, "principal")
                || containsWholeWord(titleLower, "lead")
                || containsWholeWord(titleLower, "architect")
                || containsWholeWord(titleLower, "manager")
                || containsWholeWord(titleLower, "director")
                || containsWholeWord(titleLower, "head")
                || containsWholeWord(titleLower, "vp")
                || containsWholeWord(titleLower, "sr")
                || containsWholeWord(titleLower, "iii")
                || containsWholeWord(titleLower, "iv");

        if (seniorTitle || (minYears != null && minYears.compareTo(BigDecimal.valueOf(5)) >= 0)) {
            return new ExperienceClassification(minYears, maxYears, "SENIOR");
        }

        boolean midLevelTierTitle = containsWholeWord(titleLower, "ii")
                && Pattern.compile("\\b(?:engineer|developer|sde|sdet|analyst|scientist|specialist|consultant)\\b").matcher(titleLower).find();

        if ((minYears != null && minYears.compareTo(BigDecimal.valueOf(2)) > 0) || midLevelTierTitle) {
            return new ExperienceClassification(minYears, maxYears, "MID");
        }

        boolean explicitFresherTitle = containsWholeWord(titleLower, "intern")
                || containsWholeWord(titleLower, "internship")
                || containsWholeWord(titleLower, "fresher")
                || containsWholeWord(titleLower, "trainee")
                || containsWholeWord(titleLower, "graduate")
                || containsWholeWord(titleLower, "apprentice")
                || containsWholeWord(titleLower, "campus")
                || titleLower.contains("new grad")
                || titleLower.contains("university grad")
                || titleLower.contains("college grad")
                || titleLower.contains("entry level")
                || titleLower.contains("entry-level")
                || titleLower.contains("early career");

        boolean explicitLevelFresher = !explicitLower.isBlank() && (
                containsWholeWord(explicitLower, "intern")
                        || containsWholeWord(explicitLower, "internship")
                        || containsWholeWord(explicitLower, "fresher")
                        || containsWholeWord(explicitLower, "trainee")
                        || containsWholeWord(explicitLower, "graduate")
                        || explicitLower.contains("entry level")
                        || explicitLower.contains("entry-level")
                        || explicitLower.equals("entry")
        );

        boolean explicitFresherDescription = descLower.contains("graduate engineer trainee")
                || descLower.contains("graduate trainee")
                || descLower.contains("campus hire")
                || descLower.contains("freshers welcome")
                || descLower.contains("fresher hiring")
                || descLower.contains("0-1 year")
                || descLower.contains("0-2 year")
                || descLower.contains("0 to 1 year")
                || descLower.contains("0 to 2 year")
                || descLower.contains("0 years");

        if (explicitFresherTitle || explicitLevelFresher || explicitFresherDescription) {
            return new ExperienceClassification(
                    minYears != null ? minYears : BigDecimal.ZERO,
                    maxYears != null ? maxYears : BigDecimal.ONE,
                    "FRESHER"
            );
        }

        if (containsWholeWord(titleLower, "junior")
                || containsWholeWord(titleLower, "jr")
                || containsWholeWord(titleLower, "associate")
                || (!explicitLower.isBlank() && (containsWholeWord(explicitLower, "junior") || containsWholeWord(explicitLower, "associate")))
                || (minYears != null && minYears.compareTo(BigDecimal.valueOf(2)) <= 0)) {
            return new ExperienceClassification(minYears, maxYears, "JUNIOR");
        }

        return new ExperienceClassification(minYears, maxYears, "UNSPECIFIED");
    }

    private static ExtractedYears extractRequiredYears(String lowerText) {
        if (lowerText == null || lowerText.isBlank()) {
            return new ExtractedYears(null, null);
        }

        Matcher rangeMatcher = YEARS_RANGE_PATTERN.matcher(lowerText);
        while (rangeMatcher.find()) {
            String context = contextWindow(lowerText, rangeMatcher.start(), rangeMatcher.end());
            if (isCompanyHistoryContext(context) || isPreferredOnlyContext(context)) {
                continue;
            }
            return new ExtractedYears(
                    new BigDecimal(rangeMatcher.group(1)),
                    new BigDecimal(rangeMatcher.group(2))
            );
        }

        Matcher minMatcher = YEARS_MIN_PATTERN.matcher(lowerText);
        while (minMatcher.find()) {
            String context = contextWindow(lowerText, minMatcher.start(), minMatcher.end());
            if (isCompanyHistoryContext(context) || isPreferredOnlyContext(context)) {
                continue;
            }
            return new ExtractedYears(new BigDecimal(minMatcher.group(1)), null);
        }

        return new ExtractedYears(null, null);
    }

    private static String contextWindow(String text, int start, int end) {
        int minFrom = Math.max(0, start - 45);
        int from = start;
        while (from > minFrom) {
            char ch = text.charAt(from - 1);
            if (ch == '\n' || ch == ';' || ch == '!' || ch == '?') {
                break;
            }
            if (ch == '.' && (from < text.length() && Character.isWhitespace(text.charAt(from)))) {
                break;
            }
            from--;
        }
        int maxTo = Math.min(text.length(), end + 55);
        int to = end;
        while (to < maxTo) {
            char ch = text.charAt(to);
            if (ch == '\n' || ch == ';' || ch == '!' || ch == '?') {
                break;
            }
            if (ch == '.' && (to + 1 >= text.length() || Character.isWhitespace(text.charAt(to + 1)))) {
                break;
            }
            to++;
        }
        return text.substring(from, to);
    }

    private static boolean isCompanyHistoryContext(String context) {
        return context.contains("years ago")
                || context.contains("year history")
                || context.contains("founded")
                || context.contains("in business")
                || context.contains("celebrating")
                || context.contains("established");
    }

    private static boolean isPreferredOnlyContext(String context) {
        boolean hasPreferred = context.contains("preferred")
                || context.contains("nice to have")
                || context.contains("nice-to-have")
                || context.contains("a plus")
                || context.contains("bonus")
                || context.contains("advantageous")
                || context.contains("desirable");
        boolean hasRequired = context.contains("required")
                || context.contains("minimum")
                || context.contains("at least")
                || context.contains("must have");
        return hasPreferred && !hasRequired;
    }

    private static boolean containsWholeWord(String lowerText, String word) {
        if (lowerText == null || lowerText.isBlank() || word == null || word.isBlank()) {
            return false;
        }
        return containsWholeWordFast(lowerText, word.toLowerCase(Locale.ROOT), false);
    }

    public static String normalizeTitleForRoleMatching(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return "";
        }
        String split = CAMEL_ROLE_SUFFIX_PATTERN.matcher(rawTitle).replaceAll("$1 $2");
        return WHITESPACE_PATTERN.matcher(split).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    public static String classifyRoleCategory(String title, List<String> tags, String description) {
        String normTitle = normalizeTitleForRoleMatching(title).toLowerCase(Locale.ROOT);
        if (isExplicitlyNonTechTitle(normTitle)) {
            return "OTHER";
        }
        String titleAndTags = (normTitle + " "
                + (tags == null ? "" : String.join(" ", tags))).toLowerCase(Locale.ROOT);
        String fromTitleAndTags = matchCategoryText(titleAndTags, false);
        if (!"OTHER".equals(fromTitleAndTags)) {
            return fromTitleAndTags;
        }
        String fullDesc = description == null ? "" : description.toLowerCase(Locale.ROOT);
        // Never use bare "engineer"/"developer" in long descriptions to stamp non-software roles as SOFTWARE
        String fromDesc = matchCategoryText(fullDesc, false);
        if (!"OTHER".equals(fromDesc)) {
            return fromDesc;
        }
        return matchCategoryText(titleAndTags, true);
    }

    public static boolean isExplicitlyNonTechTitle(String lowerTitle) {
        if (lowerTitle == null || lowerTitle.isBlank()) {
            return false;
        }
        return lowerTitle.contains("account executive")
                || lowerTitle.contains("sales development")
                || lowerTitle.contains("business development")
                || lowerTitle.contains("inside sales")
                || lowerTitle.contains("sales specialist")
                || lowerTitle.contains("sales officer")
                || lowerTitle.contains("sales representative")
                || lowerTitle.contains("territory sales")
                || lowerTitle.contains("retail development")
                || lowerTitle.contains("founding gtm")
                || lowerTitle.contains("account manager")
                || lowerTitle.contains("digital marketing")
                || lowerTitle.contains("influencer marketing")
                || lowerTitle.contains("email marketing")
                || lowerTitle.contains("social media")
                || lowerTitle.contains("content writer")
                || lowerTitle.contains("content creator")
                || lowerTitle.contains("copywriter")
                || lowerTitle.contains("video editor")
                || lowerTitle.contains("videoeditor")
                || lowerTitle.contains("instructional design")
                || lowerTitle.contains("recruiter")
                || lowerTitle.contains("talent acquisition")
                || lowerTitle.contains("total rewards")
                || lowerTitle.contains("human resources")
                || containsWholeWord(lowerTitle, "hr")
                || lowerTitle.contains("people support")
                || lowerTitle.contains("people operations")
                || lowerTitle.contains("employee relations")
                || lowerTitle.contains("payroll")
                || lowerTitle.contains("community & belonging")
                || lowerTitle.contains("accounts assistant")
                || lowerTitle.contains("accounting assistant")
                || lowerTitle.contains("accounts receivable")
                || lowerTitle.contains("accounts payable")
                || lowerTitle.contains("accounting analyst")
                || lowerTitle.contains("corporate accounting")
                || lowerTitle.contains("accountant")
                || lowerTitle.contains("bookkeeping")
                || lowerTitle.contains("legal entity controller")
                || lowerTitle.contains("legal analyst")
                || lowerTitle.contains("technical support")
                || lowerTitle.contains("customer support")
                || lowerTitle.contains("customer service")
                || lowerTitle.contains("customer success")
                || lowerTitle.contains("product support")
                || lowerTitle.contains("help desk")
                || lowerTitle.contains("service desk")
                || lowerTitle.contains("data rater")
                || lowerTitle.contains("data annotat")
                || lowerTitle.contains("freelance audio")
                || lowerTitle.contains("english speakers")
                || lowerTitle.contains("transcriptionist")
                || lowerTitle.contains("water science")
                || lowerTitle.contains("environmental engineer")
                || lowerTitle.contains("civil engineer")
                || lowerTitle.contains("mechanical engineer")
                || lowerTitle.contains("online programming tutor")
                || containsWholeWord(lowerTitle, "tutor");
    }

    private static String matchCategoryText(String text, boolean allowGenericEngineer) {
        if (!text.contains("asset management") && !text.contains("servicenow") && (
                text.contains("embedded") || text.contains("firmware") || text.contains("vlsi")
                        || text.contains("verilog") || text.contains("vhdl") || text.contains("fpga")
                        || containsWholeWord(text, "ece") || containsWholeWord(text, "pcb")
                        || text.contains("microcontroller") || text.contains("hardware engineer")
                        || text.contains("silicon") || containsWholeWord(text, "rtl"))) {
            return "ECE_CORE";
        }
        if (containsWholeWord(text, "qa") || text.contains("quality assurance")
                || containsWholeWord(text, "sdet") || text.contains("test engineer")
                || text.contains("software tester") || text.contains("selenium")
                || text.contains("playwright")) {
            return "TESTING_QA";
        }
        if (text.contains("data analyst") || text.contains("business analyst")
                || text.contains("analytics") || text.contains("power bi")
                || text.contains("tableau") || text.contains("data scientist")
                || text.contains("machine learning")) {
            return "ANALYTICS";
        }
        if (text.contains("devops") || text.contains("site reliability") || text.contains("sre")
                || text.contains("cloud engineer") || text.contains("platform engineer")) {
            return "DEVOPS_CLOUD";
        }
        if (text.contains("software") || text.contains("backend")
                || text.contains("frontend") || text.contains("full stack") || text.contains("full-stack")
                || text.contains("java") || text.contains("python") || text.contains("react")
                || (allowGenericEngineer && (text.contains("developer") || text.contains("engineer")))) {
            return "SOFTWARE";
        }
        return "OTHER";
    }

    public static String extractEducationRequirement(String description) {
        if (description == null || description.isBlank()) return null;
        String lower = description.toLowerCase(Locale.ROOT);
        if (lower.contains("b.tech") || lower.contains("b.e") || lower.contains("bachelor")
                || lower.contains("computer science") || lower.contains("ece") || lower.contains("electronics")) {
            if (lower.contains("ece") || lower.contains("electronics")) {
                return "Bachelor's / B.Tech / B.E. (CS / ECE / Engineering)";
            }
            return "Bachelor's degree in CS / Engineering or equivalent";
        }
        if (lower.contains("mca") || lower.contains("master")) {
            return "Bachelor's or Master's degree in relevant field";
        }
        return null;
    }

    public static String normalizeEducationSummary(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String collapsed = WHITESPACE_PATTERN.matcher(raw.trim()).replaceAll(" ");
        List<String> cleanedParts = new ArrayList<>();
        for (String part : collapsed.split(",")) {
            String trimmed = part.trim()
                    .replaceAll("^[;:|\\-/\\s]+", "")
                    .replaceAll("[;:|\\-/\\s]+$", "")
                    .replaceAll("\\(\\s*\\)", "")
                    .trim();
            if (!trimmed.isEmpty()) {
                cleanedParts.add(trimmed);
            }
        }
        return String.join(", ", cleanedParts);
    }

    public static String normalizeKnownSkillTag(String rawTag) {
        if (rawTag == null || rawTag.isBlank()) {
            return null;
        }
        String cleaned = WHITESPACE_PATTERN.matcher(rawTag.trim()).replaceAll(" ");
        if (cleaned.length() > 32) {
            return null;
        }
        if (cleaned.contains(":") || cleaned.contains("?") || cleaned.contains("!") || cleaned.contains(",")) {
            return null;
        }
        String key = cleaned.toLowerCase(Locale.ROOT);
        if (KNOWN_SKILL_ALIASES.containsKey(key)) {
            return KNOWN_SKILL_ALIASES.get(key);
        }
        String hyphenNormalized = key.replace('_', '-');
        if (KNOWN_SKILL_ALIASES.containsKey(hyphenNormalized)) {
            return KNOWN_SKILL_ALIASES.get(hyphenNormalized);
        }
        return null;
    }

    public static List<String> filterKnownSkills(List<String> rawSkills) {
        if (rawSkills == null || rawSkills.isEmpty()) {
            return List.of();
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String raw : rawSkills) {
            String normalized = normalizeKnownSkillTag(raw);
            if (normalized != null) {
                clean.add(normalized);
            }
        }
        return new ArrayList<>(clean);
    }

    public static List<String> extractSkills(String title, List<String> sourceTags, String description) {
        Set<String> found = new LinkedHashSet<>();
        if (sourceTags != null) {
            for (String tag : sourceTags) {
                String canonical = normalizeKnownSkillTag(tag);
                if (canonical != null) {
                    found.add(canonical);
                }
            }
        }
        String text = ((title == null ? "" : title) + " " + (description == null ? "" : description))
                .toLowerCase(Locale.ROOT);
        for (String skill : KNOWN_SKILLS) {
            if (AMBIGUOUS_DESCRIPTION_SKILLS.contains(skill)) {
                continue;
            }
            if (containsExactSkill(text, skill)) {
                found.add(skill);
            }
        }
        return new ArrayList<>(found);
    }

    public static boolean containsExactSkill(String lowerText, String skill) {
        if (lowerText == null || lowerText.isBlank() || skill == null || skill.isBlank()) {
            return false;
        }
        String lowerSkill = skill.toLowerCase(Locale.ROOT);
        if ("c".equals(lowerSkill)) {
            return containsWholeWordFast(lowerText, "c", true);
        }
        return containsWholeWordFast(lowerText, lowerSkill, false);
    }

    public static boolean containsWholeWordFast(String lowerText, String lowerToken, boolean rejectTrailingPlusHash) {
        if (lowerText == null || lowerToken == null || lowerToken.isEmpty()) {
            return false;
        }
        int tokLen = lowerToken.length();
        int textLen = lowerText.length();
        int from = 0;
        while (from <= textLen - tokLen) {
            int idx = lowerText.indexOf(lowerToken, from);
            if (idx < 0) {
                return false;
            }
            boolean leftOk = idx == 0 || !isAsciiAlphaNum(lowerText.charAt(idx - 1));
            int end = idx + tokLen;
            boolean rightOk = end == textLen;
            if (!rightOk) {
                char next = lowerText.charAt(end);
                rightOk = !isAsciiAlphaNum(next) && (!rejectTrailingPlusHash || (next != '+' && next != '#'));
            }
            if (leftOk && rightOk) {
                return true;
            }
            from = idx + 1;
        }
        return false;
    }

    private static boolean isAsciiAlphaNum(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9');
    }

    public static boolean containsClosedSignals(String title, String description) {
        String text = ((title == null ? "" : title) + " " + (description == null ? "" : description))
                .toLowerCase(Locale.ROOT);
        return text.contains("position has been filled")
                || text.contains("no longer accepting applications")
                || text.contains("applications are closed")
                || text.contains("job has expired")
                || text.contains("this job is closed");
    }

    /**
     * Decodes HTML entities before stripping markup so doubly-escaped source feeds
     * (e.g. Greenhouse &amp;lt;p&amp;gt;...) are converted to clean plain text.
     */
    public static String stripHtml(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String unescaped = HtmlUtils.htmlUnescape(raw);
        if (unescaped.contains("&lt;") || unescaped.contains("&gt;") || unescaped.contains("&amp;")) {
            unescaped = HtmlUtils.htmlUnescape(unescaped);
        }
        unescaped = unescaped.replace('\u00A0', ' ');
        String spaced = BLOCK_HTML_TAG_PATTERN.matcher(unescaped).replaceAll(" ");
        String noTags = HTML_TAG_PATTERN.matcher(spaced).replaceAll(" ");
        return WHITESPACE_PATTERN.matcher(noTags).replaceAll(" ").trim();
    }

    public static String truncate(String text, int maxLen) {
        if (text == null) return "";
        return text.length() <= maxLen ? text : text.substring(0, maxLen).trim() + "...";
    }
}
