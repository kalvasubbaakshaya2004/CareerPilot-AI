package com.careerpilot.interview;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Curated, non-fabricated catalog of role tracks, topics, company archetypes,
 * question formats, and difficulty progression rules.
 */
public final class InterviewCatalog {

    public static final String COMPANY_DISCLAIMER =
            "Company-oriented practice only — questions reflect typical industry competencies for preparation, not verified past interview questions or guaranteed employer hiring processes.";

    public static final String CODE_EVAL_DISCLAIMER =
            "Logic-based assessment only — submitted code and SQL queries are NOT executed, compiled, or tested against a runtime/database engine.";

    public static final String WRITTEN_ONLY_DISCLAIMER =
            "Written response evaluation only — voice, tone, and body language are not assessed.";

    public static final List<String> DIFFICULTY_LADDER = List.of("FRESHER", "JUNIOR", "MID", "SENIOR");

    public static final List<ModeOption> MODES = List.of(
            new ModeOption("ADAPTIVE", "Adaptive Mock Interview", "One question at a time with contextual follow-ups, progressive hints, and dynamic difficulty adjustment."),
            new ModeOption("TOPIC_PRACTICE", "Topic & Format Practice", "Focused drills on selected topics and formats (MCQs, Coding, SQL, Debugging, Scenario, HR, ECE/Embedded)."),
            new ModeOption("BATCH", "Batch Interview", "Classic multi-question session generated upfront (full Phase 4A workflow preserved).")
    );

    public static final List<FormatOption> QUESTION_FORMATS = List.of(
            new FormatOption("CONCEPTUAL", "Technical Conceptual", "Explain architecture, internals, trade-offs, and core principles.", false),
            new FormatOption("MCQ", "Multiple Choice (MCQ)", "Deterministic backend grading with zero AI calls and instant explanation after submission.", true),
            new FormatOption("CODING", "DSA & Coding", "Problem-solving, logic, edge cases, and time/space complexity (no code execution).", false),
            new FormatOption("SQL", "SQL Queries", "Write queries against a provided schema; assessed on logic, edge cases, and performance (no SQL execution).", false),
            new FormatOption("DEBUGGING", "Debugging Exercise", "Find root causes in buggy code snippets and propose clean fixes.", false),
            new FormatOption("SCENARIO", "Scenario-Based", "Real-world engineering, incident, or stakeholder judgment questions.", false),
            new FormatOption("HR_BEHAVIORAL", "HR & Behavioral", "STAR-style collaboration, ownership, conflict, and motivation questions.", false),
            new FormatOption("ECE_EMBEDDED", "ECE & Embedded", "Electronics, digital/analog fundamentals, microcontrollers, Embedded C, and protocols.", false)
    );

    public static final List<CompanyArchetypeOption> COMPANY_ARCHETYPES = List.of(
            new CompanyArchetypeOption("GENERAL", "General / Unspecified",
                    "Balanced industry fundamentals tailored to the chosen role and difficulty."),
            new CompanyArchetypeOption("IT_SERVICES", "IT Services",
                    "Focuses on strong fundamentals, SQL/OOP/language basics, debugging, practical communication, and adaptable delivery."),
            new CompanyArchetypeOption("PRODUCT", "Product Companies",
                    "Emphasizes data structures, problem-solving depth, clean design trade-offs, correctness, and scalability thinking."),
            new CompanyArchetypeOption("CONSULTING", "Consulting",
                    "Highlights structured thinking, analytical clarity, business-problem framing, stakeholder communication, and practical SQL/data fluency."),
            new CompanyArchetypeOption("STARTUP", "Startups",
                    "Focuses on end-to-end ownership, pragmatic architecture, rapid debugging, APIs/shipping mindset, and ambiguous scenarios."),
            new CompanyArchetypeOption("CORE_ELECTRONICS", "Core Electronics",
                    "Prioritizes circuit/digital fundamentals, Embedded C, memory/registers, communication protocols, timing, and hardware debugging.")
    );

