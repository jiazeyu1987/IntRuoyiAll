package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QuickFilterUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.assignment.DccProjectCodeAssignmentCandidatePageReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * DCC controlled file mapper.
 */
@Mapper
public interface DccControlledFileMapper extends BaseMapperX<DccControlledFileDO> {

    @lombok.Getter @lombok.Setter
    class RevisionCandidate extends DccControlledFileDO {
        private String libraryScope;
        private String projectName;
        private String projectCode;
        private Long folderId;
        private String folderName;
    }

    @Select("""
            SELECT f.*, p.library_scope, p.project_name, p.project_code, d.id AS folder_id, d.name AS folder_name
            FROM dcc_controlled_file f
            JOIN dcc_controlled_file_master m ON m.id=f.master_id AND m.tenant_id=f.tenant_id AND m.deleted=0
                AND m.dcc_project_code_id=f.dcc_project_code_id
                AND m.current_active_controlled_file_id=f.id AND m.latest_controlled_file_id=f.id
            JOIN dcc_project_code p ON p.id=f.dcc_project_code_id AND p.tenant_id=f.tenant_id AND p.deleted=0
                AND p.status='ENABLE'
            JOIN dcc_project_file_placement l ON l.controlled_file_id=f.id AND l.tenant_id=f.tenant_id AND l.deleted=0
                AND l.project_code_id=p.id AND l.storage_directory_id=f.directory_id
            JOIN dcc_project_folder d ON d.id=l.project_folder_id AND d.tenant_id=f.tenant_id AND d.deleted=0
                AND d.project_code_id=p.id AND d.active=1 AND d.in_archive=0
            WHERE f.tenant_id=#{tenant} AND f.deleted=0 AND f.status='ACTIVE'
                AND f.controlled_time IS NOT NULL AND f.checked_out_by IS NULL
                AND (LOCATE(LOWER(#{keyword}), LOWER(f.file_number)) > 0
                  OR LOCATE(LOWER(#{keyword}), LOWER(f.file_name)) > 0)
                AND f.id > #{after}
            ORDER BY f.id LIMIT 100
            """)
    List<RevisionCandidate> searchRevisionCandidates(@Param("tenant") Long tenant, @Param("keyword") String keyword,
                                                      @Param("after") long after);

    // The exact project/type/number/variant master is locked by lockDeletedImport.
    @Select("""
            SELECT f.id, f.revision_attempt_no, f.version_no, f.file_number, f.source_original_file_name
            FROM dcc_controlled_file_master m
            JOIN dcc_controlled_file f ON f.master_id=m.id AND f.tenant_id=m.tenant_id
                AND f.id=m.current_active_controlled_file_id AND f.id=m.latest_controlled_file_id
            WHERE m.tenant_id=#{tenant} AND m.id=#{master} AND m.deleted=1
              AND f.deleted=1 AND f.status='ACTIVE' AND f.import_source='CONTROLLED_IMPORT'
              AND f.dcc_project_code_id=m.dcc_project_code_id AND f.file_type_taxonomy_id=m.file_type_taxonomy_leaf_id
              AND f.category_id=#{category} AND m.category_id=#{category}
              AND NOT EXISTS (SELECT 1 FROM dcc_controlled_file v WHERE v.tenant_id=m.tenant_id
                  AND v.master_id=m.id AND v.deleted=0)
            FOR UPDATE
            """)
    DccControlledFileDO lockDeletedImportHead(@Param("tenant") Long tenant, @Param("master") Long master,
                                               @Param("category") Long category);

    // The project is already locked by controlled import placement. Include existing pre-migration versions.
    @Select("""
            SELECT f.id, f.file_number, f.version_no, f.source_original_file_name
            FROM dcc_controlled_file f JOIN dcc_controlled_file_master m
              ON m.id=f.master_id AND m.tenant_id=f.tenant_id AND m.deleted=0
            WHERE f.tenant_id=#{tenant} AND f.dcc_project_code_id=#{project}
              AND f.file_type_taxonomy_id=#{leaf} AND f.source_original_file_name=#{name}
              AND f.deleted=0 FOR UPDATE
            """)
    List<DccControlledFileDO> lockUploadCandidates(@Param("tenant") Long tenant, @Param("project") Long project,
                                                  @Param("leaf") Long leaf, @Param("name") String name);

    @Delete("DELETE FROM dcc_project_file_reference WHERE tenant_id=#{tenantId} AND master_id=#{masterId}")
    int deleteProjectReferencesByMaster(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId);

    @Select("SELECT id FROM dcc_project_file_reference WHERE tenant_id=#{tenantId} AND master_id=#{masterId} FOR UPDATE")
    List<Long> selectProjectFileReferenceIdsForUpdate(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId);
    @Select("SELECT COUNT(*) FROM dcc_project_file_reference WHERE tenant_id=#{tenantId} AND master_id=#{masterId}")
    long countProjectReferences(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId);

    // A current read after the master lock also sees references committed while that lock was awaited.
    @Select("SELECT id FROM dcc_project_file_reference WHERE tenant_id=#{tenantId} AND master_id=#{masterId} FOR UPDATE")
    List<Long> selectProjectReferenceIdsForUpdate(@Param("tenantId") Long tenantId, @Param("masterId") Long masterId);

