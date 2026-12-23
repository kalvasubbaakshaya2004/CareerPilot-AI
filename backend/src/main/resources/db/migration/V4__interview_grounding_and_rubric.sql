-- Phase 4A: Resume grounding, provider/model attribution, rubric evaluation, and concurrent evaluation lock.
-- Strictly additive migration: preserves all existing interview sessions, questions, and historical evaluations.

ALTER TABLE interview_sessions ADD COLUMN resume_id BIGINT NULL;
ALTER TABLE interview_sessions ADD COLUMN job_description LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN grounding_summary_json LONGTEXT NULL;
ALTER TABLE interview_sessions ADD COLUMN generation_provider VARCHAR(40) NULL;
ALTER TABLE interview_sessions ADD COLUMN generation_model VARCHAR(120) NULL;
ALTER TABLE interview_sessions ADD COLUMN prompt_version VARCHAR(40) NULL;

CREATE INDEX idx_int_sess_resume ON interview_sessions (resume_id);
ALTER TABLE interview_sessions
    ADD CONSTRAINT fk_int_sess_resume
    FOREIGN KEY (resume_id) REFERENCES resumes(id) ON DELETE SET NULL;

ALTER TABLE interview_questions ADD COLUMN rubric_scores_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN missing_concepts_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN mistakes_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN actionable_feedback_json LONGTEXT NULL;
ALTER TABLE interview_questions ADD COLUMN evaluation_provider VARCHAR(40) NULL;
ALTER TABLE interview_questions ADD COLUMN evaluation_model VARCHAR(120) NULL;
ALTER TABLE interview_questions ADD COLUMN evaluation_count INT NOT NULL DEFAULT 0;
ALTER TABLE interview_questions ADD COLUMN evaluation_in_progress_since DATETIME(6) NULL;
ALTER TABLE interview_questions ADD COLUMN evaluation_lock_token VARCHAR(64) NULL;

-- Preserve accurate count for pre-4A evaluated questions without fabricating rubric sub-scores.
UPDATE interview_questions
SET evaluation_count = 1
WHERE ai_score IS NOT NULL AND evaluation_count = 0;
