-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261216_mes_pqc_stage_item_identity; type=schema; riskLevel=high; requiresTargetPreflight=true
-- One row per current order. Each consumer has its own minimal payload and visibility rules.
CREATE TABLE mes_pro_active_order_summary (
    tenant_id BIGINT NOT NULL,
    active_order_id BIGINT NOT NULL,
    leader_user_id BIGINT NOT NULL,
    work_order_id BIGINT NOT NULL,
    sort_order BIGINT,
    joined_at DATETIME(6),
    leader_visible BOOLEAN NOT NULL,
    production_visible BOOLEAN NOT NULL,
    pqc_visible BOOLEAN NOT NULL,
    -- Keep decimal quantities exact; native MySQL JSON converts fractional literals to DOUBLE.
    leader_payload MEDIUMTEXT NOT NULL CHECK (JSON_VALID(leader_payload)),
    production_payload MEDIUMTEXT CHECK (JSON_VALID(production_payload)),
    pqc_payload MEDIUMTEXT CHECK (JSON_VALID(pqc_payload)),
    stage1_source_id BIGINT,
    revision BIGINT NOT NULL,
    refreshed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (tenant_id, active_order_id),
    KEY ix_leader (tenant_id, leader_user_id, leader_visible, sort_order, joined_at, active_order_id),
    KEY ix_packaging (tenant_id, leader_visible, sort_order, joined_at, active_order_id),
    KEY ix_production (tenant_id, leader_user_id, production_visible, sort_order, joined_at, active_order_id),
    KEY ix_pqc (tenant_id, pqc_visible, joined_at DESC, active_order_id),
    KEY ix_stage1 (tenant_id, stage1_source_id)
) ENGINE=InnoDB COMMENT='活跃订单列表汇总（非业务凭证）';

-- Transaction-local write set, not a second copy of the list. The unique key coalesces
-- multi-row writes. Only the transaction which holds the key may acknowledge it.
CREATE TABLE mes_pro_active_order_dirty (
    tenant_id BIGINT NOT NULL,
    active_order_id BIGINT NOT NULL,
    writer BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, active_order_id),
    KEY ix_writer (writer, tenant_id, active_order_id)
) ENGINE=InnoDB COMMENT='活跃订单待同步主键';

