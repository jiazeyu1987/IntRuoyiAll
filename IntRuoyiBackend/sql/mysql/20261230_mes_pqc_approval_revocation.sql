-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261028_mes_market_withdrawal_correction_round,20261107_mes_market_correction_transaction_round; type=schema; riskLevel=medium
-- 已撤销的生产放行仍保存原批次和签名。唯一索引仅让新申请占用当前批次。
ALTER TABLE mes_pro_process_pool_active_order_release_application
    MODIFY COLUMN current_batch_execution_id BIGINT GENERATED ALWAYS AS
      (CASE WHEN application_status='NONCONFORMANCE_REWORK'
       OR (application_status IN ('MARKET_RELEASE_WITHDRAWN','MARKET_RELEASE_REJECTED','PQC_APPROVAL_REVOKED')
           AND pqc_decision='APPROVE')
       OR (application_status='PQC_RELEASE_REJECTED' AND pqc_decision IN ('NONCONFORMANCE_REWORK','REJECT'))
       THEN NULL ELSE batch_execution_id END) STORED;
