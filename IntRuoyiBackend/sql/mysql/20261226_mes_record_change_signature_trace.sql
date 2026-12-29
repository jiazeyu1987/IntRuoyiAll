-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261226_mes_signature_personnel_snapshot; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 申请说明、申请备注、驳回/退回原因与审批备注分别保存。仅增加可空列，不回填。
SET @approval_comment_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
        AND table_name = 'mes_pro_edhr_record_change_event' AND column_name = 'approval_comment'),
    'SELECT 1',
    'ALTER TABLE mes_pro_edhr_record_change_event ADD COLUMN approval_comment TEXT NULL COMMENT ''审批人备注'''
);
PREPARE add_approval_comment FROM @approval_comment_ddl;
EXECUTE add_approval_comment;
DEALLOCATE PREPARE add_approval_comment;

-- 单张变更按签署对象关联执行记录。整批申请不关联表单。只隐藏系统生成的空意见标记。
CREATE OR REPLACE ALGORITHM=TEMPTABLE SQL SECURITY INVOKER VIEW mes_batch_signature_fact AS
SELECT
    s.id AS `id`,
    CASE WHEN e.id IS NOT NULL THEN e.id ELSE 0 END AS `execution_id`,
    s.actor_id AS `actor_id`,
    s.action_code AS `action_type`,
    CASE WHEN s.authentication_method LIKE '%PIN' THEN 'PIN' WHEN s.authentication_method LIKE '%PASSWORD' THEN 'PASSWORD' ELSE s.authentication_method END AS `signature_mode`,
    s.authentication_method <> 'SESSION_CONFIRMATION' AS `password_verified`,
    CASE WHEN s.action_code IN ('APPROVE', 'REVIEW_APPROVE')
        AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.opinionSource')) = 'SYSTEM'
        THEN NULL ELSE s.reason END AS `comment`,
    s.signed_at AS `signed_at`,
    s.business_occurred_at AS `business_occurred_at`,
    NULL AS `selected_signed_at`,
    s.signed_at AS `signature_display_at`,
    'SERVER_TIME' COLLATE utf8mb4_unicode_ci AS `signature_time_mode`,
    NULL AS `selected_time_zone`,
    NULL AS `selected_time_reason`,
    NULL AS `selected_time_policy_version`,
    NULL AS `selected_time_audit_hash`,
    CASE WHEN p.signature_id IS NOT NULL THEN p.process_instance_id ELSE NULLIF(s.process_instance_id, '') END COLLATE utf8mb4_unicode_ci AS `process_instance_id`,
    NULLIF(s.task_id, '') AS `bpm_task_id`,
    NULLIF(s.node_code, '') AS `bpm_task_definition_key`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.bpmTaskName')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `bpm_task_name`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureCellKey')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `signature_cell_key`,
    CAST(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureRowIndex')), 'null'), '') AS UNSIGNED) AS `signature_row_index`,
    CAST(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureColumnIndex')), 'null'), '') AS UNSIGNED) AS `signature_column_index`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceType')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `review_source_type`,
    CAST(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceId')), 'null'), '') AS UNSIGNED) AS `review_source_id`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceName')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `review_source_name`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.approvalResult')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `approval_result`,
    CASE WHEN s.action_code IN ('APPROVE', 'REVIEW_APPROVE')
        AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.opinionSource')) = 'SYSTEM'
        THEN NULL ELSE s.reason END AS `reason`,
    NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureIdentity.displayName')), 'null') COLLATE utf8mb4_unicode_ci AS `actor_name`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.actorUsernameSnapshot')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `actor_username_snapshot`,
    NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureIdentity.displayName')), 'null') COLLATE utf8mb4_unicode_ci AS `actor_nickname_snapshot`,
    CAST(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.actorDeptIdSnapshot')), 'null'), '') AS UNSIGNED) AS `actor_dept_id_snapshot`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.actorDeptNameSnapshot')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `actor_dept_name_snapshot`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.actorPostNamesSnapshot')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `actor_post_names_snapshot`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.actorRoleNamesSnapshot')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `actor_role_names_snapshot`,
    s.meaning_label AS `signature_purpose`,
    NULL AS `authorization_basis`,
    s.authentication_method AS `authentication_method`,
    NULL AS `record_version_snapshot`,
    NULL AS `record_hash_snapshot`,
    NULL AS `client_ip_snapshot`,
    NULL AS `user_agent_snapshot`,
    CASE WHEN e.id IS NOT NULL THEN COALESCE(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.after_content_json, '$.personnelSnapshot.snapshotStatus')), 'null'), ''), 'MISSING') ELSE 'CAPTURED' END COLLATE utf8mb4_unicode_ci AS `snapshot_status`,
    b.reason_category AS `reason_category`,
    a.audit_batch_id AS `audit_batch_id`,
    NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureChallengeHash')), 'null'), '') COLLATE utf8mb4_unicode_ci AS `signature_challenge_hash`,
    CASE WHEN a.signature_id IS NOT NULL THEN a.field_audit_revision ELSE CAST(NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.fieldAuditRevision')), 'null'), '') AS UNSIGNED) END AS `field_audit_revision`,
    CASE WHEN a.signature_id IS NOT NULL THEN a.field_audit_head_hash ELSE NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.fieldAuditHeadHash')), 'null'), '') END COLLATE utf8mb4_unicode_ci AS `field_audit_head_hash`,
    CASE WHEN a.signature_id IS NOT NULL THEN a.cell_values_hash ELSE NULLIF(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.cellValuesHash')), 'null'), '') END COLLATE utf8mb4_unicode_ci AS `cell_values_hash`,
    s.creator, s.create_time, s.updater, s.update_time, s.deleted, s.tenant_id
FROM system_electronic_signature s
LEFT JOIN mes_pro_batch_record_execution e ON e.tenant_id = s.tenant_id AND e.deleted = 0
    AND (s.action_code IN ('SUBMIT','FORM_REVIEW','FIELD_CHANGE','REVIEW_APPROVE','APPROVE','REJECT','ARCHIVE_SEAL')
        OR (s.action_code = 'RECORD_CHANGE_REQUEST' AND e.id > 0
            AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceType')) = 'RECORD_CHANGE'
            AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.businessContext.targetScope')) = 'EXECUTION'))
    AND CAST(e.id AS CHAR) = JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.executionId'))
LEFT JOIN mes_signature_link p ON p.tenant_id = s.tenant_id AND p.signature_id = s.id
    AND p.link_type = 'PROCESS' AND p.execution_id = e.id AND s.action_code = 'SUBMIT'
LEFT JOIN mes_signature_link a ON a.tenant_id = s.tenant_id AND a.signature_id = s.id
    AND a.link_type = 'FIELD_AUDIT' AND a.execution_id = e.id
LEFT JOIN mes_pro_batch_record_execution_field_audit_batch b ON b.tenant_id = s.tenant_id
    AND b.id = a.audit_batch_id AND b.execution_id = e.id AND b.signature_id = s.id AND b.deleted = 0
WHERE s.deleted = 0 AND s.verification_status = 'VALID'
    AND s.module_code = 'MES' AND s.subject_type = 'MES_BATCH_RECORD'
    AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.adapter')) = 'MES_BATCH_RECORD'
    AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.actionType')) = s.action_code
    AND (NOT (s.action_code IN ('SUBMIT','FORM_REVIEW','FIELD_CHANGE','REVIEW_APPROVE','APPROVE','REJECT','ARCHIVE_SEAL')) OR e.id IS NOT NULL);
