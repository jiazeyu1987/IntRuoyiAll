-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261130_mes_released_parameter_revision; type=schema; riskLevel=medium; requiresTargetPreflight=true
CREATE TABLE IF NOT EXISTS mes_released_record_revision (
    tenant_id BIGINT NOT NULL,
    batch_id BIGINT NOT NULL,
    field_key CHAR(64) CHARACTER SET ascii NOT NULL,
    revision INT NOT NULL,
    field_identity JSON NOT NULL,
    release_id BIGINT NOT NULL,
    before_value MEDIUMTEXT NOT NULL,
    after_value MEDIUMTEXT NOT NULL,
    reason VARCHAR(512) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_name VARCHAR(128) NOT NULL,
    signed_at DATETIME(3) NOT NULL,
    signature_id BIGINT NOT NULL,
    review_required BIT NOT NULL,
    review_reason VARCHAR(512),
    PRIMARY KEY (tenant_id,batch_id,field_key,revision)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上市放行批记录人工内容更正历史';
