-- Developer A saved public repository choices. Apply once after 006.
CREATE TABLE github_repository_selections (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    identity_id BIGINT NOT NULL,
    github_repository_id BIGINT NOT NULL,
    owner VARCHAR(100) NOT NULL,
    name VARCHAR(100) NOT NULL,
    selected_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_github_selection_repository UNIQUE (identity_id, github_repository_id),
    CONSTRAINT fk_github_selection_identity FOREIGN KEY (identity_id) REFERENCES github_identities(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
