-- release-target-preflight: migrationId=20261226_mes_record_change_signature_trace; allowedEnvironments=test,backup,prod
-- 仅核对变更事件表与签名视图依赖。已存在的审批备注列须为可空文本。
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
  AND (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_edhr_record_change_event'
      AND column_name IN ('id','reason_text','remark','decision_reason')) = 4
  AND NOT EXISTS (SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'mes_pro_edhr_record_change_event'
      AND column_name = 'approval_comment' AND (data_type <> 'text' OR is_nullable <> 'YES'))
  AND EXISTS (SELECT 1 FROM information_schema.views
    WHERE table_schema = DATABASE() AND table_name = 'mes_batch_signature_fact')
  THEN 'TARGET_PREFLIGHT_PASS:20261226_mes_record_change_signature_trace'
  ELSE 'TARGET_PREFLIGHT_BLOCKED:20261226_mes_record_change_signature_trace:SIGNATURE_PROJECTION_SCHEMA' END;
