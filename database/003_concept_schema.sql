-- Developer A curriculum and first-completion records. Apply after 001.
CREATE TABLE subjects (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  subject_code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  display_order INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE subject_areas (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  subject_id BIGINT NOT NULL,
  area_code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  display_order INT NOT NULL,
  CONSTRAINT fk_area_subject FOREIGN KEY (subject_id) REFERENCES subjects(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE subject_units (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  area_id BIGINT NOT NULL,
  unit_code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  display_order INT NOT NULL,
  CONSTRAINT fk_unit_area FOREIGN KEY (area_id) REFERENCES subject_areas(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE concepts (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  unit_id BIGINT NOT NULL,
  concept_code VARCHAR(20) NOT NULL UNIQUE,
  title VARCHAR(100) NOT NULL,
  summary VARCHAR(500) NOT NULL,
  content TEXT NOT NULL,
  example TEXT NOT NULL,
  dialect_note TEXT NOT NULL,
  display_order INT NOT NULL,
  CONSTRAINT fk_concept_unit FOREIGN KEY (unit_id) REFERENCES subject_units(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE concept_learning_records (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  member_id BIGINT NOT NULL,
  concept_id BIGINT NOT NULL,
  completed_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT uk_concept_completion UNIQUE (member_id, concept_id),
  CONSTRAINT fk_completion_member FOREIGN KEY (member_id) REFERENCES members(id),
  CONSTRAINT fk_completion_concept FOREIGN KEY (concept_id) REFERENCES concepts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
