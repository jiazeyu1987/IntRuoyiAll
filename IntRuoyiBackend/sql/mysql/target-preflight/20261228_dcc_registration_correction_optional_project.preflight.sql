-- release-target-preflight: migrationId=20261228_dcc_registration_correction_optional_project; allowedEnvironments=test,backup,prod
-- Require exact predecessor guards for both tables; verify every referenced column.
SELECT CASE
  WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS
    WHERE TRIGGER_SCHEMA=DATABASE() AND TRIGGER_NAME='trg_dcc_reg_cert_version_immutable_bu'
      AND EVENT_OBJECT_TABLE='dcc_registration_certificate_version' AND EVENT_MANIPULATION='UPDATE' AND ACTION_TIMING='BEFORE'
      AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256)='c1984d813f3791841b18663acce5246697ebf3ebb21122cab1597a0cb56d8d5e')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_dcc_registration_correction_optional_project:UNSUPPORTED_VERSION_TRIGGER'
  WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS
    WHERE TRIGGER_SCHEMA=DATABASE() AND TRIGGER_NAME='trg_dcc_reg_cert_master_immutable_bu'
      AND EVENT_OBJECT_TABLE='dcc_registration_certificate' AND EVENT_MANIPULATION='UPDATE' AND ACTION_TIMING='BEFORE'
      AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256) IN ('0bcc666c825cac839cd008e0c1497d814d6b3b2e609f9bce3e78d9e4156932db','42c004d3b36e6746d4fed6b18d109117023c4622f06cbd8710ea9e1ffbc0bfce'))
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_dcc_registration_correction_optional_project:UNSUPPORTED_MASTER_TRIGGER'
  WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate' AND COLUMN_NAME IN ('id','tenant_id','status','deleted','row_version','first_obtained_date','owner_company_id','product_master_id','project_code_id','current_version_id','pending_version_id','current_snapshot_id','creator','create_time','updater'))<>15
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_access_request' AND COLUMN_NAME IN ('id','tenant_id','certificate_id','deleted','status','request_type','detail_json'))<>7
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_bpm_binding' AND COLUMN_NAME IN ('tenant_id','request_id','status'))<>3
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_snapshot' AND COLUMN_NAME IN ('id','tenant_id','version_id','deleted','facts_json','revision_no'))<>6
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_project_code' AND COLUMN_NAME IN ('id','tenant_id','deleted','product_master_id','library_scope','status'))<>6
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_audit' AND COLUMN_NAME IN ('tenant_id','certificate_id','owner_company_id','version_id','snapshot_id','event_type','result','result_code','actor_id','detail_json','id','event_key'))<>12
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_version' AND COLUMN_NAME IN ('id','tenant_id','certificate_id','version_no','version_type','certificate_no','approval_date','effective_date','expiry_date','classification','category_changed','base_snapshot_id','formalized_at','formalized_by','deleted','status','updater','remark'))<>18
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261228_dcc_registration_correction_optional_project:MISSING_REQUIRED_COLUMNS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261228_dcc_registration_correction_optional_project'
END;
