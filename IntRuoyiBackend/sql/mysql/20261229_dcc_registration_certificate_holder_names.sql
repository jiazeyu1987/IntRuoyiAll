-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261224_dcc_registration_certificate_entrusted_names; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=1
CREATE TABLE dcc_registration_certificate_holder_name (
 id bigint NOT NULL AUTO_INCREMENT,
 tenant_id bigint NOT NULL,
 certificate_type varchar(16) COLLATE utf8mb4_bin NOT NULL,
 name_hash char(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 display_name varchar(4096) NOT NULL,
 source_snapshot_id bigint NOT NULL,
 create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(id),
 UNIQUE KEY uk_rc_holder_name(tenant_id,certificate_type,name_hash)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
