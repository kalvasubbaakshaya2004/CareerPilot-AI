CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(190) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'USER',
    onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_users_email (email)
);

CREATE TABLE IF NOT EXISTS user_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    headline VARCHAR(180),
    phone VARCHAR(40),
    location VARCHAR(150),
    bio TEXT,
    education_level VARCHAR(120),
    institution VARCHAR(180),
    graduation_year INT,
    skills_json LONGTEXT,
    experience_level VARCHAR(60),
    experience_summary TEXT,
    target_roles_json LONGTEXT,
    career_goals TEXT,
    learning_preferences TEXT,
    weekly_study_hours INT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_profile_user (user_id),
    CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- Non-destructive ownership columns: existing records stay NULL and are never reassigned randomly.
ALTER TABLE job_applications ADD COLUMN user_id BIGINT NULL;
ALTER TABLE job_applications ADD INDEX idx_job_user (user_id);
ALTER TABLE job_applications ADD CONSTRAINT fk_job_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE resumes ADD COLUMN user_id BIGINT NULL;
ALTER TABLE resumes ADD INDEX idx_resume_user (user_id);
ALTER TABLE resumes ADD CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE resume_comparisons ADD COLUMN user_id BIGINT NULL;
ALTER TABLE resume_comparisons ADD INDEX idx_comp_user (user_id);
ALTER TABLE resume_comparisons ADD CONSTRAINT fk_comp_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE interview_sessions ADD COLUMN user_id BIGINT NULL;
ALTER TABLE interview_sessions ADD INDEX idx_int_user (user_id);
ALTER TABLE interview_sessions ADD CONSTRAINT fk_int_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE skills ADD COLUMN user_id BIGINT NULL;
ALTER TABLE skills ADD INDEX idx_skill_user (user_id);
ALTER TABLE skills ADD CONSTRAINT fk_skill_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
ALTER TABLE skills DROP INDEX uk_skill_name;
ALTER TABLE skills ADD UNIQUE KEY uk_skill_user_name (user_id, name);

ALTER TABLE planner_tasks ADD COLUMN user_id BIGINT NULL;
ALTER TABLE planner_tasks ADD INDEX idx_planner_user_date (user_id, task_date);
ALTER TABLE planner_tasks ADD CONSTRAINT fk_planner_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
