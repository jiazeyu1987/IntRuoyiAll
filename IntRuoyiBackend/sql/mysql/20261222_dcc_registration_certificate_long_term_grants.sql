-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260818_dcc_registration_certificate_access; type=schema; riskLevel=medium
-- NULL denotes no time limit. Preserve revoked grants and all legacy consumption/audit rows.
ALTER TABLE dcc_registration_certificate_grant
    MODIFY COLUMN expires_at DATETIME NULL DEFAULT NULL COMMENT 'NULL for long-term access';

UPDATE dcc_registration_certificate_grant
   SET expires_at = NULL
 WHERE status = 'ACTIVE' AND deleted = 0 AND expires_at IS NOT NULL
   AND grant_type IN ('VIEW_OLD_CERTIFICATE', 'DOWNLOAD');
