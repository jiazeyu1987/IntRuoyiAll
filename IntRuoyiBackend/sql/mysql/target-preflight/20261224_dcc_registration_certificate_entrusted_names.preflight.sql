-- release-target-preflight: migrationId=20261224_dcc_registration_certificate_entrusted_names; allowedEnvironments=test,backup,prod
SELECT CASE WHEN NOT EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_snapshot_entrusted' AND COLUMN_NAME='enterprise_id' AND DATA_TYPE='bigint' AND IS_NULLABLE='NO')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261224_dcc_registration_certificate_entrusted_names:UNSUPPORTED_PROJECTION'
 WHEN EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_entrusted_name')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261224_dcc_registration_certificate_entrusted_names:ALREADY_EXISTS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261224_dcc_registration_certificate_entrusted_names' END AS result;