    public static final List<RoleTrackOption> ROLE_TRACKS = List.of(
            new RoleTrackOption("SOFTWARE_ENGINEERING", "Software Engineering", "Software Engineer",
                    List.of("DSA & Algorithms", "OOP & Design Principles", "Operating Systems", "Computer Networks", "DBMS & SQL", "Git & Testing", "System Design Basics", "Debugging"),
                    List.of("CONCEPTUAL", "CODING", "MCQ", "DEBUGGING", "SCENARIO", "HR_BEHAVIORAL")),
            new RoleTrackOption("JAVA_BACKEND", "Java Backend", "Java Backend Developer",
                    List.of("Core Java & Collections", "JVM & Multithreading", "Spring Boot & DI", "JPA / Hibernate", "REST APIs & Security", "MySQL & Transactions", "Microservices Basics", "Unit Testing (JUnit/Mockito)"),
                    List.of("CONCEPTUAL", "CODING", "SQL", "DEBUGGING", "MCQ", "SCENARIO")),
            new RoleTrackOption("PYTHON", "Python", "Python Developer",
                    List.of("Core Python & Data Model", "OOP & Decorators/Generators", "FastAPI / Django / Flask", "Asyncio & Concurrency", "DSA in Python", "SQL & ORM", "Testing (pytest)", "Debugging & Performance"),
                    List.of("CONCEPTUAL", "CODING", "DEBUGGING", "SQL", "MCQ", "SCENARIO")),
            new RoleTrackOption("FULL_STACK", "Full Stack Development", "Full Stack Developer",
                    List.of("HTML/CSS & Accessibility", "JavaScript / TypeScript", "React & State Management", "REST APIs & Auth", "Backend Services", "SQL / Relational Schema", "Performance & Caching", "End-to-End Debugging"),
                    List.of("CONCEPTUAL", "CODING", "DEBUGGING", "SQL", "SCENARIO", "MCQ")),
            new RoleTrackOption("DATA_ANALYTICS", "Data Analytics", "Data Analyst",
                    List.of("SQL & Window Functions", "Data Cleaning & EDA", "Statistics & Probability", "A/B Testing & Metrics", "Excel / BI Dashboards", "Python (Pandas/NumPy)", "Data Storytelling", "Business Case Scenarios"),
                    List.of("SQL", "MCQ", "SCENARIO", "CONCEPTUAL", "CODING", "HR_BEHAVIORAL")),
            new RoleTrackOption("SQL_DATABASES", "SQL and Databases", "SQL / Database Engineer",
                    List.of("Joins & Subqueries", "Window Functions & CTEs", "Normalization & Schema Design", "Indexing & B+Trees", "Transactions & Isolation", "Query Optimization", "NULL & Edge-Case Handling", "Triggers & Constraints"),
                    List.of("SQL", "MCQ", "DEBUGGING", "CONCEPTUAL", "SCENARIO")),
            new RoleTrackOption("QA_TESTING", "QA and Software Testing", "QA / Test Automation Engineer",
                    List.of("Test Case Design & Equivalence", "SDLC / STLC & Bug Lifecycle", "API Testing (REST/Postman)", "Selenium / Playwright Automation", "SQL Data Verification", "Performance & Regression Testing", "CI/CD Test Strategy", "Debugging Flaky Tests"),
                    List.of("SCENARIO", "CONCEPTUAL", "DEBUGGING", "SQL", "MCQ", "HR_BEHAVIORAL")),
            new RoleTrackOption("ECE_CORE", "ECE Core", "Electronics & Communication Engineer",
                    List.of("Digital Electronics & Logic", "Analog Circuits & Op-Amps", "Signals & Systems", "Microprocessors & Microcontrollers", "Communication Systems", "VLSI / CMOS Basics", "Embedded C Basics", "Hardware Troubleshooting"),
                    List.of("ECE_EMBEDDED", "MCQ", "CONCEPTUAL", "DEBUGGING", "SCENARIO", "HR_BEHAVIORAL")),
            new RoleTrackOption("EMBEDDED_SYSTEMS", "Embedded Systems", "Embedded Systems Engineer",
                    List.of("Embedded C & Pointers", "Volatile, Const & Memory Layout", "Interrupts & Timers", "UART / SPI / I2C / CAN", "RTOS & Task Scheduling", "GPIO / ADC / PWM", "Bitwise Operations", "Hardware-Software Debugging"),
                    List.of("ECE_EMBEDDED", "CODING", "DEBUGGING", "MCQ", "CONCEPTUAL", "SCENARIO")),
            new RoleTrackOption("FIRMWARE", "Firmware", "Firmware Engineer",
                    List.of("C / C++ Low-Level Memory", "Bootloaders & Startup Code", "Linker Scripts & Register Maps", "DMA & Interrupt Latency", "SPI / I2C / UART / BLE", "Concurrency & Race Conditions", "Watchdogs & Fault Recovery", "Firmware Testing & Debugging"),
                    List.of("ECE_EMBEDDED", "DEBUGGING", "CODING", "CONCEPTUAL", "MCQ", "SCENARIO")),
            new RoleTrackOption("DEVOPS_CLOUD", "DevOps and Cloud", "DevOps / Cloud Engineer",
                    List.of("Linux & Shell Scripting", "Networking (DNS/HTTP/TLS)", "Git & CI/CD Pipelines", "Docker & Containers", "Kubernetes Basics", "Cloud Fundamentals (IAM/VPC)", "Monitoring & Incident Response", "Security & Secrets Hygiene"),
                    List.of("CONCEPTUAL", "SCENARIO", "DEBUGGING", "MCQ", "HR_BEHAVIORAL")),
            new RoleTrackOption("GENERAL_FRESHER_HR", "General Fresher and HR", "Graduate Trainee",
                    List.of("Self-Introduction & Projects", "STAR Behavioral Stories", "Teamwork & Conflict", "Strengths & Growth Areas", "Problem-Solving Mindset", "Adaptability & Learning", "Role Motivation", "Situational Ethics"),
                    List.of("HR_BEHAVIORAL", "SCENARIO", "MCQ", "CONCEPTUAL")),
            new RoleTrackOption("CUSTOM", "Custom Role", "",
                    List.of("Core Fundamentals", "Practical Projects", "Problem Solving", "Debugging", "Communication & Teamwork", "System Thinking"),
                    List.of("CONCEPTUAL", "MCQ", "CODING", "SQL", "DEBUGGING", "SCENARIO", "HR_BEHAVIORAL", "ECE_EMBEDDED"))
    );

