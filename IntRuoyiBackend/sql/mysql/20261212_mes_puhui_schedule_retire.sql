-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=data; riskLevel=low
-- 璞慧排产已停止使用：停用菜单，撤销租户套餐和角色菜单中的入口授权，保留历史数据。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS retire_mes_puhui_schedule_menu;
DELIMITER $$
CREATE PROCEDURE retire_mes_puhui_schedule_menu()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    RESIGNAL;
  END;

  IF EXISTS (
    SELECT 1 FROM `system_tenant_package`
    WHERE `deleted` = b'0' AND NOT JSON_VALID(`menu_ids`)
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Invalid tenant package menu_ids JSON; refusing Puhui schedule retirement';
  END IF;

  IF EXISTS (
    SELECT 1 FROM `system_menu`
    WHERE `id` = 900104 AND `deleted` = b'0'
      AND (`path` <> '/mes/pro/puhui-schedule'
        OR `permission` <> 'mes:pro-puhui-schedule:query'
        OR `component_name` <> 'MesProPuhuiSchedule')
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'Menu 900104 no longer matches Puhui schedule; refusing retirement';
  END IF;

  START TRANSACTION;

  UPDATE `system_menu`
  SET `status` = 1, `updater` = 'retire-puhui-schedule', `update_time` = NOW()
  WHERE `id` = 900104 AND `deleted` = b'0';

  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_ids`;
  CREATE TEMPORARY TABLE `tmp_mes_puhui_retire_package_ids` AS
  SELECT DISTINCT `package`.`id` AS `package_id`
  FROM `system_tenant_package` AS `package`
  INNER JOIN JSON_TABLE(
      `package`.`menu_ids`, '$[*]' COLUMNS (`menu_id` BIGINT PATH '$')
  ) AS `existing_menu`
    ON `existing_menu`.`menu_id` = 900104
  WHERE `package`.`deleted` = b'0';

  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_menu_ids`;
  CREATE TEMPORARY TABLE `tmp_mes_puhui_retire_package_menu_ids` (
    `package_id` BIGINT NOT NULL,
    `menu_id` BIGINT NOT NULL,
    PRIMARY KEY (`package_id`, `menu_id`)
  );

  INSERT IGNORE INTO `tmp_mes_puhui_retire_package_menu_ids` (`package_id`, `menu_id`)
  SELECT `target`.`package_id`, `existing_menu`.`menu_id`
  FROM `tmp_mes_puhui_retire_package_ids` AS `target`
  INNER JOIN `system_tenant_package` AS `package` ON `package`.`id` = `target`.`package_id`
  INNER JOIN JSON_TABLE(
      `package`.`menu_ids`, '$[*]' COLUMNS (`menu_id` BIGINT PATH '$')
  ) AS `existing_menu`
  WHERE `existing_menu`.`menu_id` <> 900104;

  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_menu_json`;
  CREATE TEMPORARY TABLE `tmp_mes_puhui_retire_package_menu_json` AS
  SELECT `package_id`, JSON_ARRAYAGG(`menu_id`) AS `menu_ids`
  FROM `tmp_mes_puhui_retire_package_menu_ids`
  GROUP BY `package_id`;

  UPDATE `system_tenant_package` AS `package`
  INNER JOIN `tmp_mes_puhui_retire_package_ids` AS `target`
    ON `target`.`package_id` = `package`.`id`
  LEFT JOIN `tmp_mes_puhui_retire_package_menu_json` AS `filtered`
    ON `filtered`.`package_id` = `package`.`id`
  SET `package`.`menu_ids` = COALESCE(`filtered`.`menu_ids`, JSON_ARRAY()),
      `package`.`updater` = 'retire-puhui-schedule', `package`.`update_time` = NOW();

  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_menu_json`;
  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_menu_ids`;
  DROP TEMPORARY TABLE IF EXISTS `tmp_mes_puhui_retire_package_ids`;

  UPDATE `system_role_menu`
  SET `deleted` = b'1', `updater` = 'retire-puhui-schedule', `update_time` = NOW()
  WHERE `menu_id` = 900104 AND `deleted` = b'0';

  COMMIT;
END$$
DELIMITER ;
CALL retire_mes_puhui_schedule_menu();
DROP PROCEDURE IF EXISTS retire_mes_puhui_schedule_menu;
