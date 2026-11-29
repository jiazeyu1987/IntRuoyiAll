-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260610_mes_schedule_order_p1.sql,20260624_mes_schedule_order_freeze_audit.sql; type=schema; riskLevel=medium
-- 合法来源工单编码可达64字符；排产编码在其后保留日期和流水号，不能沿用64字符上限。
-- 两表原定义的列字符集/排序规则与各自表默认一致，MODIFY继续继承表默认；不改编码、关联或历史数据。
-- 操作日志必须同步扩容，否则实际排产保存时仍会因编码快照超长回滚。
ALTER TABLE `mes_pro_schedule_order`
    MODIFY COLUMN `code` varchar(128) NOT NULL COMMENT '排产工单编码';

ALTER TABLE `mes_pro_schedule_order_operation_log`
    MODIFY COLUMN `schedule_order_code` varchar(128) NULL COMMENT '排产工单编码快照';
