package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationAdjustmentAuditDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationStateDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationAdjustmentAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationStateMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.Collection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesReportAllocationCommandServiceTest {

    @Mock private MesTeamLeaderScopeService scopeService;
    @Mock private MesProProcessPoolEventMapper eventMapper;
    @Mock private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private MesProcessPoolReportAllocationMapper allocationMapper;
    @Mock private MesProcessPoolReportAllocationStateMapper stateMapper;
    @Mock private MesProcessPoolReportAllocationAdjustmentAuditMapper auditMapper;
    @Mock private MesProcessPoolSubmissionReviewMapper reviewMapper;
    @Mock private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper revisionMapper;
    @Mock private MesReportAllocationPoolQuantityService poolQuantityService;
    @Mock private MesReportAllocationReleaseStateService releaseStateService;
    @Mock private MesTeamLeaderOrderProcessTargetService targetService;
    @Mock private MesTeamLeaderFifoAllocationService fifoService;
    @Mock private MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService;
    @Mock private MesReportAllocationQuantityFragmentService quantityFragmentService;
    @Mock private MesTeamLeaderOrderProcessCompletionService completionService;
    @Mock private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @Mock private MesProcessPoolActiveOrderProcessSnapshotMapper activeOrderProcessSnapshotMapper;
    @Mock private MesProBatchRecordExecutionSignatureService signatureService;
    @Mock private cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService signatureQueryService;
    @Mock private GxpAuditService gxpAuditService;
    @Mock private cn.iocoder.yudao.module.system.api.user.AdminUserApi adminUserApi;
    @Mock private ApprovalAuthorityApi approvalAuthority;

    private MesReportAllocationCommandService service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        service = new MesReportAllocationCommandService(scopeService, eventMapper, activeOrderMapper, workOrderMapper,
                allocationMapper, stateMapper, auditMapper, reviewMapper, poolQuantityService, releaseStateService,
                targetService, fifoService, routeStartAuthorizationService, quantityFragmentService,
                completionService, reportManagementSummaryService, activeOrderProcessSnapshotMapper);
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(service, "nonconformanceReviewService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "completionReceiptMapper", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper.class));
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "handoffService", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService.class)); }
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "returnCorrectionResolver", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesSignedReturnCorrectionResolver.class)); }
        // Snapshot reads use the same actual order facts supplied by each command fixture.
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectById(org.mockito.ArgumentMatchers.anyLong())).thenAnswer(i -> {
            Long id=i.getArgument(0);
            return activeOrderMapper.selectActiveListByLeaderForUpdate(3001L).stream().filter(o->o.getId().equals(id)).findFirst()
                .orElseGet(()->activeOrderMapper.selectActiveListByLeader(3001L).stream().filter(o->o.getId().equals(id)).findFirst().orElse(null));
        });
        ReflectionTestUtils.setField(service, "signatureService", signatureService);
        ReflectionTestUtils.setField(service, "signatureQueryService", signatureQueryService);
        ReflectionTestUtils.setField(service, "revisionMapper", revisionMapper);
        ReflectionTestUtils.setField(service, "gxpAuditService", gxpAuditService);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectById(9001L))
                .thenReturn(workOrder(9001L, "SOURCE"));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(activeOrder(8101L, 9001L));
        org.mockito.Mockito.lenient().when(targetService.requireTarget(any(MesProcessPoolActiveOrderDO.class),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(call -> new MesTeamLeaderOrderProcessTarget(call.getArgument(1), call.getArgument(2),
                        new BigDecimal("300"), BigDecimal.ONE, new BigDecimal("300")));
        org.mockito.Mockito.lenient().when(targetService.requireUniqueTargetForProcess(
                any(MesProcessPoolActiveOrderDO.class), org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(call -> new MesTeamLeaderOrderProcessTarget(
                        5001L,
                        call.getArgument(1), new BigDecimal("300"), BigDecimal.ONE, new BigDecimal("300")));
        org.mockito.Mockito.lenient().when(signatureService.recordFieldChangeSignature(any()))
                .thenReturn(new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureResult()
                        .setSignatureId(9902L).setActorId(3001L).setPasswordVerified(true).setSignedAt(LocalDateTime.now()));
        MesProductionDisplayedContextFixture.attach(service);
        ReflectionTestUtils.setField(service, "workflowSignatureLockService",
                new MesWorkflowSignatureLockService(gxpAuditService, adminUserApi, approvalAuthority));
        // Use the same revision source for displayed context and correction assertions.
        ReflectionTestUtils.setField(service, "revisionMapper", revisionMapper);
        org.mockito.Mockito.lenient().when(signatureService.recordTeamLeaderReviewSignature(any(), any(), any(),
                org.mockito.ArgumentMatchers.eq("PROCESS_POOL_EVENT"), org.mockito.ArgumentMatchers.eq(1001L),
                org.mockito.ArgumentMatchers.eq("生产报工组长复核")))
                .thenReturn(9901L);
        org.mockito.Mockito.lenient().when(signatureService.recordTeamLeaderReviewSignature(
                        org.mockito.ArgumentMatchers.anyLong(), any(), any(), any(),
                        org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn(9901L);
        org.mockito.Mockito.lenient().when(routeStartAuthorizationService.listAuthorizedRouteProcesses(3001L)).thenReturn(List.of(
                MesProRouteProcessDO.builder().id(5001L).processId(6001L).build()));
        org.mockito.Mockito.lenient()
                .when(activeOrderProcessSnapshotMapper.selectListByActiveOrderAndProcessForUpdate(
                        org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(List.of(
                        frozenSnapshot(5001L)));
        org.mockito.Mockito.lenient()
                .when(activeOrderProcessSnapshotMapper.selectByActiveOrderAndProcess(
                        org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
                        org.mockito.ArgumentMatchers.anyLong()))
                .thenAnswer(invocation -> frozenSnapshot(invocation.getArgument(1)));
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO frozenSnapshot(Long routeProcessId) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .routeProcessId(routeProcessId)
                .processId(6001L)
                .erpFixedQuantitySnapshot(new BigDecimal("300"))
                .productionQuantityFactorSnapshot(BigDecimal.ONE)
                .plannedQuantitySnapshot(new BigDecimal("300"))
                .overagePercentSnapshot(new BigDecimal("1000"))
                .productionConfigSnapshotJson("{\"outputMaterialIds\":[]}")
                .build();
    }

    @Test
    void saveLocksSignerAndAuthorityBeforeEventAndReviewEvenWithAuditDisabled() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        when(eventMapper.selectByIdForUpdate(1001L)).thenThrow(new ServiceException(1, "stop after event lock"));
        assertThrows(ServiceException.class, () -> service.save(saveCommand(0, List.of())));
        var order = org.mockito.Mockito.inOrder(gxpAuditService, adminUserApi, approvalAuthority, eventMapper);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(adminUserApi).lockSignatureIdentity(3001L);
        order.verify(approvalAuthority).lockTenantApprovalAuthority(1L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.verifyNoInteractions(reviewMapper, signatureService);
    }

    @Test
    void rejectionLocksSignerAndAuthorityBeforeEventAndReviewEvenWithAuditDisabled() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        when(eventMapper.selectByIdForUpdate(1001L)).thenThrow(new ServiceException(1, "stop after event lock"));
        assertThrows(ServiceException.class, () -> service.rejectProductionSubmission(
                1001L, 3001L, "Incorrect quantity", "pin", null));
        var order = org.mockito.Mockito.inOrder(gxpAuditService, adminUserApi, approvalAuthority, eventMapper);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(adminUserApi).lockSignatureIdentity(3001L);
        order.verify(approvalAuthority).lockTenantApprovalAuthority(1L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.verifyNoInteractions(reviewMapper, signatureService);
    }

    @Test
    void wrongEmployeeReturnLocksAuthorityBeforeBusinessRows() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        when(eventMapper.selectByIdForUpdate(1001L)).thenThrow(new ServiceException(1, "stop after event lock"));
        assertThrows(ServiceException.class, () -> service.closeWrongEmployeeReturn(
                1001L, 3001L, null, "pin"));
        var order = org.mockito.Mockito.inOrder(gxpAuditService, adminUserApi, approvalAuthority, eventMapper);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(adminUserApi).lockSignatureIdentity(3001L);
        order.verify(approvalAuthority).lockTenantApprovalAuthority(1L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.verifyNoInteractions(reviewMapper, signatureService);
    }

    @Test
    void authorityLockFailureStopsBeforeBusinessLocksOrSignature() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        org.mockito.Mockito.doThrow(new IllegalStateException("authority unavailable"))
                .when(approvalAuthority).lockTenantApprovalAuthority(1L);
        assertThrows(IllegalStateException.class, () -> service.save(saveCommand(0, List.of())));
        verify(eventMapper, never()).selectByIdForUpdate(any());
        verify(stateMapper, never()).selectByEventIdForUpdate(any());
        verify(allocationMapper, never()).selectListByEventIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(activeOrderMapper, reviewMapper, signatureService);
    }

    @Test
    void identityLockFailureStopsBeforeBusinessLocksOrSignature() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        org.mockito.Mockito.doThrow(new IllegalStateException("identity unavailable"))
                .when(adminUserApi).lockSignatureIdentity(3001L);
        assertThrows(IllegalStateException.class, () -> service.save(saveCommand(0, List.of())));
        verify(eventMapper, never()).selectByIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(activeOrderMapper, reviewMapper, signatureService);
    }

    @Test
    void crossTeamOrderAccessDoesNotPermitReviewOfAnotherLeadersEmployee() {
        org.mockito.Mockito.lenient().when(eventMapper.selectById(1001L)).thenReturn(event());
        var event=event();when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        org.mockito.Mockito.doThrow(new IllegalStateException("员工不属于当前组长"))
            .when(scopeService).assertCanAccessEmployee(3001L,"PRODUCTION",4001L);
        assertThrows(IllegalStateException.class,()->service.save(saveCommand(0,List.of())));
        verify(allocationMapper, never()).selectListByEventIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(signatureService, reviewMapper);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"APPROVE", "REJECT", "CLOSE"})
    void productionCommandsLockAllOrdersBeforeEventAndNeverHoldAWorkOrderWhileWaiting(String action) {
        var event = event();
        when(eventMapper.selectById(1001L)).thenReturn(event);
        when(allocationMapper.selectListByEventId(1001L)).thenReturn(List.of(
                allocation(2L, 8103L, 9003L, 5001L, "100"), allocation(1L, 8101L, 9001L, 5001L, "100")));
        when(activeOrderMapper.selectByIdForUpdate(8103L)).thenReturn(activeOrder(8103L, 9003L));
        var stopped = new IllegalStateException("stop at event lock");
        when(eventMapper.selectByIdForUpdate(1001L)).thenThrow(stopped);

        assertEquals(stopped, assertThrows(IllegalStateException.class, () -> invokeProductionCommand(action, null)));

        var order = org.mockito.Mockito.inOrder(gxpAuditService, adminUserApi, approvalAuthority,
                activeOrderMapper, eventMapper);
        order.verify(gxpAuditService).acquireLedgerLock();
        order.verify(adminUserApi).lockSignatureIdentity(3001L);
        order.verify(approvalAuthority).lockTenantApprovalAuthority(1L);
        order.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        order.verify(activeOrderMapper).selectByIdForUpdate(8103L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.verifyNoInteractions(ReflectionTestUtils.getField(service, "nonconformanceReviewService"),
                reviewMapper, signatureService, quantityFragmentService, completionService);
        var transactions = (org.springframework.transaction.PlatformTransactionManager)
                ReflectionTestUtils.getField(service, "transactionManager");
        var definition = ArgumentCaptor.forClass(org.springframework.transaction.TransactionDefinition.class);
        verify(transactions).getTransaction(definition.capture());
        assertEquals(org.springframework.transaction.TransactionDefinition.PROPAGATION_NOT_SUPPORTED,
                definition.getValue().getPropagationBehavior());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "APPROVE,EVENT", "APPROVE,PAYLOAD", "APPROVE,ALLOCATION", "APPROVE,VERSION",
            "REJECT,EVENT", "REJECT,PAYLOAD", "REJECT,ALLOCATION", "REJECT,VERSION",
            "CLOSE,EVENT", "CLOSE,PAYLOAD", "CLOSE,ALLOCATION", "CLOSE,VERSION"})
    void productionCommandsRejectChangedDiscoveryBeforeWritesWithoutAddingOrderLocks(String action, String changed) {
        var discovered = event();
        var locked = event();
        if ("EVENT".equals(changed)) locked.setWorkOrderId(9003L);
        if ("PAYLOAD".equals(changed)) locked.setRawPayload(locked.getRawPayload().replace("8101", "8103"));
        when(eventMapper.selectById(1001L)).thenReturn(discovered);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(locked);
        org.mockito.Mockito.lenient().when(stateMapper.selectByEventId(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().eventId(1001L).currentVersion(1).build());
        org.mockito.Mockito.lenient().when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().eventId(1001L)
                        .currentVersion("VERSION".equals(changed) ? 2 : 1).build());
        var original = List.of(allocation(1L, 8101L, 9001L, 5001L, "100"));
        when(allocationMapper.selectListByEventId(1001L)).thenReturn(original);
        org.mockito.Mockito.lenient().when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(
                "ALLOCATION".equals(changed) ? List.of(allocation(2L, 8103L, 9003L, 5001L, "100")) : original);

        var error = assertThrows(ServiceException.class, () -> invokeProductionCommand(action, null));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED.getCode(), error.getCode());
        verify(activeOrderMapper, never()).selectByIdForUpdate(8103L);
        verify(stateMapper, never()).insert(any(MesProcessPoolReportAllocationStateDO.class));
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        verify(allocationMapper, never()).supersedeCurrentRows(any(), any());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService,
                ReflectionTestUtils.getField(service, "nonconformanceReviewService"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rejectionAndWithdrawalLockPositiveTargetsOnceBeforeEventAndAllWorkOrders(boolean approved) {
        var event = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(
                allocation(2L, 8103L, 9003L, 5001L, "100"), allocation(1L, 8101L, 9001L, 5001L, "100"),
                allocation(3L, 8104L, 9004L, 5001L, "0")));
        when(activeOrderMapper.selectByIdForUpdate(8103L)).thenReturn(activeOrder(8103L, 9003L));
        if (approved) when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolSubmissionReviewDO.builder().id(7301L).reviewRound(0).reviewStatus("APPROVED").build());
        var expected = MesProductionDisplayedContextFixture.displayed(service, 1001L);
        org.mockito.Mockito.clearInvocations(eventMapper, stateMapper, allocationMapper, reviewMapper, activeOrderMapper);
        var freeze = (cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService)
                ReflectionTestUtils.getField(service, "nonconformanceReviewService");
        var stopped = new IllegalStateException("stop at freeze check");
        org.mockito.Mockito.doThrow(stopped).when(freeze).ensureWorkOrderNotFrozen(9001L, "生产报工退回");

        assertEquals(stopped, assertThrows(IllegalStateException.class, () -> service.rejectProductionSubmission(
                1001L, 3001L, "Incorrect quantity", "pin", expected)));

        var order = org.mockito.Mockito.inOrder(activeOrderMapper, eventMapper, freeze);
        order.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        order.verify(activeOrderMapper).selectByIdForUpdate(8103L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        order.verify(freeze).ensureWorkOrderNotFrozen(9001L, "生产报工退回");
        verify(activeOrderMapper).selectByIdForUpdate(8101L);
        verify(activeOrderMapper).selectByIdForUpdate(8103L);
        verify(activeOrderMapper, never()).selectByIdForUpdate(8104L);
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"APPROVE", "REJECT", "CLOSE"})
    void orderLockFailureStopsBeforeEventWorkOrderOrSignature(String action) {
        when(eventMapper.selectById(1001L)).thenReturn(event());
        var unavailable = new IllegalStateException("order lock unavailable");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenThrow(unavailable);
        assertEquals(unavailable, assertThrows(IllegalStateException.class, () -> invokeProductionCommand(action, null)));
        verify(eventMapper, never()).selectByIdForUpdate(any());
        verify(stateMapper, never()).selectByEventIdForUpdate(any());
        verify(allocationMapper, never()).selectListByEventIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService,
                reviewMapper, ReflectionTestUtils.getField(service, "nonconformanceReviewService"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void rejectionLocksTopLevelSourceBeforeEventEvenWhenCurrentAllocationsDoNotContainIt(boolean otherTarget) {
        var event = event();
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(event.getRawPayload());
        payload.remove("activeOrderProcess");
        event.setRawPayload(JsonUtils.toJsonString(payload));
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(otherTarget
                ? List.of(allocation(2L, 8103L, 9003L, 5001L, "100")) : List.of());
        if (otherTarget) when(activeOrderMapper.selectByIdForUpdate(8103L)).thenReturn(activeOrder(8103L, 9003L));
        var expected = MesProductionDisplayedContextFixture.displayed(service, 1001L);
        org.mockito.Mockito.clearInvocations(eventMapper, activeOrderMapper);
        var freeze = (cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService)
                ReflectionTestUtils.getField(service, "nonconformanceReviewService");
        var stopped = new IllegalStateException("stop after top-level source lock");
        org.mockito.Mockito.doThrow(stopped).when(freeze).ensureWorkOrderNotFrozen(9001L, "生产报工退回");

        assertEquals(stopped, assertThrows(IllegalStateException.class, () -> service.rejectProductionSubmission(
                1001L, 3001L, "Incorrect quantity", "pin", expected)));

        var order = org.mockito.Mockito.inOrder(activeOrderMapper, eventMapper, freeze);
        order.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        if (otherTarget) order.verify(activeOrderMapper).selectByIdForUpdate(8103L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        order.verify(freeze).ensureWorkOrderNotFrozen(9001L, "生产报工退回");
        verify(activeOrderMapper).selectByIdForUpdate(8101L);
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService);
    }

    @Test
    void manualSaveLocksTopLevelSourceWithoutAddingItToEditableAllocationTargets() {
        var event = event();
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(event.getRawPayload());
        payload.remove("activeOrderProcess");
        event.setRawPayload(JsonUtils.toJsonString(payload));
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(
                activeOrder(8101L, 9001L).setActiveStatus("CLOSED").setLeaderUserId(999L));
        when(activeOrderMapper.selectByIdForUpdate(8103L)).thenReturn(activeOrder(8103L, 9003L));
        var command = saveCommand(0, List.of(MesReportAllocationSaveLine.builder().activeOrderId(8103L)
                .allocatedQuantity(BigDecimal.ONE.negate()).build()));
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        org.mockito.Mockito.clearInvocations(eventMapper, activeOrderMapper);

        var error = assertThrows(ServiceException.class, () -> service.save(command));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED.getCode(), error.getCode());
        var order = org.mockito.Mockito.inOrder(activeOrderMapper, eventMapper);
        order.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        order.verify(activeOrderMapper).selectByIdForUpdate(8103L);
        order.verify(eventMapper).selectByIdForUpdate(1001L);
        verify(activeOrderMapper).selectByIdForUpdate(8101L);
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"APPROVE", "MANUAL", "REJECT", "CLOSE"})
    void productionCommandsRejectContradictorySourceIdsBeforeAcquiringLocks(String action) {
        var event = event();
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree(event.getRawPayload());
        ((com.fasterxml.jackson.databind.node.ObjectNode) payload.path("activeOrderProcess")).put("activeOrderId", 8103L);
        event.setRawPayload(JsonUtils.toJsonString(payload));
        when(eventMapper.selectById(1001L)).thenReturn(event);

        var error = assertThrows(ServiceException.class, () -> invokeProductionCommand(action, null));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED.getCode(), error.getCode());
        verify(eventMapper, never()).selectByIdForUpdate(any());
        org.mockito.Mockito.verifyNoInteractions(gxpAuditService, adminUserApi, approvalAuthority, activeOrderMapper,
                reviewMapper, signatureService, quantityFragmentService, completionService);
    }

    @Test
    void discoverySuspendsOuterTransactionBeforeReadingAndRestoresItBeforeOrderLocks() {
        var transactions = new DiscoveryTestTransactionManager();
        ReflectionTestUtils.setField(service, "transactionManager", transactions);
        when(eventMapper.selectById(1001L)).thenAnswer(call -> {
            org.junit.jupiter.api.Assertions.assertFalse(
                    org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return event();
        });
        when(allocationMapper.selectListByEventId(1001L)).thenAnswer(call -> {
            org.junit.jupiter.api.Assertions.assertFalse(
                    org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return List.of();
        });
        when(stateMapper.selectByEventId(1001L)).thenAnswer(call -> {
            org.junit.jupiter.api.Assertions.assertFalse(
                    org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        });
        var stopped = new IllegalStateException("stop at restored transaction order lock");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenAnswer(call -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            throw stopped;
        });
        new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> {
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            assertEquals(stopped, assertThrows(IllegalStateException.class, () -> invokeProductionCommand("REJECT", null)));
            assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        });
        assertEquals(1, transactions.suspensions);
        assertEquals(1, transactions.resumptions);
        verify(eventMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    void simulatedOrderLockWaitAcquiresNeitherEventNorSharedWorkOrder() throws Exception {
        when(eventMapper.selectById(1001L)).thenReturn(event());
        var waiting = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var stopped = new IllegalStateException("stop at event after order wait");
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenAnswer(call -> {
            waiting.countDown();
            if (!release.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("test order wait timed out");
            }
            return activeOrder(8101L, 9001L);
        });
        when(eventMapper.selectByIdForUpdate(1001L)).thenThrow(stopped);
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var result = executor.submit(() -> {
                TenantContextHolder.setTenantId(1L);
                try {
                    return assertThrows(IllegalStateException.class, () -> invokeProductionCommand("REJECT", null));
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(waiting.await(5, java.util.concurrent.TimeUnit.SECONDS));
            verify(eventMapper, never()).selectByIdForUpdate(any());
            org.mockito.Mockito.verifyNoInteractions(reviewMapper, signatureService,
                    ReflectionTestUtils.getField(service, "nonconformanceReviewService"));
            release.countDown();
            assertEquals(stopped, result.get(5, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static final class DiscoveryTestTransactionManager
            extends org.springframework.transaction.support.AbstractPlatformTransactionManager {
        private boolean active;
        private int suspensions;
        private int resumptions;
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected boolean isExistingTransaction(Object transaction) { return active; }
        @Override protected void doBegin(Object transaction, org.springframework.transaction.TransactionDefinition definition) {
            active = true;
        }
        @Override protected Object doSuspend(Object transaction) {
            active = false;
            suspensions++;
            return Boolean.TRUE;
        }
        @Override protected void doResume(Object transaction, Object resources) {
            active = true;
            resumptions++;
        }
        @Override protected void doCommit(org.springframework.transaction.support.DefaultTransactionStatus status) { }
        @Override protected void doRollback(org.springframework.transaction.support.DefaultTransactionStatus status) { }
        @Override protected void doCleanupAfterCompletion(Object transaction) { active = false; }
    }

    private void invokeProductionCommand(String action, MesSubmissionReviewExpectedContext expected) {
        if ("APPROVE".equals(action) || "MANUAL".equals(action)) {
            var command = saveCommand(1, List.of());
            command.setDirectOrderApproval("APPROVE".equals(action))
                    .setAllocationMode("APPROVE".equals(action) ? MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED
                            : MesProcessPoolReportAllocationDO.MODE_MANUAL).setExpectedReview(expected);
            service.save(command);
        } else if ("REJECT".equals(action)) {
            service.rejectProductionSubmission(1001L, 3001L, "Incorrect quantity", "pin", expected);
        } else {
            service.closeWrongEmployeeReturn(1001L, 3001L, expected, "pin");
        }
    }

    @Test
    void productionLeaderScopeMustFollowAuthorizedProcessInsteadOfReportingEmployee() {
        MesProProcessPoolEventDO event = event();
        when(eventMapper.selectById(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("411111"));
        when(allocationMapper.selectListByEventId(1001L)).thenReturn(List.of());
        when(releaseStateService.findReleasedActiveOrderIds(List.of())).thenReturn(Set.of());

        MesReportAllocationSnapshot snapshot = service.getCurrent(1001L, 3001L, "PRODUCTION");

        assertAmount("411111", snapshot.getPoolQuantity());
        verify(scopeService, never()).assertCanAccessEmployee(any(), any(), any());
    }

    @Test
    void fifoPreviewMustKeepUnallocatedQuantityInsteadOfFailing() {
        MesProProcessPoolEventDO event = event();
        when(eventMapper.selectById(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(allocationMapper.selectListByEventId(1001L)).thenReturn(List.of());
        when(activeOrderMapper.selectActiveListByLeader(3001L)).thenReturn(List.of(activeOrder(8101L, 9001L)));
        when(releaseStateService.findReleasedActiveOrderIds(anyCollection())).thenReturn(Set.of());
        when(fifoService.previewFifoAllocation(org.mockito.ArgumentMatchers.any())).thenReturn(
                MesTeamLeaderReportAllocationPreview.builder().poolQuantity(new BigDecimal("300"))
                        .totalAllocatedQuantity(new BigDecimal("230"))
                        .unallocatedQuantity(new BigDecimal("70"))
                        .lines(List.of(MesTeamLeaderReportAllocationPreviewLine.builder()
                                .activeOrderId(8101L).workOrderId(9001L).workOrderCode("A")
                                .routeProcessId(5001L).processId(6001L)
                                .allocatedQuantity(new BigDecimal("230")).build())).build());

        MesReportAllocationSnapshot snapshot = service.previewFifo(1001L, 3001L, "PRODUCTION");

        assertAmount("230", snapshot.getTotalAllocatedQuantity());
        assertAmount("70", snapshot.getUnallocatedQuantity());
    }

    @Test
    void frontlineInitialAllocationMustValidateTheExactSubmittedFrozenProcess() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        service.createInitialAllocation(1001L, 8101L, new BigDecimal("300"));

        verify(targetService).requireTarget(activeOrder, 5001L, 6001L);
        verify(targetService, never()).requireUniqueTargetForProcess(activeOrder, 6001L);
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> allocationCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(allocationMapper).insertBatch(allocationCaptor.capture());
        MesProcessPoolReportAllocationDO allocation = allocationCaptor.getValue().iterator().next();
        assertEquals(5001L, allocation.getRouteProcessId());
        assertEquals(6001L, allocation.getProcessId());
        assertAmount("300", allocation.getAllocatedQuantity());
        verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
        verify(reportManagementSummaryService).refreshProductionEvent(event);
        verify(gxpAuditService).acquireLedgerLock();
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        assertEquals("mes.production.allocation.initial", auditCaptor.getValue().getOperationId());
        assertEquals("MES_PROCESS_POOL_EVENT:1001", auditCaptor.getValue().getSubjectId());
        assertTrue(auditCaptor.getValue().getAfterState().getCanonicalJson().contains("\"allocationVersion\":1"));
        assertEquals("ALLOC_INITIAL:1001:1", auditCaptor.getValue().getIdempotencyKey());
    }

    @Test
    void frontlineInitialAllocationMustStillRejectMismatchedActiveOrder() {
        MesProProcessPoolEventDO event = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder(8101L, 9002L));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.createInitialAllocation(1001L, 8101L, new BigDecimal("300")));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_ACTIVE_ORDER_REQUIRED.getCode(),
                error.getCode());
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(targetService, never()).requireTarget(any(), any(), any());
    }

    @Test
    void directProductionApprovalRejectsAnyOrderDifferentFromFrontlineSubmission() {
        assertDirectApprovalRejected(allocation(7101L, 8102L, 9002L, 5001L, "300"), "提交时选择的订单");
    }

    @Test
    void directProductionApprovalRejectsDifferentRouteProcessOnSubmittedOrder() {
        assertDirectApprovalRejected(allocation(7101L, 8101L, 9001L, 5101L, "300"), "工序与原始报工不一致");
    }

    private void assertDirectApprovalRejected(MesProcessPoolReportAllocationDO mismatchedRow, String reason) {
        MesProProcessPoolEventDO event = event().setRouteId(7001L);
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(mismatchedRow));

        MesReportAllocationSaveCommand command = saveCommand(1, List.of());
        command.setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
        command.setDirectOrderApproval(true);
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> service.save(command));

        assertTrue(failure.getMessage().contains(reason));
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void directProductionApprovalKeepsSubmittedOrderAndFullReportedQuantity(boolean stringId) {
        MesProProcessPoolEventDO event = event();
        if (stringId) event.setRawPayload(event.getRawPayload().replace("8101", "\"8101\""));
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO submittedOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L))
                .thenReturn(List.of(submittedOrder));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(submittedOrder);
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(targetService.requireUniqueTargetForProcess(submittedOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class)))
                .thenAnswer(invocation -> assignReviewId(invocation, 7301L));
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSaveCommand command = saveCommand(0, List.of());
        command.setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
        command.setDirectOrderApproval(true);
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        MesReportAllocationSnapshot snapshot = service.save(command);

        assertEquals(List.of(8101L), snapshot.getLines().stream()
                .map(MesReportAllocationSnapshotLine::getActiveOrderId).toList());
        assertAmount("300", snapshot.getTotalAllocatedQuantity());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> allocationCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(allocationMapper).insertBatch(allocationCaptor.capture());
        MesProcessPoolReportAllocationDO saved = allocationCaptor.getValue().iterator().next();
        assertEquals(8101L, saved.getActiveOrderId());
        assertEquals(9001L, saved.getWorkOrderId());
        assertEquals(5001L, saved.getRouteProcessId());
        assertAmount("300", saved.getAllocatedQuantity());
        assertEquals(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED, saved.getAllocationMode());
    }

    @Test
    void directProductionApprovalRetainsMatchingExistingAllocation() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO submittedOrder = activeOrder(8101L, 9001L);
        MesProcessPoolReportAllocationDO existing = allocation(7101L, 8101L, 9001L, 5001L, "300");
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(existing));
        when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(submittedOrder));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(submittedOrder);
        when(releaseStateService.findReleaseApplicationLockedActiveOrderIdsForUpdate(anyCollection()))
                .thenReturn(Set.of());
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));
        when(targetService.requireUniqueTargetForProcess(submittedOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(signedApprovedReview());
        when(reviewMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(signedApprovedReview()));
        when(revisionMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());

        MesReportAllocationSaveCommand command = saveCommand(1, List.of());
        command.setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
        command.setDirectOrderApproval(true);
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));

        MesReportAllocationSnapshot snapshot = service.save(command);

        assertEquals(List.of(8101L), snapshot.getLines().stream()
                .map(MesReportAllocationSnapshotLine::getActiveOrderId).toList());
        assertAmount("300", snapshot.getTotalAllocatedQuantity());
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }
    @Test
    void directApprovalUsesSignedCorrectionReasonWhenCorrectedQuantityNeedsReallocation() {
        MesProProcessPoolEventDO event = event().setReportOutputQuantity(new BigDecimal("2"));
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO submittedOrder = activeOrder(8101L, 9001L);
        MesProcessPoolReportAllocationDO previous = allocation(7101L, 8101L, 9001L, 5001L, "1")
                .setReviewId(null);
        MesProProcessPoolEventRevisionDO revision = MesProProcessPoolEventRevisionDO.builder()
                .id(802L).eventId(1001L).revisionStatus(MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE)
                .changeReason("更正报工数量并按更正后的数量重新分配")
                .revisionSignatureId(9802L).revisionSignatureUserId(4001L).build();
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("2"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(previous));
        when(revisionMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(revision));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L))
                .thenReturn(List.of(submittedOrder));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(submittedOrder);
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(submittedOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class)))
                .thenAnswer(invocation -> assignReviewId(invocation, 7301L));
        when(allocationMapper.supersedeCurrentRows(List.of(7101L), 2)).thenReturn(1);
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);

        MesReportAllocationSaveCommand command = MesReportAllocationSaveCommand.builder()
                .eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION").expectedVersion(1)
                .idempotencyKey("corrected-report-approval").allocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED)
                .directOrderApproval(true).signaturePassword("leader-password").allocations(List.of())
                .expectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L)).build();

        MesReportAllocationSnapshot snapshot = service.save(command);

        assertAmount("2", snapshot.getTotalAllocatedQuantity());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationAdjustmentAuditDO>> auditCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(auditMapper).insertBatch(auditCaptor.capture());
        assertEquals("更正报工数量并按更正后的数量重新分配",
                auditCaptor.getValue().iterator().next().getAdjustmentReason());
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals("更正报工数量并按更正后的数量重新分配", reviewCaptor.getValue().getReviewRemark());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"valid", "actor", "credential", "signatureId", "signedAt", "missing", "failure"})
    void shouldReplaceUnreleasedAWithCAndCreateNewVersion(String signatureResult) {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO oldA = allocation(7101L, 8101L, 9001L, 5001L, "100");
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(oldA));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(
                activeOrder(8101L, 9001L), activeOrder(8103L, 9003L)));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(
                activeOrder(8101L, 9001L), activeOrder(8103L, 9003L))) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9003L))).thenReturn(List.of(workOrder(9003L, "C")));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8103L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder(8103L, 9003L), 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        var originalApproval = signedApprovedReview();
        String originalApprovalJson = JsonUtils.toJsonString(originalApproval);
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(originalApproval);
        org.mockito.Mockito.lenient().when(allocationMapper.supersedeCurrentRows(List.of(7101L), 2)).thenReturn(1);
        org.mockito.Mockito.lenient().when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        org.mockito.Mockito.lenient().when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        org.mockito.Mockito.lenient().when(stateMapper.updateById(state)).thenReturn(1);
        org.mockito.Mockito.lenient().when(releaseStateService.findReleasedActiveOrderIds(List.of(8103L))).thenReturn(Set.of());
        org.mockito.Mockito.lenient().when(workOrderMapper.selectListByIds(List.of(9003L))).thenReturn(List.of(workOrder(9003L, "C")));

        var signedAt = LocalDateTime.of(2026, 1, 2, 10, 0);
        var signed = new cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureResult()
                .setSignatureId(9955L).setActorId(3001L).setPasswordVerified(true).setSignedAt(signedAt);
        if ("actor".equals(signatureResult)) signed.setActorId(3999L);
        if ("credential".equals(signatureResult)) signed.setPasswordVerified(false);
        if ("signatureId".equals(signatureResult)) signed.setSignatureId(null);
        if ("signedAt".equals(signatureResult)) signed.setSignedAt(null);
        if ("failure".equals(signatureResult)) {
            when(signatureService.recordFieldChangeSignature(any())).thenThrow(new ServiceException(403, "签名失败"));
        } else {
            when(signatureService.recordFieldChangeSignature(any())).thenReturn("missing".equals(signatureResult) ? null : signed);
        }
        if (!"valid".equals(signatureResult)) {
            var failure = assertThrows(RuntimeException.class, () -> MesProductionDisplayedContextFixture.save(service, saveCommand(1,
                    List.of(MesReportAllocationSaveLine.builder().activeOrderId(8103L)
                            .allocatedQuantity(new BigDecimal("300")).build()))));
            assertEquals("failure".equals(signatureResult) ? "签名失败" : "重新分配签名身份或凭据校验未通过", failure.getMessage());
            verify(signatureService).recordFieldChangeSignature(any());
            verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
            verify(allocationMapper, never()).insertBatch(anyCollection());
            verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
            verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
            verify(auditMapper, never()).insertBatch(anyCollection());
            verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
            verify(gxpAuditService, never()).append(any());
            assertEquals(1, state.getCurrentVersion());
            assertEquals("CURRENT", oldA.getLifecycleStatus());
            return;
        }

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, saveCommand(1,
                List.of(MesReportAllocationSaveLine.builder().activeOrderId(8103L)
                        .allocatedQuantity(new BigDecimal("300")).build())));

        var signatureCommand = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureCommand.class);
        verify(signatureService).recordFieldChangeSignature(signatureCommand.capture());
        assertEquals("PRODUCTION_ALLOCATION_CORRECTION", signatureCommand.getValue().getReasonCategory());
        assertEquals(0L, signatureCommand.getValue().getExecutionId());
        assertEquals(saveCommand(1, List.of()).getSignaturePassword(), signatureCommand.getValue().getPassword());
        assertNotNull(signatureCommand.getValue().getSignatureChallengeHash());
        assertTrue(signatureCommand.getValue().getSignatureChallengeHash().matches("[0-9a-f]{64}"));
        assertTrue(signatureCommand.getValue().getReasonText().length() > 0);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        assertEquals(2, snapshot.getVersion());
        assertEquals(List.of(8103L), snapshot.getLines().stream()
                .map(MesReportAllocationSnapshotLine::getActiveOrderId).toList());
        verify(stateMapper).updateById(state);
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> fragmentAllocations =
                ArgumentCaptor.forClass(Collection.class);
        verify(quantityFragmentService).rebuildForVersion(org.mockito.ArgumentMatchers.eq(event),
                org.mockito.ArgumentMatchers.eq(2), fragmentAllocations.capture());
        assertEquals(signedAt, fragmentAllocations.getValue().iterator().next().getConfirmedAt());
        assertEquals(List.of(8103L), fragmentAllocations.getValue().stream()
                .map(MesProcessPoolReportAllocationDO::getActiveOrderId).toList());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> affectedAllocations =
                ArgumentCaptor.forClass(Collection.class);
        verify(completionService).reconcileAffectedAllocations(org.mockito.ArgumentMatchers.eq(event),
                affectedAllocations.capture());
        assertEquals(Set.of(8101L, 8103L), affectedAllocations.getValue().stream()
                .map(MesProcessPoolReportAllocationDO::getActiveOrderId).collect(java.util.stream.Collectors.toSet()));
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand audit = auditCaptor.getValue();
        assertEquals("9955", audit.getSignatureRecordId());
        assertEquals(originalApprovalJson, JsonUtils.toJsonString(originalApproval));
        var writes = org.mockito.Mockito.inOrder(signatureService, allocationMapper, stateMapper);
        writes.verify(signatureService).recordFieldChangeSignature(any());
        writes.verify(allocationMapper).supersedeCurrentRows(List.of(7101L), 2);
        writes.verify(allocationMapper).insertBatch(anyCollection());
        writes.verify(stateMapper).updateById(state);
        assertEquals("1", audit.getBeforeState().getObjectVersion());
        assertTrue(audit.getBeforeState().getCanonicalJson().contains("\"id\":7101"));
        assertTrue(audit.getBeforeState().getCanonicalJson().contains("\"activeOrderId\":8101"));
        assertTrue(audit.getBeforeState().getCanonicalJson().contains("\"allocatedQuantity\":100"));
        assertEquals("2", audit.getAfterState().getObjectVersion());
        assertTrue(audit.getAfterState().getCanonicalJson().contains("\"activeOrderId\":8103"));
    }

    @Test
    void shouldPersistProductionLeaderTypeWhenAllocationCreatesReview() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class)))
                .thenAnswer(invocation -> assignReviewId(invocation, 7301L));
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesProductionDisplayedContextFixture.save(service, saveCommand(0, List.of(MesReportAllocationSaveLine.builder()
                .activeOrderId(8101L).allocatedQuantity(new BigDecimal("300")).build())));

        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        MesProcessPoolSubmissionReviewDO review = reviewCaptor.getValue();
        assertEquals("PRODUCTION", review.getLeaderType());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED, review.getReviewStatus());
        assertEquals(9901L, review.getReviewSignatureId());
        assertEquals(3001L, review.getReviewSignatureUserId());
        assertNotNull(review.getReviewedAt());
        assertNotNull(review.getReviewSignatureSnapshotJson());
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"signatureId\":9901"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actorId\":3001"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"processPoolEventId\":1001"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"reviewStatus\":\"APPROVED\""));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"reviewedAt\""));
        assertInitialReviewContentEvidence(review, event);
    }

    @Test
    void partialAllocationPreservesUnallocatedPoolAndPersistsActualQuantity() {
        MesProProcessPoolEventDO event = event().setReportOutputQuantity(new BigDecimal("500"));
        event.setRawPayload(event.getRawPayload().replace(":300", ":500"));
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("500"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("500"),
                        BigDecimal.ONE, new BigDecimal("500")));
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class)))
                .thenAnswer(invocation -> assignReviewId(invocation, 7301L));
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, saveCommand(0, List.of(MesReportAllocationSaveLine.builder()
                .activeOrderId(8101L).allocatedQuantity(new BigDecimal("499")).build())));

        assertAmount("499", snapshot.getTotalAllocatedQuantity());
        assertAmount("1", snapshot.getUnallocatedQuantity());
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        MesProcessPoolSubmissionReviewDO review = reviewCaptor.getValue();
        assertEquals("PRODUCTION", review.getLeaderType());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED, review.getReviewStatus());
        assertEquals(9901L, review.getReviewSignatureId());
        assertEquals(3001L, review.getReviewSignatureUserId());
        assertNotNull(review.getReviewedAt());
        assertNotNull(review.getReviewSignatureSnapshotJson());
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"signatureId\":9901"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"actorId\":3001"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"processPoolEventId\":1001"));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"reviewStatus\":\"APPROVED\""));
        assertTrue(review.getReviewSignatureSnapshotJson().contains("\"reviewedAt\""));
        assertInitialReviewContentEvidence(review, event);
    }

    @Test
    void shouldRejectAllocationReviewWithoutSignaturePasswordBeforeApprovedReviewIsCreated() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        MesReportAllocationSaveCommand command = saveCommand(0, List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("300")).build()));
        command.setSignaturePassword(" ");

        ServiceException ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, command));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_SIGNATURE_REQUIRED.getCode(),
                ex.getCode());
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(auditMapper, never()).insertBatch(anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @Test
    void shouldSaveAllocationAboveReferenceCeilingWithAdvisoryOverage() throws Exception {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        MesProcessPoolReportAllocationDO allocatedElsewhere = MesProcessPoolReportAllocationDO.builder()
                .id(7001L).eventId(999L).activeOrderId(8101L).workOrderId(9001L)
                .routeProcessId(5001L).processId(6001L).allocatedQuantity(new BigDecimal("80"))
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .lifecycleStatus(MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT).createdVersion(1).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("80"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of(allocatedElsewhere));
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("100"),
                        BigDecimal.ONE, new BigDecimal("100")));
        when(activeOrderProcessSnapshotMapper.selectListByActiveOrderAndProcessForUpdate(8101L, 6001L))
                .thenReturn(List.of(frozenSnapshot(5001L).setErpFixedQuantitySnapshot(new BigDecimal("100"))
                        .setPlannedQuantitySnapshot(new BigDecimal("100"))));
        when(eventMapper.selectBatchIds(Set.of(999L))).thenReturn(List.of(event().setId(999L).setReportOutputQuantity(new BigDecimal("80"))));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(signedApprovedReview());
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));
        MesReportAllocationSnapshot saved = MesProductionDisplayedContextFixture.save(service,
                saveCommand(0, List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("80")).build())));
        assertAmount("80", saved.getTotalAllocatedQuantity());
        assertAmount("50", saved.getLines().get(0).getOverageQuantity());
        verify(allocationMapper).insertBatch(anyCollection());
    }

    @Test
    void shouldRejectAllocationSaveWhenActiveOrderAlreadyCompleted() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO completedOrder = activeOrder(8101L, 9001L)
                .setBusinessStatus("COMPLETED");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(completedOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(completedOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }

        ServiceException ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, saveCommand(0, List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("100")).build()))));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
        verify(workOrderMapper, never()).selectListByIdsForUpdate(anyCollection());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @Test
    void shouldRejectAllocationSaveWhenReleaseApplicationAlreadyExists() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleaseApplicationLockedActiveOrderIdsForUpdate(anyCollection()))
                .thenReturn(Set.of(8101L));

        ServiceException ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, saveCommand(0, List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("100")).build()))));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
        verify(workOrderMapper, never()).selectListByIdsForUpdate(anyCollection());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @Test
    void shouldCreateInitialAllocationForSelectedOrderWithFullSubmittedQuantity() {
        verifyInitialLink(event(), "80", MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
    }

    private static MesProProcessPoolEventDO lossEvent() {
        return event().setReportOutputQuantity(BigDecimal.ZERO).setRawPayload("""
                {"activeOrderId":8101,"workOrderId":9001,"routeProcessId":5001,"processId":6001,
                 "activeOrderProcess":{"activeOrderId":8101,"activeOrderProcessSnapshotId":11,"routeProcessId":5001,"processId":6001},
                 "outputQuantity":0,"lossQuantity":1,"hasActualLoss":true,
                 "materialDetails":[],"deviceParameterReadings":[],"lossDetails":[],
                 "fieldValues":{"OUTPUT_QUANTITY":0,"SCRAP_QUANTITY":1}}
                """);
    }

    @Test
    void lossOnlyLinkHasNoAllocatableOutputAndRequiresOriginalOrderAndSignedLoss() {
        assertFalse(MesReportAllocationCommandService.isSignedLossOnly(lossEvent(), 8102L));
        assertFalse(MesReportAllocationCommandService.isSignedLossOnly(lossEvent().setSignatureId(null), 8101L));
        assertFalse(MesReportAllocationCommandService.isSignedLossOnly(event().setReportOutputQuantity(BigDecimal.ZERO), 8101L));
        verifyInitialLink(lossEvent(), "0", MesProcessPoolReportAllocationDO.MODE_FRONTLINE_LOSS);
    }

    private void verifyInitialLink(MesProProcessPoolEventDO event, String quantity, String mode) {
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal(quantity));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);

        service.createInitialAllocation(1001L, 8101L, new BigDecimal(quantity));

        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> allocationCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(allocationMapper).insertBatch(allocationCaptor.capture());
        MesProcessPoolReportAllocationDO allocation = allocationCaptor.getValue().iterator().next();
        assertEquals(8101L, allocation.getActiveOrderId());
        assertAmount(quantity, allocation.getAllocatedQuantity());
        assertEquals(mode, allocation.getAllocationMode());
        assertEquals(1, allocation.getCreatedVersion());
        assertEquals(null, allocation.getReviewId());

        ArgumentCaptor<Collection<MesProcessPoolReportAllocationAdjustmentAuditDO>> auditCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(auditMapper).insertBatch(auditCaptor.capture());
        MesProcessPoolReportAllocationAdjustmentAuditDO audit = auditCaptor.getValue().iterator().next();
        assertEquals(MesProcessPoolReportAllocationAdjustmentAuditDO.SOURCE_INITIAL_BASELINE,
                audit.getChangeSource());
        assertAmount(quantity, audit.getAfterQuantity());
        assertEquals(null, state.getLastIdempotencyKey());
        if ("0".equals(quantity)) verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        else verify(quantityFragmentService).rebuildForVersion(event, 1, List.of(allocation));
        verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
        verify(reportManagementSummaryService).refreshProductionEvent(event);
    }

    @Test
    void shouldRejectInitialAllocationWhenActiveOrderAlreadyCompleted() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L)
                .setBusinessStatus("COMPLETED");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("80"));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.createInitialAllocation(1001L, 8101L, new BigDecimal("80")));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(auditMapper, never()).insertBatch(anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
    }

    @Test
    void shouldRejectInitialAllocationWhenReleaseApplicationAlreadyExists() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("80"));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(releaseStateService.findReleaseApplicationLockedActiveOrderIdsForUpdate(anyCollection()))
                .thenReturn(Set.of(8101L));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.createInitialAllocation(1001L, 8101L, new BigDecimal("80")));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(auditMapper, never()).insertBatch(anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void unchangedInitialAllocationWithoutReviewMustCreateFormalReviewAndAttachCurrentRows(boolean lossOnly) {
        String quantity = lossOnly ? "0" : "6000";
        MesProProcessPoolEventDO event = lossOnly ? lossEvent() : event().setReportOutputQuantity(new BigDecimal(quantity));
        if (!lossOnly) event.setRawPayload(event.getRawPayload().replace(":300", ":6000").replace("\"lossQuantity\":0", "\"lossQuantity\":1"));
        MesProcessPoolReportAllocationDO currentWithoutReview =
                allocation(7101L, 8101L, 9001L, 5001L, quantity).setReviewId(null);
        MesProcessPoolReportAllocationDO currentWithReview =
                allocation(7101L, 8101L, 9001L, 5001L, quantity).setReviewId(7301L);
        if (lossOnly) {
            currentWithoutReview.setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_LOSS);
            currentWithReview.setAllocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_LOSS);
        }
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        MesProcessPoolSubmissionReviewDO[] insertedReview = new MesProcessPoolSubmissionReviewDO[1];
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal(quantity));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L))
                .thenReturn(List.of(currentWithoutReview), List.of(currentWithoutReview), List.of(currentWithReview));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));

        when(reviewMapper.selectLatestByEventIdForUpdate(1001L))
                .thenReturn((MesProcessPoolSubmissionReviewDO) null);
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            MesProcessPoolSubmissionReviewDO review = invocation.getArgument(0);
            review.setId(7301L);
            insertedReview[0] = review;
            return 1;
        });
        when(allocationMapper.attachReviewToCurrentRowsByEventId(
                org.mockito.ArgumentMatchers.eq(1001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any())).thenReturn(1);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, MesReportAllocationSaveCommand.builder()
                .eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION").expectedVersion(1)
                .idempotencyKey("confirm-initial-unchanged").directOrderApproval(lossOnly)
                .allocationMode(lossOnly ? MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED : MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .reason("确认初始分配无误").signaturePassword("review-pass")
                .allocations(lossOnly ? List.of() : List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("6000")).build())).build());

        assertEquals(1, snapshot.getVersion());
        assertAmount(quantity, snapshot.getTotalAllocatedQuantity());
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(7301L, insertedReview[0].getId());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED, reviewCaptor.getValue().getReviewStatus());
        assertEquals(9901L, reviewCaptor.getValue().getReviewSignatureId());
        assertEquals(3001L, reviewCaptor.getValue().getReviewSignatureUserId());
        verify(allocationMapper).attachReviewToCurrentRowsByEventId(
                org.mockito.ArgumentMatchers.eq(1001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any());
        if (lossOnly) verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
        else verify(completionService).reconcileAffectedAllocations(event, List.of(currentWithReview));
        verify(reportManagementSummaryService).refreshProductionEvent(event);
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        assertEquals("confirm-initial-unchanged", state.getLastIdempotencyKey());
    }

    @Test
    void unchangedCorrectedAllocationMustReplaceOldApproval() {
        MesProProcessPoolEventDO event = event().setReportOutputQuantity(new BigDecimal("6000"));
        event.setRawPayload(event.getRawPayload().replace(":300", ":6000").replace("\"lossQuantity\":0", "\"lossQuantity\":1"));
        MesProcessPoolReportAllocationDO currentWithoutReview =
                allocation(7101L, 8101L, 9001L, 5001L, "6000").setReviewId(7001L);
        MesProcessPoolReportAllocationDO currentWithReview =
                allocation(7101L, 8101L, 9001L, 5001L, "6000").setReviewId(7301L);
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        MesProcessPoolSubmissionReviewDO[] insertedReview = new MesProcessPoolSubmissionReviewDO[1];
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("6000"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L))
                .thenReturn(List.of(currentWithoutReview), List.of(currentWithoutReview), List.of(currentWithReview));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));

        var oldApproval = MesProcessPoolSubmissionReviewDO.builder().id(7001L).eventId(1001L)
                .leaderUserId(3001L).leaderType("PRODUCTION").reviewStatus("APPROVED").reviewRound(0)
                .reviewSignatureId(9001L).reviewSignatureUserId(3001L).reviewedAt(LocalDateTime.now())
                .reviewSignatureSnapshotJson("{}").build();
        var revision = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder()
                .id(802L).eventId(1001L).revisionSignatureId(9802L).afterPayload("{\"supersededReviewId\":7001}").build();
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(oldApproval);
        when(reviewMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(oldApproval));
        when(revisionMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(revision));
        var resolver = (cn.iocoder.yudao.module.mes.service.pro.handoff.MesSignedReturnCorrectionResolver)
                ReflectionTestUtils.getField(service, "returnCorrectionResolver");
        when(resolver.find(event, oldApproval)).thenReturn(revision);
        when(signatureService.recordTeamLeaderReviewSignature(any(), any(), any(),
                any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesTeamLeaderReviewSignatureContext.class))).thenReturn(9901L);
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            MesProcessPoolSubmissionReviewDO review = invocation.getArgument(0);
            review.setId(7301L);
            insertedReview[0] = review;
            return 1;
        });
        when(allocationMapper.replaceReviewForCurrentRows(
                org.mockito.ArgumentMatchers.eq(List.of(7101L)), org.mockito.ArgumentMatchers.eq(7001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any())).thenReturn(1);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, MesReportAllocationSaveCommand.builder()
                .eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION").expectedVersion(1)
                .idempotencyKey("confirm-initial-unchanged").allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .reason("确认初始分配无误").signaturePassword("review-pass")
                .allocations(List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("6000")).build())).build());

        assertEquals(1, snapshot.getVersion());
        assertAmount("6000", snapshot.getTotalAllocatedQuantity());
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(7301L, insertedReview[0].getId());
        assertEquals(802L, insertedReview[0].getSourceRevisionId());
        assertEquals(7001L, insertedReview[0].getSupersededReviewId());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED, reviewCaptor.getValue().getReviewStatus());
        assertEquals(9901L, reviewCaptor.getValue().getReviewSignatureId());
        assertEquals(3001L, reviewCaptor.getValue().getReviewSignatureUserId());
        verify(allocationMapper).replaceReviewForCurrentRows(
                org.mockito.ArgumentMatchers.eq(List.of(7101L)), org.mockito.ArgumentMatchers.eq(7001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any());
        verify(completionService).reconcileAffectedAllocations(event, List.of(currentWithReview));
        verify(reportManagementSummaryService).refreshProductionEvent(event);
        verify(allocationMapper, never()).insertBatch(anyCollection());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        assertEquals("confirm-initial-unchanged", state.getLastIdempotencyKey());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void correctedApprovedReportSignsTheResultingQuantityForManualAndDirectApproval(boolean direct) {
        String quantity = direct ? "120" : "80";
        MesProProcessPoolEventDO event = event().setReportOutputQuantity(new BigDecimal(quantity));
        event.setRawPayload(event.getRawPayload().replace(":300", ":" + quantity));
        MesProcessPoolReportAllocationDO oldAllocation =
                allocation(7101L, 8101L, 9001L, 5001L, "100").setReviewId(7001L);
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        MesProcessPoolSubmissionReviewDO oldApproval = MesProcessPoolSubmissionReviewDO.builder()
                .id(7001L).eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION")
                .reviewStatus("APPROVED").reviewRound(0).reviewSignatureId(9001L)
                .reviewSignatureUserId(3001L).reviewedAt(LocalDateTime.now())
                .reviewSignatureSnapshotJson("{}").build();
        var correction = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder()
                .id(802L).eventId(1001L).revisionSignatureId(9802L).revisionSignatureUserId(3001L)
                .revisionStatus("EFFECTIVE").changeReason("复核实报数量")
                .afterPayload("{\"supersededReviewId\":7001}").build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal(quantity));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(oldAllocation));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L))
                .thenReturn(List.of(activeOrder));
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder);
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(oldApproval);
        when(revisionMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(correction));
        var resolver = (cn.iocoder.yudao.module.mes.service.pro.handoff.MesSignedReturnCorrectionResolver)
                ReflectionTestUtils.getField(service, "returnCorrectionResolver");
        when(resolver.find(event, oldApproval)).thenReturn(correction);
        when(signatureService.recordTeamLeaderReviewSignature(any(), any(), any(),
                any(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesTeamLeaderReviewSignatureContext.class)))
                .thenReturn(9901L);
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7301L);
            return 1;
        });
        when(allocationMapper.supersedeCurrentRows(List.of(7101L), 2)).thenReturn(1);
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        var command = MesReportAllocationSaveCommand.builder().eventId(1001L).leaderUserId(3001L)
                .leaderType("PRODUCTION").expectedVersion(1).idempotencyKey("reallocate-corrected-report")
                .signaturePassword(" review-pass ");
        if (direct) {
            // The controller takes the submitted order from the signed report. The page sends no lines or reason.
            command.directOrderApproval(true).allocationMode(MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED);
        } else {
            command.allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL).reason("复核实报数量")
                    .allocations(List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                            .allocatedQuantity(new BigDecimal(quantity)).build()));
        }
        var snapshot = MesProductionDisplayedContextFixture.save(service, command.build());
        var proof = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditSignatureCommand.class);
        verify(signatureService).recordFieldChangeSignature(proof.capture());
        assertEquals(" review-pass ", proof.getValue().getPassword());
        assertEquals("复核实报数量", proof.getValue().getReasonText());
        var before = ReflectionTestUtils.invokeMethod(service, "allocationAuditSnapshot", List.of(oldAllocation));
        var evidence = new java.util.LinkedHashMap<String, Object>();
        evidence.put("eventId", 1001L);
        evidence.put("previousReviewId", 7001L);
        evidence.put("reviewId", 7301L);
        evidence.put("allocationVersion", 2);
        evidence.put("before", before);
        evidence.put("after", java.util.Map.of(8101L, new BigDecimal(quantity)));
        evidence.put("reason", "复核实报数量");
        assertEquals(MesProBatchRecordExecutionFieldAuditHasher.sha256(JsonUtils.toJsonString(evidence)),
                proof.getValue().getSignatureChallengeHash());
        var audit = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(audit.capture());
        assertEquals("9902", audit.getValue().getSignatureRecordId());

        assertAmount(quantity, snapshot.getPoolQuantity());
        assertAmount(quantity, snapshot.getTotalAllocatedQuantity());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> allocationCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(allocationMapper).insertBatch(allocationCaptor.capture());
        assertAmount(quantity, allocationCaptor.getValue().iterator().next().getAllocatedQuantity());
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(802L, reviewCaptor.getValue().getSourceRevisionId());
        assertEquals(7001L, reviewCaptor.getValue().getSupersededReviewId());
        verify(allocationMapper).supersedeCurrentRows(List.of(7101L), 2);
        verify((cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService)
                        ReflectionTestUtils.getField(service, "handoffService"),
                org.mockito.Mockito.times(1)).allocationReviewed(org.mockito.ArgumentMatchers.eq(1001L),
                org.mockito.ArgumentMatchers.eq(7301L), anyCollection());
    }

    @Test
    void unchangedAllocationWithLegacyUnsignedReviewMustBackfillReviewSignatureEvidence() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO current =
                allocation(7101L, 8101L, 9001L, 5001L, "300").setReviewId(7301L);
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        MesProcessPoolSubmissionReviewDO legacyUnsignedReview = MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                .id(7301L)
                .eventId(1001L)
                .leaderUserId(3001L)
                .leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewRemark("旧复核")
                .reviewedAt(LocalDateTime.parse("2026-08-01T09:00:00"))
                .build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(current));
        when(reviewMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(legacyUnsignedReview));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));

        when(reviewMapper.updateById(legacyUnsignedReview)).thenReturn(1);
        when(allocationMapper.refreshReviewEvidenceForCurrentRowsByReviewId(
                org.mockito.ArgumentMatchers.eq(1001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any())).thenAnswer(invocation -> {
            current.setLeaderUserId(invocation.getArgument(2, Long.class));
            current.setConfirmedAt(invocation.getArgument(3, LocalDateTime.class));
            return 1;
        });
        when(stateMapper.updateById(state)).thenReturn(1);
        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, MesReportAllocationSaveCommand.builder()
                .eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION").expectedVersion(1)
                .idempotencyKey("legacy-review-signature-backfill")
                .allocationMode(MesProcessPoolReportAllocationDO.MODE_MANUAL)
                .reason("保持原数量重新确认").signaturePassword("review-pass")
                .allocations(List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("300")).build())).build());

        assertEquals(1, snapshot.getVersion());
        assertEquals(7301L, current.getReviewId());
        assertEquals(9901L, legacyUnsignedReview.getReviewSignatureId());
        assertEquals(3001L, legacyUnsignedReview.getReviewSignatureUserId());
        assertNotNull(legacyUnsignedReview.getReviewSignatureSnapshotJson());
        assertEquals(legacyUnsignedReview.getReviewedAt(), current.getConfirmedAt());
        verify(reviewMapper).updateById(legacyUnsignedReview);
        verify(allocationMapper).refreshReviewEvidenceForCurrentRowsByReviewId(
                org.mockito.ArgumentMatchers.eq(1001L), org.mockito.ArgumentMatchers.eq(7301L),
                org.mockito.ArgumentMatchers.eq(3001L), any());
        verify(allocationMapper, never()).attachReviewToCurrentRowsByEventId(any(), any(), any(), any());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(completionService).reconcileAffectedAllocations(event, List.of(current));
    }

    @Test
    void shouldRejectAllocationTotalBeyondSubmittedPoolInsteadOfSilentlyCapping() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("20"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("100"),
                        BigDecimal.ONE, new BigDecimal("100")));
        ServiceException ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, saveCommand(0, List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("80")).build()))));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_TOTAL_MISMATCH.getCode(), ex.getCode());
        assertEquals("分配总量不得超过本次报工数量：20", ex.getMessage());
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void shouldRequireAnExplicitReasonForAllocationChanges() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(0).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(allocation(7101L,8101L,9001L,5001L,"100")));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(Set.of(8101L), 6001L))
                .thenReturn(List.of());
        when(targetService.requireUniqueTargetForProcess(activeOrder, 6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L, 6001L, new BigDecimal("300"),
                        BigDecimal.ONE, new BigDecimal("300")));
        MesReportAllocationSaveCommand command = saveCommand(0, List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(new BigDecimal("300")).build()));
        command.setReason(null);
        assertThrows(IllegalArgumentException.class, () -> MesProductionDisplayedContextFixture.save(service, command));
        org.mockito.Mockito.verifyNoInteractions(signatureService);
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @Test
    void shouldRejectDeletingTheEntireOriginalQuantity() {
        var submitted = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(submitted);
        when(poolQuantityService.requirePoolQuantity(submitted)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(
                allocation(7101L,8101L,9001L,5001L,"300")));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder(8101L,9001L)));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder(8101L,9001L))) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        ServiceException failure = assertThrows(ServiceException.class,
                () -> MesProductionDisplayedContextFixture.save(service, saveCommand(1, List.of())));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_TOTAL_MISMATCH.getCode(), failure.getCode());
        assertEquals("分配总量必须大于0，请先完成订单和数量分配", failure.getMessage());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(allocationMapper, never()).insertBatch(anyCollection());
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService);
    }


    @Test
    void shouldRejectReplacingTheOriginalQuantityWithNullOrZero() {
        var submitted = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(submitted);
        when(poolQuantityService.requirePoolQuantity(submitted)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(
                allocation(7101L,8101L,9001L,5001L,"300")));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder(8101L,9001L)));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder(8101L,9001L))) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        ServiceException failure = assertThrows(ServiceException.class,
                () -> MesProductionDisplayedContextFixture.save(service, saveCommand(1, List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(null).build(), MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(BigDecimal.ZERO).build()))));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_TOTAL_MISMATCH.getCode(), failure.getCode());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(allocationMapper, never()).insertBatch(anyCollection());
        org.mockito.Mockito.verifyNoInteractions(signatureService, quantityFragmentService, completionService);
    }


    @Test
    void manualFullAllocationSameAsCurrentMustStillReconcileCompletionProgress() {
        assertFullAllocationSameAsCurrentReconcilesCompletionProgress(MesProcessPoolReportAllocationDO.MODE_MANUAL);
    }

    @Test
    void fifoFullAllocationSameAsCurrentMustStillReconcileCompletionProgress() {
        assertFullAllocationSameAsCurrentReconcilesCompletionProgress(MesProcessPoolReportAllocationDO.MODE_FIFO);
    }

    @Test
    void identicalIdempotencyRetryMustReturnCurrentVersionWithoutWritingAgain() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(2).lastIdempotencyKey("req-1")
                .lastRequestHash("7efa3d3b5dd97ec6d1edf6c65d5086c6e1a8b9cb89f2457d1a590cdc7ed78ef6").build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        when(releaseStateService.findReleasedActiveOrderIds(List.of())).thenReturn(Set.of());

        var command = saveCommand(1, List.of());
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service,1001L));
        state.setLastRequestHash(ReflectionTestUtils.invokeMethod(service,"requestHash",command));
        MesReportAllocationSnapshot snapshot = service.save(command);

        assertEquals(2, snapshot.getVersion());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
    }

    @Test
    void productionRejectionAndWithdrawApprovalReplayMustMatchOriginalSignatureTimeAndZone() {
        var event = event();
        var state = MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(2).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(eventMapper.selectById(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(stateMapper.selectByEventId(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        var expected = new MesSubmissionReviewExpectedContext();
        expected.setEventId(1001L);
        String first = "2026-01-01T10:00:00";
        String second = "2026-01-01T11:00:00";
        try {
            // Both a first rejection and a withdrawal of an approved round replay their own signed receipt.
            for (int round : new int[]{0, 1}) {
                var rejected = signedApprovedReview().setReviewStatus("REJECTED").setReviewRemark("数量错误")
                        .setReviewRound(round).setSupersededReviewId(round == 0 ? null : 7200L)
                        .setReviewSignatureSnapshotJson(JsonUtils.toJsonString(java.util.Map.of("expectedReview", expected)));
                when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(rejected);
                for (String[] times : new String[][]{{first, first}, {null, null}, {first, second}, {first, null}, {null, first}}) {
                    when(signatureQueryService.getById(9901L)).thenReturn(originalReviewEvidence(
                            times[0] == null ? null : LocalDateTime.parse(times[0]), "Asia/Shanghai"));
                    setSignatureBusinessTime(times[1]);
                    if (java.util.Objects.equals(times[0], times[1])) {
                        assertEquals(7301L, service.rejectProductionSubmission(1001L, 3001L, "数量错误", "test-sign", expected));
                    } else {
                        assertThrows(ServiceException.class, () -> service.rejectProductionSubmission(
                                1001L, 3001L, "数量错误", "test-sign", expected));
                    }
                }
                setSignatureBusinessTime(first);
                when(signatureQueryService.getById(9901L)).thenReturn(originalReviewEvidence(LocalDateTime.parse(first), "UTC"));
                assertThrows(ServiceException.class, () -> service.rejectProductionSubmission(
                        1001L, 3001L, "数量错误", "test-sign", expected));
                when(signatureQueryService.getById(9901L)).thenReturn(null);
                assertThrows(ServiceException.class, () -> service.rejectProductionSubmission(
                        1001L, 3001L, "数量错误", "test-sign", expected));
            }
            verify(signatureQueryService, org.mockito.Mockito.times(14)).getById(9901L);
            verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
            verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
            verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }

    private cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO originalReviewEvidence(
            LocalDateTime time, String zone) {
        return new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO(
                9901L, "MES", "TEAM_LEADER_REVIEW", "PROCESS_POOL_EVENT", "1001", null, 3001L,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, zone, time, null);
    }

    @Test
    void productionApprovalReceiptIsBoundToTheLeaderAndDisplayedAllocationVersion() {
        var event = event();
        var state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(2).lastIdempotencyKey("req-1").build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        var command = saveCommand(1, MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED, List.of());
        command.setDirectOrderApproval(true);
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        // Both leaders can access this process. A receipt from one must still be unusable by the other.
        when(routeStartAuthorizationService.listAuthorizedRouteProcesses(3002L)).thenReturn(List.of(
                MesProRouteProcessDO.builder().id(5001L).processId(6001L).build()));
        state.setLastRequestHash(ReflectionTestUtils.invokeMethod(service, "requestHash", command));
        for (int change = 0; change < 2; change++) {
            command.setLeaderUserId(change == 0 ? 3002L : 3001L);
            command.setExpectedVersion(change == 0 ? 1 : 2);
            assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_VERSION_CONFLICT.getCode(),
                    assertThrows(ServiceException.class, () -> service.save(command)).getCode());
        }
        org.mockito.Mockito.verifyNoInteractions(signatureService);
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @Test
    void productionApprovalReplayMustMatchOptionalBusinessTimeIncludingAdditionAndRemoval() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationStateDO state = org.mockito.Mockito.spy(MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(2).lastIdempotencyKey("req-1").build());
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        var command = saveCommand(1, MesProcessPoolReportAllocationDO.MODE_FRONTLINE_SELECTED, List.of());
        command.setDirectOrderApproval(true);
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        String first = "2026-01-01T10:00:00";
        String second = "2026-01-01T11:00:00";
        try {
            for (String[] times : new String[][] {{first, first}, {null, null},
                    {first, second}, {first, null}, {null, first}}) {
                setSignatureBusinessTime(times[0]);
                state.setLastRequestHash(ReflectionTestUtils.invokeMethod(service, "requestHash", command));
                setSignatureBusinessTime(times[1]);
                if (java.util.Objects.equals(times[0], times[1])) {
                    assertEquals(2, service.save(command).getVersion());
                } else {
                    assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_VERSION_CONFLICT.getCode(),
                            assertThrows(ServiceException.class, () -> service.save(command)).getCode());
                }
            }
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        verify(completionService, never()).reconcileAffectedAllocations(any(), anyCollection());
        // Only the matching-key receipt branch reads this hash, once for each of the five requests.
        verify(state, org.mockito.Mockito.times(5)).getLastRequestHash();
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        org.mockito.Mockito.verifyNoInteractions(signatureService);
    }

    private static void setSignatureBusinessTime(String time) {
        var request = new org.springframework.mock.web.MockHttpServletRequest();
        if (time != null) request.addHeader(cn.iocoder.yudao.module.signature.service.SignatureBusinessTime.HEADER, time);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
    }

    @Test
    void releasedAllocationMustRejectAnyAttemptToChangeThatOrder() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO oldA = allocation(7101L, 8101L, 9001L, 5001L, "100");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(oldA));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder(8101L, 9001L)));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder(8101L, 9001L))) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of(8101L));

        ServiceException ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, saveCommand(1,
                List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("50")).build()))));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
    }

    @Test
    void shouldRejectUnreleasedProductionSubmissionAndRebuildDerivedFacts() {
        ReflectionTestUtils.setField(service, "nonconformanceReviewService",
                cn.iocoder.yudao.module.mes.service.pro.MesSa09Sa14FreezeFixture.authority(9001L, "open"));
        MesProProcessPoolEventDO event = event();
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder(8101L, 9001L));
        MesProcessPoolReportAllocationDO current = allocation(7101L, 8101L, 9001L, 5001L, "100");
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolSubmissionReviewDO approved = MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                .id(7301L).eventId(1001L).leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(current));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(approved);
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(allocationMapper.supersedeCurrentRows(List.of(7101L), 2)).thenReturn(1);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7401L);
            return 1;
        });
        when(stateMapper.updateById(state)).thenReturn(1);

        Long reviewId = service.rejectProductionSubmission(1001L, 3001L, "数量与现场不符", "reject-pass", MesProductionDisplayedContextFixture.displayed(service, 1001L));

        assertEquals(7401L, reviewId);
        verify(quantityFragmentService).rebuildForVersion(event, 2, List.of());
        verify(completionService).reconcileAffectedAllocations(event, List.of(current));
        verify(reportManagementSummaryService).refreshProductionEvent(event);
        ArgumentCaptor<MesProcessPoolSubmissionReviewDO> reviewCaptor =
                ArgumentCaptor.forClass(MesProcessPoolSubmissionReviewDO.class);
        verify(reviewMapper).insert(reviewCaptor.capture());
        assertEquals(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED, reviewCaptor.getValue().getReviewStatus());
        assertEquals("数量与现场不符", reviewCaptor.getValue().getReviewRemark());
        assertTrue(reviewCaptor.getValue().withdrawsProductionApproval());
        assertEquals(7301L, JsonUtils.parseTree(reviewCaptor.getValue().getReviewSignatureSnapshotJson())
                .path("withdrawnApprovalId").longValue());
        verify(signatureService).recordTeamLeaderReviewSignature(3001L, "reject-pass",
                "组长撤回生产报工批准:PRODUCTION:1001", "PROCESS_POOL_EVENT", 1001L,
                "撤回批准 #7301（生产报工）");
        assertInitialReviewContentEvidence(reviewCaptor.getValue(), event);
        ArgumentCaptor<GxpAuditCommand> auditCaptor = ArgumentCaptor.forClass(GxpAuditCommand.class);
        verify(gxpAuditService).append(auditCaptor.capture());
        GxpAuditCommand audit = auditCaptor.getValue();
        assertEquals("1", audit.getBeforeState().getObjectVersion());
        assertTrue(audit.getBeforeState().getCanonicalJson().contains("\"id\":7101"));
        assertTrue(audit.getBeforeState().getCanonicalJson().contains("\"activeOrderId\":8101"));
        assertEquals("2", audit.getAfterState().getObjectVersion());
        assertTrue(audit.getAfterState().getCanonicalJson().contains("\"allocations\":[]"));
    }

    @Test
    void realRejectCommandAndRealHandoffPreserveApprovedRoundWhileRestoringQuantityAndCreatingReturn() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            var event=event().setPoolId(71L).setRouteId(98L);event.setTenantId(1L);
            var active=activeOrder(8101L,9001L).setRouteId(98L);active.setTenantId(1L);
            var approved=signedApprovedReview();approved.setTenantId(1L);
            var current=allocation(7101L,8101L,9001L,5001L,"100");current.setTenantId(1L);
            var currentRows=new java.util.concurrent.atomic.AtomicReference<List<MesProcessPoolReportAllocationDO>>(List.of(current));
            var latest=new java.util.concurrent.atomic.AtomicReference<MesProcessPoolSubmissionReviewDO>(approved);
            var state=MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build();state.setTenantId(1L);
            when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);when(eventMapper.selectById(1001L)).thenReturn(event);
            when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(active);
            when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);when(stateMapper.updateById(state)).thenReturn(1);
            when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenAnswer(call->currentRows.get());
            when(allocationMapper.supersedeCurrentRows(List.of(7101L),2)).thenAnswer(call->{currentRows.set(List.of());current.setLifecycleStatus("SUPERSEDED");return 1;});
            when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenAnswer(call->latest.get());
            when(reviewMapper.selectById(7301L)).thenReturn(approved);
            when(reviewMapper.selectById(7401L)).thenAnswer(call->latest.get());
            when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(call->{MesProcessPoolSubmissionReviewDO review=call.getArgument(0);review.setId(7401L);review.setTenantId(1L);latest.set(review);return 1;});
            when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
            var fragments=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolQuantityFragmentMapper.class);
            var lines=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProcessPoolFifoAllocationLineMapper.class);
            var fragment=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolQuantityFragmentDO.builder().id(6001L).productionSubmitEventId(1001L).routeProcessId(5001L).processId(6001L).sourceQuantityType("OUTPUT").totalQuantity(new BigDecimal("300")).allocatedQuantity(new BigDecimal("100")).availableQuantity(new BigDecimal("200")).build();fragment.setTenantId(1L);
            var line=cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProcessPoolFifoAllocationLineDO.builder().id(8001L).sourceEventId(1001L).sourceQuantityFragmentId(6001L).targetWorkOrderId(9001L).targetRouteProcessId(5001L).targetProcessId(6001L).allocatedQuantity(new BigDecimal("100")).build();
            when(fragments.selectOutputListByProductionSubmitEventIdForUpdate(1001L)).thenReturn(List.of(fragment));when(fragments.updateById(fragment)).thenReturn(1);
            when(lines.selectListBySourceEventIdForUpdate(1001L)).thenReturn(List.of(line));when(lines.supersedeCurrentRows(List.of(8001L),2)).thenReturn(1);
            ReflectionTestUtils.setField(service,"quantityFragmentService",new MesReportAllocationQuantityFragmentService(fragments,lines,workOrderMapper));
            var handoff=new cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService();
            var tasks=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper.class);
            var owners=org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffOwnerResolver.class);
            var originalTask=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO().setId(5L).setStatus("DONE").setCompletedBy(3001L).setCompletionSourceId(7301L);originalTask.setTenantId(1L);
            when(tasks.byIdentity(8101L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",1001L,1001L)).thenReturn(originalTask);when(tasks.lock(5L)).thenReturn(originalTask);
            when(tasks.insert(any(cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO.class))).thenReturn(1);
            when(owners.submissionIdentity(event)).thenReturn(new cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER",4001L,9001L));
            when(owners.initiatorSnapshot(3001L,null)).thenReturn(java.util.Map.of("domain","SYSTEM_USER","id",3001L,"name","原生产组长"));
            var work=workOrder(9001L,"WO-9001");work.setTenantId(1L);when(workOrderMapper.selectById(9001L)).thenReturn(work);
            var snapshots=org.mockito.Mockito.mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
            var processSnapshot = frozenSnapshot(5001L).setProcessNameSnapshot("正式生产工序").setRouteId(98L)
                    .setActiveOrderId(8101L).setWorkOrderId(9001L).setRouteVersionId(7002L);
            processSnapshot.setTenantId(1L);
            when(snapshots.selectListByActiveOrderId(8101L)).thenReturn(List.of(
                    processSnapshot));
            for(var entry:java.util.Map.of("tasks",tasks,"orders",activeOrderMapper,"events",eventMapper,"reviews",reviewMapper,"owners",owners,"workOrders",workOrderMapper,"processSnapshots",snapshots,"audit",org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffAudit.class),"delivery",org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffDeliveryService.class)).entrySet())ReflectionTestUtils.setField(handoff,entry.getKey(),entry.getValue());
            ReflectionTestUtils.setField(service,"handoffService",handoff);
            when(signatureQueryService.getById(9901L)).thenReturn(originalReviewEvidence(null, "Asia/Shanghai"));
            var displayed = MesProductionDisplayedContextFixture.displayed(service,1001L);
            when(allocationMapper.selectListByEventId(1001L)).thenAnswer(call -> currentRows.get());
            assertEquals(7401L,service.rejectProductionSubmission(1001L,3001L,"数量与现场不符","reject-pass", displayed));
            assertTrue(currentRows.get().isEmpty());assertEquals("SUPERSEDED",current.getLifecycleStatus());assertEquals(2,state.getCurrentVersion());
            assertAmount("0",fragment.getAllocatedQuantity());assertAmount("300",fragment.getAvailableQuantity());verify(lines).supersedeCurrentRows(List.of(8001L),2);
            assertEquals("APPROVED",approved.getReviewStatus());assertEquals("DONE",originalTask.getStatus());assertEquals(7301L,originalTask.getCompletionSourceId());
            assertEquals(1,latest.get().getReviewRound());assertEquals(7301L,latest.get().getSupersededReviewId());assertEquals("REJECTED",latest.get().getReviewStatus());assertInitialReviewContentEvidence(latest.get(),event);
            var returned=ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(returned.capture());
            assertEquals("PRODUCTION_REVIEW",returned.getValue().getTaskType());assertEquals("3001",returned.getValue().getCandidateUserSnapshot());assertEquals(7401L,returned.getValue().getRoundId());
            assertEquals("LEADER_PRODUCTION_RETURN", JsonUtils.parseTree(returned.getValue().getResponsibilitySnapshotJson()).path("correctionOrigin").asText());
            assertTrue(returned.getValue().getActionUrl().startsWith("/mes/pro/process-pool/production-leader?"));
            assertTrue(returned.getValue().getActionUrl().contains("roundId=7401"));
            assertTrue(returned.getValue().getActionUrl().contains("handoffTaskId="));
            assertEquals("PROCESS_POOL_EVENT_REJECTED_REVIEW", returned.getValue().getSourceType());
            verify(tasks,never()).close(any(),any(),any(),any(),any(),any(),any());
            var audit=ArgumentCaptor.forClass(GxpAuditCommand.class);verify(gxpAuditService).append(audit.capture());assertEquals("mes.production.reject",audit.getValue().getOperationId());assertEquals("2",audit.getValue().getAfterState().getObjectVersion());assertTrue(audit.getValue().getAfterState().getCanonicalJson().contains("\"allocations\":[]"));
            assertEquals(7401L,service.rejectProductionSubmission(1001L,3001L,"数量与现场不符","reject-pass", displayed));
            verify(reviewMapper).insert(any(MesProcessPoolSubmissionReviewDO.class));verify(signatureService).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        } finally {cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
    }

    @Test
    void closeWrongEmployeeReturnRequiresOriginalLeaderAndDisplayedRoundWithoutRecalculatingQuantity() {
        var event = event();
        var review = signedApprovedReview().setReviewStatus("REJECTED").setLeaderUserId(3001L);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(review);
        var displayed = MesProductionDisplayedContextFixture.displayed(service, 1001L);
        var handoff = (cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService)
                ReflectionTestUtils.getField(service, "handoffService");
        var task = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO().setId(510L);
        when(handoff.requireWrongEmployeeReturn(event, review, 3001L)).thenReturn(task);
        review.setLeaderUserId(3002L);
        assertThrows(ServiceException.class, () -> service.closeWrongEmployeeReturn(1001L, 3001L, displayed, "pin"));
        review.setLeaderUserId(3001L).setId(7402L);
        assertThrows(ServiceException.class, () -> service.closeWrongEmployeeReturn(1001L, 3001L, displayed, "pin"));
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        review.setId(displayed.getReviewId()).setReviewRound(1).setSupersededReviewId(7300L);
        var withdrawal = MesProductionDisplayedContextFixture.displayed(service, 1001L);
        assertThrows(ServiceException.class, () -> service.closeWrongEmployeeReturn(1001L, 3001L, withdrawal, "pin"));
        review.setReviewRound(0).setSupersededReviewId(null);
        service.closeWrongEmployeeReturn(1001L, 3001L, displayed, "pin");
        verify(handoff).cancelWrongEmployeeReturn(task, 3001L, 9901L);
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(quantityFragmentService, never()).rebuildForVersion(any(), org.mockito.ArgumentMatchers.anyInt(), any());
    }

    @Test
    void shouldRejectProductionSubmissionBeforeWritingWhenAnyAllocationWasReleased() {
        MesProProcessPoolEventDO event = event();
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder(8101L, 9001L));
        MesProcessPoolReportAllocationDO current = allocation(7101L, 8101L, 9001L, 5001L, "100");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(current));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolSubmissionReviewDO.builder().reviewRound(0).id(7301L).eventId(1001L)
                        .leaderType("PRODUCTION").reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED).build());
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of(8101L));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.rejectProductionSubmission(1001L, 3001L, "不合格", "reject-pass", MesProductionDisplayedContextFixture.displayed(service, 1001L)));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_RELEASED_LOCKED.getCode(), ex.getCode());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        verify(reviewMapper, never()).deleteById(any());
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldReplaySameProductionRejectionWithoutNewWrites() {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolSubmissionReviewDO rejected = MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                .id(7401L).eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED)
                .reviewRemark("不合格").build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(2).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of());
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(rejected);

        var displayed = MesProductionDisplayedContextFixture.displayed(service,1001L);
        rejected.setReviewSignatureId(9901L).setReviewSignatureUserId(3001L)
                .setReviewSignatureSnapshotJson(JsonUtils.toJsonString(java.util.Map.of("expectedReview",displayed)));
        when(signatureQueryService.getById(9901L)).thenReturn(originalReviewEvidence(null, "Asia/Shanghai"));
        Long reviewId = service.rejectProductionSubmission(1001L, 3001L, "不合格", "reject-pass", MesProductionDisplayedContextFixture.displayed(service, 1001L));

        assertEquals(7401L, reviewId);
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        verify(stateMapper, never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @Test
    void shouldRepairResidualCurrentAllocationWhenRejectedRequestWasProcessedByOldRuntime() {
        MesProProcessPoolEventDO event = event();
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(activeOrder(8101L, 9001L));
        MesProcessPoolReportAllocationDO current = allocation(7101L, 8101L, 9001L, 5001L, "9111");
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolSubmissionReviewDO rejected = MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                .id(7401L).eventId(1001L).leaderUserId(3001L).leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED)
                .reviewRemark("不合格").build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(current));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(rejected);
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(allocationMapper.supersedeCurrentRows(List.of(7101L), 2)).thenReturn(1);
        when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(reviewMapper.insert(any(MesProcessPoolSubmissionReviewDO.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(7402L);
            return 1;
        });
        when(stateMapper.updateById(state)).thenReturn(1);

        Long reviewId = service.rejectProductionSubmission(1001L, 3001L, "不合格", "reject-pass", MesProductionDisplayedContextFixture.displayed(service, 1001L));

        assertEquals(7402L, reviewId);
        verify(signatureService).recordTeamLeaderReviewSignature(3001L, "reject-pass",
                "组长驳回生产报工:PRODUCTION:1001", "PROCESS_POOL_EVENT", 1001L, "生产报工组长驳回");
        verify(allocationMapper).supersedeCurrentRows(List.of(7101L), 2);
        verify(quantityFragmentService).rebuildForVersion(event, 2, List.of());
        verify(completionService).reconcileAffectedAllocations(event, List.of(current));
        verify(reportManagementSummaryService).refreshProductionEvent(event);
    }

    @Test
    void shouldBlockAllocationAfterProductionSubmissionWasRejected() {
        MesProProcessPoolEventDO event = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(eventMapper.selectById(1001L)).thenReturn(event);
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolSubmissionReviewDO.builder().reviewRound(0).id(7401L).eventId(1001L)
                        .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_REJECTED).build());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.save(saveCommand(1, List.of())));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_TERMINAL_EXISTS.getCode(), ex.getCode());
        verify(stateMapper, never()).selectByEventIdForUpdate(any());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
    }

    @Test
    void saveLocksOnlyRequestedAndHistoricalOrdersInPrimaryKeyOrder() {
        prepareLockScopeTest(List.of(allocation(7101L, 8103L, 9003L, 5001L, "10")));
        when(activeOrderMapper.selectByIdForUpdate(8103L))
                .thenReturn(activeOrder(8103L, 9003L).setActiveStatus("CLOSED").setLeaderUserId(999L));
        var command = saveCommand(1, "MANUAL", List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(BigDecimal.ONE.negate()).build()));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED.getCode(),
                assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, command)).getCode());
        var ordered = org.mockito.Mockito.inOrder(activeOrderMapper);
        ordered.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        ordered.verify(activeOrderMapper).selectByIdForUpdate(8103L);
        verify(activeOrderMapper, never()).selectByIdForUpdate(8102L);
        verify(activeOrderMapper, never()).selectActiveListByLeaderForUpdate(3001L, true);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings = {"{}"})
    void sameWorkOrderWithoutOptionalSourcePayloadStillReachesQuantityValidation(String payload) {
        prepareLockScopeTest(List.of());
        var source = event().setRawPayload(payload);
        org.mockito.Mockito.doReturn(source).when(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.doReturn(new BigDecimal("300")).when(poolQuantityService).requirePoolQuantity(source);
        var command = saveCommand(1, "MANUAL", List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(BigDecimal.ONE.negate()).build()));
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED.getCode(),
                assertThrows(ServiceException.class, () -> service.save(command)).getCode());
        verify(activeOrderMapper).selectByIdForUpdate(8101L);
    }

    @Test
    void nonemptyInvalidSourcePayloadFailsBeforeTargetLock() {
        prepareLockScopeTest(List.of());
        var source = event().setRawPayload("{invalid-json");
        org.mockito.Mockito.doReturn(source).when(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.lenient().doReturn(new BigDecimal("300")).when(poolQuantityService).requirePoolQuantity(source);
        var command = saveCommand(1, "MANUAL", List.of());
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        assertThrows(RuntimeException.class, () -> service.save(command));
        verify(activeOrderMapper, never()).selectByIdForUpdate(8101L);
    }

    @Test
    void nullPayloadRetainsExistingDisplayedContextHashFailure() {
        prepareLockScopeTest(List.of());
        var source = event().setRawPayload(null);
        org.mockito.Mockito.doReturn(source).when(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.doReturn(new BigDecimal("300")).when(poolQuantityService).requirePoolQuantity(source);
        var command = saveCommand(1, "MANUAL", List.of());
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service, 1001L));
        assertThrows(NullPointerException.class, () -> service.save(command));
        verify(activeOrderMapper, never()).selectByIdForUpdate(8101L);
    }

    @Test
    void compatibilitySourceOutsideAllocationSetIsPrelockedInOrderWithoutBecomingTarget() {
        prepareLockScopeTest(List.of());
        var source = event();
        source.setRawPayload(source.getRawPayload().replace("8101", "8100"));
        org.mockito.Mockito.doReturn(source).when(eventMapper).selectByIdForUpdate(1001L);
        org.mockito.Mockito.doReturn(new BigDecimal("300")).when(poolQuantityService).requirePoolQuantity(source);
        when(activeOrderMapper.selectByIdForUpdate(8100L)).thenReturn(
                activeOrder(8100L, 9000L).setLeaderUserId(999L).setActiveStatus("CLOSED"));
        var command = saveCommand(1, "MANUAL", List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(BigDecimal.ONE.negate()).build()));
        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED.getCode(),
                assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, command)).getCode());
        var ordered = org.mockito.Mockito.inOrder(activeOrderMapper);
        ordered.verify(activeOrderMapper).selectByIdForUpdate(8100L);
        ordered.verify(activeOrderMapper).selectByIdForUpdate(8101L);
        verify(allocationMapper, never()).insertBatch(anyCollection());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,ACTIVE,999,false", "false,CLOSED,3001,false",
            "true,ACTIVE,999,true", "true,CLOSED,999,false"})
    void requestedOrderScopePreservesPackagingException(boolean packaging, String status, long owner, boolean accepted) {
        prepareLockScopeTest(List.of());
        var access = (MesPackagingLeaderAccess) ReflectionTestUtils.getField(service, "packagingAccess");
        when(access.isPackagingLeader(3001L)).thenReturn(packaging);
        when(activeOrderMapper.selectByIdForUpdate(8101L))
                .thenReturn(activeOrder(8101L, 9001L).setLeaderUserId(owner).setActiveStatus(status));
        var command = saveCommand(1, "MANUAL", List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(BigDecimal.ONE.negate()).build()));
        var failure = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service, command));
        // A negative amount deliberately stops immediately after target scope validation.
        assertEquals(accepted ? ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED.getCode()
                : ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_ACTIVE_ORDER_REQUIRED.getCode(), failure.getCode());
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
    }

    private void prepareLockScopeTest(List<MesProcessPoolReportAllocationDO> current) {
        var source = event();
        org.mockito.Mockito.lenient().when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(source);
        org.mockito.Mockito.lenient().when(poolQuantityService.requirePoolQuantity(source)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(current);
    }

    private static MesReportAllocationSaveCommand saveCommand(Integer version,
                                                               List<MesReportAllocationSaveLine> lines) {
        return saveCommand(version, MesProcessPoolReportAllocationDO.MODE_MANUAL, lines);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"completion","application","released","ncr"})
    void frozenSharedAIsPreservedWhileLegalBChanges(String freeze) {
        var source=event().setWorkOrderId(9005L);
        when(activeOrderMapper.selectByIdForUpdate(8105L)).thenReturn(activeOrder(8105L,9005L));
        var a=allocation(7101L,8101L,9001L,5001L,"100");var b=allocation(7102L,8103L,9003L,5001L,"80");
        source.setRawPayload(source.getRawPayload().replace("\"workOrderId\":9001","\"workOrderId\":9005")
                .replace("\"activeOrderId\":8101","\"activeOrderId\":8105"));
        String originalA=JsonUtils.toJsonString(a);
        var orderA=activeOrder(8101L,9001L);var orderB=activeOrder(8103L,9003L);
        if("released".equals(freeze))orderA.setActiveStatus("ARCHIVED");
        var state=MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(source);
        when(poolQuantityService.requirePoolQuantity(source)).thenReturn(new BigDecimal("220"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(a,b));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(orderB));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(orderB)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(activeOrderMapper.selectByIdForUpdate(8101L)).thenReturn(orderA);
        org.mockito.Mockito.doReturn(orderA).when(activeOrderMapper).selectById(8101L);org.mockito.Mockito.doReturn(orderB).when(activeOrderMapper).selectById(8103L);
        if("completion".equals(freeze)) {
            var receipts=(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper)
                    ReflectionTestUtils.getField(service,"completionReceiptMapper");
            var receipt=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO().setId(7701L).setActiveOrderId(8101L);
            when(receipts.selectByActiveOrderIdForUpdate(8101L)).thenReturn(receipt);when(receipts.selectByActiveOrderId(8101L)).thenReturn(receipt);
        }
        if("application".equals(freeze)) {
            when(releaseStateService.findReleaseApplicationLockedActiveOrderIdsForUpdate(anyCollection())).thenAnswer(i->
                    i.<Collection<Long>>getArgument(0).contains(8101L)?Set.of(8101L):Set.of());
            when(releaseStateService.findReleaseApplicationLockedActiveOrderIds(anyCollection())).thenReturn(Set.of(8101L));
        }
        if("released".equals(freeze)) {
            when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of(8101L));
            when(releaseStateService.findReleasedActiveOrderIds(anyCollection())).thenReturn(Set.of(8101L));
        }
        if("ncr".equals(freeze)) {
            var authority=cn.iocoder.yudao.module.mes.service.pro.MesSa09Sa14FreezeFixture.authority(9001L,"pending_review");
            assertThrows(ServiceException.class,()->authority.ensureWorkOrderNotFrozen(9001L,"确认实际冻结前置"));
            var authorityOrders=(MesProWorkOrderMapper)ReflectionTestUtils.getField(authority,"workOrderMapper");
            var authorityReviews=(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper)ReflectionTestUtils.getField(authority,"reviewMapper");
            org.mockito.Mockito.doReturn(null).when(authorityReviews).selectFirstBlockingByWorkOrderId(9003L);
            when(authorityOrders.selectByIdForUpdate(9003L)).thenReturn(workOrder(9003L,"B"));
            when(authorityOrders.selectByIdForUpdate(9005L)).thenReturn(workOrder(9005L,"C"));
            ReflectionTestUtils.setField(service,"nonconformanceReviewService",authority);
        }
        when(workOrderMapper.selectListByIdsForUpdate(org.mockito.ArgumentMatchers.argThat(ids -> ids.contains(9003L)))).thenAnswer(call -> call.<List<Long>>getArgument(0).stream().map(id -> workOrder(id,"ORDER")).toList());
        when(workOrderMapper.selectListByIds(List.of(9001L,9003L))).thenReturn(List.of(workOrder(9001L,"A"),workOrder(9003L,"B")));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(org.mockito.ArgumentMatchers.argThat(ids -> ids.contains(8103L)),org.mockito.ArgumentMatchers.eq(6001L))).thenReturn(List.of(b));
        when(targetService.requireUniqueTargetForProcess(orderB,6001L)).thenReturn(
                new MesTeamLeaderOrderProcessTarget(5001L,6001L,new BigDecimal("300"),BigDecimal.ONE,new BigDecimal("300")));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(signedApprovedReview());
        when(allocationMapper.supersedeCurrentRows(List.of(7102L),2)).thenReturn(1);
        when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
        when(stateMapper.updateById(state)).thenReturn(1);
        var lines=new java.util.ArrayList<MesReportAllocationSaveLine>();
        if("ncr".equals(freeze)) lines.add(MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(new BigDecimal("100")).build());
        lines.add(MesReportAllocationSaveLine.builder().activeOrderId(8103L).allocatedQuantity(new BigDecimal("120")).build());
        var result=MesProductionDisplayedContextFixture.save(service, saveCommand(1,lines));
        if("ncr".equals(freeze)) {
            var authority=ReflectionTestUtils.getField(service,"nonconformanceReviewService");
            var reads=(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper)ReflectionTestUtils.getField(authority,"reviewMapper");
            verify(reads,org.mockito.Mockito.times(1)).selectFirstBlockingByWorkOrderId(9001L);
            verify(reads,org.mockito.Mockito.times(1)).selectFirstBlockingByWorkOrderId(9003L);
            verify(reads,org.mockito.Mockito.times(1)).selectFirstBlockingByWorkOrderId(9005L);
        }
        assertEquals(originalA,JsonUtils.toJsonString(a));assertEquals(2,result.getVersion());assertAmount("220",result.getTotalAllocatedQuantity());assertAmount("0",result.getUnallocatedQuantity());
        assertEquals(7101L,result.getLines().get(0).getAllocationId());assertEquals("ncr".equals(freeze),result.getLines().get(0).getEditable());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> changed=ArgumentCaptor.forClass(Collection.class);
        verify(quantityFragmentService).rebuildPreservingAllocations(org.mockito.ArgumentMatchers.eq(source),org.mockito.ArgumentMatchers.eq(2),changed.capture(),org.mockito.ArgumentMatchers.eq(List.of(a)));
        assertEquals(List.of(8103L),changed.getValue().stream().map(MesProcessPoolReportAllocationDO::getActiveOrderId).toList());
        ArgumentCaptor<Collection<MesProcessPoolReportAllocationDO>> affected=ArgumentCaptor.forClass(Collection.class);
        verify(completionService).reconcileAffectedAllocations(org.mockito.ArgumentMatchers.eq(source),affected.capture());
        assertTrue(affected.getValue().stream().allMatch(row->row.getActiveOrderId().equals(8103L)));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"new,true","adjust,true","new,false","adjust,false"})
    void approvedSourceFreezeControlsChangesToUnfrozenConsumerBeforeAnyFactWrite(String change,boolean frozen) {
        var source = event();
        var a = allocation(7101L,8101L,9001L,5001L,"50");
        var b = allocation(7102L,8103L,9003L,5001L,"10");
        var orderA = activeOrder(8101L,9001L);
        var orderB = activeOrder(8103L,9003L);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(source);
        when(poolQuantityService.requirePoolQuantity(source)).thenReturn(new BigDecimal("70"));
        var state=MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build();
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L))
                .thenReturn("new".equals(change) ? List.of(a) : List.of(a,b));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(orderA,orderB));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(orderA,orderB)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L,9003L)))
                .thenReturn(List.of(workOrder(9001L,"A"),workOrder(9003L,"B")));
        when(allocationMapper.selectListByActiveOrderIdsAndProcessForUpdate(org.mockito.ArgumentMatchers.argThat(ids -> ids.contains(8103L)),org.mockito.ArgumentMatchers.eq(6001L)))
                .thenReturn("new".equals(change) ? List.of() : List.of(b));
        when(targetService.requireUniqueTargetForProcess(orderB,6001L)).thenReturn(
                new MesTeamLeaderOrderProcessTarget(5001L,6001L,new BigDecimal("100"),BigDecimal.ONE,new BigDecimal("100")));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(signedApprovedReview());
        var authority = cn.iocoder.yudao.module.mes.service.pro.MesSa09Sa14FreezeFixture.authority(9001L,frozen?"pending_review":"open");
        var authorityOrders = (MesProWorkOrderMapper)ReflectionTestUtils.getField(authority,"workOrderMapper");
        org.mockito.Mockito.doReturn(workOrder(9003L,"B")).when(authorityOrders).selectByIdForUpdate(9003L);
        var authorityReviews = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper)
                ReflectionTestUtils.getField(authority,"reviewMapper");
        org.mockito.Mockito.doReturn(null).when(authorityReviews).selectFirstBlockingByWorkOrderId(9003L);
        if (!frozen) {
            org.mockito.Mockito.doReturn(null).when(authorityReviews).selectFirstBlockingByWorkOrderId(9001L);
            if ("adjust".equals(change)) when(allocationMapper.supersedeCurrentRows(List.of(7102L),2)).thenReturn(1);
            when(allocationMapper.insertBatch(anyCollection())).thenReturn(true);
            when(auditMapper.insertBatch(anyCollection())).thenReturn(true);
            when(stateMapper.updateById(state)).thenReturn(1);
        }
        ReflectionTestUtils.setField(service,"nonconformanceReviewService",authority);
        var command = saveCommand(1,List.of(
                MesReportAllocationSaveLine.builder().activeOrderId(8101L).allocatedQuantity(new BigDecimal("50")).build(),
                MesReportAllocationSaveLine.builder().activeOrderId(8103L).allocatedQuantity(new BigDecimal("20")).build()));
        if (!frozen) {
            String originalA=JsonUtils.toJsonString(a);
            var result=MesProductionDisplayedContextFixture.save(service,command);
            assertEquals(2,result.getVersion());assertAmount("70",result.getTotalAllocatedQuantity());
            assertEquals(originalA,JsonUtils.toJsonString(a));
            verify(allocationMapper).insertBatch(anyCollection());
            verify(completionService).reconcileAffectedAllocations(org.mockito.ArgumentMatchers.eq(source),anyCollection());
            verify(reviewMapper,never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
            return;
        }
        var ex = assertThrows(ServiceException.class, () -> MesProductionDisplayedContextFixture.save(service,command));
        assertEquals(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants
                .PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(), ex.getCode());
        verify(stateMapper,never()).insert(any(MesProcessPoolReportAllocationStateDO.class));
        verify(stateMapper,never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        verify(reviewMapper,never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(signatureService,never()).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        verify(allocationMapper,never()).insertBatch(anyCollection());
        verify(allocationMapper,never()).supersedeCurrentRows(anyCollection(),any());
        org.mockito.Mockito.verifyNoInteractions(quantityFragmentService,completionService,reportManagementSummaryService,
                ReflectionTestUtils.getField(service,"handoffService"));
        verify(gxpAuditService,never()).append(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"new,pending_review","reduce,pending_review","remove,pending_review","transfer,pending_review",
            "new,void","reduce,void","remove,void","transfer,void"})
    void ncrBlocksEveryActualOldOrNewTargetChangeBeforeSignature(String change,String freezeState) {
        var source=event();var orderA=activeOrder(8101L,9001L);var orderB=activeOrder(8103L,9003L);
        org.mockito.Mockito.lenient().when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(source);
        org.mockito.Mockito.lenient().when(poolQuantityService.requirePoolQuantity(source)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(MesProcessPoolReportAllocationStateDO.builder().eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn("new".equals(change)?List.of():List.of(allocation(7101L,8101L,9001L,5001L,"100")));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(orderA,orderB));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(orderA,orderB)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        var freeze=cn.iocoder.yudao.module.mes.service.pro.MesSa09Sa14FreezeFixture.authority(9001L,freezeState);
        var freezeOrders=(MesProWorkOrderMapper)ReflectionTestUtils.getField(freeze,"workOrderMapper");
        org.mockito.Mockito.lenient().when(freezeOrders.selectByIdForUpdate(9003L)).thenReturn(workOrder(9003L,"B"));
        if("transfer".equals(change)) {
            var freezeReviews=(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper)ReflectionTestUtils.getField(freeze,"reviewMapper");
            org.mockito.Mockito.doReturn(null).when(freezeReviews).selectFirstBlockingByWorkOrderId(9003L);
        }
        ReflectionTestUtils.setField(service,"nonconformanceReviewService",freeze);
        var lines="remove".equals(change)?List.<MesReportAllocationSaveLine>of():
                List.of(MesReportAllocationSaveLine.builder().activeOrderId("transfer".equals(change)?8103L:8101L).allocatedQuantity(new BigDecimal("50")).build());
        var failure=assertThrows(ServiceException.class,()->MesProductionDisplayedContextFixture.save(service, saveCommand(1,lines)));
        assertEquals(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(),failure.getCode());
        verify(signatureService,never()).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        verify(allocationMapper,never()).supersedeCurrentRows(anyCollection(),any());verify(allocationMapper,never()).insertBatch(anyCollection());
        verify(stateMapper,never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"source,pending_review","source,void","source,external",
            "target,pending_review","target,void","target,external"})
    void productionRejectionChecksRealFreezeAuthorityForSourceAndPositiveCurrentTargets(String scope, String state) {
        var source = event();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(source);
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(
                MesProcessPoolReportAllocationStateDO.builder().id(7201L).eventId(1001L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(
                allocation(7101L,8103L,9003L,5001L,"100"),allocation(7102L,8104L,9004L,5001L,"0")));
        long frozen = scope.equals("source") ? 9001L : 9003L;
        var authority = cn.iocoder.yudao.module.mes.service.pro.MesSa09Sa14FreezeFixture.authority(frozen,state);
        var orders = (MesProWorkOrderMapper) ReflectionTestUtils.getField(authority,"workOrderMapper");
        if (scope.equals("target")) {
            org.mockito.Mockito.doReturn(workOrder(9001L,"SOURCE").setTemporaryFrozen(false))
                    .when(orders).selectByIdForUpdate(9001L);
            var reviews = (cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper)
                    ReflectionTestUtils.getField(authority,"reviewMapper");
            org.mockito.Mockito.doReturn(null).when(reviews).selectFirstBlockingByWorkOrderId(9001L);
        }
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(8103L)).thenReturn(activeOrder(8103L,9003L));
        ReflectionTestUtils.setField(service,"nonconformanceReviewService",authority);
        var freezeFailure = assertThrows(ServiceException.class,()->service.rejectProductionSubmission(1001L,3001L,"数量错误","test-sign", MesProductionDisplayedContextFixture.displayed(service, 1001L)));
        assertEquals(state.equals("external")
                ? cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_TEMPORARY_FROZEN_OPERATION_FORBIDDEN.getCode()
                : cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED.getCode(), freezeFailure.getCode());
        verify(signatureService,never()).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        verify(reviewMapper,never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper,never()).supersedeCurrentRows(anyCollection(),any());
        verify(stateMapper,never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        org.mockito.Mockito.verifyNoInteractions(quantityFragmentService,completionService,reportManagementSummaryService);
        verify(activeOrderMapper,never()).selectByIdForUpdate(8104L);
    }

    private static MesReportAllocationSaveCommand saveCommand(Integer version, String allocationMode,
                                                               List<MesReportAllocationSaveLine> lines) {
        return MesReportAllocationSaveCommand.builder().eventId(1001L).leaderUserId(3001L)
                .leaderType("PRODUCTION").expectedVersion(version).idempotencyKey("req-1")
                .allocationMode(allocationMode).reason("urgent C").signaturePassword("leader-password")
                .allocations(lines).build();
    }

    private static int assignReviewId(org.mockito.invocation.InvocationOnMock invocation, Long reviewId) {
        invocation.getArgument(0, MesProcessPoolSubmissionReviewDO.class).setId(reviewId);
        return 1;
    }

    private void assertFullAllocationSameAsCurrentReconcilesCompletionProgress(String allocationMode) {
        MesProProcessPoolEventDO event = event();
        MesProcessPoolReportAllocationDO currentFull = allocation(7101L, 8101L, 9001L, 5001L, "300");
        MesProcessPoolReportAllocationStateDO state = MesProcessPoolReportAllocationStateDO.builder()
                .id(7201L).eventId(1001L).currentVersion(1).build();
        MesProcessPoolActiveOrderDO activeOrder = activeOrder(8101L, 9001L);
        MesProWorkOrderDO workOrder = workOrder(9001L, "A");
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(event);
        when(poolQuantityService.requirePoolQuantity(event)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(currentFull));
        when(reviewMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(signedApprovedReview()));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder)) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(releaseStateService.findReleasedActiveOrderIdsForUpdate(anyCollection())).thenReturn(Set.of());
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9001L))).thenReturn(List.of(workOrder));

        when(releaseStateService.findReleasedActiveOrderIds(List.of(8101L))).thenReturn(Set.of());
        when(workOrderMapper.selectListByIds(List.of(9001L))).thenReturn(List.of(workOrder));

        MesReportAllocationSnapshot snapshot = MesProductionDisplayedContextFixture.save(service, saveCommand(1, allocationMode,
                List.of(MesReportAllocationSaveLine.builder().activeOrderId(8101L)
                        .allocatedQuantity(new BigDecimal("300")).build())));

        assertEquals(1, snapshot.getVersion());
        assertAmount("300", snapshot.getTotalAllocatedQuantity());
        verify(completionService).reconcileAffectedAllocations(event, List.of(currentFull));
        verify(reviewMapper, never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper, never()).attachReviewToCurrentRowsByEventId(any(), any(), any(), any());
        verify(allocationMapper, never()).supersedeCurrentRows(anyCollection(), any());
        verify(reviewMapper, never()).updateById(any(MesProcessPoolSubmissionReviewDO.class));
        verify(signatureService, never()).recordTeamLeaderReviewSignature(any(), any(), any(), any(), any(), any());
        verify(quantityFragmentService, never()).rebuildForVersion(any(), any(), anyCollection());
        verify(gxpAuditService, never()).append(any(GxpAuditCommand.class));
    }

    private static MesProcessPoolSubmissionReviewDO signedApprovedReview() {
        return MesProcessPoolSubmissionReviewDO.builder().reviewRound(0)
                .id(7301L)
                .eventId(1001L)
                .leaderUserId(3001L)
                .leaderType("PRODUCTION")
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewRemark("已确认")
                .reviewedAt(LocalDateTime.parse("2026-08-01T09:00:00"))
                .reviewSignatureId(9901L)
                .reviewSignatureUserId(3001L)
                .reviewSignatureSnapshotJson("{\"signature\":\"review\"}")
                .build();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs={9001L,9002L})
    void unchangedFirstApprovalChecksSourceAndConsumerBeforeAllEvidenceWrites(long frozenWork) {
        var submitted=event();var row=allocation(7101L,8102L,9002L,5001L,"300").setReviewId(null);
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(submitted);
        when(poolQuantityService.requirePoolQuantity(submitted)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(MesProcessPoolReportAllocationStateDO.builder().id(7201L).currentVersion(1).build());
        when(allocationMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(row));
        org.mockito.Mockito.lenient().when(activeOrderMapper.selectActiveListByLeaderForUpdate(3001L)).thenReturn(List.of(activeOrder(8102L,9002L)));
        for (MesProcessPoolActiveOrderDO fixtureOrder : List.of(activeOrder(8102L,9002L))) {
            org.mockito.Mockito.lenient().when(activeOrderMapper.selectByIdForUpdate(fixtureOrder.getId())).thenReturn(fixtureOrder);
        }
        when(workOrderMapper.selectListByIdsForUpdate(List.of(9002L))).thenReturn(List.of(workOrder(9002L,"B")));
        var authority=(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService)ReflectionTestUtils.getField(service,"nonconformanceReviewService");
        org.mockito.Mockito.doAnswer(call -> {
            if (java.util.Objects.equals(call.getArgument(0), frozenWork)) throw new IllegalStateException("frozen");
            return null;
        }).when(authority).ensureWorkOrderNotFrozen(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq("生产报工复核"));
        when(targetService.requireUniqueTargetForProcess(activeOrder(8102L,9002L),6001L))
                .thenReturn(new MesTeamLeaderOrderProcessTarget(5001L,6001L,new BigDecimal("300"),BigDecimal.ONE,new BigDecimal("300")));
        var command=saveCommand(1,List.of(MesReportAllocationSaveLine.builder().activeOrderId(8102L).allocatedQuantity(new BigDecimal("300")).build()));
        command.setExpectedReview(MesProductionDisplayedContextFixture.displayed(service,1001L));
        assertThrows(IllegalStateException.class,()->service.save(command));
        verify(signatureService,never()).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        verify(reviewMapper,never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper,never()).attachReviewToCurrentRowsByEventId(any(),any(),any(),any());
        verify(stateMapper,never()).updateById(any(MesProcessPoolReportAllocationStateDO.class));
        verify(gxpAuditService,never()).append(any());
        org.mockito.Mockito.verifyNoInteractions(completionService,reportManagementSummaryService);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"payload","revision","reviewId","round","status","allocation"})
    void staleDisplayedProductionContextRejectsConfirmAndReturnBeforeWrites(String changed) {
        var submitted=event();var state=MesProcessPoolReportAllocationStateDO.builder().id(7201L).currentVersion(1).build();
        var review=signedApprovedReview();
        when(eventMapper.selectByIdForUpdate(1001L)).thenReturn(submitted);
        when(poolQuantityService.requirePoolQuantity(submitted)).thenReturn(new BigDecimal("300"));
        when(stateMapper.selectByEventIdForUpdate(1001L)).thenReturn(state);
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(review);
        var displayed=MesProductionDisplayedContextFixture.displayed(service,1001L);
        switch(changed){
            case "payload"->submitted.setRawPayload(submitted.getRawPayload().replace("\"lossDetails\":[]","\"lossDetails\":[],\"correctionReason\":\"同数量补正文案\""));
            case "revision"->{
                var revisions=(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper)ReflectionTestUtils.getField(service,"revisionMapper");
                when(revisions.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder().id(31L).build()));
            }
            case "reviewId"->review.setId(7302L);
            case "round"->review.setReviewRound(1);
            case "status"->review.setReviewStatus("SUPERSEDED");
            case "allocation"->state.setCurrentVersion(2);
        }
        var command=saveCommand(null,List.of());command.setExpectedReview(displayed);
        var confirmFailure = assertThrows(ServiceException.class,()->service.save(command));
        var returnFailure = assertThrows(ServiceException.class,()->service.rejectProductionSubmission(1001L,3001L,"old dialog","password",displayed));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED.getCode(), confirmFailure.getCode());
        assertEquals(("status".equals(changed)
                ? cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_TERMINAL_EXISTS
                : cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED).getCode(), returnFailure.getCode());
        assertTrue(confirmFailure.getMessage().contains("刷新"));
        assertTrue(returnFailure.getMessage().contains("status".equals(changed) ? "禁止重复" : "刷新"));
        verify(signatureService,never()).recordTeamLeaderReviewSignature(any(),any(),any(),any(),any(),any());
        verify(reviewMapper,never()).insert(any(MesProcessPoolSubmissionReviewDO.class));
        verify(allocationMapper,never()).supersedeCurrentRows(anyCollection(),any());
        verify(gxpAuditService,never()).append(any());
    }

    private static MesProProcessPoolEventDO event() {
        return MesProProcessPoolEventDO.builder().id(1001L).eventType("PRODUCTION_SUBMIT")
                .eventIdempotencyKey("P0-SUBMIT-F2-20260814-001").workOrderId(9001L).routeId(7001L)
                .deviceAccountId(9001L).reportOutputQuantity(new BigDecimal("300"))
                .rawPayload("{\"activeOrderProcess\":{\"activeOrderId\":8101},\"activeOrderId\":8101,\"workOrderId\":9001,\"routeProcessId\":5001,"
                        + "\"processId\":6001,\"outputQuantity\":300,\"lossQuantity\":0,"
                        + "\"lossDetails\":[],\"materialDetails\":[],\"deviceParameterReadings\":[],"
                        + "\"fieldValues\":{\"OUTPUT_QUANTITY\":300,\"SCRAP_QUANTITY\":0}}")
                .actualEmployeeId(4001L).signatureId(4001L).routeProcessId(5001L).processId(6001L).build();
    }

    private static void assertInitialReviewContentEvidence(MesProcessPoolSubmissionReviewDO review,
                                                           MesProProcessPoolEventDO event) {
        var snapshot = JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
        assertEquals(MesProBatchRecordExecutionFieldAuditHasher.hashCellValues(event.getRawPayload()),
                snapshot.path("payloadHash").textValue());
        assertEquals(event.getSignatureId().longValue(), snapshot.path("originalSubmissionSignatureId").longValue());
        assertTrue(snapshot.path("revisionId").isMissingNode());
        assertTrue(snapshot.path("revisionSignatureId").isMissingNode());
        assertTrue(snapshot.path("supersededReviewId").isMissingNode());
    }

    private static MesProcessPoolActiveOrderDO activeOrder(Long id, Long workOrderId) {
        return MesProcessPoolActiveOrderDO.builder().id(id).leaderUserId(3001L).workOrderId(workOrderId)
                .dccProjectCodeId(100L).routeId(7001L).routeVersionId(7002L)
                .activeStatus("ACTIVE").businessStatus("ACTIVE").build();
    }

    private static MesProWorkOrderDO workOrder(Long id, String code) {
        return MesProWorkOrderDO.builder().id(id).code(code).productId(111L).materialSpecification("S")
                .quantity(new BigDecimal("300")).build();
    }

    private static MesProcessPoolReportAllocationDO allocation(Long id, Long activeOrderId, Long workOrderId,
                                                                Long routeProcessId, String quantity) {
        return MesProcessPoolReportAllocationDO.builder().id(id).eventId(1001L).reviewId(7301L)
                .activeOrderId(activeOrderId).workOrderId(workOrderId).routeProcessId(routeProcessId)
                .processId(6001L).allocatedQuantity(new BigDecimal(quantity)).allocationMode("MANUAL")
                .lifecycleStatus("CURRENT").createdVersion(1).build();
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
    @Test
    void signedOldApprovalDoesNotSatisfyReviewForCurrentCorrectionRevision() {
        MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder().id(1001L).build();
        MesProcessPoolReportAllocationDO allocation = new MesProcessPoolReportAllocationDO().setReviewId(701L);
        MesProcessPoolSubmissionReviewDO oldApproval = MesProcessPoolSubmissionReviewDO.builder()
                .id(701L).eventId(1001L).reviewStatus("APPROVED").reviewSignatureId(901L)
                .reviewSignatureUserId(3001L).reviewSignatureSnapshotJson("{\"signed\":true}")
                .reviewedAt(LocalDateTime.now()).sourceRevisionId(null).build();
        var currentRevision = cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO.builder()
                .id(802L).eventId(1001L).revisionStatus("EFFECTIVE").build();
        when(reviewMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(oldApproval));
        when(reviewMapper.selectLatestByEventIdForUpdate(1001L)).thenReturn(oldApproval);
        when(revisionMapper.selectListByEventIdForUpdate(1001L)).thenReturn(List.of(currentRevision));
        Object requirement = ReflectionTestUtils.invokeMethod(service, "reviewEvidenceRequirement", event, List.of(allocation));
        assertNotNull(requirement);
        assertTrue((Boolean) ReflectionTestUtils.getField(requirement, "required"));
        assertEquals(null, ReflectionTestUtils.getField(requirement, "reviewToBackfill"));
    }

}
