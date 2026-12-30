package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.*;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.*;

import static cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseRevocationService.*;
import static org.junit.jupiter.api.Assertions.*;

class MesPqcProductionReleaseRevocationServiceTest {
    @Test void anotherAuthorizedCandidateCanRevokeWithoutTextAndKeepsOriginalHistory() {
        var fixture = new RevocationFixture();
        TenantContextHolder.setTenantId(8L);
        try {
            assertEquals(15L, fixture.service.revoke(9L, new Request(5L, 6L, 4, null)));
            verify(fixture.releases).withdrawPendingMarketForPqc(eq(fixture.app), eq(fixture.batch), eq(9L),
                    eq("生产放行已撤销，关联申请 5"));
            var pending = ArgumentCaptor.forClass(MesProcessPoolActiveOrderReleaseApplicationDO.class);
            verify(fixture.persistence).persistPending(pending.capture(), any(), eq(9L));
            assertEquals(7L, pending.getValue().getAppliedBy());
            assertEquals("PQC_REOPEN:5", pending.getValue().getRequestIdempotencyKey());
            assertEquals(7L, fixture.app.getPqcDecidedBy());
            assertEquals("APPROVE", fixture.app.getPqcDecision());
            var audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
            verify(fixture.audit).append(audit.capture());
            assertNull(audit.getValue().getReason());
            assertEquals("SYSTEM", audit.getValue().getReasonSource());
        } finally { TenantContextHolder.clear(); }
    }

    @Test void currentCandidateAndOriginalSignatureAreValidatedIndependently() {
        for (String snapshot : List.of("7", "9")) {
            var fixture = new RevocationFixture();
            fixture.task.setCandidateUserSnapshot(snapshot);
            TenantContextHolder.setTenantId(8L);
            try {
                assertThrows(ServiceException.class, () -> fixture.service.revoke(9L, new Request(5L, 6L, 4, null)));
                verifyNoInteractions(fixture.releases, fixture.persistence);
            } finally { TenantContextHolder.clear(); }
        }
        var fixture = new RevocationFixture();
        when(fixture.candidates.resolveRequiredCandidates(anyLong(), anyString())).thenReturn(
                new MesProductionReleaseRoleCandidates(1L, "PQC_RELEASE_OWNER", List.of(7L), "snapshot"));
        TenantContextHolder.setTenantId(8L);
        try {
            assertThrows(ServiceException.class, () -> fixture.service.revoke(9L, new Request(5L, 6L, 4, null)));
            verifyNoInteractions(fixture.releases, fixture.persistence);
        } finally { TenantContextHolder.clear(); }
    }

