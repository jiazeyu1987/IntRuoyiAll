-- release-migration: allowedEnvironments=test,backup,prod; type=schema; riskLevel=low
-- Company certificate source rows are kept separately from product registration certificates.
CREATE TABLE IF NOT EXISTS dcc_registration_workbook_company_document (
  id bigint NOT NULL AUTO_INCREMENT,
  tenant_id bigint NOT NULL,
  source_hash char(64) NOT NULL,
  source_filename varchar(255) NOT NULL,
  source_row int NOT NULL,
  values_json json NOT NULL,
  imported_by bigint NOT NULL,
  imported_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_source_row (tenant_id, source_hash, source_row)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公司证件Excel原始记录';
