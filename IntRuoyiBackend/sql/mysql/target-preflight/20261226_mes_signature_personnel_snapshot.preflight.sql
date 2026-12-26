-- release-target-preflight: migrationId=20261226_mes_signature_personnel_snapshot; allowedEnvironments=test,backup,prod
-- 仅核对替换 MES 视图实际引用的表和列，不要求人员组织字段必填。
SELECT CASE WHEN
  (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'system_electronic_signature'
      AND column_name IN ('action_code', 'actor_id', 'after_content_json', 'authentication_method', 'business_occurred_at',
      'canonical_content_json', 'create_time', 'creator', 'deleted', 'id', 'meaning_label',
      'module_code', 'node_code', 'process_instance_id', 'reason', 'signed_at', 'subject_type',
      'task_id', 'tenant_id', 'update_time', 'updater', 'verification_status')) = 22
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'system_electronic_signature'
      AND column_name IN ('canonical_content_json', 'after_content_json') AND data_type = 'json') = 2
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_batch_record_execution'
      AND column_name IN ('deleted', 'id', 'tenant_id')) = 3
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_signature_link'
      AND column_name IN ('tenant_id', 'signature_id', 'execution_id', 'link_type', 'process_instance_id',
        'audit_batch_id', 'field_audit_revision', 'field_audit_head_hash', 'cell_values_hash')) = 9
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_batch_record_execution_field_audit_batch'
      AND column_name IN ('deleted', 'execution_id', 'id', 'reason_category', 'signature_id', 'tenant_id')) = 6
  AND EXISTS (SELECT 1 FROM information_schema.views
    WHERE table_schema = DATABASE() AND table_name = 'mes_batch_signature_fact')
  THEN 'TARGET_PREFLIGHT_PASS:20261226_mes_signature_personnel_snapshot'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261226_mes_signature_personnel_snapshot:SIGNATURE_PROJECTION_SCHEMA' END;
