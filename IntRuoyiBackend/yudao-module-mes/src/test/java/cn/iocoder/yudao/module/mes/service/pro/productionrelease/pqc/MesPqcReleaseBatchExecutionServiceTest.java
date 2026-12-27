package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.util.json.databind.TimestampLocalDateTimeSerializer;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditRecorder;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializer;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.*;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@ResourceLock("java.util.TimeZone.default")
class MesPqcReleaseBatchExecutionServiceTest {

    private static final Long TENANT_ID = 1L;
    private static final Long PQC_USER_ID = 7101L;
    private static final Long APPLICATION_ID = 7001L;
    private static final Long PQC_WORK_TASK_ID = 8001L;
    private static final Long BATCH_EXECUTION_ID = 9001L;
    private static final int VERSION = 1;

    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private MesPqcReleaseDossierPort dossierPort;
    @Mock private MesProductionReleaseBatchExecutionPort batchExecutionPort;
    @Mock private MesProductionReleaseManagerStageInitializer managerStageInitializer;
    @Mock private MesReleaseFlowAuditRecorder auditRecorder;
    @Mock private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Mock private MesProEdhrNonconformanceReviewMapper nonconformanceReviewMapper;
    @Mock private GxpAuditService gxpAuditService;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector affectedStates;

    @Mock private MesReleaseAttachmentUploadService attachmentUploads;
    @Mock private cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver candidateResolver;
    private MesPqcProductionReleaseService service;
    private TimeZone originalTimeZone;

