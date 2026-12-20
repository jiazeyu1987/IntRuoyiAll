package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesPqcProcessInspectionAggregationServiceTest {

    @Mock
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Mock
    private MesPqcInspectionPieceDetailMapper pieceDetailMapper;
    @Mock
    private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Mock
    private MesProcessPoolSubmissionReviewMapper reviewMapper;

    private MesPqcProcessInspectionAggregationService service;

    @BeforeEach
    void setUp() {
        service = new MesPqcProcessInspectionAggregationServiceImpl(pqcRecordMapper, eventMapper, pqcTaskMapper,
                pieceDetailMapper, aggregateDetailMapper, reviewMapper);
    }

    @Test
    void correctionRefreshCannotBeUsedAsFirstAggregationOrReplaySameReview() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        assertThrows(ServiceException.class, () -> service.refreshCorrectedPqcSubmission(1001L, 7000L, 7001L));
        assertThrows(ServiceException.class, () -> service.refreshCorrectedPqcSubmission(1001L, 7000L, 7000L));
        verify(aggregateDetailMapper, never()).deleteByEventId(any());
        verify(aggregateDetailMapper, never()).insertBatch(any());
    }

    @Test
    void shouldAggregateApprovedPqcSubmissionsForActiveOrderDuringP2Only() {
        MesPqcInspectionTaskDO confirmedTask = submittedTask()
                .setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .setSubmittedEventId(1001L);
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(confirmedTask));
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord(), pendingRecord());
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(approvedPqcReview());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(confirmedTask);
        when(pieceDetailMapper.selectListByTaskId(8001L)).thenReturn(pieceDetails());
        when(aggregateDetailMapper.insertBatch(any())).thenReturn(true);
        when(pqcRecordMapper.updateProcessInspectionAggregatedIfPending(eq(100L), eq(1001L), eq(7001L),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(1);

        service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, false, Set.of());

        verify(reviewMapper).selectLatestByEventIdForUpdate(1001L);
        verify(aggregateDetailMapper).insertBatch(any());
        verify(pqcTaskMapper, never()).updateConfirmedIfSubmitted(any(), any(), any());
    }

    @Test
    void partialCompletionUsesConfirmedEvidenceWithoutPromotingUnreviewedTasks() {
        var confirmed = submittedTask().setTaskStatus("CONFIRMED").setSubmittedEventId(1001L);
        var unreviewed = submittedTask().setId(8002L).setSubmittedEventId(1002L);
        var pending = submittedTask().setId(8003L).setTaskStatus("PENDING");
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(unreviewed, pending, confirmed));
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(aggregatedRecord());
        when(aggregateDetailMapper.selectListByEventId(1001L))
                .thenReturn(List.of(MesPqcProcessInspectionAggregateDetailDO.builder().id(1L).build()));

        service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, true, Set.of());

        verify(pqcRecordMapper, never()).selectByEventId(1002L);
        verify(reviewMapper, never()).selectLatestByEventIdForUpdate(any());
        verify(pqcTaskMapper, never()).updateConfirmedIfSubmitted(any(), any(), any());
    }

    @Test
    void partialCompletionSkipsUnreviewedTasksButStillRequiresValidReviewForConfirmedTask() {
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(submittedTask().setSubmittedEventId(1002L)));
        service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, true, Set.of());
        org.mockito.Mockito.verifyNoInteractions(aggregateDetailMapper, reviewMapper, pqcRecordMapper);

        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(submittedTask().setTaskStatus("CONFIRMED").setSubmittedEventId(1001L)));
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, true, Set.of()));
        verify(aggregateDetailMapper, never()).insertBatch(any());
    }

    @Test
    void onlyConfirmedIncompleteInspectionCanHaveNoTasksAndNullReadAlwaysFails() {
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of()).thenReturn(List.of()).thenReturn(null);
        service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, true, Set.of());
        assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, false, Set.of()));
        assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, true, Set.of()));
        org.mockito.Mockito.verifyNoInteractions(aggregateDetailMapper, reviewMapper, pqcRecordMapper);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void formalConcessionDoesNotInventAnApprovalOrAggregate(boolean partial) {
        var conceded = submittedTask().setSubmittedEventId(1001L);
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L)).thenReturn(List.of(conceded));

        service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, partial, Set.of(conceded.getId()));

        assertEquals("SUBMITTED", conceded.getTaskStatus());
        verify(pqcTaskMapper, never()).updateConfirmedIfSubmitted(any(), any(), any());
        org.mockito.Mockito.verifyNoInteractions(aggregateDetailMapper, reviewMapper, pqcRecordMapper);
    }

    @Test
    void historicTaskCannotBeAggregatedFromAnOldEvent() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));
        org.mockito.Mockito.verifyNoInteractions(aggregateDetailMapper, pieceDetailMapper);
    }

    @Test
    void normalCompletionStillRejectsUnreviewedSubmission() {
        when(pqcTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(8101L))
                .thenReturn(List.of(submittedTask().setSubmittedEventId(1001L)));
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());

        assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmissionsForActiveOrder(8101L, false, Set.of()));
        verify(aggregateDetailMapper, never()).insertBatch(any());
    }

    @Test
    void shouldPersistStructuredAggregateDetailsAndMarkRecordAggregatedByApprovedReview() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(submittedTask());
        when(pieceDetailMapper.selectListByTaskId(8001L)).thenReturn(pieceDetails());
        when(aggregateDetailMapper.insertBatch(any())).thenReturn(true);
        when(pqcRecordMapper.updateProcessInspectionAggregatedIfPending(eq(100L), eq(1001L), eq(7001L),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(1);
        when(pqcTaskMapper.updateConfirmedIfSubmitted(eq(8001L), eq("SUBMITTED"), eq("CONFIRMED")))
                .thenReturn(1);

        service.aggregateApprovedPqcSubmission(1001L, 7001L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesPqcProcessInspectionAggregateDetailDO>> aggregateCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(aggregateDetailMapper).insertBatch(aggregateCaptor.capture());
        List<MesPqcProcessInspectionAggregateDetailDO> aggregateRows =
                List.copyOf(aggregateCaptor.getValue());
        assertEquals(2, aggregateRows.size());
        MesPqcProcessInspectionAggregateDetailDO pressure = aggregateRows.get(0);
        assertEquals(100L, pressure.getTenantId());
        assertEquals(9001L, pressure.getSourcePqcRecordId());
        assertEquals(2L, pressure.getSourcePieceDetailId());
        assertEquals(1001L, pressure.getEventId());
        assertEquals(7001L, pressure.getReviewId());
        assertEquals(5001L, pressure.getProductionSubmitEventId());
        assertEquals(8001L, pressure.getPqcTaskId());
        assertEquals(8101L, pressure.getActiveOrderId());
        assertEquals(2001L, pressure.getWorkOrderId());
        assertEquals(3001L, pressure.getRouteId());
        assertEquals(3101L, pressure.getRouteVersionId());
        assertEquals(4001L, pressure.getRouteProcessId());
        assertEquals(4002L, pressure.getProcessId());
        assertEquals(6001L, pressure.getRegulationVersionId());
        assertEquals("PATROL", pressure.getInspectionType());
        assertEquals(1, pressure.getRoundNo());
        assertEquals(2, pressure.getActualInspectionQuantity());
        assertEquals(1, pressure.getSampleNo());
        assertEquals("pressure", pressure.getItemCode());
        assertEquals("压力", pressure.getItemName());
        assertEquals("测压", pressure.getInspectionMethod());
        assertEquals("0.60-0.80MPa", pressure.getStandardText());
        assertEquals(new BigDecimal("0.600000"), pressure.getStandardLowerLimit());
        assertEquals(new BigDecimal("0.800000"), pressure.getStandardUpperLimit());
        assertEquals("MPa", pressure.getStandardUnit());
        assertEquals(3, pressure.getStandardPrecision());
        assertEquals(9101L, pressure.getSelectedEquipmentId());
        assertEquals("EQ-PRESS", pressure.getSelectedEquipmentCode());
        assertEquals("压力表", pressure.getSelectedEquipmentName());
        assertEquals("SN-P-001", pressure.getSelectedEquipmentNumber());
        assertEquals("0.72", pressure.getMeasuredValue());
        assertEquals(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS, pressure.getJudgement());
        ArgumentCaptor<LocalDateTime> aggregatedAtCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(pqcRecordMapper).updateProcessInspectionAggregatedIfPending(eq(100L), eq(1001L), eq(7001L),
                aggregatedAtCaptor.capture());
        verify(pqcTaskMapper).updateConfirmedIfSubmitted(8001L, "SUBMITTED", "CONFIRMED");
        assertNotNull(aggregatedAtCaptor.getValue());
        assertTrue(aggregateRows.stream().allMatch(row -> aggregatedAtCaptor.getValue().equals(row.getAggregatedAt())));
    }

    @Test
    void missingPqcRecordKeepsBusinessErrorWithoutFormattingErrorLog() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(
                cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            ServiceException error = assertThrows(ServiceException.class,
                    () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));
            assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RECORD_REQUIRED.getMsg(), error.getMessage());
            assertTrue(appender.list.isEmpty());
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void shouldFailFastWhenApprovedSubmissionHasNoPqcRecord() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RECORD_REQUIRED.getCode(), ex.getCode());
        verify(pqcRecordMapper, never()).updateProcessInspectionAggregatedIfPending(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectAlreadyAggregatedPqcRecord() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(aggregatedRecord());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_PROCESS_INSPECTION_ALREADY_AGGREGATED.getCode(),
                ex.getCode());
        verify(pqcRecordMapper, never()).updateProcessInspectionAggregatedIfPending(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectConcurrentDuplicateAggregationWhenPendingWasConsumed() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(submittedTask());
        when(pieceDetailMapper.selectListByTaskId(8001L)).thenReturn(pieceDetails());
        when(pqcRecordMapper.updateProcessInspectionAggregatedIfPending(eq(100L), eq(1001L), eq(7001L),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_PROCESS_INSPECTION_ALREADY_AGGREGATED.getCode(),
                ex.getCode());
        verify(aggregateDetailMapper, never()).insertBatch(any());
        verify(pqcTaskMapper, never()).updateConfirmedIfSubmitted(any(), any(), any());
    }

    @Test
    void shouldFailFastWhenSubmittedTaskCannotBeConfirmedAfterApprovedAggregation() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(submittedTask());
        when(pieceDetailMapper.selectListByTaskId(8001L)).thenReturn(pieceDetails());
        when(pqcRecordMapper.updateProcessInspectionAggregatedIfPending(eq(100L), eq(1001L), eq(7001L),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class))).thenReturn(1);
        when(pqcTaskMapper.updateConfirmedIfSubmitted(8001L, "SUBMITTED", "CONFIRMED")).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RECORD_REQUIRED.getCode(), ex.getCode());
        verify(pqcTaskMapper).updateConfirmedIfSubmitted(8001L, "SUBMITTED", "CONFIRMED");
        verify(aggregateDetailMapper, never()).insertBatch(any());
    }

    @Test
    void shouldRejectCrossTenantPqcEventBeforeAggregation() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(withTenant(pqcEvent(), 200L));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(), ex.getCode());
        verify(pieceDetailMapper, never()).selectListByTaskId(any());
        verify(aggregateDetailMapper, never()).insertBatch(any());
        verify(pqcRecordMapper, never()).updateProcessInspectionAggregatedIfPending(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void shouldRejectAggregationWhenFormalPqcPieceDetailsAreMissing() {
        when(pqcRecordMapper.selectByEventId(1001L)).thenReturn(pendingRecord());
        when(eventMapper.selectById(1001L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectInitialByIdForUpdate(8001L)).thenReturn(submittedTask());
        when(pieceDetailMapper.selectListByTaskId(8001L)).thenReturn(List.of());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.aggregateApprovedPqcSubmission(1001L, 7001L));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_PQC_RECORD_REQUIRED.getCode(), ex.getCode());
        verify(aggregateDetailMapper, never()).insertBatch(any());
        verify(pqcRecordMapper, never()).updateProcessInspectionAggregatedIfPending(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private static MesProProcessPoolPqcRecordDO pendingRecord() {
        return withTenant(MesProProcessPoolPqcRecordDO.builder()
                .id(9001L)
                .eventId(1001L)
                .productionSubmitEventId(5001L)
                .workOrderId(2001L)
                .routeId(3001L)
                .qaProcessId(6101L)
                .processInspectionAggregationStatus(
                        MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_PENDING)
                .build(), 100L);
    }

    private static MesProProcessPoolPqcRecordDO aggregatedRecord() {
        return withTenant(MesProProcessPoolPqcRecordDO.builder()
                .id(9001L)
                .eventId(1001L)
                .processInspectionAggregationStatus(
                        MesProProcessPoolPqcRecordDO.PROCESS_INSPECTION_AGGREGATION_STATUS_AGGREGATED)
                .processInspectionReviewId(7000L)
                .processInspectionAggregatedAt(LocalDateTime.of(2026, 8, 3, 18, 0))
                .build(), 100L);
    }

    private static MesProProcessPoolEventDO pqcEvent() {
        return withTenant(MesProProcessPoolEventDO.builder()
                .id(1001L)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .workOrderId(2001L)
                .routeId(3001L)
                .qaProcessId(6101L)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK")
                .feedbackSourceId(8001L)
                .recordbookSourceType("MES_PQC_INSPECTION_TASK")
                .recordbookSourceId(8001L)
                .build(), 100L);
    }

    private static MesPqcInspectionTaskDO submittedTask() {
        return withTenant(MesPqcInspectionTaskDO.builder()
                .id(8001L)
                .activeOrderId(8101L)
                .workOrderId(2001L)
                .routeId(3001L)
                .routeVersionId(3101L)
                .routeProcessId(4001L)
                .processId(4002L)
                .qaProcessId(6101L)
                .regulationVersionId(6001L)
                .inspectionType("PATROL")
                .businessDate(LocalDate.of(2026, 8, 5))
                .shiftCode("DAY")
                .roundNo(1)
                .actualInspectionQuantity(2)
                .taskStatus("SUBMITTED")
                .build(), 100L);
    }

    private static List<MesPqcInspectionPieceDetailDO> pieceDetails() {
        return List.of(
                withTenant(MesPqcInspectionPieceDetailDO.builder()
                        .id(2L)
                        .taskId(8001L)
                        .sampleNo(1)
                        .itemCode("pressure")
                        .itemName("压力")
                        .inspectionMethod("测压")
                        .standardText("0.60-0.80MPa")
                        .selectedEquipmentId(9101L)
                        .selectedEquipmentCode("EQ-PRESS")
                        .selectedEquipmentName("压力表")
                        .selectedEquipmentNumber("SN-P-001")
                        .standardLowerLimit(new BigDecimal("0.600000"))
                        .standardUpperLimit(new BigDecimal("0.800000"))
                        .standardUnit("MPa")
                        .standardPrecision(3)
                        .resultType("NUMBER")
                        .itemResult("0.72")
                        .measuredValue("0.72")
                        .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                        .build(), 100L),
                withTenant(MesPqcInspectionPieceDetailDO.builder()
                        .id(3L)
                        .taskId(8001L)
                        .sampleNo(2)
                        .itemCode("pressure")
                        .itemName("压力")
                        .inspectionMethod("测压")
                        .standardText("0.60-0.80MPa")
                        .selectedEquipmentId(9101L)
                        .selectedEquipmentCode("EQ-PRESS")
                        .selectedEquipmentName("压力表")
                        .selectedEquipmentNumber("SN-P-001")
                        .standardLowerLimit(new BigDecimal("0.600000"))
                        .standardUpperLimit(new BigDecimal("0.800000"))
                        .standardUnit("MPa")
                        .standardPrecision(3)
                        .resultType("NUMBER")
                        .itemResult("0.73")
                        .measuredValue("0.73")
                        .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                        .build(), 100L));
    }

    private static MesProcessPoolSubmissionReviewDO approvedPqcReview() {
        return MesProcessPoolSubmissionReviewDO.builder()
                .id(7001L)
                .eventId(1001L)
                .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC)
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .build();
    }

    private static <T extends TenantBaseDO> T withTenant(T object, Long tenantId) {
        object.setTenantId(tenantId);
        return object;
    }
}
