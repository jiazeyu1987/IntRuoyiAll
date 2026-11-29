-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261129_erp_kingdee_sync_checkpoint; type=schema; riskLevel=medium
CREATE TABLE IF NOT EXISTS erp_kingdee_product_snapshot (
 tenant_id bigint NOT NULL, run_id bigint NOT NULL, stage varchar(8) NOT NULL,
 ordinal_no int NOT NULL, payload longtext NOT NULL,
 PRIMARY KEY (tenant_id,run_id,stage,ordinal_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物料窗口补缺两阶段不可变快照，0号为批次边界';
