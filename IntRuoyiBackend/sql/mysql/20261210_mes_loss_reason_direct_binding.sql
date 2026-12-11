-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261115_mes_loss_reason_catalog; type=schema; riskLevel=medium
-- Append-only bindings approved for immediate production use; route and historical snapshots are unchanged.
CREATE TABLE IF NOT EXISTS mes_pro_loss_reason_direct_binding (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    route_id bigint NOT NULL,
    route_process_id bigint NOT NULL,
    process_id bigint NOT NULL,
    reason_id bigint NOT NULL,
    creator varchar(64) NOT NULL,
    create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loss_direct_binding (tenant_id, route_id, route_process_id, process_id, reason_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工序损耗原因即时关联';