    public static final Set<String> VALID_MODES = Set.of("ADAPTIVE", "TOPIC_PRACTICE", "BATCH");
    public static final Set<String> VALID_DIFFICULTIES = Set.of("FRESHER", "JUNIOR", "MID", "SENIOR");
    public static final Set<String> VALID_FORMATS = QUESTION_FORMATS.stream().map(FormatOption::code).collect(Collectors.toUnmodifiableSet());
    public static final Set<String> VALID_ROLE_TRACKS = ROLE_TRACKS.stream().map(RoleTrackOption::code).collect(Collectors.toUnmodifiableSet());
    public static final Set<String> VALID_COMPANY_ARCHETYPES = COMPANY_ARCHETYPES.stream().map(CompanyArchetypeOption::code).collect(Collectors.toUnmodifiableSet());
    public static final Set<String> VALID_FOCUS_AREAS = Set.of("MIXED", "TECHNICAL", "DSA", "SYSTEM_DESIGN", "BEHAVIORAL");

    private static final Map<String, RoleTrackOption> ROLE_MAP = ROLE_TRACKS.stream()
            .collect(Collectors.toUnmodifiableMap(RoleTrackOption::code, r -> r));
    private static final Map<String, CompanyArchetypeOption> ARCHETYPE_MAP = COMPANY_ARCHETYPES.stream()
            .collect(Collectors.toUnmodifiableMap(CompanyArchetypeOption::code, c -> c));

    private InterviewCatalog() {
    }

    public static CatalogResponse getCatalog() {
        return new CatalogResponse(
                MODES,
                DIFFICULTY_LADDER,
                ROLE_TRACKS,
                COMPANY_ARCHETYPES,
                QUESTION_FORMATS,
                COMPANY_DISCLAIMER,
                CODE_EVAL_DISCLAIMER,
                WRITTEN_ONLY_DISCLAIMER
        );
    }

    public static RoleTrackOption roleTrack(String code) {
        return ROLE_MAP.getOrDefault(code, ROLE_MAP.get("CUSTOM"));
    }

    public static CompanyArchetypeOption companyArchetype(String code) {
        return ARCHETYPE_MAP.getOrDefault(code, ARCHETYPE_MAP.get("GENERAL"));
    }

    public static int difficultyIndex(String difficulty) {
        int idx = DIFFICULTY_LADDER.indexOf(difficulty);
        return idx >= 0 ? idx : 2;
    }

    public static String stepDifficultyUp(String difficulty) {
        int idx = difficultyIndex(difficulty);
        return DIFFICULTY_LADDER.get(Math.min(idx + 1, DIFFICULTY_LADDER.size() - 1));
    }

    public static String stepDifficultyDown(String difficulty) {
        int idx = difficultyIndex(difficulty);
        return DIFFICULTY_LADDER.get(Math.max(idx - 1, 0));
    }

    public record ModeOption(String code, String label, String description) {}
    public record FormatOption(String code, String label, String description, boolean deterministicGrading) {}
    public record CompanyArchetypeOption(String code, String label, String focusDescription) {}
    public record RoleTrackOption(String code, String label, String defaultRoleTitle, List<String> topics, List<String> recommendedFormats) {}
    public record CatalogResponse(
            List<ModeOption> modes,
            List<String> difficultyLevels,
            List<RoleTrackOption> roleTracks,
            List<CompanyArchetypeOption> companyArchetypes,
            List<FormatOption> questionFormats,
            String companyDisclaimer,
            String codeEvaluationDisclaimer,
            String writtenEvaluationDisclaimer
    ) {}
}
