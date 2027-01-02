package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Mapper
public interface MesPqcInspectionTaskMapper extends BaseMapperX<MesPqcInspectionTaskDO> {

    // 除加入日首批任务外，只纳入明确登记了当日产量的首检、巡检。
    // 历史补录可能倒填日期，不能按日期排序猜测；历史追溯仍使用未限定批次的查询。
    String INITIAL_TASK_SCOPE_SQL = """
            (%1$s.superseded = 0 AND %1$s.inspection_group_no = 1
              AND %1$s.round_no = 1
              AND (%1$s.business_date = DATE(ao.joined_at)
                   OR (%1$s.daily_production_quantity IS NOT NULL AND %1$s.daily_production_quantity > 0
                       AND %1$s.inspection_type IN ('FIRST','PATROL'))))
            """;

    // 工作台计数、分页和整组复核使用同一首次任务定义，不以复核轮次代替检验轮次。
    String INITIAL_REVIEW_TASK_SCOPE_SQL = INITIAL_TASK_SCOPE_SQL.formatted("review_task");

    private static LambdaQueryWrapperX<MesPqcInspectionTaskDO> initialTaskQuery() {
        var query = new LambdaQueryWrapperX<MesPqcInspectionTaskDO>();
        query.exists("""
                SELECT 1 FROM mes_pro_process_pool_active_order ao
                WHERE ao.id = mes_pqc_inspection_task.active_order_id
                  AND ao.tenant_id = mes_pqc_inspection_task.tenant_id AND ao.deleted = 0
                  AND """ + INITIAL_TASK_SCOPE_SQL.formatted("mes_pqc_inspection_task"));
        return query;
    }

