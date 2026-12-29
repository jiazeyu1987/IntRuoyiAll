-- release-target-preflight: migrationId=20261229_dcc_registration_initial_expiry; allowedEnvironments=test,backup,prod
SELECT CASE
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
   AND TRIGGER_NAME='trg_dcc_reg_cert_version_immutable_bu'
   AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256)='c1984d813f3791841b18663acce5246697ebf3ebb21122cab1597a0cb56d8d5e')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:UNSUPPORTED_VERSION_TRIGGER'
 WHEN NOT EXISTS (SELECT 1 FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA=DATABASE()
   AND TRIGGER_NAME='trg_dcc_reg_cert_master_immutable_bu'
   AND SHA2(REGEXP_REPLACE(ACTION_STATEMENT,'[[:space:]`]+',''),256) IN (
     -- Same 20261228 trigger, with or without the SQL client's removal of its internal line comment.
     '7e1413b4c58f6cf047e8c8db7d64f94dc2e0c97dbe2526ea9ad27a1e042ca321',
     'c4fdbf3d2ee50098485196616678e3db064680559fb1d64487bbedaa0e1646a9'))
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:UNSUPPORTED_MASTER_TRIGGER'
 WHEN (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'
   AND TABLE_NAME IN ('dcc_registration_certificate','dcc_registration_certificate_version',
     'dcc_registration_certificate_snapshot','dcc_registration_certificate_snapshot_entrusted',
     'dcc_registration_certificate_access_request','dcc_registration_certificate_change',
     'dcc_registration_certificate_audit','dcc_data_relation','dcc_product_catalog'))<>9
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261229_dcc_registration_initial_expiry:MISSING_TRANSACTIONAL_TABLE'
 ELSE 'TARGET_PREFLIGHT_PASS:20261229_dcc_registration_initial_expiry'
END;
