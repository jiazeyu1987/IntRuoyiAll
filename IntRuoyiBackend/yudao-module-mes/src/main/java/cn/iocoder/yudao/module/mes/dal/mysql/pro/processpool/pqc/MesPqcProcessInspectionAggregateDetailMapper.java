package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collections;
import java.util.List;

@Mapper
public interface MesPqcProcessInspectionAggregateDetailMapper
        extends BaseMapperX<MesPqcProcessInspectionAggregateDetailDO> {

    default List<MesPqcProcessInspectionAggregateDetailDO> selectListByEventId(Long eventId) {
        if (eventId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesPqcProcessInspectionAggregateDetailDO>()
                .eq(MesPqcProcessInspectionAggregateDetailDO::getEventId, eventId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getSampleNo)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getId));
    }

    default int deleteByEventId(Long eventId) {
        if (eventId == null) {
            return 0;
        }
        return delete(new LambdaQueryWrapperX<MesPqcProcessInspectionAggregateDetailDO>()
                .eq(MesPqcProcessInspectionAggregateDetailDO::getEventId, eventId));
    }

    /** 只排除能关联到历史追加任务的明细；无法关联任务的孤立明细仍由完工校验拦截。 */
    default List<MesPqcProcessInspectionAggregateDetailDO> selectInitialDetails(Long activeOrderId, boolean forUpdate) {
        var query = new LambdaQueryWrapperX<MesPqcProcessInspectionAggregateDetailDO>();
        query.eq(MesPqcProcessInspectionAggregateDetailDO::getActiveOrderId, activeOrderId)
                .notExists("""
                        SELECT 1 FROM mes_pqc_inspection_task t
                        JOIN mes_pro_process_pool_active_order ao ON ao.id = t.active_order_id
                          AND ao.tenant_id = t.tenant_id AND ao.deleted = 0
                        WHERE t.id = mes_pqc_process_inspection_aggregate_detail.pqc_task_id
                          AND ao.id = mes_pqc_process_inspection_aggregate_detail.active_order_id
                          AND ao.tenant_id = mes_pqc_process_inspection_aggregate_detail.tenant_id
                          AND t.deleted = 0 AND NOT """ + MesPqcInspectionTaskMapper.INITIAL_TASK_SCOPE_SQL.formatted("t"))
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getRouteProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getSampleNo)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getId)
                .last(forUpdate, "FOR UPDATE");
        return selectList(query);
    }

    default List<MesPqcProcessInspectionAggregateDetailDO> selectListByActiveOrderId(Long activeOrderId) {
        if (activeOrderId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesPqcProcessInspectionAggregateDetailDO>()
                .eq(MesPqcProcessInspectionAggregateDetailDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getRouteProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getSampleNo)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getId));
    }

    default List<MesPqcProcessInspectionAggregateDetailDO> selectListByActiveOrderIdForUpdate(Long activeOrderId) {
        if (activeOrderId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesPqcProcessInspectionAggregateDetailDO>()
                .eq(MesPqcProcessInspectionAggregateDetailDO::getActiveOrderId, activeOrderId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getRouteProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getProcessId)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getSampleNo)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getItemCode)
                .orderByAsc(MesPqcProcessInspectionAggregateDetailDO::getId)
                .last("FOR UPDATE"));
    }

    default int deleteByActiveOrderId(Long activeOrderId) {
        return activeOrderId == null ? 0 : physicalDeleteByActiveOrderId(activeOrderId);
    }

    @Delete("DELETE FROM mes_pqc_process_inspection_aggregate_detail WHERE active_order_id = #{activeOrderId}")
    int physicalDeleteByActiveOrderId(@Param("activeOrderId") Long activeOrderId);
}
