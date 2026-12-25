-- release-target-preflight: migrationId=20261224_dcc_registration_certificate_upload_draft; allowedEnvironments=test,backup,prod
SELECT CASE WHEN EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
 AND TABLE_NAME IN ('dcc_registration_certificate_upload_draft','dcc_registration_certificate_upload_draft_file'))
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261224_dcc_registration_certificate_upload_draft:ALREADY_EXISTS'
 WHEN NOT EXISTS(SELECT 1 FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE()
 AND CONSTRAINT_NAME='chk_dcc_reg_cert_file_kind' AND CHECK_CLAUSE LIKE '%CE_PRODUCT_LIST_PROOF%'
 AND CHECK_CLAUSE LIKE '%FDA_INDICATIONS_FOR_USE%' AND CHECK_CLAUSE NOT LIKE '%FDA_LISTING_SCREENSHOT%')
 THEN 'TARGET_PREFLIGHT_BLOCKED:20261224_dcc_registration_certificate_upload_draft:UNSUPPORTED_MATERIALS'
 ELSE 'TARGET_PREFLIGHT_PASS:20261224_dcc_registration_certificate_upload_draft' END AS result;
