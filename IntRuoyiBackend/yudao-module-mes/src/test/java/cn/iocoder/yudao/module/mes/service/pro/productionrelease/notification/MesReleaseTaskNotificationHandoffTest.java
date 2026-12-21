package cn.iocoder.yudao.module.mes.service.pro.productionrelease.notification;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowAuditRecorder;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplicationPersistenceService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadiness;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadinessService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerStageInitializerImpl;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.report.MesProductionReleaseManagerStageInitializationCommand;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCandidates;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.productionrelease.MesReleaseTaskNotifyDeliveryDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.productionrelease.MesReleaseTaskNotifyDeliveryMapper;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Formal handoffs retain their business tasks without registering inbox delivery. */
class MesReleaseTaskNotificationHandoffTest {

    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications =
            mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
    private final MesProEdhrWorkTaskMapper tasks = mock(MesProEdhrWorkTaskMapper.class);
    private final MesReleaseFlowAuditRecorder audit = mock(MesReleaseFlowAuditRecorder.class);

    @BeforeEach
    void beginBusinessTransactionContext() {
        TenantContextHolder.setTenantId(1L);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    @AfterEach
    void clearTransactionContext() {
        TransactionSynchronizationManager.clear();
        TenantContextHolder.clear();
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void newPqcReleaseTaskCreatesTodoWithoutInboxDelivery() {
        MesProcessPoolActiveOrderReleaseApplicationDO application = newApplication();
        when(applications.insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class)))
                .thenAnswer(invocation -> {
                    ((MesProcessPoolActiveOrderReleaseApplicationDO) invocation.getArgument(0)).setId(224L);
                    return 1;
                });
        when(applications.updateById(any(MesProcessPoolActiveOrderReleaseApplicationDO.class))).thenReturn(1);
        assignWorkTaskId(2734L);

        persistence()
                .persistPending(application, new MesProductionReleaseRoleCandidates(
                        910494L, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER,
                        List.of(1L, 1300L, 2022L, 9908090335L, 9908090346L), "pqc-candidates"));

        ArgumentCaptor<MesProEdhrWorkTaskDO> task = ArgumentCaptor.forClass(MesProEdhrWorkTaskDO.class);
        verify(tasks).insert(task.capture());
        assertEquals("1,1300,2022,9908090335,9908090346", task.getValue().getCandidateUserSnapshot());
        assertEquals(2734L, application.getPqcReleaseWorkTaskId());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @Test
    void formalPqcApprovalCreatesManagerTaskWithoutInboxDelivery() {
        var actor = new cn.iocoder.yudao.framework.security.core.LoginUser().setId(9908090346L).setTenantId(1L);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(actor, null, List.of()));
        MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
        MesProEdhrReleaseTransactionMapper releases = mock(MesProEdhrReleaseTransactionMapper.class);
        MesProductionReleaseRequiredCandidateResolver candidates =
                mock(MesProductionReleaseRequiredCandidateResolver.class);
        MesProductionReleaseBusinessReadinessService readiness =
                mock(MesProductionReleaseBusinessReadinessService.class);
        MesProcessPoolActiveOrderReleaseApplicationDO application = newApplication()
                .setId(224L).setBatchExecutionId(952L).setPqcReleaseWorkTaskId(2734L)
                .setApplicationStatus(MesReleaseFlowStatus.MANAGER_RELEASE_PENDING).setVersion(5)
                .setPqcDecision("APPROVE").setPqcDecidedBy(9908090346L)
                .setPqcDecidedAt(LocalDateTime.of(2026, 10, 3, 12, 0));
        String hash = MesProductionReleaseFormalFactSnapshots.recomputeActiveOrderFactsSnapshot(application);
        application.setReportSnapshotHash(hash);
        when(applications.selectById(224L)).thenReturn(application);
        when(batches.selectById(952L)).thenReturn(new MesProEdhrBatchExecutionDO()
                .setId(952L).setBatchExecutionCode("BE-952").setWorkOrderId(990274L)
                .setWorkOrderCode("WO-NOTIFY").setBatchCode("BATCH-NOTIFY").setRouteId(400L));
        when(candidates.resolveRequiredCandidates(1L, MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE))
                .thenReturn(new MesProductionReleaseRoleCandidates(910495L,
                        MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE,
                        List.of(1L, 9908090347L), "manager-candidates"));
        when(readiness.resolveActiveOrderFormalFactsReadiness(any(MesProEdhrBatchExecutionDO.class),
                any(MesProcessPoolActiveOrderReleaseApplicationDO.class)))
                .thenReturn(new MesProductionReleaseBusinessReadiness("PASS", "PASS", "NOT_APPLICABLE",
                        "NOT_APPLICABLE", "NOT_APPLICABLE", "PASS", 6, 0, 0,
                        "{\"items\":[]}", "readiness-hash", List.of()));
        when(releases.insert(any(MesProEdhrReleaseTransactionDO.class))).thenAnswer(invocation -> {
            ((MesProEdhrReleaseTransactionDO) invocation.getArgument(0)).setId(449L);
            return 1;
        });
        assignWorkTaskId(2735L);

        var initializer = new MesProductionReleaseManagerStageInitializerImpl(applications, batches, releases, tasks,
                candidates, readiness);
        ReflectionTestUtils.setField(initializer, "workTaskService",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService.class));
        ReflectionTestUtils.setField(initializer, "approvalAuthority",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class));
        when(batches.selectByTenantIdAndIdForUpdate(1L, 952L))
                .thenReturn(new MesProEdhrBatchExecutionDO().setId(952L).setTenantId(1L));
        ReflectionTestUtils.setField(initializer, "lifecycleGuard", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard.class));
        var releaseFacts = mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl.class);
        ReflectionTestUtils.setField(initializer, "releaseFacts", releaseFacts);
        var activeOrderFacts = mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrActiveOrderReleaseFactService.class);
        ReflectionTestUtils.setField(initializer, "activeOrderFacts", activeOrderFacts);
        var completionProof = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrSourceCreationEvidence(
                "COMPLETION_MAIN_V1", 12L, "12", "1", "d".repeat(64), 13L, "e".repeat(64));
        when(activeOrderFacts.require(224L, 952L, hash)).thenReturn(
                new cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrVerifiedActiveOrderReleaseFact(
                        224L, 952L, hash, "d".repeat(64), completionProof, 14L, "f".repeat(64), 15L));
        when(releaseFacts.produceActiveOrderManagerPrecheck(any(), any(), any(), any())).thenAnswer(invocation -> {
            MesProEdhrReleaseTransactionDO transaction = invocation.getArgument(0);
            return transaction.setRequiredCheckCount(6).setFailedCheckCount(0).setBlockingCheckCount(0)
                    .setPrecheckSnapshotJson("{\"requiredCheckCount\":6}");
        });
        var initializerAudit = mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class);
        when(initializerAudit.append(any(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand.class)))
                .thenReturn(new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(
                        21L, 1L, "f".repeat(64), false));
        ReflectionTestUtils.setField(initializer, "audit", initializerAudit);
        ReflectionTestUtils.setField(initializer, "handoffAssociations",
                mock(cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrManagedHandoffMaterialAssociationStore.class));
        when(releases.updateById(any(MesProEdhrReleaseTransactionDO.class))).thenReturn(1);
        initializer.initializeManagerReleaseStage(
                new MesProductionReleaseManagerStageInitializationCommand().setApplicationId(224L)
                        .setBatchExecutionId(952L).setExpectedApplicationVersion(5)
                        .setReportSnapshotHash(hash).setActiveOrderFormalFacts(true)
                        .setSourceMethod("MANAGED_PQC_APPROVE").setSourceWorkTaskId(2734L)
                        .setSourceActorId(9908090346L).setSourceExpectedApplicationVersion(4)
                        .setSourceIdempotencyKey("notify-manager-handoff")
                        .setSourcePayloadHash("a".repeat(64)).setReportEvidences(List.of()));

        ArgumentCaptor<MesProEdhrWorkTaskDO> task = ArgumentCaptor.forClass(MesProEdhrWorkTaskDO.class);
        verify(tasks).insert(task.capture());
        assertEquals("1,9908090347", task.getValue().getCandidateUserSnapshot());
        assertEquals("RELEASE_APPROVE", task.getValue().getTaskType());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @Test
    void applicationReplayDoesNotCreateOrScheduleAnotherAssignedEvent() {
        MesProcessPoolActiveOrderReleaseApplicationDO incoming = newApplication();
        MesProcessPoolActiveOrderReleaseApplicationDO stored = newApplication().setId(224L)
                .setPqcReleaseWorkTaskId(2734L);
        when(applications.insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class)))
                .thenThrow(new DuplicateKeyException("same formal request"));
        when(applications.selectByRequestIdempotencyKey(1009200409L, "NOTIFY-REQUEST"))
                .thenReturn(stored);

        var result = persistence()
                .persistPending(incoming, new MesProductionReleaseRoleCandidates(910494L,
                        MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER, List.of(9908090346L), "candidates"));

        assertEquals(2734L, result.getPqcReleaseWorkTaskId());
        verifyNoInteractions(tasks, audit);
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    @Test
    void failedPqcTaskBindingDoesNotScheduleAnyNotification() {
        when(applications.insert(any(MesProcessPoolActiveOrderReleaseApplicationDO.class)))
                .thenAnswer(invocation -> {
                    ((MesProcessPoolActiveOrderReleaseApplicationDO) invocation.getArgument(0)).setId(224L);
                    return 1;
                });
        when(applications.updateById(any(MesProcessPoolActiveOrderReleaseApplicationDO.class))).thenReturn(0);
        assignWorkTaskId(2734L);

        assertThrows(IllegalStateException.class,
                () -> persistence()
                        .persistPending(newApplication(), new MesProductionReleaseRoleCandidates(910494L,
                                MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER,
                                List.of(9908090346L), "candidates")));
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
        verifyNoInteractions(audit);
    }

    private void assignWorkTaskId(long id) {
        when(tasks.insert(any(MesProEdhrWorkTaskDO.class))).thenAnswer(invocation -> {
            ((MesProEdhrWorkTaskDO) invocation.getArgument(0)).setId(id);
            return 1;
        });
        when(tasks.updateById(any(MesProEdhrWorkTaskDO.class))).thenReturn(1);
    }

    private MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistence() {
        var service = new MesTeamLeaderActiveOrderReleaseApplicationPersistenceService(applications, tasks, audit);
        return service;
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO newApplication() {
        return new MesProcessPoolActiveOrderReleaseApplicationDO().setActiveOrderId(1009200409L)
                .setWorkOrderId(990274L).setWorkOrderCode("WO-NOTIFY").setBatchCode("BATCH-NOTIFY")
                .setRouteId(400L).setRouteVersionId(401L).setVersion(1)
                .setApplicationStatus(MesReleaseFlowStatus.PQC_RELEASE_PENDING)
                .setRequestIdempotencyKey("NOTIFY-REQUEST").setBusinessIdempotencyKey("NOTIFY-BUSINESS")
                .setSourceSnapshotHash("formal-source-hash").setAppliedBy(9908090341L)
                .setAppliedAt(LocalDateTime.of(2026, 10, 3, 11, 0));
    }
}
