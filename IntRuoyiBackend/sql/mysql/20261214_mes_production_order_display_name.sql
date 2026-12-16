-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261026_edhr_root_menu_business_order; type=menu; riskLevel=low
-- Align the existing production order menu and its status dictionary name with the ERP business term.
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS migrate_mes_production_order_display_name;
DELIMITER $$
CREATE PROCEDURE migrate_mes_production_order_display_name()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;

  START TRANSACTION;
  IF NOT EXISTS (
    SELECT 1 FROM system_menu
    WHERE id=5530 AND parent_id=900220 AND type=2 AND status=0 AND deleted=b'0'
      AND path='/mes/pro/work-order' AND component='mes/pro/workorder/index'
      AND BINARY name IN (BINARY '生产工单', BINARY '生产订单')
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production order menu identity changed; refusing rename';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM system_dict_type
    WHERE id=2027 AND type='mes_pro_work_order_status' AND status=0 AND deleted=b'0'
      AND BINARY name IN (BINARY 'MES 生产工单状态', BINARY 'MES 生产订单状态')
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production order status dictionary identity changed; refusing rename';
  END IF;

  UPDATE system_menu
  SET name='生产订单', updater='production-order-label', update_time=NOW()
  WHERE id=5530 AND parent_id=900220 AND path='/mes/pro/work-order'
    AND component='mes/pro/workorder/index';
  UPDATE system_dict_type
  SET name='MES 生产订单状态', updater='production-order-label', update_time=NOW()
  WHERE id=2027 AND type='mes_pro_work_order_status';

  IF NOT EXISTS (
    SELECT 1 FROM system_menu WHERE id=5530 AND BINARY name=BINARY '生产订单'
  ) OR NOT EXISTS (
    SELECT 1 FROM system_dict_type WHERE id=2027 AND BINARY name=BINARY 'MES 生产订单状态'
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Production order display name postcondition failed';
  END IF;
  COMMIT;
END$$
DELIMITER ;
CALL migrate_mes_production_order_display_name();
DROP PROCEDURE migrate_mes_production_order_display_name;
