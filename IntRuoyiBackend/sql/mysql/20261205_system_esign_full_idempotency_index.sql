-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260908_system_electronic_signature_subject_id_capacity; type=schema; riskLevel=medium
-- EDHR-013: compare the complete identity, including version/hash at the end.
-- Prerequisites: MySQL/InnoDB supports 3072-byte index keys; idempotency_key is varchar(512).
-- Read-only preflight (operator must inspect before execution):
-- SHOW CREATE TABLE system_electronic_signature;
-- SHOW INDEX FROM system_electronic_signature;
-- No signature facts, evidence hashes, or existing keys are rewritten.
-- A single ALTER preserves uniqueness throughout; failure leaves the old index intact.
DROP PROCEDURE IF EXISTS intruoyi_fix_esign_full_idempotency;
DELIMITER $$
CREATE PROCEDURE intruoyi_fix_esign_full_idempotency()
BEGIN
    DECLARE index_shape TEXT;
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_electronic_signature'
          AND ENGINE='InnoDB' AND ROW_FORMAT IN ('Dynamic', 'Compressed')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='EDHR013: requires InnoDB Dynamic/Compressed signature table';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_electronic_signature'
          AND COLUMN_NAME='idempotency_key' AND DATA_TYPE='varchar'
          AND CHARACTER_MAXIMUM_LENGTH=512 AND COLLATION_NAME='utf8mb4_unicode_ci'
          AND IS_NULLABLE='NO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='EDHR013: unexpected idempotency_key schema';
    END IF;
    IF @@innodb_page_size < 16384 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='EDHR013: requires InnoDB page size >= 16KiB';
    END IF;
    SELECT GROUP_CONCAT(CONCAT(COLUMN_NAME, ':', COALESCE(SUB_PART, 0), ':', NON_UNIQUE)
                        ORDER BY SEQ_IN_INDEX SEPARATOR ',') INTO index_shape
      FROM information_schema.STATISTICS
     WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='system_electronic_signature'
       AND INDEX_NAME='uk_system_esign_idempotency';
    IF index_shape = 'tenant_id:0:0,idempotency_key:0:0,deleted:0:0' THEN
        SELECT 'EDHR013: full identity index already installed' AS result;
    ELSEIF index_shape = 'tenant_id:0:0,idempotency_key:191:0,deleted:0:0' THEN
        ALTER TABLE `system_electronic_signature`
            DROP INDEX `uk_system_esign_idempotency`,
            ADD UNIQUE INDEX `uk_system_esign_idempotency` (`tenant_id`, `idempotency_key`, `deleted`);
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='EDHR013: missing or unexpected idempotency unique index';
    END IF;
END$$
DELIMITER ;
CALL intruoyi_fix_esign_full_idempotency();
DROP PROCEDURE IF EXISTS intruoyi_fix_esign_full_idempotency;
-- Rollback requires checking for equal first-191 prefixes first; restoring the defective
-- prefix index can fail once valid distinct long keys have been recorded. Do not delete evidence.
