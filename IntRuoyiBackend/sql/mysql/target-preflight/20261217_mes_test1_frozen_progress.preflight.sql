-- release-target-preflight: migrationId=20261217_mes_test1_frozen_progress; allowedEnvironments=test
-- The schema dependency creates the nullable event boundary if absent.
SELECT CASE
 WHEN EXISTS (SELECT 1 FROM information_schema.COLUMNS
              WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_process_pool_active_order_process_snapshot'
                AND COLUMN_NAME='output_v1_last_event_id'
                AND (COLUMN_TYPE <> 'bigint' OR IS_NULLABLE <> 'YES' OR GENERATION_EXPRESSION <> ''))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_test1_frozen_progress:INVALID_BOUNDARY'
 WHEN NOT (
  (SELECT COUNT(*) FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='mes_pro_active_order_dirty'
     AND COLUMN_NAME IN ('tenant_id','active_order_id','writer') AND COLUMN_TYPE='bigint' AND IS_NULLABLE='NO') = 3
  AND (SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)
       FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
         AND TABLE_NAME='mes_pro_active_order_dirty' AND INDEX_NAME='PRIMARY') <=> 'tenant_id,active_order_id'
  AND NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
                  AND TABLE_NAME='mes_pro_active_order_dirty' AND NON_UNIQUE=0 AND INDEX_NAME <> 'PRIMARY')
 )
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_test1_frozen_progress:UNSAFE_QUEUE'
 WHEN NOT EXISTS (SELECT 1 FROM system_tenant WHERE id=186 AND name='测试1' AND deleted=0 AND status=0)
      AND (EXISTS (SELECT 1 FROM system_tenant WHERE id=186 AND deleted=0)
           OR EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_process_snapshot WHERE tenant_id=186 AND deleted=0)
           OR EXISTS (SELECT 1 FROM mes_pro_active_order_summary WHERE tenant_id=186))
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_test1_frozen_progress:INVALID_TENANT_SCOPE'
 WHEN EXISTS (SELECT 1 FROM system_tenant WHERE id=186 AND name='测试1' AND deleted=0 AND status=0)
      AND ((SELECT COUNT(*) FROM (
    SELECT s.tenant_id, s.id, MAX(e.id) AS last_event_id
    FROM mes_pro_process_pool_active_order_process_snapshot s
    JOIN (
        SELECT 1009210185 AS snapshot_id, '327385' AS events, '1a4439ded7a361a5385eb80f92d89af8e4ec77517395dc804a94e8b3609a537d' AS digest
        UNION ALL SELECT 1009210326, '327606,327619', '18bb0c426f8ba5dd811dcc7b3b2545ef4b7917b8bf642cddafb6de659f69d193'
        UNION ALL SELECT 1009210376, '327660', 'e9f20cdfbb0d1ec415257e41c5ccf38d258df49fe9fc1bfde5c3d4017ce69ead'
        UNION ALL SELECT 1009210486, '327855', '4338db044616727b77648eb24d6d0067816d031c23de4260e74602d2c29b06f6'
        UNION ALL SELECT 1009210500, '327844', '4338db044616727b77648eb24d6d0067816d031c23de4260e74602d2c29b06f6'
        UNION ALL SELECT 1009210570, '327922', 'c1907ce6d6361b957a94aa7946f5907957156dffad47161ccdad96d3b49c236a'
        UNION ALL SELECT 1009210584, '327936', 'c1907ce6d6361b957a94aa7946f5907957156dffad47161ccdad96d3b49c236a'
        UNION ALL SELECT 1009210598, '327977,328042,328043,328044', 'd4a1ea370e77f197a8191161dd7c8fef4bdaa00635f3853da697232083b55dae'
        UNION ALL SELECT 1009210675, '328057', 'c1907ce6d6361b957a94aa7946f5907957156dffad47161ccdad96d3b49c236a'
        UNION ALL SELECT 1009210689, '328094', 'c1907ce6d6361b957a94aa7946f5907957156dffad47161ccdad96d3b49c236a'
    ) proof ON proof.snapshot_id = s.id AND proof.digest = s.production_config_snapshot_sha256
    JOIN system_tenant t ON t.id = s.tenant_id AND t.name = '测试1' AND t.deleted = 0
    JOIN mes_pro_process_pool_active_order a ON a.tenant_id = s.tenant_id AND a.id = s.active_order_id
        AND a.work_order_id = s.work_order_id AND a.route_version_id = s.route_version_id
        AND a.route_id = s.route_id AND a.deleted = 0 AND a.active_status = 'ACTIVE'
    JOIN mes_pro_process_pool_report_allocation l ON l.tenant_id = s.tenant_id AND l.active_order_id = s.active_order_id
        AND l.route_process_id = s.route_process_id AND l.process_id = s.process_id AND l.work_order_id = s.work_order_id
        AND l.lifecycle_status = 'CURRENT' AND l.deleted = 0
    JOIN mes_pro_process_pool_event e ON e.tenant_id = l.tenant_id AND e.id = l.event_id AND e.deleted = 0
    WHERE s.tenant_id = 186 AND s.deleted = 0 AND s.production_config_migration_source = 'ROUTE_VERSION'
        AND SHA2(s.production_config_snapshot_json, 256) = proof.digest
        AND JSON_CONTAINS_PATH(s.production_config_snapshot_json, 'one', '$.outputMaterialQuantityFactors') = 0
    GROUP BY s.tenant_id, s.id, proof.events
    HAVING GROUP_CONCAT(e.id ORDER BY e.id) = proof.events
        AND COUNT(DISTINCT e.raw_payload->>'$.materialDetails[0].materialId') = MAX(JSON_LENGTH(s.production_config_snapshot_json, '$.outputMaterialIds'))
        AND COUNT(*) = SUM(CASE WHEN e.event_type = 'PRODUCTION_SUBMIT' AND e.signature_id > 0
            AND e.work_order_id = s.work_order_id AND e.route_id = s.route_id AND e.process_id = s.process_id
            AND e.route_process_id = s.route_process_id AND e.raw_payload->>'$.activeOrderId' = CAST(s.active_order_id AS CHAR)
            AND l.allocated_quantity = e.report_output_quantity AND l.allocated_quantity > 0
            AND JSON_LENGTH(e.raw_payload, '$.materialDetails') = 1
            AND JSON_CONTAINS(s.production_config_snapshot_json, CAST(e.raw_payload->>'$.materialDetails[0].materialId' AS JSON), '$.outputMaterialIds') = 1
            AND CAST(e.raw_payload->>'$.materialDetails[0].outputQuantity' AS DECIMAL(30,6)) = l.allocated_quantity
            THEN 1 ELSE 0 END)
) verified) <> 10 OR (SELECT COUNT(*) FROM (
SELECT s.tenant_id, s.active_order_id, 0
FROM mes_pro_active_order_summary s
JOIN system_tenant t ON t.id = s.tenant_id AND t.name = '测试1' AND t.deleted = 0
WHERE s.tenant_id = 186 AND s.leader_visible = 1
    AND s.active_order_id IN (1009200644, 1009200682, 1009200683, 1009200686, 1009200690, 1009200692, 1009200693, 1009200700,
                              1009200704, 1009200707, 1009200708, 1009200713, 1009200714, 1009200715, 1009200716,
                              1009200718, 1009200721, 1009200722, 1009200723, 1009200733, 1009200734)
) requested) <> 21)
   THEN 'TARGET_PREFLIGHT_BLOCKED:20261217_mes_test1_frozen_progress:FROZEN_EVIDENCE_CHANGED'
 ELSE 'TARGET_PREFLIGHT_PASS:20261217_mes_test1_frozen_progress' END;
