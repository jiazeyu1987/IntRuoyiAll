-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260802_mes_qa_inspection_regulation,20260803_mes_pqc_item_equipment_standard_snapshot,20260809_mes_qa_inspection_item_display_fields,20260811_mes_qa_dcc_project_scope,20261105_mes_qc_matrix_sampling; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 只放宽草稿明细的空值约束，不回填、不改写历史数据；正式发布仍由 QA 服务完整校验。
-- 未选检验类型的草稿项目只保存一行 NULL 类型，保留项目编码及设备关联，不能用于生产。
ALTER TABLE `mes_qa_inspection_regulation_item`
    MODIFY COLUMN `inspection_type` varchar(32) NULL COMMENT '检验类型：FIRST/PATROL/FINAL，草稿可未选',
    MODIFY COLUMN `inspection_method` varchar(512) NULL COMMENT '检验方法',
    MODIFY COLUMN `standard_text` varchar(1024) NULL COMMENT '合格标准',
    MODIFY COLUMN `equipment_required` bit(1) NULL DEFAULT NULL COMMENT '设备需求：空值表示尚未明确',
    MODIFY COLUMN `result_type` varchar(32) NULL COMMENT '结果类型';
