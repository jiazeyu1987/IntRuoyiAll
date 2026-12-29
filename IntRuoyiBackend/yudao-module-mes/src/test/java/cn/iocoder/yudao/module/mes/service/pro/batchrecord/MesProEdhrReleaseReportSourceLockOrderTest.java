package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationCommand;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.invokeMethod;
import static org.springframework.test.util.ReflectionTestUtils.setField;

class MesProEdhrReleaseReportSourceLockOrderTest {

    private static final Long TENANT = 1L;
    private static final Long ACTOR = 2L;
    private static final Long TASK = 10L;
    private static final Long RELEASE = 20L;
    private static final Long BATCH = 30L;
    private static final Long ORDER = 40L;
    private static final Long WORK_ORDER = 50L;

    private final MesProEdhrReleaseServiceImpl service = new MesProEdhrReleaseServiceImpl();
    private final MesProEdhrBatchExecutionMapper batches = mock(MesProEdhrBatchExecutionMapper.class);
    private final MesProEdhrReleaseTransactionMapper releases = mock(MesProEdhrReleaseTransactionMapper.class);
    private final MesProEdhrWorkTaskMapper tasks = mock(MesProEdhrWorkTaskMapper.class);
    private final MesProEdhrBatchExecutionOriginMapper origins = mock(MesProEdhrBatchExecutionOriginMapper.class);
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications =
            mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProductionReportManagementSummaryService summaries =
            mock(MesProductionReportManagementSummaryService.class);
    private final MesProductionReleaseManagerApprovalService manager =
            mock(MesProductionReleaseManagerApprovalService.class);
    private final MesProEdhrWorkTaskService taskService = mock(MesProEdhrWorkTaskService.class);
    private final MesMarketReleaseAccess access = mock(MesMarketReleaseAccess.class);
    private final GxpAuditService audit = mock(GxpAuditService.class);
    private final ApprovalAuthorityApi authority = mock(ApprovalAuthorityApi.class);
    private final MesEdhrBatchLifecycleGuard lifecycle = mock(MesEdhrBatchLifecycleGuard.class);
    private final MesProEdhrNonconformanceReviewService reviews = mock(MesProEdhrNonconformanceReviewService.class);

