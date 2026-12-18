package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED;

class MesFrontlinePqcPatrolRoundTest {
    private final Map<Class<?>, Object> dependencies = new HashMap<>();
    private MesFrontlinePqcContextServiceImpl service;
    private MesProcessPoolActiveOrderDO order;
    private final List<MesPqcInspectionTaskDO> tasks = new ArrayList<>();
    private final List<MesPqcInspectionTaskDO> initialTasks = new ArrayList<>();
    private java.time.LocalDate businessDate;
    @SuppressWarnings("unchecked")
    private <T> T dependency(Class<T> type) { return (T) dependencies.get(type); }

    @BeforeEach
    void setup() throws Exception {
        businessDate = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        tasks.clear();
        initialTasks.clear();
        var constructor = MesFrontlinePqcContextServiceImpl.class.getConstructors()[0];
        Object[] args = Arrays.stream(constructor.getParameterTypes()).map(type -> {
            Object dependency = mock(type); dependencies.put(type, dependency); return dependency;
        }).toArray();
        service = spy((MesFrontlinePqcContextServiceImpl) constructor.newInstance(args));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pqcCoverageService",
                mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "concessionProgressResolver",
                mock(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver.class));
        var actionLog = mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderActionLog.class);
        dependencies.put(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderActionLog.class, actionLog);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "actionLog", actionLog);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "roundReleaseStateService", mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class));
        doReturn(mock(MesFrontlineEmployeeCandidate.class)).when(service).requirePqcEmployee(10L, 10L);
        order = MesProcessPoolActiveOrderDO.builder().id(1L).workOrderId(2L).routeId(3L).routeVersionId(4L)
                .qaRegulationVersionId(100L).pqcQaSourceVersionIdsJson("[100,200]")
                .erpFixedQuantitySnapshot(new BigDecimal("101")).activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        when(dependency(MesProcessPoolActiveOrderMapper.class).selectByIdForUpdate(1L)).thenReturn(order);
        when(dependency(MesProWorkOrderMapper.class).selectById(2L)).thenReturn(MesProWorkOrderDO.builder().id(2L).productId(5L).quantity(new BigDecimal("101"))
                .status(cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum.CONFIRMED.getStatus()).build());
        when(dependency(MesProWorkOrderMapper.class).selectByIdForUpdate(2L)).thenAnswer(
                call -> dependency(MesProWorkOrderMapper.class).selectById(2L));
        when(dependency(MesPqcInspectionTaskMapper.class).selectInitialListByActiveOrderIdForUpdate(1L)).thenAnswer(call -> {
            List<MesPqcInspectionTaskDO> existing = new ArrayList<>(initialTasks);
            existing.addAll(tasks);
            return existing;
        });
        when(dependency(MesQaInspectionRegulationVersionMapper.class).selectById(anyLong()))
                .thenReturn(MesQaInspectionRegulationVersionDO.builder().versionNo("V1").build());
        doReturn(List.of(process(100L, 101L), process(200L, 201L))).when(service).buildProcesses(eq(order), anyList());
    }

    private void seedInitialPatrol() {
        for (var process : List.of(101L, 201L)) {
            for (var code : List.of("ratio", "fixed")) {
                var evidence = cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(
                        BigDecimal.valueOf(101), "S3", new BigDecimal("2.5"));
                tasks.add(MesPqcInspectionTaskDO.builder().id(1000L + tasks.size())
                        .activeOrderId(1L).workOrderId(2L).regulationVersionId(process - 1).qaProcessId(process)
                        .inspectionRuleKey("PATROL").inspectionType("PATROL").shiftCode("PATROL")
                        .businessDate(businessDate).roundNo(1).qaItemCode(code)
                        .plannedInspectionQuantity(evidence.inspectionQuantity())
                        .inspectionSamplingPlanJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(Map.of(code, evidence)))
                        .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(Map.of(code, evidence.inspectionQuantity())))
                        .taskStatus("PENDING").build());
            }
        }
    }

    private void seedInitialTasks(List<Long> qaProcessIds) {
        for (long qaProcessId : qaProcessIds) {
            long versionId = qaProcessId == 101L ? 100L : 200L;
            for (String type : List.of("FIRST", "PATROL")) {
                Map<String, Integer> itemPlan = "FIRST".equals(type)
                        ? Map.of("ratio", 2, "fixed", 2) : Map.of("ratio", 8, "fixed", 5);
                String samplingPlan = "FIRST".equals(type) ? "{}"
                        : cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(Map.of(
                                "ratio", cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(
                                        BigDecimal.valueOf(101), "I", new BigDecimal("1.5")),
                                "fixed", cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(
                                        BigDecimal.valueOf(101), "S3", new BigDecimal("2.5"))));
                initialTasks.add(MesPqcInspectionTaskDO.builder().id(900L + initialTasks.size())
                        .activeOrderId(1L).workOrderId(2L).regulationVersionId(versionId).qaProcessId(qaProcessId)
                        .inspectionRuleKey(type).inspectionType(type).shiftCode(type).businessDate(businessDate)
                        .roundNo(1).plannedInspectionQuantity(itemPlan.values().stream().mapToInt(Integer::intValue).max().orElseThrow())
                        .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan))
                        .inspectionSamplingPlanJson(samplingPlan).taskStatus("PENDING").build());
            }
        }
    }

    private List<MesPqcInspectionTaskDO> allTasks() {
        List<MesPqcInspectionTaskDO> result = new ArrayList<>(initialTasks);
        result.addAll(tasks);
        return result;
    }

    @Test
    void requiresFrozenSourcesWithoutDerivingThemFromExistingTasks() {
        assertEquals(List.of(100L,200L), MesPqcQaSources.requireVersionIds(order));
        order.setPqcQaSourceVersionIdsJson(null);
        ServiceException missing = assertThrows(ServiceException.class, () -> MesPqcQaSources.requireVersionIds(order));
        assertEquals(PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED.getCode(), missing.getCode());
        assertTrue(missing.getMessage().contains("新建的活跃订单"));
        assertNull(order.getPqcQaSourceVersionIdsJson());
        order.setPqcQaSourceVersionIdsJson("[200]");
        ServiceException invalid = assertThrows(ServiceException.class, () -> MesPqcQaSources.requireVersionIds(order));
        assertEquals(PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode(), invalid.getCode());
        assertTrue(tasks.isEmpty());
    }

    @Test
    void initialCoverageRequiresEveryFrozenSource() {
        seedInitialTasks(List.of(101L, 201L));
        var completeness = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessServiceImpl();
        var processMapper = mock(cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper.class);
        var itemMapper = mock(cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper.class);
        var versions = mock(MesQaInspectionRegulationVersionMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(completeness, "qaProcessMapper", processMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(completeness, "qaItemMapper", itemMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(completeness, "regulationVersionMapper", versions);
        org.springframework.test.util.ReflectionTestUtils.setField(completeness, "pqcSamplingRecalculation",
                mock(MesPqcSamplingRecalculation.class));
        var ids = Set.of(100L, 200L);
        when(versions.selectBatchIds(ids)).thenReturn(ids.stream().map(version ->
                MesQaInspectionRegulationVersionDO.builder().id(version)
                    .finalInspectionApplicable(false).finalInspectionNotApplicableReason("不适用")
                    .inspectionTypeRulesJson("[{\"key\":\"FIRST\",\"inspectionType\":\"FIRST\",\"required\":true},"
                        + "{\"key\":\"PATROL\",\"inspectionType\":\"PATROL\",\"required\":true},"
                        + "{\"key\":\"FINAL\",\"inspectionType\":\"FINAL\",\"required\":false}]").build()).toList());
        when(processMapper.selectListByVersionIds(ids)).thenReturn(ids.stream().map(version ->
                cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO.builder()
                        .regulationVersionId(version).id(version + 1).build()).toList());
        when(itemMapper.selectListByVersionIds(ids)).thenReturn(ids.stream().flatMap(version ->
                List.of("FIRST", "PATROL").stream().flatMap(type -> List.of("ratio", "fixed").stream().map(code ->
                        cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO.builder()
                                .regulationVersionId(version).qaProcessId(version + 1).itemCode(code).inspectionType(type)
                                .firstInspectionQuantity(2).build()))).toList());
        List<String> complete = org.springframework.test.util.ReflectionTestUtils.invokeMethod(completeness,
                "missingExpectedPqcTaskIdentities", order, allTasks());
        assertEquals(List.of(), complete);
        initialTasks.removeIf(task -> task.getQaProcessId() == 201L);
        var missing = completeness.missingExpectedPqcTaskIdentities(order, allTasks());
        assertEquals(2, missing.size(), missing.toString());
        assertTrue(missing.stream().allMatch(reason -> reason.contains("200|201")), missing.toString());
        tasks.clear();
        initialTasks.clear();
        List<String> absent = org.springframework.test.util.ReflectionTestUtils.invokeMethod(completeness,
                "missingExpectedPqcTaskIdentities", order, tasks);
        assertEquals(1, absent.size());
    }

    @Test
    void patrolEnabledOrdersRemainSelectableWithoutPendingTasksUntilReleased() {
        when(dependency(MesProcessPoolActiveOrderMapper.class).selectActiveList()).thenReturn(List.of(order));
        when(dependency(MesQaInspectionRegulationVersionMapper.class).selectById(100L)).thenReturn(
                MesQaInspectionRegulationVersionDO.builder().finalInspectionApplicable(false)
                        .finalInspectionNotApplicableReason("不适用")
                        .inspectionTypeRulesJson("[{\"key\":\"FIRST\",\"inspectionType\":\"FIRST\",\"required\":false},"
                            + "{\"key\":\"PATROL\",\"inspectionType\":\"PATROL\",\"required\":true},"
                            + "{\"key\":\"FINAL\",\"inspectionType\":\"FINAL\",\"required\":false}]").build());
        when(dependency(cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper.class)
                .selectListByVersionId(100L)).thenReturn(List.of(
                    cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO.builder()
                            .inspectionType("PATROL").build()));
        stubOrderListSummaries();
        assertEquals(List.of(1L), service.listActiveOrders().stream()
                .map(MesFrontlineActiveOrderCandidate::activeOrderId).toList());
        order.setReleaseDecisionId(99L);
        assertTrue(service.listActiveOrders().isEmpty());
        order.setReleaseDecisionId(null);
        order.setBusinessStatus("COMPLETED");
        assertTrue(service.listActiveOrders().isEmpty());
    }

    private void stubOrderListSummaries() {
        when(dependency(MesProWorkOrderMapper.class).selectListByIds(any())).thenReturn(List.of(
                MesProWorkOrderDO.builder().id(2L).productId(5L).quantity(BigDecimal.TEN).build()));
        when(dependency(cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper.class)
                .selectListByIdsIgnoreDeleted(any())).thenReturn(List.of(
                    cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO.builder().id(3L).build()));
        when(dependency(cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper.class)
                .selectById(4L)).thenReturn(
                    cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO.builder()
                        .id(4L).routeId(3L).active(true).lifecycleStatus("ACTIVE")
                        .routeSnapshotJson("{\"configSnapshots\":{\"products\":[{\"itemId\":5}]}}").build());
        when(dependency(cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService.class)
                .getItemMap(Set.of(5L))).thenReturn(Map.of(5L,
                    cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO.builder().id(5L).name("产品").build()));
    }

    @Test
    void missingSnapshotIsExplicitlyBlockedWithoutBlockingHealthyOrdersOrDerivingSources() {
        stubOrderListSummaries();
        var blocked = MesProcessPoolActiveOrderDO.builder().id(6L).workOrderId(2L).routeId(3L).routeVersionId(4L)
                .qaRegulationVersionId(100L).activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        when(dependency(MesProcessPoolActiveOrderMapper.class).selectActiveList()).thenReturn(List.of(blocked, order));
        for (Set<Long> pending : List.of(Set.<Long>of(), Set.of(6L))) {
            when(dependency(MesPqcInspectionTaskMapper.class).selectActiveOrderIdsByTaskStatus(any(), eq("PENDING")))
                    .thenReturn(pending);
            for (String source : Arrays.asList(null, "[200]")) {
                blocked.setPqcQaSourceVersionIdsJson(source);
                var result = service.listActiveOrders();
                assertEquals(2, result.size());
                var healthy = result.stream().filter(row -> row.activeOrderId().equals(1L)).findFirst().orElseThrow();
                var invalid = result.stream().filter(row -> row.activeOrderId().equals(6L)).findFirst().orElseThrow();
                assertFalse(healthy.readBlocked());
                assertNull(healthy.readBlockReason());
                assertTrue(invalid.readBlocked());
                assertEquals(source == null ? PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED.getMsg()
                        : PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getMsg(), invalid.readBlockReason());
                assertEquals(source, blocked.getPqcQaSourceVersionIdsJson());
            }
        }
        // Batch reads must not be used to infer a missing or invalid frozen QA source.
        verify(dependency(MesPqcInspectionTaskMapper.class), times(4)).selectInitialListByActiveOrderIds(Set.of(6L, 1L));
    }

    @Test
    void orderListDoesNotHideUnexpectedDataAccessFailures() {
        when(dependency(MesProcessPoolActiveOrderMapper.class).selectActiveList()).thenThrow(new IllegalStateException("database unavailable"));
        var failure = assertThrows(IllegalStateException.class, service::listActiveOrders);
        assertEquals("database unavailable", failure.getMessage());
    }

    @Test
    void patrolProjectionKeepsCommonQaSourceIdentityEvenBeforeAnyTasksExist() {
        var source = cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO
                .builder().dccProjectCodeId(19L).regulationId(201L).publishedVersionId(200L)
                .finalInspectionApplicable(false).build();
        var qaProcess = cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess
                .builder().qaProcessId(201L).processName("包装检验").build();
        MesFrontlinePqcProcessRespVO projection = org.springframework.test.util.ReflectionTestUtils.invokeMethod(service,
                "toPqcProcessRespVO",
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO.builder().id(3L).build(),
                order, source, qaProcess, List.of(), List.of(), List.of(), Map.of(), List.of(), Map.of());
        assertEquals(19L, projection.getDccProjectCodeId());
        assertEquals(200L, projection.getRegulationVersionId());
        assertEquals(201L, projection.getQaProcessId());
        assertTrue(projection.getPqcTaskOptions().isEmpty());
    }

    @Test
    void cancelsOnlyEmptyInitialPatrol() {
        seedInitialPatrol();
        var mapper = dependency(MesPqcInspectionTaskMapper.class);
        when(mapper.updateById(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            MesPqcInspectionTaskDO update = call.getArgument(0);
            var task = tasks.stream().filter(t -> t.getId().equals(update.getId())).findFirst().orElseThrow();
            task.setTaskStatus(update.getTaskStatus()).setCancelReason(update.getCancelReason())
                .setCancelledBy(update.getCancelledBy()).setCancelledAt(update.getCancelledAt());
            return 1;
        });
        service.cancelPatrolRound(10L, 1L, businessDate, 1);
        assertTrue(tasks.stream().allMatch(t -> "CANCELLED".equals(t.getTaskStatus())
                && "确认撤销第 1 轮巡检".equals(t.getCancelReason()) && Long.valueOf(10).equals(t.getCancelledBy()) && t.getCancelledAt() != null));
        tasks.forEach(task -> task.setTaskStatus("PENDING"));
        tasks.get(0).setTaskStatus("SUBMITTED").setSubmittedEventId(91L);
        assertThrows(ServiceException.class, () -> service.cancelPatrolRound(10L, 1L, businessDate, 1));
        assertEquals("PENDING", tasks.get(1).getTaskStatus());
        verify(mapper, times(4)).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void restoresOriginalTasksWithoutChangingNumbersPlansOrCancellationAudit() {
        seedInitialPatrol();
        var cancelledAt = java.time.LocalDateTime.of(2026, 11, 5, 9, 30);
        var createdAt = cancelledAt.minusMinutes(10);
        tasks.forEach(task -> {
            task.setTaskStatus("CANCELLED").setCancelledAt(cancelledAt).setCancelledBy(10L)
                    .setCancelReason("确认撤销第 1 轮巡检");
            task.setCreateTime(createdAt);
        });
        var originalIds = tasks.stream().map(MesPqcInspectionTaskDO::getId).toList();
        var plans = tasks.stream().map(MesPqcInspectionTaskDO::getInspectionItemPlanJson).toList();
        var mapper = dependency(MesPqcInspectionTaskMapper.class);
        when(mapper.updateById(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            MesPqcInspectionTaskDO update = call.getArgument(0);
            assertNull(update.getCancelledAt());
            assertNull(update.getInspectionItemPlanJson());
            assertNull(update.getCreateTime());
            tasks.stream().filter(t -> t.getId().equals(update.getId())).findFirst().orElseThrow()
                    .setTaskStatus(update.getTaskStatus());
            return 1;
        });
        service.restorePatrolRound(10L, 1L, businessDate, 1);
        assertEquals(originalIds, tasks.stream().map(MesPqcInspectionTaskDO::getId).toList());
        assertEquals(plans, tasks.stream().map(MesPqcInspectionTaskDO::getInspectionItemPlanJson).toList());
        assertTrue(tasks.stream().allMatch(task -> "PENDING".equals(task.getTaskStatus())));
        assertTrue(tasks.stream().allMatch(task -> createdAt.equals(task.getCreateTime())
                && cancelledAt.equals(task.getCancelledAt()) && Long.valueOf(10).equals(task.getCancelledBy())
                && "确认撤销第 1 轮巡检".equals(task.getCancelReason())));
        verify(mapper, times(4)).updateById(any(MesPqcInspectionTaskDO.class));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        verify(mapper, never()).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void refusesRestoreForMissingMixedOrSubmittedRoundsBeforeAnyWrites() {
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, null));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 0));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        seedInitialPatrol();
        tasks.get(0).setTaskStatus("CANCELLED");
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        tasks.get(1).setTaskStatus("CANCELLED").setSubmittedEventId(99L);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        tasks.get(1).setSubmittedEventId(null).setSubmittedContentHash("submitted");
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        tasks.get(1).setSubmittedContentHash(null).setActualInspectionQuantity(1);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void refusesRestoreWhenPiecesExistOrOrderSnapshotNoLongerContainsTheRound() {
        seedInitialPatrol();
        tasks.forEach(task -> task.setTaskStatus("CANCELLED"));
        var pieceMapper = dependency(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper.class);
        when(pieceMapper.selectListByTaskIdForUpdate(tasks.get(1).getId())).thenReturn(List.of(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO()));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        when(pieceMapper.selectListByTaskIdForUpdate(tasks.get(1).getId())).thenReturn(List.of());
        doReturn(List.of(process(100L, 101L))).when(service).buildProcesses(eq(order), anyList());
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        assertTrue(tasks.stream().allMatch(task -> "CANCELLED".equals(task.getTaskStatus())));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void restoreRespectsReleaseAndNonconformanceLocks() {
        seedInitialPatrol();
        tasks.forEach(task -> task.setTaskStatus("CANCELLED"));
        order.setReleaseDecisionId(99L);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        order.setReleaseDecisionId(null);
        var release = (cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService)
                org.springframework.test.util.ReflectionTestUtils.getField(service, "roundReleaseStateService");
        when(release.isReleaseApplicationLockedForUpdate(1L)).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        when(release.isReleaseApplicationLockedForUpdate(1L)).thenReturn(false);
        doThrow(new IllegalStateException("订单冻结")).when(dependency(
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.class))
                .ensurePqcSubmissionNotFrozen(1L, 2L, "恢复巡检轮次");
        assertThrows(IllegalStateException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void pendingTaskOverlayDistinguishesIdenticalStagesInDifferentGroups() {
        var date = java.time.LocalDate.of(2026, 12, 4);
        var first = MesPqcInspectionTaskDO.builder().id(41L).activeOrderId(1L).inspectionGroupNo(1)
                .regulationVersionId(100L).qaProcessId(101L).qaItemCode("").inspectionRuleKey("FIRST")
                .inspectionType("FIRST").businessDate(date).shiftCode("FIRST").roundNo(1)
                .plannedInspectionQuantity(2).taskStatus("PENDING").build();
        var second = MesPqcInspectionTaskDO.builder().id(42L).activeOrderId(1L).inspectionGroupNo(2)
                .regulationVersionId(100L).qaProcessId(101L).qaItemCode("").inspectionRuleKey("FIRST")
                .inspectionType("FIRST").businessDate(date).shiftCode("FIRST").roundNo(1)
                .plannedInspectionQuantity(2).taskStatus("PENDING").build();
        for (var task : List.of(first, second)) {
            var expected = new MesFrontlinePqcTaskOverlay.ExpectedTaskIdentity(1L, null, null, 100L, 101L,
                    "", "FIRST", "FIRST", date, "FIRST", 1, false, 2, List.of(), task.getInspectionGroupNo());
            assertEquals(task.getId(), MesFrontlinePqcTaskOverlay.fromExpectedTask(expected, List.of(first, second))
                    .pqcTaskOption().pqcTaskId());
        }
    }

    private static MesFrontlinePqcProcessRespVO process(long versionId, long processId) {
        var firstRule = new MesFrontlinePqcProcessRespVO.QaInspectionTypeRule();
        firstRule.setKey("FIRST"); firstRule.setRequired(false);
        var rule = new MesFrontlinePqcProcessRespVO.QaInspectionTypeRule();
        rule.setKey("PATROL"); rule.setRequired(true);
        var ratio = new MesFrontlinePqcProcessRespVO.PqcInspectionItem();
        ratio.setItemCode("ratio"); ratio.setApplicableInspectionTypes(List.of("FIRST", "PATROL")); ratio.setInspectionLevel("I");
        ratio.setAql(new BigDecimal("1.5"));
        ratio.setFirstInspectionQuantity(2);
        var fixed = new MesFrontlinePqcProcessRespVO.PqcInspectionItem();
        fixed.setItemCode("fixed"); fixed.setApplicableInspectionTypes(List.of("FIRST", "PATROL")); fixed.setInspectionLevel("S3");
        fixed.setAql(new BigDecimal("2.5"));
        fixed.setFirstInspectionQuantity(2);
        var process = new MesFrontlinePqcProcessRespVO();
        process.setRegulationVersionId(versionId); process.setQaProcessId(processId); process.setRegulationId(versionId + 1);
        process.setDccProjectCodeId(9L); process.setInspectionTypeRules(List.of(firstRule, rule)); process.setInspectionItems(List.of(ratio, fixed));
        return process;
    }
}
