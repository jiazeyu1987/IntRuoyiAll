-- release-target-preflight: migrationId=20261226_dcc_registration_certificate_rejection_opinion; allowedEnvironments=test,backup,prod
SELECT CASE WHEN EXISTS (
  SELECT 1 FROM information_schema.columns c JOIN information_schema.tables t
    ON t.table_schema = c.table_schema AND t.table_name = c.table_name
  WHERE c.table_schema = DATABASE() AND c.table_name = 'dcc_registration_certificate_access_request'
    AND c.column_name = 'reject_reason' AND c.data_type = 'varchar' AND c.is_nullable = 'YES'
    AND c.collation_name = t.table_collation AND c.column_default IS NULL
    AND (c.character_maximum_length = 512 OR c.character_maximum_length >= 1000)
) AND EXISTS (
  SELECT 1 FROM information_schema.table_constraints
  WHERE table_schema = DATABASE() AND table_name = 'dcc_registration_certificate_access_request'
    AND constraint_name = 'chk_dcc_reg_cert_access_request_reject' AND constraint_type = 'CHECK'
) THEN 'TARGET_PREFLIGHT_PASS:20261226_dcc_registration_certificate_rejection_opinion'
ELSE 'TARGET_PREFLIGHT_BLOCKED:20261226_dcc_registration_certificate_rejection_opinion:REJECTION_REASON_SCHEMA' END;
