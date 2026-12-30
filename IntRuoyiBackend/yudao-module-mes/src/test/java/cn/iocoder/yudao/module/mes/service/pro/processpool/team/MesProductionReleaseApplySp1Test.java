package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditEventType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditRecorder;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesProductionReleaseApplySp1Test {

    private static final Long TENANT_ID = 1L;
    private static final Long LEADER_USER_ID = 1001L;
    private static final Long ACTIVE_ORDER_ID = 2001L;
    private static final Long WORK_ORDER_ID = 3001L;
    private static final Long ROUTE_ID = 4001L;
    private static final Long ROUTE_VERSION_ID = 4002L;
    private static final Long ROUTE_PROCESS_ID = 5001L;
    private static final Long PROCESS_ID = 6001L;
    private static final Long APPLICATION_ID = 7001L;
    private static final Long WORK_TASK_ID = 8001L;
    private static final Long PQC_ROLE_ID = 9001L;

    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock private MesProcessPoolOrderProcessCompletionMapper completionMapper;
    @Mock private MesPqcInspectionTaskMapper pqcTaskMapper;
    @Mock private MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;
    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock private MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock private MesProProcessPoolEventMapper productionEventMapper;
    @Mock private MesProductionReleaseRequiredCandidateResolver candidateResolver;
    @Mock private MesReleaseFlowAuditRecorder auditRecorder;
    @Mock private MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.productionrelease.notification.MesReleaseTaskNotificationService notificationService;

    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper reviewMapper;

    @Mock private MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort completionReceiptPort;
    @Spy private MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher sourceHasher;
    private MesTeamLeaderActiveOrderReleaseGenerationService generationService;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistenceService =
                new MesTeamLeaderActiveOrderReleaseApplicationPersistenceService(
                        applicationMapper, workTaskMapper, auditRecorder);
        var freezeService = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewServiceImpl();
        { org.springframework.test.util.ReflectionTestUtils.setField(freezeService, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(freezeService, "reviewMapper", reviewMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(freezeService, "workOrderMapper", workOrderMapper);
        generationService = new MesTeamLeaderActiveOrderReleaseGenerationService(
                activeOrderMapper, workOrderMapper, processSnapshotMapper, completionMapper,
                pqcTaskMapper, aggregateDetailMapper, allocationMapper, applicationMapper, workTaskMapper,
                persistenceService, candidateResolver, sourceHasher,
                pickListBindingMapper, freezeService);

        org.springframework.test.util.ReflectionTestUtils.setField(generationService, "completionReceiptPort", completionReceiptPort);
        org.springframework.test.util.ReflectionTestUtils.setField(generationService, "packagingAccess", org.mockito.Mockito.mock(MesPackagingLeaderAccess.class));
        org.springframework.test.util.ReflectionTestUtils.setField(generationService, "pqcCoverageService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(generationService, "productionEventMapper", productionEventMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(generationService, "concessionProgressResolver",
                new MesPqcConcessionProgressResolver(reviewMapper));
        lenient().when(productionEventMapper.selectProductionSubmitsByIdsForUpdate(List.of(5301L)))
                .thenReturn(List.of(productionEvent(5301L, ROUTE_PROCESS_ID, PROCESS_ID)));
        lenient().when(activeOrderMapper.selectByIdForUpdate(ACTIVE_ORDER_ID)).thenReturn(activeOrder());
        lenient().when(pickListBindingMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO
                        .builder().id(8801L).activeOrderId(ACTIVE_ORDER_ID).workOrderId(WORK_ORDER_ID)
                        .pickListId(8901L).sourceSnapshotHash("pick-hash").build()));
        lenient().when(workOrderMapper.selectByIdForUpdate(WORK_ORDER_ID)).thenReturn(workOrder());
        lenient().when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(ACTIVE_ORDER_ID))
                .thenReturn(List.of(snapshot()));
        lenient().when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID)))
                .thenReturn(List.of(completion(BigDecimal.TEN, "production-aggregate")));
        lenient().when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID))
                .thenReturn(List.of(pqcTask()));
        lenient().when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false))
                .thenReturn(List.of(aggregateDetail()));
        lenient().when(allocationMapper.selectListByActiveOrderIds(List.of(ACTIVE_ORDER_ID)))
                .thenReturn(List.of(allocation(BigDecimal.TEN)));
        lenient().when(candidateResolver.resolveRequiredCandidates(
                        TENANT_ID, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER))
                .thenReturn(candidates());
        lenient().doAnswer(invocation -> {
            MesProcessPoolActiveOrderReleaseApplicationDO application = invocation.getArgument(0);
            application.setId(APPLICATION_ID);
            return 1;
        }).when(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        lenient().doAnswer(invocation -> {
            MesProEdhrWorkTaskDO task = invocation.getArgument(0);
            task.setId(WORK_TASK_ID);
            return 1;
        }).when(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
        lenient().doAnswer(invocation -> {
            MesProEdhrWorkTaskDO binding=invocation.getArgument(0);
            assertEquals(WORK_TASK_ID,binding.getId());
            assertTrue(binding.getActionUrl().endsWith("&workTaskId="+WORK_TASK_ID));
            return 1;
        }).when(workTaskMapper).updateById(any(MesProEdhrWorkTaskDO.class));
        lenient().when(applicationMapper.updateById(any(MesProcessPoolActiveOrderReleaseApplicationDO.class)))
                .thenReturn(1);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void frozenWorkOrderCannotCreateNewReleaseApplicationOrTask() {
        when(workOrderMapper.selectByIdForUpdate(WORK_ORDER_ID))
                .thenReturn(workOrder().setTemporaryFrozen(true));

        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> generationService.generate(LEADER_USER_ID, command("frozen-p3")));

        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void blockingNcrCannotCreateReleaseEvenIfTemporaryFlagIsFalse() {
        when(reviewMapper.selectFirstBlockingByWorkOrderId(WORK_ORDER_ID)).thenReturn(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
                        .setId(998L).setWorkOrderId(WORK_ORDER_ID).setReviewStatus("PENDING_REVIEW"));

        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> generationService.generate(LEADER_USER_ID, command("frozen-ncr-p3")));

        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void frozenWorkOrderCanReplaySuccessfulApplicationWithoutNewWrites() {
        var existing = existingApplication().setRequestIdempotencyKey("completed-before-freeze");
        when(workOrderMapper.selectByIdForUpdate(WORK_ORDER_ID))
                .thenReturn(workOrder().setTemporaryFrozen(true));
        when(applicationMapper.selectByRequestIdempotencyKey(ACTIVE_ORDER_ID, "completed-before-freeze"))
                .thenReturn(existing);

        var replay = generationService.generate(LEADER_USER_ID, command("completed-before-freeze"));

        assertEquals(APPLICATION_ID, replay.getApplicationId());
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void applyCreatesOnlyApplicationAndOnePqcTaskWithFrozenCandidatesAndAudit() {
        MesTeamLeaderActiveOrderReleaseApplicationResult result =
                generationService.generate(LEADER_USER_ID, command("release-request-1"));

        ArgumentCaptor<MesProcessPoolActiveOrderReleaseApplicationDO> applicationCaptor =
                ArgumentCaptor.forClass(MesProcessPoolActiveOrderReleaseApplicationDO.class);
        ArgumentCaptor<MesProEdhrWorkTaskDO> taskCaptor = ArgumentCaptor.forClass(MesProEdhrWorkTaskDO.class);
        ArgumentCaptor<MesReleaseFlowAuditCommand> auditCaptor =
                ArgumentCaptor.forClass(MesReleaseFlowAuditCommand.class);
        verify(applicationMapper).insert(applicationCaptor.capture());
        verify(workTaskMapper).insert(taskCaptor.capture());
        verify(auditRecorder).record(auditCaptor.capture());

        MesProcessPoolActiveOrderReleaseApplicationDO application = applicationCaptor.getValue();
        MesProEdhrWorkTaskDO task = taskCaptor.getValue();
        String expectedBusinessKey = DigestUtil.sha256Hex(
                "PQC_RELEASE|1|2001|3001|BATCH-001|4001|4002");
        assertAll(
                () -> assertEquals(APPLICATION_ID, result.getApplicationId()),
                () -> assertEquals(WORK_TASK_ID, result.getPqcReleaseWorkTaskId()),
                () -> assertEquals("BATCH-001", result.getBatchCode()),
                () -> assertEquals(ROUTE_ID, result.getRouteId()),
                () -> assertEquals(ROUTE_VERSION_ID, result.getRouteVersionId()),
                () -> assertEquals(MesReleaseFlowStatus.PQC_RELEASE_PENDING, result.getStatus()),
                () -> assertEquals(1, result.getVersion()),
                () -> assertNotNull(result.getSourceSnapshotHash()),
                () -> assertEquals(expectedBusinessKey, application.getBusinessIdempotencyKey()),
                () -> assertNull(application.getBatchExecutionId()),
                () -> assertNull(application.getReleaseTransactionId()),
                () -> assertNull(application.getReleaseApprovalWorkTaskId()),
                () -> assertEquals(MesReleaseFlowStatus.PQC_RELEASE_PENDING, application.getApplicationStatus()),
                () -> assertEquals("PQC_PRODUCTION_RELEASE", task.getTaskType()),
                () -> assertEquals("RELEASE_APPLICATION", task.getBusinessScopeType()),
                () -> assertEquals(APPLICATION_ID, task.getBusinessScopeId()),
                () -> assertNull(task.getBatchExecutionId()),
                () -> assertNull(task.getBatchTaskId()),
                () -> assertNull(task.getRouteProcessId()),
                () -> assertEquals("ROLE", task.getCandidateSourceType()),
                () -> assertEquals(PQC_ROLE_ID, task.getCandidateSourceId()),
                () -> assertEquals("7101,7102", task.getCandidateUserSnapshot()),
                () -> assertEquals(MesProEdhrWorkTaskStatus.TODO, task.getStatus()),
                () -> assertEquals(MesReleaseFlowAuditEventType.PQC_PRODUCTION_RELEASE_APPLIED,
                        auditCaptor.getValue().getEventType()),
                () -> assertEquals(APPLICATION_ID, auditCaptor.getValue().getApplicationId()),
                () -> assertEquals(WORK_TASK_ID, auditCaptor.getValue().getWorkTaskId()));
    }

    @Test
    void explicitlyMissingPickListIsKeptEmptyInApplicationSource() {
        when(pickListBindingMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of());
        when(completionReceiptPort.getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID))
                .thenReturn(emptyPickReceipt("PICK_LIST_MISSING"));
        var result = generationService.generate(LEADER_USER_ID, command("missing-pick"));
        assertNotNull(result.getApplicationId());
        assertTrue(capturedSource().pickListBindings().isEmpty());
    }

    @Test
    void otherExceptionsAndAnotherOrdersReceiptCannotWaivePickList() {
        when(pickListBindingMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of());
        when(completionReceiptPort.getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID)).thenReturn(
                emptyPickReceipt("PRODUCTION_INCOMPLETE"), emptyPickReceipt("PICK_LIST_MISSING").setActiveOrderId(777L));
        for (String key : List.of("other-issue", "wrong-order")) {
            var failure = assertThrows(MesReleaseFlowBlockerException.class,
                    () -> generationService.generate(LEADER_USER_ID, command(key)));
            assertBlocker(failure, MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED);
        }
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
    }

    @Test
    void nullOrBrokenPickBindingCannotBeTreatedAsAnEmptyList() {
        var broken = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO();
        when(pickListBindingMapper.selectListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(null).thenReturn(List.of(broken));
        for (String key : List.of("null-list", "broken-row")) {
            var failure = assertThrows(MesReleaseFlowBlockerException.class,
                    () -> generationService.generate(LEADER_USER_ID, command(key)));
            assertBlocker(failure, MesReleaseFlowBlockerType.FROZEN_ROUTE_SOURCE_REQUIRED);
        }
        verify(completionReceiptPort, never()).getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID);
    }

    private static MesFlow6CompletionBackfillReceipt emptyPickReceipt(String code) {
        return new MesFlow6CompletionBackfillReceipt().setReceiptId(8811L).setReceiptHash("frozen")
                .setStatus(MesFlow6CompletionBackfillReceipt.STATUS_BACKFILL_SUCCEEDED)
                .setTenantId(TENANT_ID).setActiveOrderId(ACTIVE_ORDER_ID).setWorkOrderId(WORK_ORDER_ID)
                .setRouteId(ROUTE_ID).setRouteVersionId(ROUTE_VERSION_ID).setBatchCode("BATCH-001")
                .setPickListSources(List.of()).setFormalSourceSnapshotJson("""
                        {"pickListBindings":[],"pickListBindingItems":{},"orderExceptions":[{"code":"%s","message":"异常"}]}
                        """.formatted(code));
    }

    @Test
    void correctionCannotReuseOriginalIncompleteConfirmationInsteadOfInspection() {
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID))
                .thenReturn(List.of(pqcTask().setTaskStatus("PENDING")));
        var failure = assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generateCorrection(
                LEADER_USER_ID, command("correction-incomplete").setConfirmIncompleteProgress(true), 6999L));
        assertBlocker(failure, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
    }

    @Test
    void correctionRegeneratesFormalSourcesAndCurrentPqcCandidatesWithoutRewritingRejectedRound() {
        var rejected = existingApplication().setId(6999L).setApplicationStatus("PQC_RELEASE_REJECTED")
                .setPqcDecision("REJECT").setPqcRejectReason("成品检文件不完整");
        lenient().when(applicationMapper.selectLatestByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(rejected);
        var result = generationService.generateCorrection(LEADER_USER_ID, command("correction-new-round"), rejected.getId());
        var newApplication = ArgumentCaptor.forClass(MesProcessPoolActiveOrderReleaseApplicationDO.class);
        verify(applicationMapper).insert(newApplication.capture());
        assertEquals(APPLICATION_ID, result.getApplicationId());
        assertNotEquals(rejected.getId(), result.getApplicationId());
        assertEquals(DigestUtil.sha256Hex(rejected.getBusinessIdempotencyKey() + "|CORRECTION:6999"),
                newApplication.getValue().getBusinessIdempotencyKey());
        assertEquals("PQC_RELEASE_PENDING", newApplication.getValue().getApplicationStatus());
        assertEquals("PQC_RELEASE_REJECTED", rejected.getApplicationStatus());
        assertEquals("成品检文件不完整", rejected.getPqcRejectReason());
        verify(candidateResolver).resolveRequiredCandidates(TENANT_ID, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER);
    }

    @Test
    void withdrawnRequestCannotReplayButCompletedInspectionCanStartANewRound() {
        var old = existingApplication().setId(6999L).setApplicationStatus("PQC_RELEASE_WITHDRAWN")
                .setRequestIdempotencyKey("withdrawn-request");
        when(applicationMapper.selectLastWithdrawnId(ACTIVE_ORDER_ID)).thenReturn(java.util.Optional.of(old.getId()));
        when(applicationMapper.selectByRequestIdempotencyKey(ACTIVE_ORDER_ID, "withdrawn-request")).thenReturn(old);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> generationService.replayExisting(LEADER_USER_ID, command("withdrawn-request")));
        assertEquals(APPLICATION_ID, generationService.generate(LEADER_USER_ID, command("completed-again")).getApplicationId());
        var next = ArgumentCaptor.forClass(MesProcessPoolActiveOrderReleaseApplicationDO.class);
        verify(applicationMapper).insert(next.capture());
        assertEquals(DigestUtil.sha256Hex("PQC_RELEASE|1|2001|3001|BATCH-001|4001|4002|WITHDRAWN:6999"),
                next.getValue().getBusinessIdempotencyKey());
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
        assertEquals("PQC_RELEASE_WITHDRAWN", old.getApplicationStatus());
    }

    @Test
    void ordinaryApplyReadsLatestCorrectionRoundInsteadOfOriginalBusinessKey() {
        var current = existingApplication().setId(7002L).setRequestIdempotencyKey("correction-new-round");
        when(applicationMapper.selectLatestByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(current);
        var replay = generationService.generate(LEADER_USER_ID, command("ordinary-refresh"));
        assertEquals(7002L, replay.getApplicationId());
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void allConcededKeepsOriginalSubmissionAndQaEvidenceWithoutOrdinaryDetails() {
        var conceded = concededTask();
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(conceded));
        when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false)).thenReturn(List.of());

        var result = generationService.generate(LEADER_USER_ID, command("release-all-conceded"));

        assertEquals(MesReleaseFlowStatus.PQC_RELEASE_PENDING, result.getStatus());
        assertEquals(WORK_TASK_ID, result.getPqcReleaseWorkTaskId());
        var source = capturedSource();
        assertEquals(List.of(conceded), source.inspectionTasks());
        assertEquals("SUBMITTED", conceded.getTaskStatus());
        assertTrue(source.inspectionDetails().isEmpty());
        assertEquals(1, source.pqcConcessions().size());
        var evidence = source.pqcConcessions().get(0);
        assertEquals(conceded.getId(), evidence.taskId());
        assertEquals(conceded.getSubmittedEventId(), evidence.submittedEventId());
        assertEquals(9301L, evidence.reviewId());
        assertEquals("电子签名#9501", evidence.qaSignature());
        assertTrue(evidence.traceSnapshotJson().contains("signed-disposition"));
    }

    @Test
    void mixedCorrectionOnlyRequiresOrdinaryDetailsForConfirmedTask() {
        var tasks = List.of(pqcTask(), concededTask());
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(tasks);

        var result = generationService.generateCorrection(LEADER_USER_ID, command("correction-mixed"), 6999L);

        assertEquals(MesReleaseFlowStatus.PQC_RELEASE_PENDING, result.getStatus());
        var source = capturedSource();
        assertEquals(tasks, source.inspectionTasks());
        assertEquals(1, source.inspectionDetails().size());
        assertEquals(6101L, source.inspectionDetails().get(0).getPqcTaskId());
        assertEquals(6102L, source.pqcConcessions().get(0).taskId());
    }

    @Test
    void confirmedIncompleteKeepsConcessionButExcludesUnresolvedSubmission() {
        var conceded = concededTask();
        var unresolved = pqcTask().setTaskStatus("SUBMITTED");
        unresolved.setTenantId(TENANT_ID);
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(unresolved, conceded));
        when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false)).thenReturn(List.of());

        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generate(LEADER_USER_ID, command("release-unresolved")));
        assertBlocker(failure, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));

        generationService.generate(LEADER_USER_ID, command("release-partial-conceded").setConfirmIncompleteProgress(true));
        var source = capturedSource();
        assertEquals(List.of(conceded), source.inspectionTasks());
        assertEquals(conceded.getId(), source.pqcConcessions().get(0).taskId());
    }

    @Test
    void concessionDoesNotExcuseMissingOrdinarySamplesEvenWithPartialConfirmation() {
        var tasks = List.of(concededTask(), pqcTask());
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(tasks);
        when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false)).thenReturn(List.of());

        var failure = assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generate(
                LEADER_USER_ID, command("release-missing-ordinary").setConfirmIncompleteProgress(true)));

        assertBlocker(failure, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED);
        assertEquals("6101", failure.getFailure().getBlockers().get(0).getObjectId());
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void confirmedPartialProductionCreatesReleaseApplicationUsingActualQuantity() {
        var partial = completion(BigDecimal.valueOf(9), "production-aggregate").setCompletionStatus("IN_PROGRESS");
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID))).thenReturn(List.of(partial));
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(
                pqcTask(), pqcTask().setId(6102L).setTaskStatus("PENDING").setSubmittedEventId(null)));
        var result = generationService.generate(LEADER_USER_ID,
                command("release-confirmed-partial").setConfirmIncompleteProgress(true));
        assertNotNull(result);
        assertEquals(BigDecimal.valueOf(9), partial.getConfirmedQuantity());
        verify(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void reviewedZeroNeedsMatchingImmutableReceiptAndSuccessfulBackfillBeforePqcTask() {
        var row = completion(BigDecimal.ZERO, "approved").setCompletionStatus("IN_PROGRESS").setCompletedAt(null);
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID))).thenReturn(List.of(row));
        var request = command("reviewed-zero").setConfirmIncompleteProgress(true);
        var receipt = zeroReceipt(row);
        when(completionReceiptPort.getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID)).thenReturn(receipt);
        receipt.setBatchRecordId(999L);
        assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generate(LEADER_USER_ID, request));
        receipt.setBatchRecordId(5201L);
        row.setLastReviewId(999L);
        assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generate(LEADER_USER_ID, request));
        row.setLastReviewId(5401L);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        assertNotNull(generationService.generate(LEADER_USER_ID, request));
        assertEquals(BigDecimal.ZERO, row.getConfirmedQuantity());
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void unreportedZeroNeedsFrozenGapAndRemainsUnreportedWhenCreatingPqcTask() {
        var row = completion(BigDecimal.ZERO, "empty").setCompletionStatus("IN_PROGRESS").setCompletedAt(null)
                .setLastReviewId(null).setSourceAllocationIdsJson("[]").setSourceEventIdsJson("[]")
                .setBackfillStatus("NOT_REQUIRED").setBackfillExecutionId(null);
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID))).thenReturn(List.of(row));
        when(allocationMapper.selectListByActiveOrderIds(List.of(ACTIVE_ORDER_ID))).thenReturn(List.of());
        var request = command("unreported-zero").setConfirmIncompleteProgress(true);
        var receipt = zeroReceipt(row);
        var json = receipt.getFormalSourceSnapshotJson();
        when(completionReceiptPort.getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID)).thenReturn(receipt);
        for (String field : List.of("PRODUCTION_INCOMPLETE", "PRODUCTION_ZERO_CONFIRMED", "pendingLossSources",
                "unreportedZeroCompletions", "confirmIncompleteProgress", "completionId")) {
            receipt.setFormalSourceSnapshotJson(json.replace(field, "missing"));
            assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generate(LEADER_USER_ID, request), field);
        }
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        receipt.setFormalSourceSnapshotJson(json);
        assertNotNull(generationService.generate(LEADER_USER_ID, request));
        assertNull(row.getBackfillExecutionId());
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
    }

    private static MesFlow6CompletionBackfillReceipt zeroReceipt(MesProcessPoolOrderProcessCompletionDO row) {
        var seed = new java.util.LinkedHashMap<String, Object>();
        seed.put("confirmIncompleteProgress", true);
        seed.put("orderExceptions", List.of(MesOrderException.zeroQuantity(snapshot(), row),
                new MesOrderException(MesOrderException.PRODUCTION_INCOMPLETE, "生产进度不足")));
        if (row.getLastReviewId() == null) {
            seed.put("pendingLossSources", List.of(new MesTeamLeaderActiveOrderReleaseBlocker()
                    .setBlockerType("LOSS_SOURCE_NOT_FORMED").setRouteProcessId(ROUTE_PROCESS_ID).setProcessId(PROCESS_ID)
                    .setObjectType("ROUTE_PROCESS").setObjectId(ROUTE_PROCESS_ID.toString())));
        }
        MesProductionCompletionRows.split(List.of(row)).freezeInto(seed);
        return emptyPickReceipt("PRODUCTION_INCOMPLETE").setBatchRecordId(5201L)
                .setFormalSourceSnapshotJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(seed));
    }

    @Test
    void emptyProductionAndInspectionOnlyCreatePqcTaskWithSameOrdersExplicitPendingReceipt() {
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID))).thenReturn(List.of());
        when(allocationMapper.selectListByActiveOrderIds(List.of(ACTIVE_ORDER_ID))).thenReturn(List.of());
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(List.of(pqcTask().setTaskStatus("PENDING")));
        when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false)).thenReturn(List.of());
        var receipt = emptyPickReceipt("PQC_INCOMPLETE").setFormalSourceSnapshotJson("""
                {"confirmIncompleteProgress":true,"completions":[],"pqcTasks":[],"pqcDetails":[],
                 "pendingLossSources":[{"blockerType":"LOSS_SOURCE_NOT_FORMED","routeProcessId":5001,"processId":6001,
                 "objectType":"ROUTE_PROCESS","objectId":"5001"}],"orderExceptions":[
                 {"code":"PRODUCTION_INCOMPLETE","message":"生产未完成"},{"code":"PQC_INCOMPLETE","message":"检验未完成"}]}
                """);
        when(completionReceiptPort.getByActiveOrderId(ACTIVE_ORDER_ID, TENANT_ID)).thenReturn(receipt);
        var request = command("empty-order").setConfirmIncompleteProgress(true);
        receipt.setWorkOrderId(555L);
        assertThrows(MesReleaseFlowBlockerException.class, () -> generationService.generate(LEADER_USER_ID, request));
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        receipt.setWorkOrderId(WORK_ORDER_ID);
        assertNotNull(generationService.generate(LEADER_USER_ID, request));
        verify(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void productionBelowOneHundredPercentBlocksBeforeAnyWrite() {
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID)))
                .thenReturn(List.of(completion(BigDecimal.valueOf(9), "production-aggregate")));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generate(LEADER_USER_ID, command("release-request-progress")));

        assertBlocker(failure, MesReleaseFlowBlockerType.PRODUCTION_PROGRESS_NOT_COMPLETED);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void processWithoutPqcTaskDoesNotBlockRelease() {
        when(productionEventMapper.selectProductionSubmitsByIdsForUpdate(List.of(5301L, 5302L)))
                .thenReturn(List.of(productionEvent(5301L, ROUTE_PROCESS_ID, PROCESS_ID),
                        productionEvent(5302L, 5002L, 6002L)));
        MesProcessPoolActiveOrderProcessSnapshotDO unconfigured = snapshot(4102L, 5002L, 6002L);
        when(processSnapshotMapper.selectListByActiveOrderIdForUpdate(ACTIVE_ORDER_ID))
                .thenReturn(List.of(snapshot(), unconfigured));
        when(completionMapper.selectListByWorkOrderIds(List.of(WORK_ORDER_ID)))
                .thenReturn(List.of(completion(BigDecimal.TEN, "production-aggregate"),
                        completion(5002L, 6002L, BigDecimal.TEN, "production-aggregate-2")));
        when(allocationMapper.selectListByActiveOrderIds(List.of(ACTIVE_ORDER_ID)))
                .thenReturn(List.of(allocation(BigDecimal.TEN), allocation(5502L, 5302L, 5002L, 6002L,
                        BigDecimal.TEN)));

        MesTeamLeaderActiveOrderReleaseApplicationResult result =
                generationService.generate(LEADER_USER_ID, command("release-request-no-pqc-process"));

        assertEquals(APPLICATION_ID, result.getApplicationId());
        verify(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
    }

    @Test
    void legacyProcessInspectionTaskCannotSatisfyWholeOrderQaReleaseGate() {
        when(pqcTaskMapper.selectEffectiveListByActiveOrderId(ACTIVE_ORDER_ID))
                .thenReturn(List.of(pqcTask().setRouteProcessId(ROUTE_PROCESS_ID).setProcessId(PROCESS_ID)));
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generate(LEADER_USER_ID, command("legacy-process-pqc")));
        assertBlocker(failure, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void missingFrozenQaSampleCannotCreateCorrectionRound() {
        when(aggregateDetailMapper.selectInitialDetails(ACTIVE_ORDER_ID, false))
                .thenReturn(List.of(aggregateDetail().setSampleNo(2)));
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generateCorrection(LEADER_USER_ID, command("correction-missing-sample"), 6999L));
        assertBlocker(failure, MesReleaseFlowBlockerType.INSPECTION_PROGRESS_NOT_COMPLETED);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void missingAllocationQuantityBlocksReleaseBeforeAnyWrite() {
        when(allocationMapper.selectListByActiveOrderIds(List.of(ACTIVE_ORDER_ID)))
                .thenReturn(List.of(allocation(null)));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generate(LEADER_USER_ID, command("release-request-quantity-conflict")));

        assertBlocker(failure, MesReleaseFlowBlockerType.PRODUCTION_QUANTITY_CONFLICT);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void nonOwnerLeaderBlocksBeforeAnyWrite() {
        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.generate(9999L, command("release-request-forbidden")));

        assertBlocker(failure, MesReleaseFlowBlockerType.ACTIVE_ORDER_LEADER_FORBIDDEN);
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void candidateResolutionFailureStopsBeforeApplicationWrite() {
        when(candidateResolver.resolveRequiredCandidates(TENANT_ID, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER))
                .thenThrow(new IllegalStateException("PQC role candidates unavailable"));

        assertThrows(IllegalStateException.class,
                () -> generationService.generate(LEADER_USER_ID, command("release-request-candidate-failure")));

        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void workTaskWriteFailureStopsBindingAndAuditInTheGenerationTransaction() {
        when(workTaskMapper.insert(any(MesProEdhrWorkTaskDO.class)))
                .thenThrow(new IllegalStateException("work task insert failed"));

        assertThrows(IllegalStateException.class,
                () -> generationService.generate(LEADER_USER_ID, command("release-request-task-failure")));

        verify(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(applicationMapper, never()).updateById(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void sameRequestWithChangedAuthoritativeSnapshotReplaysOriginalReceipt() {
        MesProcessPoolActiveOrderReleaseApplicationDO existing = existingApplication()
                .setRequestIdempotencyKey("release-request-replay")
                .setSourceSnapshotHash("older-authoritative-snapshot");
        when(applicationMapper.selectByRequestIdempotencyKey(ACTIVE_ORDER_ID, "release-request-replay"))
                .thenReturn(existing);

        MesTeamLeaderActiveOrderReleaseApplicationResult result =
                generationService.generate(LEADER_USER_ID, command("release-request-replay"));

        assertEquals(APPLICATION_ID, result.getApplicationId());
        assertEquals("older-authoritative-snapshot", result.getSourceSnapshotHash());
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
    }

    @Test
    void sameBusinessIdentityWithDifferentRequestReturnsOriginalReceipt() {
        MesProcessPoolActiveOrderReleaseApplicationDO existing = existingApplication()
                .setRequestIdempotencyKey("first-request");
        when(applicationMapper.selectByBusinessIdempotencyKey(
                ACTIVE_ORDER_ID, existing.getBusinessIdempotencyKey())).thenReturn(existing);

        MesTeamLeaderActiveOrderReleaseApplicationResult result =
                generationService.generate(LEADER_USER_ID, command("second-request"));

        assertEquals(APPLICATION_ID, result.getApplicationId());
        assertEquals(WORK_TASK_ID, result.getPqcReleaseWorkTaskId());
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper, never()).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void reworkClosedApplicationStartsNewReleaseCycleInsteadOfReplayingOldApplication() {
        MesProcessPoolActiveOrderReleaseApplicationDO reworkClosed = existingApplication()
                .setId(6901L)
                .setPqcReleaseWorkTaskId(7901L)
                .setApplicationStatus(MesReleaseFlowStatus.NONCONFORMANCE_REWORK)
                .setQaClosureReviewId(8901L)
                .setRequestIdempotencyKey("previous-release-request");
        when(applicationMapper.selectLatestReworkClosedByActiveOrderId(ACTIVE_ORDER_ID))
                .thenReturn(reworkClosed);
        when(applicationMapper.selectByBusinessIdempotencyKey(
                ACTIVE_ORDER_ID,
                DigestUtil.sha256Hex("PQC_RELEASE|1|2001|3001|BATCH-001|4001|4002|REWORK:6901")))
                .thenReturn(null);

        MesTeamLeaderActiveOrderReleaseApplicationResult result =
                generationService.generate(LEADER_USER_ID, command("release-request-after-rework"));

        assertEquals(APPLICATION_ID, result.getApplicationId());
        verify(applicationMapper).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
        verify(workTaskMapper).insert(any(MesProEdhrWorkTaskDO.class));
        verify(auditRecorder).record(any());
    }

    @Test
    void inconsistentReworkProjectionFailsBeforeCreatingAnotherApplication() {
        var inconsistent = existingApplication().setId(6902L)
                .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING).setPqcDecision(null);
        when(applicationMapper.selectLatestReworkClosedByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(inconsistent);
        assertThrows(IllegalStateException.class,
                () -> generationService.generate(LEADER_USER_ID, command("new-request")));
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
    }

    @Test
    void retryOfOldRequestKeepsItsOriginalRoundIdentity() {
        var old = existingApplication().setId(6902L)
                .setApplicationStatus(MesReleaseFlowStatus.NONCONFORMANCE_REWORK)
                .setQaClosureReviewId(8902L).setRequestIdempotencyKey("old-request");
        when(applicationMapper.selectLatestReworkClosedByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(old);
        when(applicationMapper.selectByRequestIdempotencyKey(ACTIVE_ORDER_ID, "old-request")).thenReturn(old);
        assertEquals(6902L, generationService.generate(LEADER_USER_ID, command("old-request")).getApplicationId());
        verify(applicationMapper, never()).insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class));
    }

    @Test
    void receiptAllowsFrozenPqcCandidateAndRejectsUnrelatedUser() {
        when(applicationMapper.selectLatestByActiveOrderId(ACTIVE_ORDER_ID)).thenReturn(existingApplication());
        when(activeOrderMapper.selectById(ACTIVE_ORDER_ID)).thenReturn(activeOrder());
        when(workTaskMapper.selectById(WORK_TASK_ID)).thenReturn(new MesProEdhrWorkTaskDO()
                .setId(WORK_TASK_ID)
                .setBusinessScopeType("RELEASE_APPLICATION")
                .setBusinessScopeId(APPLICATION_ID)
                .setTaskType("PQC_PRODUCTION_RELEASE")
                .setCandidateUserSnapshot("7101,7102"));

        MesTeamLeaderActiveOrderReleaseApplicationResult receipt =
                generationService.get(7101L, ACTIVE_ORDER_ID);
        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> generationService.get(7999L, ACTIVE_ORDER_ID));

        assertEquals(APPLICATION_ID, receipt.getApplicationId());
        assertBlocker(failure, MesReleaseFlowBlockerType.ACTIVE_ORDER_LEADER_FORBIDDEN);
    }

    @Test
    void persistenceMustJoinTheGenerationTransaction() throws Exception {
        Transactional generation = MesTeamLeaderActiveOrderReleaseGenerationService.class
                .getMethod("generate", Long.class, MesTeamLeaderActiveOrderReleaseApplyCommand.class)
                .getAnnotation(Transactional.class);
        Transactional persistence = MesTeamLeaderActiveOrderReleaseApplicationPersistenceService.class
                .getMethod("persistPending", MesProcessPoolActiveOrderReleaseApplicationDO.class,
                        MesProductionReleaseRoleCandidates.class)
                .getAnnotation(Transactional.class);

        assertAll(
                () -> assertNotNull(generation),
                () -> assertNotNull(persistence),
                () -> assertTrue(List.of(generation.rollbackFor()).contains(Exception.class)),
                () -> assertEquals(Propagation.MANDATORY, persistence.propagation()));
    }

    private static void assertBlocker(MesReleaseFlowBlockerException failure,
                                      MesReleaseFlowBlockerType expectedType) {
        assertNotNull(failure.getFailure());
        assertFalse(failure.getFailure().getBlockers().isEmpty());
        assertEquals(expectedType, failure.getFailure().getBlockers().get(0).getBlockerType());
    }

    private static MesTeamLeaderActiveOrderReleaseApplyCommand command(String requestKey) {
        return new MesTeamLeaderActiveOrderReleaseApplyCommand()
                .setActiveOrderId(ACTIVE_ORDER_ID)
                .setIdempotencyKey(requestKey)
                .setApplyRemark("生产与检验均已完成");
    }

    private static MesProcessPoolActiveOrderDO activeOrder() {
        return MesProcessPoolActiveOrderDO.builder()
                .id(ACTIVE_ORDER_ID)
                .leaderUserId(LEADER_USER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .activeStatus("ACTIVE")
                .businessStatus("PRODUCING")
                .erpFixedQuantitySnapshot(BigDecimal.TEN)
                .build();
    }

    private static MesProWorkOrderDO workOrder() {
        return MesProWorkOrderDO.builder()
                .id(WORK_ORDER_ID)
                .code("WO-001")
                .batchCode("BATCH-001")
                .productId(3101L)
                .quantity(BigDecimal.TEN)
                .build();
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO snapshot() {
        return snapshot(4101L, ROUTE_PROCESS_ID, PROCESS_ID);
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO snapshot(Long id, Long routeProcessId,
                                                                         Long processId) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(id)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .plannedQuantitySnapshot(BigDecimal.TEN)
                .erpFixedQuantitySnapshot(BigDecimal.TEN)
                .productionConfigSnapshotJson("{\"outputMaterialIds\":[],\"lossCoefficient\":1.1}")
                .build();
    }

    private static MesProcessPoolOrderProcessCompletionDO completion(BigDecimal confirmedQuantity,
                                                                       String aggregateHash) {
        return completion(ROUTE_PROCESS_ID, PROCESS_ID, 5101L, 5501L, 5301L, confirmedQuantity, aggregateHash);
    }

    private static MesProcessPoolOrderProcessCompletionDO completion(Long routeProcessId, Long processId,
                                                                       BigDecimal confirmedQuantity,
                                                                       String aggregateHash) {
        return completion(routeProcessId, processId, 5102L, 5502L, 5302L, confirmedQuantity, aggregateHash);
    }

    private static MesProcessPoolOrderProcessCompletionDO completion(Long routeProcessId, Long processId,
                                                                       Long id, Long allocationId, Long eventId,
                                                                       BigDecimal confirmedQuantity,
                                                                       String aggregateHash) {
        return MesProcessPoolOrderProcessCompletionDO.builder()
                .id(id)
                .workOrderId(WORK_ORDER_ID)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .targetQuantity(BigDecimal.TEN)
                .confirmedQuantity(confirmedQuantity)
                .completionStatus(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED)
                .completedAt(LocalDateTime.of(2026, 8, 14, 10, 0))
                .backfillStatus(MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_SUCCESS)
                .backfillExecutionId(5201L)
                .lastEventId(eventId)
                .lastReviewId(5401L)
                .sourceEventIdsJson("[" + eventId + "]")
                .sourceAllocationIdsJson("[" + allocationId + "]")
                .aggregateHash(aggregateHash)
                .backfillIdempotencyKey("production-backfill-key")
                .build();
    }

    private static MesProProcessPoolEventDO productionEvent(Long id, Long routeProcessId, Long processId) {
        return MesProProcessPoolEventDO.builder().id(id).workOrderId(WORK_ORDER_ID).routeId(ROUTE_ID)
                .routeProcessId(routeProcessId).processId(processId).reportOutputQuantity(BigDecimal.TEN)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT).build();
    }

    private static MesProcessPoolReportAllocationDO allocation(BigDecimal allocatedQuantity) {
        return allocation(5501L, 5301L, ROUTE_PROCESS_ID, PROCESS_ID, allocatedQuantity);
    }

    private static MesProcessPoolReportAllocationDO allocation(Long id, Long eventId, Long routeProcessId, Long processId,
                                                                BigDecimal allocatedQuantity) {
        return MesProcessPoolReportAllocationDO.builder()
                .id(id)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .eventId(eventId)
                .allocatedQuantity(allocatedQuantity)
                .lifecycleStatus(MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT)
                .build();
    }

    private MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input capturedSource() {
        var captor = ArgumentCaptor.forClass(MesTeamLeaderActiveOrderReleaseSourceSnapshotHasher.Input.class);
        verify(sourceHasher).hash(captor.capture());
        return captor.getValue();
    }

    private MesPqcInspectionTaskDO concededTask() {
        var order = activeOrder();
        order.setTenantId(TENANT_ID);
        when(activeOrderMapper.selectByIdForUpdate(ACTIVE_ORDER_ID)).thenReturn(order);
        var task = pqcTask().setId(6102L).setQaProcessId(6302L).setSubmittedEventId(6502L).setTaskStatus("SUBMITTED");
        task.setTenantId(TENANT_ID);
        var closedAt = LocalDateTime.of(2026, 8, 14, 11, 30);
        var review = new MesProEdhrNonconformanceReviewDO().setId(9301L).setActiveOrderId(ACTIVE_ORDER_ID)
                .setWorkOrderId(WORK_ORDER_ID).setSourceType("PQC_SUBMISSION").setSourceId(6502L)
                .setReviewStatus("closed").setDisposition("concession_release").setClosedAt(closedAt).setUnfrozenAt(closedAt)
                .setReviewMaterialUrl("/materials/9301").setReviewOpinion("仅限本次提交让步")
                .setQaUserId(9401L).setQaSignature("电子签名#9501").setTraceSnapshotJson("""
                        {"reviewId":9301,"sourceType":"PQC_SUBMISSION","sourceId":6502,"disposition":"concession_release",
                         "qaSignatureSnapshotJson":{"actionType":"QA_DISPOSITION","reviewId":9301,"qaUserId":9401,
                         "disposition":"concession_release","signatureId":9501,"aggregateHash":"signed-disposition"}}
                        """);
        review.setTenantId(TENANT_ID);
        when(reviewMapper.selectLatestBySourceIds(eq("PQC_SUBMISSION"), any(), eq(TENANT_ID))).thenReturn(List.of(review));
        return task;
    }

    private static MesPqcInspectionTaskDO pqcTask() {
        return MesPqcInspectionTaskDO.builder()
                .id(6101L)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .qaProcessId(6301L)
                .regulationVersionId(6401L)
                .inspectionType("FINAL")
                .inspectionItemPlanJson("{\"APPEARANCE\":1}")
                .plannedInspectionQuantity(1)
                .actualInspectionQuantity(1)
                .submittedEventId(6501L)
                .taskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED)
                .build();
    }

    private static MesPqcProcessInspectionAggregateDetailDO aggregateDetail() {
        return MesPqcProcessInspectionAggregateDetailDO.builder()
                .id(6201L)
                .pqcTaskId(6101L)
                .activeOrderId(ACTIVE_ORDER_ID)
                .workOrderId(WORK_ORDER_ID)
                .routeId(ROUTE_ID)
                .routeVersionId(ROUTE_VERSION_ID)
                .regulationVersionId(6401L)
                .eventId(6501L)
                .inspectionType("FINAL")
                .itemCode("APPEARANCE")
                .sampleNo(1)
                .build();
    }

    private static MesProductionReleaseRoleCandidates candidates() {
        return new MesProductionReleaseRoleCandidates(PQC_ROLE_ID,
                MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER, List.of(7101L, 7102L), "candidate-hash");
    }

    private static MesProcessPoolActiveOrderReleaseApplicationDO existingApplication() {
        return new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(APPLICATION_ID)
                .setActiveOrderId(ACTIVE_ORDER_ID)
                .setWorkOrderId(WORK_ORDER_ID)
                .setWorkOrderCode("WO-001")
                .setBatchCode("BATCH-001")
                .setProductId(3101L)
                .setRouteId(ROUTE_ID)
                .setRouteVersionId(ROUTE_VERSION_ID)
                .setPqcReleaseWorkTaskId(WORK_TASK_ID)
                .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setSourceSnapshotHash("source-snapshot")
                .setVersion(1)
                .setRequestIdempotencyKey("release-request-1")
                .setBusinessIdempotencyKey(DigestUtil.sha256Hex(
                        "PQC_RELEASE|1|2001|3001|BATCH-001|4001|4002"))
                .setAppliedBy(LEADER_USER_ID)
                .setAppliedAt(LocalDateTime.of(2026, 8, 14, 12, 0));
    }
}