CREATE TRIGGER trg_aos_order_ai AFTER INSERT ON mes_pro_process_pool_active_order FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_order_au AFTER UPDATE ON mes_pro_process_pool_active_order FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_order_ad AFTER DELETE ON mes_pro_process_pool_active_order FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_snap_ai AFTER INSERT ON mes_pro_process_pool_active_order_process_snapshot FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_snap_au AFTER UPDATE ON mes_pro_process_pool_active_order_process_snapshot FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), NEW.tenant_id, NEW.active_order_id WHERE NEW.active_order_id IS NOT NULL
UNION SELECT CONNECTION_ID(), OLD.tenant_id, OLD.active_order_id WHERE OLD.active_order_id IS NOT NULL
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_snap_ad AFTER DELETE ON mes_pro_process_pool_active_order_process_snapshot FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_allocation_ai AFTER INSERT ON mes_pro_process_pool_report_allocation FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_allocation_au AFTER UPDATE ON mes_pro_process_pool_report_allocation FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), NEW.tenant_id, NEW.active_order_id WHERE NEW.active_order_id IS NOT NULL
UNION SELECT CONNECTION_ID(), OLD.tenant_id, OLD.active_order_id WHERE OLD.active_order_id IS NOT NULL
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_allocation_ad AFTER DELETE ON mes_pro_process_pool_report_allocation FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_pqc_ai AFTER INSERT ON mes_pqc_inspection_task FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_pqc_au AFTER UPDATE ON mes_pqc_inspection_task FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), NEW.tenant_id, NEW.active_order_id WHERE NEW.active_order_id IS NOT NULL
UNION SELECT CONNECTION_ID(), OLD.tenant_id, OLD.active_order_id WHERE OLD.active_order_id IS NOT NULL
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_pqc_ad AFTER DELETE ON mes_pqc_inspection_task FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_release_ai AFTER INSERT ON mes_pro_process_pool_active_order_release_application FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (NEW.tenant_id, NEW.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_release_au AFTER UPDATE ON mes_pro_process_pool_active_order_release_application FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), NEW.tenant_id, NEW.active_order_id WHERE NEW.active_order_id IS NOT NULL
UNION SELECT CONNECTION_ID(), OLD.tenant_id, OLD.active_order_id WHERE OLD.active_order_id IS NOT NULL
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_release_ad AFTER DELETE ON mes_pro_process_pool_active_order_release_application FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_work_au AFTER UPDATE ON mes_pro_work_order FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_work_ad AFTER DELETE ON mes_pro_work_order FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_completed_ai AFTER INSERT ON mes_pro_process_pool_order_process_completion FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_completed_au AFTER UPDATE ON mes_pro_process_pool_order_process_completion FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_completed_ad AFTER DELETE ON mes_pro_process_pool_order_process_completion FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = OLD.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_abnormal_ai AFTER INSERT ON mes_pro_process_pool_work_order_abnormal FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_abnormal_au AFTER UPDATE ON mes_pro_process_pool_work_order_abnormal FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = NEW.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_abnormal_ad AFTER DELETE ON mes_pro_process_pool_work_order_abnormal FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.work_order_id = OLD.work_order_id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_ncr_ai AFTER INSERT ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.id = NEW.active_order_id OR a.rework_review_id = NEW.id)
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_ncr_au AFTER UPDATE ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.id = NEW.active_order_id OR a.rework_review_id = NEW.id)
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_ncr_ad AFTER DELETE ON mes_pro_edhr_nonconformance_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.id = OLD.active_order_id OR a.rework_review_id = OLD.id)
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_route_au AFTER UPDATE ON mes_pro_route FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.route_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_route_ad AFTER DELETE ON mes_pro_route FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.route_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_route_ver_au AFTER UPDATE ON mes_pro_route_version FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.route_version_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_route_ver_ad AFTER DELETE ON mes_pro_route_version FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.route_version_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_project_au AFTER UPDATE ON dcc_project_code FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.dcc_project_code_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_project_ad AFTER DELETE ON dcc_project_code FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.dcc_project_code_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_regulation_au AFTER UPDATE ON mes_qa_inspection_regulation FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.qa_regulation_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_regulation_ad AFTER DELETE ON mes_qa_inspection_regulation FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND a.qa_regulation_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_version_ai AFTER INSERT ON mes_qa_inspection_regulation_version FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_version_au AFTER UPDATE ON mes_qa_inspection_regulation_version FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_version_ad AFTER DELETE ON mes_qa_inspection_regulation_version FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = OLD.id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(OLD.id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_process_ai AFTER INSERT ON mes_qa_inspection_regulation_process FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_process_au AFTER UPDATE ON mes_qa_inspection_regulation_process FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_process_ad AFTER DELETE ON mes_qa_inspection_regulation_process FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = OLD.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(OLD.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_item_ai AFTER INSERT ON mes_qa_inspection_regulation_item FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_item_au AFTER UPDATE ON mes_qa_inspection_regulation_item FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = NEW.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(NEW.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_qa_item_ad AFTER DELETE ON mes_qa_inspection_regulation_item FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (a.qa_regulation_version_id = OLD.regulation_version_id OR
       JSON_CONTAINS(a.pqc_qa_source_version_ids_json, CAST(OLD.regulation_version_id AS JSON)))
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_item_au AFTER UPDATE ON mes_md_item FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_work_order w ON w.tenant_id = a.tenant_id AND w.id = a.work_order_id
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND w.product_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_item_ad AFTER DELETE ON mes_md_item FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_work_order w ON w.tenant_id = a.tenant_id AND w.id = a.work_order_id
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND w.product_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_event_au AFTER UPDATE ON mes_pro_process_pool_event FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_process_pool_report_allocation r ON r.tenant_id = a.tenant_id AND r.active_order_id = a.id
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND r.event_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_event_ad AFTER DELETE ON mes_pro_process_pool_event FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_process_pool_report_allocation r ON r.tenant_id = a.tenant_id AND r.active_order_id = a.id
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND r.event_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_review_au AFTER UPDATE ON mes_pro_process_pool_submission_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_process_pool_report_allocation r ON r.tenant_id = a.tenant_id AND r.active_order_id = a.id
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND r.review_id = NEW.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_review_ad AFTER DELETE ON mes_pro_process_pool_submission_review FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_process_pool_report_allocation r ON r.tenant_id = a.tenant_id AND r.active_order_id = a.id
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND r.review_id = OLD.id
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_reviewer_au AFTER UPDATE ON system_users FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_edhr_nonconformance_review n ON n.tenant_id = a.tenant_id AND n.active_order_id = a.id
WHERE a.tenant_id = NEW.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND (NOT (NEW.nickname <=> OLD.nickname) OR NEW.deleted <> OLD.deleted) AND n.qa_reviewer_user_id = NEW.id AND n.review_status = 'pending_review' AND n.deleted = 0
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

CREATE TRIGGER trg_aos_reviewer_ad AFTER DELETE ON system_users FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (writer, tenant_id, active_order_id)
SELECT CONNECTION_ID(), a.tenant_id, a.id FROM mes_pro_process_pool_active_order a
JOIN mes_pro_edhr_nonconformance_review n ON n.tenant_id = a.tenant_id AND n.active_order_id = a.id
WHERE a.tenant_id = OLD.tenant_id AND a.active_status = 'ACTIVE' AND a.deleted = 0
  AND n.qa_reviewer_user_id = OLD.id AND n.review_status = 'pending_review' AND n.deleted = 0
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

-- Deleting a projection outside the writer must not silently hide a current order.
-- Normal replacements acknowledge this same key at the end of their transaction.
CREATE TRIGGER trg_aos_summary_ad AFTER DELETE ON mes_pro_active_order_summary FOR EACH ROW
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
VALUES (OLD.tenant_id, OLD.active_order_id, CONNECTION_ID())
ON DUPLICATE KEY UPDATE writer = CONNECTION_ID();

-- Application startup materializes the historical rows in bounded transactions.
INSERT INTO mes_pro_active_order_dirty (tenant_id, active_order_id, writer)
SELECT tenant_id, id, 0 FROM mes_pro_process_pool_active_order
WHERE deleted = 0 AND active_status = 'ACTIVE'
ON DUPLICATE KEY UPDATE writer = 0;
