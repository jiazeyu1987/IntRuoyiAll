package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.materialstock.MesWmMaterialStockDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderTransferTraceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.materialstock.MesWmMaterialStockMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadinessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class MesOrderReleaseCompletenessServiceTest {

    @InjectMocks
    private MesOrderReleaseCompletenessServiceImpl service;

    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock
    private MesPqcConcessionProgressResolver concessionProgressResolver;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
    @Mock
    private MesProcessPoolWorkOrderAbnormalMapper workOrderAbnormalMapper;
    @Mock
    private MesProcessPoolActiveOrderTransferTraceMapper transferTraceMapper;
    @Mock
    private MesWmMaterialStockMapper materialStockMapper;
    @Mock
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock
    private MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    @Mock
    private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Mock
    private MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper qaProcessMapper;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper qaItemMapper;
    @Mock
    private cn.iocoder.yudao.module.mes.service.pro.frontline.MesPqcSamplingRecalculation pqcSamplingRecalculation;

    @BeforeEach
    void setUp() {
        mockQaItems(9902L, 7001L, "QA-ITEM-A");
        lenient().when(regulationVersionMapper.selectBatchIds(Set.of(9902L)))
                .thenReturn(List.of(regulationVersion(true, null)));
    }

    @Test
    void additionalProductionDayOnlyRequiresThatProcessAndItsOwnFirstAndPatrol() {
        var ids = List.of(7001L, 7002L);
        when(qaProcessMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(ids.stream()
                .map(id -> MesQaInspectionRegulationProcessDO.builder().id(id).regulationVersionId(9902L).build()).toList());
        when(qaItemMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(ids.stream().flatMap(id ->
                List.of("FIRST", "PATROL").stream().map(type -> MesQaInspectionRegulationItemDO.builder()
                        .regulationVersionId(9902L).qaProcessId(id).itemCode("QA-ITEM-A").inspectionType(type).build())).toList());
        when(regulationVersionMapper.selectBatchIds(Set.of(9902L))).thenReturn(List.of(regulationVersion(false, "末检不适用")));
        var tasks = new ArrayList<MesPqcInspectionTaskDO>();
        for (int day = 1; day <= 2; day++) {
            for (Long id : ids) {
                if (day == 2 && id == 7002L) continue;
                for (String type : List.of("FIRST", "PATROL")) {
                    tasks.add(confirmedPqcTask(tasks.size() + 1L, type, type, 9902L, id, "QA-ITEM-A", type)
                            .setBusinessDate(LocalDate.of(2026, 1, day)).setDailyProductionQuantity(id == 7001L ? 5000L : null));
                }
            }
        }
        var missing = service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks);
        assertTrue(missing.isEmpty(), missing.toString());
        tasks.remove(tasks.size() - 1);
        assertTrue(service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks).stream()
                .anyMatch(issue -> issue.contains("2026-01-02") && issue.contains("巡检")));
    }

    @Test
    void inspectionProgressReaches100ForTwoCompleteGroupsWith32ConfirmedTasks() {
        var order = activeOrder(batch());
        var processes = LongStream.range(7001, 7010).mapToObj(id ->
                MesQaInspectionRegulationProcessDO.builder()
                        .id(id).regulationVersionId(9902L).build()).toList();
        var items = new ArrayList<MesQaInspectionRegulationItemDO>();
        var tasks = new ArrayList<MesPqcInspectionTaskDO>();
        for (var process : processes) {
            for (String type : process.getId() < 7008L ? List.of("FIRST", "PATROL") : List.of("PATROL")) {
                items.add(MesQaInspectionRegulationItemDO.builder()
                        .regulationVersionId(9902L).qaProcessId(process.getId()).itemCode("QA-ITEM-A")
                        .inspectionType(type).build());
                for (int group = 1; group <= 2; group++) {
                    tasks.add(confirmedPqcTask((long) tasks.size() + 1, type, type,
                            9902L, process.getId(), "QA-ITEM-A", type).setInspectionGroupNo(group)
                            .setBusinessDate(LocalDate.of(2026, 12, 5 + group)));
                }
            }
        }
        when(qaProcessMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(processes);
        when(qaItemMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(items);
        when(regulationVersionMapper.selectBatchIds(Set.of(9902L))).thenReturn(List.of(regulationVersion(false, "末检不适用")));

        var missing = service.missingExpectedPqcTaskIdentities(order, tasks);

        assertEquals(32, tasks.size());
        assertTrue(missing.isEmpty(), missing.toString());
        assertEquals(0, cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress
                .calculateInspectionProgressPercent(tasks, missing.size()).compareTo(BigDecimal.valueOf(100)));
    }

    @Test
    void completeGroupsOnSameDateHaveIndependentFirstPatrolAndFinalTasks() {
        var tasks = completeInspectionGroup(1);
        tasks.addAll(completeInspectionGroup(2));
        assertTrue(service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks).isEmpty());
    }

    @Test
    void patrolRoundCountsCanDifferBetweenGroups() {
        var tasks = completeInspectionGroup(1);
        tasks.add(confirmedPqcTask(99L, "PATROL", "PM").setInspectionGroupNo(1));
        tasks.addAll(completeInspectionGroup(2));
        assertTrue(service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks).isEmpty());
    }

    @Test
    void invalidFrozenAqlBlocksReleaseWithoutReplacingEvidence() {
        var order = activeOrder(batch()).setErpFixedQuantitySnapshot(BigDecimal.ONE);
        var tasks = completeInspectionGroup(1);
        var patrol = tasks.stream().filter(task -> "PATROL".equals(task.getInspectionType())).findFirst().orElseThrow();
        var invalidAqlEvidence = new cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.Evidence(
                "GB/T 2828.1-2012", 1L, "I", new BigDecimal("9.9"), null, null, null, null, "NONE", 1, true);
        patrol.setInspectionSamplingPlanJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                java.util.Map.of("QA-ITEM-A", invalidAqlEvidence)));
        String originalEvidence = patrol.getInspectionSamplingPlanJson();
        var missing = service.missingExpectedPqcTaskIdentities(order, tasks);

        assertTrue(missing.stream().anyMatch(reason -> reason.contains("taskId=" + patrol.getId())
                && reason.contains("AQL") && reason.contains("9.9")), missing.toString());
        assertEquals(originalEvidence, patrol.getInspectionSamplingPlanJson());
        verify(pqcSamplingRecalculation, never()).calculate(any(), org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void anotherGroupCannotSupplyMissingInspectionStage() {
        var tasks = completeInspectionGroup(1);
        var secondGroup = completeInspectionGroup(2);
        secondGroup.removeIf(task -> "PATROL".equals(task.getInspectionType()));
        tasks.addAll(secondGroup);
        var missing = service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks);
        assertEquals(1, missing.size());
        assertTrue(missing.get(0).contains("inspectionGroupNo=2"));
        assertTrue(missing.get(0).contains("PATROL"));
    }

    @Test
    void duplicateTaskWithinGroupStillBlocksCoverage() {
        var tasks = completeInspectionGroup(1);
        tasks.add(confirmedPqcTask(99L, "PATROL", "PATROL").setInspectionGroupNo(1));
        var missing = service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks);
        assertEquals(1, missing.size());
        assertTrue(missing.get(0).contains("存在重复任务"));
    }

    @Test
    void invalidInspectionGroupIsReportedAsInvalidIdentity() {
        for (Integer group : java.util.Arrays.asList(null, 0, -1)) {
            var tasks = completeInspectionGroup(1);
            tasks.get(0).setInspectionGroupNo(group);
            var missing = service.missingExpectedPqcTaskIdentities(activeOrder(batch()), tasks);
            assertEquals(1, missing.size());
            assertTrue(missing.get(0).contains("真实身份字段不完整"));
        }
    }

    @Test
    void emptyInspectionTasksRequireInitialTasksAndApplicableFinalInspection() {
        var missing = service.missingExpectedPqcTaskIdentities(activeOrder(batch()), List.of());
        assertTrue(missing.stream().anyMatch(reason -> reason.contains("加入活跃订单时生成")), missing.toString());
        assertTrue(missing.stream().anyMatch(reason -> reason.contains("末检")), missing.toString());
        assertFalse(missing.stream().anyMatch(reason -> reason.contains("FIRST") || reason.contains("PATROL")), missing.toString());
    }

    @Test
    void itemScopedTasksCoverEveryFrozenItemForDailyAndFinalStages() {
        var order = activeOrder(batch());
        var process = MesQaInspectionRegulationProcessDO.builder()
                .id(7001L).regulationVersionId(9902L).build();
        when(qaProcessMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(List.of(process));
        when(qaItemMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(List.of("ITEM-A", "ITEM-B").stream()
                .flatMap(itemCode -> List.of("FIRST", "PATROL", "FINAL").stream().map(type ->
                        MesQaInspectionRegulationItemDO.builder()
                                .regulationVersionId(9902L).qaProcessId(7001L).itemCode(itemCode)
                                .inspectionType(type).build())).toList());
        LocalDate businessDate = LocalDate.of(2026, 12, 15);
        var tasks = new ArrayList<MesPqcInspectionTaskDO>();
        long taskId = 200L;
        for (String type : List.of("FIRST", "PATROL", "FINAL")) {
            for (String itemCode : List.of("ITEM-A", "ITEM-B")) {
                tasks.add(confirmedPqcTask(taskId++, type, type, 9902L, 7001L, itemCode, type)
                        .setQaItemCode(itemCode).setBusinessDate(businessDate));
            }
        }

        var issues = service.missingExpectedPqcTaskIdentities(order, tasks);
        assertTrue(issues.isEmpty(), issues.toString());
        var first = tasks.get(0);
        first.setQaItemCode("WRONG-ITEM");
        assertTrue(service.missingExpectedPqcTaskIdentities(order, tasks).stream()
                .anyMatch(reason -> reason.contains("项目编码")));
        first.setQaItemCode("ITEM-A");
        var duplicate = confirmedPqcTask(999L, "FINAL", "FINAL", 9902L, 7001L, "ITEM-A", "FINAL")
                .setQaItemCode("ITEM-A").setBusinessDate(businessDate.plusDays(1));
        tasks.add(duplicate);
        assertTrue(service.missingExpectedPqcTaskIdentities(order, tasks).stream()
                .anyMatch(reason -> reason.contains("重复任务")));
        tasks.remove(duplicate);

        tasks.removeIf(task -> "PATROL".equals(task.getInspectionType())
                && "ITEM-B".equals(task.getQaItemCode()));
        var missing = service.missingExpectedPqcTaskIdentities(order, tasks);
        assertTrue(missing.stream().anyMatch(reason -> reason.contains("检验项目覆盖不完整")), missing.toString());
    }

    @Test
    void patrolOnlyProcessNeedsNoInventedFirstTaskButMustBeCoveredEveryRound() {
        var order = activeOrder(batch());
        var tasks = completeInspectionGroup(1);
        when(qaProcessMapper.selectListByVersionIds(Set.of(9902L)))
                .thenReturn(List.of(qaProcess(9902L, 7001L), qaProcess(9902L, 7002L)));
        var items = new ArrayList<>(qaItems(9902L, 7001L, "QA-ITEM-A"));
        items.add(MesQaInspectionRegulationItemDO.builder().regulationVersionId(9902L)
                .qaProcessId(7002L).itemCode("ONLY-PATROL").inspectionType("PATROL").build());
        when(qaItemMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(items);
        tasks.add(confirmedPqcTask(101L, "PATROL", "PATROL", 9902L, 7002L, "ONLY-PATROL", "PATROL")
                .setQaItemCode("ONLY-PATROL"));
        var missing = service.missingExpectedPqcTaskIdentities(order, tasks);
        assertTrue(missing.isEmpty(), missing.toString());
        tasks.add(confirmedPqcTask(102L, "PATROL", "PM"));
        assertTrue(service.missingExpectedPqcTaskIdentities(order, tasks).stream()
                .anyMatch(reason -> reason.contains("roundNo=2") && reason.contains("7002")));
    }

    @Test
    void initialCoverageRequiresEveryFrozenProcessEvenWhenAnotherDateIsComplete() {
        var order = activeOrder(batch());
        var processOne = MesQaInspectionRegulationProcessDO.builder()
                .id(7001L).regulationVersionId(9902L).build();
        var processTwo = MesQaInspectionRegulationProcessDO.builder()
                .id(7002L).regulationVersionId(9902L).build();
        when(qaProcessMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(List.of(processOne, processTwo));
        when(qaItemMapper.selectListByVersionIds(Set.of(9902L))).thenReturn(List.of(7001L, 7002L).stream().flatMap(processId ->
                List.of("FIRST", "PATROL", "FINAL").stream().map(type ->
                        MesQaInspectionRegulationItemDO.builder()
                                .regulationVersionId(9902L).qaProcessId(processId).itemCode("QA-ITEM-A")
                                .inspectionType(type).build())).toList());
        LocalDate firstDate = LocalDate.of(2026, 12, 10);
        LocalDate secondDate = LocalDate.of(2026, 12, 11);
        var tasks = new ArrayList<>(List.of(
                confirmedPqcTask(101L, "FIRST", "FIRST", 9902L, 7001L, "QA-ITEM-A", "FIRST").setBusinessDate(firstDate),
                confirmedPqcTask(102L, "PATROL", "PATROL", 9902L, 7001L, "QA-ITEM-A", "PATROL").setBusinessDate(firstDate),
                confirmedPqcTask(103L, "FIRST", "FIRST", 9902L, 7001L, "QA-ITEM-A", "FIRST").setBusinessDate(secondDate),
                confirmedPqcTask(104L, "FIRST", "FIRST", 9902L, 7002L, "QA-ITEM-A", "FIRST").setBusinessDate(secondDate),
                confirmedPqcTask(105L, "PATROL", "PATROL", 9902L, 7001L, "QA-ITEM-A", "PATROL").setBusinessDate(secondDate),
                confirmedPqcTask(106L, "PATROL", "PATROL", 9902L, 7002L, "QA-ITEM-A", "PATROL").setBusinessDate(secondDate),
                confirmedPqcTask(107L, "PATROL", "PATROL", 9902L, 7001L, "QA-ITEM-A", "PATROL").setBusinessDate(secondDate).setRoundNo(2),
                confirmedPqcTask(108L, "PATROL", "PATROL", 9902L, 7002L, "QA-ITEM-A", "PATROL").setBusinessDate(secondDate).setRoundNo(2),
                confirmedPqcTask(109L, "FINAL", "FINAL", 9902L, 7001L, "QA-ITEM-A", "FINAL"),
                confirmedPqcTask(110L, "FINAL", "FINAL", 9902L, 7002L, "QA-ITEM-A", "FINAL")));

        var missing = service.missingExpectedPqcTaskIdentities(order, tasks);
        assertTrue(missing.stream().anyMatch(reason -> reason.contains(firstDate.toString())
                && reason.contains("7002") && reason.contains("首检")), missing.toString());
        assertTrue(missing.stream().anyMatch(reason -> reason.contains(firstDate.toString())
                && reason.contains("7002") && reason.contains("巡检")), missing.toString());
    }

    private static ArrayList<MesPqcInspectionTaskDO> completeInspectionGroup(int group) {
        var tasks = new ArrayList<MesPqcInspectionTaskDO>();
        for (String type : List.of("FIRST", "PATROL", "FINAL")) {
            tasks.add(confirmedPqcTask((long) group * 10 + tasks.size(), type, type)
                    .setInspectionGroupNo(group));
        }
        return tasks;
    }

    @Test
    void evaluateInspectionResultSummarizesLargePendingPqcTaskSetWithinReleaseCheckColumnBudget() {
        MesProEdhrBatchExecutionDO batch = MesProEdhrBatchExecutionDO.builder()
                .workOrderId(980008L)
                .workOrderCode("RRM-20260801-PP-MO-001")
                .routeId(922119L)
                .routeVersionId(922120L)
                .build();
        MesProcessPoolActiveOrderDO activeOrder = MesProcessPoolActiveOrderDO.builder()
                .id(12L)
                .workOrderId(batch.getWorkOrderId())
                .routeId(batch.getRouteId())
                .routeVersionId(batch.getRouteVersionId())
                .activeStatus("ACTIVE")
                .build();
        List<MesPqcInspectionTaskDO> pendingTasks = LongStream.rangeClosed(1, 120)
                .mapToObj(id -> MesPqcInspectionTaskDO.builder()
                        .id(id)
                        .activeOrderId(activeOrder.getId())
                        .taskStatus("PENDING")
                        .build())
                .toList();
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId()))
                .thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId()))
                .thenReturn(pendingTasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("共 120 个"));
        assertTrue(result.failureReason().contains("示例"));
        assertTrue(result.failureReason().length() <= 500);
    }

    @Test
    void allConcededTasksKeepFailedSubmissionsWithoutLeaderReviewOrAggregation() {
        var batch = batch();
        var tasks = mockInspectionGroupWithConcessions(batch, Set.of(10L, 11L, 12L));

        var result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult(), result.failureReason());
        for (var task : tasks) {
            assertEquals(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED, task.getTaskStatus());
            var record = pqcRecordMapper.selectByEventId(task.getSubmittedEventId());
            assertEquals(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE, record.getInspectionResult());
            assertNull(record.getProcessInspectionReviewId());
            assertNull(record.getProcessInspectionAggregatedAt());
            verify(aggregateDetailMapper, never()).selectListByEventId(task.getSubmittedEventId());
        }
    }

    @Test
    void mixedConcessionsStillRequireAggregationForConfirmedTasks() {
        var batch = batch();
        var tasks = mockInspectionGroupWithConcessions(batch, Set.of(10L));
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, service.evaluateInspectionResult(batch).checkResult());
        verify(aggregateDetailMapper, never()).selectListByEventId(tasks.get(0).getSubmittedEventId());

        when(aggregateDetailMapper.selectListByEventId(tasks.get(1).getSubmittedEventId())).thenReturn(List.of());
        var result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("缺少 PQC 组长聚合明细"), result.failureReason());
    }

    @Test
    void oneConcessionDoesNotCoverAnotherSubmittedTask() {
        var batch = batch();
        var tasks = mockInspectionGroupWithConcessions(batch, Set.of(10L));
        tasks.get(1).setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED);

        var result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().endsWith("[" + tasks.get(1).getId() + "]"), result.failureReason());
    }

    @Test
    void concessionDoesNotReplaceOriginalSignedSubmission() {
        var batch = batch();
        var task = mockInspectionGroupWithConcessions(batch, Set.of(10L)).get(0);
        pqcRecordMapper.selectByEventId(task.getSubmittedEventId()).setSignatureId(null);

        var result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("正式提交事件或检验结论记录"), result.failureReason());
    }

    @Test
    void concessionStillRequiresCompleteAndConsistentPieceEvidence() {
        var batch = batch();
        var task = mockInspectionGroupWithConcessions(batch, Set.of(10L)).get(0);
        pqcPieceDetailMapper.selectListByTaskId(task.getId()).get(0)
                .setJudgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS);
        var mismatch = service.evaluateInspectionResult(batch);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, mismatch.checkResult());
        assertTrue(mismatch.failureReason().contains("检验结论与逐支判定不一致"), mismatch.failureReason());

        when(pqcPieceDetailMapper.selectListByTaskId(task.getId())).thenReturn(List.of());
        var missing = service.evaluateInspectionResult(batch);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, missing.checkResult());
        assertTrue(missing.failureReason().contains("缺少逐支判定明细"), missing.failureReason());
    }

    @Test
    void evaluateInspectionResultBlocksWhenNoPatrolRoundWasCreated() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(3L, "FINAL", "FINAL")));

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("缺少预期 PQC 检验任务身份"));
        assertTrue(result.failureReason().contains("巡检"));
    }

    @Test
    void evaluateInspectionResultPassesWhenEachSelectedDateHasFirstAndPatrol() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(5L, "FIRST", "FIRST").setBusinessDate(LocalDate.of(2026, 9, 14)),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(6L, "PATROL", "PATROL").setBusinessDate(LocalDate.of(2026, 9, 14)),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("身份完整"));
    }

    @Test
    void evaluateInspectionResultPassesWithMultipleQaItemsAndDedicatedCommonRegulations() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(11L, "FIRST", "FIRST", 9902L, 7101L, "DEDICATED-PRESSURE", "FIRST"),
                confirmedPqcTask(12L, "FIRST", "FIRST", 9903L, 7201L, "COMMON-APPEARANCE", "FIRST"),
                confirmedPqcTask(13L, "PATROL", "AM", 9902L, 7101L, "DEDICATED-PRESSURE", "PATROL_AM"),
                confirmedPqcTask(14L, "PATROL", "AM", 9903L, 7201L, "COMMON-APPEARANCE", "PATROL_AM"),
                confirmedPqcTask(15L, "PATROL", "PM", 9902L, 7101L, "DEDICATED-PRESSURE", "PATROL_PM"),
                confirmedPqcTask(16L, "PATROL", "PM", 9903L, 7201L, "COMMON-APPEARANCE", "PATROL_PM"),
                confirmedPqcTask(17L, "FINAL", "FINAL", 9902L, 7101L, "DEDICATED-PRESSURE", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        activeOrder.setPqcQaSourceVersionIdsJson("[9902,9903]");
        Set<Long> ids = Set.of(9902L, 9903L);
        when(regulationVersionMapper.selectBatchIds(ids)).thenReturn(List.of(
                regulationVersion(9902L, true, null), regulationVersion(9903L, false, "通用外观规程由专用末检覆盖")));
        when(qaProcessMapper.selectListByVersionIds(ids)).thenReturn(List.of(
                qaProcess(9902L, 7101L), qaProcess(9903L, 7201L)));
        var items = new ArrayList<>(qaItems(9902L, 7101L, "DEDICATED-PRESSURE"));
        items.addAll(qaItems(9903L, 7201L, "COMMON-APPEARANCE"));
        when(qaItemMapper.selectListByVersionIds(ids)).thenReturn(items);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("正式检验结论"));
    }

    @Test
    void evaluateInspectionResultPassesWithScrapAndNoQaDisposition() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        MesPqcInspectionTaskDO passingWithScrap = tasks.get(0);
        mockFormalPqcEvidence(passingWithScrap,
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS,
                "{\"scrapQuantity\":1,\"inspectionResult\":\"SUCCESS\"}",
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("正式检验结论"));
    }

    @Test
    void evaluateInspectionResultRejectsHistoricalLossOnlyFailureWhenSamplesPass() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        MesPqcInspectionTaskDO historicalLossOnlyFailure = tasks.get(0);
        mockFormalPqcEvidence(historicalLossOnlyFailure,
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE,
                "{\"scrapQuantity\":1,\"inspectionResult\":\"FAILURE\"}",
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("检验结论与逐支判定不一致"));
    }

    @Test
    void evaluateInspectionResultBlocksPassingSampleWithPendingManualNonconformance() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO order = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(order);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(order.getId())).thenReturn(tasks);
        when(nonconformanceReviewMapper.selectLatestBySource(
                MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_SUBMISSION,
                tasks.get(0).getSubmittedEventId())).thenReturn(new MesProEdhrNonconformanceReviewDO());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER,
                service.evaluateInspectionResult(batch).checkResult());
    }

    @Test
    void evaluateInspectionResultRejectsMissingDispositionAndOriginalDisposedCycle() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO order = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(order);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(order.getId())).thenReturn(tasks);
        MesProEdhrNonconformanceReviewDO review = closedPqcSubmissionReview(tasks.get(0).getSubmittedEventId());
        when(nonconformanceReviewMapper.selectLatestBySource(
                MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_SUBMISSION,
                tasks.get(0).getSubmittedEventId())).thenReturn(review);
        review.setDisposition(null);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, service.evaluateInspectionResult(batch).checkResult());
        for (String disposition : List.of(MesProEdhrNonconformanceReviewService.DISPOSITION_REWORK,
                MesProEdhrNonconformanceReviewService.DISPOSITION_VOID)) {
            review.setDisposition(disposition);
            assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, service.evaluateInspectionResult(batch).checkResult());
        }
    }

    @Test
    void confirmedFailedSampleRequiresIntactSignedConcessionWhenNoAttachmentsWereProvided() {
        var batch = batch().setId(901L).setBatchCode("BATCH-A");
        var tasks = completeInspectionGroup(1);
        var task = tasks.get(0);
        var order = activeOrder(batch);
        order.setTenantId(186L);
        task.setTenantId(order.getTenantId());
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(order);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(order.getId())).thenReturn(tasks);
        mockFormalSuccessEvidence(tasks.subList(1, tasks.size()));
        mockFormalPqcEvidence(task, MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE,
                "{\"scrapQuantity\":0,\"inspectionResult\":\"FAILURE\"}",
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
        var review = closedPqcSubmissionReview(task.getSubmittedEventId()).setTenantId(order.getTenantId())
                .setActiveOrderId(order.getId()).setWorkOrderId(order.getWorkOrderId())
                .setUnfrozenAt(LocalDateTime.of(2026, 9, 13, 10, 0)).setQaSignature("电子签名#9001")
                .setReviewMaterialUrl("").setReviewMaterialsJson("{\"activeMaterials\":[],\"reviewMaterialEvents\":[]}");
        when(nonconformanceReviewMapper.selectLatestBySource(review.getSourceType(), task.getSubmittedEventId()))
                .thenReturn(review);
        String hash = MesEdhrQaDispositionAggregateHash.build(review, review.getDisposition(), "", null,
                review.getReviewMaterialsJson(), review.getReviewOpinion(), review.getQaUserId());
        review.setTraceSnapshotJson("""
                {"reviewId":%d,"sourceType":"PQC_SUBMISSION","sourceId":%d,"disposition":"concession_release",
                 "qaSignatureSnapshotJson":{"actionType":"QA_DISPOSITION","reviewId":%d,"qaUserId":9001,
                  "disposition":"concession_release","signatureId":9001,"aggregateHash":"%s"}}
                """.formatted(review.getId(), review.getSourceId(), review.getId(), hash));
        var application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(701L).setActiveOrderId(order.getId()).setWorkOrderId(batch.getWorkOrderId())
                .setBatchExecutionId(batch.getId()).setWorkOrderCode(batch.getWorkOrderCode())
                .setBatchCode(batch.getBatchCode()).setSourceSnapshotHash("source")
                .setPqcReleaseWorkTaskId(951L).setPqcDecision("APPROVE")
                .setPqcDecidedBy(7002L).setPqcDecidedAt(review.getUnfrozenAt().plusHours(1));
        var readiness = new MesProductionReleaseBusinessReadinessService(null, null, null, null, null, null, service);
        var exceptions = org.mockito.Mockito.mock(MesReleaseOrderExceptionReader.class);
        ReflectionTestUtils.setField(readiness, "orderExceptionReader", exceptions);
        when(exceptions.read(batch.getId(), order.getId(), batch.getWorkOrderId())).thenReturn(List.of());
        var handoff = readiness.resolveActiveOrderFormalFactsReadiness(batch, application);
        assertFalse(handoff.hasBlockingChecks());
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, handoff.inspectionStatus());
        // 上市复核必须重新读取签署证据，不能沿用交接时的通过结果。
        review.setQaSignature("电子签名#9002");
        assertTrue(readiness.resolveActiveOrderFormalFactsReadiness(batch, application).hasBlockingChecks());
        review.setQaSignature("电子签名#9001").setReviewMaterialsJson(null);
        assertTrue(readiness.resolveActiveOrderFormalFactsReadiness(batch, application).hasBlockingChecks());
    }

    @Test
    void evaluateInspectionResultAllowsFailedSampleWithoutManualReview() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO order = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(order);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(order.getId())).thenReturn(tasks);
        mockFormalPqcEvidence(tasks.get(0), MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE,
                "{\"scrapQuantity\":0,\"inspectionResult\":\"FAILURE\"}",
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS,
                service.evaluateInspectionResult(batch).checkResult());
    }

    @Test
    void evaluateInspectionResultBlocksWhenScrapQuantityEvidenceIsMissingFromFormalPayload() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        mockFormalSuccessEvidence(tasks);
        mockFormalPqcEvidence(tasks.get(0),
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS,
                "{\"inspectionResult\":\"SUCCESS\"}",
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("scrapQuantity"));
    }

    @Test
    void evaluateInspectionResultBlocksWhenConfirmedTaskLacksFormalInspectionResultEvidence() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"),
                confirmedPqcTask(4L, "FINAL", "FINAL"));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("PQC 检验结果证据不完整"));
        assertTrue(result.failureReason().contains("正式提交事件"));
    }

    @Test
    void evaluateInspectionResultBlocksWhenConfirmedPqcTasksDuplicateAnExpectedIdentity() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "FIRST", "FIRST"),
                confirmedPqcTask(3L, "PATROL", "AM"),
                confirmedPqcTask(4L, "PATROL", "PM"),
                confirmedPqcTask(5L, "FINAL", "FINAL")));

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("重复任务"));
        assertTrue(result.failureReason().contains("inspectionRuleKey=FIRST"));
    }

    @Test
    void evaluateInspectionResultPassesWithoutFinalWhenRegulationMarksFinalNotApplicable() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(regulationVersionMapper.selectBatchIds(Set.of(9902L)))
                .thenReturn(List.of(regulationVersion(false, "该工序后续 OQC 覆盖最终包装确认")));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"));
        mockFormalSuccessEvidence(tasks);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("身份完整"));
    }

    @Test
    void evaluateInspectionResultBlocksWhenRegulationMissingExplicitApplicability() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(regulationVersionMapper.selectBatchIds(Set.of(9902L)))
                .thenReturn(List.of(regulationVersion(null, null)));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        List<MesPqcInspectionTaskDO> tasks = List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM"));
        mockFormalSuccessEvidence(tasks);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(tasks);

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("末检适用性未配置"));
    }

    @Test
    void evaluateInspectionResultStillBlocksWithoutFinalWhenRegulationExplicitlyDisablesFinalWithoutReason() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(regulationVersionMapper.selectBatchIds(Set.of(9902L)))
                .thenReturn(List.of(regulationVersion(false, null)));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId())).thenReturn(List.of(
                confirmedPqcTask(1L, "FIRST", "FIRST"),
                confirmedPqcTask(2L, "PATROL", "AM"),
                confirmedPqcTask(3L, "PATROL", "PM")));

        MesOrderReleaseCompletenessCheck result = service.evaluateInspectionResult(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("QA规程末检不适用配置无效"));
    }

    @Test
    void evaluateInventoryConsistencyUsesRouteVersionScopedActiveOrder() {
        MesProEdhrBatchExecutionDO batch = batch();

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("activeOrder"));
        verify(activeOrderMapper).selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId());
        verify(activeOrderMapper, never()).selectActiveByWorkOrderAndRoute(any(), any());
    }

    @Test
    void evaluateInventoryConsistencyBlocksWhenMandatoryTraceTypesMissing() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(List.of(trace(1L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER)));

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("缺少必备库存追溯来源"));
        assertTrue(result.failureReason().contains(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SHIPMENT));
        assertTrue(result.failureReason().contains(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_BATCH_TRACE));
        verify(materialStockMapper, never()).selectListByIds(any());
    }

    @Test
    void evaluateInventoryConsistencyBlocksWhenTraceQuantityInvalid() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = completeInventoryTraces();
        traces.get(1).setQuantity(BigDecimal.ZERO);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(traces);

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("无效库存追溯来源"));
        assertTrue(result.failureReason().contains("数量"));
        verify(materialStockMapper, never()).selectListByIds(any());
    }

    @Test
    void evaluateInventoryConsistencyBlocksWhenMovementSourceStatusNotFinished() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = completeInventoryTraces();
        traces.get(0).setSourceStatus("3");
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(traces);

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("无效库存追溯来源"));
        assertTrue(result.failureReason().contains("来源状态未闭环"));
        verify(materialStockMapper, never()).selectListByIds(any());
    }

    @Test
    void evaluateInventoryConsistencyAllowsDistinctTransferDetails() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = new ArrayList<>(completeInventoryTraces());
        traces.add(trace(4L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(traces);
        when(materialStockMapper.selectListByIds(List.of(501L, 502L, 503L, 504L)))
                .thenReturn(List.of(stock(501L), stock(502L), stock(503L), stock(504L)));

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("追溯来源已接入"));
    }

    @Test
    void evaluateInventoryConsistencyBlocksWhenTraceSourceIdentityDuplicate() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = new ArrayList<>(completeInventoryTraces());
        traces.add(trace(4L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER)
                .setTransferId(1001L)
                .setTransferLineId(2001L)
                .setTransferDetailId(3001L)
                .setMaterialStockId(501L)
                .setBatchId(701L)
                .setItemId(801L)
                .setSourceObjectType("WM_TRANSFER_DETAIL")
                .setSourceObjectId("3001"));
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(traces);

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_BLOCKER, result.checkResult());
        assertTrue(result.failureReason().contains("重复库存追溯来源"));
        assertTrue(result.failureReason().contains("transferDetailId=3001"));
        verify(materialStockMapper, never()).selectListByIds(any());
    }

    @Test
    void evaluateInventoryConsistencyPassesWhenFormalSourcesAreCompleteAndStockIsHealthy() {
        MesProEdhrBatchExecutionDO batch = batch();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(batch);
        List<MesProcessPoolActiveOrderTransferTraceDO> traces = completeInventoryTraces();
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(activeOrder);
        when(transferTraceMapper.selectListByActiveOrderIdAndSourceTypes(eq(activeOrder.getId()), any()))
                .thenReturn(traces);
        when(materialStockMapper.selectListByIds(List.of(501L, 502L, 503L)))
                .thenReturn(List.of(stock(501L), stock(502L), stock(503L)));

        MesOrderReleaseCompletenessCheck result = service.evaluateInventoryConsistency(batch);

        assertEquals(MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS, result.checkResult());
        assertTrue(result.failureReason().contains("追溯来源已接入"));
    }

    private void mockQaItems(long versionId, long processId, String code) {
        lenient().when(qaProcessMapper.selectListByVersionIds(Set.of(versionId)))
                .thenReturn(List.of(qaProcess(versionId, processId)));
        lenient().when(qaItemMapper.selectListByVersionIds(Set.of(versionId)))
                .thenReturn(qaItems(versionId, processId, code));
    }

    private static MesQaInspectionRegulationProcessDO qaProcess(long versionId, long processId) {
        return MesQaInspectionRegulationProcessDO.builder().id(processId).regulationVersionId(versionId).build();
    }

    private static List<MesQaInspectionRegulationItemDO> qaItems(long versionId, long processId, String code) {
        return List.of("FIRST", "PATROL", "FINAL").stream().map(type -> MesQaInspectionRegulationItemDO.builder()
                .regulationVersionId(versionId).qaProcessId(processId).itemCode(code).inspectionType(type).build()).toList();
    }

    private static String frozenItemCode(MesPqcInspectionTaskDO task) {
        return cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.require(task).keySet().iterator().next();
    }

    private static MesProEdhrBatchExecutionDO batch() {
        return MesProEdhrBatchExecutionDO.builder()
                .workOrderId(980008L)
                .workOrderCode("RRM-20260801-PP-MO-001")
                .routeId(922119L)
                .routeVersionId(922120L)
                .build();
    }

    private static MesProcessPoolActiveOrderDO activeOrder(MesProEdhrBatchExecutionDO batch) {
        return MesProcessPoolActiveOrderDO.builder()
                .id(12L)
                .workOrderId(batch.getWorkOrderId())
                .routeId(batch.getRouteId())
                .routeVersionId(batch.getRouteVersionId())
                .qaRegulationVersionId(9902L).pqcQaSourceVersionIdsJson("[9902]").activeStatus("ACTIVE")
                .build();
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot() {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(1001L)
                .activeOrderId(12L)
                .workOrderId(980008L)
                .routeId(922119L)
                .routeVersionId(922120L)
                .routeProcessId(928609L)
                .processId(6001L)
                .build();
    }

    private static MesPqcInspectionTaskDO confirmedPqcTask(Long id, String inspectionType, String shiftCode) {
        return confirmedPqcTask(id, inspectionType, shiftCode, 9902L, 7001L, "QA-ITEM-A",
                inspectionRuleKey(inspectionType, shiftCode));
    }

    private static MesPqcInspectionTaskDO confirmedPqcTask(Long id, String inspectionType, String shiftCode,
                                                          Long regulationVersionId, Long qaProcessId,
                                                          String qaItemCode, String inspectionRuleKey) {
        var task = MesPqcInspectionTaskDO.builder()
                .id(id)
                .activeOrderId(12L)
                .workOrderId(980008L)
                .routeId(922119L)
                .routeVersionId(922120L)
                .routeProcessId(null)
                .processId(null)
                .qaProcessId(qaProcessId)
                .qaItemCode(null)
                .regulationVersionId(regulationVersionId)
                .inspectionType(inspectionType)
                .inspectionRuleKey(inspectionType)
                .businessDate(LocalDate.of(2026, 9, 13))
                .shiftCode(inspectionType)
                .roundNo("PM".equals(shiftCode) ? 2 : 1)
                .plannedInspectionQuantity(1)
                .actualInspectionQuantity(1)
                .taskStatus("CONFIRMED")
                .submittedEventId(10000L + id)
                .build();
        task.setInspectionItemPlanJson(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan.encode(java.util.Map.of(qaItemCode, 1)));
        if ("PATROL".equals(inspectionType)) task.setInspectionSamplingPlanJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Map.of(qaItemCode,
            cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan.calculate(BigDecimal.ONE, "I", new BigDecimal("0.4")))));
        return task;
    }

    private static String inspectionRuleKey(String inspectionType, String shiftCode) {
        if ("PATROL".equals(inspectionType) && "AM".equals(shiftCode)) {
            return "PATROL_AM";
        }
        if ("PATROL".equals(inspectionType) && "PM".equals(shiftCode)) {
            return "PATROL_PM";
        }
        return inspectionType;
    }

    private static MesQaInspectionRegulationVersionDO regulationVersion(Boolean finalInspectionApplicable,
                                                                        String reason) {
        return regulationVersion(9902L, finalInspectionApplicable, reason);
    }

    private static MesQaInspectionRegulationVersionDO regulationVersion(Long id, Boolean finalInspectionApplicable,
                                                                        String reason) {
        return MesQaInspectionRegulationVersionDO.builder()
                .id(id)
                .regulationId(id - 1)
                .versionNo("V21-QA-1")
                .lifecycleStatus("PUBLISHED")
                .finalInspectionApplicable(finalInspectionApplicable)
                .finalInspectionNotApplicableReason(reason)
                .inspectionTypeRulesJson("[{\"key\":\"FIRST\",\"inspectionType\":\"FIRST\",\"required\":true},{\"key\":\"PATROL\",\"inspectionType\":\"PATROL\",\"required\":true},{\"key\":\"FINAL\",\"inspectionType\":\"FINAL\",\"required\":" + Boolean.TRUE.equals(finalInspectionApplicable) + "}]")
                .snapshotJson("{}")
                .build();
    }

    private List<MesPqcInspectionTaskDO> mockInspectionGroupWithConcessions(MesProEdhrBatchExecutionDO batch,
                                                                            Set<Long> concessionTaskIds) {
        var order = activeOrder(batch);
        var tasks = completeInspectionGroup(1);
        when(activeOrderMapper.selectActiveByWorkOrderRouteVersion(batch.getWorkOrderId(), batch.getRouteId(),
                batch.getRouteVersionId())).thenReturn(order);
        when(pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(order.getId())).thenReturn(tasks);
        when(concessionProgressResolver.completedTaskIds(order, tasks)).thenReturn(concessionTaskIds);
        for (var task : tasks) {
            if (concessionTaskIds.contains(task.getId())) {
                task.setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED);
                mockFormalPqcEvidence(task, MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE,
                        "{\"scrapQuantity\":0,\"inspectionResult\":\"FAILURE\"}",
                        MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
            } else {
                mockFormalSuccessEvidence(List.of(task));
            }
        }
        return tasks;
    }

    private void mockFormalSuccessEvidence(List<MesPqcInspectionTaskDO> tasks) {
        for (MesPqcInspectionTaskDO task : tasks) {
            mockFormalPqcEvidence(task,
                    MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS,
                    "{\"scrapQuantity\":0,\"inspectionResult\":\"SUCCESS\"}",
                    MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS);
        }
    }

    private void mockFormalPqcEvidence(MesPqcInspectionTaskDO task, String inspectionResult,
                                       String rawPayload, String pieceJudgement) {
        LocalDateTime aggregatedAt = LocalDateTime.of(2026, 9, 13, 9, 30);
        MesProProcessPoolPqcRecordDO record = MesProProcessPoolPqcRecordDO.builder()
                .id(20000L + task.getId())
                .eventId(task.getSubmittedEventId())
                .workOrderId(task.getWorkOrderId())
                .routeId(task.getRouteId())
                .routeProcessId(task.getRouteProcessId())
                .processId(task.getProcessId())
                .qaProcessId(task.getQaProcessId())
                .actualEmployeeId(501L)
                .signatureId(30000L + task.getId())
                .signatureUserId(501L)
                .inspectionResult(inspectionResult)
                .serverSubmitTime(aggregatedAt.minusMinutes(5))
                .rawPayload(rawPayload)
                .build();
        String measured = MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(pieceJudgement) ? "NG" : "OK";
        MesPqcInspectionPieceDetailDO pieceDetail = MesPqcInspectionPieceDetailDO.builder()
                .id(50000L + task.getId())
                .taskId(task.getId())
                .sampleNo(1)
                .itemCode(frozenItemCode(task))
                .itemName(frozenItemCode(task))
                .inspectionMethod("目视")
                .standardText("合格")
                .resultType("TEXT")
                .itemResult(measured)
                .measuredValue(measured)
                .judgement(pieceJudgement)
                .build();
        lenient().when(pqcRecordMapper.selectByEventId(task.getSubmittedEventId())).thenReturn(record);
        lenient().when(pqcPieceDetailMapper.selectListByTaskId(task.getId())).thenReturn(List.of(pieceDetail));
        if (MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())) {
            record.setProcessInspectionAggregationStatus(
                    MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_PENDING);
            return;
        }
        record.setProcessInspectionAggregationStatus(
                        MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED)
                .setProcessInspectionReviewId(40000L + task.getId())
                .setProcessInspectionAggregatedAt(aggregatedAt);
        MesPqcProcessInspectionAggregateDetailDO aggregateDetail = MesPqcProcessInspectionAggregateDetailDO.builder()
                .id(60000L + task.getId())
                .sourcePqcRecordId(record.getId())
                .sourcePieceDetailId(pieceDetail.getId())
                .eventId(task.getSubmittedEventId())
                .reviewId(record.getProcessInspectionReviewId())
                .pqcTaskId(task.getId())
                .activeOrderId(task.getActiveOrderId())
                .workOrderId(task.getWorkOrderId())
                .routeId(task.getRouteId())
                .routeVersionId(task.getRouteVersionId())
                .routeProcessId(task.getRouteProcessId())
                .processId(task.getProcessId())
                .regulationVersionId(task.getRegulationVersionId())
                .inspectionType(task.getInspectionType())
                .businessDate(task.getBusinessDate())
                .shiftCode(task.getShiftCode())
                .roundNo(task.getRoundNo())
                .actualInspectionQuantity(task.getActualInspectionQuantity())
                .sampleNo(pieceDetail.getSampleNo())
                .itemCode(pieceDetail.getItemCode())
                .itemName(pieceDetail.getItemName())
                .inspectionMethod(pieceDetail.getInspectionMethod())
                .standardText(pieceDetail.getStandardText())
                .resultType(pieceDetail.getResultType())
                .itemResult(pieceDetail.getItemResult())
                .measuredValue(pieceDetail.getMeasuredValue())
                .judgement(pieceDetail.getJudgement())
                .aggregatedAt(aggregatedAt)
                .build();
        lenient().when(aggregateDetailMapper.selectListByEventId(task.getSubmittedEventId()))
                .thenReturn(List.of(aggregateDetail));
    }

    private static MesProEdhrNonconformanceReviewDO closedPqcSubmissionReview(Long submittedEventId) {
        return MesProEdhrNonconformanceReviewDO.builder()
                .id(70000L + submittedEventId)
                .sourceType(MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_SUBMISSION)
                .sourceId(submittedEventId)
                .reviewStatus(MesProEdhrNonconformanceReviewService.STATUS_CLOSED)
                .disposition(MesProEdhrNonconformanceReviewService.DISPOSITION_CONCESSION_RELEASE)
                .reviewMaterialUrl("https://qa.example/review-material")
                .reviewOpinion("QA 已完成让步放行处置")
                .qaSignature("QA电子签名#9001")
                .qaUserId(9001L)
                .closedAt(LocalDateTime.of(2026, 9, 13, 10, 0))
                .build();
    }

    private static List<MesProcessPoolActiveOrderTransferTraceDO> completeInventoryTraces() {
        return List.of(
                trace(1L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER),
                trace(2L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_SHIPMENT),
                trace(3L, MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_BATCH_TRACE));
    }

    private static MesProcessPoolActiveOrderTransferTraceDO trace(Long id, String sourceType) {
        return MesProcessPoolActiveOrderTransferTraceDO.builder()
                .id(id)
                .activeOrderId(12L)
                .workOrderId(980008L)
                .routeId(922119L)
                .routeVersionId(922120L)
                .sourceType(sourceType)
                .direction("OUT")
                .transferId(1000L + id)
                .transferLineId(2000L + id)
                .transferDetailId(3000L + id)
                .materialStockId(500L + id)
                .batchId(700L + id)
                .itemId(800L + id)
                .quantity(new BigDecimal("10.000000"))
                .sourceObjectType(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER.equals(sourceType)
                        ? "WM_TRANSFER_DETAIL" : sourceType + "_SOURCE")
                .sourceObjectId(MesProcessPoolActiveOrderTransferTraceDO.SOURCE_TYPE_TRANSFER.equals(sourceType)
                        ? String.valueOf(3000L + id) : String.valueOf(900L + id))
                .sourceObjectCode(sourceType + "-001")
                .sourceStatus("4")
                .idempotencyKey("trace-" + id)
                .build();
    }

    private static MesWmMaterialStockDO stock(Long id) {
        return MesWmMaterialStockDO.builder()
                .id(id)
                .quantity(new BigDecimal("10.000000"))
                .frozen(false)
                .build();
    }
}
