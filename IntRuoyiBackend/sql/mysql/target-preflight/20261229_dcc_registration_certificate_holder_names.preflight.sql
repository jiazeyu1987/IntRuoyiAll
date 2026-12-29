-- release-target-preflight: migrationId=20261229_dcc_registration_certificate_holder_names; allowedEnvironments=test,backup,prod
SELECT CASE WHEN EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='dcc_registration_certificate_holder_name')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_certificate_holder_names:ALREADY_EXISTS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261229_dcc_registration_certificate_holder_names' END AS result;
