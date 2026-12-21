-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261202_mes_stage1_event_signature_scope; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 原有事件和每组首条事件仍独占 0。仅同一份工序签名的后续检验任务使用自己的任务号。
ALTER TABLE mes_pro_process_pool_event
    ADD COLUMN pqc_signature_member_task_id BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_mes_pqc_signature_member CHECK (
        pqc_signature_member_task_id = 0 OR (
            pqc_signature_member_task_id > 0 AND event_type = 'PQC_INSPECTION'
            AND feedback_source_type = 'MES_PQC_INSPECTION_TASK'
            AND feedback_source_id = pqc_signature_member_task_id
            AND signature_snapshot IS NOT NULL
            AND JSON_CONTAINS_PATH(signature_snapshot, 'one', '$.pqcProcessScope.tasks') = 1
        )
    ),
    DROP INDEX uk_mes_pro_process_pool_event_signature,
    ADD UNIQUE KEY uk_mes_pro_process_pool_event_signature
        (tenant_id, checked_signature_id, deleted, pqc_signature_member_task_id);
