-- Current application requirement, independent of migration ledger status.
-- Historical runs remain NULL; targeted runs retain their exact submitted code.
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.TABLES
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run'
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')=1
  AND (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run'
      AND COLUMN_NAME='target_code' AND COLUMN_TYPE='varchar(100)' AND IS_NULLABLE='YES'
      AND COLUMN_DEFAULT IS NULL AND EXTRA='')=1
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run'
      AND INDEX_NAME='idx_erp_sync_run_target')=4
  AND (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='erp_kingdee_sync_run'
      AND INDEX_NAME='idx_erp_sync_run_target' AND NON_UNIQUE=1 AND INDEX_TYPE='BTREE'
      AND IS_VISIBLE='YES' AND SUB_PART IS NULL AND EXPRESSION IS NULL AND COLLATION='A'
      AND ((SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR
           (SEQ_IN_INDEX=2 AND COLUMN_NAME='sync_type') OR
           (SEQ_IN_INDEX=3 AND COLUMN_NAME='target_code') OR
           (SEQ_IN_INDEX=4 AND COLUMN_NAME='deleted')))=4
THEN 'DATABASE_CONTRACT_PASS:erp-kingdee-sync-target-code'
ELSE 'DATABASE_CONTRACT_FAIL:erp-kingdee-sync-target-code' END;
