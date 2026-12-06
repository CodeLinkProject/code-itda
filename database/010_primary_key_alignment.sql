-- Apply with the backend stopped and a verified database backup.
-- 001..009 remain historical migrations. This migration preserves existing values.
-- DDL commits per statement in MySQL; guarded steps support rerunning after interruption.
DELIMITER $$
DROP PROCEDURE IF EXISTS codeitda_align_primary_keys_010$$
CREATE PROCEDURE codeitda_align_primary_keys_010()
BEGIN
    DECLARE lock_held INT DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        IF lock_held = 1 THEN DO RELEASE_LOCK(CONCAT('codeitda010_',MD5(DATABASE()))); END IF;
        RESIGNAL;
    END;
    SELECT GET_LOCK(CONCAT('codeitda010_',MD5(DATABASE())),30) INTO lock_held;
    IF lock_held IS NULL OR lock_held <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: migration lock is unavailable';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()
        AND table_name IN ('auth_sessions','refresh_tokens','member_email_verifications','account_mail_tokens','member_settings')) <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: apply migrations 001 through 009 first';
    END IF;
    IF EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE constraint_schema=DATABASE()
        AND table_name='refresh_tokens' AND referenced_table_name='auth_sessions'
        AND constraint_name<>'fk_refresh_tokens_session') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: nonstandard session FK requires manual review';
    END IF;

    IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='auth_sessions' AND column_name='id' AND data_type='varchar') THEN
        IF EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE constraint_schema=DATABASE() AND table_name='refresh_tokens' AND constraint_name='fk_refresh_tokens_session') THEN
            ALTER TABLE refresh_tokens DROP FOREIGN KEY fk_refresh_tokens_session;
        END IF;
        ALTER TABLE auth_sessions
            CHANGE COLUMN id session_key VARCHAR(36) NOT NULL,
            DROP PRIMARY KEY,
            ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
            ADD CONSTRAINT uk_auth_sessions_session_key UNIQUE(session_key);
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='auth_sessions' AND column_name='session_key' AND data_type='varchar') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: unexpected session schema';
    END IF;
    IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='refresh_tokens' AND column_name='session_id' AND data_type='varchar') THEN
        IF EXISTS(SELECT 1 FROM refresh_tokens t WHERE NOT EXISTS(
            SELECT 1 FROM auth_sessions s WHERE s.session_key=t.session_id OR CAST(s.id AS CHAR)=t.session_id)) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: a refresh token has no matching session';
        END IF;
        UPDATE refresh_tokens t JOIN auth_sessions s ON s.session_key=t.session_id SET t.session_id=CAST(s.id AS CHAR);
        ALTER TABLE refresh_tokens MODIFY COLUMN session_id BIGINT NOT NULL;
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='refresh_tokens' AND column_name='id') THEN
        ALTER TABLE refresh_tokens DROP PRIMARY KEY,
            ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
            ADD CONSTRAINT uk_refresh_tokens_token_hash UNIQUE(token_hash);
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE constraint_schema=DATABASE() AND table_name='refresh_tokens' AND constraint_name='fk_refresh_tokens_session') THEN
        ALTER TABLE refresh_tokens ADD CONSTRAINT fk_refresh_tokens_session FOREIGN KEY(session_id) REFERENCES auth_sessions(id);
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='account_mail_tokens' AND column_name='id') THEN
        ALTER TABLE account_mail_tokens DROP PRIMARY KEY,
            ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
            ADD CONSTRAINT uk_account_mail_tokens_hash UNIQUE(hash);
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='member_email_verifications' AND column_name='id') THEN
        ALTER TABLE member_email_verifications DROP PRIMARY KEY,
            ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
            ADD CONSTRAINT uk_member_email_verifications_member UNIQUE(member_id);
    END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='member_settings' AND column_name='id') THEN
        ALTER TABLE member_settings DROP PRIMARY KEY,
            ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST,
            ADD CONSTRAINT uk_member_settings_member UNIQUE(member_id);
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
        AND table_name IN ('auth_sessions','refresh_tokens','member_email_verifications','account_mail_tokens','member_settings')
        AND column_name='id' AND data_type='bigint' AND column_key='PRI' AND extra LIKE '%auto_increment%') <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='010: expected five BIGINT AUTO_INCREMENT primary keys';
    END IF;
    DO RELEASE_LOCK(CONCAT('codeitda010_',MD5(DATABASE())));
END$$
CALL codeitda_align_primary_keys_010()$$
DROP PROCEDURE codeitda_align_primary_keys_010$$
DELIMITER ;
