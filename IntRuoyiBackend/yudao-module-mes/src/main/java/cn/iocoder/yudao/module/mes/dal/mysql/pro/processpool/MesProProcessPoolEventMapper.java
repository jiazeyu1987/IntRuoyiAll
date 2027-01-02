package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface MesProProcessPoolEventMapper extends BaseMapperX<MesProProcessPoolEventDO> {

    @org.apache.ibatis.annotations.Select("SELECT " + MesPqcSubmissionTimeSql.RESUBMITTED_AT + """
            FROM mes_pro_process_pool_event pool_event
            WHERE pool_event.id = #{id} AND pool_event.tenant_id = #{tenantId}
              AND pool_event.event_type = 'PQC_INSPECTION' AND pool_event.deleted = 0
            """)
    java.time.LocalDateTime selectPqcResubmittedAt(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @org.apache.ibatis.annotations.Update("""
            UPDATE mes_pro_process_pool_event e SET deleted = 1, updater = #{userId}, update_time = NOW()
            WHERE e.id = #{id} AND e.tenant_id = #{tenantId} AND e.deleted = 0
              AND e.event_type = 'PRODUCTION_SUBMIT'
              AND NOT EXISTS (
                SELECT 1 FROM mes_pro_process_pool_active_order o
                WHERE o.tenant_id = e.tenant_id AND o.deleted = 0 AND o.active_status = 'ACTIVE'
                  AND (o.work_order_id = e.work_order_id
                    OR CAST(o.id AS CHAR) = JSON_UNQUOTE(JSON_EXTRACT(e.raw_payload, '$.activeOrderId'))
                    OR EXISTS (SELECT 1 FROM mes_pro_process_pool_report_allocation a
                      WHERE a.tenant_id = e.tenant_id AND a.event_id = e.id
                        AND a.active_order_id = o.id AND a.deleted = 0)))
            """)
    int deleteOrphanSubmission(@Param("id") Long id, @Param("tenantId") Long tenantId,
                               @Param("userId") Long userId);

    /** Includes unreviewed submissions and historical allocations; review status cannot erase reporting evidence. */
    @org.apache.ibatis.annotations.Select("""
            SELECT EXISTS (
                SELECT 1 FROM mes_pro_process_pool_event e
                WHERE e.tenant_id = #{tenantId} AND e.deleted = 0 AND e.event_type IN ('PRODUCTION_SUBMIT', 'INTERNAL_SUBMIT')
                  AND (JSON_UNQUOTE(JSON_EXTRACT(e.raw_payload, '$.activeOrderId')) = CAST(#{activeOrderId} AS CHAR(32))
                    OR EXISTS (
                        SELECT 1 FROM mes_pro_process_pool_report_allocation a
                        WHERE a.event_id = e.id AND a.tenant_id = e.tenant_id AND a.deleted = 0
                          AND a.active_order_id = #{activeOrderId}
                    ))
            )
            """)
    boolean existsProductionReportByActiveOrder(@Param("tenantId") Long tenantId,
                                                @Param("activeOrderId") Long activeOrderId);

    /** The dedicated index is required: never scan unrelated event rows under FOR UPDATE. */
    @org.apache.ibatis.annotations.Select("""
            SELECT * FROM mes_pro_process_pool_event FORCE INDEX (idx_pqc_review_group)
            WHERE tenant_id = #{tenantId} AND event_type = 'PQC_INSPECTION' AND deleted = 0
              AND pqc_submission_group_hash = SHA2(#{groupId}, 256)
              AND JSON_UNQUOTE(JSON_EXTRACT(raw_payload, '$.pqcSubmissionGroupId')) = #{groupId}
            ORDER BY id FOR UPDATE
            """)
    List<MesProProcessPoolEventDO> selectPqcReviewGroupForUpdate(@Param("tenantId") Long tenantId,
                                                              @Param("groupId") String groupId);

    default List<MesProProcessPoolEventDO> selectFormalProductionByFeedbackIds(Long tenantId,
                                                                            Collection<Long> feedbackIds) {
        if (feedbackIds.isEmpty()) return Collections.emptyList();
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getTenantId, tenantId)
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceType, "MES_PRO_FEEDBACK")
                .in(MesProProcessPoolEventDO::getFeedbackSourceId, feedbackIds));
    }

    default boolean existsInternalFeedback(Long tenantId, Long feedbackId) {
        return exists(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getTenantId, tenantId)
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceType, "MES_PRO_FEEDBACK")
                .eq(MesProProcessPoolEventDO::getFeedbackSourceId, feedbackId));
    }

    default List<MesProProcessPoolEventDO> selectFormalProductionByEventIds(Long tenantId, Collection<Long> eventIds) {
        if (eventIds.isEmpty()) return Collections.emptyList();
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getTenantId, tenantId)
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceType, "MES_PRO_FEEDBACK")
                .in(MesProProcessPoolEventDO::getId, eventIds));
    }

    /** Completion already holds target allocation locks; never wait on the event-first writer chain. */
    default MesProProcessPoolEventDO selectByIdForUpdateNowait(Long id) {
        java.util.Objects.requireNonNull(id, "production freeze event id");
        return selectOne(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getId, id).last("FOR UPDATE NOWAIT"));
    }

    default List<MesProProcessPoolEventDO> selectInternalSubmissions(Long activeOrderId, Long workOrderId, Long routeId) {
        return selectInternalSubmissions(activeOrderId, workOrderId, routeId, false);
    }

    default List<MesProProcessPoolEventDO> selectInternalSubmissions(Long activeOrderId, Long workOrderId,
                                                                     Long routeId, boolean lock) {
        var query = new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getWorkOrderId, workOrderId)
                .eq(MesProProcessPoolEventDO::getRouteId, routeId)
                .in(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT,
                        MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .apply("JSON_UNQUOTE(JSON_EXTRACT(raw_payload, '$.activeOrderId')) = {0}", activeOrderId.toString())
                .apply("JSON_EXTRACT(raw_payload, '$.internalProcess') IS NOT NULL")
                .orderByAsc(MesProProcessPoolEventDO::getServerSubmitTime, MesProProcessPoolEventDO::getId);
        if (lock) query.last("FOR UPDATE");
        return selectList(query);
    }

    default MesProProcessPoolEventDO selectSubmitByIdempotency(MesProProcessPoolEventDO event) {
        if (event == null || event.getEventIdempotencyKey() == null) {
            return null;
        }
        var query = new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .in(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT,
                        MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT)
                .eq(MesProProcessPoolEventDO::getRouteId, event.getRouteId())
                .eq(MesProProcessPoolEventDO::getRouteProcessId, event.getRouteProcessId())
                .eq(MesProProcessPoolEventDO::getProcessId, event.getProcessId())
                .eq(MesProProcessPoolEventDO::getActualEmployeeId, event.getActualEmployeeId())
                .eq(MesProProcessPoolEventDO::getDeviceAccountId, event.getDeviceAccountId())
                .eq(MesProProcessPoolEventDO::getWorkstationId, event.getWorkstationId())
                .eq(MesProProcessPoolEventDO::getEventIdempotencyKey, event.getEventIdempotencyKey());
        if (event.getWorkOrderId() == null) {
            query.isNull(MesProProcessPoolEventDO::getWorkOrderId);
        } else {
            query.eq(MesProProcessPoolEventDO::getWorkOrderId, event.getWorkOrderId());
        }
        if (event.getDeviceId() == null) {
            query.isNull(MesProProcessPoolEventDO::getDeviceId);
        } else {
            query.eq(MesProProcessPoolEventDO::getDeviceId, event.getDeviceId());
        }
        return selectOne(query);
    }

    default MesProProcessPoolEventDO selectPqcByIdempotency(MesProProcessPoolEventDO event) {
        if (event == null || event.getEventIdempotencyKey() == null) {
            return null;
        }
        LambdaQueryWrapperX<MesProProcessPoolEventDO> query = new LambdaQueryWrapperX<>();
        query.eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION);
        query.eq(MesProProcessPoolEventDO::getWorkOrderId, event.getWorkOrderId());
        query.eq(MesProProcessPoolEventDO::getRouteId, event.getRouteId());
        query.eq(MesProProcessPoolEventDO::getQaProcessId, event.getQaProcessId());
        query.isNull(MesProProcessPoolEventDO::getRouteProcessId);
        query.isNull(MesProProcessPoolEventDO::getProcessId);
        query.eq(MesProProcessPoolEventDO::getActualEmployeeId, event.getActualEmployeeId());
        query.eq(MesProProcessPoolEventDO::getFeedbackSourceType, event.getFeedbackSourceType());
        query.eq(MesProProcessPoolEventDO::getFeedbackSourceId, event.getFeedbackSourceId());
        query.eq(MesProProcessPoolEventDO::getEventIdempotencyKey, event.getEventIdempotencyKey());
        if (event.getDeviceAccountId() == null) {
            query.isNull(MesProProcessPoolEventDO::getDeviceAccountId);
        } else {
            query.eq(MesProProcessPoolEventDO::getDeviceAccountId, event.getDeviceAccountId());
        }
        if (event.getDeviceId() == null) {
            query.isNull(MesProProcessPoolEventDO::getDeviceId);
        } else {
            query.eq(MesProProcessPoolEventDO::getDeviceId, event.getDeviceId());
        }
        if (event.getWorkstationId() == null) {
            query.isNull(MesProProcessPoolEventDO::getWorkstationId);
        } else {
            query.eq(MesProProcessPoolEventDO::getWorkstationId, event.getWorkstationId());
        }
        return selectOne(query);
    }

    default MesProProcessPoolEventDO selectByIdForUpdate(Long id) {
        if (id == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getId, id)
                .last("FOR UPDATE"));
    }

    default int deleteActiveOrderRuntimeEventsByIds(Collection<Long> eventIds) {
        return eventIds == null || eventIds.isEmpty() ? 0 : physicalDeleteActiveOrderRuntimeEventsByIds(eventIds);
    }

    @Delete({
            "<script>",
            "DELETE FROM mes_pro_process_pool_event WHERE id IN",
            "<foreach collection='eventIds' item='eventId' open='(' separator=',' close=')'>#{eventId}</foreach>",
            "</script>"
    })
    int physicalDeleteActiveOrderRuntimeEventsByIds(@Param("eventIds") Collection<Long> eventIds);

    default MesProProcessPoolEventDO selectBySignatureId(Long signatureId) {
        return selectOne(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .apply("checked_signature_id = {0}", signatureId)
                .orderByAsc(MesProProcessPoolEventDO::getId)
                .last("LIMIT 1"));
    }

    default MesProProcessPoolEventDO selectLatestPqcByTaskId(String feedbackSourceType, Long pqcTaskId) {
        if (feedbackSourceType == null || pqcTaskId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceType, feedbackSourceType)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceId, pqcTaskId)
                .orderByDesc(MesProProcessPoolEventDO::getId)
                .last("LIMIT 1"));
    }

    default List<MesProProcessPoolEventDO> selectListPqcByTaskId(String feedbackSourceType, Long pqcTaskId) {
        if (feedbackSourceType == null || pqcTaskId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceType, feedbackSourceType)
                .eq(MesProProcessPoolEventDO::getFeedbackSourceId, pqcTaskId)
                .orderByAsc(MesProProcessPoolEventDO::getId));
    }

    default List<MesProProcessPoolEventDO> selectProductionSubmitsByWorkOrderAndRoute(Long workOrderId,
                                                                                     Long routeId) {
        if (workOrderId == null || routeId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eq(MesProProcessPoolEventDO::getWorkOrderId, workOrderId)
                .eq(MesProProcessPoolEventDO::getRouteId, routeId)
                .orderByDesc(MesProProcessPoolEventDO::getServerSubmitTime)
                .orderByDesc(MesProProcessPoolEventDO::getId));
    }

    default List<MesProProcessPoolEventDO> selectProductionSubmitsByWorkOrderIdsAndRouteIds(
            Collection<Long> workOrderIds, Collection<Long> routeIds) {
        if (workOrderIds == null || workOrderIds.isEmpty() || routeIds == null || routeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .in(MesProProcessPoolEventDO::getWorkOrderId, workOrderIds)
                .in(MesProProcessPoolEventDO::getRouteId, routeIds)
                .orderByAsc(MesProProcessPoolEventDO::getWorkOrderId)
                .orderByAsc(MesProProcessPoolEventDO::getRouteId)
                .orderByAsc(MesProProcessPoolEventDO::getId));
    }

    default List<MesProProcessPoolEventDO> selectProductionSubmitsByWorkOrderAndRouteForUpdate(Long workOrderId,
                                                                                               Long routeId) {
        if (workOrderId == null || routeId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eq(MesProProcessPoolEventDO::getWorkOrderId, workOrderId)
                .eq(MesProProcessPoolEventDO::getRouteId, routeId)
                .orderByDesc(MesProProcessPoolEventDO::getServerSubmitTime)
                .orderByDesc(MesProProcessPoolEventDO::getId)
                .last("FOR UPDATE"));
    }

    default List<MesProProcessPoolEventDO> selectProductionSubmitsByIdsForUpdate(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .in(MesProProcessPoolEventDO::getId, eventIds)
                .orderByDesc(MesProProcessPoolEventDO::getServerSubmitTime)
                .orderByDesc(MesProProcessPoolEventDO::getId)
                .last("FOR UPDATE"));
    }

    record CompletionTime(Long eventId, java.time.LocalDateTime completedAt, java.time.LocalDateTime signedAt) {}

    /** 只查当前订单已取到的正式提交事件，按签名归属读取实际完成时间。 */
    @org.apache.ibatis.annotations.Select("""
            <script>
            SELECT pool_event.id AS event_id,
            """ + "<![CDATA[" + MesPqcSubmissionTimeSql.COMPLETED_AT + "]]>" + """
                AS completed_at,
            """ + "<![CDATA[" + MesPqcSubmissionTimeSql.SIGNED_AT + "]]>" + """
                AS signed_at
            FROM mes_pro_process_pool_event pool_event
            JOIN mes_batch_signature_fact s ON s.id = pool_event.signature_id AND s.tenant_id = pool_event.tenant_id
                AND s.actor_id = pool_event.actual_employee_id
                AND ((pool_event.event_type = 'PRODUCTION_SUBMIT' AND s.action_type = 'PRODUCTION_SUBMIT')
                  OR (pool_event.event_type = 'PQC_INSPECTION' AND s.action_type = 'PQC_SUBMIT'))
            WHERE pool_event.deleted = 0 AND pool_event.simulated = 0
              AND pool_event.id IN
              <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<CompletionTime> selectCompletionTimes(@Param("ids") Collection<Long> eventIds);

    record ReportDay(Long eventId, java.time.LocalDate productionDate) {}

    @org.apache.ibatis.annotations.Select("""
            <script>
            SELECT e.id AS eventId,
            """ + "DATE(" + MesPqcSubmissionTimeSql.ORIGINAL_COMPLETED_AT + ") AS productionDate " + """
            FROM mes_pro_process_pool_event e
            JOIN mes_batch_signature_fact s ON s.id = e.signature_id AND s.tenant_id = e.tenant_id
                 AND s.actor_id = e.actual_employee_id AND s.action_type = 'PRODUCTION_SUBMIT'
            WHERE e.deleted = 0 AND e.event_type = 'PRODUCTION_SUBMIT' AND e.simulated = 0
              AND (s.business_occurred_at IS NOT NULL OR s.signed_at IS NOT NULL) AND e.id IN
              <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<ReportDay> selectReportDays(@Param("ids") Collection<Long> ids);

    default List<MesProProcessPoolEventDO> selectProductionSubmitsByIds(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .in(MesProProcessPoolEventDO::getId, eventIds)
                .orderByAsc(MesProProcessPoolEventDO::getId));
    }

    default List<MesProProcessPoolEventDO> selectPqcEventsForSubmit(MesProProcessPoolEventDO submitEvent) {
        if (submitEvent == null || submitEvent.getWorkOrderId() == null
                || submitEvent.getRouteProcessId() == null || submitEvent.getProcessId() == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProProcessPoolEventDO>()
                .eq(MesProProcessPoolEventDO::getEventType, MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .eq(MesProProcessPoolEventDO::getWorkOrderId, submitEvent.getWorkOrderId())
                .eq(MesProProcessPoolEventDO::getRouteProcessId, submitEvent.getRouteProcessId())
                .eq(MesProProcessPoolEventDO::getProcessId, submitEvent.getProcessId())
                .orderByAsc(MesProProcessPoolEventDO::getId));
    }

}
