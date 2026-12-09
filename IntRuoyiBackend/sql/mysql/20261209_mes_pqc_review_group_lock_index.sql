-- release-migration: allowedEnvironments=test,backup,prod; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Required before deploying the indexed PQC review query. No missing-column/index fallback.
-- Verify JSON_VALID(raw_payload) for non-null payloads before migration; invalid JSON fails migration.
-- SHA-256 avoids truncating long group identifiers. The query also compares the original identifier.
ALTER TABLE mes_pro_process_pool_event
    ADD COLUMN pqc_submission_group_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin
        GENERATED ALWAYS AS (SHA2(JSON_UNQUOTE(JSON_EXTRACT(raw_payload, '$.pqcSubmissionGroupId')), 256)) STORED,
    ADD INDEX idx_pqc_review_group (tenant_id, event_type, deleted, pqc_submission_group_hash, id);
-- Acceptance: EXPLAIN the production SELECT with FORCE INDEX(idx_pqc_review_group).
-- key must be idx_pqc_review_group, access ref/range with all four equality prefixes;
-- null/missing/blank groups continue through the existing single-event primary-key path.
