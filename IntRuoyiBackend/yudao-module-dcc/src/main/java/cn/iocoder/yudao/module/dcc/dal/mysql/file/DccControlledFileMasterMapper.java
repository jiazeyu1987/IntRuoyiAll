package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface DccControlledFileMasterMapper extends BaseMapperX<DccControlledFileMasterDO> {

    @Select("""
            SELECT *
            FROM dcc_controlled_file_master
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = b'0'
            LIMIT 1 FOR UPDATE
            """)
    DccControlledFileMasterDO selectByIdAndTenantForUpdate(@Param("tenantId") Long tenantId,
                                                           @Param("id") Long id);

    @Select("""
            SELECT id FROM dcc_controlled_file_master
            WHERE tenant_id = #{tenantId} AND dcc_project_code_id = #{projectId}
              AND file_type_taxonomy_leaf_id = #{leafId} AND normalized_file_number = #{number}
              AND deleted = 1 AND import_variant = ''
            """)
    DccControlledFileMasterDO selectDeletedIdentity(@Param("tenantId") Long tenantId, @Param("projectId") Long projectId,
                                                    @Param("leafId") Long leafId, @Param("number") String number);

    @Select("""
            SELECT id FROM dcc_controlled_file_master
            WHERE tenant_id=#{tenant} AND dcc_project_code_id=#{project}
              AND file_type_taxonomy_leaf_id=#{leaf} AND normalized_file_number=#{number}
              AND import_variant=#{variant} AND deleted=1 FOR UPDATE
            """)
    Long lockDeletedImport(@Param("tenant") Long tenant, @Param("project") Long project,
                           @Param("leaf") Long leaf, @Param("number") String number, @Param("variant") String variant);

    @Select("""
            SELECT id, normalized_file_number FROM dcc_controlled_file_master
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 1 FOR UPDATE
            """)
    DccControlledFileMasterDO lockDeletedMaster(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Update("""
            UPDATE dcc_controlled_file_master SET deleted=0
            WHERE tenant_id=#{tenant} AND id=#{master} AND deleted=1
              AND current_active_controlled_file_id=#{previous} AND latest_controlled_file_id=#{previous}
            """)
    int reopenDeletedImport(@Param("tenant") Long tenant, @Param("master") Long master, @Param("previous") Long previous);

    // Keep the original file_number and version history. Only the unique lookup key is reusable.
    @Update("""
            UPDATE dcc_controlled_file_master SET normalized_file_number = NULL
            WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 1 AND normalized_file_number IS NOT NULL
            """)
    int releaseDeletedNumber(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Update("""
            UPDATE dcc_controlled_file_master
            SET current_active_controlled_file_id = NULL,
                status = CASE WHEN latest_controlled_file_id IS NOT NULL AND latest_controlled_file_id <> #{fileId}
                       THEN 'ACTIVE_CHAIN' ELSE 'OBSOLETE_CHAIN' END,
                update_time = CURRENT_TIMESTAMP
            WHERE id = #{id} AND tenant_id = #{tenantId}
              AND current_active_controlled_file_id = #{fileId} AND deleted = 0
            """)
    int clearCurrentActive(@Param("tenantId") Long tenantId, @Param("id") Long id, @Param("fileId") Long fileId);

    default DccControlledFileMasterDO selectByCategoryIdAndDirectoryIdAndFileName(
            Long categoryId, Long directoryId, String fileName) {
        var matches = selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccControlledFileMasterDO>()
                .eq(DccControlledFileMasterDO::getCategoryId, categoryId)
                .eq(DccControlledFileMasterDO::getDirectoryId, directoryId)
                .eq(DccControlledFileMasterDO::getFileName, fileName).last("LIMIT 2"));
        // Name-only operations must not pick an arbitrary chain when uploads share a basename.
        if (matches.size() > 1) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception(
                    cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NAME_EXISTS);
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    default List<DccControlledFileMasterDO> selectListByFileNumber(String fileNumber) {
        return selectList(DccControlledFileMasterDO::getFileNumber, fileNumber);
    }
    default List<DccControlledFileMasterDO> selectListByLogicalIdentity(Long projectCodeId, Long taxonomyLeafId,
                                                                          String normalizedFileNumber) {
        return selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccControlledFileMasterDO>()
                .eq(DccControlledFileMasterDO::getDccProjectCodeId, projectCodeId)
                .eq(DccControlledFileMasterDO::getFileTypeTaxonomyLeafId, taxonomyLeafId)
                .eq(DccControlledFileMasterDO::getNormalizedFileNumber, normalizedFileNumber));
    }

    @Select("""
            SELECT id,
                   category_id,
                   directory_id,
                   file_name,
                   file_number,
                   tenant_id,
                   dcc_project_code_id,
                   file_type_taxonomy_leaf_id,
                   normalized_file_number,
                   import_variant,
                   current_active_controlled_file_id,
                   latest_controlled_file_id,
                   status,
                   create_time,
                   update_time,
                   creator,
                   updater,
                   deleted
            FROM dcc_controlled_file_master
            WHERE tenant_id = #{tenantId}
              AND dcc_project_code_id = #{dccProjectCodeId}
              AND file_type_taxonomy_leaf_id = #{fileTypeTaxonomyLeafId}
              AND normalized_file_number = #{normalizedFileNumber}
              AND deleted = 0
            LIMIT 1
            """)
    DccControlledFileMasterDO selectByNewLogicalIdentity(@Param("tenantId") Long tenantId,
                                                         @Param("dccProjectCodeId") Long dccProjectCodeId,
                                                         @Param("fileTypeTaxonomyLeafId") Long fileTypeTaxonomyLeafId,
                                                         @Param("normalizedFileNumber") String normalizedFileNumber);

    @Select("""
            SELECT id,
                   category_id,
                   directory_id,
                   file_name,
                   file_number,
                   tenant_id,
                   dcc_project_code_id,
                   file_type_taxonomy_leaf_id,
                   normalized_file_number,
                   import_variant,
                   current_active_controlled_file_id,
                   latest_controlled_file_id,
                   status,
                   create_time,
                   update_time,
                   creator,
                   updater,
                   deleted
            FROM dcc_controlled_file_master
            WHERE id = #{id}
              AND deleted = 0
            FOR UPDATE
            """)
    DccControlledFileMasterDO selectByIdForUpdate(@Param("id") Long id);

    @Update("""
            UPDATE dcc_controlled_file_master
            SET category_id = #{categoryId},
                directory_id = #{directoryId},
                file_name = #{fileName},
                file_number = #{fileNumber},
                dcc_project_code_id = #{dccProjectCodeId},
                file_type_taxonomy_leaf_id = #{fileTypeTaxonomyLeafId},
                normalized_file_number = #{normalizedFileNumber},
                current_active_controlled_file_id = #{currentActiveControlledFileId},
                updater = #{updater},
                update_time = CURRENT_TIMESTAMP
            WHERE id = #{id}
              AND deleted = b'0'
            """)
    int updateMetadataIdentity(@Param("id") Long id,
                               @Param("categoryId") Long categoryId,
                               @Param("directoryId") Long directoryId,
                               @Param("fileName") String fileName,
                               @Param("fileNumber") String fileNumber,
                               @Param("dccProjectCodeId") Long dccProjectCodeId,
                               @Param("fileTypeTaxonomyLeafId") Long fileTypeTaxonomyLeafId,
                               @Param("normalizedFileNumber") String normalizedFileNumber,
                               @Param("currentActiveControlledFileId") Long currentActiveControlledFileId,
                               @Param("updater") String updater);

    @Select("""
            SELECT id,
                   category_id,
                   directory_id,
                   file_name,
                   file_number,
                   current_active_controlled_file_id,
                   latest_controlled_file_id,
                   status,
                   create_time,
                   update_time,
                   creator,
                   updater,
                   deleted
            FROM dcc_controlled_file_master
            WHERE category_id = #{categoryId}
              AND directory_id = #{directoryId}
              AND file_name = #{fileName}
              AND deleted = b'1'
            LIMIT 1
            """)
    DccControlledFileMasterDO selectDeletedByCategoryIdAndDirectoryIdAndFileName(
            @Param("categoryId") Long categoryId,
            @Param("directoryId") Long directoryId,
            @Param("fileName") String fileName);

    @Update("""
            UPDATE dcc_controlled_file_master
            SET deleted = b'0',
                directory_id = #{directoryId},
                file_number = #{fileNumber},
                current_active_controlled_file_id = NULL,
                status = #{status},
                update_time = NOW()
            WHERE id = #{id}
              AND category_id = #{categoryId}
              AND directory_id = #{directoryId}
              AND file_name = #{fileName}
              AND deleted = b'1'
            """)
    int restoreDeletedNasMaster(@Param("id") Long id,
                                @Param("categoryId") Long categoryId,
                                @Param("directoryId") Long directoryId,
                                @Param("fileName") String fileName,
                                @Param("fileNumber") String fileNumber,
                                @Param("status") String status);
}
