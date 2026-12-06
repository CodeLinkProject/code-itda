-- Additive migration; no existing member, session or learning data is changed.
CREATE TABLE IF NOT EXISTS member_email_verifications (
    member_id BIGINT NOT NULL PRIMARY KEY,
    email VARCHAR(254) NOT NULL,
    verified_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_email_verification_member FOREIGN KEY (member_id) REFERENCES members(id)
);
CREATE TABLE IF NOT EXISTS account_mail_tokens (
    hash CHAR(64) NOT NULL PRIMARY KEY,
    member_id BIGINT NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    email VARCHAR(254) NOT NULL,
    credential_digest CHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE,
    INDEX ix_mail_tokens_member_purpose (member_id, purpose),
    INDEX ix_mail_tokens_expiry (expires_at),
    CONSTRAINT fk_mail_token_member FOREIGN KEY (member_id) REFERENCES members(id)
);
