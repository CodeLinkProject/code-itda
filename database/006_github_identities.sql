-- Developer A GitHub identity mapping. Does not alter members or B-domain tables.
-- Review this A-local interface before shared adoption. Apply once after 001.
CREATE TABLE github_identities (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL,
    github_user_id BIGINT NOT NULL,
    github_login VARCHAR(100) NOT NULL,
    linked_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_github_identity_member UNIQUE (member_id),
    CONSTRAINT uk_github_identity_user UNIQUE (github_user_id),
    CONSTRAINT fk_github_identity_member FOREIGN KEY (member_id) REFERENCES members(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