    default List<MesPqcInspectionTaskDO> selectInitialListByActiveOrderId(Long activeOrderId) {
        return selectList(initialTaskQuery().eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType, MesPqcInspectionTaskDO::getId));
    }

    default List<MesPqcInspectionTaskDO> selectInitialListByActiveOrderIdForUpdate(Long activeOrderId) {
        return selectList(initialTaskQuery().eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcInspectionTaskDO::getId).last("FOR UPDATE"));
    }

    default List<MesPqcInspectionTaskDO> selectEffectiveListByActiveOrderId(Long activeOrderId) {
        return selectInitialListByActiveOrderId(activeOrderId).stream()
                .filter(task -> !"CANCELLED".equals(task.getTaskStatus())).toList();
    }

    default List<MesPqcInspectionTaskDO> selectEffectiveListByActiveOrderIdForUpdate(Long activeOrderId) {
        return selectInitialListByActiveOrderIdForUpdate(activeOrderId).stream()
                .filter(task -> !"CANCELLED".equals(task.getTaskStatus())).toList();
    }

    default MesPqcInspectionTaskDO selectInitialByIdForUpdate(Long id) {
        return selectOne(initialTaskQuery().eq(MesPqcInspectionTaskDO::getId, id).last("FOR UPDATE"));
    }

    default MesPqcInspectionTaskDO selectByIdForUpdate(Long id) {
        if (id == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getId, id)
                .last("FOR UPDATE"));
    }

    default MesPqcInspectionTaskDO selectPendingByActiveOrderProcess(Long activeOrderId, Long routeProcessId,
                                                                     Long processId) {
        return selectOne(initialTaskQuery()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getRouteProcessId, routeProcessId)
                .eq(MesPqcInspectionTaskDO::getProcessId, processId)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, "PENDING")
                .orderByAsc(MesPqcInspectionTaskDO::getBusinessDate)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType)
                .orderByAsc(MesPqcInspectionTaskDO::getRoundNo)
                .last("LIMIT 1"));
    }

    default List<MesPqcInspectionTaskDO> selectListByActiveOrderId(Long activeOrderId) {
        return selectList(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcInspectionTaskDO::getBusinessDate)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType)
                .orderByAsc(MesPqcInspectionTaskDO::getRoundNo)
                .orderByAsc(MesPqcInspectionTaskDO::getId));
    }

    default List<MesPqcInspectionTaskDO> selectInitialListByActiveOrderIds(Collection<Long> activeOrderIds) {
        if (activeOrderIds == null || activeOrderIds.isEmpty()) {
            return List.of();
        }
        return selectList(initialTaskQuery()
                .in(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderIds)
                .orderByAsc(MesPqcInspectionTaskDO::getActiveOrderId)
                .orderByAsc(MesPqcInspectionTaskDO::getBusinessDate)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType)
                .orderByAsc(MesPqcInspectionTaskDO::getRoundNo)
                .orderByAsc(MesPqcInspectionTaskDO::getId));
    }

    default List<MesPqcInspectionTaskDO> selectListByActiveOrderIdForUpdate(Long activeOrderId) {
        if (activeOrderId == null) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcInspectionTaskDO::getId)
                .last("FOR UPDATE"));
    }

    default List<MesPqcInspectionTaskDO> selectListByActiveOrderIdsAndStatuses(
            Collection<Long> activeOrderIds, Collection<String> taskStatuses) {
        if (activeOrderIds == null || activeOrderIds.isEmpty()
                || taskStatuses == null || taskStatuses.isEmpty()) {
            return List.of();
        }
        return selectList(initialTaskQuery()
                .in(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderIds)
                .in(MesPqcInspectionTaskDO::getTaskStatus, taskStatuses)
                .orderByAsc(MesPqcInspectionTaskDO::getBusinessDate)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType)
                .orderByAsc(MesPqcInspectionTaskDO::getRoundNo)
                .orderByAsc(MesPqcInspectionTaskDO::getId));
    }

    default Set<Long> selectActiveOrderIdsByTaskStatus(Collection<Long> activeOrderIds, String taskStatus) {
        if (activeOrderIds == null || activeOrderIds.isEmpty()) {
            return Set.of();
        }
        return selectList(initialTaskQuery()
                .in(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderIds)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, taskStatus))
                .stream()
                .map(MesPqcInspectionTaskDO::getActiveOrderId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    default Long selectCountByRegulationVersionIds(Collection<Long> regulationVersionIds) {
        if (regulationVersionIds == null || regulationVersionIds.isEmpty()) {
            return 0L;
        }
        return selectCount(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .in(MesPqcInspectionTaskDO::getRegulationVersionId, regulationVersionIds));
    }

    default MesPqcInspectionTaskDO selectByIdentity(Long activeOrderId, Long routeProcessId,
                                                    String inspectionType, LocalDate businessDate,
                                                    String shiftCode, Integer roundNo) {
        return selectOne(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getRouteProcessId, routeProcessId)
                .eq(MesPqcInspectionTaskDO::getInspectionType, inspectionType)
                .eq(MesPqcInspectionTaskDO::getBusinessDate, businessDate)
                .eq(MesPqcInspectionTaskDO::getShiftCode, shiftCode)
                .eq(MesPqcInspectionTaskDO::getRoundNo, roundNo));
    }

    default MesPqcInspectionTaskDO selectByQaIdentity(Long activeOrderId, Long routeProcessId, Long processId,
                                                      Long regulationVersionId,
                                                      Long qaProcessId, String qaItemCode,
                                                      String inspectionRuleKey,
                                                      String inspectionType,
                                                      LocalDate businessDate,
                                                      String shiftCode,
                                                      Integer roundNo) {
        return selectOne(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getInspectionGroupNo, 1)
                .eq(MesPqcInspectionTaskDO::getRegulationVersionId, regulationVersionId)
                .eq(MesPqcInspectionTaskDO::getQaProcessId, qaProcessId)
                .eq(MesPqcInspectionTaskDO::getQaItemCode, qaItemCode)
                .eq(MesPqcInspectionTaskDO::getInspectionRuleKey, inspectionRuleKey)
                .eq(MesPqcInspectionTaskDO::getInspectionType, inspectionType)
                .eq(MesPqcInspectionTaskDO::getBusinessDate, businessDate)
                .eq(MesPqcInspectionTaskDO::getShiftCode, shiftCode)
                .eq(MesPqcInspectionTaskDO::getRoundNo, roundNo));
    }

    default MesPqcInspectionTaskDO selectPendingByQaOverlayIdentity(Long activeOrderId, Long regulationVersionId,
                                                                    Long qaProcessId, String inspectionRuleKey) {
        return selectOne(initialTaskQuery()
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getRegulationVersionId, regulationVersionId)
                .eq(MesPqcInspectionTaskDO::getQaProcessId, qaProcessId)
                .eq(MesPqcInspectionTaskDO::getInspectionRuleKey, inspectionRuleKey)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .orderByAsc(MesPqcInspectionTaskDO::getBusinessDate)
                .orderByAsc(MesPqcInspectionTaskDO::getInspectionType)
                .orderByAsc(MesPqcInspectionTaskDO::getShiftCode)
                .orderByAsc(MesPqcInspectionTaskDO::getRoundNo)
                .orderByAsc(MesPqcInspectionTaskDO::getId)
                .last("LIMIT 1"));
    }

    default MesPqcInspectionTaskDO selectLatestSubmittedForWorkOrder(Long workOrderId) {
        return selectOne(initialTaskQuery()
                .eq(MesPqcInspectionTaskDO::getWorkOrderId, workOrderId)
                .isNotNull(MesPqcInspectionTaskDO::getSubmittedEventId)
                .orderByDesc(MesPqcInspectionTaskDO::getSubmittedEventId)
                .last("LIMIT 1"));
    }

    default int updateDraftPatrolItemQuantities(Long id, Long activeOrderId, String draftJson) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getDraftInspectionItemQuantityJson, draftJson)
                .eq(MesPqcInspectionTaskDO::getId, id)
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getInspectionType, "PATROL")
                .eq(MesPqcInspectionTaskDO::getTaskStatus, MesPqcInspectionTaskDO.TASK_STATUS_PENDING));
    }

    default int updateReturnedPatrolItemQuantities(Long id, Long activeOrderId, Long eventId, String draftJson) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getDraftInspectionItemQuantityJson, draftJson)
                .eq(MesPqcInspectionTaskDO::getId, id)
                .eq(MesPqcInspectionTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesPqcInspectionTaskDO::getInspectionType, "PATROL")
                .eq(MesPqcInspectionTaskDO::getTaskStatus, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                .eq(MesPqcInspectionTaskDO::getSubmittedEventId, eventId));
    }

    default int updateSubmittedIfPending(Long id, Integer actualInspectionQuantity,
                                         String submittedContentHash,
                                         String pendingStatus, String submittedStatus) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getActualInspectionQuantity, actualInspectionQuantity)
                .set(MesPqcInspectionTaskDO::getSubmittedContentHash, submittedContentHash)
                .set(MesPqcInspectionTaskDO::getDraftInspectionItemQuantityJson, null)
                .set(MesPqcInspectionTaskDO::getTaskStatus, submittedStatus)
                .eq(MesPqcInspectionTaskDO::getId, id)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, pendingStatus));
    }

    default int updateSubmittedEventId(Long id, Long submittedEventId) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getSubmittedEventId, submittedEventId)
                .eq(MesPqcInspectionTaskDO::getId, id)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED)
                .isNull(MesPqcInspectionTaskDO::getSubmittedEventId));
    }

    default MesPqcInspectionTaskDO selectBySubmittedEventId(Long submittedEventId) {
        if (submittedEventId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesPqcInspectionTaskDO>()
                .eq(MesPqcInspectionTaskDO::getSubmittedEventId, submittedEventId));
    }

    default int updateConfirmedIfSubmitted(Long id, String submittedStatus, String confirmedStatus) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getTaskStatus, confirmedStatus)
                .eq(MesPqcInspectionTaskDO::getId, id)
                .eq(MesPqcInspectionTaskDO::getTaskStatus, submittedStatus));
    }

    default int updateSimulationMetadata(Long id, Boolean simulated, String simulationStage,
                                         String simulationRunId) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getSimulated, simulated)
                .set(MesPqcInspectionTaskDO::getSimulationStage, simulationStage)
                .set(MesPqcInspectionTaskDO::getSimulationRunId, simulationRunId)
                .eq(MesPqcInspectionTaskDO::getId, id));
    }

    default int resetForStage1Rerun(Long id, String simulationStage, String simulationRunId) {
        return update(null, new LambdaUpdateWrapper<MesPqcInspectionTaskDO>()
                .set(MesPqcInspectionTaskDO::getActualInspectionQuantity, null)
                .set(MesPqcInspectionTaskDO::getSubmittedContentHash, null)
                .set(MesPqcInspectionTaskDO::getSubmittedEventId, null)
                .set(MesPqcInspectionTaskDO::getTaskStatus, MesPqcInspectionTaskDO.TASK_STATUS_PENDING)
                .set(MesPqcInspectionTaskDO::getSimulated, Boolean.TRUE)
                .set(MesPqcInspectionTaskDO::getSimulationStage, simulationStage)
                .set(MesPqcInspectionTaskDO::getSimulationRunId, simulationRunId)
                .eq(MesPqcInspectionTaskDO::getId, id));
    }

    default int deleteByActiveOrderId(Long activeOrderId) {
        return activeOrderId == null ? 0 : physicalDeleteByActiveOrderId(activeOrderId);
    }

    @Delete("DELETE FROM mes_pqc_inspection_task WHERE active_order_id = #{activeOrderId}")
    int physicalDeleteByActiveOrderId(@Param("activeOrderId") Long activeOrderId);
}
