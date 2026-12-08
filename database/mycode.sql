CREATE TABLE IF NOT EXISTS mycode_analysis (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_key CHAR(64) NOT NULL,
    repository VARCHAR(201) NOT NULL,
    source_kind VARCHAR(12) NOT NULL,
    model_key VARCHAR(160) NOT NULL,
    branch_name VARCHAR(255) NOT NULL,
    root_directory VARCHAR(1024) NOT NULL DEFAULT '/',
    scope_key CHAR(64) NOT NULL,
    commit_sha CHAR(40) NOT NULL,
    file_count INT NOT NULL,
    chunk_count INT NOT NULL,
    skipped_count INT NOT NULL,
    collection_limited BOOLEAN,
    analyzed_at_ms BIGINT NOT NULL,
    CONSTRAINT uq_mycode_analysis_scope UNIQUE (account_key, repository, source_kind, model_key, scope_key)
);

CREATE TABLE IF NOT EXISTS mycode_embedding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_key CHAR(64) NOT NULL,
    model_key VARCHAR(160) NOT NULL,
    content_hash CHAR(64) NOT NULL,
    vector_json LONGTEXT NOT NULL,
    UNIQUE (account_key, model_key, content_hash)
);

CREATE TABLE IF NOT EXISTS mycode_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    analysis_id BIGINT NOT NULL,
    file_path VARCHAR(1024) NOT NULL,
    language_name VARCHAR(20) NOT NULL,
    blob_sha CHAR(40) NOT NULL,
    FOREIGN KEY (analysis_id) REFERENCES mycode_analysis (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS mycode_chunk (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_id BIGINT NOT NULL,
    embedding_id BIGINT NOT NULL,
    start_line INT NOT NULL,
    end_line INT NOT NULL,
    code_text LONGTEXT NOT NULL,
    FOREIGN KEY (file_id) REFERENCES mycode_file (id) ON DELETE CASCADE,
    FOREIGN KEY (embedding_id) REFERENCES mycode_embedding (id)
);

CREATE TABLE IF NOT EXISTS mycode_ai_quota (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    utc_day DATE NOT NULL UNIQUE,
    calls_used INT NOT NULL
);
