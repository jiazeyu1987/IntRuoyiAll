package cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import org.apache.ibatis.annotations.*;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MesActiveOrderHandoffTaskMapper extends BaseMapperX<MesActiveOrderHandoffTaskDO> {
    /** Completed tasks are evidence; only pending rows must match the live execution. */
    static String visibleHandoffSql() {
        return "(CAST(status AS BINARY) <> CAST('TODO' AS BINARY) OR " + MesHandoffExecutionScope.CURRENT_SQL + ")";
    }

    default boolean isCurrentTodo(Long tenant, Long taskId) {
        return selectCount(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getId, taskId)
                .eq(MesActiveOrderHandoffTaskDO::getStatus, "TODO")
                .apply(MesHandoffExecutionScope.CURRENT_SQL)) > 0;
    }

    @Select("SELECT h.* FROM mes_active_order_handoff_task h WHERE h.tenant_id=#{tenant} AND h.deleted=FALSE"
            + " AND h.status='TODO' AND h.notification_only=FALSE AND h.task_type IN ('QA_REVIEW','QA_DECISION_HANDOFF')"
            + " AND h.due_time IS NOT NULL AND h.due_time<=#{now} AND h.overdue_notified_at IS NULL"
            + " AND EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order ao WHERE ao.id=h.active_order_id"
            + " AND ao.tenant_id=h.tenant_id AND ao.deleted=FALSE AND ao.active_status='ACTIVE')"
            + " AND (h.task_type='QA_REVIEW' OR EXISTS (SELECT 1 FROM mes_pro_work_order w WHERE w.id=h.work_order_id"
            + " AND w.tenant_id=h.tenant_id AND w.deleted=FALSE AND w.temporary_frozen=FALSE))"
            + " ORDER BY h.due_time,h.id LIMIT #{limit} FOR UPDATE")
    List<MesActiveOrderHandoffTaskDO> due(@Param("tenant") Long tenant, @Param("now") LocalDateTime now, @Param("limit") int limit);
    @Update("UPDATE mes_active_order_handoff_task SET overdue_notified_at=#{now},update_time=#{now}"
            + " WHERE id=#{id} AND tenant_id=#{tenant} AND deleted=FALSE AND status='TODO' AND overdue_notified_at IS NULL")
    int markOverdueNotified(@Param("tenant") Long tenant,@Param("id") Long id,@Param("now") LocalDateTime now);
    default LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO> approvalCenterQuery(
            Long tenant, Long actor, boolean global, boolean done, String keyword) {
        var query = new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>();
        query.eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getDeleted, false)
                .apply("CAST(status AS BINARY) = CAST({0} AS BINARY)", done ? "DONE" : "TODO")
                .and(notification -> notification.isNull(MesActiveOrderHandoffTaskDO::getNotificationOnly)
                        .or().eq(MesActiveOrderHandoffTaskDO::getNotificationOnly, false));
        // Production and PQC reviews stay in their business workbenches; exclude before count/window.
        query.apply("COALESCE(CAST(task_type AS BINARY) NOT IN (CAST('PRODUCTION_REVIEW' AS BINARY), CAST('PQC_REVIEW' AS BINARY)), TRUE)");
        if (!done) {
            // 普通填报从业务菜单进入，已办记录仍可只读追溯。
            query.apply("CAST(task_type AS BINARY) NOT IN (CAST('QA_DECISION_HANDOFF' AS BINARY), "
                    + "CAST('PRODUCTION_HANDOFF' AS BINARY), CAST('PQC_HANDOFF' AS BINARY))");
            query.apply(MesHandoffExecutionScope.CURRENT_SQL);
        }
        if (!global) {
            query.apply("FIND_IN_SET({0}, candidate_user_snapshot) > 0", actor);
            if (done) query.eq(MesActiveOrderHandoffTaskDO::getCompletedBy, actor);
        }
        if (keyword != null && !keyword.isBlank()) {
            String labels = cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.TYPES.stream()
                    .sorted().map(type -> "WHEN '" + type + "' THEN '"
                            + cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.label(type) + "'")
                    .collect(java.util.stream.Collectors.joining(" "));
            // LOCATE treats %, _ and backslashes literally, just like the prior String.contains.
            query.apply("LOCATE(CAST({0} AS BINARY), CAST(CONCAT(CASE task_type " + labels
                    + " END, ' ', COALESCE(CAST(active_order_id AS CHAR), 'null'), ' ',"
                    + " COALESCE(CAST(work_order_id AS CHAR), 'null'), ' ', COALESCE(reason, 'null')) AS BINARY)) > 0",
                    keyword.trim());
        }
        return query;
    }

    default cn.iocoder.yudao.framework.common.pojo.PageResult<MesActiveOrderHandoffTaskDO> selectApprovalCenterPrefix(
            Long tenant, Long actor, boolean global, boolean done, String keyword, long limit, String listFilters) {
        return selectApprovalCenterWindow(tenant,actor,global,done,keyword,0,limit,listFilters);
    }

    default cn.iocoder.yudao.framework.common.pojo.PageResult<MesActiveOrderHandoffTaskDO> selectApprovalCenterWindow(
            Long tenant, Long actor, boolean global, boolean done, String keyword, long offset, long limit, String listFilters) {
        if (offset < 0 || limit < 0) throw new IllegalArgumentException("QUERY_WINDOW_RANGE_UNSUPPORTED");
        // A SQL CASE must not silently hide the corruption that label() previously rejected.
        var invalidType = approvalCenterQuery(tenant, actor, global, done, null);
        // Formal CI/PAD SPACE columns must retain the exact Java enum contract, including trailing spaces.
        var types = cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.TYPES
                .stream().sorted().toList();
        String binaryTypes = java.util.stream.IntStream.range(0, types.size())
                .mapToObj(i -> "CAST({" + i + "} AS BINARY)")
                .collect(java.util.stream.Collectors.joining(", "));
        invalidType.and(type -> type.isNull(MesActiveOrderHandoffTaskDO::getTaskType).or()
                .apply("CAST(task_type AS BINARY) NOT IN (" + binaryTypes + ")", types.toArray()));
        cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffContract.require(
                selectCount(invalidType) == 0, "未知交接类型");
        var countQuery=approvalCenterQuery(tenant, actor, global, done, keyword);
        cn.iocoder.yudao.module.mes.approval.MesHandoffApprovalListFilters.apply(listFilters,done,countQuery);
        long total = selectCount(countQuery);
        if (limit == 0 || total == 0) return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(List.of(), total);
        var query = approvalCenterQuery(tenant, actor, global, done, keyword);
        cn.iocoder.yudao.module.mes.approval.MesHandoffApprovalListFilters.apply(listFilters,done,query);
        String time = done ? "completed_at" : "create_time";
        query.last("ORDER BY " + time + " IS NULL ASC, " + time
                + " DESC, CAST(id AS BINARY) ASC LIMIT " + (offset==0?Long.toString(limit):offset+","+limit));
        return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(selectList(query), total);
    }

    default MesActiveOrderHandoffTaskDO lock(Long id) {
        return selectOne(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getId,id).last("FOR UPDATE"));
    }
    default MesActiveOrderHandoffTaskDO byIdentity(Long activeId,String type,String source,Long sourceId,Long roundId) {
        return selectOne(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId,activeId)
                .eq(MesActiveOrderHandoffTaskDO::getTaskType,type).eq(MesActiveOrderHandoffTaskDO::getSourceType,source)
                .eq(MesActiveOrderHandoffTaskDO::getSourceId,sourceId).eq(MesActiveOrderHandoffTaskDO::getRoundId,roundId));
    }
    /** 仅供本人更正使用，不给员工开放班长工作台或其他人的交接。 */
    default List<MesActiveOrderHandoffTaskDO> productionReturnsForSigner(Long tenant, Long signer, Long eventId) {
        return selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getTaskType, "PRODUCTION_REVIEW")
                .eq(MesActiveOrderHandoffTaskDO::getSourceType, "PROCESS_POOL_EVENT_REJECTED_REVIEW")
                .eq(eventId != null, MesActiveOrderHandoffTaskDO::getSourceId, eventId)
                .eq(MesActiveOrderHandoffTaskDO::getStatus, "TODO")
                .eq(MesActiveOrderHandoffTaskDO::getNotificationOnly, false)
                .apply(MesHandoffExecutionScope.CURRENT_SQL)
                .apply("""
                        EXISTS (SELECT 1 FROM mes_pro_process_pool_event e
                            WHERE e.id=mes_active_order_handoff_task.source_id AND e.deleted=0
                              AND e.tenant_id=mes_active_order_handoff_task.tenant_id
                              AND e.work_order_id=mes_active_order_handoff_task.work_order_id
                              AND e.route_process_id=mes_active_order_handoff_task.route_process_id
                              AND e.event_type='PRODUCTION_SUBMIT' AND e.actual_employee_id={0} AND e.signature_user_id={0})
                        """, signer));
    }

    default List<MesActiveOrderHandoffTaskDO> pendingProductionReturns(Long tenant, Long activeOrderId, Long routeProcessId) {
        return selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getActiveOrderId, activeOrderId)
                .eq(MesActiveOrderHandoffTaskDO::getRouteProcessId, routeProcessId)
                .eq(MesActiveOrderHandoffTaskDO::getStatus, "TODO")
                .eq(MesActiveOrderHandoffTaskDO::getNotificationOnly, false)
                .and(q -> q.eq(MesActiveOrderHandoffTaskDO::getTaskType, "PRODUCTION_REVIEW")
                        .eq(MesActiveOrderHandoffTaskDO::getSourceType, "PROCESS_POOL_EVENT_REJECTED_REVIEW")
                        .or(r -> r.eq(MesActiveOrderHandoffTaskDO::getTaskType, "PRODUCTION_RETURN")
                                .eq(MesActiveOrderHandoffTaskDO::getSourceType, "PROCESS_POOL_EVENT")))
                .apply(MesHandoffExecutionScope.CURRENT_SQL));
    }

    default List<MesActiveOrderHandoffTaskDO> own(Long tenant, Long actor) {
        return selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getDeleted, false)
                .apply("FIND_IN_SET({0},candidate_user_snapshot)>0", actor)
                .apply(visibleHandoffSql())
                .orderByDesc(MesActiveOrderHandoffTaskDO::getCreateTime, MesActiveOrderHandoffTaskDO::getId));
    }
    default List<MesActiveOrderHandoffTaskDO> ownHistory(Long tenant, Long actor) {
        return selectList(new LambdaQueryWrapperX<MesActiveOrderHandoffTaskDO>()
                .eq(MesActiveOrderHandoffTaskDO::getTenantId, tenant)
                .eq(MesActiveOrderHandoffTaskDO::getDeleted, false)
                .apply("FIND_IN_SET({0},candidate_user_snapshot)>0", actor)
                .and(q -> q.in(MesActiveOrderHandoffTaskDO::getStatus, "DONE", "CANCELED")
                        .or().eq(MesActiveOrderHandoffTaskDO::getNotificationOnly, true)
                        .or().apply("status='TODO' AND NOT " + MesHandoffExecutionScope.CURRENT_SQL))
                .orderByDesc(MesActiveOrderHandoffTaskDO::getCreateTime, MesActiveOrderHandoffTaskDO::getId));
    }
    @Update("UPDATE mes_active_order_handoff_task SET status='TODO',completed_by=NULL,completion_source_id=NULL,completed_at=NULL,row_version=row_version+1,update_time=NOW() WHERE tenant_id=#{tenant} AND id=#{id} AND row_version=#{version} AND status='CANCELED' AND task_type='PQC_HANDOFF' AND deleted=FALSE")
    int reopen(@Param("tenant") Long tenant,@Param("id") Long id,@Param("version") Integer version);
    @Update("""
            UPDATE mes_active_order_handoff_task SET status='TODO', completed_by=NULL,
                completion_source_id=NULL, completed_at=NULL, row_version=row_version+1, update_time=NOW()
            WHERE tenant_id=#{tenant} AND id=#{id} AND row_version=#{version} AND status='CANCELED'
              AND completion_source_id=#{receipt} AND deleted=FALSE
            """)
    int resumeAfterWithdrawal(@Param("tenant") Long tenant, @Param("id") Long id,
                              @Param("version") Integer version, @Param("receipt") Long receipt);

    @Update("UPDATE mes_active_order_handoff_task SET status=#{status},completed_by=#{actor},completion_source_id=#{source},completed_at=#{at},row_version=row_version+1,update_time=#{at} WHERE tenant_id=#{tenant} AND id=#{id} AND row_version=#{version} AND status='TODO' AND deleted=FALSE")
    int close(@Param("tenant") Long tenant,@Param("id") Long id,@Param("version") Integer version,
              @Param("status") String status,@Param("actor") Long actor,@Param("source") Long source,@Param("at") LocalDateTime at);
}
