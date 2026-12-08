package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MesEdhrLifecycleHandoverServiceTest {
    @Test void formalLockedMarketRoleIsRecognizedWithoutUnlockingTask() {
        var task = new MesProEdhrWorkTaskDO().setTaskType("RELEASE_APPROVE").setOwnershipLocked(true)
                .setResponsibilitySourceType("ROLE").setResponsibilitySourceKey("MES_MANAGEMENT_REPRESENTATIVE");
        assertTrue(MesEdhrLifecycleHandoverService.isFormalMarketReleaseTask(task));
        assertTrue(task.getOwnershipLocked());
        task.setResponsibilitySourceKey("OTHER_ROLE");
        assertFalse(MesEdhrLifecycleHandoverService.isFormalMarketReleaseTask(task));
    }
    @Test void lifecycleReleaseCannotRestoreDepartedOwnerThroughRecall() {
        var row = new cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesMarketReleaseHandoverMapper.Row()
                .setCommandKey("LIFECYCLE_12345678");
        assertTrue(MesMarketReleaseHandoverService.isLifecycleHandover(java.util.List.of(row)));
        row.setCommandKey("ordinary-request");
        assertFalse(MesMarketReleaseHandoverService.isLifecycleHandover(java.util.List.of(row)));
    }

    @Test void completedAndLockedTasksFailBeforeBusinessWrites() {
        var service = org.mockito.Mockito.mock(MesEdhrLifecycleHandoverService.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        var task = new MesProEdhrWorkTaskDO().setTaskType("PQC_PRODUCTION_RELEASE").setStatus("DONE");
        assertNotNull(service.blocker(task));
        task.setTaskType("FILL").setStatus("TODO").setOwnershipLocked(true);
        assertNotNull(service.blocker(task));
        task.setOwnershipLocked(false).setBpmTaskId("bpm-task");
        assertNotNull(service.blocker(task));
    }

    @Test void missingFormalBatchBlocksReleaseOwnershipChange() {
        var service = org.mockito.Mockito.mock(MesEdhrLifecycleHandoverService.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        var batches = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"batches",batches);
        var task = new MesProEdhrWorkTaskDO().setTaskType("RELEASE_APPROVE").setStatus("TODO").setBatchExecutionId(77L);
        assertNotNull(service.blocker(task));
        org.mockito.Mockito.verify(batches).selectById(77L);
    }
    @Test void completedProductionAllowsPendingFormButReleasedOrRemovedSourceDoesNot() {
        var service = org.mockito.Mockito.mock(MesEdhrLifecycleHandoverService.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        var batches = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper.class);
        var orders = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class);
        var origins = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper.class);
        var activeOrders = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class);
        var executions = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"batches",batches);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"workOrders",orders);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"origins",origins);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"lifecycleActiveOrders",activeOrders);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"executions",executions);
        var batch = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO().setId(77L).setWorkOrderId(8L).setStatus(20);
        var order = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO().setId(8L).setStatus(cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum.FINISHED.getStatus());
        var origin = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO().setActiveOrderId(9L).setWorkOrderId(8L);
        var active = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO().setWorkOrderId(8L).setActiveStatus("ACTIVE").setBusinessStatus("COMPLETED");
        org.mockito.Mockito.when(batches.selectById(77L)).thenReturn(batch);
        org.mockito.Mockito.when(orders.selectById(8L)).thenReturn(order);
        org.mockito.Mockito.when(origins.selectListByBatchExecutionId(77L)).thenReturn(java.util.List.of(origin));
        org.mockito.Mockito.when(activeOrders.selectById(9L)).thenReturn(active);
        org.mockito.Mockito.when(executions.selectById(12L)).thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO().setBatchExecutionId(77L).setStatus(1));
        var task = new MesProEdhrWorkTaskDO().setTaskType("REVIEW").setStatus("TODO").setBatchExecutionId(77L).setWorkOrderId(8L).setExecutionId(12L);
        assertNull(service.blocker(task));
        order.setReleasedAt(java.time.LocalDateTime.now());
        assertNotNull(service.blocker(task));
        order.setReleasedAt(null).setReleaseDecisionId(90L);
        assertNotNull(service.blocker(task));
        order.setReleaseDecisionId(null);

        var tasks = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper.class);
        var records = org.mockito.Mockito.mock(cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi.class);
        var taskService = org.mockito.Mockito.mock(MesProEdhrWorkTaskServiceImpl.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"tasks",tasks);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"records",records);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"taskService",taskService);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"lifecycleLedger",org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"lifecycleAuthority",org.mockito.Mockito.mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"lifecycleFreezeGuard",org.mockito.Mockito.mock(MesProEdhrNonconformanceReviewService.class));
        task.setId(30L).setAssigneeUserId(10L).setCandidateUserSnapshot("10");
        org.mockito.Mockito.when(tasks.selectById(30L)).thenReturn(task);
        org.mockito.Mockito.when(tasks.selectByIdAndTenantForUpdate(30L,1L)).thenReturn(task);
        org.mockito.Mockito.when(batches.selectByIdForUpdate(77L)).thenReturn(batch);
        org.mockito.Mockito.when(orders.selectByIdForUpdate(8L)).thenReturn(order);
        org.mockito.Mockito.when(activeOrders.selectByIdForUpdate(9L)).thenReturn(active);
        org.mockito.Mockito.when(tasks.updateById(org.mockito.ArgumentMatchers.any(MesProEdhrWorkTaskDO.class))).thenReturn(1);
        org.mockito.Mockito.when(taskService.lifecycleRecipients(task)).thenReturn(Set.of(40L));
        var request = new MesEdhrLifecycleHandoverService.Request();
        request.setId(30L); request.setPreviousAssigneeUserId(10L); request.setAssigneeUserId(40L);
        request.setLifecycleDocumentType("DEPARTURE"); request.setLifecycleDocumentNo("DOC-1"); request.setReason("人员交接");
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            service.transfer(request);
            org.mockito.Mockito.verify(tasks).updateById(org.mockito.ArgumentMatchers.any(MesProEdhrWorkTaskDO.class));
            org.mockito.Mockito.verify(records).record(org.mockito.ArgumentMatchers.any());
            var lockedReleasedOrder = new cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO()
                    .setId(8L).setStatus(order.getStatus()).setReleaseDecisionId(91L);
            org.mockito.Mockito.when(orders.selectByIdForUpdate(8L)).thenReturn(lockedReleasedOrder);
            assertNull(service.blocker(task), "ordinary read retains the earlier unreleased snapshot");
            org.mockito.Mockito.clearInvocations(tasks,records);
            assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.transfer(request));
            org.mockito.Mockito.verify(tasks,org.mockito.Mockito.never()).updateById(org.mockito.ArgumentMatchers.any(MesProEdhrWorkTaskDO.class));
            org.mockito.Mockito.verify(records,org.mockito.Mockito.never()).record(org.mockito.ArgumentMatchers.any());
            org.mockito.Mockito.when(orders.selectByIdForUpdate(8L)).thenReturn(order);
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
        active.setReleasedAt(java.time.LocalDateTime.now());
        assertNotNull(service.blocker(task));
        active.setReleasedAt(null).setReleaseDecisionId(99L);
        assertNotNull(service.blocker(task));
        active.setReleaseDecisionId(null).setBusinessStatus(null);
        assertNotNull(service.blocker(task));
        active.setBusinessStatus("COMPLETED");
        order.setTemporaryFrozen(true);
        assertNotNull(service.blocker(task));
        order.setTemporaryFrozen(false);
        active.setBusinessStatus("RELEASED");
        assertNotNull(service.blocker(task));
        active.setBusinessStatus("COMPLETED").setActiveStatus("REMOVED");
        assertNotNull(service.blocker(task));
        active.setActiveStatus("ACTIVE");
        batch.setStatus(40);
        assertNotNull(service.blocker(task));
    }

    @Test void replacesOnlyDepartingMemberOfCandidatePool() {
        var task = new MesProEdhrWorkTaskDO().setAssigneeUserId(10L).setCandidateUserSnapshot("10,20,30");
        assertEquals(Set.of(20L,30L,40L), MesEdhrLifecycleHandoverService.replaceCandidate(task,10L,40L));
        assertEquals("10,20,30",task.getCandidateUserSnapshot());
    }
    @Test void candidateTransferPreservesOtherAssignedOwner() {
        var task = new MesProEdhrWorkTaskDO().setAssigneeUserId(10L).setCandidateUserSnapshot("10,20,30");
        assertEquals(Set.of(10L,30L,40L), MesEdhrLifecycleHandoverService.replaceCandidate(task,20L,40L));
    }
    @Test void rejectsStaleOwnershipAndSelfTransfer() {
        var task = new MesProEdhrWorkTaskDO().setAssigneeUserId(10L).setCandidateUserSnapshot("10,20");
        assertThrows(RuntimeException.class,()->MesEdhrLifecycleHandoverService.replaceCandidate(task,30L,40L));
        assertThrows(RuntimeException.class,()->MesEdhrLifecycleHandoverService.replaceCandidate(task,10L,10L));
    }
}
