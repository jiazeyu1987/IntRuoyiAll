-- release-target-preflight: migrationId=20261220_mes_tenant_copy_production_line; allowedEnvironments=test,backup,prod
-- 仅允许原全局唯一索引或已完整迁移的租户内唯一索引，拒绝不完整的中间状态。
SELECT CASE
    WHEN (SELECT COUNT(*) FROM information_schema.columns
          WHERE table_schema = DATABASE() AND table_name = 'mes_md_production_line'
            AND column_name IN ('tenant_id', 'code', 'name')) <> 3
        THEN 'TARGET_PREFLIGHT_BLOCKED:20261220_mes_tenant_copy_production_line:MISSING_COLUMNS'
    WHEN invalid_parts = 0 AND ((code_columns = 'code' AND name_columns = 'name')
                           OR (code_columns = 'tenant_id,code' AND name_columns = 'tenant_id,name'))
        THEN 'TARGET_PREFLIGHT_PASS:20261220_mes_tenant_copy_production_line'
    ELSE 'TARGET_PREFLIGHT_BLOCKED:20261220_mes_tenant_copy_production_line:UNEXPECTED_INDEXES'
END
FROM (
    SELECT GROUP_CONCAT(CASE WHEN index_name = 'uk_mes_md_production_line_code' THEN column_name END
                        ORDER BY seq_in_index) AS code_columns,
           GROUP_CONCAT(CASE WHEN index_name = 'uk_mes_md_production_line_name' THEN column_name END
                        ORDER BY seq_in_index) AS name_columns,
           SUM(non_unique <> 0 OR sub_part IS NOT NULL OR column_name IS NULL) AS invalid_parts
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'mes_md_production_line'
      AND index_name IN ('uk_mes_md_production_line_code', 'uk_mes_md_production_line_name')
) AS line_indexes;
