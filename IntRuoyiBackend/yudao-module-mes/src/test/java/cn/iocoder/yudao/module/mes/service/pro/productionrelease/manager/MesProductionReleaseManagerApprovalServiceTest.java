package cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.databind.TimestampLocalDateTimeSerializer;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseApproveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditRecorder;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportNodeEvidence;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseReportSnapshots;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import com.alibaba.fastjson.JSONObject;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@ResourceLock("java.util.TimeZone.default")
class MesProductionReleaseManagerApprovalServiceTest {

    private static final Long ACTOR_USER_ID = 8101L;
    private static final String SIGNATURE_URL = "storage://signature/manager-8101.png";

    @Mock private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Mock private MesProEdhrReleaseTransactionEventMapper releaseEventMapper;
    @Mock private MesProEdhrWorkTaskMapper workTaskMapper;
    @Mock private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Mock private MesProEdhrBatchExecutionTaskMapper batchTaskMapper;
    @Mock private MesProductionReleaseRequiredCandidateResolver candidateResolver;
    @Mock private MesProductionReleaseSignoffService signoffService;
    @Mock private MesProductionReleaseBusinessReadinessService businessReadinessService;
    @Mock private MesReleaseFlowAuditRecorder auditRecorder;
    @Mock private MesProEdhrWorkTaskService workTaskService;

    private MesProductionReleaseManagerApprovalServiceImpl service;
    private TimeZone originalTimeZone;

