-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260908_mes_route_production_process_config_snapshot; type=schema; riskLevel=low
-- 仅经核实的旧版单位计量工序有此标记。空值仍执行现行系数合同，不能按“系数缺失”猜测历史版本。
-- 保留快照原文、摘要和迁移来源。旧程序忽略此列，已标记的历史工序不可丢弃边界。
SET @output_v1_ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'mes_pro_process_pool_active_order_process_snapshot'
              AND column_name = 'output_v1_last_event_id' AND data_type = 'bigint' AND is_nullable = 'YES'),
    'DO 0',
    'ALTER TABLE mes_pro_process_pool_active_order_process_snapshot ADD COLUMN output_v1_last_event_id BIGINT NULL COMMENT ''旧版单位计量、分笔报工的末次核验事件ID'''
);
PREPARE output_v1_schema FROM @output_v1_ddl;
EXECUTE output_v1_schema;
DEALLOCATE PREPARE output_v1_schema;
