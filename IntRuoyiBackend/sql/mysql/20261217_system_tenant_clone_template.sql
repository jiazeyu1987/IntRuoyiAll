-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=low
-- Private, named selections only. No tenant snapshot, personal data or connection configuration.
CREATE TABLE IF NOT EXISTS system_tenant_clone_template (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    creator BIGINT NOT NULL,
    name VARCHAR(60) NOT NULL,
    scope_codes VARCHAR(2048) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_clone_template_owner_name (tenant_id, creator, name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台超级管理员个人租户克隆范围';
