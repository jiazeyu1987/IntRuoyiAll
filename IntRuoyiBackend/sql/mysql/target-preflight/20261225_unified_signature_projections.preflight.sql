-- release-target-preflight: migrationId=20261225_unified_signature_projections; allowedEnvironments=test,backup,prod
-- 验证两个视图依赖的列。已存在的业务表必须支持原主键和约束，不能以同名普通表替换视图。
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'system_electronic_signature'
      AND column_name IN ('action_code', 'actor_id', 'authentication_method', 'business_occurred_at',
      'canonical_content_json', 'create_time', 'creator', 'deleted', 'id', 'meaning_label',
      'module_code', 'node_code', 'process_instance_id', 'reason', 'signed_at', 'subject_type',
      'task_id', 'tenant_id', 'update_time', 'updater', 'verification_status')) = 21
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_batch_record_execution'
      AND column_name IN ('deleted', 'id', 'tenant_id')) = 3
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_batch_record_execution_field_audit_batch'
      AND column_name IN ('deleted', 'execution_id', 'id', 'reason_category', 'signature_id', 'tenant_id')) = 6
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'system_electronic_signature'
      AND ((column_name = 'canonical_content_json' AND data_type = 'json')
        OR (column_name = 'signed_at' AND data_type = 'datetime' AND datetime_precision = 6)
        OR (column_name = 'business_occurred_at' AND data_type = 'datetime' AND is_nullable = 'YES'))) = 3
  AND NOT EXISTS (SELECT 1 FROM information_schema.tables
    WHERE table_schema = DATABASE() AND table_name IN ('dcc_file_signature_fact', 'mes_batch_signature_fact')
      AND table_type <> 'VIEW')
  AND (NOT EXISTS (SELECT 1 FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_name = 'mes_signature_link')
    OR ((SELECT COUNT(*) FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'mes_signature_link'
        AND column_name IN ('tenant_id', 'signature_id', 'execution_id', 'link_type', 'process_instance_id',
      'audit_batch_id', 'field_audit_revision', 'field_audit_head_hash', 'cell_values_hash',
      'create_time')) = 10
      AND (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'mes_signature_link' AND index_name = 'PRIMARY') = 'tenant_id,signature_id,link_type'
      AND EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'mes_signature_link'
          AND constraint_type = 'CHECK' AND constraint_name = 'chk_mes_signature_link_type' AND enforced = 'YES')))
  AND (NOT EXISTS (SELECT 1 FROM information_schema.tables
      WHERE table_schema = DATABASE() AND table_name = 'mes_batch_record_activity')
    OR ((SELECT COUNT(*) FROM information_schema.columns
      WHERE table_schema = DATABASE() AND table_name = 'mes_batch_record_activity'
        AND column_name IN ('id', 'execution_id', 'actor_id', 'action_type', 'signature_mode', 'password_verified',
      'comment', 'signed_at', 'business_occurred_at', 'selected_signed_at', 'signature_display_at',
      'signature_time_mode', 'selected_time_zone', 'selected_time_reason',
      'selected_time_policy_version', 'selected_time_audit_hash', 'process_instance_id',
      'bpm_task_id', 'bpm_task_definition_key', 'bpm_task_name', 'signature_cell_key',
      'signature_row_index', 'signature_column_index', 'review_source_type', 'review_source_id',
      'review_source_name', 'approval_result', 'reason', 'actor_name', 'actor_username_snapshot',
      'actor_nickname_snapshot', 'actor_dept_id_snapshot', 'actor_dept_name_snapshot',
      'actor_post_names_snapshot', 'actor_role_names_snapshot', 'signature_purpose',
      'authorization_basis', 'authentication_method', 'record_version_snapshot',
      'record_hash_snapshot', 'client_ip_snapshot', 'user_agent_snapshot', 'snapshot_status',
      'reason_category', 'audit_batch_id', 'signature_challenge_hash', 'field_audit_revision',
      'field_audit_head_hash', 'cell_values_hash', 'creator', 'create_time', 'updater',
      'update_time', 'deleted', 'tenant_id')) = 55
      AND (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'mes_batch_record_activity' AND index_name = 'PRIMARY') = 'id'
      AND EXISTS (SELECT 1 FROM information_schema.table_constraints
        WHERE table_schema = DATABASE() AND table_name = 'mes_batch_record_activity'
          AND constraint_type = 'CHECK' AND constraint_name = 'chk_mes_batch_activity' AND enforced = 'YES')))
  THEN 'TARGET_PREFLIGHT_PASS:20261225_unified_signature_projections'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261225_unified_signature_projections:SIGNATURE_PROJECTION_SCHEMA' END;