    @BeforeEach
    void setUp() {
        originalTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        TenantContextHolder.setTenantId(1L);
        service = new MesProductionReleaseManagerApprovalServiceImpl(
                applicationMapper, releaseTransactionMapper, releaseEventMapper, workTaskMapper,
                batchExecutionMapper, batchTaskMapper, signoffService, businessReadinessService,
                auditRecorder, Clock.fixed(Instant.parse("2026-08-16T00:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "workTaskService", workTaskService);
    }

    @AfterEach
    void tearDown() {
        TimeZone.setDefault(originalTimeZone);
        TenantContextHolder.clear();
    }

    @Test
    void preflightAcceptsFrozenManagerCandidateWithoutSignatureOrWrites() {
        Fixture fixture = fixture();
        when(applicationMapper.selectListByReleaseTransactionId(1001L)).thenReturn(List.of(fixture.application()));

        service.preflightApprovalCenterReview(ACTOR_USER_ID, fixture.workTask(), fixture.transaction(), fixture.batch());

        verify(applicationMapper).selectListByReleaseTransactionId(1001L);
        verifyNoMoreInteractions(applicationMapper);
        verifyNoInteractions(signoffService, auditRecorder, releaseTransactionMapper, releaseEventMapper,
                workTaskMapper, batchExecutionMapper, batchTaskMapper, candidateResolver, businessReadinessService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, 302L})
    void preflightRejectsMissingZeroOrDifferentApplicationWorkOrderBeforeSignoff(Long applicationWorkOrderId) {
        Fixture fixture = fixture();
        fixture.application().setWorkOrderId(applicationWorkOrderId);
        when(applicationMapper.selectListByReleaseTransactionId(1001L)).thenReturn(List.of(fixture.application()));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.preflightApprovalCenterReview(
                        ACTOR_USER_ID, fixture.workTask(), fixture.transaction(), fixture.batch()));

        assertEquals("EDHR_MARKET_RELEASE_SIGNATURE_BINDING_INVALID", failure.getMessage());
        assertEquals(applicationWorkOrderId, fixture.application().getWorkOrderId());
        verify(applicationMapper).selectListByReleaseTransactionId(1001L);
        verifyNoMoreInteractions(applicationMapper);
        verifyNoInteractions(signoffService, auditRecorder, releaseTransactionMapper, releaseEventMapper,
                workTaskMapper, batchExecutionMapper, batchTaskMapper, candidateResolver, businessReadinessService);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, 302L})
    void formalPreparationRechecksApplicationWorkOrderAfterValidPreflight(Long applicationWorkOrderId) {
        Fixture fixture = fixture();
        when(applicationMapper.selectListByReleaseTransactionId(1001L)).thenReturn(List.of(fixture.application()));
        service.preflightApprovalCenterReview(ACTOR_USER_ID, fixture.workTask(), fixture.transaction(), fixture.batch());
        fixture.application().setWorkOrderId(applicationWorkOrderId);
        stubApproval(fixture);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        assertEquals("EDHR_MARKET_RELEASE_SIGNATURE_BINDING_INVALID", failure.getMessage());
        assertEquals(applicationWorkOrderId, fixture.application().getWorkOrderId());
        verifyNoInteractions(signoffService, auditRecorder);
        verify(applicationMapper, never()).releaseFromManager(any(), any(), any(), any(), any());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(workTaskMapper, never()).completeManagerReleaseTask(any(), any(), any());
        verify(releaseEventMapper, never()).insert(any(MesProEdhrReleaseTransactionEventDO.class));
    }

    @Test
    void formalPreparationRechecksPendingStateAfterSuccessfulPreflight() {
        Fixture fixture = fixture();
        when(applicationMapper.selectListByReleaseTransactionId(1001L)).thenReturn(List.of(fixture.application()));
        service.preflightApprovalCenterReview(ACTOR_USER_ID, fixture.workTask(), fixture.transaction(), fixture.batch());
        fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseTransactionMapper.selectByIdForUpdate(1001L)).thenReturn(fixture.transaction());

        assertThrows(MesReleaseFlowBlockerException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        verifyNoInteractions(signoffService, auditRecorder, workTaskMapper);
        verify(applicationMapper, never()).releaseFromManager(any(), any(), any(), any(), any());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"candidate", "task", "tenant", "applicationStatus", "transactionStatus", "taskStatus", "role", "duplicate", "missing"})
    void preflightRejectsInvalidManagedQualificationWithoutSignatureOrWrites(String failure) {
        Fixture fixture = fixture();
        MesProEdhrWorkTaskDO task = fixture.workTask();
        MesProEdhrReleaseTransactionDO transaction = fixture.transaction();
        switch (failure) {
            case "candidate" -> task.setAssigneeUserId(ACTOR_USER_ID).setCandidateUserSnapshot("9999");
            case "task" -> fixture.application().setReleaseApprovalWorkTaskId(2002L);
            case "tenant" -> fixture.application().setTenantId(2L);
            case "applicationStatus" -> fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED);
            case "transactionStatus" -> transaction.setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_RELEASED);
            case "taskStatus" -> task.setStatus(MesProEdhrWorkTaskStatus.DONE);
            case "role" -> task.setResponsibilitySourceKey("OTHER_ROLE");
        }
        when(applicationMapper.selectListByReleaseTransactionId(1001L)).thenReturn(
                "missing".equals(failure) ? List.of() : "duplicate".equals(failure)
                        ? List.of(fixture.application(), fixture.application()) : List.of(fixture.application()));

        assertThrows(RuntimeException.class, () -> service.preflightApprovalCenterReview(
                ACTOR_USER_ID, task, transaction, fixture.batch()));

        verify(applicationMapper).selectListByReleaseTransactionId(1001L);
        verifyNoMoreInteractions(applicationMapper);
        verifyNoInteractions(signoffService, auditRecorder, releaseTransactionMapper, releaseEventMapper,
                workTaskMapper, batchExecutionMapper, batchTaskMapper, candidateResolver, businessReadinessService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Asia/Shanghai", "UTC"})
    void managerApprovalDtoWorkTaskAndAuditPreserveUtcClockInstant(String systemZone) {
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(systemZone)));
        Fixture fixture = fixture();
        stubApproval(fixture);
        when(applicationMapper.releaseFromManager(
                701L, 5, fixture.reportSnapshotHash(), 1001L, 2001L)).thenReturn(1);
        when(workTaskMapper.completeManagerReleaseTask(eq(2001L), any(), eq("approved"))).thenReturn(1);
        MesProductionReleaseManagerApprovalResult prepared = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());
        MesProductionReleaseManagerApprovalResult result = service.completeAfterFinalization(
                ACTOR_USER_ID, fixture.command(), prepared, fixture.releasedTransaction());

        Instant instant = Instant.parse("2026-08-16T00:00:00Z");
        LocalDateTime expected = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        ObjectMapper mapper = new ObjectMapper().registerModule(new SimpleModule()
                .addSerializer(LocalDateTime.class, TimestampLocalDateTimeSerializer.INSTANCE));
        assertEquals(instant.toEpochMilli(), mapper.valueToTree(result).get("occurredAt").longValue(),
                "the actual manager approval DTO must serialize the injected instant");
        assertEquals(expected, prepared.getOccurredAt());
        assertEquals(expected, result.getOccurredAt());
        verify(workTaskMapper).completeManagerReleaseTask(2001L, expected, "approved");
        verify(workTaskService).revokeRuntimeTaskEntitlement(prepared.getWorkTask());
        ArgumentCaptor<MesReleaseFlowAuditCommand> audit =
                ArgumentCaptor.forClass(MesReleaseFlowAuditCommand.class);
        verify(auditRecorder).record(audit.capture());
        assertEquals(expected, audit.getValue().getOccurredAt());
        assertEquals(instant.toEpochMilli(),
                mapper.valueToTree(audit.getValue()).get("occurredAt").longValue());
        ArgumentCaptor<MesProEdhrReleaseTransactionEventDO> event =
                ArgumentCaptor.forClass(MesProEdhrReleaseTransactionEventDO.class);
        verify(releaseEventMapper).insert(event.capture());
        assertEquals(expected, event.getValue().getOccurredAt());
        assertEquals(instant.toEpochMilli(),
                mapper.valueToTree(event.getValue()).get("occurredAt").longValue());
    }

    @Test
    void managerApprovalPreservesFourThousandCharacterOpinionAcrossTaskAndAudit() {
        Fixture fixture = fixture();
        String opinion = "意".repeat(4000);
        fixture.command().setApprovalOpinion(opinion);
        stubApproval(fixture);
        when(applicationMapper.releaseFromManager(
                701L, 5, fixture.reportSnapshotHash(), 1001L, 2001L)).thenReturn(1);
        when(workTaskMapper.completeManagerReleaseTask(eq(2001L), any(), eq(opinion))).thenReturn(1);

        MesProductionReleaseManagerApprovalResult prepared = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());
        service.completeAfterFinalization(ACTOR_USER_ID, fixture.command(), prepared, fixture.releasedTransaction());

        verify(workTaskMapper).completeManagerReleaseTask(eq(2001L), any(), eq(opinion));
        ArgumentCaptor<MesProEdhrReleaseTransactionEventDO> event =
                ArgumentCaptor.forClass(MesProEdhrReleaseTransactionEventDO.class);
        verify(releaseEventMapper).insert(event.capture());
        assertEquals(opinion, event.getValue().getOpinion());
        assertEquals(opinion, JSONObject.parseObject(event.getValue().getEventSnapshotJson()).getString("opinion"));
        verify(auditRecorder).record(any(MesReleaseFlowAuditCommand.class));
    }

    @Test
    void approveRecomputesFrozenReportsAndAtomicallyReleasesApplicationAndTransaction() {
        Fixture fixture = fixture();
        stubApproval(fixture);
        when(applicationMapper.releaseFromManager(
                701L, 5, fixture.reportSnapshotHash(), 1001L, 2001L)).thenReturn(1);
        when(workTaskMapper.completeManagerReleaseTask(2001L, fixture.now(), "approved")).thenReturn(1);
        MesProductionReleaseManagerApprovalResult prepared = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());
        MesProductionReleaseManagerApprovalResult result = service.completeAfterFinalization(
                ACTOR_USER_ID, fixture.command(), prepared, fixture.releasedTransaction().setApprovalSignatureId(7701L).setApprovedBy(ACTOR_USER_ID)
                .setApprovalSignoffEvidenceHash(fixture.command().getSignoffEvidenceHash()));

        assertEquals(MesProEdhrReleaseServiceImpl.STATUS_RELEASED,
                result.getReleaseTransaction().getReleaseStatus());
        assertEquals(MesReleaseFlowStatus.RELEASED, result.getApplicationStatus());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(applicationMapper).releaseFromManager(
                701L, 5, fixture.reportSnapshotHash(), 1001L, 2001L);
        verify(workTaskMapper).completeManagerReleaseTask(2001L, fixture.now(), "approved");
        verify(auditRecorder).record(any());
    }

    @Test
    void completeAfterFinalizationCarriesFormalMarketReleaseSignatureIdToAudit() {
        Fixture fixture = fixture();
        fixture.command().setSignatureId(7301L);
        stubApproval(fixture);
        when(applicationMapper.releaseFromManager(
                701L, 5, fixture.reportSnapshotHash(), 1001L, 2001L)).thenReturn(1);
        when(workTaskMapper.completeManagerReleaseTask(2001L, fixture.now(), "approved")).thenReturn(1);

        MesProductionReleaseManagerApprovalResult prepared = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());
        service.completeAfterFinalization(
                ACTOR_USER_ID, fixture.command(), prepared, fixture.releasedTransaction().setApprovalSignatureId(7701L).setApprovedBy(ACTOR_USER_ID)
                .setApprovalSignoffEvidenceHash(fixture.command().getSignoffEvidenceHash()));

        ArgumentCaptor<MesReleaseFlowAuditCommand> captor =
                ArgumentCaptor.forClass(MesReleaseFlowAuditCommand.class);
        verify(auditRecorder).record(captor.capture());
        assertEquals(7701L, captor.getValue().getSignatureId());
    }

    @Test
    void changedReportSnapshotBlocksBeforeAnyReleaseWrite() {
        Fixture fixture = fixture();
        stubApproval(fixture);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L))
                .thenReturn(fixture.application().setReportSnapshotHash("changed-snapshot"));

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        assertEquals(MesReleaseFlowBlockerType.REPORT_SNAPSHOT_CHANGED,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(applicationMapper, never()).releaseFromManager(any(), any(), any(), any(), any());
    }

    @Test
    void staleReleaseTransactionVersionBlocksBeforeTaskOrReleaseWrite() {
        Fixture fixture = fixture();
        fixture.command().setExpectedVersion(2);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseTransactionMapper.selectByIdForUpdate(1001L)).thenReturn(fixture.transaction());

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        assertEquals(MesReleaseFlowBlockerType.STATE_VERSION_CONFLICT,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(workTaskMapper, never()).selectByIdForUpdate(any());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void frozenManagerCandidateCanPrepareAfterRoleMembershipChanges() {
        Fixture fixture = fixture();
        stubApproval(fixture);
        lenient().when(candidateResolver.resolveRequiredCandidates(1L,
                MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE))
                .thenReturn(new MesProductionReleaseRoleCandidates(
                        77L, MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE,
                        List.of(9999L), "changed-manager-candidate-hash"));

        MesProductionReleaseManagerApprovalResult result = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());

        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, result.getApplicationStatus());
        assertEquals(1001L, result.getReleaseTransaction().getId());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void activeOrderFormalFactsPrepareAfterDatabaseDatetimePrecisionRoundTrip() {
        Fixture fixture = activeOrderFormalFactFixture();
        stubApproval(fixture);
        lenient().when(businessReadinessService.resolveBusinessReadinessChecks(any()))
                .thenReturn(blockingReadiness());
        when(businessReadinessService.resolveActiveOrderFormalFactsReadiness(any(), any()))
                .thenReturn(passReadiness());

        MesProductionReleaseManagerApprovalResult result = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());

        assertEquals(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, result.getApplicationStatus());
        assertEquals(fixture.reportSnapshotHash(), result.getReportSnapshotHash());
        verify(businessReadinessService).resolveActiveOrderFormalFactsReadiness(any(), any());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void sameKeySamePayloadReplaysReleasedReceiptWithoutWrites() {
        Fixture fixture = fixture();
        when(workTaskMapper.selectById(2001L)).thenReturn(fixture.workTask());
        fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED).setVersion(6);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                1001L, "APPROVE", fixture.command().getIdempotencyKey()))
                .thenReturn(replayEvent(fixture));
        when(releaseTransactionMapper.selectById(1001L)).thenReturn(fixture.releasedTransaction().setApprovalSignatureId(7701L).setApprovedBy(ACTOR_USER_ID)
                .setApprovalSignoffEvidenceHash(fixture.command().getSignoffEvidenceHash()));
        when(batchExecutionMapper.selectById(901L)).thenReturn(fixture.batch());
        when(signoffService.findVerifiedSignatureId(any(), any(), any(), any(), any())).thenReturn(Optional.of(7701L));

        MesProductionReleaseManagerApprovalResult result = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());

        org.junit.jupiter.api.Assertions.assertTrue(result.isReplayed());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(applicationMapper, never()).releaseFromManager(any(), any(), any(), any(), any());
    }

    @Test
    void changedBusinessReadinessBlocksBeforeSignoffAndReleaseWrite() {
        Fixture fixture = fixture();
        stubApproval(fixture);
        when(businessReadinessService.resolveBusinessReadinessChecks(any()))
                .thenReturn(blockingReadiness());

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        assertEquals(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(signoffService, never()).findVerifiedSignatureId(any(), any(), any(), any(), any());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(applicationMapper, never()).releaseFromManager(any(), any(), any(), any(), any());
    }

    @Test
    void sameKeyReplayUsesOriginalExpectedVersionAfterTransactionVersionAdvances() {
        Fixture fixture = fixture();
        when(workTaskMapper.selectById(2001L)).thenReturn(fixture.workTask());
        fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED).setVersion(6);
        MesProEdhrReleaseTransactionEventDO event = replayEvent(fixture);
        fixture.command().setExpectedVersion(4);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                1001L, "APPROVE", fixture.command().getIdempotencyKey())).thenReturn(event);
        when(releaseTransactionMapper.selectById(1001L)).thenReturn(fixture.releasedTransaction().setApprovalSignatureId(7701L).setApprovedBy(ACTOR_USER_ID)
                .setApprovalSignoffEvidenceHash(fixture.command().getSignoffEvidenceHash()));
        when(batchExecutionMapper.selectById(901L)).thenReturn(fixture.batch());
        when(signoffService.findVerifiedSignatureId(any(), any(), any(), any(), any())).thenReturn(Optional.of(7701L));

        MesProductionReleaseManagerApprovalResult result = service.prepareForFinalization(
                ACTOR_USER_ID, fixture.command());

        org.junit.jupiter.api.Assertions.assertTrue(result.isReplayed());
    }

    @Test
    void sameKeyDifferentPayloadIsRejected() {
        Fixture fixture = fixture();
        when(workTaskMapper.selectById(2001L)).thenReturn(fixture.workTask());
        fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED).setVersion(6);
        MesProEdhrReleaseTransactionEventDO event = replayEvent(fixture);
        fixture.command().setApprovalOpinion("changed opinion");
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                1001L, "APPROVE", fixture.command().getIdempotencyKey())).thenReturn(event);

        MesReleaseFlowBlockerException failure = assertThrows(
                MesReleaseFlowBlockerException.class,
                () -> service.prepareForFinalization(ACTOR_USER_ID, fixture.command()));

        assertEquals(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT,
                failure.getFailure().getBlockers().get(0).getBlockerType());
        verify(releaseTransactionMapper, never()).approveProductionRelease(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void negativeDecisionAllowsSignedManagerRejectionWithoutRequiringPassingQualityEvidence() {
        Fixture fixture = fixture(); stubApproval(fixture);
        var command = negativeCommand(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction.REJECT);
        var prepared = service.prepareNegativeDecision(command);
        assertEquals(701L, prepared.getApplication().getId());
        when(applicationMapper.compareAndSetStatus(701L, 5,
                MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, "MARKET_RELEASE_REJECTED")).thenReturn(1);
        service.completeNegativeDecision(prepared, "MARKET_RELEASE_REJECTED");
        verifyNoInteractions(workTaskService);
        verifyNoInteractions(businessReadinessService, auditRecorder);
    }

    @Test
    void negativeDecisionRejectsUnsignedOrUnassignedQaDecision() {
        Fixture fixture = fixture(); stubApproval(fixture);
        var command = negativeCommand(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction.REJECT)
                .setPasswordReauthenticated(false);
        assertThrows(IllegalArgumentException.class, () -> service.prepareNegativeDecision(command));
        command.setPasswordReauthenticated(true).setQaReviewerUserId(null);
        assertThrows(IllegalArgumentException.class, () -> service.prepareNegativeDecision(command));
    }

    @Test
    void withdrawalRequiresOriginalApplicantAndUndecidedVersion() {
        Fixture fixture = fixture(); fixture.application().setAppliedBy(999L); stubApproval(fixture);
        var command = negativeCommand(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction.WITHDRAW);
        assertThrows(IllegalArgumentException.class, () -> service.prepareNegativeDecision(command));
        fixture.application().setAppliedBy(ACTOR_USER_ID);
        var prepared = service.prepareNegativeDecision(command);
        assertEquals(701L, prepared.getApplication().getId());
        when(applicationMapper.compareAndSetStatus(701L, 5,
                MesReleaseFlowStatus.MANAGER_RELEASE_PENDING, "MARKET_RELEASE_WITHDRAWN")).thenReturn(1);
        service.completeNegativeDecision(prepared, "MARKET_RELEASE_WITHDRAWN");
        verifyNoInteractions(workTaskService);
        command.setExpectedVersion(2);
        assertThrows(MesReleaseFlowBlockerException.class, () -> service.prepareNegativeDecision(command));
    }

    @Test
    void negativeDecisionCannotUndoReleasedApplication() {
        Fixture fixture = fixture(); fixture.application().setApplicationStatus(MesReleaseFlowStatus.RELEASED);
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseTransactionMapper.selectByIdForUpdate(1001L)).thenReturn(fixture.releasedTransaction());
        assertThrows(MesReleaseFlowBlockerException.class, () -> service.prepareNegativeDecision(
                negativeCommand(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction.WITHDRAW)));
    }

    private cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationCommand negativeCommand(
            cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction action) {
        return new cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationCommand()
                .setAction(action).setActorUserId(ACTOR_USER_ID).setReleaseTransactionId(1001L)
                .setWorkTaskId(2001L).setExpectedVersion(3).setPasswordReauthenticated(true)
                .setQaReviewerUserId(9001L).setDecisionReason("证据不满足放行要求");
    }

    private void stubApproval(Fixture fixture) {
        when(applicationMapper.selectByReleaseTransactionIdForUpdate(1001L)).thenReturn(fixture.application());
        when(releaseTransactionMapper.selectByIdForUpdate(1001L)).thenReturn(fixture.transaction());
        when(workTaskMapper.selectByIdForUpdate(2001L)).thenReturn(fixture.workTask());
        when(batchExecutionMapper.selectById(901L)).thenReturn(fixture.batch());
        lenient().when(batchTaskMapper.selectListByBatchExecutionId(901L)).thenReturn(fixture.batchTasks());
        lenient().when(candidateResolver.resolveRequiredCandidates(1L,
                MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE))
                .thenReturn(new MesProductionReleaseRoleCandidates(
                        77L, MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE,
                        List.of(ACTOR_USER_ID), "manager-candidate-hash"));
        lenient().when(signoffService.findVerifiedSignatureId(any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(7701L));
        lenient().when(businessReadinessService.resolveBusinessReadinessChecks(any()))
                .thenReturn(passReadiness());
    }

    private MesProductionReleaseBusinessReadiness passReadiness() {
        return new MesProductionReleaseBusinessReadiness(
                "PASS", "PASS", "PASS", "PASS", "PASS", "PASS",
                6, 0, 0, "{\"items\":[]}", "business-readiness-hash", List.of());
    }

    private MesProductionReleaseBusinessReadiness blockingReadiness() {
        return new MesProductionReleaseBusinessReadiness(
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS,
                MesProEdhrReleaseServiceImpl.STATUS_PRECHECK_REQUIRED,
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE,
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE,
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_NOT_APPLICABLE,
                MesProEdhrReleaseServiceImpl.CHECK_RESULT_PASS,
                6, 1, 1, "{\"items\":[]}", "business-readiness-blocked-hash", List.of());
    }

    private Fixture fixture() {
        List<MesProductionReleaseReportNodeEvidence> evidences = List.of(
                evidence(911L, "FINISHED_PRODUCT_INSPECTION_RECORD", null, 1011L, '1'),
                evidence(912L, "FINISHED_PRODUCT_INSPECTION_REPORT", null, 1012L, '2'),
                evidence(913L, "INCOMING_INSPECTION_REPORT", null, 1013L, '3'),
                evidence(914L, "STERILIZATION_REPORT", "STER-001", 1014L, '4'));
        MesProcessPoolActiveOrderReleaseApplicationDO application = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setId(701L)
                .setActiveOrderId(801L)
                .setWorkOrderId(301L)
                .setBatchExecutionId(901L)
                .setReleaseTransactionId(1001L)
                .setReleaseApprovalWorkTaskId(2001L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING)
                .setVersion(5);
        String reportSnapshotHash = MesProductionReleaseReportSnapshots.hash(application, evidences);
        application.setTenantId(1L);
        application.setReportSnapshotHash(reportSnapshotHash);
        List<MesProEdhrBatchExecutionTaskDO> batchTasks = evidences.stream()
                .map(evidence -> new MesProEdhrBatchExecutionTaskDO()
                        .setId(evidence.getBatchTaskId())
                        .setBatchExecutionId(901L)
                        .setNodeType(evidence.getNodeType())
                        .setStatus(40)
                        .setSpecialPayloadJson(evidence.toPayloadJson()))
                .toList();
        MesProEdhrReleaseApproveReqVO command = new MesProEdhrReleaseApproveReqVO()
                .setReleaseTransactionId(1001L)
                .setWorkTaskId(2001L)
                .setExpectedVersion(3)
                .setIdempotencyKey("manager-release-001")
                .setSignoffEvidenceHash(DigestUtil.sha256Hex(SIGNATURE_URL))
                .setSignoffSubjectId("signed-subject")
                .setApprovalOpinion("approved");
        return new Fixture(application, reportSnapshotHash, batchTasks, command);
    }

    private Fixture activeOrderFormalFactFixture() {
        Fixture fixture = fixture();
        LocalDateTime preciseDecidedAt = LocalDateTime.of(2026, 9, 20, 10, 0, 0, 797000000);
        MesProcessPoolActiveOrderReleaseApplicationDO application = fixture.application()
                .setActiveOrderId(801L)
                .setWorkOrderId(301L)
                .setWorkOrderCode("WO-001")
                .setBatchCode("BATCH-001")
                .setPqcReleaseWorkTaskId(951L)
                .setPqcDecision("APPROVE")
                .setPqcDecidedBy(ACTOR_USER_ID)
                .setPqcDecidedAt(preciseDecidedAt.plusSeconds(1).withNano(0))
                .setSourceSnapshotHash("active-order-source-hash");
        String formalFactsHash = MesProductionReleaseFormalFactSnapshots.activeOrderFactsSnapshotHash(
                application, "APPROVE", ACTOR_USER_ID, preciseDecidedAt);
        application.setReportSnapshotHash(formalFactsHash);
        return new Fixture(application, formalFactsHash, fixture.batchTasks(), fixture.command());
    }

    private MesProEdhrReleaseTransactionEventDO replayEvent(Fixture fixture) {
        String payloadHash = MesReleaseFlowIdempotency.payloadHash(
                String.valueOf(fixture.command().getReleaseTransactionId()),
                String.valueOf(fixture.command().getWorkTaskId()),
                String.valueOf(fixture.command().getExpectedVersion()),
                String.valueOf(ACTOR_USER_ID),
                fixture.command().getSignoffSubjectId(),
                fixture.command().getSignoffEvidenceHash(),
                fixture.command().getApprovalOpinion(),
                fixture.reportSnapshotHash());
        JSONObject snapshot = new JSONObject(true);
        snapshot.put("signatureId", 7701L);
        snapshot.put("reportSnapshotHash", fixture.reportSnapshotHash());
        snapshot.put("expectedVersion", fixture.command().getExpectedVersion());
        snapshot.put("managerApprovalPayloadHash", payloadHash);
        return new MesProEdhrReleaseTransactionEventDO()
                .setReleaseTransactionId(1001L)
                .setEventType("APPROVE")
                .setIdempotencyKey(fixture.command().getIdempotencyKey())
                .setEventSnapshotJson(snapshot.toJSONString());
    }

    private MesProductionReleaseReportNodeEvidence evidence(
            Long batchTaskId, String nodeType, String sterilizationBatchNo, Long attachmentId, char hashDigit) {
        return new MesProductionReleaseReportNodeEvidence()
                .setBatchExecutionId(901L)
                .setBatchTaskId(batchTaskId)
                .setNodeType(nodeType)
                .setSterilizationBatchNo(sterilizationBatchNo)
                .setActiveAttachmentVersion(1)
                .setAttachmentIds(List.of(attachmentId))
                .setAttachmentHashes(List.of(String.valueOf(hashDigit).repeat(64)));
    }

    private record Fixture(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            String reportSnapshotHash,
            List<MesProEdhrBatchExecutionTaskDO> batchTasks,
            MesProEdhrReleaseApproveReqVO command) {

        MesProEdhrReleaseTransactionDO transaction() {
            return new MesProEdhrReleaseTransactionDO()
                    .setId(1001L)
                    .setWorkOrderId(301L)
                    .setBatchExecutionId(901L)
                    .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL)
                    .setVersion(3);
        }

        MesProEdhrReleaseTransactionDO releasedTransaction() {
            return transaction().setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_RELEASED).setVersion(4);
        }

        MesProEdhrWorkTaskDO workTask() {
            return new MesProEdhrWorkTaskDO()
                    .setId(2001L)
                    .setWorkOrderId(301L)
                    .setTaskType("RELEASE_APPROVE")
                    .setBatchExecutionId(901L)
                    .setBusinessScopeType("RELEASE_TRANSACTION")
                    .setBusinessScopeId(1001L)
                    .setCandidateSourceType("ROLE_GROUP")
                    .setCandidateSourceId(77L)
                    .setCandidateUserSnapshot(String.valueOf(ACTOR_USER_ID))
                    .setResponsibilitySourceKey(MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE)
                    .setStatus(MesProEdhrWorkTaskStatus.TODO);
        }

        MesProEdhrBatchExecutionDO batch() {
            return new MesProEdhrBatchExecutionDO().setId(901L).setTenantId(1L).setWorkOrderId(301L).setRouteId(501L);
        }

        java.time.LocalDateTime now() {
            return java.time.LocalDateTime.ofInstant(Instant.parse("2026-08-16T00:00:00Z"), ZoneId.systemDefault());
        }
    }
}
