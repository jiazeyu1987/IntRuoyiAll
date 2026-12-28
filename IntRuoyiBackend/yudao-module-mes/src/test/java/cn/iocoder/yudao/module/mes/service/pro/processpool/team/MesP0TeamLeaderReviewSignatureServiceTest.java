package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolQuantityFragmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesTeamLeaderReviewSignatureContext;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolFifoAllocationService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesP0TeamLeaderReviewSignatureServiceTest {

    private static final Long EVENT_ID = 1001L;
    private static final Long LEADER_USER_ID = 3001L;
    private static final Long REVIEW_SIGNATURE_ID = 9101L;
    private static final Long REVIEW_SIGNATURE_USER_ID = 3001L;
    private static final String REVIEW_SIGNATURE_SNAPSHOT = "{\"signature\":\"team-leader-review\"}";
    private static final String SIGNATURE_PASSWORD = "leader-password";

    @Mock
    private MesTeamLeaderScopeService scopeService;
    @Mock
    private MesProProcessPoolEventMapper eventMapper;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper revisionMapper;
    @Mock
    private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProWorkOrderMapper workOrderMapper;
    @Mock
    private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;
    @Mock
    private MesProProcessPoolQuantityFragmentMapper quantityFragmentMapper;
    @Mock
    private MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Mock
    private MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    @Mock
    private MesProcessPoolFifoAllocationService processPoolFifoAllocationService;
    @Mock
    private MesTeamLeaderOrderProcessTargetService orderProcessTargetService;
    @Mock
    private MesTeamLeaderOrderProcessCompletionService orderProcessCompletionService;
    @Mock
    private MesPqcProcessInspectionAggregationService processInspectionAggregationService;
    @Mock
    private MesWorkOrderAbnormalStateService abnormalStateService;
    @Mock
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @Mock
    private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock
    private GxpAuditService gxpAuditService;

    private MesTeamLeaderSubmissionReviewService submissionReviewService;
    private MesTeamLeaderReportConfirmationService reportConfirmationService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(snapshotMapper.selectListByActiveOrderAndProcessForUpdate(
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(invocation -> List.of(MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .activeOrderId(invocation.getArgument(0)).routeProcessId(5001L)
                        .processId(invocation.getArgument(1)).overagePercentSnapshot(BigDecimal.ZERO)
                        .erpFixedQuantitySnapshot(new BigDecimal("80"))
                        .productionConfigSnapshotJson("{\"outputMaterialIds\":[]}").build()));
        org.mockito.Mockito.lenient().when(snapshotMapper.selectByActiveOrderAndProcess(
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong())).thenAnswer(invocation ->
                MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                        .activeOrderId(invocation.getArgument(0)).routeProcessId(invocation.getArgument(1))
                        .processId(invocation.getArgument(2))
                        .productionConfigSnapshotJson("{\"outputMaterialIds\":[]}").build());
        submissionReviewService = new MesTeamLeaderSubmissionReviewServiceImpl(scopeService, eventMapper, reviewMapper,
                processInspectionAggregationService);
        // Actual open freeze authority; persistence reads are boundaries for this signature/transaction fixture.
        var openFreeze = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(openFreeze,"reviewMapper",org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper.class));
        var openOrders = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class);
        org.mockito.Mockito.lenient().when(openOrders.selectByIdForUpdate(org.mockito.ArgumentMatchers.anyLong())).thenAnswer(call ->
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(call.getArgument(0)).temporaryFrozen(false).build());
        org.springframework.test.util.ReflectionTestUtils.setField(openFreeze,"workOrderMapper",openOrders);
        org.springframework.test.util.ReflectionTestUtils.setField(submissionReviewService,"nonconformanceReviewService",openFreeze);
        { org.springframework.test.util.ReflectionTestUtils.setField(submissionReviewService, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        { org.springframework.test.util.ReflectionTestUtils.setField(submissionReviewService, "returnCorrectionResolver", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesSignedReturnCorrectionResolver.class)); }
        ReflectionTestUtils.setField(submissionReviewService, "signatureService", signatureService);
        ReflectionTestUtils.setField(submissionReviewService, "revisionMapper", revisionMapper);
        ReflectionTestUtils.setField(submissionReviewService, "gxpAuditService", gxpAuditService);
        org.springframework.test.util.ReflectionTestUtils.setField(submissionReviewService, "workflowSignatureLockService",
                mock(cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService.class));
        ReflectionTestUtils.setField(submissionReviewService, "affectedStateCollector",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector.class));
        ReflectionTestUtils.setField(submissionReviewService, "pqcTaskMapper", pqcTaskMapper);
        ReflectionTestUtils.setField(submissionReviewService, "activeOrderMapper", activeOrderMapper);
        ReflectionTestUtils.setField(submissionReviewService, "releaseStateService", mock(MesReportAllocationReleaseStateService.class));
        lenient().when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder().setBusinessStatus("ACTIVE"));
        var reviewTask = pqcTask(80).setActiveOrderId(8101L).setSubmittedEventId(EVENT_ID);
        lenient().when(pqcTaskMapper.selectById(5101L)).thenReturn(reviewTask);
        lenient().when(pqcTaskMapper.selectInitialByIdForUpdate(5101L)).thenReturn(reviewTask);
        MesTeamLeaderFifoAllocationService fifoAllocationService =
                new MesTeamLeaderFifoAllocationService(activeOrderMapper, workOrderMapper, allocationMapper,
                        orderProcessTargetService, abnormalStateService, eventMapper, snapshotMapper);
        { org.springframework.test.util.ReflectionTestUtils.setField(fifoAllocationService, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        reportConfirmationService = new MesTeamLeaderReportConfirmationServiceImpl(scopeService, eventMapper,
                activeOrderMapper, workOrderMapper, reviewMapper, allocationMapper, quantityFragmentMapper,
                pqcRecordMapper, fifoAllocationService, processPoolFifoAllocationService, pqcTaskMapper,
                pqcPieceDetailMapper, orderProcessTargetService, orderProcessCompletionService,
                abnormalStateService, reportManagementSummaryService);
        { org.springframework.test.util.ReflectionTestUtils.setField(reportConfirmationService, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        ReflectionTestUtils.setField(reportConfirmationService, "signatureService", signatureService);
        ReflectionTestUtils.setField(reportConfirmationService, "snapshotMapper", snapshotMapper);
        lenient().when(signatureService.recordTeamLeaderReviewSignature(anyLong(), any(), any(),
                eq("PROCESS_POOL_EVENT"), eq(1001L), any()))
                .thenReturn(REVIEW_SIGNATURE_ID);
        lenient().when(signatureService.recordTeamLeaderReviewSignature(anyLong(), any(), any(), any(), any(), any()))
                .thenReturn(REVIEW_SIGNATURE_ID);
        lenient().when(signatureService.recordTeamLeaderReviewSignature(anyLong(), any(), any(),
                any(MesTeamLeaderReviewSignatureContext.class))).thenReturn(REVIEW_SIGNATURE_ID);
    }

    @Test
    void reviewSubmissionShouldRejectMissingReviewSignatureBeforePersistingReview() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> submissionReviewService.reviewSubmission(unsignedReviewReq()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(), ex.getCode());
        verify(eventMapper, never()).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
    }

    @Test
    void reviewSubmissionShouldUseLeaderIdentityForServerSignature() {
        MesTeamLeaderSubmissionReviewReqBO reqBO = signedReviewReq();
        set(reqBO, "setLeaderType", String.class, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC);
        reqBO.setExpectedReviews(List.of(firstDisplayedPqcContext()));
        set(reqBO, "setReviewSignatureUserId", Long.class, 3999L);
        when(eventMapper.selectById(EVENT_ID)).thenReturn(pqcReviewEvent());
        when(eventMapper.selectByIdForUpdate(EVENT_ID)).thenReturn(pqcReviewEvent());
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7001L);
            return 1;
        });

        Long reviewId = submissionReviewService.reviewSubmission(reqBO);

        assertEquals(7001L, reviewId);
        ArgumentCaptor<MesTeamLeaderReviewSignatureContext> context =
                ArgumentCaptor.forClass(MesTeamLeaderReviewSignatureContext.class);
        verify(signatureService).recordTeamLeaderReviewSignature(eq(LEADER_USER_ID),
                eq(SIGNATURE_PASSWORD), eq("组长复核:PQC:1001:APPROVED"), context.capture());
        assertEquals(EVENT_ID, context.getValue().eventId());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED, context.getValue().reviewStatus());
        assertEquals(MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(pqcReviewEvent().getRawPayload()),
                context.getValue().payloadHash());
        assertNull(context.getValue().revisionId());
        assertNull(context.getValue().revisionSignatureId());
        assertNull(context.getValue().supersededReviewId());
        verify(signatureService, never()).recordTeamLeaderReviewSignature(
                anyLong(), any(), any(), any(), any(), any());
    }

    @Test
    void reviewSubmissionShouldIgnoreClientReviewSignatureSnapshotBeforeEventLookup() {
        MesTeamLeaderSubmissionReviewReqBO reqBO = signedReviewReq();
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, "   ");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> submissionReviewService.reviewSubmission(reqBO));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(eventMapper).selectById(EVENT_ID);
        verify(eventMapper, never()).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
    }

    @Test
    void reviewSubmissionShouldIgnoreMalformedClientReviewSignatureSnapshotBeforeEventLookup() {
        MesTeamLeaderSubmissionReviewReqBO reqBO = signedReviewReq();
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, "not-json");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> submissionReviewService.reviewSubmission(reqBO));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(eventMapper).selectById(EVENT_ID);
        verify(eventMapper, never()).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
    }

    @Test
    void reviewSubmissionShouldPersistStructuredReviewSignature() {
        MesTeamLeaderSubmissionReviewReqBO reqBO = signedReviewReq();
        set(reqBO, "setLeaderType", String.class, MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC);
        reqBO.setExpectedReviews(List.of(firstDisplayedPqcContext()));
        when(eventMapper.selectById(EVENT_ID)).thenReturn(pqcReviewEvent());
        when(eventMapper.selectByIdForUpdate(EVENT_ID)).thenReturn(pqcReviewEvent());
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7001L);
            return 1;
        });

        Long reviewId = submissionReviewService.reviewSubmission(reqBO);

        assertEquals(7001L, reviewId);
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(captor.capture());
        MesProcessPoolSubmissionReviewDO review = captor.getValue();
        assertEquals(REVIEW_SIGNATURE_ID, review.getReviewSignatureId());
        assertEquals(REVIEW_SIGNATURE_USER_ID, review.getReviewSignatureUserId());
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"signatureId\":" + REVIEW_SIGNATURE_ID));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actorId\":" + LEADER_USER_ID));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actionType\":\"TEAM_LEADER_REVIEW\""));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"payloadHash\":\""
                + MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(pqcReviewEvent().getRawPayload()) + "\""));
    }

    @Test
    void confirmSubmissionShouldRejectMissingReviewSignatureBeforeReviewOrAllocationWrites() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> reportConfirmationService.confirmSubmission(unsignedConfirmReq()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(), ex.getCode());
        verify(eventMapper, never()).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void confirmSubmissionShouldIgnoreClientReviewSignatureSnapshotBeforeEventLookup() {
        MesTeamLeaderReportConfirmationReqBO reqBO = signedConfirmReq();
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, "   ");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> reportConfirmationService.confirmSubmission(reqBO));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(eventMapper).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void confirmSubmissionShouldIgnoreMalformedClientReviewSignatureSnapshotBeforeEventLookup() {
        MesTeamLeaderReportConfirmationReqBO reqBO = signedConfirmReq();
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, "not-json");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> reportConfirmationService.confirmSubmission(reqBO));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(eventMapper).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void confirmSubmissionShouldIgnoreClientReviewSignatureUserBeforeEventLookup() {
        MesTeamLeaderReportConfirmationReqBO reqBO = signedConfirmReq();
        set(reqBO, "setReviewSignatureUserId", Long.class, 3999L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> reportConfirmationService.confirmSubmission(reqBO));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REVISION_EVENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(eventMapper).selectByIdForUpdate(EVENT_ID);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void confirmSubmissionShouldPersistReviewSignatureOnApprovalReview() {
        when(eventMapper.selectByIdForUpdate(EVENT_ID)).thenReturn(event("{\"outputQuantity\":80}"));
        org.mockito.Mockito.lenient().when(eventMapper.selectById(EVENT_ID)).thenReturn(event("{\"outputQuantity\":80}"));
        when(allocationMapper.selectListByEventIdForUpdate(EVENT_ID)).thenReturn(List.of());
        when(pqcRecordMapper.selectListByProductionSubmitEventId(EVENT_ID)).thenReturn(List.of(
                pqcRecord(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)));
        when(eventMapper.selectByIdForUpdate(1101L)).thenReturn(pqcEvent());
        when(pqcTaskMapper.selectByIdForUpdate(5101L)).thenReturn(pqcTask(80));
        when(pqcPieceDetailMapper.selectListByTaskId(5101L)).thenReturn(successPqcPieces(80));
        MesProcessPoolActiveOrderDO activeOrder = activeOrder();
        when(activeOrderMapper.selectActiveListByLeader(LEADER_USER_ID)).thenReturn(List.of(activeOrder));
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder()));
        when(allocationMapper.selectListByWorkOrderIdsAndProcessForUpdate(List.of(9001L), 5001L, 6001L))
                .thenReturn(List.of());
        when(orderProcessTargetService.requireTarget(activeOrder, 5001L, 6001L)).thenReturn(target("80"));
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7002L);
            return 1;
        });
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(Boolean.TRUE);

        Long reviewId = reportConfirmationService.confirmSubmission(signedConfirmReq());

        assertEquals(7002L, reviewId);
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        MesProcessPoolSubmissionReviewDO review = reviewCaptor.getValue();
        assertEquals(REVIEW_SIGNATURE_ID, review.getReviewSignatureId());
        assertEquals(REVIEW_SIGNATURE_USER_ID, review.getReviewSignatureUserId());
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"signatureId\":" + REVIEW_SIGNATURE_ID));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actorId\":" + LEADER_USER_ID));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actionType\":\"TEAM_LEADER_REVIEW\""));
        verify(allocationMapper).insertBatch(anyCollection());
        ArgumentCaptor<MesProProcessPoolEventDO> eventCaptor =
                ArgumentCaptor.forClass(MesProProcessPoolEventDO.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> allocationCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(orderProcessCompletionService).applyConfirmedAllocations(eventCaptor.capture(),
                allocationCaptor.capture());
        assertEquals(1001L, eventCaptor.getValue().getId());
        List<MesProcessPoolReportAllocationDO> confirmedAllocations = List.copyOf(allocationCaptor.getValue());
        assertEquals(1, confirmedAllocations.size());
        MesProcessPoolReportAllocationDO confirmedAllocation = confirmedAllocations.get(0);
        assertEquals(1001L, confirmedAllocation.getEventId());
        assertEquals(0, new BigDecimal("80").compareTo(confirmedAllocation.getAllocatedQuantity()));
        assertEquals(8101L, confirmedAllocation.getActiveOrderId());
        assertEquals(9001L, confirmedAllocation.getWorkOrderId());
        assertEquals(7002L, confirmedAllocation.getReviewId());
    }

    private static MesTeamLeaderSubmissionReviewReqBO unsignedReviewReq() {
        return MesTeamLeaderSubmissionReviewReqBO.builder()
                .eventId(EVENT_ID)
                .leaderUserId(LEADER_USER_ID)
                .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION)
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewRemark("数据一致")
                .build();
    }

    private static MesTeamLeaderSubmissionReviewReqBO signedReviewReq() {
        MesTeamLeaderSubmissionReviewReqBO reqBO = unsignedReviewReq();
        set(reqBO, "setSignaturePassword", String.class, SIGNATURE_PASSWORD);
        set(reqBO, "setReviewSignatureId", Long.class, REVIEW_SIGNATURE_ID);
        set(reqBO, "setReviewSignatureUserId", Long.class, REVIEW_SIGNATURE_USER_ID);
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, REVIEW_SIGNATURE_SNAPSHOT);
        return reqBO;
    }

    private static MesTeamLeaderReportConfirmationReqBO unsignedConfirmReq() {
        return MesTeamLeaderReportConfirmationReqBO.builder()
                .eventId(EVENT_ID)
                .leaderUserId(LEADER_USER_ID)
                .leaderType(MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION)
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .reviewRemark("确认分配")
                .allocations(List.of(MesTeamLeaderReportAllocationLineReqBO.builder()
                        .activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("80"))
                        .build()))
                .build();
    }

    private static MesTeamLeaderReportConfirmationReqBO signedConfirmReq() {
        MesTeamLeaderReportConfirmationReqBO reqBO = unsignedConfirmReq();
        set(reqBO, "setSignaturePassword", String.class, SIGNATURE_PASSWORD);
        set(reqBO, "setReviewSignatureId", Long.class, REVIEW_SIGNATURE_ID);
        set(reqBO, "setReviewSignatureUserId", Long.class, REVIEW_SIGNATURE_USER_ID);
        set(reqBO, "setReviewSignatureSnapshotJson", String.class, REVIEW_SIGNATURE_SNAPSHOT);
        return reqBO;
    }

    private static MesProProcessPoolEventDO event(String rawPayload) {
        return MesProProcessPoolEventDO.builder()
                .id(EVENT_ID)
                .poolId(100L)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(9001L)
                .routeId(4001L)
                .routeProcessId(5001L)
                .processId(6001L)
                .actualEmployeeId(2001L)
                .reportOutputQuantity(new BigDecimal("80"))
                .rawPayload(rawPayload)
                .serverSubmitTime(LocalDateTime.of(2026, 8, 3, 9, 0))
                .build();
    }

    private static MesProProcessPoolEventDO pqcReviewEvent() {
        return MesProProcessPoolEventDO.builder()
                .id(EVENT_ID)
                .poolId(100L)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .workOrderId(9001L)
                .routeId(4001L)
                .routeProcessId(5001L)
                .processId(6001L)
                .feedbackSourceType("MES_PQC_INSPECTION_TASK").feedbackSourceId(5101L)
                .actualEmployeeId(2001L)
                .rawPayload("{\"inspectionResult\":\"SUCCESS\"}")
                .serverSubmitTime(LocalDateTime.of(2026, 8, 3, 9, 5))
                .build();
    }

    private static MesSubmissionReviewExpectedContext firstDisplayedPqcContext() {
        return new MesSubmissionReviewExpectedContext().setEventId(EVENT_ID)
                .setPayloadHash(MesProBatchRecordExecutionFieldAuditHasher.sha256(pqcReviewEvent().getRawPayload()))
                .setRevisionId(0L).setReviewId(0L).setReviewRound(0);
    }

    private static MesProProcessPoolPqcRecordDO pqcRecord(String inspectionResult) {
        return MesProProcessPoolPqcRecordDO.builder()
                .id(1201L)
                .eventId(1101L)
                .productionSubmitEventId(EVENT_ID)
                .inspectionResult(inspectionResult)
                .serverSubmitTime(LocalDateTime.of(2026, 8, 3, 9, 5))
                .build();
    }

    private static MesProProcessPoolEventDO pqcEvent() {
        return MesProProcessPoolEventDO.builder()
                .id(1101L)
                .poolId(100L)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION)
                .workOrderId(9001L)
                .routeId(4001L)
                .routeProcessId(5001L)
                .processId(6001L)
                .feedbackSourceId(5101L)
                .rawPayload("{\"inspectionResult\":\"SUCCESS\"}")
                .serverSubmitTime(LocalDateTime.of(2026, 8, 3, 9, 5))
                .build();
    }

    private static MesPqcInspectionTaskDO pqcTask(Integer actualInspectionQuantity) {
        return MesPqcInspectionTaskDO.builder()
                .id(5101L)
                .workOrderId(9001L)
                .routeId(4001L)
                .routeProcessId(5001L)
                .processId(6001L)
                .actualInspectionQuantity(actualInspectionQuantity)
                .taskStatus("SUBMITTED")
                .build();
    }

    private static List<MesPqcInspectionPieceDetailDO> successPqcPieces(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(sampleNo -> MesPqcInspectionPieceDetailDO.builder()
                        .id(5200L + sampleNo)
                        .taskId(5101L)
                        .sampleNo(sampleNo)
                        .itemCode("PQC-ITEM")
                        .judgement(MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                        .build())
                .toList();
    }

    private static MesProcessPoolActiveOrderDO activeOrder() {
        return MesProcessPoolActiveOrderDO.builder()
                .id(8101L)
                .leaderUserId(LEADER_USER_ID)
                .workOrderId(9001L)
                .routeId(4001L)
                .activeStatus("ACTIVE")
                .joinedAt(LocalDateTime.of(2026, 8, 3, 8, 0))
                .build();
    }

    private static MesProWorkOrderDO workOrder() {
        return MesProWorkOrderDO.builder()
                .id(9001L)
                .code("WO-9001")
                .quantity(new BigDecimal("80"))
                .build();
    }

    private static MesTeamLeaderOrderProcessTarget target(String plannedQuantity) {
        return new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("80"),
                BigDecimal.ONE, new BigDecimal(plannedQuantity));
    }

    @SuppressWarnings("unchecked")
    private static <T> void set(Object target, String setter, Class<T> type, T value) {
        try {
            Method method = target.getClass().getMethod(setter, type);
            method.invoke(target, value);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(target.getClass().getSimpleName() + " missing " + setter, ex);
        }
    }
}
