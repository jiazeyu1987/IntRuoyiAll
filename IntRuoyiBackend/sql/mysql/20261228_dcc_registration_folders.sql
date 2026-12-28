-- release-migration: allowedEnvironments=test,backup,prod; dependsOn=20261223_dcc_product_catalog_directory; type=schema; riskLevel=medium
-- 维护窗口停写目录。仅一次复制旧树和编码索引，之后两套目录各自维护。
-- 回退时切回旧应用，保留两张新表以免丢失注册部门的新改动。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS init_registration_folders_20261228;
DELIMITER $$
CREATE PROCEDURE init_registration_folders_20261228()
main: BEGIN
    DECLARE done BOOLEAN DEFAULT FALSE;
    DECLARE folder_id, tenant_key, suffix_no BIGINT;
    DECLARE original_name, new_name VARCHAR(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
    DECLARE duplicates CURSOR FOR
        SELECT id,tenant_id,name FROM (
            SELECT id,tenant_id,name,sort_order,ROW_NUMBER() OVER (
                PARTITION BY tenant_id,parent_id,depth,name,product_sequence ORDER BY sort_order,id
            ) AS occurrence_no
            FROM reg_folder_stage_1228
        ) ranked WHERE occurrence_no>1 ORDER BY tenant_id,sort_order,id;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done=TRUE;
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
               AND table_name='dcc_registration_folder') THEN
        IF NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE()
                       AND table_name='dcc_registration_folder_code') THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing registration folder codes';
        END IF;
        LEAVE main;
    END IF;
    DROP TABLE IF EXISTS reg_folder_stage_1228, reg_code_stage_1228;
    CREATE TABLE reg_folder_stage_1228 (
        id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
        tenant_id BIGINT NOT NULL,
        parent_id BIGINT NOT NULL DEFAULT 0,
        depth TINYINT NOT NULL COMMENT '2 类别Ⅰ，3 类别Ⅱ，4 产品',
        name VARCHAR(512) NOT NULL,
        product_sequence VARCHAR(64) DEFAULT NULL,
        sort_order BIGINT NOT NULL,
        creator VARCHAR(64) NOT NULL DEFAULT '',
        create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
        updater VARCHAR(64) NOT NULL DEFAULT '',
        update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
        KEY idx_registration_parent (tenant_id,parent_id,sort_order,id),
        CHECK (depth BETWEEN 2 AND 4)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
    CREATE TABLE reg_code_stage_1228 (
        id BIGINT NOT NULL PRIMARY KEY COMMENT '既有证件引用的编码明细 ID',
        tenant_id BIGINT NOT NULL,
        directory_node_id BIGINT NOT NULL,
        product_code VARCHAR(128),
        KEY idx_registration_code_node (tenant_id,directory_node_id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
    -- 保留每个类别及其下级的原 ID。先按原来源顺序，再按原类别顺序排列。
    INSERT INTO reg_folder_stage_1228(id,tenant_id,parent_id,depth,name,product_sequence,sort_order)
    SELECT n.id,n.tenant_id,IF(n.depth=2,0,n.parent_id),n.depth,TRIM(n.name),n.product_sequence,
           ROW_NUMBER() OVER (PARTITION BY n.tenant_id,n.depth ORDER BY p.sort_order,p.id,n.sort_order,n.id)
      FROM dcc_product_catalog_node n
      JOIN dcc_product_catalog_node p ON p.tenant_id=n.tenant_id AND p.id=n.parent_id
     WHERE n.depth>1;
    IF (SELECT COUNT(*) FROM reg_folder_stage_1228) <>
       (SELECT COUNT(*) FROM dcc_product_catalog_node WHERE depth>1) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing registration folder parent';
    END IF;
    -- 仅为存在缺失一级类别记录的租户补未分类。保留已有同名文件夹。
    INSERT INTO reg_folder_stage_1228(tenant_id,parent_id,depth,name,sort_order)
    SELECT DISTINCT n.tenant_id,0,2,'未分类',2147483647
      FROM dcc_product_catalog_node n
      JOIN dcc_product_catalog_node s ON s.tenant_id=n.tenant_id AND s.id=n.parent_id
     WHERE n.depth>2 AND s.depth=1 AND NOT EXISTS (
        SELECT 1 FROM dcc_product_catalog_node x
         WHERE x.tenant_id=n.tenant_id AND x.depth=2 AND TRIM(x.name)='未分类');
    UPDATE reg_folder_stage_1228 n
      JOIN dcc_product_catalog_node s ON s.tenant_id=n.tenant_id AND s.id=n.parent_id AND s.depth=1
      JOIN (SELECT tenant_id, MIN(id) AS id FROM reg_folder_stage_1228
             WHERE depth=2 AND name='未分类' GROUP BY tenant_id) f ON f.tenant_id=n.tenant_id
       SET n.parent_id=f.id WHERE n.depth>2;

    -- 同名目录各自保留，后出现的从 2 开始顺延，避开已占用的后缀。
    OPEN duplicates;
    rename_loop: LOOP
        FETCH duplicates INTO folder_id,tenant_key,original_name;
        IF done THEN LEAVE rename_loop; END IF;
        SET suffix_no=2;
        SET new_name=CONCAT(original_name,suffix_no);
        WHILE EXISTS (SELECT 1 FROM reg_folder_stage_1228 other
                        JOIN reg_folder_stage_1228 self ON self.id=folder_id
                       WHERE other.tenant_id=tenant_key AND other.parent_id=self.parent_id
                         AND other.depth=self.depth AND other.name=new_name) DO
            SET suffix_no=suffix_no+1;
            SET new_name=CONCAT(original_name,suffix_no);
        END WHILE;
        UPDATE reg_folder_stage_1228 SET name=new_name WHERE id=folder_id;
    END LOOP;
    CLOSE duplicates;
    IF EXISTS (SELECT 1 FROM reg_folder_stage_1228 n LEFT JOIN reg_folder_stage_1228 p
                ON n.tenant_id=p.tenant_id AND n.parent_id=p.id AND p.depth<n.depth
                WHERE n.depth>2 AND p.id IS NULL) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid registration folder path';
    END IF;
    INSERT INTO reg_code_stage_1228
    SELECT c.id,c.tenant_id,f.id,c.product_code FROM dcc_product_catalog c
      JOIN reg_folder_stage_1228 f ON f.id=c.directory_node_id AND f.tenant_id=c.tenant_id AND f.depth=4
     WHERE c.deleted=0;
    IF (SELECT COUNT(*) FROM reg_code_stage_1228) <> (SELECT COUNT(*) FROM dcc_product_catalog WHERE deleted=0) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Missing registration folder mapping';
    END IF;
    RENAME TABLE reg_folder_stage_1228 TO dcc_registration_folder,
                 reg_code_stage_1228 TO dcc_registration_folder_code;
END$$
DELIMITER ;
CALL init_registration_folders_20261228();
DROP PROCEDURE init_registration_folders_20261228;
