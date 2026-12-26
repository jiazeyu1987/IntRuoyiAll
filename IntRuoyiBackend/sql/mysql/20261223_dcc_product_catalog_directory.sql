-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261011_dcc_product_catalog_source_sequence; type=schema; riskLevel=high; requiresTargetPreflight=true; applyOrder=1
-- 仅为现有产品目录补充节点身份。data_source + original_row_no 是原始导入行键，不随展示名和路径变化。
-- 在暂停产品目录写入的维护窗口执行。只初始化尚未绑定的明细，不重建已移动或改名的节点。
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS dcc_product_catalog_node (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '0 表示全部产品',
    depth TINYINT NOT NULL COMMENT '1 来源，2 类别Ⅰ，3 类别Ⅱ，4 产品',
    name VARCHAR(512) NOT NULL,
    product_sequence VARCHAR(64) DEFAULT NULL,
    source_key VARCHAR(64) DEFAULT NULL COMMENT '原始导入来源键，仅原表来源使用',
    sort_order BIGINT NOT NULL,
    creator VARCHAR(64) NOT NULL DEFAULT '',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater VARCHAR(64) NOT NULL DEFAULT '',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_catalog_node_source (tenant_id,source_key),
    KEY idx_catalog_node_parent (tenant_id,parent_id,sort_order,id),
    CONSTRAINT chk_catalog_node_depth CHECK (depth BETWEEN 1 AND 4)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='DCC 产品目录层级与顺序';

DROP PROCEDURE IF EXISTS init_dcc_catalog_nodes_20261223;
DELIMITER $$
CREATE PROCEDURE init_dcc_catalog_nodes_20261223()
BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
                   AND table_name='dcc_product_catalog' AND column_name='directory_node_id') THEN
        ALTER TABLE dcc_product_catalog ADD directory_node_id BIGINT NULL COMMENT '所属产品节点',
            ADD INDEX idx_catalog_directory_node (tenant_id,directory_node_id,deleted);
    END IF;
    START TRANSACTION;
    INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,source_key,sort_order)
    SELECT t.tenant_id,0,1,s.title,s.source_key,s.ord
      FROM (SELECT id AS tenant_id FROM system_tenant WHERE deleted=0
            UNION SELECT tenant_id FROM dcc_product_catalog WHERE deleted=0) t
      CROSS JOIN (SELECT '瑛泰产品' AS source_key, '瑛泰产品（含璞慧、七木）' AS title, 1 AS ord
                  UNION ALL SELECT '子公司产品','子公司产品',2) s
      LEFT JOIN dcc_product_catalog_node n ON n.tenant_id=t.tenant_id AND n.source_key=s.source_key
     WHERE n.id IS NULL;
    INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,source_key,sort_order)
    SELECT p.tenant_id,0,1,p.data_source,p.data_source,MIN(p.id)+2
      FROM dcc_product_catalog p
      LEFT JOIN dcc_product_catalog_node n ON n.tenant_id=p.tenant_id AND n.source_key=p.data_source
     WHERE p.deleted=0 AND n.id IS NULL GROUP BY p.tenant_id,p.data_source;

    DROP TEMPORARY TABLE IF EXISTS dcc_catalog_paths_20261223;
    CREATE TEMPORARY TABLE dcc_catalog_paths_20261223 AS
    SELECT p.id,p.tenant_id,p.original_row_no,n.id AS parent_id,
           NULLIF(TRIM(p.category_level1),'') AS cat1,NULLIF(TRIM(p.category_level2),'') AS cat2,
           NULLIF(TRIM(p.product_sequence),'') AS seq,TRIM(p.product) AS product
      FROM dcc_product_catalog p
      JOIN dcc_product_catalog_node n ON n.tenant_id=p.tenant_id AND n.source_key=p.data_source
     WHERE p.deleted=0 AND p.directory_node_id IS NULL;
    -- 没有类别的历史产品保留空值，直接挂在实际存在的最近上级下。
    INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,sort_order)
    SELECT d.tenant_id,d.parent_id,2,d.cat1,MIN(d.original_row_no)
      FROM dcc_catalog_paths_20261223 d
      LEFT JOIN dcc_product_catalog_node n ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id
          AND n.depth=2 AND n.name=d.cat1
     WHERE d.cat1 IS NOT NULL AND n.id IS NULL GROUP BY d.tenant_id,d.parent_id,d.cat1;
    UPDATE dcc_catalog_paths_20261223 d JOIN dcc_product_catalog_node n
      ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id AND n.depth=2 AND n.name=d.cat1
       SET d.parent_id=n.id;
    INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,sort_order)
    SELECT d.tenant_id,d.parent_id,3,d.cat2,MIN(d.original_row_no)
      FROM dcc_catalog_paths_20261223 d
      LEFT JOIN dcc_product_catalog_node n ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id
          AND n.depth=3 AND n.name=d.cat2
     WHERE d.cat2 IS NOT NULL AND n.id IS NULL GROUP BY d.tenant_id,d.parent_id,d.cat2;
    UPDATE dcc_catalog_paths_20261223 d JOIN dcc_product_catalog_node n
      ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id AND n.depth=3 AND n.name=d.cat2
       SET d.parent_id=n.id;
    INSERT INTO dcc_product_catalog_node(tenant_id,parent_id,depth,name,product_sequence,sort_order)
    SELECT d.tenant_id,d.parent_id,4,d.product,d.seq,MIN(d.original_row_no)
      FROM dcc_catalog_paths_20261223 d
      LEFT JOIN dcc_product_catalog_node n ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id
          AND n.depth=4 AND n.name=d.product AND n.product_sequence <=> d.seq
     WHERE n.id IS NULL GROUP BY d.tenant_id,d.parent_id,d.product,d.seq;
    UPDATE dcc_product_catalog p JOIN dcc_catalog_paths_20261223 d ON d.id=p.id AND d.tenant_id=p.tenant_id
      JOIN dcc_product_catalog_node n ON n.tenant_id=d.tenant_id AND n.parent_id=d.parent_id
          AND n.depth=4 AND n.name=d.product AND n.product_sequence <=> d.seq
       SET p.directory_node_id=n.id,p.update_time=p.update_time;
    IF EXISTS (SELECT 1 FROM dcc_product_catalog p LEFT JOIN dcc_product_catalog_node n
        ON n.tenant_id=p.tenant_id AND n.id=p.directory_node_id AND n.depth=4 WHERE p.deleted=0 AND n.id IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='DCC_CATALOG_NODE_BINDING_INCOMPLETE';
    END IF;
    DROP TEMPORARY TABLE dcc_catalog_paths_20261223;
    COMMIT;
END$$
DELIMITER ;
CALL init_dcc_catalog_nodes_20261223();
DROP PROCEDURE init_dcc_catalog_nodes_20261223;
