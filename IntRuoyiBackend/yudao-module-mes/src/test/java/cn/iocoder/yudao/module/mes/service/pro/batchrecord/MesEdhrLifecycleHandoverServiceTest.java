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
