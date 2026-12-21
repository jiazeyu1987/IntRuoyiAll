-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261221_mes_completed_order_picker_summary; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 原有评审触发器只刷新直接绑定的订单和返工轮次。报工、检验提交还会检查整张工单的冻结状态。
CREATE TRIGGER trg_aos_ncr_work_ai AFTER INSERT ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
  AND NEW.deleted = 0 AND (NEW.review_status = 'pending_review' OR NEW.disposition = 'void')
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_ncr_work_au AFTER UPDATE ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.work_order_id = OLD.work_order_id OR a.id = OLD.active_order_id)
  AND OLD.deleted = 0 AND (OLD.review_status = 'pending_review' OR OLD.disposition = 'void')
UNION
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
  AND NEW.deleted = 0 AND (NEW.review_status = 'pending_review' OR NEW.disposition = 'void')
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_ncr_work_ad AFTER DELETE ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = OLD.work_order_id
  AND OLD.deleted = 0 AND (OLD.review_status = 'pending_review' OR OLD.disposition = 'void')
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

-- 由新版汇总器统一判断已有可选记录，保留组长列表及业务凭证。
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT s.tenant_id, s.active_order_id, 0 FROM mes_pro_active_order_summary s
WHERE s.production_visible = 1 OR s.pqc_visible = 1
ON DUPLICATE KEY UPDATE writer = 0;