    private final MesProEdhrBatchExecutionDO batch = new MesProEdhrBatchExecutionDO()
            .setId(BATCH).setWorkOrderId(WORK_ORDER);
    private final MesProEdhrReleaseTransactionDO transaction = new MesProEdhrReleaseTransactionDO()
            .setId(RELEASE).setBatchExecutionId(BATCH).setWorkOrderId(WORK_ORDER)
            .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL);
    private final MesProEdhrWorkTaskDO task = new MesProEdhrWorkTaskDO()
            .setId(TASK).setBusinessScopeId(RELEASE).setBatchExecutionId(BATCH).setWorkOrderId(WORK_ORDER);

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        batch.setTenantId(TENANT);
        setField(service, "batchExecutionMapper", batches);
        setField(service, "releaseTransactionMapper", releases);
        setField(service, "workTaskMapper", tasks);
        setField(service, "batchExecutionOriginMapper", origins);
        setField(service, "releaseApplicationMapper", applications);
        setField(service, "approvalActiveOrders", orders);
        setField(service, "reportManagementSummaryService", summaries);
        setField(service, "managerApprovalService", manager);
        setField(service, "workTaskService", taskService);
        setField(service, "marketReleaseAccess", access);
        setField(service, "gxpAuditService", audit);
        setField(service, "approvalAuthority", authority);
        setField(service, "lifecycleGuard", lifecycle);
        setField(service, "nonconformanceReviewService", reviews);
        when(taskService.validateReleaseApprovalTask(TASK, null)).thenReturn(task);
        when(releases.selectById(RELEASE)).thenReturn(transaction);
        when(releases.selectByIdForUpdate(RELEASE)).thenReturn(transaction);
        when(batches.selectById(BATCH)).thenReturn(batch);
        when(batches.selectByTenantIdAndIdForUpdate(TENANT, BATCH)).thenReturn(batch);
        when(manager.isManagedReleaseTransaction(RELEASE)).thenReturn(true);
        when(applications.selectListByReleaseTransactionId(RELEASE)).thenReturn(List.of(
                new MesProcessPoolActiveOrderReleaseApplicationDO().setActiveOrderId(ORDER)));
        when(orders.selectByIdForUpdate(ORDER)).thenReturn(order(ORDER, TENANT));
        when(summaries.lockReleaseReports(List.of(ORDER))).thenReturn(List.of());
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void lockedGraphAuthorizesBeforeOrderEventBatchReleaseAndTaskLocks() {
        var reachedTaskLock = new IllegalStateException("task lock reached");
        when(tasks.selectByIdAndTenantForUpdate(TASK, TENANT)).thenThrow(reachedTaskLock);

        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR);
            assertSame(reachedTaskLock, assertThrows(IllegalStateException.class,
                    () -> service.readForApproval(TASK, ACTOR, true)));
        }

        var sequence = inOrder(taskService, access, manager, audit, authority,
                applications, orders, summaries, batches, releases, tasks);
        sequence.verify(taskService).validateReleaseApprovalTask(TASK, null);
        sequence.verify(manager).preflightApprovalCenterReview(ACTOR, task, transaction, batch);
        sequence.verify(audit).acquireLedgerLock();
        sequence.verify(authority).lockTenantApprovalAuthority(TENANT);
        sequence.verify(applications).selectListByReleaseTransactionId(RELEASE);
        sequence.verify(orders).selectByIdForUpdate(ORDER);
        sequence.verify(summaries).lockReleaseReports(List.of(ORDER));
        sequence.verify(batches, atLeastOnce()).selectByTenantIdAndIdForUpdate(TENANT, BATCH);
        sequence.verify(releases).selectByIdForUpdate(RELEASE);
        sequence.verify(tasks).selectByIdAndTenantForUpdate(TASK, TENANT);
    }

    @Test
    void previewAuthorizesWithoutTakingSourceOrGraphLocks() {
        var reachedOriginRead = new IllegalStateException("preview origin read reached");
        when(origins.selectListByBatchExecutionId(BATCH)).thenThrow(reachedOriginRead);

        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR);
            assertSame(reachedOriginRead, assertThrows(IllegalStateException.class,
                    () -> service.readForApproval(TASK, ACTOR, false)));
        }

        verify(manager).preflightApprovalCenterReview(ACTOR, task, transaction, batch);
        verifyNoInteractions(audit, authority, orders, summaries);
        verify(applications, never()).selectListByReleaseTransactionId(anyLong());
        verify(batches, never()).selectByTenantIdAndIdForUpdate(anyLong(), anyLong());
        verify(releases, never()).selectByIdForUpdate(anyLong());
        verify(tasks, never()).selectByIdAndTenantForUpdate(anyLong(), anyLong());
    }

    @Test
    void unmanagedLockedGraphDoesNotLockManagedReportSources() {
        when(manager.isManagedReleaseTransaction(RELEASE)).thenReturn(false);
        var reachedTaskLock = new IllegalStateException("unmanaged task lock reached");
        when(tasks.selectByIdAndTenantForUpdate(TASK, TENANT)).thenThrow(reachedTaskLock);

        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR);
            assertSame(reachedTaskLock, assertThrows(IllegalStateException.class,
                    () -> service.readForApproval(TASK, ACTOR, true)));
        }

        verifyNoInteractions(orders, summaries);
        verify(applications, never()).selectListByReleaseTransactionId(anyLong());
    }

    @Test
    void rejectedIdentityCannotReachSourceOrGraphLocks() {
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR + 1);
            assertThrows(RuntimeException.class, () -> service.readForApproval(TASK, ACTOR, true));
        }
        verifyNoInteractions(taskService, applications, orders, summaries, audit, authority, batches, releases, tasks);
    }

    @Test
    void deniedManagerCannotReachSourceOrGraphLocks() {
        var denied = new IllegalStateException("manager authorization denied");
        doThrow(denied).when(manager).preflightApprovalCenterReview(ACTOR, task, transaction, batch);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR);
            assertSame(denied, assertThrows(IllegalStateException.class,
                    () -> service.readForApproval(TASK, ACTOR, true)));
        }
        verifyNoInteractions(applications, orders, summaries, audit, authority, tasks);
        verify(batches, never()).selectByTenantIdAndIdForUpdate(anyLong(), anyLong());
        verify(releases, never()).selectByIdForUpdate(anyLong());
    }

    @ParameterizedTest
    @CsvSource({"41,1", "40,2"})
    void sourceOrderIdentityAndTenantMustMatchBeforeEventLocks(Long returnedOrder, Long returnedTenant) {
        when(orders.selectByIdForUpdate(ORDER)).thenReturn(order(returnedOrder, returnedTenant));
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(ACTOR);
            assertThrows(RuntimeException.class, () -> service.readForApproval(TASK, ACTOR, true));
        }
        verify(orders).selectByIdForUpdate(ORDER);
        verifyNoInteractions(summaries, tasks);
        verify(batches, never()).selectByTenantIdAndIdForUpdate(anyLong(), anyLong());
        verify(releases, never()).selectByIdForUpdate(anyLong());
    }

    @Test
    void directFinalizerLocksReportSourcesBeforeBatchLockAndAnyReleaseWrite() {
        var reachedBatchLock = new IllegalStateException("direct batch lock reached");
        when(batches.selectByTenantIdAndIdForUpdate(TENANT, BATCH)).thenThrow(reachedBatchLock);
        var command = new MesReleaseFinalizationCommand().setActorUserId(ACTOR)
                .setReleaseTransactionId(RELEASE).setBatchExecutionId(BATCH).setWorkTaskId(TASK);

        assertSame(reachedBatchLock, assertThrows(IllegalStateException.class,
                () -> invokeMethod(service, "finalizeApproval", command, null)));

        var sequence = inOrder(applications, orders, summaries, batches);
        sequence.verify(applications).selectListByReleaseTransactionId(RELEASE);
        sequence.verify(orders).selectByIdForUpdate(ORDER);
        sequence.verify(summaries).lockReleaseReports(List.of(ORDER));
        sequence.verify(batches).selectByTenantIdAndIdForUpdate(TENANT, BATCH);
        verify(releases, never()).selectByIdForUpdate(anyLong());
        verify(releases, never()).updateById(any(MesProEdhrReleaseTransactionDO.class));
        verify(releases, never()).approveProductionRelease(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void directFinalizerSourceLockFailurePreventsBatchLocksAndWrites() {
        var conflict = new IllegalStateException("report source lock unavailable");
        when(summaries.lockReleaseReports(List.of(ORDER))).thenThrow(conflict);
        var command = new MesReleaseFinalizationCommand().setActorUserId(ACTOR)
                .setReleaseTransactionId(RELEASE).setBatchExecutionId(BATCH).setWorkTaskId(TASK);

        assertSame(conflict, assertThrows(IllegalStateException.class,
                () -> invokeMethod(service, "finalizeApproval", command, null)));

        verify(batches, never()).selectByTenantIdAndIdForUpdate(anyLong(), anyLong());
        verify(releases, never()).selectByIdForUpdate(anyLong());
        verify(releases, never()).updateById(any(MesProEdhrReleaseTransactionDO.class));
        verify(releases, never()).approveProductionRelease(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void unmanagedDirectFinalizerDoesNotLockManagedReportSources() {
        when(manager.isManagedReleaseTransaction(RELEASE)).thenReturn(false);
        var reachedBatchLock = new IllegalStateException("unmanaged direct batch lock reached");
        when(batches.selectByTenantIdAndIdForUpdate(TENANT, BATCH)).thenThrow(reachedBatchLock);
        var command = new MesReleaseFinalizationCommand().setActorUserId(ACTOR)
                .setReleaseTransactionId(RELEASE).setBatchExecutionId(BATCH).setWorkTaskId(TASK);

        assertSame(reachedBatchLock, assertThrows(IllegalStateException.class,
                () -> invokeMethod(service, "finalizeApproval", command, null)));

        verifyNoInteractions(applications, orders, summaries);
        verify(releases, never()).approveProductionRelease(any(), any(), any(), any(), any(), any(), any(), any());
    }

    private static MesProcessPoolActiveOrderDO order(Long id, Long tenantId) {
        var order = new MesProcessPoolActiveOrderDO().setId(id).setWorkOrderId(WORK_ORDER);
        order.setTenantId(tenantId);
        return order;
    }
}
