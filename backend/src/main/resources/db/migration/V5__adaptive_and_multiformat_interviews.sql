-- Phase 4B: Adaptive one-question-at-a-time interviews, role tracks, company archetypes,
-- multi-format questions (MCQ, coding, SQL, debugging, scenario, HR, ECE/embedded),
-- progressive hint tracking, duplicate generation lock, and completion reports.
-- Strictly additive migration: preserves all Phase 4A and legacy records intact.

ALTER TABLE interview_sessions ADD COLUMN mode VARCHAR(30) NOT NULL DEFAULT 'BATCH';
ALTER TABLE interview_sessions ADD COLUMN role_track VARCHAR(60) NOT NULL DEFAULT 'CUSTOM';
ALTER TABLE interview_sessions ADD COLUMN company_category VARCHAR(40) NOT NULL DEFAULT 'GENERAL';
ALTER TABLE interview_sessions ADD COLUMN selected_topics_json LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN selected_formats_json LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN target_question_count INT NOT NULL DEFAULT 5;
ALTER TABLE interview_sessions ADD COLUMN current_difficulty VARCHAR(20) NOT NULL DEFAULT 'MID';
ALTER TABLE interview_sessions ADD COLUMN difficulty_history_json LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN max_follow_ups_per_question INT NOT NULL DEFAULT 1;
ALTER TABLE interview_sessions ADD COLUMN max_total_follow_ups INT NOT NULL DEFAULT 3;
ALTER TABLE interview_sessions ADD COLUMN session_status VARCHAR(25) NOT NULL DEFAULT 'NOT_STARTED';
ALTER TABLE interview_sessions ADD COLUMN completed_at DATETIME(6) NULL;
ALTER TABLE interview_sessions ADD COLUMN completion_report_json LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN generation_in_progress_since DATETIME(6) NULL;
ALTER TABLE interview_sessions ADD COLUMN generation_lock_token VARCHAR(64) NULL;

ALTER TABLE interview_questions ADD COLUMN question_type VARCHAR(30) NOT NULL DEFAULT 'CONCEPTUAL';
ALTER TABLE interview_questions ADD COLUMN topic VARCHAR(120) NULL;
ALTER TABLE interview_questions ADD COLUMN difficulty VARCHAR(20) NULL;
ALTER TABLE interview_questions ADD COLUMN is_follow_up BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE interview_questions ADD COLUMN parent_question_id BIGINT NULL;
ALTER TABLE interview_questions ADD COLUMN follow_up_reason VARCHAR(255) NULL;
ALTER TABLE interview_questions ADD COLUMN structured_payload_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN selected_option_id VARCHAR(20) NULL;
ALTER TABLE interview_questions ADD COLUMN is_correct BOOLEAN NULL;
ALTER TABLE interview_questions ADD COLUMN progressive_hints_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN hints_used_count INT NOT NULL DEFAULT 0;
ALTER TABLE interview_questions ADD COLUMN first_hint_used_at DATETIME(6) NULL;
ALTER TABLE interview_questions ADD COLUMN generation_provider VARCHAR(40) NULL;
ALTER TABLE interview_questions ADD COLUMN generation_model VARCHAR(120) NULL;
ALTER TABLE interview_questions ADD COLUMN evaluation_method VARCHAR(30) NULL;

CREATE INDEX idx_iq_parent ON interview_questions (parent_question_id);
ALTER TABLE interview_questions
    ADD CONSTRAINT fk_iq_parent
    FOREIGN KEY (parent_question_id) REFERENCES interview_questions(id) ON DELETE SET NULL;

-- Backfill existing Phase 4A / legacy sessions honestly without fabricating history.
UPDATE interview_sessions
SET current_difficulty = difficulty
WHERE difficulty IS NOT NULL;

UPDATE interview_sessions
SET target_question_count = GREATEST(
    (SELECT COUNT(*) FROM interview_questions q WHERE q.session_id = interview_sessions.id),
    1
);

UPDATE interview_sessions
SET session_status = CASE
    WHEN (SELECT COUNT(*) FROM interview_questions q WHERE q.session_id = interview_sessions.id AND q.ai_score IS NOT NULL) = 0
        THEN 'NOT_STARTED'
    WHEN (SELECT COUNT(*) FROM interview_questions q WHERE q.session_id = interview_sessions.id AND q.ai_score IS NOT NULL)
         >= (SELECT COUNT(*) FROM interview_questions q WHERE q.session_id = interview_sessions.id)
         AND (SELECT COUNT(*) FROM interview_questions q WHERE q.session_id = interview_sessions.id) > 0
        THEN 'COMPLETED'
    ELSE 'IN_PROGRESS'
END;

UPDATE interview_questions
SET difficulty = (SELECT s.difficulty FROM interview_sessions s WHERE s.id = interview_questions.session_id)
WHERE difficulty IS NULL;

UPDATE interview_questions
SET generation_provider = (SELECT s.generation_provider FROM interview_sessions s WHERE s.id = interview_questions.session_id),
    generation_model = (SELECT s.generation_model FROM interview_sessions s WHERE s.id = interview_questions.session_id)
WHERE generation_provider IS NULL;

UPDATE interview_questions
SET evaluation_method = 'AI_RUBRIC'
WHERE ai_score IS NOT NULL AND evaluation_method IS NULL;

UPDATE interview_questions
SET question_type = CASE
    WHEN category = 'BEHAVIORAL' THEN 'HR_BEHAVIORAL'
    WHEN category = 'PROBLEM_SOLVING' THEN 'CODING'
    ELSE 'CONCEPTUAL'
END
WHERE question_type = 'CONCEPTUAL';
