-- Apply once to a V3-only schema after mycode.sql. Existing V1 rows stay untouched.
CREATE TABLE IF NOT EXISTS mycode_v3_summary (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_key CHAR(64) NOT NULL,
    code_hash CHAR(64) NOT NULL,
    summary_model VARCHAR(120) NOT NULL,
    prompt_version VARCHAR(40) NOT NULL,
    summary_text LONGTEXT NOT NULL,
    UNIQUE (account_key, code_hash, summary_model, prompt_version)
);

CREATE TABLE IF NOT EXISTS mycode_v3_chunk (
    chunk_id BIGINT PRIMARY KEY,
    code_hash CHAR(64) NOT NULL,
    node_type VARCHAR(120) NOT NULL,
    symbol_name VARCHAR(255) NOT NULL,
    chunk_version VARCHAR(40) NOT NULL,
    pipeline_version VARCHAR(40) NOT NULL,
    summary_id BIGINT NOT NULL,
    FOREIGN KEY (chunk_id) REFERENCES mycode_chunk (id) ON DELETE CASCADE,
    FOREIGN KEY (summary_id) REFERENCES mycode_v3_summary (id)
);
