
# CareerPilot AI - Database Design

## 1. Overview

CareerPilot AI uses MySQL as its relational database.

- Database name: careerpilot_ai
- Development database: MySQL 9.3
- ORM: Spring Data JPA and Hibernate
- Migration management: Flyway
- Application tables: 16
- Current migration version: V7

Flyway also maintains its own schema history table.

## 2. Database Tables

| Table | Purpose |
| --- | --- |
| users | User accounts, authentication and token version |
| user_profiles | Education, career goals and personal preferences |
| job_applications | Job application tracking |
| resumes | Resume content and AI analysis |
| resume_comparisons | Resume and job description comparisons |
| interview_sessions | Interview configuration and session reports |
| interview_questions | Questions, answers, hints and evaluations |
| skills | Skill development and learning roadmaps |
| learning_logs | Skill practice history |
| planner_tasks | Daily preparation tasks |
| job_finder_profiles | Resume-derived job matching profiles |
| job_finder_listings | Cached external job listings |
| job_finder_user_actions | User-specific listing actions |
| interview_prep_plans | Personalized interview preparation plans |
| interview_prep_plan_tasks | Scheduled preparation tasks |
| password_reset_tokens | Hashed password recovery tokens |

## 3. Entity Relationship Diagram

The following diagram represents the foreign key relationships defined in migrations V1-V7.

```mermaid
erDiagram
    USERS ||--o| USER_PROFILES : has
    USERS o|--o{ JOB_APPLICATIONS : owns
    USERS o|--o{ RESUMES : owns
    USERS o|--o{ RESUME_COMPARISONS : owns
    USERS o|--o{ INTERVIEW_SESSIONS : owns
    USERS o|--o{ SKILLS : owns
    USERS o|--o{ PLANNER_TASKS : owns
    USERS ||--o{ JOB_FINDER_PROFILES : configures
    USERS ||--o{ JOB_FINDER_USER_ACTIONS : performs
    USERS ||--o{ INTERVIEW_PREP_PLANS : owns
    USERS ||--o{ INTERVIEW_PREP_PLAN_TASKS : owns
    USERS ||--o{ PASSWORD_RESET_TOKENS : requests
    RESUMES ||--o{ RESUME_COMPARISONS : compared
    JOB_APPLICATIONS o|--o{ RESUME_COMPARISONS : targets
    JOB_APPLICATIONS o|--o{ INTERVIEW_SESSIONS : prepares
    RESUMES o|--o{ INTERVIEW_SESSIONS : grounds
    INTERVIEW_SESSIONS ||--o{ INTERVIEW_QUESTIONS : contains
    INTERVIEW_QUESTIONS o|--o{ INTERVIEW_QUESTIONS : follows
    SKILLS ||--o{ LEARNING_LOGS : records
    RESUMES ||--o{ JOB_FINDER_PROFILES : provides
    JOB_FINDER_LISTINGS ||--o{ JOB_FINDER_USER_ACTIONS : receives
    RESUMES o|--o{ INTERVIEW_PREP_PLANS : grounds
    JOB_APPLICATIONS o|--o{ INTERVIEW_PREP_PLANS : targets
    JOB_FINDER_LISTINGS o|--o{ INTERVIEW_PREP_PLANS : targets
    INTERVIEW_PREP_PLANS ||--o{ INTERVIEW_PREP_PLAN_TASKS : contains
    PLANNER_TASKS o|--o{ INTERVIEW_PREP_PLAN_TASKS : synchronizes
```

## 4. Authentication and User Management

### users

Important columns:

- id
- full_name
- email
- password_hash
- role
- onboarding_completed
- token_version
- created_at
- updated_at

Email addresses are unique.

Passwords are stored as BCrypt hashes.

The token_version column supports invalidation of previously issued JWTs after password reset.

### user_profiles

Stores:

- Professional headline and location
- Education and institution
- Graduation year
- Skills and experience
- Target roles
- Career goals
- Learning preferences
- Weekly study hours

The user_id column is unique, enforcing at most one profile per user.

## 5. Application and Resume Management

### job_applications

Stores company, role, location, work mode, salary range, application status, priority, dates, job description and notes.

### resumes

Stores extracted resume text, file metadata, ATS score, AI summary, strengths, weaknesses, suggestions and extracted skills.

### resume_comparisons

Stores resume references, optional job application references, target role, job description, match score, matched skills, missing skills and tailoring advice.

Deleting a resume cascades to its comparisons.

Deleting an associated job application sets the comparison's job reference to NULL.

## 6. Interview Management

### interview_sessions

Stores:

