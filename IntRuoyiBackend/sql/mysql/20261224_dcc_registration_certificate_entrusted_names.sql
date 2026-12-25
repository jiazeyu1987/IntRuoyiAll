-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261223_dcc_registration_certificate_project_identity; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=1
-- No historical evidence is rewritten or published. Existing enterprise_id remains an MDM identity only.
ALTER TABLE dcc_registration_certificate_snapshot_entrusted MODIFY COLUMN enterprise_id bigint NULL COMMENT 'Legacy MDM id; NULL for manually entered name';
CREATE TABLE dcc_registration_certificate_entrusted_name (
 id bigint NOT NULL AUTO_INCREMENT,
 tenant_id bigint NOT NULL,
 certificate_type varchar(16) COLLATE utf8mb4_bin NOT NULL,
 normalized_name varchar(255) COLLATE utf8mb4_bin NOT NULL,
 display_name varchar(255) NOT NULL,
 source_snapshot_id bigint NOT NULL,
 create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(id),
 UNIQUE KEY uk_rc_entrusted_name(tenant_id,certificate_type,normalized_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
