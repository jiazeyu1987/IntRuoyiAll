-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260610_mes_schedule_order_p1; type=schema; riskLevel=low
-- 同步工单支持先入池、后维护承诺交期；与批量入池接口及测试库的可空语义保持一致。
-- 保留现有交期和索引，不用 ERP 需求日期或默认日期代填承诺交期。
-- 可重复执行；缺表或缺列时直接失败，避免将未完成的迁移记为成功。
ALTER TABLE `mes_pro_schedule_order`
    MODIFY COLUMN `promise_date` date NULL DEFAULT NULL COMMENT '承诺交期';
