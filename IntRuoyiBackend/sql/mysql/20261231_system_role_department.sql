-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260929_system_permission_command_receipt; type=schema; riskLevel=medium
CREATE TABLE IF NOT EXISTS system_role_department (
  tenant_id bigint NOT NULL,
  role_id bigint NOT NULL,
  dept_id bigint NOT NULL,
  PRIMARY KEY (tenant_id, role_id, dept_id),
  KEY idx_role_department_dept (tenant_id, dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限角色直接授权部门（含下级）';

CREATE TABLE IF NOT EXISTS system_role_department_exclusion (
  tenant_id bigint NOT NULL,
  role_id bigint NOT NULL,
  user_id bigint NOT NULL,
  PRIMARY KEY (tenant_id, role_id, user_id),
  KEY idx_role_exclusion_user (tenant_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仅排除本角色的部门继承，个人直授独立保留';
