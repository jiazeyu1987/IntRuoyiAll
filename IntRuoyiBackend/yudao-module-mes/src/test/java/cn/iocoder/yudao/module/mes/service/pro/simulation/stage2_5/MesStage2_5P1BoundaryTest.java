package cn.iocoder.yudao.module.mes.service.pro.simulation.stage2_5;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MesStage2_5P1BoundaryTest {
    @Test
    void retainedPqcCloneUsesInitialTasksAndNewCycleJoinDate() throws Exception {
        var constructor = MesStage2_5BackfillBatchExecutionSimulationServiceImpl.class.getConstructors()[0];
        Map<Class<?>, Object> dependencies = new LinkedHashMap<>();
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> dependencies.computeIfAbsent(type, key -> mock(key))).toArray();
        var service = (MesStage2_5BackfillBatchExecutionSimulationServiceImpl) constructor.newInstance(arguments);
        var tasks = (cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper)
                dependencies.get(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper.class);
        var joinedAt = java.time.LocalDateTime.of(2026, 12, 17, 0, 5);
        var target = MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(91L).joinedAt(joinedAt).build();
        var source = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO.builder()
                .id(71L).activeOrderId(80L).workOrderId(90L).inspectionGroupNo(1).roundNo(1)
                .businessDate(joinedAt.toLocalDate().minusDays(2)).taskStatus("CONFIRMED")
                .submittedEventId(61L).submittedContentHash("signed-content").build();
        when(tasks.selectEffectiveListByActiveOrderIdForUpdate(80L)).thenReturn(java.util.List.of(source));

        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "clonePqcTasks", 80L, target);

        var captor = org.mockito.ArgumentCaptor.forClass(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO.class);
        verify(tasks).insert(captor.capture());
        var copy = captor.getValue();
        assertEquals(81L, copy.getActiveOrderId());
        assertEquals(91L, copy.getWorkOrderId());
        assertEquals(joinedAt.toLocalDate(), copy.getBusinessDate());
        assertEquals(1, copy.getInspectionGroupNo());
        assertEquals(1, copy.getRoundNo());
        assertEquals("PENDING", copy.getTaskStatus());
        assertNull(copy.getSubmittedEventId());
        assertNull(copy.getSubmittedContentHash());
        assertEquals("CONFIRMED", source.getTaskStatus());
        assertEquals("signed-content", source.getSubmittedContentHash());
        verify(tasks, never()).selectListByActiveOrderIdForUpdate(any());

        clearInvocations(tasks);
        target.setJoinedAt(null);
        var error = assertThrows(IllegalStateException.class,
                () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "clonePqcTasks", 80L, target));
        assertEquals("STAGE2_5_ACTIVE_ORDER_JOINED_AT_REQUIRED", error.getMessage());
        verifyNoInteractions(tasks);
    }

    @Test
    void cleanupStillIncludesHistoricalTasksAndTheirEvidence() throws Exception {
        var constructor = MesStage2_5BackfillBatchExecutionSimulationServiceImpl.class.getConstructors()[0];
        Map<Class<?>, Object> dependencies = new LinkedHashMap<>();
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> dependencies.computeIfAbsent(type, key -> mock(key))).toArray();
        var service = (MesStage2_5BackfillBatchExecutionSimulationServiceImpl) constructor.newInstance(arguments);
        var tasks = (cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper)
                dependencies.get(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper.class);
        var pieces = (cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper)
                dependencies.get(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper.class);
        var records = (cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper)
                dependencies.get(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper.class);
        var historical = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO.builder()
                .id(72L).inspectionGroupNo(2).roundNo(2).submittedEventId(62L).build();
        when(tasks.selectListByActiveOrderId(81L)).thenReturn(java.util.List.of(historical));

        org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "cleanupRuntime",
                MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(91L).build());

        verify(pieces).deleteByTaskIds(java.util.Set.of(72L));
        verify(records).deleteByEventIds(java.util.Set.of(62L));
        verify(tasks, never()).selectEffectiveListByActiveOrderId(any());
    }

    @Test
    void p2ReadsEveryFormalBindingWithoutSimulationTags() throws Exception {
        var constructor = MesStage2_5BackfillBatchExecutionSimulationServiceImpl.class.getConstructors()[0];
        Map<Class<?>, Object> dependencies = new LinkedHashMap<>();
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> dependencies.computeIfAbsent(type, key -> mock(key))).toArray();
        var service = (MesStage2_5BackfillBatchExecutionSimulationServiceImpl) constructor.newInstance(arguments);
        var mapper = (MesProcessPoolActiveOrderPickListBindingMapper) dependencies.get(MesProcessPoolActiveOrderPickListBindingMapper.class);
        var first = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO.builder()
                .id(1L).activeOrderId(81L).workOrderId(91L).pickListId(101L).bindingVersion(1)
                .bindingStatus("BOUND").sourceSnapshotHash("first-source").build();
        var second = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO.builder()
                .id(2L).activeOrderId(81L).workOrderId(91L).pickListId(102L).bindingVersion(1)
                .bindingStatus("BOUND").sourceSnapshotHash("second-source").build();
        when(mapper.selectListByActiveOrderId(81L)).thenReturn(java.util.List.of(first, second));
        var order = MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(91L).build();
        Object bindings = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service, "requireBindings", order);
        assertEquals(java.util.List.of(first, second), bindings);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "ERP-91")
    void p2ReadsFormalCompletionSourcesWithoutRequiringP1MaterialBindings(String sourceBillNo) throws Exception {
        var constructor = MesStage2_5BackfillBatchExecutionSimulationServiceImpl.class.getConstructors()[0];
        Map<Class<?>, Object> dependencies = new LinkedHashMap<>();
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> dependencies.computeIfAbsent(type, key -> mock(key))).toArray();
        var service = (MesStage2_5BackfillBatchExecutionSimulationServiceImpl) constructor.newInstance(arguments);
        var orders = (MesProcessPoolActiveOrderMapper) dependencies.get(MesProcessPoolActiveOrderMapper.class);
        var workOrders = (MesProWorkOrderMapper) dependencies.get(MesProWorkOrderMapper.class);
        var bindings = (MesProcessPoolActiveOrderPickListBindingMapper) dependencies.get(MesProcessPoolActiveOrderPickListBindingMapper.class);
        var completion = (MesTeamLeaderActiveOrderCompletionService) dependencies.get(MesTeamLeaderActiveOrderCompletionService.class);
        var order = MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(1L).workOrderId(91L)
                .routeId(11L).routeVersionId(12L).simulated(true).simulationStage("STAGE1")
                .simulationRunId("P1-81").activeStatus("ACTIVE").version(0).build();
        order.setTenantId(1L);
        var workOrder = MesProWorkOrderDO.builder().id(91L).productId(21L).quantity(BigDecimal.TEN)
                .code("WO-91").orderSourceCode(sourceBillNo).batchCode("B-91").build();
        workOrder.setTenantId(1L);
        when(orders.selectByIdForUpdate(81L)).thenReturn(order);
        when(workOrders.selectById(91L)).thenReturn(workOrder);
        var missingSource = new IllegalStateException("FORMAL_SOURCE_MISSING");
        when(completion.complete(eq(1L), any())).thenThrow(missingSource);
        TenantContextHolder.setTenantId(1L);
        try {
            assertSame(missingSource, assertThrows(IllegalStateException.class, () -> service.simulate(
                    MesStage2_5BackfillBatchExecutionSimulationCommand.validate("P2-81", 81L, 0, 1L)
                            .setSimulationLossReviewKey("a".repeat(64)))));
            verify(completion).complete(eq(1L), org.mockito.ArgumentMatchers.argThat(
                    request -> "a".repeat(64).equals(request.getSimulationLossReviewKey())));
            verifyNoInteractions(bindings);
            verify(orders, never()).deleteById(any(java.io.Serializable.class));
            for (String missing : java.util.List.of("code", "batchCode")) {
                workOrder.setCode("code".equals(missing) ? null : "WO-91");
                workOrder.setBatchCode("batchCode".equals(missing) ? null : "B-91");
                var failure = assertThrows(IllegalStateException.class, () -> service.simulate(
                        MesStage2_5BackfillBatchExecutionSimulationCommand.validate("P2-81", 81L, 0, 1L)
                                .setSimulationLossReviewKey("a".repeat(64))));
                assertEquals("STAGE2_5_FIXTURE_INVALID", failure.getMessage());
            }
            verifyNoMoreInteractions(completion);
        } finally {
            TenantContextHolder.clear();
        }
    }
    @Test
    void activeOrderBackfillSnapshotDoesNotRequireLegacyDossierTasks() throws Exception {
        var constructor = MesStage2_5BackfillBatchExecutionSimulationServiceImpl.class.getConstructors()[0];
        Map<Class<?>, Object> dependencies = new LinkedHashMap<>();
        Object[] arguments = java.util.Arrays.stream(constructor.getParameterTypes())
                .map(type -> dependencies.computeIfAbsent(type, key -> mock(key))).toArray();
        var service = (MesStage2_5BackfillBatchExecutionSimulationServiceImpl) constructor.newInstance(arguments);
        var order = MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(91L)
                .routeId(11L).routeVersionId(12L).build();
        var workOrder = MesProWorkOrderDO.builder().id(91L).code("WO-91").orderSourceCode("ERP-91").build();
        var receipt = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO.builder()
                .id(31L).sourceSnapshotHash("formal-source").hasActualLoss(false).build();
        var backfill = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesCompletionBackfillReceipt()
                .setBatchRecordId(41L).setProcessInspectionId(42L);
        var batch = new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionRespVO()
                .setId(51L).setWorkOrderId(91L).setRouteId(11L).setBatchCode("B-91");
        Map<String, Object> snapshot = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "buildSnapshot", MesStage2_5BackfillBatchExecutionSimulationCommand.validate("P2-81",81L,0,1L),
                order, workOrder, java.util.List.of(), java.util.List.of(), receipt, batch, backfill);
        assertNotNull(snapshot);
        assertEquals("activeOrderCompletionBackfill.v1", snapshot.get("sourceInputContract"));
        assertEquals("WO-91", snapshot.get("erpWorkOrderNo"));
        assertEquals("BACKFILL_COMPLETED", snapshot.get("status"));
        assertFalse(snapshot.containsKey("specialNodeUploadStatus"));
        assertEquals(java.util.List.of(), snapshot.get("optionalLossReportLinks"));
        assertTrue(snapshot.get("batchRecordLinks").toString().contains("41"));
        assertTrue(snapshot.get("processInspectionLinks").toString().contains("42"));
        assertTrue(snapshot.get("sourceHash").toString().contains("formal-source"));
        verifyNoInteractions(dependencies.get(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper.class));
        backfill.setProcessInspectionId(null);
        assertThrows(IllegalStateException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "buildSnapshot", MesStage2_5BackfillBatchExecutionSimulationCommand.validate("P2-81",81L,0,1L),
                order,workOrder,java.util.List.of(),java.util.List.of(),receipt,batch,backfill));
    }

}
