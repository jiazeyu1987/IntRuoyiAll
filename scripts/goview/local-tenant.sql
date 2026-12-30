-- Local int_qms only. The target must be empty to add a mandatory tenant without assigning existing projects.
ALTER TABLE report_go_view_project
  ADD COLUMN tenant_id BIGINT NOT NULL COMMENT '租户编号',
  ADD INDEX idx_goview_tenant_creator (tenant_id, creator, deleted, id);
