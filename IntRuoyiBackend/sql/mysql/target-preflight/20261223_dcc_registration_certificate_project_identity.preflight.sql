-- release-target-preflight: migrationId=20261223_dcc_registration_certificate_project_identity; allowedEnvironments=test,backup,prod
-- Replace only the exact 20261211 attribute correction trigger; verify every referenced column.
SELECT CASE
  WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS
    WHERE TRIGGER_SCHEMA=DATABASE() AND TRIGGER_NAME='trg_dcc_reg_cert_master_immutable_bu'
      AND EVENT_OBJECT_TABLE='dcc_registration_certificate' AND EVENT_MANIPULATION='UPDATE' AND ACTION_TIMING='BEFORE'
      AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256)='ad625bb357308235de42a4f40d8ce5485c758d951e4545895f83a0149d681986')
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_dcc_registration_certificate_project_identity:UNSUPPORTED_MASTER_TRIGGER'
  WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate' AND COLUMN_NAME IN ('id','tenant_id','status','deleted','row_version','first_obtained_date','owner_company_id','product_master_id','project_code_id','current_version_id','pending_version_id','current_snapshot_id','creator','create_time','updater'))<>15
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_access_request' AND COLUMN_NAME IN ('id','tenant_id','certificate_id','deleted','status','request_type','detail_json'))<>7
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_bpm_binding' AND COLUMN_NAME IN ('tenant_id','request_id','status'))<>3
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_snapshot' AND COLUMN_NAME IN ('id','tenant_id','version_id','deleted','facts_json'))<>5
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_project_code' AND COLUMN_NAME IN ('id','tenant_id','deleted','product_master_id','library_scope','status'))<>6
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_audit' AND COLUMN_NAME IN ('tenant_id','certificate_id','owner_company_id','version_id','snapshot_id','event_type','result','result_code','actor_id','detail_json'))<>10
    THEN 'TARGET_PREFLIGHT_BLOCKED:20261223_dcc_registration_certificate_project_identity:MISSING_REQUIRED_COLUMNS'
  ELSE 'TARGET_PREFLIGHT_PASS:20261223_dcc_registration_certificate_project_identity'
END;
