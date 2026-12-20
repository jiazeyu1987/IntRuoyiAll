-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20260908_mes_route_production_process_config_snapshot; type=schema; riskLevel=medium; requiresTargetPreflight=true
-- 产线编码、名称在同一租户内仍唯一。仅接受已知旧结构或已迁移的完整结构，其他情况直接报错。
SET @line_code_columns = (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index)
    FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='mes_md_production_line'
    AND index_name='uk_mes_md_production_line_code' AND non_unique=0 AND sub_part IS NULL);
SET @line_name_columns = (SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index)
    FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='mes_md_production_line'
    AND index_name='uk_mes_md_production_line_name' AND non_unique=0 AND sub_part IS NULL);
SET @tenant_line_ddl = CASE
    WHEN @line_code_columns='tenant_id,code' AND @line_name_columns='tenant_id,name' THEN 'DO 0'
    WHEN @line_code_columns='code' AND @line_name_columns='name' THEN
        'ALTER TABLE mes_md_production_line DROP INDEX uk_mes_md_production_line_code, DROP INDEX uk_mes_md_production_line_name,
        ADD UNIQUE INDEX uk_mes_md_production_line_code(tenant_id,code), ADD UNIQUE INDEX uk_mes_md_production_line_name(tenant_id,name)'
    ELSE NULL END;
PREPARE tenant_line_change FROM @tenant_line_ddl;
EXECUTE tenant_line_change;
DEALLOCATE PREPARE tenant_line_change;
