package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.handoff.MesActiveOrderHandoffController;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesActiveOrderHandoffInitialScopeServiceTest {
    private MesActiveOrderHandoffService service;
    private MesActiveOrderHandoffTaskMapper tasks;
    private MesProcessPoolActiveOrderMapper orders;
    private MesPqcInspectionTaskMapper inspections;
    private MesActiveOrderHandoffOwnerResolver owners;
    private MesActiveOrderHandoffTaskDO task;
    private MesProcessPoolActiveOrderDO order;
    private MesPqcInspectionTaskDO source;

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(1L);
        service = new MesActiveOrderHandoffService();
        tasks = mock(MesActiveOrderHandoffTaskMapper.class);
        orders = mock(MesProcessPoolActiveOrderMapper.class);
        inspections = mock(MesPqcInspectionTaskMapper.class);
        owners = mock(MesActiveOrderHandoffOwnerResolver.class);
        for (var entry : Map.of("tasks", tasks, "orders", orders, "pqcTasks", inspections, "owners", owners).entrySet()) {
            ReflectionTestUtils.setField(service, entry.getKey(), entry.getValue());
        }
        order = new MesProcessPoolActiveOrderDO().setId(413L).setWorkOrderId(274L).setRouteId(98L).setActiveStatus("ACTIVE");
        order.setTenantId(1L);
        source = MesActiveOrderHandoffOwnerResolverTest.pqcTask().setTaskStatus("PENDING");
        task = task("PQC_HANDOFF", "PQC_INSPECTION_TASK", 55L, 55L);
        when(tasks.selectById(41L)).thenReturn(task);
        when(orders.selectById(413L)).thenReturn(order);
        when(inspections.selectById(55L)).thenReturn(source);
    }

    @AfterEach
    void clear() { TenantContextHolder.clear(); }

    @Test
    void initialInspectionNavigationStillChecksQualifiedActor() {
        when(tasks.isCurrentTodo(1L, 41L)).thenReturn(true);
        var context = service.navigationContext(41L, 344L);
        assertTrue(context.current());
        assertTrue(context.processable());
        assertSame(task, context.task());
        verify(owners).qualifiedPqcSubmitter(344L);
    }

    @Test
    void historicalAppendCannotNavigateThroughControllerAndDoesNotRewriteEvidence() {
        var taskBefore = JsonUtils.toJsonString(task);
        var sourceBefore = JsonUtils.toJsonString(source);
        when(tasks.isCurrentTodo(1L, 41L)).thenReturn(false);
        var controller = new MesActiveOrderHandoffController();
        ReflectionTestUtils.setField(controller, "handoff", service);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(344L);
            var failure = assertThrows(RuntimeException.class, () -> controller.navigation(41L));
            assertTrue(failure.getMessage().contains("加入日第1组第1轮"));
        }
        assertEquals(taskBefore, JsonUtils.toJsonString(task));
        assertEquals(sourceBefore, JsonUtils.toJsonString(source));
        verify(tasks).isCurrentTodo(1L, 41L);
        verifyNoInteractions(owners);
        verify(tasks, never()).close(any(), any(), any(), any(), any(), any(), any());
        verify(tasks, never()).reopen(any(), any(), any());
        verify(tasks, never()).insert(any(MesActiveOrderHandoffTaskDO.class));
    }

    @Test
    void missingOrForeignInspectionFailsAsInvalidSourceBeforeScopeCheck() {
        when(inspections.selectById(55L)).thenReturn(null);
        var missing = assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        assertTrue(missing.getMessage().contains("正式任务不属于"));
        source.setTenantId(2L);
        when(inspections.selectById(55L)).thenReturn(source);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        verify(tasks, never()).isCurrentTodo(any(), any());
        assertEquals("TODO", task.getStatus());
        assertNull(task.getCompletedAt());
        assertNull(task.getCompletionSourceId());
    }

    @Test
    void submittedInspectionAndForeignOrUnassignedHandoffCannotNavigate() {
        source.setTaskStatus("SUBMITTED");
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        task.setTenantId(2L);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        task.setTenantId(1L);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 345L));
        order.setTenantId(2L);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        verifyNoInteractions(owners);
    }

    @Test
    void completedHistoricalInspectionRetainsItsExactReadOnlyCompletionEvenWithoutLiveSource() {
        task.setStatus("DONE").setCompletedBy(344L).setCompletedAt(LocalDateTime.of(2026, 12, 16, 18, 0))
                .setCompletionSourceId(176L);
        var before = JsonUtils.toJsonString(task);
        for (String status : List.of("ACTIVE", "ARCHIVED")) {
            order.setActiveStatus(status);
            var context = service.navigationContext(41L, 344L);
            assertEquals("ACTIVE".equals(status), context.current());
            assertFalse(context.processable());
            assertSame(task, context.task());
            assertEquals(before, JsonUtils.toJsonString(task));
        }
        verifyNoInteractions(inspections, owners);
        verify(tasks, never()).isCurrentTodo(any(), any());
    }

    @Test
    void returnAndSignedCorrectionKeepTheirOriginalFormalResponsibility() {
        var returned = task("PQC_RETURN", "PROCESS_POOL_EVENT", 176L, 700L);
        when(tasks.isCurrentTodo(1L, 41L)).thenReturn(true);
        when(tasks.selectById(41L)).thenReturn(returned);
        when(tasks.own(1L, 344L)).thenReturn(List.of(returned));
        assertTrue(service.navigationContext(41L, 344L).processable());
        assertEquals(List.of(returned), service.listOwnReturnTasks(344L, "PQC"));
        assertSame(returned, service.findOwnReturn(176L, 700L, 344L));

        var correction = task("PQC_REVIEW", MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION, 176L, 800L);
        var events = mock(MesProProcessPoolEventMapper.class);
        var reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
        var resolver = mock(MesSignedReturnCorrectionResolver.class);
        ReflectionTestUtils.setField(service, "events", events);
        ReflectionTestUtils.setField(service, "reviews", reviews);
        ReflectionTestUtils.setField(service, "correctionResolver", resolver);
        var event = new MesProProcessPoolEventDO().setId(176L);
        event.setTenantId(1L);
        var rejected = new MesProcessPoolSubmissionReviewDO().setId(700L).setReviewStatus("REJECTED");
        when(events.selectById(176L)).thenReturn(event);
        when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
        when(resolver.find(event, rejected)).thenReturn(new MesProProcessPoolEventRevisionDO().setId(800L));
        when(tasks.selectById(41L)).thenReturn(correction);
        assertTrue(service.navigationContext(41L, 344L).processable());
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 345L));
        when(tasks.isCurrentTodo(1L, 41L)).thenReturn(false);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        when(tasks.selectById(41L)).thenReturn(returned);
        assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
        verifyNoInteractions(inspections);
    }

    @Test
    void completedStillActiveOrderStopsStaleNavigationButKeepsHistoryAsRecorded() {
        var before = JsonUtils.toJsonString(task);
        for (String status : List.of("COMPLETED", "RELEASED")) {
            order.setBusinessStatus(status);
            assertThrows(RuntimeException.class, () -> service.navigationContext(41L, 344L));
            assertFalse(service.current(task));
        }
        assertEquals(before, JsonUtils.toJsonString(task));
        verifyNoInteractions(inspections, owners);
    }

    private MesActiveOrderHandoffTaskDO task(String type, String sourceType, Long sourceId, Long roundId) {
        String path = "PQC_REVIEW".equals(type) ? "/mes/pro/process-pool/pqc-leader" : "/mes/pro/feedback/edhr-batch-pqc-fill";
        String key = "PQC_HANDOFF".equals(type) ? "pqcTaskId" : "eventId";
        var row = new MesActiveOrderHandoffTaskDO().setId(41L).setActiveOrderId(413L).setWorkOrderId(274L)
                .setTaskType(type).setSourceType(sourceType).setSourceId(sourceId).setRoundId(roundId)
                .setCandidateUserSnapshot("344").setStatus("TODO").setNotificationOnly(false).setRowVersion(0)
                .setResponsibilitySnapshotJson("{\"originalResponsibility\":344}")
                .setActionUrl(path + "?activeOrderId=413&" + key + "=" + sourceId
                        + "&handoffTaskId=41&roundId=" + roundId + "&handoffType=" + type
                        + ("PQC_RETURN".equals(type) ? "&returnTaskId=41&rejectedReviewId=" + roundId : ""));
        row.setTenantId(1L);
        return row;
    }
}