    @BeforeEach
    void setUp() {
        originalTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        TenantContextHolder.setTenantId(TENANT_ID);
        service = new MesPqcProductionReleaseServiceImpl(
                applicationMapper, activeOrderMapper, workOrderMapper, workTaskMapper, dossierPort,
                batchExecutionPort, managerStageInitializer, auditRecorder, signatureService,
                nonconformanceReviewService, nonconformanceReviewMapper,
                Clock.fixed(Instant.parse("2026-08-15T12:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "lifecycleGuard", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard.class));
        ReflectionTestUtils.setField(service, "candidateResolver", candidateResolver);
        configureAuthenticationBoundary();
        ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        ReflectionTestUtils.setField(service, "attachmentUploads", attachmentUploads);
        ReflectionTestUtils.setField(service, "correctionService", mock(MesPqcReleaseCorrectionService.class));

        ReflectionTestUtils.setField(service, "approvalAuthority", org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class));
        var batches = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper.class);
        ReflectionTestUtils.setField(service, "contentBatchMapper", batches);
        lenient().when(batches.selectByTenantIdAndIdForUpdate(TENANT_ID, BATCH_EXECUTION_ID)).thenReturn(
            new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO().setId(BATCH_EXECUTION_ID).setTenantId(TENANT_ID).setProvisioningStatus("BATCH_READY"));
        ReflectionTestUtils.setField(service, "affectedStates", affectedStates);
        lenient().when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application());
        lenient().when(applicationMapper.selectById(APPLICATION_ID)).thenReturn(application());
        lenient().when(activeOrderMapper.selectByIdForUpdate(2001L)).thenReturn(new MesProcessPoolActiveOrderDO()
                .setId(2001L).setWorkOrderId(3001L).setVersion(0));
        lenient().when(workOrderMapper.selectByIdForUpdate(3001L))
                .thenReturn(new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false));
        lenient().when(workTaskMapper.selectById(PQC_WORK_TASK_ID)).thenReturn(workTask());
        lenient().when(managerStageInitializer.initializeManagerReleaseStage(any())).thenReturn(
                new MesProductionReleaseManagerStageInitializationResult()
                        .setReleaseTransactionId(9101L)
                        .setManagerReleaseWorkTaskId(9201L)
                        .setManagerCandidateSnapshotHash("manager-candidates"));
        lenient().when(applicationMapper.handoffReportsToManager(eq(APPLICATION_ID), eq(VERSION + 1), any(),
                eq(9101L), eq(9201L), eq("manager-candidates"))).thenReturn(1);
    }

    // Business orchestration tests retain signature-ID boundary doubles; authentication
    // persistence and identity revalidation are exercised in MesPqcReleaseAuthenticationBoundaryTest.
    private void configureAuthenticationBoundary() {
        var authentication = mock(cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService.class);
        var transactions = mock(org.springframework.transaction.PlatformTransactionManager.class);
        lenient().when(transactions.getTransaction(any())).thenAnswer(call -> new org.springframework.transaction.support.SimpleTransactionStatus());
        lenient().when(authentication.authenticate(any())).thenAnswer(call -> {
            var request=call.getArgument(0,cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest.class);
            return new cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationOutcome(
                    new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(request.tenantId(),"SYSTEM_USER",request.actorId(),request.actorId(),"00000000-0000-0000-0000-000000000001",1L,"request"),null);
        });
        var signatures=mock(MesPqcReleaseAuthenticatedSignatureService.class);
        lenient().when(signatures.record(any(),any(),any(),any(),any())).thenAnswer(call -> {
            var signer=call.getArgument(0,cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner.class);
            return signatureService.recordPqcReleaseSignature(signer.actorId(),call.getArgument(1),call.getArgument(2),"signature-password",call.getArgument(3));
        });
        ReflectionTestUtils.setField(service,"signatureAuthentication",authentication);
        ReflectionTestUtils.setField(service,"transactionManager",transactions);
        ReflectionTestUtils.setField(service,"authenticatedSignatures",signatures);
    }

    @AfterEach
    void tearDown() {
        TimeZone.setDefault(originalTimeZone);
        TenantContextHolder.clear();
    }

    @Test void pendingMappingPreventsSignatureAndTransitionEvenForDirectApproval() {
        var batches = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper)
                ReflectionTestUtils.getField(service, "contentBatchMapper");
        when(batches.selectByTenantIdAndIdForUpdate(TENANT_ID, BATCH_EXECUTION_ID)).thenReturn(
                new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO()
                        .setId(BATCH_EXECUTION_ID).setTenantId(TENANT_ID).setProvisioningStatus("BATCH_PROVISIONING"));
        var error = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("mapping-pending")));
        assertEquals(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED,
                error.getFailure().getBlockers().get(0).getBlockerType());
        org.mockito.Mockito.verifyNoInteractions(signatureService, managerStageInitializer);
    }

    @Test void missingOriginOnReadIsAnExplicitBlockerAndDoesNotReplay() {
        var recovery = mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcReleaseTraceRecovery.class);
        var origins = mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper.class);
        var reader = new cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader(
                origins, mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort.class));
        ReflectionTestUtils.setField(service, "traceRecovery", recovery);
        ReflectionTestUtils.setField(service, "orderExceptionReader", reader);
        var failure = assertThrows(MesReleaseFlowBlockerException.class, () -> service.get(PQC_USER_ID, APPLICATION_ID));
        assertEquals(MesReleaseFlowBlockerType.BATCH_RECORD_SOURCE_REQUIRED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(origins).selectListByBatchExecutionId(BATCH_EXECUTION_ID);
        org.mockito.Mockito.verifyNoInteractions(recovery, signatureService, managerStageInitializer);
    }

    @Test void preparationRequiresTheExactOpenTaskAndFrozenCandidateButNeverSigns() {
        var recovery = mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesPqcReleaseTraceRecovery.class);
        var reader = mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader.class);
        ReflectionTestUtils.setField(service, "traceRecovery", recovery);
        ReflectionTestUtils.setField(service, "orderExceptionReader", reader);
        assertThrows(MesReleaseFlowBlockerException.class, () -> service.prepare(PQC_USER_ID, APPLICATION_ID, 1L));
        assertThrows(MesReleaseFlowBlockerException.class, () -> service.prepare(9999L, APPLICATION_ID, PQC_WORK_TASK_ID));
        service.get(PQC_USER_ID, APPLICATION_ID);
        org.mockito.Mockito.verifyNoInteractions(recovery);
        var receipt = service.prepare(PQC_USER_ID, APPLICATION_ID, PQC_WORK_TASK_ID);
        assertEquals(APPLICATION_ID, receipt.getApplicationId());
        verify(recovery).resumeIfMissing(any(), eq(PQC_USER_ID));
        org.mockito.Mockito.verifyNoInteractions(signatureService, managerStageInitializer);
    }

    @Test void pendingVoidRejectsPqcApproveBeforeSignatureAndTransitions() {
        var guard = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard.class);
        ReflectionTestUtils.setField(service, "lifecycleGuard", guard);
        org.mockito.Mockito.doThrow(new IllegalStateException("pending formal VOID"))
                .when(guard).requireReleaseAllowed(BATCH_EXECUTION_ID);
        assertThrows(IllegalStateException.class, () -> service.approve(PQC_USER_ID,
                new MesPqcProductionReleaseApproveCommand().setApplicationId(APPLICATION_ID)
                        .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID).setExpectedVersion(VERSION)
                        .setIdempotencyKey("pending-void").setSignaturePassword("signature-password")
                        ));
        org.mockito.Mockito.verifyNoInteractions(signatureService, managerStageInitializer);
        org.mockito.Mockito.verify(workTaskMapper, org.mockito.Mockito.never()).completePqcDecisionTask(any(), any(), any());
    }

    @Test
    void concurrentNcrCanFinishBeforePqcApprovalWithoutReverseLockWait() throws Exception {
        assertNcrLockOrder(false);
    }

    @Test
    void concurrentNcrCanFinishBeforePqcRejectionWithoutReverseLockWait() throws Exception {
        assertNcrLockOrder(true);
    }

    private void assertNcrLockOrder(boolean reject) throws Exception {
        var activeLock = new java.util.concurrent.locks.ReentrantLock();
        var workLock = new java.util.concurrent.locks.ReentrantLock();
        var applicationLock = new java.util.concurrent.locks.ReentrantLock();
        var ncrReady = new java.util.concurrent.CountDownLatch(1);
        var decisionAttempted = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var boundary = new IllegalStateException("decision-context-checked");
        lenient().when(applicationMapper.selectById(APPLICATION_ID)).thenReturn(application());
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenAnswer(invocation -> {
            applicationLock.lock();
            decisionAttempted.countDown();
            return application();
        });
        lenient().when(activeOrderMapper.selectByIdForUpdate(2001L)).thenAnswer(invocation -> {
            decisionAttempted.countDown();
            activeLock.lock();
            return new MesProcessPoolActiveOrderDO().setId(2001L).setWorkOrderId(3001L)
                    .setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED")
                    .setVersion(0);
        });
        when(workOrderMapper.selectByIdForUpdate(3001L)).thenAnswer(invocation -> {
            decisionAttempted.countDown();
            workLock.lock();
            return new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(false);
        });
        org.mockito.Mockito.doThrow(boundary).when(nonconformanceReviewService)
                .ensureWorkOrderNotFrozen(3001L, "PQC放行");
        try {
            var ncr = executor.submit(() -> {
                activeLock.lock();
                workLock.lock();
                ncrReady.countDown();
                try {
                    assertTrue(decisionAttempted.await(3, java.util.concurrent.TimeUnit.SECONDS));
                    assertTrue(applicationLock.tryLock(500, java.util.concurrent.TimeUnit.MILLISECONDS),
                            "NCR holding active order/work order must not wait behind PQC's application-first lock");
                    applicationLock.unlock();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                } finally {
                    workLock.unlock();
                    activeLock.unlock();
                }
            });
            var decision = executor.submit(() -> {
                TenantContextHolder.setTenantId(TENANT_ID);
                try {
                    assertTrue(ncrReady.await(3, java.util.concurrent.TimeUnit.SECONDS));
                    RuntimeException failure = assertThrows(RuntimeException.class, () -> {
                        if (reject) service.reject(PQC_USER_ID, new MesPqcProductionReleaseRejectCommand()
                                .setApplicationId(APPLICATION_ID).setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                                .setExpectedVersion(VERSION).setRejectReason("不合格")
                                .setIdempotencyKey("reject-lock"));
                        else service.approve(PQC_USER_ID, approveCommand("approve-lock"));
                    });
                    org.junit.jupiter.api.Assertions.assertSame(boundary, failure);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(interrupted);
                } finally {
                    while (applicationLock.isHeldByCurrentThread()) applicationLock.unlock();
                    while (workLock.isHeldByCurrentThread()) workLock.unlock();
                    while (activeLock.isHeldByCurrentThread()) activeLock.unlock();
                    TenantContextHolder.clear();
                }
            });
            ncr.get(5, java.util.concurrent.TimeUnit.SECONDS);
            decision.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void dynamicLossPassesTheRealDossierPortAndPqcDecisionAndReplaysTypedEvidence() {
        var batchWriter = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderReleaseBatchRecordWriter.class);
        var inspectionWriter = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderReleaseProcessInspectionWriter.class);
        var lossWriter = org.mockito.Mockito.mock(MesTeamLeaderActiveOrderReleaseLossReportWriter.class);
        var realPort = org.mockito.Mockito.spy(new MesPqcReleaseDossierPortImpl(
                null, null, null, null, null, null, null, null, null, null, batchWriter, inspectionWriter, lossWriter, null, null));
        var plan = new MesPqcReleaseDossierPlan().setSourceSnapshotHash("source-hash")
                .setBatchRecordPlan(new MesTeamLeaderActiveOrderReleaseBatchRecordPlan().setSourceObjectIds(List.of(1L)).setSourceValueHashes(List.of("batch")))
                .setProcessInspectionPlan(new MesTeamLeaderActiveOrderReleaseProcessInspectionPlan().setSourceObjectIds(List.of(2L)).setSourceValueHashes(List.of("inspection")))
                .setLossReportPlan(new MesTeamLeaderActiveOrderReleaseLossReportPlan().setSourceObjectIds(List.of(3L)).setSourceValueHashes(List.of("loss")));
        lenient().doReturn(plan).when(realPort).plan(any(), eq(PQC_USER_ID));
        lenient().when(batchWriter.write(plan.getBatchRecordPlan(), BATCH_EXECUTION_ID)).thenReturn(
                new MesTeamLeaderActiveOrderReleaseBatchRecordWriteResult().setDocumentType("BATCH_RECORD")
                        .setBatchRecordExecutionIds(List.of(101L)).setSourceObjectIds(List.of(1L)).setSourceValueHashes(List.of("batch")).setBlockers(List.of()));
        lenient().when(inspectionWriter.write(plan.getProcessInspectionPlan(), BATCH_EXECUTION_ID)).thenReturn(
                new MesTeamLeaderActiveOrderReleaseProcessInspectionWriteResult().setDocumentType("PROCESS_INSPECTION")
                        .setBatchRecordExecutionIds(List.of(201L)).setFormCenterInstanceIds(List.of())
                        .setFieldAuditIds(List.of(202L)).setFieldAuditHeadHashes(List.of("inspection-audit"))
                        .setSourceObjectIds(List.of(2L)).setSourceValueHashes(List.of("inspection")).setBlockers(List.of()));
        lenient().when(lossWriter.write(plan.getLossReportPlan(), BATCH_EXECUTION_ID)).thenReturn(
                new MesTeamLeaderActiveOrderReleaseLossReportWriteResult().setDocumentType("LOSS_REPORT")
                        .setBatchRecordExecutionIds(List.of()).setFormCenterInstanceIds(List.of(301L))
                        .setFieldAuditIds(List.of(302L)).setFieldAuditHeadHashes(List.of("loss-audit"))
                        .setHasActualLoss(true).setLossReportStatus("SUCCESS").setLossQuantity(java.math.BigDecimal.ONE)
                        .setSourceSnapshotHash("loss-source").setSourceObjectIds(List.of(3L)).setSourceValueHashes(List.of("loss")).setBlockers(List.of()));
        service = new MesPqcProductionReleaseServiceImpl(applicationMapper, activeOrderMapper, workOrderMapper, workTaskMapper, realPort,
                batchExecutionPort, managerStageInitializer, auditRecorder, signatureService,
                nonconformanceReviewService, nonconformanceReviewMapper,
                Clock.fixed(Instant.parse("2026-08-15T12:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "lifecycleGuard", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard.class));
        ReflectionTestUtils.setField(service, "candidateResolver", candidateResolver);
        configureAuthenticationBoundary();
        ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        ReflectionTestUtils.setField(service, "attachmentUploads", attachmentUploads);
        ReflectionTestUtils.setField(service, "approvalAuthority", org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class));
        var batches = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper.class);
        ReflectionTestUtils.setField(service, "contentBatchMapper", batches);
        lenient().when(batches.selectByTenantIdAndIdForUpdate(TENANT_ID, BATCH_EXECUTION_ID)).thenReturn(
            new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO().setId(BATCH_EXECUTION_ID).setTenantId(TENANT_ID).setProvisioningStatus("BATCH_READY"));
        ReflectionTestUtils.setField(service, "affectedStates", affectedStates);
        lenient().when(batchExecutionPort.openOrCreate(any())).thenReturn(BATCH_EXECUTION_ID);
        when(applicationMapper.approveFromPending(eq(APPLICATION_ID), eq(VERSION), eq(BATCH_EXECUTION_ID),
                eq(PQC_USER_ID), any(), any(String.class), any())).thenReturn(1);
        when(workTaskMapper.completePqcApprovedTask(eq(PQC_WORK_TASK_ID),eq(BATCH_EXECUTION_ID),any())).thenReturn(1);
        when(signatureService.recordPqcReleaseSignature(eq(PQC_USER_ID), eq(BATCH_EXECUTION_ID), eq(APPLICATION_ID),
                eq("signature-password"), eq("正式来源核对通过"))).thenReturn(9901L);
        var command = approveCommand("dynamic-loss-flow").setApprovalOpinion("正式来源核对通过");
        var result = service.approve(PQC_USER_ID, command);
        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, result.getStatus());
        assertTrue(result.getLossReportEvidenceIds().isEmpty());
        assertTrue(result.getLossReportFormCenterInstanceIds().isEmpty());
        assertTrue(result.getLossReportFieldAuditIds().isEmpty());
        var persisted = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(applicationMapper).approveFromPending(eq(APPLICATION_ID), eq(VERSION), eq(BATCH_EXECUTION_ID),
                eq(PQC_USER_ID), any(), any(String.class), persisted.capture());
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application()
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING).setVersion(VERSION + 2)
                .setDossierSummaryJson(persisted.getValue()));
        var replay = service.approve(PQC_USER_ID, command);
        assertEquals(result.getLossReportFormCenterInstanceIds(), replay.getLossReportFormCenterInstanceIds());
        assertEquals(result.getLossReportFieldAuditHeadHashes(), replay.getLossReportFieldAuditHeadHashes());
        verify(lossWriter, never()).write(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Asia/Shanghai", "UTC"})
    void pqcApproveCreatesBatchExecutionOnlyAfterPqcRelease(String systemZone) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(systemZone)));
        MesPqcReleaseDossierPlan dossierPlan = new MesPqcReleaseDossierPlan()
                .setSourceSnapshotHash("source-hash");
        MesPqcReleaseDossierWriteResult dossierWrite = new MesPqcReleaseDossierWriteResult()
                .setBatchRecordEvidenceIds(List.of(101L))
                .setProcessInspectionEvidenceIds(List.of(201L))
                .setLossReportEvidenceIds(List.of())
                .setLossReportStatus("NOT_REQUIRED")
                .setHasActualLoss(false)
                .setLossQuantity(java.math.BigDecimal.ZERO);
        lenient().when(dossierPort.plan(any(), eq(PQC_USER_ID))).thenReturn(dossierPlan);
        lenient().when(batchExecutionPort.openOrCreate(any())).thenReturn(BATCH_EXECUTION_ID);
        lenient().when(dossierPort.write(dossierPlan, BATCH_EXECUTION_ID)).thenReturn(dossierWrite);
        when(applicationMapper.approveFromPending(eq(APPLICATION_ID), eq(VERSION), eq(BATCH_EXECUTION_ID),
                eq(PQC_USER_ID), any(), any(String.class), any())).thenReturn(1);
        when(workTaskMapper.completePqcApprovedTask(eq(PQC_WORK_TASK_ID),eq(BATCH_EXECUTION_ID),any())).thenReturn(1);
        when(signatureService.recordPqcReleaseSignature(
                eq(PQC_USER_ID), eq(BATCH_EXECUTION_ID), eq(APPLICATION_ID),
                eq("signature-password"), eq("正式来源核对通过")))
                .thenReturn(9901L);

        MesPqcProductionReleaseDecisionResult result = service.approve(PQC_USER_ID,
                new MesPqcProductionReleaseApproveCommand()
                        .setApplicationId(APPLICATION_ID)
                        .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                        .setExpectedVersion(VERSION)
                        .setIdempotencyKey("pqc-approve-7001")
                        .setSignaturePassword("signature-password")
                        .setApprovalOpinion("正式来源核对通过"));

        assertEquals("APPROVE", result.getDecision());
        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, result.getStatus());
        assertEquals(BATCH_EXECUTION_ID, result.getBatchExecutionId());
        assertEquals(9901L, result.getSignatureId());
        assertEquals(List.of(), result.getBatchRecordEvidenceIds());
        assertEquals(List.of(), result.getProcessInspectionEvidenceIds());
        assertEquals(List.of(), result.getProcessInspectionFormCenterInstanceIds());
        assertEquals(List.of(), result.getLossReportEvidenceIds());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(dossierPort, never()).write(any(), any());
        verify(nonconformanceReviewService).ensureWorkOrderNotFrozen(3001L, "PQC放行");
        verify((cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService)
                ReflectionTestUtils.getField(service, "signatureAuthentication")).authenticate(any());
        verify(batchExecutionPort).markReadyForMarketRelease(BATCH_EXECUTION_ID, PQC_USER_ID);
        verify(attachmentUploads).initialize(any(), eq(PQC_USER_ID));
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        assertEquals("mes.pqc.production-release.approve", auditCaptor.getValue().getOperationId());
        assertEquals("MANAGER_RELEASE_PENDING", auditCaptor.getValue().getAfterState().getState());
        org.junit.jupiter.api.Assertions.assertFalse(JSON.parseObject(auditCaptor.getValue().getAfterState().getCanonicalJson()).containsKey("udiControlDocumentNo"));
        assertDecisionTimeMatchesClockInstant(result, "APPROVE");
    }

    @Test
    void pqcApproveAcceptsDynamicFormCenterProcessInspectionEvidenceReceipt() {
        MesPqcReleaseDossierPlan dossierPlan = new MesPqcReleaseDossierPlan()
                .setSourceSnapshotHash("source-hash");
        MesPqcReleaseDossierWriteResult dossierWrite = new MesPqcReleaseDossierWriteResult()
                .setBatchRecordEvidenceIds(List.of(101L))
                .setProcessInspectionEvidenceIds(List.of())
                .setProcessInspectionFormCenterInstanceIds(List.of(202L))
                .setLossReportEvidenceIds(List.of())
                .setLossReportStatus("NOT_REQUIRED")
                .setHasActualLoss(false)
                .setLossQuantity(java.math.BigDecimal.ZERO);
        lenient().when(dossierPort.plan(any(), eq(PQC_USER_ID))).thenReturn(dossierPlan);
        lenient().when(batchExecutionPort.openOrCreate(any())).thenReturn(BATCH_EXECUTION_ID);
        lenient().when(dossierPort.write(dossierPlan, BATCH_EXECUTION_ID)).thenReturn(dossierWrite);
        when(applicationMapper.approveFromPending(eq(APPLICATION_ID), eq(VERSION), eq(BATCH_EXECUTION_ID),
                eq(PQC_USER_ID), any(), any(String.class), any())).thenReturn(1);
        when(workTaskMapper.completePqcApprovedTask(eq(PQC_WORK_TASK_ID),eq(BATCH_EXECUTION_ID),any())).thenReturn(1);
        when(signatureService.recordPqcReleaseSignature(
                eq(PQC_USER_ID), eq(BATCH_EXECUTION_ID), eq(APPLICATION_ID),
                eq("signature-password"), eq("正式来源核对通过")))
                .thenReturn(9901L);

        MesPqcProductionReleaseDecisionResult result = service.approve(PQC_USER_ID,
                approveCommand("pqc-approve-dynamic-process-inspection")
                        .setApprovalOpinion("正式来源核对通过"));

        assertEquals(List.of(), result.getProcessInspectionEvidenceIds());
        assertEquals(List.of(), result.getProcessInspectionFormCenterInstanceIds());
        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, result.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Asia/Shanghai", "UTC"})
    void pqcRejectDoesNotCreateBatchExecutionOrDownstreamDocuments(String systemZone) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(systemZone)));
        when(applicationMapper.rejectFromPending(eq(APPLICATION_ID), eq(VERSION), eq(PQC_USER_ID),
                any(), eq("检验结论不通过"), any())).thenReturn(1);
        when(workTaskMapper.completePqcDecisionTask(eq(PQC_WORK_TASK_ID), any(), eq("REJECT"))).thenReturn(1);

        MesPqcProductionReleaseDecisionResult result = service.reject(PQC_USER_ID,
                new MesPqcProductionReleaseRejectCommand()
                        .setApplicationId(APPLICATION_ID)
                        .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                        .setExpectedVersion(VERSION)
                        .setIdempotencyKey("pqc-reject-7001")
                        .setRejectReason("检验结论不通过"));

        assertEquals("REJECT", result.getDecision());
        assertEquals(MesReleaseFlowStatus.PQC_RELEASE_REJECTED, result.getStatus());
        assertTrue(result.getBatchRecordEvidenceIds().isEmpty());
        assertTrue(result.getProcessInspectionEvidenceIds().isEmpty());
        assertTrue(result.getProcessInspectionFormCenterInstanceIds().isEmpty());
        assertTrue(result.getLossReportEvidenceIds().isEmpty());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(dossierPort, never()).plan(any(), any());
        verify(dossierPort, never()).write(any(), any());
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> rejectAuditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(rejectAuditCaptor.capture());
        assertEquals("mes.pqc.production-release.reject", rejectAuditCaptor.getValue().getOperationId());
        assertEquals("PQC_RELEASE_REJECTED", rejectAuditCaptor.getValue().getAfterState().getState());
        verify((MesPqcReleaseCorrectionService) ReflectionTestUtils.getField(service, "correctionService"))
                .create(any(), eq(PQC_USER_ID), eq("检验结论不通过"));
        assertDecisionTimeMatchesClockInstant(result, "REJECT");
    }

    private void assertDecisionTimeMatchesClockInstant(
            MesPqcProductionReleaseDecisionResult result, String decision) {
        Instant instant = Instant.parse("2026-08-15T12:00:00Z");
        LocalDateTime expected = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        ObjectMapper mapper = new ObjectMapper().registerModule(new SimpleModule()
                .addSerializer(LocalDateTime.class, TimestampLocalDateTimeSerializer.INSTANCE));
        assertEquals(instant.toEpochMilli(), mapper.valueToTree(result).get("decidedAt").longValue(),
                "the actual decision DTO must serialize the injected instant without an eight-hour shift");
        assertEquals(expected, result.getDecidedAt());
        if ("APPROVE".equals(decision)) verify(workTaskMapper).completePqcApprovedTask(PQC_WORK_TASK_ID,BATCH_EXECUTION_ID,expected);
        else verify(workTaskMapper).completePqcDecisionTask(PQC_WORK_TASK_ID, expected, decision);
        if ("APPROVE".equals(decision)) {
            verify(applicationMapper).approveFromPending(eq(APPLICATION_ID), eq(VERSION),
                    eq(BATCH_EXECUTION_ID), eq(PQC_USER_ID), eq(expected), any(String.class), any());
        } else {
            verify(applicationMapper).rejectFromPending(eq(APPLICATION_ID), eq(VERSION),
                    eq(PQC_USER_ID), eq(expected), eq("检验结论不通过"), any());
        }
        ArgumentCaptor<MesReleaseFlowAuditCommand> audit =
                ArgumentCaptor.forClass(MesReleaseFlowAuditCommand.class);
        verify(auditRecorder).record(audit.capture());
        assertEquals(expected, audit.getValue().getOccurredAt());
        assertEquals(instant.toEpochMilli(),
                mapper.valueToTree(audit.getValue()).get("occurredAt").longValue());
    }

    @Test
    void pqcApproveRequiresElectronicSignatureBeforeDownstreamWork() {
        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("pqc-approve-no-signature")
                        .setSignaturePassword("")));

        assertEquals(MesReleaseFlowBlockerType.UNSUPPORTED_RELEASE_ACTION,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(dossierPort, never()).plan(any(), any());
    }

    @Test
    void pqcReleasePageSeparatesFiveBusinessViews() {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications = List.of(
                application().setId(7001L).setPqcReleaseWorkTaskId(8001L),
                application().setId(7002L).setPqcReleaseWorkTaskId(8002L)
                        .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                        .setBatchExecutionId(9002L),
                application().setId(7003L).setPqcReleaseWorkTaskId(8003L),
                application().setId(7004L).setPqcReleaseWorkTaskId(8004L),
                application().setId(7005L).setPqcReleaseWorkTaskId(8005L)
                        .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                        .setBatchExecutionId(9005L));
        stubPage("PENDING", List.of(applications.get(0)));
        stubPage("RELEASED", List.of(applications.get(1)));
        stubPage("VOIDED", List.of(applications.get(2)));
        stubPage("REWORKED", List.of(applications.get(3)));
        stubPage("CONCESSION_RELEASED", List.of(applications.get(4)));
        when(nonconformanceReviewMapper.selectLatestBySourceIds(eq("PQC_RELEASE"), any(), eq(TENANT_ID))).thenReturn(List.of(
                closedReview(103L, 7003L, "void"),
                closedReview(104L, 7004L, "rework"),
                closedReview(105L, 7005L, "concession_release")));

        assertEquals(1L, page("PENDING").getTotal());
        assertEquals(7001L, page("PENDING").getList().get(0).getApplicationId());
        assertEquals(7002L, page("RELEASED").getList().get(0).getApplicationId());
        assertEquals(7003L, page("VOIDED").getList().get(0).getApplicationId());
        assertEquals(7004L, page("REWORKED").getList().get(0).getApplicationId());
        assertEquals(7005L, page("CONCESSION_RELEASED").getList().get(0).getApplicationId());
    }

    @Test
    void pqcReleasePageSkipsLegacyApplicationsWithoutPqcWorkTask() {
        stubPage("PENDING", List.of());

        assertEquals(0L, page("PENDING").getTotal());
    }

    @Test
    void pqcReleasePageShowsFrozenCandidateTasksAfterRoleMembershipChanges() {
        stubPage("PENDING", List.of(application().setId(APPLICATION_ID).setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)));
        when(nonconformanceReviewMapper.selectLatestBySourceIds(eq("PQC_RELEASE"), any(), eq(TENANT_ID))).thenReturn(List.of());

        cn.iocoder.yudao.framework.common.pojo.PageResult<MesPqcProductionReleasePageItem> result =
                service.getPqcReleasePage(PQC_USER_ID, new MesPqcProductionReleasePageQuery()
                        .setPageNo(1).setPageSize(10).setViewStatus("PENDING"));

        assertEquals(1L, result.getTotal());
        assertEquals(APPLICATION_ID, result.getList().get(0).getApplicationId());
    }

    @Test
    void pendingPageProjectsDossierBlockerOnlyForCurrentPage() {
        MesProcessPoolActiveOrderReleaseApplicationDO first = application()
                .setId(7001L).setPqcReleaseWorkTaskId(8001L);
        MesProcessPoolActiveOrderReleaseApplicationDO second = application()
                .setId(7002L).setPqcReleaseWorkTaskId(8002L);
        stubPage("PENDING", List.of(first, second));

        cn.iocoder.yudao.framework.common.pojo.PageResult<MesPqcProductionReleasePageItem> page =
                service.getPqcReleasePage(PQC_USER_ID, new MesPqcProductionReleasePageQuery()
                        .setPageNo(1).setPageSize(1).setViewStatus("PENDING"));

        assertEquals(2L, page.getTotal());
        assertEquals(true, page.getList().get(0).getApprovalReady());
        assertEquals(null, page.getList().get(0).getApprovalBlockerReason());
        assertTrue(page.getList().stream().allMatch(row -> Boolean.TRUE.equals(row.getApprovalReady())));
        verify(candidateResolver, times(1)).resolveRequiredCandidates(TENANT_ID, "MES_MANAGEMENT_REPRESENTATIVE");
        verify(dossierPort, never()).readiness(any(), any());
    }

    @Test
    void missingManagementRepresentativeIsVisibleBeforeApproval() {
        stubPage("PENDING", List.of(application()));
        when(candidateResolver.resolveRequiredCandidates(TENANT_ID, "MES_MANAGEMENT_REPRESENTATIVE"))
                .thenThrow(new cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleResolutionException(
                        TENANT_ID, "MES_MANAGEMENT_REPRESENTATIVE",
                        cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleResolutionReason.CANDIDATE_EMPTY));
        var row = page("PENDING").getList().get(0);
        assertEquals(false, row.getApprovalReady());
        assertEquals("未配置管理者代表，无法完成生产放行", row.getApprovalBlockerReason());
        assertTrue(row.getApprovalBlockerSuggestion().contains("分配启用账号"));
    }

    @Test
    void managementRoleFailureReturnsRequestBoundRejectionOnlyAfterRollback() {
        when(applicationMapper.approveFromPending(eq(APPLICATION_ID), eq(VERSION), eq(BATCH_EXECUTION_ID),
                eq(PQC_USER_ID), any(), any(String.class), any())).thenReturn(1);
        when(workTaskMapper.completePqcApprovedTask(eq(PQC_WORK_TASK_ID), eq(BATCH_EXECUTION_ID), any())).thenReturn(1);
        when(managerStageInitializer.initializeManagerReleaseStage(any()))
                .thenThrow(new cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleResolutionException(
                        TENANT_ID, "MES_MANAGEMENT_REPRESENTATIVE",
                        cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleResolutionReason.CANDIDATE_EMPTY));
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("missing-manager")));
        assertEquals("未配置管理者代表，无法完成生产放行", failure.getMessage());
        var receipt = failure.getFailure().getRejectedDecision();
        assertEquals("ROLLED_BACK", receipt.getOutcome());
        assertEquals(String.valueOf(APPLICATION_ID), receipt.getApplicationId());
        assertEquals(String.valueOf(PQC_WORK_TASK_ID), receipt.getWorkTaskId());
        assertEquals(String.valueOf(PQC_USER_ID), receipt.getActorId());
        assertEquals(VERSION, receipt.getExpectedVersion());
        assertEquals("missing-manager", receipt.getIdempotencyKey());
        assertTrue(receipt.getPayloadHash().matches("[a-f0-9]{64}"));
        var transactions = (org.springframework.transaction.PlatformTransactionManager)
                ReflectionTestUtils.getField(service, "transactionManager");
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
        verify(batchExecutionPort, never()).markReadyForMarketRelease(any(), any());
    }

    @Test
    void pqcUserOutsideFrozenCandidateSnapshotIsForbiddenEvenWithCurrentRole() {
        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(7999L, approveCommand("pqc-approve-forbidden")));

        assertEquals(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
    }

    @Test
    void invalidOpinionHasRequestBoundRejectionAfterRollback() {
        var command = approveCommand("udi-conflict").setApprovalOpinion("X".repeat(501));
        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, command));
        var receipt = failure.getFailure().getRejectedDecision();
        assertEquals("ROLLED_BACK", receipt.getOutcome());
        assertEquals(String.valueOf(APPLICATION_ID), receipt.getApplicationId());
        assertEquals(String.valueOf(PQC_WORK_TASK_ID), receipt.getWorkTaskId());
        assertEquals(String.valueOf(PQC_USER_ID), receipt.getActorId());
        assertEquals(VERSION, receipt.getExpectedVersion());
        assertEquals("udi-conflict", receipt.getIdempotencyKey());
        assertTrue(receipt.getPayloadHash().matches("[a-f0-9]{64}"));
        assertTrue(failure.getMessage().contains("approvalOpinion"));
        var transactions = (org.springframework.transaction.PlatformTransactionManager)
                ReflectionTestUtils.getField(service, "transactionManager");
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
        org.mockito.Mockito.verifyNoInteractions(signatureService, managerStageInitializer);
    }

    @Test
    void snapshotLockFailureWithFailedRollbackDoesNotAuthorizeAnotherSignature() {
        var conflict = new org.springframework.dao.CannotAcquireLockException("production task lock");
        when(affectedStates.capture(BATCH_EXECUTION_ID, APPLICATION_ID, null, null, false)).thenThrow(conflict);
        var transactions = (org.springframework.transaction.PlatformTransactionManager)
                ReflectionTestUtils.getField(service, "transactionManager");
        var rollbackFailure = new org.springframework.transaction.TransactionSystemException("rollback failed");
        org.mockito.Mockito.doThrow(rollbackFailure).when(transactions).rollback(any());

        var observed = assertThrows(org.springframework.transaction.TransactionSystemException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("snapshot-lock-conflict")));
        var original = (MesReleaseFlowBlockerException) observed.getApplicationException();
        org.junit.jupiter.api.Assertions.assertSame(conflict, original.getCause());
        org.junit.jupiter.api.Assertions.assertNull(original.getFailure().getRejectedDecision());
        verify(transactions, never()).commit(any());
        verify(managerStageInitializer, never()).initializeManagerReleaseStage(any());
    }

    @Test
    void failedRollbackDoesNotProduceCorrectableRejectionReceipt() {
        var transactions = (org.springframework.transaction.PlatformTransactionManager)
                ReflectionTestUtils.getField(service, "transactionManager");
        var rollbackFailure = new org.springframework.transaction.TransactionSystemException("rollback failed");
        org.mockito.Mockito.doThrow(rollbackFailure).when(transactions).rollback(any());
        var observed = assertThrows(org.springframework.transaction.TransactionSystemException.class,
                () -> service.approve(PQC_USER_ID,
                        approveCommand("udi-rollback-failed").setApprovalOpinion("X".repeat(501))));
        org.junit.jupiter.api.Assertions.assertSame(rollbackFailure, observed);
        var original = (MesReleaseFlowBlockerException) observed.getApplicationException();
        org.junit.jupiter.api.Assertions.assertNull(original.getFailure().getRejectedDecision());
    }

    @Test
    void frozenPqcCandidateCanRejectAfterRoleMembershipChanges() {
        when(applicationMapper.rejectFromPending(eq(APPLICATION_ID), eq(VERSION), eq(PQC_USER_ID),
                any(), eq("角色调整后按冻结候选处理"), any())).thenReturn(1);
        when(workTaskMapper.completePqcDecisionTask(eq(PQC_WORK_TASK_ID), any(), eq("REJECT"))).thenReturn(1);

        MesPqcProductionReleaseDecisionResult result = service.reject(PQC_USER_ID,
                new MesPqcProductionReleaseRejectCommand()
                        .setApplicationId(APPLICATION_ID)
                        .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                        .setExpectedVersion(VERSION)
                        .setIdempotencyKey("pqc-reject-after-role-change")
                        .setRejectReason("角色调整后按冻结候选处理"));

        assertEquals("REJECT", result.getDecision());
        assertEquals(MesReleaseFlowStatus.PQC_RELEASE_REJECTED, result.getStatus());
    }

    @Test
    void dynamicFormCannotReplaceFormalProductionReleaseDocuments() {
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application().setBatchExecutionId(null));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("pqc-approve-form-source")));

        assertEquals(MesReleaseFlowBlockerType.LEGACY_BATCH_EXECUTION_MIGRATION_REQUIRED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
    }

    @Test
    void legacyBatchExecutionWithoutReleaseApplicationAssociationCannotBeReused() {
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application().setBatchExecutionId(null));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("pqc-approve-legacy-batch")));

        assertEquals(MesReleaseFlowBlockerType.LEGACY_BATCH_EXECUTION_MIGRATION_REQUIRED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(dossierPort, never()).write(any(), any());
    }

    @Test
    void signedDecisionReplayChecksOptionalTimeAndDoesNotSignAgain() {
        var command = approveCommand("pqc-time-replay");
        String[] identity = {"APPROVE", String.valueOf(APPLICATION_ID), String.valueOf(PQC_WORK_TASK_ID),
                String.valueOf(VERSION), String.valueOf(PQC_USER_ID), null};
        var http = new org.springframework.mock.web.MockHttpServletRequest();
        var previous = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        try {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                    new org.springframework.web.context.request.ServletRequestAttributes(http));
            String time = "2026-01-01T08:00:00";
            for (String original : new String[]{null, time}) {
                var stored = new MesPqcProductionReleaseDecisionResult().setApplicationId(APPLICATION_ID)
                        .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID).setDecision("APPROVE").setDecidedBy(PQC_USER_ID)
                        .setStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING).setBatchExecutionId(BATCH_EXECUTION_ID)
                        .setDecisionIdempotencyKey(command.getIdempotencyKey())
                        .setDecisionPayloadHash(original == null ? MesReleaseFlowIdempotency.payloadHash(identity)
                                : MesReleaseFlowIdempotency.payloadHash(identity[0], identity[1], identity[2],
                                        identity[3], identity[4], identity[5], original, "Asia/Shanghai"));
                when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application()
                        .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                        .setVersion(2).setDossierSummaryJson(JSON.toJSONString(stored)));
                for (String requested : new String[]{null, time, "2026-01-01T08:00:01"}) {
                    http.removeHeader("X-Signature-Business-Time");
                    if (requested != null) http.addHeader("X-Signature-Business-Time", requested);
                    if (java.util.Objects.equals(original, requested)) {
                        assertEquals(BATCH_EXECUTION_ID, service.approve(PQC_USER_ID, command).getBatchExecutionId());
                    } else {
                        var failure = assertThrows(MesReleaseFlowBlockerException.class,
                                () -> service.approve(PQC_USER_ID, command));
                        assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                                failure.getFailure().getBlockers().get(0).getBlockerType());
                    }
                }
            }
            org.mockito.Mockito.verifyNoInteractions(ReflectionTestUtils.getField(service, "authenticatedSignatures"));
            verify(batchExecutionPort, never()).openOrCreate(any());
        } finally {
            org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(previous);
        }
    }

    @Test
    void sameIdempotencyKeyAndPayloadReturnsStoredDecisionReceipt() {
        MesPqcProductionReleaseApproveCommand command = approveCommand("pqc-approve-replay");
        String payloadHash = MesReleaseFlowIdempotency.payloadHash(
                "APPROVE", String.valueOf(APPLICATION_ID), String.valueOf(PQC_WORK_TASK_ID),
                String.valueOf(VERSION), String.valueOf(PQC_USER_ID), null);
        MesPqcProductionReleaseDecisionResult stored = new MesPqcProductionReleaseDecisionResult()
                .setApplicationId(APPLICATION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setDecision("APPROVE")
                .setStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setBatchExecutionId(BATCH_EXECUTION_ID)
                .setBatchRecordEvidenceIds(List.of(101L))
                .setProcessInspectionEvidenceIds(List.of(201L))
                .setLossReportEvidenceIds(List.of(301L))
                .setSourceSnapshotHash("source-hash")
                .setReportSnapshotHash("report-hash")
                .setVersion(2)
                .setDecidedBy(PQC_USER_ID)
                .setDecidedAt(LocalDateTime.of(2026, 8, 15, 12, 0))
                .setDecisionIdempotencyKey(command.getIdempotencyKey())
                .setDecisionPayloadHash(payloadHash);
        MesProcessPoolActiveOrderReleaseApplicationDO processed = application()
                .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setVersion(2)
                .setDossierSummaryJson(JSON.toJSONString(stored));
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(processed);
        when(workOrderMapper.selectByIdForUpdate(3001L))
                .thenReturn(new MesProWorkOrderDO().setId(3001L).setTemporaryFrozen(true));
        lenient().doThrow(new IllegalStateException("later NCR freeze must not block a stored decision"))
                .when(nonconformanceReviewService).ensureWorkOrderNotFrozen(3001L, "PQC放行");

        MesPqcProductionReleaseDecisionResult replay = service.approve(PQC_USER_ID, command);

        assertEquals(BATCH_EXECUTION_ID, replay.getBatchExecutionId());
        assertEquals("pqc-approve-replay", replay.getDecisionIdempotencyKey());
        verify(nonconformanceReviewService, never()).ensureWorkOrderNotFrozen(any(), any());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void sameIdempotencyKeyAndPayloadRequiresFrozenCandidateForStoredDecisionReplay() {
        MesPqcProductionReleaseApproveCommand command = approveCommand("pqc-approve-replay-forbidden");
        String payloadHash = MesReleaseFlowIdempotency.payloadHash(
                "APPROVE", String.valueOf(APPLICATION_ID), String.valueOf(PQC_WORK_TASK_ID),
                String.valueOf(VERSION), String.valueOf(PQC_USER_ID), null);
        MesPqcProductionReleaseDecisionResult stored = new MesPqcProductionReleaseDecisionResult()
                .setApplicationId(APPLICATION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setDecision("APPROVE")
                .setStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setDecisionIdempotencyKey(command.getIdempotencyKey())
                .setDecisionPayloadHash(payloadHash);
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application()
                .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setVersion(2)
                .setDossierSummaryJson(JSON.toJSONString(stored)));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(7999L, command));

        assertEquals(MesReleaseFlowBlockerType.WORK_TASK_NOT_PROCESSABLE,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void sameIdempotencyKeyCannotReplayStoredDecisionForAnotherFrozenCandidate() {
        MesPqcProductionReleaseApproveCommand command = approveCommand("pqc-approve-replay-actor-bound");
        String payloadHash = MesReleaseFlowIdempotency.payloadHash(
                "APPROVE", String.valueOf(APPLICATION_ID), String.valueOf(PQC_WORK_TASK_ID),
                String.valueOf(VERSION), String.valueOf(PQC_USER_ID), null);
        MesPqcProductionReleaseDecisionResult stored = new MesPqcProductionReleaseDecisionResult()
                .setApplicationId(APPLICATION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setDecision("APPROVE")
                .setStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setDecisionIdempotencyKey(command.getIdempotencyKey())
                .setDecisionPayloadHash(payloadHash);
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application()
                .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setVersion(2)
                .setDossierSummaryJson(JSON.toJSONString(stored)));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(7102L, command));

        assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
        verify(auditRecorder, never()).record(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentPayloadIsRejected() {
        MesPqcProductionReleaseDecisionResult stored = new MesPqcProductionReleaseDecisionResult()
                .setApplicationId(APPLICATION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setDecision("APPROVE")
                .setStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setBatchRecordEvidenceIds(List.of(101L))
                .setProcessInspectionEvidenceIds(List.of(201L))
                .setLossReportEvidenceIds(List.of(301L))
                .setDecisionIdempotencyKey("pqc-approve-conflict")
                .setDecisionPayloadHash("different-payload-hash");
        when(applicationMapper.selectByIdForUpdate(APPLICATION_ID)).thenReturn(application()
                .setApplicationStatus(MesReleaseFlowStatus.REPORT_UPLOAD_PENDING)
                .setVersion(2)
                .setDossierSummaryJson(JSON.toJSONString(stored)));

        MesReleaseFlowBlockerException failure = assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.approve(PQC_USER_ID, approveCommand("pqc-approve-conflict")));

        assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(batchExecutionPort, never()).openOrCreate(any());
    }

    @Test
    void passwordAuthenticationIsOutsideTheBusinessDecisionTransaction() throws Exception {
        Transactional approve = MesPqcProductionReleaseServiceImpl.class
                .getMethod("approve", Long.class, MesPqcProductionReleaseApproveCommand.class)
                .getAnnotation(Transactional.class);
        Transactional reject = MesPqcProductionReleaseServiceImpl.class
                .getMethod("reject", Long.class, MesPqcProductionReleaseRejectCommand.class)
                .getAnnotation(Transactional.class);

        assertEquals(Propagation.NOT_SUPPORTED, approve.propagation());
        assertEquals(Propagation.REQUIRED, reject.propagation());
        assertEquals(Exception.class, reject.rollbackFor()[0]);
    }

    private MesPqcProductionReleaseApproveCommand approveCommand(String key) {
        return new MesPqcProductionReleaseApproveCommand()
                .setApplicationId(APPLICATION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setExpectedVersion(VERSION)
                .setSignaturePassword("signature-password")
                .setIdempotencyKey(key)
                ;
    }

    @Test
    void lifecycleHandoverAcceptsCompletedProductionWithoutDecidingApplication() {
        var order = prepareLifecycleHandover("ACTIVE", "COMPLETED");
        var batches = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper)
                ReflectionTestUtils.getField(service, "contentBatchMapper");
        when(batches.selectById(BATCH_EXECUTION_ID)).thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO().setId(BATCH_EXECUTION_ID).setStatus(0));
        when(candidateResolver.resolveRequiredCandidates(TENANT_ID, "MES_PQC_RELEASE_OWNER"))
                .thenReturn(new cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates(1L, "MES_PQC_RELEASE_OWNER", List.of(7103L), "hash"));
        when(workTaskMapper.updateById(any(MesProEdhrWorkTaskDO.class))).thenReturn(1);
        when(applicationMapper.update(any(MesProcessPoolActiveOrderReleaseApplicationDO.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        ((MesPqcProductionReleaseServiceImpl) service).lifecycleHandover(PQC_WORK_TASK_ID, PQC_USER_ID, 7103L, "人员交接");
        var taskUpdate = org.mockito.ArgumentCaptor.forClass(MesProEdhrWorkTaskDO.class);
        verify(workTaskMapper).updateById(taskUpdate.capture());
        assertEquals("7102,7103", taskUpdate.getValue().getCandidateUserSnapshot());
        org.junit.jupiter.api.Assertions.assertNull(taskUpdate.getValue().getStatus());
        assertEquals("COMPLETED", order.getBusinessStatus());
        org.mockito.Mockito.verifyNoInteractions(signatureService, managerStageInitializer);
    }

    @Test
    void lifecycleHandoverRejectsClosedAbnormalAndUncompletedOrdersBeforeWriting() {
        for (String[] state : List.of(new String[]{"CLOSED", "COMPLETED"}, new String[]{"ACTIVE", "ACTIVE"},
                new String[]{"ACTIVE", "ABNORMAL"}, new String[]{"ACTIVE", "CLOSED"}, new String[]{"ACTIVE", null})) {
            prepareLifecycleHandover(state[0], state[1]);
            var error = assertThrows(MesReleaseFlowBlockerException.class,
                    () -> ((MesPqcProductionReleaseServiceImpl) service).lifecycleHandover(PQC_WORK_TASK_ID, PQC_USER_ID, 7103L, "人员交接"));
            assertTrue(error.getMessage().contains("生产已完工"));
        }
        verify(workTaskMapper, never()).updateById(any(MesProEdhrWorkTaskDO.class));
        org.mockito.Mockito.verifyNoInteractions(candidateResolver);
    }

    private MesProcessPoolActiveOrderDO prepareLifecycleHandover(String activeStatus, String businessStatus) {
        var order = new MesProcessPoolActiveOrderDO().setId(2001L).setWorkOrderId(3001L)
                .setActiveStatus(activeStatus).setBusinessStatus(businessStatus).setVersion(0);
        when(activeOrderMapper.selectByIdForUpdate(2001L)).thenReturn(order);
        var task = workTask().setWorkOrderId(3001L).setBatchExecutionId(BATCH_EXECUTION_ID)
                .setResponsibilitySourceType("ROLE").setResponsibilitySourceKey("MES_PQC_RELEASE_OWNER");
        when(workTaskMapper.selectById(PQC_WORK_TASK_ID)).thenReturn(task);
        when(workTaskMapper.selectByIdAndTenantForUpdate(PQC_WORK_TASK_ID, TENANT_ID)).thenReturn(task);
        return order;
    }
    private MesProcessPoolActiveOrderReleaseApplicationDO application() {
        return new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(APPLICATION_ID)
                .setActiveOrderId(2001L)
                .setWorkOrderId(3001L)
                .setWorkOrderCode("WO-001")
                .setRouteId(4001L)
                .setRouteVersionId(4002L)
                .setProductId(5001L)
                .setBatchCode("BATCH-001")
                .setBatchExecutionId(BATCH_EXECUTION_ID)
                .setPqcReleaseWorkTaskId(PQC_WORK_TASK_ID)
                .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setSourceSnapshotHash("source-hash")
                .setVersion(VERSION);
    }

    private MesProEdhrWorkTaskDO workTask() {
        return workTask(PQC_WORK_TASK_ID, APPLICATION_ID);
    }

    private MesProEdhrWorkTaskDO workTask(Long taskId, Long applicationId) {
        return new MesProEdhrWorkTaskDO()
                .setId(taskId)
                .setTaskType("PQC_PRODUCTION_RELEASE")
                .setBusinessScopeType("RELEASE_APPLICATION")
                .setBusinessScopeId(applicationId)
                .setCandidateUserSnapshot("7101,7102")
                .setStatus(MesProEdhrWorkTaskStatus.TODO);
    }

    private MesProEdhrNonconformanceReviewDO closedReview(Long id, Long applicationId, String disposition) {
        return new MesProEdhrNonconformanceReviewDO()
                .setId(id)
                .setSourceType("PQC_RELEASE")
                .setSourceId(applicationId)
                .setReviewStatus("closed")
                .setDisposition(disposition)
                .setNonconformanceReason("评审原因");
    }

    private void stubPage(String viewStatus,
                           List<MesProcessPoolActiveOrderReleaseApplicationDO> applications) {
        when(applicationMapper.selectPqcReleasePage(
                any(PageParam.class), eq(TENANT_ID), eq(PQC_USER_ID), eq(viewStatus),
                isNull(String.class), isNull(String.class), isNull(Long.class), isNull(Long.class), org.mockito.ArgumentMatchers.nullable(String.class)))
                .thenReturn(new cn.iocoder.yudao.framework.common.pojo.PageResult<>(
                        applications, (long) applications.size()));
    }

    private cn.iocoder.yudao.framework.common.pojo.PageResult<MesPqcProductionReleasePageItem> page(
            String viewStatus) {
        return service.getPqcReleasePage(PQC_USER_ID, new MesPqcProductionReleasePageQuery()
                .setPageNo(1)
                .setPageSize(10)
                .setViewStatus(viewStatus));
    }

    private MesReleaseFlowBlockerException blocker(MesReleaseFlowBlockerType type, String reason) {
        return new MesReleaseFlowBlockerException(reason, new MesReleaseFlowFailureRespVO()
                .setStage("SP_2")
                .setCurrentStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setBlockers(List.of(new MesReleaseFlowBlocker()
                        .setBlockerType(type)
                        .setObjectType("RELEASE_APPLICATION")
                        .setObjectId(String.valueOf(APPLICATION_ID))
                        .setReason(reason))));
    }
}
