-- release-target-preflight: migrationId=20261209_dcc_approval_preparation_proof; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_approval_preparation_proof')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_approval_preparation_proof:TARGET_ALREADY_EXISTS'
 WHEN (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
   (TABLE_NAME='dcc_controlled_file_route_snapshot' AND COLUMN_NAME IN ('tenant_id','runtime_approval_nodes_json'))
   OR (TABLE_NAME='dcc_obsolete_form_runtime_snapshot' AND COLUMN_NAME IN ('tenant_id','canonical_preparation_json'))
   OR (TABLE_NAME='bpm_form_action_snapshot' AND COLUMN_NAME IN ('tenant_id','instance_id','snapshot_type','form_data_json'))
   OR (TABLE_NAME='bpm_form_action_instance' AND COLUMN_NAME IN ('tenant_id','id','data_domain','system_code','object_type','action_code','bpm_process_instance_id'))))<>15
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261209_dcc_approval_preparation_proof:SOURCE_SHAPE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261209_dcc_approval_preparation_proof' END;
