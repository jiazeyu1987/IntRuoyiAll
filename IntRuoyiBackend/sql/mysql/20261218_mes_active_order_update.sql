-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260904_mes_pqc_task_process_item_identity; type=schema; riskLevel=low
ALTER TABLE `mes_pqc_inspection_task`
    ADD COLUMN `plan_route_version_id` bigint NULL COMMENT '已确认检验对应的在制工艺版本，原始执行版本不变',
    ADD COLUMN `plan_regulation_version_id` bigint NULL COMMENT '已确认检验对应的在制规程版本',
    ADD COLUMN `plan_qa_process_id` bigint NULL COMMENT '已确认检验对应的在制检验工序',
    ADD COLUMN `superseded` bit(1) NOT NULL DEFAULT b'0' COMMENT '已被在制更新替代，仅保留历史证据';

ALTER TABLE `mes_pro_process_pool_active_order_process_snapshot`
    ADD COLUMN `published_route_process_id` bigint NULL COMMENT '更新后正式工艺节点；原route_process_id保持订单执行身份';
