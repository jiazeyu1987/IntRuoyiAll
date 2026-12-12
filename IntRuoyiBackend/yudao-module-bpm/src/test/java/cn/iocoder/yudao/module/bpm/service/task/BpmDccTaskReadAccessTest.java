package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class BpmDccTaskReadAccessTest extends BaseMockitoUnitTest {
    @Mock BpmProcessInstanceService processes;
    @Mock BpmTaskService tasks;
    @InjectMocks BpmDccTaskReadAccess access;
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void onlyExactNativeTenantAssigneeTaskReceivesGrant() {
        TenantContextHolder.setTenantId(31L);
        var process = mock(HistoricProcessInstance.class);
        when(processes.getHistoricProcessInstance("p")).thenReturn(process);
        when(process.getId()).thenReturn("p"); when(process.getTenantId()).thenReturn("31");
        when(process.getProcessDefinitionKey()).thenReturn("dcc-controlled-file-upload");
        when(process.getProcessDefinitionId()).thenReturn("d");
        var task = mock(Task.class); when(tasks.getTask("t")).thenReturn(task);
        when(task.getId()).thenReturn("t"); when(task.getTenantId()).thenReturn("31");
        when(task.getProcessInstanceId()).thenReturn("p"); when(task.getProcessDefinitionId()).thenReturn("d");
        when(task.getAssignee()).thenReturn("99");
        assertTrue(access.canRead(99L,"p","t"));
        assertFalse(access.canRead(88L,"p","t"));
        when(task.isSuspended()).thenReturn(true); assertFalse(access.canRead(99L,"p","t"));
        when(task.isSuspended()).thenReturn(false);
        when(task.getTenantId()).thenReturn("32"); assertFalse(access.canRead(99L,"p","t"));
        when(task.getTenantId()).thenReturn("31");
        when(task.getProcessInstanceId()).thenReturn("other"); assertFalse(access.canRead(99L,"p","t"));
        when(task.getProcessInstanceId()).thenReturn("p");
        when(task.getProcessDefinitionId()).thenReturn("other"); assertFalse(access.canRead(99L,"p","t"));
        when(process.getProcessDefinitionKey()).thenReturn("ordinary-process"); assertFalse(access.canRead(99L,"p","t"));
    }

    @Test void ownCompletedTaskGrantsExactAndListReadButUnfinishedHistoryDoesNot() {
        TenantContextHolder.setTenantId(31L);
        var process = mock(HistoricProcessInstance.class);
        when(processes.getHistoricProcessInstance("p")).thenReturn(process);
        when(process.getId()).thenReturn("p"); when(process.getTenantId()).thenReturn("31");
        when(process.getProcessDefinitionKey()).thenReturn("dcc-controlled-file-revision");
        when(process.getProcessDefinitionId()).thenReturn("d");
        var task = mock(org.flowable.task.api.history.HistoricTaskInstance.class);
        when(tasks.getHistoricTask("t")).thenReturn(task);
        when(tasks.getTaskListByProcessInstanceId("p",true)).thenReturn(java.util.List.of(task));
        when(task.getId()).thenReturn("t"); when(task.getTenantId()).thenReturn("31");
        when(task.getProcessInstanceId()).thenReturn("p"); when(task.getProcessDefinitionId()).thenReturn("d");
        when(task.getAssignee()).thenReturn("99"); when(task.getEndTime()).thenReturn(new java.util.Date());
        assertTrue(access.canRead(99L,"p","t"));
        assertTrue(access.canRead(99L,"p",null));
        assertFalse(access.canRead(88L,"p",null));
        when(task.getEndTime()).thenReturn(null);
        assertFalse(access.canRead(99L,"p","t"));
        assertFalse(access.canRead(99L,"p",null));
    }
}
