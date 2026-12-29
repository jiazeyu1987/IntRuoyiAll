package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MesProcessPoolActiveOrderDetailReadMapper {

    List<MesTeamLeaderActiveOrderDetailReadDO> selectByActiveOrderId(
            @Param("activeOrderId") Long activeOrderId);

    // Only authorized historical REWORKED source detail uses this explicit tenant-bound projection.
    List<MesTeamLeaderActiveOrderDetailReadDO> selectArchivedReworkByActiveOrderId(
            @Param("activeOrderId") Long activeOrderId, @Param("archivedTenantId") Long archivedTenantId);

    // Trace only: a rejection supersedes CURRENT allocations, not the employee's selected order.
    @Select("""
            SELECT e.id, e.tenant_id, e.work_order_id, e.route_id, e.route_process_id, e.process_id,
                   e.event_type, e.template_type, e.simulated, e.actual_employee_id, e.server_submit_time,
                   e.signature_id, e.signature_snapshot, e.raw_payload, e.pool_id, e.feedback_source_id,
                   e.signature_user_id, e.simulation_stage, e.simulation_run_id
            FROM mes_pro_process_pool_event e
            WHERE e.tenant_id = #{tenantId} AND e.work_order_id = #{workOrderId} AND e.route_id = #{routeId}
              AND e.event_type = 'PRODUCTION_SUBMIT' AND e.deleted = 0 AND e.simulated = 0
              AND JSON_UNQUOTE(JSON_EXTRACT(e.raw_payload, '$.activeOrderId')) = CAST(#{activeOrderId} AS CHAR(32))
              AND EXISTS (SELECT 1 FROM mes_pro_process_pool_submission_review r
                          WHERE r.tenant_id = e.tenant_id AND r.event_id = e.id AND r.deleted = 0
                            AND r.leader_type = 'PRODUCTION' AND r.review_status = 'REJECTED' AND r.simulated = 0)
            """)
    List<MesProProcessPoolEventDO> selectRejectedProductionTrace(@Param("tenantId") Long tenantId,
            @Param("activeOrderId") Long activeOrderId, @Param("workOrderId") Long workOrderId,
            @Param("routeId") Long routeId);

    List<MesTeamLeaderActiveOrderEventPartyReadDO> selectEventPartiesByEventIds(
            @Param("eventIds") List<Long> eventIds);
}
