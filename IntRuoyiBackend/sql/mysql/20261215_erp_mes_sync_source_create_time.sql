-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=low
ALTER TABLE `erp_product`
    ADD COLUMN `source_create_time` datetime DEFAULT NULL COMMENT 'ERP 来源创建时间';

ALTER TABLE `mes_kingdee_production_material_list`
    ADD COLUMN `source_create_time` datetime DEFAULT NULL COMMENT 'ERP来源创建时间';
