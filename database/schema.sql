-- CareerPilot AI - MySQL 8/9 Schema Reference
-- Note: Spring Boot JPA (ddl-auto=update) will also maintain tables automatically,
-- and this script can be used to create the database and verify schema upfront.

CREATE DATABASE IF NOT EXISTS careerpilot_ai
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE careerpilot_ai;

CREATE TABLE IF NOT EXISTS job_applications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company VARCHAR(150) NOT NULL,
    role_title VARCHAR(180) NOT NULL,
    job_url VARCHAR(500),
    location VARCHAR(150),
    work_mode VARCHAR(30) NOT NULL DEFAULT 'REMOTE',
    salary_range VARCHAR(100),
    status VARCHAR(30) NOT NULL DEFAULT 'WISHLIST',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    applied_date DATE,
    deadline_date DATE,
    job_description LONGTEXT,
    notes TEXT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    INDEX idx_job_status (status),
    INDEX idx_job_company (company)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS resumes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(180) NOT NULL,
    file_name VARCHAR(255),
    content_type VARCHAR(120),
    extracted_text LONGTEXT NOT NULL,
    ats_score INT,
    ai_summary TEXT,
    strengths_json LONGTEXT,
    weaknesses_json LONGTEXT,
    suggestions_json LONGTEXT,
    extracted_skills_json LONGTEXT,
    analyzed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS resume_comparisons (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    resume_id BIGINT NOT NULL,
    job_application_id BIGINT NULL,
    target_role VARCHAR(180),
    target_company VARCHAR(150),
    job_description LONGTEXT NOT NULL,
    match_score INT NOT NULL,
    matched_skills_json LONGTEXT,
    missing_skills_json LONGTEXT,
    keyword_gaps_json LONGTEXT,
    tailoring_advice_json LONGTEXT,
    cover_letter_points LONGTEXT,
    summary TEXT,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_comp_resume FOREIGN KEY (resume_id) REFERENCES resumes(id) ON DELETE CASCADE,
    CONSTRAINT fk_comp_job FOREIGN KEY (job_application_id) REFERENCES job_applications(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS interview_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    job_application_id BIGINT NULL,
    target_role VARCHAR(180) NOT NULL,
    company VARCHAR(150),
    difficulty VARCHAR(30) NOT NULL DEFAULT 'MID',
    focus_area VARCHAR(40) NOT NULL DEFAULT 'MIXED',
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_int_job FOREIGN KEY (job_application_id) REFERENCES job_applications(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS interview_questions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id BIGINT NOT NULL,
    question_order INT NOT NULL,
    category VARCHAR(60),
    question_text TEXT NOT NULL,
    guidance TEXT,
    user_answer LONGTEXT,
    ai_score INT,
    ai_feedback LONGTEXT,
    strengths_json LONGTEXT,
    improvements_json LONGTEXT,
    sample_answer LONGTEXT,
    answered_at DATETIME(6),
    CONSTRAINT fk_iq_session FOREIGN KEY (session_id) REFERENCES interview_sessions(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS skills (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(40) NOT NULL DEFAULT 'OTHER',
    current_level INT NOT NULL DEFAULT 1,
    target_level INT NOT NULL DEFAULT 5,
    status VARCHAR(30) NOT NULL DEFAULT 'LEARNING',
    hours_logged DECIMAL(7,2) NOT NULL DEFAULT 0.00,
    target_hours DECIMAL(7,2) NOT NULL DEFAULT 20.00,
    resources TEXT,
    ai_roadmap LONGTEXT,
    last_practiced_at DATE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_skill_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS learning_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    skill_id BIGINT NOT NULL,
    hours_spent DECIMAL(6,2) NOT NULL,
    topic VARCHAR(200) NOT NULL,
    notes TEXT,
    logged_date DATE NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_log_skill FOREIGN KEY (skill_id) REFERENCES skills(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS planner_tasks (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    task_date DATE NOT NULL,
    category VARCHAR(40) NOT NULL DEFAULT 'INTERVIEW_PREP',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    estimated_minutes INT NOT NULL DEFAULT 30,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    ai_generated BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    INDEX idx_planner_date (task_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