    private final class RevocationFixture {
        final GxpAuditService audit = mock(GxpAuditService.class);
        final MesProEdhrReleaseServiceImpl releases = mock(MesProEdhrReleaseServiceImpl.class);
        final MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistence = mock(MesTeamLeaderActiveOrderReleaseApplicationPersistenceService.class);
        final MesProductionReleaseRequiredCandidateResolver candidates = mock(MesProductionReleaseRequiredCandidateResolver.class);
        final MesProcessPoolActiveOrderReleaseApplicationDO app = approved("MANAGER_RELEASE_PENDING")
                .setBatchExecutionId(14L).setActiveOrderId(12L).setWorkOrderId(13L).setBatchCode("B").setAppliedBy(7L)
                .setReleaseTransactionId(20L).setReleaseApprovalWorkTaskId(21L);
        final MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO().setId(14L).setWorkOrderId(13L).setBatchCode("B").setStatus(20);
        final MesProEdhrWorkTaskDO task = new MesProEdhrWorkTaskDO().setId(6L).setTaskType("PQC_PRODUCTION_RELEASE")
                .setBusinessScopeType("RELEASE_APPLICATION").setBusinessScopeId(5L).setWorkOrderId(13L)
                .setBatchExecutionId(14L).setStatus("DONE").setReason("APPROVE")
                .setCompletedAt(app.getPqcDecidedAt()).setCandidateUserSnapshot("7,9");
        final MesPqcProductionReleaseRevocationService service;
        RevocationFixture() {
            var apps = mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
            var orders = mock(MesProcessPoolActiveOrderMapper.class);
            var works = mock(MesProWorkOrderMapper.class);
            var batches = mock(MesProEdhrBatchExecutionMapper.class);
            var tasks = mock(MesProEdhrWorkTaskMapper.class);
            var states = mock(MesReleaseAffectedStateCollector.class);
            var order = new MesProcessPoolActiveOrderDO().setId(12L).setWorkOrderId(13L)
                    .setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED");
            var work = new MesProWorkOrderDO().setId(13L);
            order.setTenantId(8L);
            work.setTenantId(8L);
            batch.setTenantId(8L);
            when(apps.selectById(5L)).thenReturn(app);
            when(apps.selectByIdForUpdate(5L)).thenReturn(app);
            when(apps.selectLatestByActiveOrderId(12L)).thenReturn(app);
            when(apps.compareAndSetStatus(5L, 4, "MANAGER_RELEASE_PENDING", "PQC_APPROVAL_REVOKED")).thenReturn(1);
            when(apps.bindP3BatchExecution(15L, 2, 14L)).thenReturn(1);
            when(orders.selectByIdForUpdate(12L)).thenReturn(order);
            when(works.selectByIdForUpdate(13L)).thenReturn(work);
            when(batches.selectByTenantIdAndIdForUpdate(8L, 14L)).thenReturn(batch);
            when(tasks.selectByIdAndTenantForUpdate(6L, 8L)).thenReturn(task);
            when(candidates.resolveRequiredCandidates(anyLong(), anyString())).thenReturn(
                    new MesProductionReleaseRoleCandidates(1L, "PQC_RELEASE_OWNER", List.of(7L, 9L), "snapshot"));
            when(persistence.persistPending(any(), any(), eq(9L))).thenReturn(
                    new MesTeamLeaderActiveOrderReleaseApplicationResult().setApplicationId(15L).setPqcReleaseWorkTaskId(16L).setVersion(2));
            when(states.capture(any(), any(), any(), any(), anyBoolean())).thenReturn(Map.of());
            service = new MesPqcProductionReleaseRevocationService(audit, mock(ApprovalAuthorityApi.class), apps,
                    orders, works, batches, tasks, mock(MesProEdhrWorkTaskService.class), releases,
                    mock(MesEdhrBatchLifecycleGuard.class), mock(MesProEdhrNonconformanceReviewService.class), candidates, persistence, states);
        }
    }
    private final Request request = new Request(5L, 6L, 4, "误操作");
    private MesProcessPoolActiveOrderReleaseApplicationDO approved(String status) {
        var row = new MesProcessPoolActiveOrderReleaseApplicationDO().setId(5L).setPqcReleaseWorkTaskId(6L)
                .setPqcDecidedBy(7L).setPqcDecision("APPROVE").setPqcDecidedAt(LocalDateTime.now())
                .setVersion(4).setApplicationStatus(status);
        row.setTenantId(8L);
        return row;
    }

    @Test void currentDecisionBeforeMarketReleaseDoesNotRequireTheOriginalSigner() {
        for (var status : List.of("MANAGER_RELEASE_PENDING", "REPORT_UPLOAD_PENDING")) {
            var app = approved(status);
            assertDoesNotThrow(() -> requireRevocable(app, 7L, request, 8L));
            assertDoesNotThrow(() -> requireRevocable(app, 9L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(app, 7L, request, 9L));
            assertThrows(ServiceException.class, () -> requireRevocable(app.setVersion(5), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setPqcReleaseWorkTaskId(9L), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setPqcDecision("REJECT"), 7L, request, 8L));
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status).setQaClosureReviewId(19L), 7L, request, 8L));
        }
    }

    @Test void missingOriginalSignerStillInvalidatesTheHistoricalDecision() {
        assertThrows(ServiceException.class, () -> requireRevocable(
                approved("MANAGER_RELEASE_PENDING").setPqcDecidedBy(null), 9L, request, 8L));
    }

    @Test void releasedCancelledAndPendingRoundsCannotBeRevoked() {
        for (var status : List.of("RELEASED", "MARKET_RELEASE_REJECTED", "MARKET_RELEASE_WITHDRAWN",
                "PQC_RELEASE_WITHDRAWN", "PQC_APPROVAL_REVOKED", "PQC_RELEASE_REJECTED", "PQC_RELEASE_PENDING",
                "NONCONFORMANCE_VOID", "NONCONFORMANCE_REWORK", "BATCH_VOIDED")) {
            assertThrows(ServiceException.class, () -> requireRevocable(approved(status), 7L, request, 8L), status);
        }
    }
}
