package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrWorkTaskPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MesProEdhrWorkTaskMapper extends BaseMapperX<MesProEdhrWorkTaskDO> {
    @Select("SELECT * FROM mes_pro_edhr_work_task WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    MesProEdhrWorkTaskDO selectNotificationSource(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @org.apache.ibatis.annotations.Select("SELECT * FROM mes_pro_edhr_work_task WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 FOR UPDATE")
    MesProEdhrWorkTaskDO selectByIdAndTenantForUpdate(@org.apache.ibatis.annotations.Param("id") Long id,
            @org.apache.ibatis.annotations.Param("tenantId") Long tenantId);

    // Production and market release are handled in their business workbenches.
    List<String> APPROVAL_CENTER_TASK_TYPES = List.of("REVIEW", "APPROVE",
            "DEVIATION_APPROVE", "RECORD_CHANGE_APPROVE");
    List<String> PRODUCTION_RELEASE_REPORT_NODE_TYPES = List.of(
            "INCOMING_INSPECTION_REPORT",
            "STERILIZATION_REPORT",
            "FINISHED_PRODUCT_INSPECTION_REPORT",
            "FINISHED_PRODUCT_INSPECTION_RECORD");
    String TASK_TYPE_ARCHIVE = "ARCHIVE";
    String TERMINAL_BATCH_STATUS_SQL = "30, 40, 50, 60";
    String ARCHIVE_TODO_EXCLUDED_BATCH_STATUS_SQL = "40, 50, 60";

    /** One work-task identity for A (assigned approvals) OR B (candidate signatures). */
    default LambdaQueryWrapperX<MesProEdhrWorkTaskDO> approvalCenterQuery(
            MesProEdhrWorkTaskPageReqVO req, Long actor, Long tenant, boolean done, String status) {
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> query = baseMyFilterWrapper(req);
        query.apply("tenant_id = {0}", tenant)
                .eq(MesProEdhrWorkTaskDO::getDeleted, false);
        if (done) {
            query.in(MesProEdhrWorkTaskDO::getTaskType, APPROVAL_CENTER_TASK_TYPES)
                    .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE);
            return applyDoneTaskVisibility(query, actor);
        }
        query.eq(MesProEdhrWorkTaskDO::getStatus, status).and(union -> union
                .and(assigned -> {
                    assigned.in(MesProEdhrWorkTaskDO::getTaskType, APPROVAL_CENTER_TASK_TYPES);
                    if (actor != null) assigned.eq(MesProEdhrWorkTaskDO::getAssigneeUserId, actor);
                    assigned.apply(MesOpenWorkTaskVisibility.OPEN_BATCH_SQL);
                })
                .or(candidate -> {
                    // Candidate membership alone never turns an execution task into an approval.
                    candidate.and(kind -> kind.in(MesProEdhrWorkTaskDO::getTaskType, APPROVAL_CENTER_TASK_TYPES)
                            .or(signature -> signature.eq(MesProEdhrWorkTaskDO::getTaskType, "FILL")
                                    .isNotNull(MesProEdhrWorkTaskDO::getSignatureCellKey)
                                    .apply("TRIM(signature_cell_key) <> ''")));
                    if (actor != null) candidate.apply("CONCAT(',', candidate_user_snapshot, ',') LIKE {0}",
                            "%," + actor + ",%");
                    candidate.apply(MesOpenWorkTaskVisibility.OPEN_BATCH_SQL);
                    if (req.getNodeTypes() != null && !req.getNodeTypes().isEmpty()) {
                        if (!PRODUCTION_RELEASE_REPORT_NODE_TYPES.containsAll(req.getNodeTypes())) {
                            candidate.apply("1 = 0");
                        } else {
                            String nodes = req.getNodeTypes().stream().distinct().map(node -> "'" + node + "'")
                                    .collect(java.util.stream.Collectors.joining(","));
                            candidate.apply("batch_task_id IN (SELECT id FROM mes_pro_edhr_batch_execution_task"
                                    + " WHERE tenant_id = {0} AND deleted = 0 AND node_type IN (" + nodes + "))", tenant);
                        }
                    }
                }));
        return query;
    }

    default PageResult<MesProEdhrWorkTaskDO> selectApprovalCenterPrefix(
            MesProEdhrWorkTaskPageReqVO req, Long actor, Long tenant, boolean done, String status, long limit) {
        return selectApprovalCenterWindow(req,actor,tenant,done,status,0,limit);
    }

    default PageResult<MesProEdhrWorkTaskDO> selectApprovalCenterWindow(
            MesProEdhrWorkTaskPageReqVO req, Long actor, Long tenant, boolean done, String status, long offset, long limit) {
        if (offset < 0 || limit < 0) throw new IllegalArgumentException("QUERY_WINDOW_RANGE_UNSUPPORTED");
        var countQuery=approvalCenterQuery(req,actor,tenant,done,status);
        cn.iocoder.yudao.module.mes.approval.MesEdhrWorkTaskApprovalListFilters.apply(req.getListFilters(),done,countQuery);
        long total = selectCount(countQuery);
        if (limit == 0 || total == 0) return new PageResult<>(List.of(), total);
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> query = approvalCenterQuery(req, actor, tenant, done, status);
        cn.iocoder.yudao.module.mes.approval.MesEdhrWorkTaskApprovalListFilters.apply(req.getListFilters(),done,query);
        String time = done ? "completed_at" : "create_time";
        query.last("ORDER BY " + time + " IS NULL ASC, " + time
                + " DESC, CAST(id AS BINARY) ASC LIMIT " + (offset==0?Long.toString(limit):offset+","+limit));
        return new PageResult<>(selectList(query), total);
    }
    default PageResult<MesProEdhrWorkTaskDO> selectMyPage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                          Long assigneeUserId,
                                                          String status) {
        return selectPage(reqVO, applyOpenWorkTaskBatchVisibility(
                baseMyWrapper(reqVO, assigneeUserId, true), reqVO.getTaskType())
                .apply(MesOpenDossierTaskVisibility.OPEN_SQL)
                .apply(MesOpenPqcCorrectionTaskVisibility.OPEN_SQL)
                .eq(MesProEdhrWorkTaskDO::getStatus, status)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default PageResult<MesProEdhrWorkTaskDO> selectMyOpenPage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                          Long assigneeUserId) {
        return selectPage(reqVO, applyOpenWorkTaskBatchVisibility(
                baseMyWrapper(reqVO, assigneeUserId, true), reqVO.getTaskType())
                .apply(MesOpenDossierTaskVisibility.OPEN_SQL)
                .apply(MesOpenPqcCorrectionTaskVisibility.OPEN_SQL)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO, MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default PageResult<MesProEdhrWorkTaskDO> selectDonePage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                            Long assigneeUserId) {
        return selectPage(reqVO, applyDoneTaskVisibility(baseMyFilterWrapper(reqVO), assigneeUserId)
                .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE)
                .orderByDesc(MesProEdhrWorkTaskDO::getCompletedAt)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default PageResult<MesProEdhrWorkTaskDO> selectApprovalCenterTodoPage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                                          Long assigneeUserId,
                                                                          String status) {
        return selectPage(reqVO, excludeTerminalBatchWrapper(baseApprovalCenterWrapper(reqVO, assigneeUserId))
                .eq(MesProEdhrWorkTaskDO::getStatus, status)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default PageResult<MesProEdhrWorkTaskDO> selectApprovalCenterDonePage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                                          Long assigneeUserId) {
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper = baseMyFilterWrapper(reqVO);
        wrapper.in(MesProEdhrWorkTaskDO::getTaskType, APPROVAL_CENTER_TASK_TYPES);
        return selectPage(reqVO, applyDoneTaskVisibility(wrapper, assigneeUserId)
                .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE)
                .orderByDesc(MesProEdhrWorkTaskDO::getCompletedAt)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default Long countMy(Long assigneeUserId, String taskType, String status) {
        boolean includeProcessFormCandidates = MesProEdhrWorkTaskStatus.TODO.equals(status)
                || MesProEdhrWorkTaskStatus.OVERDUE.equals(status);
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper = new LambdaQueryWrapperX<>();
        if (MesProEdhrWorkTaskStatus.DONE.equals(status)) {
            applyDoneTaskVisibility(wrapper, assigneeUserId);
        } else {
            applyMyTaskVisibility(wrapper, assigneeUserId, includeProcessFormCandidates);
        }
        wrapper
                .eqIfPresent(MesProEdhrWorkTaskDO::getTaskType, taskType)
                .eqIfPresent(MesProEdhrWorkTaskDO::getStatus, status);
        if (MesProEdhrWorkTaskStatus.TODO.equals(status) || MesProEdhrWorkTaskStatus.OVERDUE.equals(status)) {
            applyOpenWorkTaskBatchVisibility(wrapper, taskType);
            wrapper.apply(MesOpenDossierTaskVisibility.OPEN_SQL);
            wrapper.apply(MesOpenPqcCorrectionTaskVisibility.OPEN_SQL);
        }
        return selectCount(wrapper);
    }

    default PageResult<MesProEdhrWorkTaskDO> selectCandidateTodoPage(MesProEdhrWorkTaskPageReqVO reqVO,
                                                                     Long candidateUserId,
                                                                     String status) {
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper = applyOpenWorkTaskBatchVisibility(
                new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getStatus, status)
                .eqIfPresent(MesProEdhrWorkTaskDO::getTaskType, reqVO.getTaskType())
                .eqIfPresent(MesProEdhrWorkTaskDO::getBatchExecutionId, reqVO.getBatchExecutionId())
                .likeIfPresent(MesProEdhrWorkTaskDO::getWorkOrderCode, reqVO.getWorkOrderCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getBatchCode, reqVO.getBatchCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getProcessName, reqVO.getProcessName()),
                reqVO.getTaskType());
        applyProductionReleaseNodeTypeFilter(wrapper, reqVO.getNodeTypes());
        if (candidateUserId != null) {
            String candidateToken = "," + candidateUserId + ",";
            wrapper.apply("CONCAT(',', candidate_user_snapshot, ',') LIKE {0}", "%" + candidateToken + "%");
        }
        wrapper.orderByDesc(MesProEdhrWorkTaskDO::getId);
        return selectPage(reqVO, wrapper);
    }

    default Long countApprovalCenterTodoDuplicateTasks(MesProEdhrWorkTaskPageReqVO reqVO,
                                                       Long assigneeUserId,
                                                       Long candidateUserId,
                                                       String status) {
        LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper = excludeTerminalBatchWrapper(
                baseApprovalCenterWrapper(reqVO, assigneeUserId))
                .eq(MesProEdhrWorkTaskDO::getStatus, status);
        applyProductionReleaseNodeTypeFilter(wrapper, reqVO.getNodeTypes());
        if (candidateUserId != null) {
            String candidateToken = "," + candidateUserId + ",";
            wrapper.apply("CONCAT(',', candidate_user_snapshot, ',') LIKE {0}", "%" + candidateToken + "%");
        }
        return selectCount(wrapper);
    }

    default List<MesProEdhrWorkTaskDO> selectTimelineListByExecutionId(Long executionId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getExecutionId, executionId)
                .orderByAsc(MesProEdhrWorkTaskDO::getCreateTime)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default List<MesProEdhrWorkTaskDO> selectTimelineListByBatchExecutionId(Long batchExecutionId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getBatchExecutionId, batchExecutionId)
                .orderByAsc(MesProEdhrWorkTaskDO::getCreateTime)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default List<MesProEdhrWorkTaskDO> selectDueActiveTasks(LocalDateTime now, int limit) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .apply("tenant_id = {0}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                // Frozen production responsibilities stay open with their original deadline; QA/deviation decisions remain actionable.
                .apply("(task_type LIKE 'DEVIATION_%' OR NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution b"
                        + " WHERE b.id=mes_pro_edhr_work_task.batch_execution_id AND b.tenant_id=mes_pro_edhr_work_task.tenant_id"
                        + " AND b.deleted=0 AND b.status=15))")
                .apply("(task_type LIKE 'DEVIATION_%' OR NOT EXISTS (SELECT 1 FROM mes_pro_work_order w"
                        + " WHERE w.id=mes_pro_edhr_work_task.work_order_id AND w.tenant_id=mes_pro_edhr_work_task.tenant_id"
                        + " AND w.deleted=0 AND w.temporary_frozen=1))")
                .in(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.TODO, MesProEdhrWorkTaskStatus.DOING)
                .isNotNull(MesProEdhrWorkTaskDO::getDueTime)
                .le(MesProEdhrWorkTaskDO::getDueTime, now)
                .orderByAsc(MesProEdhrWorkTaskDO::getDueTime)
                .orderByAsc(MesProEdhrWorkTaskDO::getId)
                .last("LIMIT " + limit));
    }

    default int updateToOverdueIfActive(Long id, LocalDateTime now, String reason) {
        return update(new MesProEdhrWorkTaskDO()
                        .setStatus(MesProEdhrWorkTaskStatus.OVERDUE)
                        .setOverdueAt(now)
                        .setOverdueReason(reason),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .apply("tenant_id = {0}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .in(MesProEdhrWorkTaskDO::getStatus,
                                MesProEdhrWorkTaskStatus.TODO, MesProEdhrWorkTaskStatus.DOING));
    }

    default MesProEdhrWorkTaskDO selectActiveByBatchTaskAndType(Long batchTaskId, String taskType) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getBatchTaskId, batchTaskId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, taskType)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default List<MesProEdhrWorkTaskDO> selectActiveListByExecutionAndType(Long executionId, String taskType) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getExecutionId, executionId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, taskType)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default MesProEdhrWorkTaskDO selectActiveByBusinessScopeAndType(String businessScopeType, Long businessScopeId,
                                                                    String taskType) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, businessScopeType)
                .eq(MesProEdhrWorkTaskDO::getBusinessScopeId, businessScopeId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, taskType)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByDesc(MesProEdhrWorkTaskDO::getId));
    }

    default MesProEdhrWorkTaskDO selectByPqcReleaseApplicationScopeId(Long applicationId) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getPqcReleaseApplicationScopeId, applicationId));
    }

    default MesProEdhrWorkTaskDO selectReleaseReportByBatchTaskId(Long batchTaskId) {
        if (batchTaskId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getBatchTaskId, batchTaskId)
                .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_REPORT_NODE")
                .eq(MesProEdhrWorkTaskDO::getBusinessScopeId, batchTaskId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, "FILL")
                .orderByDesc(MesProEdhrWorkTaskDO::getId)
                .last("LIMIT 1"));
    }

    @Select("SELECT * FROM mes_pro_edhr_work_task WHERE id = #{id} FOR UPDATE")
    MesProEdhrWorkTaskDO selectByIdForUpdate(@Param("id") Long id);

    default int completeReleaseReportTask(Long id, LocalDateTime completedAt) {
        return update(new MesProEdhrWorkTaskDO()
                        .setStatus(MesProEdhrWorkTaskStatus.DONE)
                        .setCompletedAt(completedAt)
                        .setReason("REPORT_COMPLETED")
                        .setRemark("production release report completed"),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "FILL")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_REPORT_NODE")
                        .in(MesProEdhrWorkTaskDO::getStatus,
                                MesProEdhrWorkTaskStatus.TODO,
                                MesProEdhrWorkTaskStatus.DOING,
                                MesProEdhrWorkTaskStatus.OVERDUE));
    }

    default int completeManagerReleaseTask(Long id, LocalDateTime completedAt, String opinion) {
        return update(new MesProEdhrWorkTaskDO()
                        .setStatus(MesProEdhrWorkTaskStatus.DONE)
                        .setCompletedAt(completedAt)
                        .setReason("APPROVE")
                        .setRemark(opinion),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "RELEASE_APPROVE")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_TRANSACTION")
                        .in(MesProEdhrWorkTaskDO::getStatus,
                                MesProEdhrWorkTaskStatus.TODO,
                                MesProEdhrWorkTaskStatus.DOING,
                                MesProEdhrWorkTaskStatus.OVERDUE));
    }

    /** The application is generated before its batch; approval binds that formal batch atomically. */
    default int completePqcApprovedTask(Long id, Long batchExecutionId, LocalDateTime completedAt) {
        if (batchExecutionId == null || batchExecutionId <= 0) {
            throw new IllegalArgumentException("PQC approval requires a formal batch");
        }
        return update(new MesProEdhrWorkTaskDO().setBatchExecutionId(batchExecutionId)
                        .setStatus(MesProEdhrWorkTaskStatus.DONE).setCompletedAt(completedAt).setReason("APPROVE"),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .and(w -> w.isNull(MesProEdhrWorkTaskDO::getBatchExecutionId)
                                .or().eq(MesProEdhrWorkTaskDO::getBatchExecutionId, batchExecutionId))
                        .in(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.TODO,
                                MesProEdhrWorkTaskStatus.DOING, MesProEdhrWorkTaskStatus.OVERDUE));
    }

    default int completePqcDecisionTask(Long id, LocalDateTime completedAt, String decision) {
        return update(new MesProEdhrWorkTaskDO()
                        .setStatus(MesProEdhrWorkTaskStatus.DONE)
                        .setCompletedAt(completedAt)
                        .setReason(decision),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .in(MesProEdhrWorkTaskDO::getStatus,
                                MesProEdhrWorkTaskStatus.TODO,
                                MesProEdhrWorkTaskStatus.DOING,
                                MesProEdhrWorkTaskStatus.OVERDUE));
    }

    default List<MesProEdhrWorkTaskDO> selectActiveListByBatchExecutionId(Long batchExecutionId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getBatchExecutionId, batchExecutionId)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default List<MesProEdhrWorkTaskDO> selectActiveFillOrReworkList() {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .in(MesProEdhrWorkTaskDO::getTaskType, "FILL", "REWORK")
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default List<MesProEdhrWorkTaskDO> selectActiveListByExecutionAndBpmTaskId(Long executionId, String bpmTaskId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getExecutionId, executionId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, "REVIEW")
                .eq(MesProEdhrWorkTaskDO::getBpmTaskId, bpmTaskId)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    default MesProEdhrWorkTaskDO selectActiveReviewByExecutionAndBpmTaskId(Long executionId, String bpmTaskId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getExecutionId, executionId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, "REVIEW")
                .eq(MesProEdhrWorkTaskDO::getBpmTaskId, bpmTaskId)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId))
                .stream()
                .findFirst()
                .orElse(null);
    }

    default List<MesProEdhrWorkTaskDO> selectActiveCandidatePeers(Long executionId, String signatureCellKey,
                                                                  Long excludingWorkTaskId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .eq(MesProEdhrWorkTaskDO::getExecutionId, executionId)
                .eq(MesProEdhrWorkTaskDO::getTaskType, "REVIEW")
                .eq(MesProEdhrWorkTaskDO::getSignatureCellKey, signatureCellKey)
                .ne(MesProEdhrWorkTaskDO::getId, excludingWorkTaskId)
                .in(MesProEdhrWorkTaskDO::getStatus,
                        MesProEdhrWorkTaskStatus.TODO,
                        MesProEdhrWorkTaskStatus.DOING,
                        MesProEdhrWorkTaskStatus.OVERDUE)
                .orderByAsc(MesProEdhrWorkTaskDO::getId));
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> baseMyWrapper(MesProEdhrWorkTaskPageReqVO reqVO,
                                                                    Long assigneeUserId,
                                                                    boolean includeProcessFormCandidates) {
        return applyMyTaskVisibility(baseMyFilterWrapper(reqVO), assigneeUserId, includeProcessFormCandidates);
    }

    default int completePqcQaClosureTask(Long id, Long applicationId, Long reviewId,
                                        LocalDateTime at, String closure) {
        return update(new MesProEdhrWorkTaskDO().setStatus(MesProEdhrWorkTaskStatus.DONE)
                        .setCompletedAt(at).setReason(closure)
                        .setReviewSourceType("EDHR_NONCONFORMANCE_REVIEW").setReviewSourceId(reviewId),
                new LambdaUpdateWrapper<MesProEdhrWorkTaskDO>()
                        .eq(MesProEdhrWorkTaskDO::getId, id)
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_APPLICATION")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeId, applicationId)
                        .in(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.TODO,
                                MesProEdhrWorkTaskStatus.DOING, MesProEdhrWorkTaskStatus.OVERDUE));
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> baseMyFilterWrapper(MesProEdhrWorkTaskPageReqVO reqVO) {
        return MesMarketReleaseHandoverMapper.readable(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>(),"batch_execution_id")
                .eqIfPresent(MesProEdhrWorkTaskDO::getTaskType, reqVO.getTaskType())
                .eqIfPresent(MesProEdhrWorkTaskDO::getBatchExecutionId, reqVO.getBatchExecutionId())
                .likeIfPresent(MesProEdhrWorkTaskDO::getWorkOrderCode, reqVO.getWorkOrderCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getBatchCode, reqVO.getBatchCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getProcessName, reqVO.getProcessName());
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> applyMyTaskVisibility(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper,
            Long userId,
            boolean includeProcessFormCandidates) {
        if (!includeProcessFormCandidates) {
            wrapper.eq(MesProEdhrWorkTaskDO::getAssigneeUserId, userId);
            return wrapper;
        }
        wrapper.apply(MesOpenWorkTaskVisibility.ownerWrapperSql(), userId);
        return wrapper;
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> baseApprovalCenterWrapper(MesProEdhrWorkTaskPageReqVO reqVO,
                                                                                Long assigneeUserId) {
        return MesMarketReleaseHandoverMapper.readable(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>(),"batch_execution_id")
                .eqIfPresent(MesProEdhrWorkTaskDO::getAssigneeUserId, assigneeUserId)
                .in(MesProEdhrWorkTaskDO::getTaskType, APPROVAL_CENTER_TASK_TYPES)
                .eqIfPresent(MesProEdhrWorkTaskDO::getTaskType, reqVO.getTaskType())
                .eqIfPresent(MesProEdhrWorkTaskDO::getBatchExecutionId, reqVO.getBatchExecutionId())
                .likeIfPresent(MesProEdhrWorkTaskDO::getWorkOrderCode, reqVO.getWorkOrderCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getBatchCode, reqVO.getBatchCode())
                .likeIfPresent(MesProEdhrWorkTaskDO::getProcessName, reqVO.getProcessName());
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> excludeTerminalBatchWrapper(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper) {
        return applyOpenWorkTaskBatchVisibility(wrapper, null);
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> applyOpenWorkTaskBatchVisibility(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper,
            String taskType) {
        wrapper.apply(MesOpenWorkTaskVisibility.batchSql(taskType));
        wrapper.apply(MesOpenWorkTaskVisibility.OPEN_PQC_RELEASE_SQL);
        return wrapper;
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> applyDoneTaskVisibility(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper, Long userId) {
        if (userId == null) {
            return wrapper;
        }
        // Completed PQC decisions belong to their formal decider, never an unused assigned candidate.
        wrapper.and(query -> query
                .and(owner -> owner.ne(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .eq(MesProEdhrWorkTaskDO::getAssigneeUserId, userId))
                .or(pqc -> pqc.eq(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_APPLICATION")
                        .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE)
                        .apply("EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_release_application pa"
                                + " JOIN system_users pu ON pu.id = pa.pqc_decided_by AND pu.tenant_id = pa.tenant_id"
                                + " AND pu.deleted = 0 AND pu.status = 0"
                                + " WHERE pa.id = mes_pro_edhr_work_task.business_scope_id"
                                + " AND pa.pqc_release_work_task_id = mes_pro_edhr_work_task.id"
                                + " AND pa.work_order_id = mes_pro_edhr_work_task.work_order_id"
                                + " AND pa.tenant_id = mes_pro_edhr_work_task.tenant_id AND pa.deleted = 0"
                                + " AND pa.active_order_id > 0 AND pa.batch_execution_id > 0"
                                + " AND (mes_pro_edhr_work_task.batch_execution_id IS NULL"
                                + " OR mes_pro_edhr_work_task.batch_execution_id = pa.batch_execution_id)"
                                + " AND pa.pqc_decided_by = {0} AND pa.pqc_decided_by > 0"
                                + " AND pa.pqc_decided_at = mes_pro_edhr_work_task.completed_at"
                                + " AND CAST(pa.pqc_decision AS BINARY) = CAST(mes_pro_edhr_work_task.reason AS BINARY)"
                                + " AND ((pa.pqc_decision = 'APPROVE' AND pa.application_status IN"
                                + " ('REPORT_UPLOAD_PENDING','MANAGER_RELEASE_PENDING','RELEASED','PQC_APPROVAL_REVOKED','NONCONFORMANCE_REWORK','NONCONFORMANCE_VOID'))"
                                + " OR (pa.pqc_decision = 'REJECT' AND pa.application_status IN ('PQC_RELEASE_REJECTED','NONCONFORMANCE_REWORK','NONCONFORMANCE_VOID')"
                                + " AND pa.pqc_reject_reason IS NOT NULL AND TRIM(pa.pqc_reject_reason) <> ''))"
                                + " AND (pa.application_status NOT IN ('NONCONFORMANCE_REWORK','NONCONFORMANCE_VOID') OR EXISTS"
                                + " (SELECT 1 FROM mes_pro_edhr_nonconformance_review nr WHERE nr.id = pa.qa_closure_review_id"
                                + " AND nr.tenant_id = pa.tenant_id AND nr.deleted = 0 AND nr.review_status = 'closed'"
                                + " AND nr.active_order_id = pa.active_order_id AND nr.work_order_id = pa.work_order_id"
                                + " AND (nr.batch_execution_id IS NULL OR nr.batch_execution_id = pa.batch_execution_id)"
                                + " AND nr.closed_at IS NOT NULL AND nr.qa_user_id > 0"
                                + " AND ((nr.disposition = 'rework' AND pa.application_status = 'NONCONFORMANCE_REWORK')"
                                + " OR (nr.disposition = 'void' AND pa.application_status = 'NONCONFORMANCE_VOID')))))", userId))
                .or(qa -> qa.eq(MesProEdhrWorkTaskDO::getTaskType, "PQC_PRODUCTION_RELEASE")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_APPLICATION")
                        .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE)
                        .eq(MesProEdhrWorkTaskDO::getReviewSourceType, "EDHR_NONCONFORMANCE_REVIEW")
                        .apply("EXISTS (SELECT 1 FROM mes_pro_edhr_nonconformance_review nr"
                                + " JOIN mes_pro_process_pool_active_order_release_application pa ON pa.qa_closure_review_id = nr.id"
                                + " AND pa.tenant_id = nr.tenant_id AND pa.deleted = 0"
                                + " JOIN system_users qu ON qu.id = nr.qa_user_id AND qu.tenant_id = nr.tenant_id"
                                + " AND qu.deleted = 0"
                                + " WHERE nr.id = mes_pro_edhr_work_task.review_source_id AND nr.deleted = 0"
                                + " AND nr.tenant_id = mes_pro_edhr_work_task.tenant_id"
                                + " AND nr.review_status = 'closed' AND nr.qa_user_id = {0}"
                                + " AND pa.id = mes_pro_edhr_work_task.business_scope_id"
                                + " AND pa.pqc_release_work_task_id = mes_pro_edhr_work_task.id"
                                + " AND nr.active_order_id = pa.active_order_id AND (nr.batch_execution_id IS NULL OR nr.batch_execution_id = pa.batch_execution_id)"
                                + " AND nr.work_order_id = pa.work_order_id AND pa.work_order_id = mes_pro_edhr_work_task.work_order_id"
                                + " AND (mes_pro_edhr_work_task.batch_execution_id IS NULL OR mes_pro_edhr_work_task.batch_execution_id = pa.batch_execution_id)"
                                + " AND pa.pqc_decision IS NULL AND pa.pqc_decided_by IS NULL AND pa.pqc_decided_at IS NULL"
                                + " AND nr.closed_at = mes_pro_edhr_work_task.completed_at"
                                + " AND CAST(pa.application_status AS BINARY) = CAST(mes_pro_edhr_work_task.reason AS BINARY)"
                                + " AND ((nr.disposition = 'rework' AND pa.application_status = 'NONCONFORMANCE_REWORK')"
                                + " OR (nr.disposition = 'void' AND pa.application_status = 'NONCONFORMANCE_VOID')))", userId))
                .or(actor -> actor
                        .eq(MesProEdhrWorkTaskDO::getTaskType, "RELEASE_APPROVE")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_TRANSACTION")
                        .eq(MesProEdhrWorkTaskDO::getStatus, MesProEdhrWorkTaskStatus.DONE)
                        .apply("EXISTS (SELECT 1 FROM mes_pro_edhr_release_transaction rt"
                                + " WHERE rt.id = mes_pro_edhr_work_task.business_scope_id"
                                + " AND rt.batch_execution_id = mes_pro_edhr_work_task.batch_execution_id"
                                + " AND rt.work_order_id = mes_pro_edhr_work_task.work_order_id"
                                + " AND rt.tenant_id = mes_pro_edhr_work_task.tenant_id"
                                + " AND rt.deleted = 0 AND rt.release_status = 'RELEASED'"
                                + " AND rt.approved_by = {0})", userId)));
        return wrapper;
    }

    private LambdaQueryWrapperX<MesProEdhrWorkTaskDO> excludeBatchStatusWrapper(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper,
            String batchStatusSql) {
        wrapper.and(query -> query
                .isNull(MesProEdhrWorkTaskDO::getBatchExecutionId)
                .or()
                .notInSql(MesProEdhrWorkTaskDO::getBatchExecutionId,
                        "SELECT id FROM mes_pro_edhr_batch_execution WHERE deleted = 0 AND status IN ("
                                + batchStatusSql + ")"));
        return wrapper;
    }

    private void applyProductionReleaseNodeTypeFilter(
            LambdaQueryWrapperX<MesProEdhrWorkTaskDO> wrapper, List<String> nodeTypes) {
        if (nodeTypes == null || nodeTypes.isEmpty()) {
            return;
        }
        List<String> requested = nodeTypes.stream().distinct().toList();
        if (requested.stream().anyMatch(nodeType -> !PRODUCTION_RELEASE_REPORT_NODE_TYPES.contains(nodeType))) {
            wrapper.apply("1 = 0");
            return;
        }
        String quotedNodeTypes = requested.stream()
                .map(nodeType -> "'" + nodeType + "'")
                .collect(java.util.stream.Collectors.joining(","));
        wrapper.inSql(MesProEdhrWorkTaskDO::getBatchTaskId,
                "SELECT id FROM mes_pro_edhr_batch_execution_task WHERE node_type IN (" + quotedNodeTypes + ")");
    }
}
