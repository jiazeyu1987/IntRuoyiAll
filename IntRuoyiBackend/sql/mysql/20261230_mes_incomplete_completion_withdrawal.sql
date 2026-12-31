-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261220_mes_completion_pending_loss; type=schema; riskLevel=medium
-- 0 表示当前轮。撤销只登记对应的放行申请 ID，回执正文、来源、签名和原请求唯一键保持不变。
ALTER TABLE mes_pro_process_pool_active_order_completion_receipt
    ADD COLUMN withdrawn_application_id BIGINT NOT NULL DEFAULT 0 COMMENT '撤销该轮完工的放行申请ID，0为当前轮',
    DROP INDEX uk_mes_pp_completion_receipt_order,
    ADD UNIQUE KEY uk_mes_pp_completion_receipt_order (tenant_id, active_order_id, withdrawn_application_id, deleted);

ALTER TABLE mes_pro_process_pool_active_order_completion_backfill
    ADD COLUMN withdrawn_application_id BIGINT NOT NULL DEFAULT 0 COMMENT '撤销该轮回填的放行申请ID，0为当前轮',
    DROP INDEX uk_mes_pp_completion_backfill_order_type,
    ADD UNIQUE KEY uk_mes_pp_completion_backfill_order_type (tenant_id, active_order_id, withdrawn_application_id, backfill_type, deleted);
