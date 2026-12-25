-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261216_mes_pqc_stage_item_identity; type=schema; riskLevel=medium
-- 仅手动登记的工序日期保存当天合计量。历史补录、整单末检及未拆分的初始任务保持 NULL。
ALTER TABLE mes_pqc_inspection_task
    ADD COLUMN daily_production_quantity BIGINT NULL COMMENT '检验员登记的本工序当天生产合计量' AFTER business_date;
