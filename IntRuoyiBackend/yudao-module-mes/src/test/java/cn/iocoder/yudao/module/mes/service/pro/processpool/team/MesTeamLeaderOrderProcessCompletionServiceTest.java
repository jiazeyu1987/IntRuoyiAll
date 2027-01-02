package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProScheduleOrderStatusEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MesTeamLeaderOrderProcessCompletionServiceTest {

    @Mock
    private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesProcessPoolOrderProcessCompletionMapper completionMapper;
    @Mock
    private MesTeamLeaderOrderProcessTargetService orderProcessTargetService;
    @Mock
    private MesProScheduleOrderMapper scheduleOrderMapper;
    @Mock
    private MesProScheduleOrderProcessMapper scheduleOrderProcessMapper;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;

    @InjectMocks
    private MesTeamLeaderOrderProcessCompletionService service;

    @AfterEach
    void reportingMustNotReadOrWriteScheduling() {
        verifyNoInteractions(scheduleOrderMapper, scheduleOrderProcessMapper);
    }

    @Test
    void shouldCompleteOrderProcessWithoutFinalBackfillWhenCumulativeQuantityReachesTarget() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "80", 7101L, 1001L, 7001L,
                LocalDateTime.of(2026, 8, 1, 9, 1));
        MesProcessPoolReportAllocationDO priorLine = allocation(9001L, "120", 7100L, 1000L, 7000L,
                LocalDateTime.of(2026, 8, 1, 8, 31));
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(priorLine, confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", List.of(
                productionSubmit(1000L, 9001L, 5001L, "120"),
                productionSubmit(1001L, 9001L, 5001L, "80")));
        stubFormalSchedule("200", "200");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));
        verify(eventMapper).selectProductionSubmitsByIdsForUpdate(List.of(1000L, 1001L));
        org.mockito.Mockito.verifyNoMoreInteractions(eventMapper);

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertEquals(9001L, saved.getWorkOrderId());
        assertEquals(5001L, saved.getRouteProcessId());
        assertEquals(6001L, saved.getProcessId());
        assertAmount("200", saved.getTargetQuantity());
        assertAmount("200", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED, saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
        assertEquals("[1000,1001]", saved.getSourceEventIdsJson());
        assertEquals("[7100,7101]", saved.getSourceAllocationIdsJson());
        assertEquals("PROCESS_POOL_REPORT_BACKFILL_AGG:9001:5001:6001:" + saved.getAggregateHash(),
                saved.getBackfillIdempotencyKey());
    }

    @Test
    void shouldCompleteSharedAllocationWithoutTriggeringLegacyBatchRecordBackfill() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "200");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "200");
        lenient().when(scheduleOrderMapper.selectListByWorkOrderIds(List.of(9001L))).thenReturn(List.of());
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.reconcileAffectedAllocations(event, List.of(confirmedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED,
                saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
    }

    @Test
    void recalculationKeepsLastEventWithinTheRemainingAllocatedSources() {
        var trigger = event();
        var remainingEvent = event().setId(1002L);
        var line = allocation(9001L, "100").setEventId(1002L);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("100")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(List.of(line));
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("100"));
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, remainingEvent, List.of(line));
        service.reconcileAffectedAllocations(trigger, List.of(line));
        var captor = ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(captor.capture());
        assertEquals(1002L, captor.getValue().getLastEventId());
    }

    @Test
    void shouldKeepOrderProcessInProgressBeforeTargetQuantityIsReached() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "79");
        MesProcessPoolReportAllocationDO priorLine = allocation(9001L, "120");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(priorLine, confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "199");
        stubFormalSchedule("200", "200");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("199", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED, saved.getBackfillStatus());
    }

    @Test
    void shouldPersistCompletionFromActiveOrderSnapshotWhenScheduleOrderNoLongerExists() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "100");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "100");
        lenient().when(scheduleOrderMapper.selectListByWorkOrderIds(List.of(9001L))).thenReturn(List.of());
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("100", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED, saved.getBackfillStatus());
    }

    @Test
    void shouldPersistActualQuantityFromActiveOrderTargetWithoutScheduling() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "300");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("300")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("900"));
        stubProcessProgress("900", "300");
        stubFormalSchedule("300", "900");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));

        var saved = ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(saved.capture());
        assertAmount("300", saved.getValue().getConfirmedQuantity());
        assertAmount("900", saved.getValue().getTargetQuantity());
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "disabled", "different-route", "different-process", "duplicate", "quantity-mismatch"})
    void shouldApproveRegardlessOfUnrelatedScheduleProcesses(String scenario) {
        var event = event();
        var line = allocation(9001L, "300");
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("300")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(List.of(line));
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("300"));
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, List.of(line));
        var process = scheduleProcess("300");
        List<MesProScheduleOrderProcessDO> processes = switch (scenario) {
            case "missing" -> List.of();
            case "disabled" -> List.of(process.setEnabled(false));
            case "different-route" -> List.of(process.setRouteProcessId(999L));
            case "different-process" -> List.of(process.setProcessId(999L));
            case "duplicate" -> List.of(process, scheduleProcess("300"));
            case "quantity-mismatch" -> List.of(process.setPlannedQuantity(BigDecimal.ONE));
            default -> throw new IllegalArgumentException(scenario);
        };
        // 排产数据故意与报工不一致；报工既不能访问它，也不能受它影响。
        lenient().when(scheduleOrderMapper.selectListByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(scheduleOrder("300")));
        lenient().when(scheduleOrderProcessMapper.selectListByScheduleOrderId(7701L)).thenReturn(processes);

        service.applyConfirmedAllocations(event, List.of(line));

        var saved = ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(saved.capture());
        assertAmount("300", saved.getValue().getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getValue().getCompletionStatus());
    }

    @Test
    void shouldResetHistoricalBackfillStateToSourceFactsOnRepeatedProcessConfirmation() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "20");
        MesProcessPoolOrderProcessCompletionDO existingCompletion = new MesProcessPoolOrderProcessCompletionDO()
                .setId(7701L)
                .setWorkOrderId(9001L)
                .setRouteProcessId(5001L)
                .setProcessId(6001L)
                .setTargetQuantity(new BigDecimal("200"))
                .setConfirmedQuantity(new BigDecimal("200"))
                .setCompletionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                .setCompletedAt(LocalDateTime.of(2026, 8, 1, 9, 2))
                .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS)
                .setBackfillExecutionId(8801L);
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(allocation(9001L, "200"));
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "200");
        stubFormalSchedule("200", "200");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L))
                .thenReturn(existingCompletion);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).updateById(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("200", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED, saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
    }

    @Test
    void shouldCompleteConfirmedQuantityAboveReferenceCeiling() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "20");
        MesProcessPoolReportAllocationDO priorLine = allocation(9001L, "201");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(priorLine, confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "221");
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);
        service.applyConfirmedAllocations(event, List.of(confirmedLine));
        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> saved =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(saved.capture());
        assertAmount("221", saved.getValue().getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getValue().getCompletionStatus());
    }

    @Test
    void shouldRecordSourceFactsWhenLeaderCorrectionResolvesConfirmedOverageAtTarget() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO supersededOverage = allocation(9001L, "210", 7201L, 1001L, 7001L,
                LocalDateTime.of(2026, 8, 1, 9, 30));
        MesProcessPoolReportAllocationDO correctedLine = allocation(9001L, "200", 7301L, 1001L, 7002L,
                LocalDateTime.of(2026, 8, 1, 10, 0));
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(correctedLine);
        MesProcessPoolOrderProcessCompletionDO existingCompletion = new MesProcessPoolOrderProcessCompletionDO()
                .setId(7701L)
                .setWorkOrderId(9001L)
                .setRouteProcessId(5001L)
                .setProcessId(6001L)
                .setTargetQuantity(new BigDecimal("200"))
                .setConfirmedQuantity(new BigDecimal("210"))
                .setCompletionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                .setCompletedAt(LocalDateTime.of(2026, 8, 1, 9, 30))
                .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED)
                .setLastEventId(1001L)
                .setLastReviewId(7001L);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "200");
        stubFormalSchedule("200", "200");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L))
                .thenReturn(existingCompletion);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.reconcileAffectedAllocations(event, List.of(supersededOverage, correctedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).updateById(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("200", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED,
                saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
        assertEquals(7002L, saved.getLastReviewId());
    }

    @Test
    void shouldResetLegacyBackfillStateToSourceFactsWhenCorrectionResolvesOverage() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO supersededOverage = allocation(9001L, "210", 7201L, 1001L, 7001L,
                LocalDateTime.of(2026, 8, 1, 9, 30));
        MesProcessPoolReportAllocationDO correctedLine = allocation(9001L, "200", 7301L, 1001L, 7002L,
                LocalDateTime.of(2026, 8, 1, 10, 0));
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(correctedLine);
        MesProcessPoolOrderProcessCompletionDO existingCompletion = new MesProcessPoolOrderProcessCompletionDO()
                .setId(7701L)
                .setWorkOrderId(9001L)
                .setRouteProcessId(5001L)
                .setProcessId(6001L)
                .setTargetQuantity(new BigDecimal("200"))
                .setConfirmedQuantity(new BigDecimal("210"))
                .setCompletionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                .setCompletedAt(LocalDateTime.of(2026, 8, 1, 9, 0))
                .setBackfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS)
                .setBackfillExecutionId(8801L)
                .setLastEventId(1001L)
                .setLastReviewId(7001L);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("200")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("200"));
        stubProcessProgress("200", "200");
        stubFormalSchedule("200", "200");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L))
                .thenReturn(existingCompletion);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.reconcileAffectedAllocations(event, List.of(supersededOverage, correctedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).updateById(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("200", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED,
                saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
        assertEquals(7002L, saved.getLastReviewId());
    }

    @Test
    void shouldCountActualOverageInCompletionWithoutScheduling() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO frontlineAllocation = allocation(9001L, "10")
                .setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(frontlineAllocation);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("6")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("6"));
        stubProcessProgress("6", "10");
        stubFormalSchedule("6", "6");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.reconcileAffectedAllocations(event, List.of(frontlineAllocation));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("6", saved.getTargetQuantity());
        assertAmount("10", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED,
                saved.getBackfillStatus());
    }

    @Test
    void shouldReachPerProcessSnapshotTargetWithoutLegacyBackfill() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO confirmedLine = allocation(9001L, "300");
        MesProcessPoolReportAllocationDO firstLine = allocation(9001L, "300");
        MesProcessPoolReportAllocationDO secondLine = allocation(9001L, "300");
        List<MesProcessPoolReportAllocationDO> sourceAllocations = List.of(firstLine, secondLine, confirmedLine);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder("300")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(sourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5001L, 6001L)).thenReturn(target("900"));
        stubProcessProgress("900", "900");
        stubFormalSchedule("300", "900");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5001L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5001L, 6001L, event, sourceAllocations);

        service.applyConfirmedAllocations(event, List.of(confirmedLine));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper).insert(completionCaptor.capture());
        MesProcessPoolOrderProcessCompletionDO saved = completionCaptor.getValue();
        assertAmount("900", saved.getTargetQuantity());
        assertAmount("900", saved.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED, saved.getCompletionStatus());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED,
                saved.getBackfillStatus());
        assertEquals(null, saved.getBackfillExecutionId());
    }

    @Test
    void shouldRecalculateRemovedAAndAddedCByEachTargetRouteProcess() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO removedA = allocation(8101L, 9001L, 5101L, "100", 7101L);
        MesProcessPoolReportAllocationDO currentC = allocation(8103L, 9003L, 5301L, "100", 7103L);
        List<MesProcessPoolReportAllocationDO> removedSourceAllocations = List.of();
        List<MesProcessPoolReportAllocationDO> currentSourceAllocations = List.of(currentC);
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L, 9003L))).thenReturn(List.of(
                workOrder(9001L, "A", "300"), workOrder(9003L, "C", "300")));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5101L, 6001L))
                .thenReturn(removedSourceAllocations);
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9003L), 5301L, 6001L))
                .thenReturn(currentSourceAllocations);
        when(orderProcessTargetService.requireTarget(8101L, 9001L, 5101L, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5101L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        when(orderProcessTargetService.requireTarget(8103L, 9003L, 5301L, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5301L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        stubProcessProgress(8101L, 9001L, 5101L, "300", List.of());
        stubProcessProgress(8103L, 9003L, 5301L, "300",
                List.of(productionSubmit(1001L, 9003L, 5301L, "100")));
        stubFormalSchedule(9001L, 7701L, 8801L, 5101L, "300");
        stubFormalSchedule(9003L, 7703L, 8803L, 5301L, "300");
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9001L, 5101L, 6001L)).thenReturn(null);
        when(completionMapper.selectByWorkOrderAndProcessForUpdate(9003L, 5301L, 6001L)).thenReturn(null);
        stubSingleOutputProgress(8101L, 9001L, 5101L, 6001L, event, removedSourceAllocations);
        stubSingleOutputProgress(8103L, 9003L, 5301L, 6001L, event, currentSourceAllocations);

        service.reconcileAffectedAllocations(event, List.of(removedA, currentC));

        ArgumentCaptor<MesProcessPoolOrderProcessCompletionDO> completionCaptor =
                ArgumentCaptor.forClass(MesProcessPoolOrderProcessCompletionDO.class);
        verify(completionMapper, org.mockito.Mockito.times(2)).insert(completionCaptor.capture());
        List<MesProcessPoolOrderProcessCompletionDO> saved = completionCaptor.getAllValues();
        MesProcessPoolOrderProcessCompletionDO savedA = saved.stream()
                .filter(row -> row.getWorkOrderId().equals(9001L)).findFirst().orElseThrow();
        MesProcessPoolOrderProcessCompletionDO savedC = saved.stream()
                .filter(row -> row.getWorkOrderId().equals(9003L)).findFirst().orElseThrow();
        assertEquals(5101L, savedA.getRouteProcessId());
        assertAmount("0", savedA.getConfirmedQuantity());
        assertEquals(MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS, savedA.getCompletionStatus());
        assertEquals(5301L, savedC.getRouteProcessId());
        assertAmount("100", savedC.getConfirmedQuantity());
    }

    private void stubSingleOutputProgress(Long activeOrderId, Long workOrderId, Long routeProcessId,
                                          Long processId, MesProProcessPoolEventDO triggerEvent,
                                          List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        MesTeamLeaderOrderProcessTarget frozenTarget = orderProcessTargetService.requireTarget(
                activeOrderId, workOrderId, routeProcessId, processId);
        when(activeOrderMapper.selectAllByWorkOrderIdForUpdate(workOrderId)).thenReturn(List.of(
                MesProcessPoolActiveOrderDO.builder().id(activeOrderId).workOrderId(workOrderId)
                        .routeId(triggerEvent.getRouteId()).activeStatus("ACTIVE").build()));
        when(processSnapshotMapper.selectByActiveOrderAndProcess(activeOrderId, routeProcessId, processId))
                .thenReturn(MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .activeOrderId(activeOrderId)
                        .workOrderId(workOrderId)
                        .routeId(triggerEvent.getRouteId())
                        .routeProcessId(routeProcessId)
                        .processId(processId)
                        .erpFixedQuantitySnapshot(frozenTarget.erpFixedQuantity())
                        .productionQuantityFactorSnapshot(frozenTarget.productionQuantityFactor())
                        .plannedQuantitySnapshot(frozenTarget.plannedQuantity())
                        .productionConfigSnapshotJson("{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}")
                        .build());
        if (sourceAllocations != null && !sourceAllocations.isEmpty()) {
            var ids = sourceAllocations.stream().map(MesProcessPoolReportAllocationDO::getEventId)
                    .distinct().sorted().toList();
            when(eventMapper.selectProductionSubmitsByIdsForUpdate(ids))
                    .thenReturn(productionEventsForSingleOutput(workOrderId, routeProcessId, processId,
                            triggerEvent, sourceAllocations));
        }
    }

    private static List<MesProProcessPoolEventDO> productionEventsForSingleOutput(Long workOrderId,
                                                                                  Long routeProcessId,
                                                                                  Long processId,
                                                                                  MesProProcessPoolEventDO triggerEvent,
                                                                                  List<MesProcessPoolReportAllocationDO> sourceAllocations) {
        Map<Long, BigDecimal> quantityByEventId = new LinkedHashMap<>();
        for (MesProcessPoolReportAllocationDO allocation : sourceAllocations) {
            quantityByEventId.merge(allocation.getEventId(), allocation.getAllocatedQuantity(), BigDecimal::add);
        }
        return quantityByEventId.entrySet().stream()
                .map(entry -> MesProProcessPoolEventDO.builder()
                        .id(entry.getKey())
                        .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                        .workOrderId(workOrderId)
                        .routeId(triggerEvent.getRouteId())
                        .routeProcessId(routeProcessId)
                        .processId(processId)
                        .reportOutputQuantity(entry.getValue())
                        .rawPayload("{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":"
                                + entry.getValue().stripTrailingZeros().toPlainString() + "}]}")
                        .serverSubmitTime(triggerEvent.getServerSubmitTime())
                        .build())
                .toList();
    }

    private static MesProProcessPoolEventDO event() {
        return event(1001L, "{\"outputQuantity\":80,\"pressure\":15}", LocalDateTime.of(2026, 8, 1, 9, 0));
    }

    private static MesProProcessPoolEventDO event(Long id, String rawPayload, LocalDateTime serverSubmitTime) {
        return MesProProcessPoolEventDO.builder()
                .id(id)
                .routeId(7001L)
                .routeProcessId(5001L)
                .processId(6001L)
                .rawPayload(rawPayload)
                .serverSubmitTime(serverSubmitTime)
                .build();
    }

    private static MesProcessPoolReportAllocationDO allocation(Long workOrderId, String quantity) {
        return allocation(workOrderId, quantity, 7100L + new BigDecimal(quantity).longValue(), 1001L, 7001L,
                LocalDateTime.of(2026, 8, 1, 9, 1));
    }

    private static MesProcessPoolReportAllocationDO allocation(Long workOrderId, String quantity, Long id,
                                                               Long eventId, Long reviewId,
                                                               LocalDateTime confirmedAt) {
        return MesProcessPoolReportAllocationDO.builder()
                .id(id)
                .eventId(eventId)
                .reviewId(reviewId)
                .leaderUserId(3001L)
                .activeOrderId(8101L)
                .workOrderId(workOrderId)
                .routeProcessId(5001L)
                .processId(6001L)
                .allocatedQuantity(new BigDecimal(quantity))
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_FIFO)
                .confirmedAt(confirmedAt)
                .build();
    }

    private static MesProcessPoolReportAllocationDO allocation(Long activeOrderId, Long workOrderId,
                                                                Long routeProcessId, String quantity, Long id) {
        return MesProcessPoolReportAllocationDO.builder().id(id).eventId(1001L).reviewId(7001L)
                .leaderUserId(3001L).activeOrderId(activeOrderId).workOrderId(workOrderId)
                .routeProcessId(routeProcessId).processId(6001L).allocatedQuantity(new BigDecimal(quantity))
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .confirmedAt(LocalDateTime.of(2026, 8, 1, 9, 1)).build();
    }

    private static MesProWorkOrderDO workOrder(String quantity) {
        return MesProWorkOrderDO.builder()
                .id(9001L)
                .code("WO-9001")
                .batchCode("BATCH-9001")
                .quantity(new BigDecimal(quantity))
                .build();
    }

    private static MesProWorkOrderDO workOrder(Long id, String code, String quantity) {
        return MesProWorkOrderDO.builder().id(id).code(code).batchCode("BATCH-" + code)
                .quantity(new BigDecimal(quantity)).build();
    }

    private void stubFormalSchedule(String erpQuantity, String plannedQuantity) {
        lenient().when(scheduleOrderMapper.selectListByWorkOrderIds(List.of(9001L)))
                .thenReturn(List.of(scheduleOrder(erpQuantity)));
        lenient().when(scheduleOrderProcessMapper.selectListByScheduleOrderId(7701L))
                .thenReturn(List.of(scheduleProcess(plannedQuantity)));
    }

    private void stubFormalSchedule(Long workOrderId, Long scheduleOrderId, Long scheduleProcessId,
                                    Long routeProcessId, String plannedQuantity) {
        lenient().when(scheduleOrderMapper.selectListByWorkOrderIds(List.of(workOrderId))).thenReturn(List.of(
                MesProScheduleOrderDO.builder().id(scheduleOrderId).workOrderId(workOrderId)
                        .quantity(new BigDecimal(plannedQuantity))
                        .status(MesProScheduleOrderStatusEnum.SCHEDULED.getStatus()).build()));
        lenient().when(scheduleOrderProcessMapper.selectListByScheduleOrderId(scheduleOrderId)).thenReturn(List.of(
                MesProScheduleOrderProcessDO.builder().id(scheduleProcessId).scheduleOrderId(scheduleOrderId)
                        .routeProcessId(routeProcessId).processId(6001L).enabled(Boolean.TRUE)
                        .productionQuantityFactor(BigDecimal.ONE)
                        .plannedQuantity(new BigDecimal(plannedQuantity)).reportedQuantity(BigDecimal.ZERO)
                        .remainingQuantity(new BigDecimal(plannedQuantity)).build()));
    }

    private void stubProcessProgress(String plannedQuantity, String outputQuantity) {
        stubProcessProgress(plannedQuantity,
                List.of(productionSubmit(1001L, 9001L, 5001L, outputQuantity)));
    }

    private void stubProcessProgress(String plannedQuantity, List<MesProProcessPoolEventDO> productionEvents) {
        stubProcessProgress(8101L, 9001L, 5001L, plannedQuantity, productionEvents);
    }

    private void stubProcessProgress(Long activeOrderId, Long workOrderId, Long routeProcessId,
                                     String plannedQuantity, List<MesProProcessPoolEventDO> productionEvents) {
        when(processSnapshotMapper.selectByActiveOrderAndProcess(activeOrderId, routeProcessId, 6001L))
                .thenReturn(snapshot(activeOrderId, workOrderId, routeProcessId, plannedQuantity));
        if (!productionEvents.isEmpty()) {
            when(eventMapper.selectProductionSubmitsByIdsForUpdate(productionEvents.stream()
                    .map(MesProProcessPoolEventDO::getId).distinct().sorted().toList())).thenReturn(productionEvents);
        }
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long activeOrderId, Long workOrderId,
                                                                       Long routeProcessId, String plannedQuantity) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeId(7001L)
                .routeProcessId(routeProcessId)
                .processId(6001L)
                .erpFixedQuantitySnapshot(new BigDecimal(plannedQuantity)).productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(new BigDecimal(plannedQuantity))
                .productionConfigSnapshotJson("{\"outputMaterialIds\":[501],\"outputMaterialQuantityFactors\":{\"501\":1}}")
                .build();
    }

    private static MesProProcessPoolEventDO productionSubmit(Long eventId, Long workOrderId, Long routeProcessId,
                                                            String outputQuantity) {
        return MesProProcessPoolEventDO.builder()
                .id(eventId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(workOrderId)
                .routeId(7001L)
                .routeProcessId(routeProcessId)
                .processId(6001L)
                .reportOutputQuantity(new BigDecimal(outputQuantity))
                .rawPayload("{\"materialDetails\":[{\"materialId\":501,\"outputQuantity\":"
                        + outputQuantity + "}]}")
                .build();
    }

    private static MesProScheduleOrderDO scheduleOrder(String quantity) {
        return MesProScheduleOrderDO.builder()
                .id(7701L)
                .workOrderId(9001L)
                .quantity(new BigDecimal(quantity))
                .status(MesProScheduleOrderStatusEnum.SCHEDULED.getStatus())
                .build();
    }

    private static MesProScheduleOrderProcessDO scheduleProcess(String plannedQuantity) {
        return MesProScheduleOrderProcessDO.builder()
                .id(8801L)
                .scheduleOrderId(7701L)
                .routeProcessId(5001L)
                .processId(6001L)
                .enabled(Boolean.TRUE)
                .productionQuantityFactor(BigDecimal.ONE)
                .plannedQuantity(new BigDecimal(plannedQuantity))
                .reportedQuantity(BigDecimal.ZERO)
                .remainingQuantity(new BigDecimal(plannedQuantity))
                .build();
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static MesTeamLeaderOrderProcessTarget target(String plannedQuantity) {
        return new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal(plannedQuantity),
                BigDecimal.ONE, new BigDecimal(plannedQuantity));
    }
}
