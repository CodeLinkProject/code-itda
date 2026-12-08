CREATE TABLE IF NOT EXISTS quiz_question (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(40) NOT NULL,
    subject_code VARCHAR(20) NOT NULL,
    concept_code VARCHAR(20) NOT NULL,
    prompt VARCHAR(2000) NOT NULL,
    correct_option_number INT NOT NULL CHECK (correct_option_number BETWEEN 1 AND 4),
    explanation VARCHAR(2400) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_quiz_question_code UNIQUE (code),
    INDEX ix_quiz_question_subject (subject_code, id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS quiz_option (
    id BIGINT NOT NULL AUTO_INCREMENT,
    question_id BIGINT NOT NULL,
    option_number INT NOT NULL CHECK (option_number BETWEEN 1 AND 4),
    option_text VARCHAR(800) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_quiz_option_number UNIQUE (question_id, option_number),
    CONSTRAINT fk_quiz_option_question FOREIGN KEY (question_id) REFERENCES quiz_question (id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS learning_member_lock (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL CHECK (member_id > 0),
    PRIMARY KEY (id),
    CONSTRAINT uq_learning_member_lock_member UNIQUE (member_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS learning_session (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    subject_code VARCHAR(20) NOT NULL,
    mode VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    requested_count INT NOT NULL CHECK (requested_count > 0),
    started_at DATETIME(6) NOT NULL,
    ended_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT ck_learning_session_state CHECK (
        (status = 'ACTIVE' AND ended_at IS NULL)
        OR (status IN ('COMPLETED', 'ENDED') AND ended_at IS NOT NULL)
    ),
    CONSTRAINT fk_learning_session_member FOREIGN KEY (member_id) REFERENCES learning_member_lock (member_id),
    INDEX ix_learning_session_member_status (member_id, status, id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS learning_session_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    item_number INT NOT NULL CHECK (item_number > 0),
    source VARCHAR(10) NOT NULL,
    selected_option_number INT CHECK (selected_option_number BETWEEN 1 AND 4),
    correct BOOLEAN,
    answered_at DATETIME(6),
    next_review_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT ck_learning_session_item_attempt CHECK (
        (selected_option_number IS NULL AND correct IS NULL AND answered_at IS NULL AND next_review_at IS NULL)
        OR (selected_option_number IS NOT NULL AND correct IS NOT NULL
            AND answered_at IS NOT NULL AND next_review_at >= answered_at AND next_review_at IS NOT NULL)
    ),
    CONSTRAINT uq_learning_session_item_position UNIQUE (session_id, item_number),
    CONSTRAINT uq_learning_session_item_question UNIQUE (session_id, question_id),
    CONSTRAINT fk_learning_session_item_session FOREIGN KEY (session_id) REFERENCES learning_session (id),
    CONSTRAINT fk_learning_session_item_question FOREIGN KEY (question_id) REFERENCES quiz_question (id),
    INDEX ix_learning_session_item_answered (session_id, answered_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS review_schedule (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    correct_streak INT NOT NULL CHECK (correct_streak >= 0),
    due_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_review_schedule_member_question UNIQUE (member_id, question_id),
    CONSTRAINT fk_review_schedule_member FOREIGN KEY (member_id) REFERENCES learning_member_lock (member_id),
    CONSTRAINT fk_review_schedule_question FOREIGN KEY (question_id) REFERENCES quiz_question (id),
    INDEX ix_review_schedule_member_due (member_id, due_at, question_id)
) ENGINE=InnoDB;
