-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261014_mes_pqc_order_qa_stage_tasks; type=schema; riskLevel=medium
-- Keep editable patrol quantities separate from frozen sampling plans and formal submitted quantities.
DROP PROCEDURE IF EXISTS migrate_mes_pqc_task_draft_quantities;
DELIMITER $$
CREATE PROCEDURE migrate_mes_pqc_task_draft_quantities()
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = DATABASE()
       AND table_name = 'mes_pqc_inspection_task'
       AND column_name = 'draft_inspection_item_quantity_json'
  ) THEN
    ALTER TABLE mes_pqc_inspection_task
      ADD COLUMN draft_inspection_item_quantity_json JSON NULL
      COMMENT '巡检待提交逐项目数量草稿' AFTER inspection_item_plan_json;
  END IF;
END$$
DELIMITER ;
CALL migrate_mes_pqc_task_draft_quantities();
DROP PROCEDURE IF EXISTS migrate_mes_pqc_task_draft_quantities;
-- Recovery: remove this column only after all pending patrol drafts are no longer needed.
