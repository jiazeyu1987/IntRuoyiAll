package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileNameClaimDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Mapper
public interface DccControlledFileNameClaimMapper extends BaseMapperX<DccControlledFileNameClaimDO> {
    @Update("""
            UPDATE dcc_controlled_file_name_claim
            SET normalized_file_number = #{newNumber}, updater = #{updater}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenant} AND master_id = #{master}
              AND dcc_project_code_id = #{project} AND file_type_taxonomy_leaf_id = #{leaf}
              AND number_key = #{oldNumberKey} AND source_original_file_name IS NOT NULL
              AND obsolete_time IS NULL AND deleted = 0
            """)
    int updateActiveNumber(@Param("tenant") Long tenant, @Param("master") Long master,
                           @Param("project") Long project, @Param("leaf") Long leaf,
                           @Param("oldNumberKey") byte[] oldNumberKey, @Param("newNumber") String newNumber,
                           @Param("updater") String updater);

    @Update("""
            UPDATE dcc_controlled_file_name_claim SET file_type_taxonomy_leaf_id=#{targetLeaf},update_time=CURRENT_TIMESTAMP
            WHERE tenant_id=#{tenant} AND id=#{id} AND master_id=#{master} AND dcc_project_code_id=#{project}
              AND file_type_taxonomy_leaf_id=#{sourceLeaf} AND normalized_file_number=#{number}
              AND source_original_file_name IS NOT NULL AND obsolete_time IS NULL AND deleted=0
            """)
    int rebindNewWorkingType(@Param("tenant") Long tenant,@Param("id") Long id,@Param("master") Long master,
            @Param("project") Long project,@Param("sourceLeaf") Long sourceLeaf,@Param("targetLeaf") Long targetLeaf,@Param("number") String number);

    @Select("""
            SELECT *
            FROM dcc_controlled_file_name_claim
            WHERE tenant_id = #{tenantId}
              AND source_name_key = #{sourceNameKey} AND import_master_id=0
              AND deleted = 0
            LIMIT 1
            """)
    DccControlledFileNameClaimDO selectActiveBySourceNameKey(@Param("tenantId") Long tenantId,
                                                    @Param("sourceNameKey") byte[] sourceNameKey);

    default DccControlledFileNameClaimDO selectActiveByName(Long tenantId, String sourceName) {
        return selectActiveBySourceNameKey(tenantId, sourceName.getBytes(StandardCharsets.UTF_8));
    }

    // Ordinary NEW applications still require a free basename, even when several imports share it.
    @Select("""
            SELECT id FROM dcc_controlled_file_name_claim
            WHERE tenant_id=#{tenant} AND source_name_key=#{nameKey} AND deleted=0 AND import_master_id<>0
            LIMIT 1 FOR UPDATE
            """)
    java.util.List<Long> lockImportedName(@Param("tenant") Long tenant, @Param("nameKey") byte[] nameKey);

    @Select(DccLegacySourceNameSql.COUNT_UNRESOLVED)
    long countUnresolvedNames(@Param("tenantId") Long tenantId);

    @Select("SELECT * FROM dcc_controlled_file_name_claim WHERE tenant_id=#{tenantId} AND dcc_project_code_id=#{projectId} AND file_type_taxonomy_leaf_id=#{leafId} AND number_key=#{numberKey} AND import_master_id=0 AND deleted=0")
    DccControlledFileNameClaimDO selectActiveByNumber(@Param("tenantId") Long tenantId, @Param("projectId") Long projectId,
            @Param("leafId") Long leafId, @Param("numberKey") byte[] numberKey);

    @Select("""
            SELECT * FROM dcc_controlled_file_name_claim
            WHERE tenant_id=#{tenant} AND master_id=#{master} AND import_master_id=#{master} AND archived_version_id=0
              AND deleted=0 FOR UPDATE
            """)
    DccControlledFileNameClaimDO lockImportClaim(@Param("tenant") Long tenant, @Param("master") Long master);

    @Update("""
            UPDATE dcc_controlled_file_name_claim SET archived_version_id=#{version}
            WHERE tenant_id=#{tenant} AND master_id=#{master} AND import_master_id=#{master}
              AND archived_version_id=0 AND obsolete_time IS NOT NULL AND deleted=0
            """)
    int archiveImportClaim(@Param("tenant") Long tenant, @Param("master") Long master, @Param("version") Long version);

    @Update("""
            UPDATE dcc_controlled_file_name_claim SET deleted=1, updater='', update_time=CURRENT_TIMESTAMP
            WHERE tenant_id=#{tenant} AND master_id=#{master} AND import_master_id=#{master}
              AND id=#{id} AND archived_version_id=0 AND obsolete_time IS NULL AND retain_until IS NULL
              AND deleted=0 AND source_original_file_name IS NOT NULL
            """)
    int releaseCurrentImport(@Param("tenant") Long tenant, @Param("master") Long master, @Param("id") Long id);

    @Select("""
            SELECT COUNT(*) FROM dcc_controlled_file_name_claim
            WHERE tenant_id=#{tenant} AND master_id=#{master} AND import_master_id=#{master}
              AND archived_version_id<>0 AND deleted=0 AND obsolete_time IS NOT NULL AND retain_until IS NOT NULL
              AND number_key=#{number}
            """)
    long countArchivedImportNumber(@Param("tenant") Long tenant, @Param("master") Long master,
                                   @Param("number") byte[] number);

    // Retained identifiers remain occupied until explicit release; project/type changes cannot bypass them.
    @Select("SELECT id FROM dcc_controlled_file_name_claim WHERE tenant_id=#{tenantId} AND number_key=#{numberKey} AND master_id<>#{masterId} AND obsolete_time IS NOT NULL AND deleted=0 ORDER BY id FOR UPDATE")
    java.util.List<Long> lockRetainedNumberOwners(@Param("tenantId") Long tenantId,@Param("numberKey") byte[] numberKey,@Param("masterId") Long masterId);
    @Select("SELECT COUNT(*) FROM dcc_controlled_file_name_claim WHERE tenant_id=#{tenantId} AND number_key=#{numberKey} AND obsolete_time IS NOT NULL AND deleted=0")
    long countRetainedNumberOwners(@Param("tenantId") Long tenantId,@Param("numberKey") byte[] numberKey);

    @Update("""
            UPDATE dcc_controlled_file_name_claim
            SET obsolete_time=CASE WHEN obsolete_time IS NULL OR obsolete_time<#{obsoleteTime} THEN #{obsoleteTime} ELSE obsolete_time END,
                retain_until=CASE WHEN retain_until IS NULL OR retain_until<#{retainUntil} THEN #{retainUntil} ELSE retain_until END
            WHERE tenant_id=#{tenantId} AND master_id=#{masterId} AND deleted=0 AND source_original_file_name IS NOT NULL
            """)
    int retainByMasterId(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId,
            @Param("obsoleteTime") LocalDateTime obsoleteTime, @Param("retainUntil") LocalDateTime retainUntil);

    @Select("SELECT COUNT(*) FROM dcc_controlled_file_name_claim WHERE tenant_id=#{tenantId} AND master_id=#{masterId} AND deleted=0 AND source_original_file_name IS NOT NULL AND (retain_until IS NULL OR retain_until>#{now})")
    long countUnexpiredByMasterId(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE dcc_controlled_file_name_claim
            SET deleted = 1,
                updater = '',
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND master_id = #{masterId}
              AND deleted = 0
              AND source_original_file_name IS NOT NULL
            """)
    int releaseByMasterId(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId);
}
