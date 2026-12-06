-- Optional per-member display defaults; no member/content/learning row is changed.
CREATE TABLE IF NOT EXISTS member_settings (
    member_id BIGINT NOT NULL PRIMARY KEY,
    concept_filter VARCHAR(12) NOT NULL DEFAULT 'all',
    statistics_days INT NOT NULL DEFAULT 90,
    CONSTRAINT fk_member_settings_member FOREIGN KEY (member_id) REFERENCES members(id),
    CONSTRAINT ck_member_settings_filter CHECK (concept_filter IN ('all','remaining','completed')),
    CONSTRAINT ck_member_settings_days CHECK (statistics_days IN (30,90,365))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