    default List<DccControlledFileDO> selectOfflineTrainingCandidates(Long tenantId) {
        return selectList(new LambdaQueryWrapper<DccControlledFileDO>()
                .eq(DccControlledFileDO::getTenantId, tenantId)
                .eq(DccControlledFileDO::getStatus, "PENDING_APPLICANT_TRAINING_RECORD")
                .in(DccControlledFileDO::getProcessDefinitionKey, "dcc-controlled-file-upload", "dcc-controlled-file-revision")
                .eq(DccControlledFileDO::getDeleted, false));
    }

    default List<DccControlledFileDO> selectListByPredecessorControlledFileId(Long predecessorId) {
        return selectList(new LambdaQueryWrapper<DccControlledFileDO>()
                .eq(DccControlledFileDO::getPredecessorControlledFileId, predecessorId)
                .eq(DccControlledFileDO::getDeleted, false));
    }

    default DccControlledFileDO selectBySubmitIdempotency(Long tenantId, Long submitterId, String idempotencyKey) {
        return selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccControlledFileDO>()
                .eq(DccControlledFileDO::getTenantId, tenantId)
                .eq(DccControlledFileDO::getSubmitterId, submitterId)
                .eq(DccControlledFileDO::getSubmitIdempotencyKey, idempotencyKey));
    }

    @Select("""
            SELECT *
            FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND deleted = 0
            LIMIT 1
            FOR UPDATE
            """)
    DccControlledFileDO selectByIdAndTenantForUpdate(@Param("tenantId") Long tenantId,
                                                      @Param("controlledFileId") Long controlledFileId);

    @Update("""
            UPDATE dcc_controlled_file
            SET status = #{change.status}, submitter_id = #{actorId},
                need_training = #{change.needTraining},
                submit_idempotency_key = #{change.submitIdempotencyKey},
                submit_payload_hash = #{change.submitPayloadHash},
                process_definition_key = #{change.processDefinitionKey}, submitted_time = #{change.submittedTime},
                updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId} AND id = #{change.id} AND requester_id = #{actorId}
              AND status = 'WORKING' AND checked_out_by IS NULL AND deleted = 0
            """)
    int claimWorkingIterationSubmission(@Param("tenantId") Long tenantId, @Param("actorId") Long actorId,
                                        @Param("change") DccControlledFileDO change);

    @Update("""
            UPDATE dcc_controlled_file
            SET status = 'READY_TO_PUBLISH', approved_time = COALESCE(approved_time, #{approvedTime}),
                updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND process_instance_id = #{processInstanceId}
              AND process_definition_key = #{processDefinitionKey}
              AND status = #{expectedStatus}
              AND deleted = 0
            """)
    int markReadyToPublishAfterApproval(@Param("tenantId") Long tenantId,
                                        @Param("controlledFileId") Long controlledFileId,
                                        @Param("processInstanceId") String processInstanceId,
                                        @Param("processDefinitionKey") String processDefinitionKey,
                                        @Param("expectedStatus") String expectedStatus,
                                        @Param("approvedTime") java.time.LocalDateTime approvedTime,
                                        @Param("actorId") Long actorId);

    @Update("""
            UPDATE dcc_controlled_file
            SET status = 'REJECTED', rejected_time = #{rejectedTime}, reject_reason = #{rejectReason},
                updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND process_instance_id = #{processInstanceId}
              AND process_definition_key = #{processDefinitionKey}
              AND status = #{expectedStatus}
              AND deleted = 0
            """)
    int markRejectedAfterApprovalEvent(@Param("tenantId") Long tenantId,
                                       @Param("controlledFileId") Long controlledFileId,
                                       @Param("processInstanceId") String processInstanceId,
                                       @Param("processDefinitionKey") String processDefinitionKey,
                                       @Param("expectedStatus") String expectedStatus,
                                       @Param("rejectedTime") java.time.LocalDateTime rejectedTime,
                                       @Param("rejectReason") String rejectReason,
                                       @Param("actorId") Long actorId);

    @Update("""
            UPDATE dcc_controlled_file
            SET status = #{targetStatus}, finalization_error = NULL,
                updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND status = #{expectedStatus}
              AND deleted = 0
            """)
    int transitionStatus(@Param("tenantId") Long tenantId,
                         @Param("controlledFileId") Long controlledFileId,
                         @Param("expectedStatus") String expectedStatus,
                         @Param("targetStatus") String targetStatus,
                         @Param("actorId") Long actorId);

    @Update("""
            UPDATE dcc_controlled_file
            SET status = 'FINALIZATION_FAILED', finalization_error = #{reason},
                updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND status = #{expectedStatus}
              AND deleted = 0
            """)
    int markFinalizationFailedWhenStatus(@Param("tenantId") Long tenantId,
                                         @Param("controlledFileId") Long controlledFileId,
                                         @Param("expectedStatus") String expectedStatus,
                                         @Param("reason") String reason,
                                         @Param("actorId") Long actorId);

    @Select("""
            SELECT *
            FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND submitter_id = #{submitterId}
              AND submit_idempotency_key = #{idempotencyKey}
              AND deleted = 0
            LIMIT 1
            FOR UPDATE
            """)
    DccControlledFileDO selectBySubmitIdempotencyForUpdate(@Param("tenantId") Long tenantId,
                                                            @Param("submitterId") Long submitterId,
                                                            @Param("idempotencyKey") String idempotencyKey);

    default DccControlledFileDO selectByCreationIdempotency(Long tenantId, Long requesterId, String idempotencyKey) {
        return selectOne(new LambdaQueryWrapper<DccControlledFileDO>()
                .eq(DccControlledFileDO::getTenantId, tenantId)
                .eq(DccControlledFileDO::getRequesterId, requesterId)
                .eq(DccControlledFileDO::getCreationIdempotencyKey, idempotencyKey));
    }

    @Select("""
            SELECT * FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND requester_id = #{requesterId}
              AND creation_idempotency_key = #{idempotencyKey}
              AND deleted = 0
            LIMIT 1 FOR UPDATE
            """)
    DccControlledFileDO selectByCreationIdempotencyForUpdate(@Param("tenantId") Long tenantId,
                                                              @Param("requesterId") Long requesterId,
                                                              @Param("idempotencyKey") String idempotencyKey);

    default List<DccControlledFileDO> selectActiveByLegacyProjectAndFileNumber(Long projectCodeId,
                                                                                String fileNumber) {
        return selectList(new LambdaQueryWrapper<DccControlledFileDO>()
                .eq(DccControlledFileDO::getDccProjectCodeId, projectCodeId)
                .eq(DccControlledFileDO::getFileNumber, fileNumber)
                .eq(DccControlledFileDO::getStatus, DccControlledFileStatusEnum.ACTIVE.getStatus()));
    }

    @Update("""
            UPDATE dcc_controlled_file
            SET checked_out_by = #{actorId},
                checked_out_time = CURRENT_TIMESTAMP,
                checked_out_reason = #{reason},
                updater = #{actorId},
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND deleted = 0
              AND checked_out_by IS NULL
              AND status IN ('WORKING', 'REJECTED', 'ACTIVE', 'SUPERSEDED', 'CONTROLLED_PENDING_EFFECTIVE', 'PENDING_APPLICANT_REWORK')
            """)
    int checkoutByIdAndTenantWhenAvailable(@Param("tenantId") Long tenantId,
                                           @Param("controlledFileId") Long controlledFileId,
                                           @Param("actorId") Long actorId,
                                           @Param("reason") String reason);

    /** Only after the service has verified exact cancelled native revision history/lineage. */
    @Update("""
            UPDATE dcc_controlled_file
            SET checked_out_by = #{actorId}, checked_out_time = CURRENT_TIMESTAMP,
                checked_out_reason = #{reason}, updater = #{actorId}, update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId} AND id = #{controlledFileId} AND deleted = 0
              AND status = 'WITHDRAWN' AND checked_out_by IS NULL AND requester_id = #{actorId}
              AND process_definition_key = 'dcc-controlled-file-revision' AND change_type = 'REVISION'
              AND revision_change_type IN ('PARTIAL','REPLACEMENT') AND controlled_time IS NULL
              AND superseded_by_file_id IS NULL AND process_instance_id = #{processInstanceId}
              AND revision_source_controlled_file_id IS NOT NULL AND selected_iteration_controlled_file_id IS NOT NULL
            """)
    int checkoutCancelledNativeRevisionWhenAvailable(@Param("tenantId") Long tenantId,
            @Param("controlledFileId") Long controlledFileId, @Param("actorId") Long actorId,
            @Param("processInstanceId") String processInstanceId, @Param("reason") String reason);

    @Update("""
            UPDATE dcc_controlled_file
            SET checked_out_by = NULL,
                checked_out_time = NULL,
                checked_out_reason = NULL,
                updater = #{actorId},
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND deleted = 0
              AND checked_out_by = #{actorId}
            """)
    int checkinByIdAndTenantWhenOwner(@Param("tenantId") Long tenantId,
                                      @Param("controlledFileId") Long controlledFileId,
                                      @Param("actorId") Long actorId);

    @Update("""
            UPDATE dcc_controlled_file
            SET checked_out_by = NULL,
                checked_out_time = NULL,
                checked_out_reason = NULL,
                updater = #{actorId},
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND deleted = 0
              AND checked_out_by = #{actorId}
            """)
    int cancelCheckoutByIdAndTenantWhenOwner(@Param("tenantId") Long tenantId,
                                             @Param("controlledFileId") Long controlledFileId,
                                             @Param("actorId") Long actorId);

    @Select("""
            SELECT id,
                   tenant_id,
                   title,
                   file_number,
                   file_name,
                   version_no,
                   category_id,
                   status,
                   process_instance_id,
                   process_definition_key,
                   requester_id,
                   submitted_time,
                   approved_time,
                   rejected_time,
                   stamped_time,
                   stamped_file_id,
                   create_time,
                   update_time,
                   creator,
                   updater,
                   deleted
            FROM dcc_controlled_file
            WHERE id = #{id}
            LIMIT 1
            """)
    DccControlledFileDO selectByIdIncludingDeleted(@Param("id") Long id);

    default PageResult<DccControlledFileDO> selectWorkflowPage(DccControlledFilePageReqVO reqVO) {
        return selectPage(reqVO, buildWorkflowQuery(reqVO));
    }

    default PageResult<DccControlledFileDO> selectWorkflowPage(DccControlledFilePageReqVO reqVO,
                                                               Collection<Long> visibleDirectoryIds) {
        return selectPage(reqVO, buildWorkflowQuery(reqVO).inIfPresent(DccControlledFileDO::getDirectoryId, visibleDirectoryIds));
    }

    default List<DccControlledFileDO> selectWorkflowList(DccControlledFilePageReqVO reqVO) {
        return selectList(buildWorkflowQuery(reqVO));
    }

    default List<DccControlledFileDO> selectWorkflowList(DccControlledFilePageReqVO reqVO,
                                                          Collection<Long> visibleDirectoryIds) {
        return selectWorkflowList(reqVO, visibleDirectoryIds, null);
    }

    default List<DccControlledFileDO> selectWorkflowList(DccControlledFilePageReqVO reqVO,
                                                          Collection<Long> visibleDirectoryIds,
                                                          Collection<Long> visibleFileIds) {
        return selectList(buildWorkflowQuery(reqVO)
                .inIfPresent(DccControlledFileDO::getDirectoryId, visibleDirectoryIds)
                .inIfPresent(DccControlledFileDO::getId, visibleFileIds));
    }

    default PageResult<DccControlledFileDO> selectBrowserSummaryPage(DccControlledFilePageReqVO reqVO) {
        return selectPage(reqVO, buildBrowserSummaryQuery(reqVO));
    }

    default PageResult<DccControlledFileDO> selectBrowserSummaryPage(DccControlledFilePageReqVO reqVO,
                                                                     Collection<Long> visibleDirectoryIds) {
        return selectPage(reqVO, buildBrowserSummaryQuery(reqVO)
                .inIfPresent(DccControlledFileDO::getDirectoryId, visibleDirectoryIds));
    }

    default List<DccControlledFileDO> selectBrowserSummaryList(DccControlledFilePageReqVO reqVO) {
        return selectList(buildBrowserSummaryQuery(reqVO));
    }

    default List<DccControlledFileDO> selectBrowserSummaryList(DccControlledFilePageReqVO reqVO,
                                                               Collection<Long> visibleDirectoryIds) {
        return selectBrowserSummaryList(reqVO, visibleDirectoryIds, null);
    }

    default List<DccControlledFileDO> selectBrowserSummaryList(DccControlledFilePageReqVO reqVO,
                                                               Collection<Long> visibleDirectoryIds,
                                                               Collection<Long> visibleFileIds) {
        return selectList(buildBrowserSummaryQuery(reqVO)
                .inIfPresent(DccControlledFileDO::getDirectoryId, visibleDirectoryIds)
                .inIfPresent(DccControlledFileDO::getId, visibleFileIds));
    }

    default List<DccControlledFileDO> selectListByMasterId(Long masterId) {
        return selectList(DccControlledFileDO::getMasterId, masterId);
    }

    default List<DccControlledFileDO> selectListByMasterIdForUpdate(Long masterId) {
        return selectList(new LambdaQueryWrapperX<DccControlledFileDO>()
                .eq(DccControlledFileDO::getMasterId, masterId)
                .orderByAsc(DccControlledFileDO::getId).last("FOR UPDATE"));
    }

    default DccControlledFileDO selectLatestApprovedByMasterId(Long masterId) {
        if (masterId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<DccControlledFileDO>()
                .eq(DccControlledFileDO::getMasterId, masterId)
                .in(DccControlledFileDO::getStatus, List.of(
                        DccControlledFileStatusEnum.ACTIVE.getStatus(),
                        DccControlledFileStatusEnum.APPROVED.getStatus()))
                .orderByDesc(DccControlledFileDO::getId)
                .last("LIMIT 1"));
    }

    default List<DccControlledFileDO> selectCurrentApprovedFilesByIds(Collection<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return List.of();
        }
        return selectCurrentApprovedFilesByIds0(fileIds);
    }

    @Select("""
            <script>
            SELECT controlled_file.*
            FROM dcc_controlled_file controlled_file
            WHERE controlled_file.deleted = 0
              AND controlled_file.master_id IS NOT NULL
              AND controlled_file.status IN ('ACTIVE', 'APPROVED')
              AND controlled_file.id IN
              <foreach collection="fileIds" item="fileId" open="(" separator="," close=")">
                  #{fileId}
              </foreach>
              AND NOT EXISTS (
                  SELECT 1
                  FROM dcc_controlled_file newer_file
                  WHERE newer_file.deleted = 0
                    AND newer_file.master_id = controlled_file.master_id
                    AND newer_file.status IN ('ACTIVE', 'APPROVED')
                    AND newer_file.id &gt; controlled_file.id
              )
            ORDER BY controlled_file.id
            </script>
            """)
    List<DccControlledFileDO> selectCurrentApprovedFilesByIds0(@Param("fileIds") Collection<Long> fileIds);

    default PageResult<DccControlledFileDO> selectAssignmentCandidatePage(
            DccProjectCodeAssignmentCandidatePageReqVO reqVO) {
        String keyword = StrUtil.trimToNull(reqVO.getKeyword());
        LambdaQueryWrapperX<DccControlledFileDO> query = new LambdaQueryWrapperX<DccControlledFileDO>()
                .in(DccControlledFileDO::getStatus, List.of(
                        DccControlledFileStatusEnum.ACTIVE.getStatus(),
                        DccControlledFileStatusEnum.APPROVED.getStatus(),
                        DccControlledFileStatusEnum.PENDING_DOC_CONTROL_REVIEW.getStatus()));
        query.isNotNull(DccControlledFileDO::getMasterId);
        if (keyword != null) {
            query.and(wrapper -> wrapper.like(DccControlledFileDO::getFileName, keyword)
                    .or().like(DccControlledFileDO::getTitle, keyword)
                    .or().like(DccControlledFileDO::getFileNumber, keyword));
        }
        query.apply("""
                NOT EXISTS (
                    SELECT 1
                    FROM dcc_controlled_file newer_file
                    WHERE newer_file.deleted = 0
                      AND newer_file.master_id = dcc_controlled_file.master_id
                      AND newer_file.status IN ('ACTIVE', 'APPROVED', 'PENDING_DOC_CONTROL_REVIEW')
                      AND newer_file.id > dcc_controlled_file.id
                )
                """);
        query.orderByDesc(DccControlledFileDO::getCreateTime)
                .orderByDesc(DccControlledFileDO::getId);
        return selectPage(reqVO, query);
    }

    default long selectCountByReferencedFileId(Long fileId) {
        if (fileId == null) {
            return 0L;
        }
        return selectCount(new LambdaQueryWrapperX<DccControlledFileDO>()
                .and(wrapper -> wrapper.eq(DccControlledFileDO::getSourceFileId, fileId)
                        .or()
                        .eq(DccControlledFileDO::getOriginalFileId, fileId)
                        .or()
                        .eq(DccControlledFileDO::getDrawingPdfFileId, fileId)
                        .or()
                        .eq(DccControlledFileDO::getTrainingRecordFileId, fileId)
                        .or()
                        .eq(DccControlledFileDO::getPublishedFileId, fileId)
                        .or()
                        .eq(DccControlledFileDO::getStampedFileId, fileId)));
    }

    @Select("""
            SELECT COUNT(1)
            FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND source_file_id = #{sourceFileId}
            """)
    long countAllBySourceFileId(@Param("tenantId") Long tenantId,
                                @Param("sourceFileId") Long sourceFileId);

    @Select("""
            SELECT controlled_file.*
            FROM dcc_controlled_file controlled_file
            LEFT JOIN dcc_controlled_file_source_ownership source_owner
              ON source_owner.tenant_id = controlled_file.tenant_id
             AND source_owner.controlled_file_id = controlled_file.id
             AND source_owner.deleted = 0
            LEFT JOIN dcc_controlled_file_source_migration source_migration
              ON source_migration.tenant_id = controlled_file.tenant_id
             AND source_migration.controlled_file_id = controlled_file.id
             AND source_migration.deleted = 0
            WHERE controlled_file.tenant_id = #{tenantId}
              AND controlled_file.source_file_id IS NOT NULL
              AND source_owner.id IS NULL
            ORDER BY CASE WHEN source_migration.migration_status = 'FAILED' THEN 1 ELSE 0 END,
                     controlled_file.source_file_id,
                     controlled_file.id
            LIMIT #{limit}
            """)
    List<DccControlledFileDO> selectUnownedSourceReferences(@Param("tenantId") Long tenantId,
                                                            @Param("limit") int limit);

    @Select("""
            SELECT controlled_file.*
            FROM dcc_controlled_file controlled_file
            LEFT JOIN dcc_controlled_file_source_ownership source_owner
              ON source_owner.tenant_id = controlled_file.tenant_id
             AND source_owner.controlled_file_id = controlled_file.id
             AND source_owner.deleted = 0
            LEFT JOIN dcc_controlled_file_source_migration source_migration
              ON source_migration.tenant_id = controlled_file.tenant_id
             AND source_migration.controlled_file_id = controlled_file.id
             AND source_migration.deleted = 0
            WHERE controlled_file.tenant_id = #{tenantId}
              AND controlled_file.id <= #{snapshotMaxControlledFileId}
              AND controlled_file.deleted = 0
              AND controlled_file.source_file_id IS NOT NULL
              AND source_owner.id IS NULL
            ORDER BY CASE WHEN source_migration.migration_status = 'FAILED' THEN 1 ELSE 0 END,
                     controlled_file.source_file_id,
                     controlled_file.id
            LIMIT #{limit}
            """)
    List<DccControlledFileDO> selectEffectiveUnownedSourceReferences(
            @Param("tenantId") Long tenantId,
            @Param("snapshotMaxControlledFileId") Long snapshotMaxControlledFileId,
            @Param("limit") int limit);

    @TenantIgnore
    @Select("""
            SELECT COALESCE(MAX(id), 0)
            FROM dcc_controlled_file
            """)
    Long selectGlobalMaxControlledFileId();

    @TenantIgnore
    @Select("""
            SELECT controlled_file.*
            FROM dcc_controlled_file controlled_file
            LEFT JOIN dcc_controlled_file_source_ownership source_owner
              ON source_owner.tenant_id = controlled_file.tenant_id
             AND source_owner.controlled_file_id = controlled_file.id
             AND source_owner.deleted = 0
            LEFT JOIN dcc_controlled_file_source_global_claim global_claim
              ON global_claim.source_file_id = controlled_file.source_file_id
             AND global_claim.deleted = 0
            WHERE controlled_file.tenant_id = #{tenantId}
              AND controlled_file.id <= #{snapshotMaxControlledFileId}
              AND controlled_file.id > #{startAfterControlledFileId}
              AND controlled_file.deleted = 0
              AND (controlled_file.source_file_id IS NULL
                OR source_owner.id IS NULL
                OR NOT (source_owner.source_file_id <=> controlled_file.source_file_id)
                OR source_owner.source_sha256 IS NULL
                OR CHAR_LENGTH(source_owner.source_sha256) <> 64
                OR global_claim.id IS NULL
                OR NOT (global_claim.tenant_id <=> controlled_file.tenant_id)
                OR NOT (global_claim.controlled_file_id <=> controlled_file.id))
            ORDER BY controlled_file.id
            LIMIT #{limit}
            """)
    List<DccControlledFileDO> selectEffectiveSourceGovernanceCandidates(
            @Param("tenantId") Long tenantId,
            @Param("snapshotMaxControlledFileId") Long snapshotMaxControlledFileId,
            @Param("startAfterControlledFileId") Long startAfterControlledFileId,
            @Param("limit") int limit);

    @TenantIgnore
    @Select("""
            SELECT id AS controlled_file_id,
                   tenant_id,
                   source_file_id
            FROM dcc_controlled_file
            WHERE source_file_id = #{sourceFileId}
              AND id <= #{snapshotMaxControlledFileId}
              AND deleted = 0
            ORDER BY tenant_id, id
            """)
    List<GlobalSourceReference> selectGlobalEffectiveSourceReferences(
            @Param("sourceFileId") Long sourceFileId,
            @Param("snapshotMaxControlledFileId") Long snapshotMaxControlledFileId);

    @Select("""
            SELECT *
            FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
            LIMIT 1
            """)
    DccControlledFileDO selectByIdAndTenantIncludingDeleted(@Param("tenantId") Long tenantId,
                                                             @Param("controlledFileId") Long controlledFileId);

    @Update("""
            UPDATE dcc_controlled_file
            SET source_file_id = #{isolatedSourceFileId},
                updater = #{actorId},
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{tenantId}
              AND id = #{controlledFileId}
              AND source_file_id = #{legacySourceFileId}
            """)
    int updateSourceFileIdIncludingDeleted(@Param("tenantId") Long tenantId,
                                            @Param("controlledFileId") Long controlledFileId,
                                            @Param("legacySourceFileId") Long legacySourceFileId,
                                            @Param("isolatedSourceFileId") Long isolatedSourceFileId,
                                            @Param("actorId") Long actorId);

    @Select("""
            SELECT COUNT(1)
            FROM dcc_controlled_file
            WHERE tenant_id = #{tenantId}
              AND source_file_id IS NOT NULL
            """)
    long countAllSourceReferences(@Param("tenantId") Long tenantId);

    @Select("""
            SELECT COUNT(1)
            FROM dcc_controlled_file controlled_file
            LEFT JOIN dcc_controlled_file_source_ownership source_owner
              ON source_owner.tenant_id = controlled_file.tenant_id
             AND source_owner.controlled_file_id = controlled_file.id
             AND source_owner.deleted = 0
            WHERE controlled_file.tenant_id = #{tenantId}
              AND controlled_file.source_file_id IS NOT NULL
              AND source_owner.id IS NULL
            """)
    long countUnownedSourceReferences(@Param("tenantId") Long tenantId);

    @Select("""
            SELECT COUNT(1)
            FROM (
                SELECT source_file_id
                FROM dcc_controlled_file
                WHERE tenant_id = #{tenantId}
                  AND source_file_id IS NOT NULL
                GROUP BY source_file_id
                HAVING COUNT(1) > 1
            ) shared_source
            """)
    long countSharedSourceGroups(@Param("tenantId") Long tenantId);

    @Select("""
            SELECT COALESCE(SUM(shared_source.reference_count), 0)
            FROM (
                SELECT COUNT(1) AS reference_count
                FROM dcc_controlled_file
                WHERE tenant_id = #{tenantId}
                  AND source_file_id IS NOT NULL
                GROUP BY source_file_id
                HAVING COUNT(1) > 1
            ) shared_source
            """)
    long countSharedSourceRecords(@Param("tenantId") Long tenantId);

    @Select("""
            <script>
            SELECT effective_project_code_id AS projectCodeId,
                   COUNT(*) AS fileCount
            FROM (
                SELECT controlled_file.id,
                       COALESCE(controlled_file.dcc_project_code_id, latest_recognition.matched_project_code_id)
                         AS effective_project_code_id
                FROM dcc_controlled_file controlled_file
                LEFT JOIN (
                    SELECT recognition_record.controlled_file_id,
                           recognition_record.matched_project_code_id
                    FROM dcc_controlled_file_recognition_record recognition_record
                    JOIN (
                        SELECT controlled_file_id,
                               MAX(id) AS latest_id
                        FROM dcc_controlled_file_recognition_record
                        WHERE deleted = 0
                          AND status = 'SUCCESS'
                          AND matched_project_code_id IS NOT NULL
                        GROUP BY controlled_file_id
                    ) latest
                      ON latest.latest_id = recognition_record.id
                ) latest_recognition
                  ON latest_recognition.controlled_file_id = controlled_file.id
                WHERE controlled_file.deleted = 0
            ) associated_file
            WHERE effective_project_code_id IS NOT NULL
              AND effective_project_code_id IN
              <foreach collection="projectCodeIds" item="projectCodeId" open="(" separator="," close=")">
                  #{projectCodeId}
              </foreach>
            GROUP BY effective_project_code_id
            ORDER BY effective_project_code_id
            </script>
            """)
    List<ProjectCodeFileCount> selectAssociatedFileCountsByProjectCodeIds(
            @Param("projectCodeIds") Collection<Long> projectCodeIds);

    @Select("""
            <script>
            SELECT controlled_file.*
            FROM dcc_controlled_file controlled_file
            LEFT JOIN (
                SELECT recognition_record.controlled_file_id,
                       recognition_record.matched_project_code_id
                FROM dcc_controlled_file_recognition_record recognition_record
                JOIN (
                    SELECT controlled_file_id,
                           MAX(id) AS latest_id
                    FROM dcc_controlled_file_recognition_record
                    WHERE deleted = 0
                      AND status = 'SUCCESS'
                      AND matched_project_code_id IS NOT NULL
                    GROUP BY controlled_file_id
                ) latest
                  ON latest.latest_id = recognition_record.id
            ) latest_recognition
              ON latest_recognition.controlled_file_id = controlled_file.id
            WHERE controlled_file.deleted = 0
              AND COALESCE(controlled_file.dcc_project_code_id, latest_recognition.matched_project_code_id)
                  = #{projectCodeId}
            <if test="fileIds != null and fileIds.size() > 0">
              AND controlled_file.id IN
              <foreach collection="fileIds" item="fileId" open="(" separator="," close=")">
                  #{fileId}
              </foreach>
            </if>
            ORDER BY controlled_file.id
            </script>
            """)
    List<DccControlledFileDO> selectAssociatedFilesByProjectCodeId(@Param("projectCodeId") Long projectCodeId,
                                                                    @Param("fileIds") Collection<Long> fileIds);

    class ProjectCodeFileCount {
        private Long projectCodeId;
        private Long fileCount;

        public Long getProjectCodeId() {
            return projectCodeId;
        }

        public void setProjectCodeId(Long projectCodeId) {
            this.projectCodeId = projectCodeId;
        }

        public Long getFileCount() {
            return fileCount;
        }

        public void setFileCount(Long fileCount) {
            this.fileCount = fileCount;
        }
    }

    class GlobalSourceReference {
        private Long controlledFileId;
        private Long tenantId;
        private Long sourceFileId;

        public Long getControlledFileId() {
            return controlledFileId;
        }

        public void setControlledFileId(Long controlledFileId) {
            this.controlledFileId = controlledFileId;
        }

        public Long getTenantId() {
            return tenantId;
        }

        public void setTenantId(Long tenantId) {
            this.tenantId = tenantId;
        }

        public Long getSourceFileId() {
            return sourceFileId;
        }

        public void setSourceFileId(Long sourceFileId) {
            this.sourceFileId = sourceFileId;
        }
    }

    private LambdaQueryWrapperX<DccControlledFileDO> buildWorkflowQuery(DccControlledFilePageReqVO reqVO) {
        LambdaQueryWrapperX<DccControlledFileDO> query = new LambdaQueryWrapperX<DccControlledFileDO>()
                .eqIfPresent(DccControlledFileDO::getCategoryId, reqVO.getCategoryId())
                .eqIfPresent(DccControlledFileDO::getDirectoryId, reqVO.getDirectoryId())
                .eqIfPresent(DccControlledFileDO::getRequesterId, reqVO.getRequesterId())
                .eqIfPresent(DccControlledFileDO::getStatus, reqVO.getStatus())
                .eqIfPresent(DccControlledFileDO::getProcessType, reqVO.getProcessType());
        applyFileTypeTaxonomyFilter(query, reqVO);
        applyEffectiveProjectCodeFilter(query, reqVO.getDccProjectCodeId());
        String keyword = normalizeKeyword(reqVO.getKeyword());
        if (keyword != null) {
            query.and(wrapper -> wrapper.like(DccControlledFileDO::getTitle, keyword)
                    .or()
                    .like(DccControlledFileDO::getFileName, keyword)
                    .or()
                    .like(DccControlledFileDO::getFileNumber, keyword));
        }
        QuickFilterUtils.filter(query, reqVO.getQuickFilter(), Map.of(
                "keyword", QuickFilterUtils.QuickFilterField.text(DccControlledFileDO::getFileName),
                "fileName", QuickFilterUtils.QuickFilterField.text(DccControlledFileDO::getFileName),
                "fileNumber", QuickFilterUtils.QuickFilterField.text(DccControlledFileDO::getFileNumber),
                "status", QuickFilterUtils.QuickFilterField.select(DccControlledFileDO::getStatus),
                "categoryId", QuickFilterUtils.QuickFilterField.longSelect(DccControlledFileDO::getCategoryId)
        ));
        return query
                .orderByDesc(DccControlledFileDO::getCreateTime)
                .orderByDesc(DccControlledFileDO::getId);
    }

    private void applyEffectiveProjectCodeFilter(LambdaQueryWrapperX<DccControlledFileDO> query, Long dccProjectCodeId) {
        if (dccProjectCodeId == null) {
            return;
        }
        String projectCodeIdLiteral = String.valueOf(dccProjectCodeId);
        query.and(wrapper -> wrapper
                .eq(DccControlledFileDO::getDccProjectCodeId, dccProjectCodeId)
                .or()
                .inSql(DccControlledFileDO::getId, """
                        SELECT recognition_record.controlled_file_id
                        FROM dcc_controlled_file_recognition_record recognition_record
                        JOIN (
                            SELECT controlled_file_id,
                                   MAX(id) AS latest_id
                            FROM dcc_controlled_file_recognition_record
                            WHERE deleted = 0
                              AND status = 'SUCCESS'
                              AND matched_project_code_id IS NOT NULL
                            GROUP BY controlled_file_id
                        ) latest
                          ON latest.latest_id = recognition_record.id
                        WHERE recognition_record.deleted = 0
                          AND recognition_record.status = 'SUCCESS'
                          AND recognition_record.matched_project_code_id = %s
                        """.formatted(projectCodeIdLiteral)));
    }

    private void applyFileTypeTaxonomyFilter(LambdaQueryWrapperX<DccControlledFileDO> query,
                                             DccControlledFilePageReqVO reqVO) {
        boolean hasTaxonomyId = reqVO.getFileTypeTaxonomyId() != null;
        boolean hasTaxonomyIds = hasItems(reqVO.getFileTypeTaxonomyIds());
        boolean hasTaxonomyPaths = hasItems(reqVO.getFileTypeTaxonomyPaths());
        if (!hasTaxonomyId && !hasTaxonomyIds && !hasTaxonomyPaths) {
            return;
        }
        query.and(wrapper -> {
            boolean appended = false;
            if (hasTaxonomyId) {
                wrapper.eq(DccControlledFileDO::getFileTypeTaxonomyId, reqVO.getFileTypeTaxonomyId());
                appended = true;
            }
            if (hasTaxonomyIds) {
                if (appended) {
                    wrapper.or(orWrapper -> orWrapper.in(DccControlledFileDO::getFileTypeTaxonomyId,
                            reqVO.getFileTypeTaxonomyIds()));
                } else {
                    wrapper.in(DccControlledFileDO::getFileTypeTaxonomyId, reqVO.getFileTypeTaxonomyIds());
                }
                appended = true;
            }
            if (hasTaxonomyPaths) {
                if (appended) {
                    wrapper.or(pathWrapper -> applyFileTypeTaxonomyPathFilters(pathWrapper,
                            reqVO.getFileTypeTaxonomyPaths()));
                } else {
                    wrapper.and(pathWrapper -> applyFileTypeTaxonomyPathFilters(pathWrapper,
                            reqVO.getFileTypeTaxonomyPaths()));
                }
            }
        });
    }

    private void applyFileTypeTaxonomyPathFilters(LambdaQueryWrapper<DccControlledFileDO> query,
                                                  List<DccControlledFilePageReqVO.FileTypeTaxonomyPathFilter> paths) {
        for (int index = 0; index < paths.size(); index++) {
            DccControlledFilePageReqVO.FileTypeTaxonomyPathFilter path = paths.get(index);
            if (index == 0) {
                applySingleFileTypeTaxonomyPathFilter(query, path);
            } else {
                query.or(wrapper -> applySingleFileTypeTaxonomyPathFilter(wrapper, path));
            }
        }
    }

    private void applySingleFileTypeTaxonomyPathFilter(LambdaQueryWrapper<DccControlledFileDO> query,
                                                       DccControlledFilePageReqVO.FileTypeTaxonomyPathFilter path) {
        query.isNull(DccControlledFileDO::getFileTypeTaxonomyId);
        applyPathLevel(query, DccControlledFileDO::getFileTypeLevel1, path.getLevel1());
        applyPathLevel(query, DccControlledFileDO::getFileTypeLevel2, path.getLevel2());
        applyPathLevel(query, DccControlledFileDO::getFileTypeLevel3, path.getLevel3());
        applyPathLevel(query, DccControlledFileDO::getFileTypeLevel4, path.getLevel4());
        applyPathLevel(query, DccControlledFileDO::getFileTypeLevel5, path.getLevel5());
    }

    private void applyPathLevel(LambdaQueryWrapper<DccControlledFileDO> query,
                                SFunction<DccControlledFileDO, ?> column,
                                String value) {
        String normalized = StrUtil.trimToNull(value);
        if (normalized == null) {
            query.and(wrapper -> wrapper.isNull(column).or().eq(column, ""));
            return;
        }
        query.eq(column, normalized);
    }

    private boolean hasItems(Collection<?> values) {
        return values != null && !values.isEmpty();
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String normalized = keyword.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    default LambdaQueryWrapperX<DccControlledFileDO> buildBrowserSummaryQuery(DccControlledFilePageReqVO reqVO) {
        LambdaQueryWrapperX<DccControlledFileDO> query = buildWorkflowQuery(reqVO);
        if (Boolean.TRUE.equals(reqVO.getLatestVersionOnly())
                && (reqVO.getStatus() == null || reqVO.getStatus().isBlank())) {
            query.eq(DccControlledFileDO::getStatus, DccControlledFileStatusEnum.ACTIVE.getStatus());
        }
        return query;
    }
}
