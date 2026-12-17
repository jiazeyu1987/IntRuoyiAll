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
    private final List<MesPqcInspectionTaskDO> dailySelectionTasks = new ArrayList<>();
    private java.time.LocalDate businessDate;
    @SuppressWarnings("unchecked")
    private <T> T dependency(Class<T> type) { return (T) dependencies.get(type); }

    @BeforeEach
    void setup() throws Exception {
        businessDate = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        tasks.clear();
        dailySelectionTasks.clear();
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
        when(dependency(MesPqcInspectionTaskMapper.class).selectListByActiveOrderIdForUpdate(1L)).thenAnswer(call -> {
            List<MesPqcInspectionTaskDO> existing = new ArrayList<>(dailySelectionTasks);
            existing.addAll(tasks);
            return existing;
        });
        when(dependency(MesQaInspectionRegulationVersionMapper.class).selectById(anyLong()))
                .thenReturn(MesQaInspectionRegulationVersionDO.builder().versionNo("V1").build());
        doReturn(List.of(process(100L, 101L), process(200L, 201L))).when(service).buildProcesses(eq(order), anyList());
        when(dependency(MesPqcInspectionTaskMapper.class).insert(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            MesPqcInspectionTaskDO task = call.getArgument(0); task.setId(1000L + tasks.size()); tasks.add(task); return 1;
        });
    }

    private int createPatrolRound(int expectedPreviousRoundNo) {
        if (dailySelectionTasks.isEmpty()) seedDailySelection(List.of(101L, 201L));
        return service.createPatrolRound(10L, 1L, businessDate, expectedPreviousRoundNo);
    }

    private void seedDailySelection(List<Long> qaProcessIds) {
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
                dailySelectionTasks.add(MesPqcInspectionTaskDO.builder().id(900L + dailySelectionTasks.size())
                        .activeOrderId(1L).workOrderId(2L).regulationVersionId(versionId).qaProcessId(qaProcessId)
                        .inspectionRuleKey(type).inspectionType(type).shiftCode(type).businessDate(businessDate)
                        .roundNo(1).plannedInspectionQuantity(itemPlan.values().stream().mapToInt(Integer::intValue).max().orElseThrow())
                        .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan))
                        .inspectionSamplingPlanJson(samplingPlan).taskStatus("PENDING").build());
            }
        }
    }

    private List<MesPqcInspectionTaskDO> allTasks() {
        List<MesPqcInspectionTaskDO> result = new ArrayList<>(dailySelectionTasks);
        result.addAll(tasks);
        return result;
    }

    @Test
    void inspectorSelectsDifferentProcessSetsPerDayAndGetsFirstAndPatrolTasks() {
        var firstDate = businessDate.minusDays(1);
        assertEquals(4, service.createDailyInspectionTasks(10L, 1L, firstDate, List.of(101L)));
        assertEquals(4, service.createDailyInspectionTasks(10L, 1L, businessDate, List.of(201L)));
        assertEquals(0, service.createDailyInspectionTasks(10L, 1L, firstDate, List.of(101L)));
        assertEquals(8, tasks.size());
        assertEquals(Set.of("FIRST", "PATROL"), tasks.stream().filter(task -> task.getQaProcessId().equals(101L))
                .filter(task -> task.getBusinessDate().equals(firstDate)).map(MesPqcInspectionTaskDO::getInspectionRuleKey)
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of("FIRST", "PATROL"), tasks.stream().filter(task -> task.getQaProcessId().equals(201L))
                .filter(task -> task.getBusinessDate().equals(businessDate))
                .map(MesPqcInspectionTaskDO::getInspectionRuleKey).collect(java.util.stream.Collectors.toSet()));
        assertTrue(tasks.stream().allMatch(task -> task.getTaskStatus().equals("PENDING") && task.getRoundNo() == 1));
        assertTrue(tasks.stream().filter(task -> task.getInspectionRuleKey().equals("PATROL"))
                .allMatch(task -> !MesPqcInspectionItemPlan.requireSampling(task).isEmpty()));
    }

    @Test
    void patrolOnlyProcessIsIncludedInNextRoundWithoutRequiringFirstInspection() {
        var patrolOnly = process(100L, 101L);
        patrolOnly.getInspectionItems().forEach(item -> item.setApplicableInspectionTypes(List.of("PATROL")));
        doReturn(List.of(patrolOnly)).when(service).buildProcesses(eq(order), anyList());
        seedDailySelection(List.of(101L));
        dailySelectionTasks.removeIf(task -> "FIRST".equals(task.getInspectionType()));
        assertEquals(2, createPatrolRound(1));
        assertEquals(Set.of("ratio", "fixed"), tasks.stream().map(MesPqcInspectionTaskDO::getQaItemCode)
                .collect(java.util.stream.Collectors.toSet()));
        assertTrue(tasks.stream().allMatch(task -> task.getRoundNo() == 2 && "PATROL".equals(task.getInspectionType())));
    }

    @Test
    void erpFinishedWorkOrderStillAllowsPatrolRoundForOpenActiveOrder() {
        var workOrder = MesProWorkOrderDO.builder().id(2L).productId(5L)
                .quantity(new BigDecimal("101")).status(2).build();
        doReturn(workOrder).when(dependency(MesProWorkOrderMapper.class)).selectByIdForUpdate(2L);
        when(dependency(MesProWorkOrderMapper.class).selectById(2L)).thenReturn(workOrder);
        assertEquals(2, createPatrolRound(1));
        assertEquals(4, tasks.size());
    }

    @Test
    void createsExactlyRequestedRoundsAcrossAllProcessesAndRejectsDuplicateRequest() {
        assertEquals(2, createPatrolRound(1));
        assertEquals(4, tasks.size());
        assertEquals(3, createPatrolRound(2));
        assertEquals(4, createPatrolRound(3));
        assertEquals(12, tasks.size());
        cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcWriterContractEvidence.record("patrol-round", tasks);
        assertThrows(ServiceException.class, () -> createPatrolRound(3));
        assertEquals(12, tasks.size());
        assertEquals(Set.of(2,3,4), tasks.stream().map(MesPqcInspectionTaskDO::getRoundNo).collect(java.util.stream.Collectors.toSet()));
        verify(dependency(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderActionLog.class), times(3))
                .record(eq(10L), eq(1L), eq("PQC_PATROL_CREATE"), anyMap());
        for (var task : tasks) {
            assertEquals("PATROL", task.getInspectionRuleKey()); assertEquals("PATROL", task.getShiftCode());
            assertEquals("PENDING", task.getTaskStatus());
            String item = task.getQaItemCode();
            assertEquals(Map.of(item, Map.of("ratio", 8, "fixed", 5).get(item)), MesPqcInspectionItemPlan.require(task));
            assertEquals(Map.of("ratio", "D", "fixed", "C").get(item),
                    MesPqcInspectionItemPlan.requireSampling(task).get(item).sampleCode());
            assertNull(task.getRouteProcessId()); assertNull(task.getProcessId());
        }
        var inOrder = inOrder(dependency(MesProcessPoolActiveOrderMapper.class), dependency(MesPqcInspectionTaskMapper.class));
        inOrder.verify(dependency(MesProcessPoolActiveOrderMapper.class)).selectByIdForUpdate(1L);
        inOrder.verify(dependency(MesPqcInspectionTaskMapper.class)).selectListByActiveOrderIdForUpdate(1L);
    }

    @Test
    void nextPatrolUsesWorkOrderQuantityAcrossProcesses() {
        var latest = MesPqcInspectionTaskDO.builder().qaProcessId(999L).actualInspectionQuantity(1).build();
        when(dependency(MesPqcInspectionTaskMapper.class).selectLatestSubmittedForWorkOrder(2L)).thenReturn(latest);
        createPatrolRound(1);
        assertEquals(4, tasks.size());
        tasks.forEach(task -> MesPqcInspectionItemPlan.requireSampling(task).values().forEach(rule -> {
            assertEquals(101L, rule.totalQuantity());
        }));
        tasks.forEach(task -> assertEquals(Map.of(task.getQaItemCode(),
                Map.of("ratio", 8, "fixed", 5).get(task.getQaItemCode())), MesPqcInspectionItemPlan.require(task)));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).selectLatestSubmittedForWorkOrder(anyLong());
    }

    @Test
    void missingMatrixLevelCannotUseFirstInspectionQuantity() {
        var process = process(100L, 101L);
        seedDailySelection(List.of(101L));
        process.getInspectionItems().get(0).setInspectionLevel(null);
        process.getInspectionItems().get(0).setFirstInspectionQuantity(12);
        doReturn(List.of(process)).when(service).buildProcesses(eq(order), anyList());
        var error = assertThrows(ServiceException.class, () -> createPatrolRound(1));
        assertTrue(error.getMessage().contains("检验水平"));
        assertTrue(tasks.isEmpty());
    }

    @Test
    void acceptsRoundsBeyondTwoAndKeepsNumbersAcrossBusinessDates() {
        tasks.add(MesPqcInspectionTaskDO.builder().businessDate(businessDate).inspectionType("PATROL").roundNo(11).build());
        assertEquals(12, createPatrolRound(11));
        assertTrue(tasks.stream().filter(task -> task.getRoundNo() == 12).count() > 0);
    }

    @Test
    void rejectsReleasedOrdersAndAbsentPatrolDefinitions() {
        order.setReleaseDecisionId(99L);
        assertThrows(ServiceException.class, () -> createPatrolRound(1));
        assertTrue(tasks.isEmpty());
        order.setReleaseDecisionId(null);
        doReturn(List.of()).when(service).buildProcesses(eq(order), anyList());
        assertThrows(ServiceException.class, () -> createPatrolRound(1));
        assertTrue(tasks.isEmpty());
    }

    @Test
    void requiresFrozenSourcesBeforePatrolCreationWithoutDerivingThemFromExistingTasks() {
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
    void releaseCoverageIncludesEveryCreatedRoundAndEveryFrozenSource() {
        createPatrolRound(1);
        createPatrolRound(2);
        createPatrolRound(3);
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
        tasks.remove(tasks.size()-1);
        List<String> missing = org.springframework.test.util.ReflectionTestUtils.invokeMethod(completeness,
                "missingExpectedPqcTaskIdentities", order, allTasks());
        assertTrue(missing.stream().anyMatch(reason -> reason.contains("检验项目覆盖不完整")), missing.toString());
        tasks.removeIf(task -> task.getRoundNo() == 4 && task.getQaProcessId() == 201L);
        var missingRound = completeness.missingExpectedPqcTaskIdentities(order, allTasks());
        assertTrue(missingRound.stream().anyMatch(reason -> reason.contains("缺少该轮巡检任务")), missingRound.toString());
        tasks.clear();
        dailySelectionTasks.clear();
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
        verify(dependency(MesPqcInspectionTaskMapper.class), times(4)).selectListByActiveOrderIds(Set.of(6L, 1L));
    }

    @Test
    void orderListDoesNotHideUnexpectedDataAccessFailures() {
        when(dependency(MesProcessPoolActiveOrderMapper.class).selectActiveList()).thenThrow(new IllegalStateException("database unavailable"));
        var failure = assertThrows(IllegalStateException.class, service::listActiveOrders);
        assertEquals("database unavailable", failure.getMessage());
    }

    @Test
    void rejectsCorruptPatrolRoundBeforeAllocatingNewTasks() {
        tasks.add(MesPqcInspectionTaskDO.builder().businessDate(businessDate).inspectionType("PATROL").roundNo(null).build());
        assertThrows(ServiceException.class, () -> createPatrolRound(1));
        assertEquals(1, tasks.size());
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
    void cancelsOnlyEmptyRoundsAndNeverReusesTheirNumber() {
        createPatrolRound(1);
        var mapper = dependency(MesPqcInspectionTaskMapper.class);
        when(mapper.updateById(any(MesPqcInspectionTaskDO.class))).thenAnswer(call -> {
            MesPqcInspectionTaskDO update = call.getArgument(0);
            var task = tasks.stream().filter(t -> t.getId().equals(update.getId())).findFirst().orElseThrow();
            task.setTaskStatus(update.getTaskStatus()).setCancelReason(update.getCancelReason())
                .setCancelledBy(update.getCancelledBy()).setCancelledAt(update.getCancelledAt());
            return 1;
        });
        service.cancelPatrolRound(10L, 1L, businessDate, 2);
        assertTrue(tasks.stream().allMatch(t -> "CANCELLED".equals(t.getTaskStatus())
                && "确认撤销第 2 轮巡检".equals(t.getCancelReason()) && Long.valueOf(10).equals(t.getCancelledBy()) && t.getCancelledAt() != null));
        assertEquals(3, createPatrolRound(2));
        var third = tasks.stream().filter(task -> task.getRoundNo() == 3).toList();
        third.get(0).setTaskStatus("SUBMITTED").setSubmittedEventId(91L);
        assertThrows(ServiceException.class, () -> service.cancelPatrolRound(10L, 1L, businessDate, 3));
        assertEquals("PENDING", third.get(1).getTaskStatus());
        verify(mapper, times(4)).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void restoresOriginalTasksWithoutChangingNumbersPlansOrCancellationAudit() {
        createPatrolRound(1);
        createPatrolRound(2);
        var cancelledAt = java.time.LocalDateTime.of(2026, 11, 5, 9, 30);
        var createdAt = cancelledAt.minusMinutes(10);
        var second = tasks.stream().filter(task -> task.getRoundNo() == 2).toList();
        second.forEach(task -> {
            task.setTaskStatus("CANCELLED").setCancelledAt(cancelledAt).setCancelledBy(10L)
                    .setCancelReason("确认撤销第 2 轮巡检");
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
        service.restorePatrolRound(10L, 1L, businessDate, 2);
        assertEquals(originalIds, tasks.stream().map(MesPqcInspectionTaskDO::getId).toList());
        assertEquals(plans, tasks.stream().map(MesPqcInspectionTaskDO::getInspectionItemPlanJson).toList());
        assertTrue(tasks.stream().allMatch(task -> "PENDING".equals(task.getTaskStatus())));
        assertTrue(second.stream().allMatch(task -> createdAt.equals(task.getCreateTime())
                && cancelledAt.equals(task.getCancelledAt()) && Long.valueOf(10).equals(task.getCancelledBy())
                && "确认撤销第 2 轮巡检".equals(task.getCancelReason())));
        verify(mapper, times(4)).updateById(any(MesPqcInspectionTaskDO.class));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        assertEquals(4, createPatrolRound(3));
    }

    @Test
    void refusesRestoreForMissingMixedOrSubmittedRoundsBeforeAnyWrites() {
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, null));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 0));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 1));
        createPatrolRound(1);
        tasks.get(0).setTaskStatus("CANCELLED");
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        tasks.get(1).setTaskStatus("CANCELLED").setSubmittedEventId(99L);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        tasks.get(1).setSubmittedEventId(null).setSubmittedContentHash("submitted");
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        tasks.get(1).setSubmittedContentHash(null).setActualInspectionQuantity(1);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void refusesRestoreWhenPiecesExistOrOrderSnapshotNoLongerContainsTheRound() {
        createPatrolRound(1);
        tasks.forEach(task -> task.setTaskStatus("CANCELLED"));
        var pieceMapper = dependency(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper.class);
        when(pieceMapper.selectListByTaskIdForUpdate(tasks.get(1).getId())).thenReturn(List.of(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO()));
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        when(pieceMapper.selectListByTaskIdForUpdate(tasks.get(1).getId())).thenReturn(List.of());
        doReturn(List.of(process(100L, 101L))).when(service).buildProcesses(eq(order), anyList());
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        assertTrue(tasks.stream().allMatch(task -> "CANCELLED".equals(task.getTaskStatus())));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void restoreRespectsReleaseAndNonconformanceLocks() {
        createPatrolRound(1);
        tasks.forEach(task -> task.setTaskStatus("CANCELLED"));
        order.setReleaseDecisionId(99L);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        order.setReleaseDecisionId(null);
        var release = (cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService)
                org.springframework.test.util.ReflectionTestUtils.getField(service, "roundReleaseStateService");
        when(release.isReleaseApplicationLockedForUpdate(1L)).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        when(release.isReleaseApplicationLockedForUpdate(1L)).thenReturn(false);
        doThrow(new IllegalStateException("订单冻结")).when(dependency(
                cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.class))
                .ensurePqcSubmissionNotFrozen(1L, 2L, "恢复巡检轮次");
        assertThrows(IllegalStateException.class, () -> service.restorePatrolRound(10L, 1L, businessDate, 2));
        verify(dependency(MesPqcInspectionTaskMapper.class), never()).updateById(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void finalCreationIncludesOnlyEnabledProcessesAndUsesTheirOwnQuantity() {
        var enabled = process(100L, 101L);
        enabled.setFinalInspectionApplicable(true);
        var finalRule = new MesFrontlinePqcProcessRespVO.QaInspectionTypeRule();
        finalRule.setKey("FINAL"); finalRule.setRequired(true);
        enabled.setInspectionTypeRules(List.of(finalRule));
        enabled.getInspectionItems().forEach(item -> {
            item.setApplicableInspectionTypes(List.of("PATROL", "FINAL")); item.setFinalInspectionQuantity(3);
        });
        doReturn(List.of(enabled, process(200L,201L))).when(service).buildProcesses(eq(order), anyList());
        service.createFinalInspection(10L, 1L);
        assertEquals(2, tasks.size());
        assertEquals(Set.of("ratio", "fixed"), tasks.stream().map(MesPqcInspectionTaskDO::getQaItemCode)
                .collect(java.util.stream.Collectors.toSet()));
        for (var task : tasks) {
            assertEquals(101L, task.getQaProcessId());
            assertEquals("FINAL", task.getInspectionType());
            assertEquals(Map.of(task.getQaItemCode(), 3), MesPqcInspectionItemPlan.require(task));
        }
        cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcWriterContractEvidence.record("final-inspection", tasks);
        service.createFinalInspection(10L, 1L);
        assertEquals(2, tasks.size());
        verify(dependency(MesPqcInspectionTaskMapper.class), times(2)).insert(any(MesPqcInspectionTaskDO.class));
    }

    @Test
    void finalCreationFailsWhenNoProcessEnabled() {
        assertThrows(ServiceException.class, () -> service.createFinalInspection(10L, 1L));
        assertTrue(tasks.isEmpty());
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
