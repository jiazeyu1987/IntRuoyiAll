-- release-target-preflight: migrationId=20261210_dcc_registration_certificate_threshold_notify_payload; allowedEnvironments=test,backup,prod
SELECT CASE WHEN COUNT(*) = 1
 THEN 'TARGET_PREFLIGHT_PASS:20261210_dcc_registration_certificate_threshold_notify_payload'
 ELSE 'TARGET_PREFLIGHT_BLOCKED:20261210_dcc_registration_certificate_threshold_notify_payload:TEMPLATE_COUNT' END
FROM system_notify_template
WHERE code='DCC_REGISTRATION_CERTIFICATE_THRESHOLD_REMINDER' AND deleted=b'0';
