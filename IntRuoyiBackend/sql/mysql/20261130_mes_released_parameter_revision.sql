-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=; type=schema; riskLevel=medium; requiresTargetPreflight=true
CREATE TABLE IF NOT EXISTS mes_released_parameter_revision (
    tenant_id BIGINT NOT NULL,
    batch_id BIGINT NOT NULL,
    field_key CHAR(64) CHARACTER SET ascii NOT NULL,
    revision INT NOT NULL,
    field_identity JSON NOT NULL,
    release_id BIGINT NOT NULL,
    before_value TEXT,
    after_value VARCHAR(512) NOT NULL,
    reason VARCHAR(512) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_name VARCHAR(128) NOT NULL,
    signed_at DATETIME(3) NOT NULL,
    signature_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, batch_id, field_key, revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上市放行后的批记录参数更正';
