-- Phase 7: Password recovery tokens (SHA-256 hashed, single-use, expiring)
-- and per-user JWT token_version for immediate session invalidation after password reset.
-- Non-destructive: all existing users retain their accounts and BCrypt password hashes.

ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_prt_token_hash (token_hash),
    KEY idx_prt_user_id (user_id),
    KEY idx_prt_expires_at (expires_at),
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