- Target role and company
- Resume and job application references
- Job description and grounding summary
- Interview mode and role track
- Selected topics and question formats
- Difficulty and follow-up limits
- Session status and completion report
- AI provider and model attribution
- Generation concurrency lock information

### interview_questions

Stores:

- Question text, category and order
- Question type, topic and difficulty
- User answer and evaluation score
- Rubric scores and feedback
- Missing concepts and mistakes
- Sample answers
- Progressive hints and hint usage
- Follow-up question relationships
- Generation and evaluation attribution
- Evaluation concurrency lock information

Questions are deleted when their parent interview session is deleted.

## 7. Skill Development

### skills

Stores skill name, category, current level, target level, learning status, logged hours, target hours, resources and AI-generated roadmap.

A composite unique constraint on user_id and name prevents duplicate skill names for the same identified user.

### learning_logs

Stores the associated skill, practice topic, hours spent, notes and learning date.

Learning logs are deleted when their associated skill is deleted.

## 8. Daily Planner

### planner_tasks

Stores task title, description, scheduled date, category, priority, estimated minutes, completion status and AI generation indicator.

The source_ref_key column supports idempotent synchronization from preparation plans.

A composite unique constraint exists on user_id and source_ref_key.

## 9. Job Finder

### job_finder_profiles

Stores resume-derived education, skills, internships, projects, experience level, inferred roles and location preferences.

A unique constraint exists on user_id and resume_id.

### job_finder_listings

Shared cache of external job listings.

Stores:

- Deduplication key
- Source name and attribution
- External job identifier
- Company and role
- Location and remote eligibility
- Experience requirements
- Education requirements
- Required skills
- Application URL
- Posting and deadline dates
- Availability status
- Fetch and verification timestamps

The dedup_key column is unique.

Indexes support availability and source/date queries.

### job_finder_user_actions

Stores user-specific actions associated with external job listings.

A unique constraint on user_id and listing_id prevents duplicate action records.

The tracker_job_id column stores an optional application tracker reference. The supplied migrations do not define a foreign key for this column.

## 10. Interview Preparation Plans

### interview_prep_plans

Stores personalized preparation plans, target role, company, interview date, daily preparation minutes, selected topics, weak-topic snapshots, final checklist and AI generation metadata.

Optional references connect plans to resumes, job applications and external listings.

The combination of user_id and client_request_id supports request deduplication.

### interview_prep_plan_tasks

Stores individual preparation tasks, scheduled dates, estimated duration, priority, completion status and planner synchronization information.

Deleting a preparation plan cascades to its tasks.

Deleting a linked planner task sets the planner reference to NULL.

## 11. Password Recovery

### password_reset_tokens

Important columns:

- id
- user_id
- token_hash
- expires_at
- used_at
- created_at

Security design:

- SHA-256 token hashes instead of raw reset tokens
- Unique token hashes
- Expiration timestamp
- Single-use tracking
- User ownership
- Indexed expiration and user lookup

Deleting a user cascades to their password reset tokens.

## 12. Flyway Migration History

| Version | Migration | Purpose |
| --- | --- | --- |
| V1 | initial_schema | Initial career management tables |
| V2 | add_users_profiles_and_ownership | Authentication, profiles and ownership |
| V3 | add_job_finder_tables | Job discovery and listing cache |
| V4 | interview_grounding_and_rubric | Resume grounding and rubric evaluation |
| V5 | adaptive_and_multiformat_interviews | Adaptive questions, hints and reports |
| V6 | interview_prep_plans_and_sync | Preparation plans and planner integration |
| V7 | password_reset_and_token_version | Password recovery and JWT invalidation |

Migration directory:

`backend/src/main/resources/db/migration/`

## 13. Data Integrity and Ownership

The database uses:

- Primary keys
- Foreign key constraints
- Unique constraints
- Query indexes
- Cascading deletion
- Nullable references with ON DELETE SET NULL
- Creation and update timestamps

V2 introduced nullable ownership columns for existing career records to preserve legacy data without assigning it to arbitrary users.

Application-level authorization is responsible for restricting access to user-owned records.

External job listings are shared cached data, while user actions and matching profiles are user-specific.

## 14. Migration and Backup Policy

- Never modify previously applied Flyway migrations.
- Introduce schema changes through new versioned migrations.
- Back up the database before major upgrades.
- Test migrations against an isolated database.
- Never commit database dumps containing personal data.
- Keep database credentials outside source control.

See [Production Operations](PRODUCTION_OPERATIONS.md) for backup and recovery instructions.

## 15. Source of Truth

The versioned Flyway SQL migrations define the database schema.

This document provides a logical overview rather than a complete column-by-column SQL specification.
