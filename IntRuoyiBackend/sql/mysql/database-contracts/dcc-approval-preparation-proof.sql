SELECT CASE WHEN
 EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_approval_preparation_proof' AND ENGINE='InnoDB' AND TABLE_COMMENT='DCC_PREPARATION_PROOF_V1_READY')
 AND (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_approval_preparation_proof' AND IS_NULLABLE='NO' AND (
   (COLUMN_NAME='tenant_id' AND COLUMN_TYPE='bigint')
   OR (COLUMN_NAME='proof_type' AND COLUMN_TYPE='varchar(16)' AND COLLATION_NAME='ascii_bin')
   OR (COLUMN_NAME='token_hash' AND COLUMN_TYPE='char(64)' AND COLLATION_NAME='ascii_bin')
   OR (COLUMN_NAME='payload_json' AND COLUMN_TYPE='longtext' AND COLLATION_NAME='utf8mb4_bin')
   OR (COLUMN_NAME='create_time' AND COLUMN_TYPE='datetime(6)')))=5
 AND (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_approval_preparation_proof' AND INDEX_NAME='PRIMARY' AND NON_UNIQUE=0 AND SUB_PART IS NULL AND (
   (SEQ_IN_INDEX=1 AND COLUMN_NAME='tenant_id') OR (SEQ_IN_INDEX=2 AND COLUMN_NAME='proof_type') OR (SEQ_IN_INDEX=3 AND COLUMN_NAME='token_hash')))=3
 THEN 'DATABASE_CONTRACT_PASS:dcc-approval-preparation-proof'
 ELSE 'DATABASE_CONTRACT_FAIL:dcc-approval-preparation-proof' END;
