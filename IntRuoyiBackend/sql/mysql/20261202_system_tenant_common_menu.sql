-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261201_permission_assignment_operate_log; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- Empty by design. An administrator must explicitly select permissions in each tenant.
CREATE TABLE system_tenant_common_menu (
  tenant_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  PRIMARY KEY (tenant_id, menu_id)
) ENGINE=InnoDB;
