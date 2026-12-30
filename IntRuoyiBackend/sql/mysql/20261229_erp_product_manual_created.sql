-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261229_erp_data_manual_create; type=schema; riskLevel=medium
-- 仅标记本次上线后的本地新建和本地导入。历史数据不能按 ERP 创建时间是否为空推断来源。
SET NAMES utf8mb4;

ALTER TABLE erp_product
    ADD COLUMN manual_created bit(1) NOT NULL DEFAULT b'0' COMMENT '本地手工新建或导入，ERP 同步不能覆盖';
