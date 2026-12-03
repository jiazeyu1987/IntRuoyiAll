package cn.iocoder.yudao.module.bpm.service.task;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmSupervisorHandoverReqVO;
import cn.iocoder.yudao.module.bpm.dal.mysql.task.BpmSupervisorHandoverMapper;
import cn.iocoder.yudao.module.bpm.dal.mysql.businessapproval.BusinessApprovalRequestMapper;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmTaskCandidateStrategyEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserDirectSupervisorRespDTO;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import org.flowable.engine.*;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.bpmn.model.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BpmSupervisorHandoverServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private BpmSupervisorHandoverService service;
    @Mock private cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker candidateInvoker;
    @Mock private TaskService taskService;
    @Mock private RuntimeService runtimeService;
    @Mock(answer = Answers.RETURNS_SELF) private org.flowable.task.api.TaskQuery taskQuery;
    @Mock(answer = Answers.RETURNS_SELF) private org.flowable.engine.runtime.ProcessInstanceQuery processQuery;
    @Mock private RepositoryService repositoryService;
    @Mock private AdminUserApi adminUserApi;
    @Mock private ApprovalAuthorityApi approvalAuthority;
    @Mock private BpmSupervisorHandoverMapper handoverMapper;
    @Mock private BusinessApprovalRequestMapper requestMapper;
    @Mock private FormActionInstanceMapper formMapper;

    @BeforeEach void tenant() {
        TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    private BpmSupervisorHandoverReqVO request() {
        return new BpmSupervisorHandoverReqVO().setId("task-1").setPreviousAssigneeUserId(10L)
                .setAssigneeUserId(20L).setReason("原主管离职，交给接任主管");
    }

    private Task task() {
        when(adminUserApi.lockSignatureIdentity(20L)).thenReturn(
                new AdminUserRespDTO().setId(20L).setStatus(0).setNickname("接任主管"));
        when(handoverMapper.lockTask("task-1", "1")).thenReturn("task-1");
        Task task = mock(Task.class);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(taskQuery.singleResult()).thenReturn(task);
        when(task.getAssignee()).thenReturn("10");
        return task;
    }

    private void definition(Task task, String definitionKey) {
        when(task.getProcessDefinitionId()).thenReturn("definition-1");
        var definition = mock(ProcessDefinition.class);
        when(repositoryService.getProcessDefinition("definition-1")).thenReturn(definition);
        when(definition.getKey()).thenReturn(definitionKey);
    }

    @Test void disabledTargetCannotReceiveAnyTask() {
        when(adminUserApi.lockSignatureIdentity(20L)).thenReturn(new AdminUserRespDTO().setId(20L).setStatus(1));
        assertThrows(ServiceException.class, () -> service.handover(1L, request()));
        verifyNoInteractions(handoverMapper);
        verify(taskService, never()).setAssignee(anyString(), anyString());
    }

    @Test void staleSourceCannotOverwriteAnotherHandover() {
        var task = task();
        when(task.getAssignee()).thenReturn("11");
        assertThrows(ServiceException.class, () -> service.handover(1L, request()));
        verify(taskService, never()).setAssignee(anyString(), anyString());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"dcc-controlled-file-approval", "dcc-controlled-file-upload",
            "dcc-controlled-file-revision", "dcc-controlled-file-obsolete", "dcc-controlled-file-obsolete-approval",
            "dcc-external-file-review", "mes-edhr-approval-v1"})
    void nativeBusinessTaskCannotUseGenericHandover(String definitionKey) {
        definition(task(), definitionKey);
        assertThrows(ServiceException.class, () -> service.handover(1L, request()));
        verify(taskService, never()).setAssignee(anyString(), anyString());
    }

    private Task supervisorTask() {
        Task task = task();
        definition(task, "generic-supervisor");
        when(task.getProcessInstanceId()).thenReturn("process-1");
        when(task.getTaskDefinitionKey()).thenReturn("supervisor");
        BpmnModel model = new BpmnModel();
        org.flowable.bpmn.model.Process process = new org.flowable.bpmn.model.Process();
        process.setId("generic-supervisor");
        UserTask node = new UserTask();
        node.setId("supervisor");
        BpmnModelUtils.addCandidateElements(BpmTaskCandidateStrategyEnum.START_USER_DEPT_LEADER.getStrategy(), "1", node);
        process.addFlowElement(node);
        model.addProcess(process);
        when(repositoryService.getBpmnModel("definition-1")).thenReturn(model);
        var instance = mock(ProcessInstance.class);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processQuery);
        when(processQuery.singleResult()).thenReturn(instance);
        when(instance.getStartUserId()).thenReturn("30");
        return task;
    }

    @Test void genericSupervisorHandoverRecordsReasonAndKeepsTaskPending() {
        var task = supervisorTask();
        when(task.getId()).thenReturn("task-1");
        when(adminUserApi.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L).setNickname("管理员"));
        when(candidateInvoker.calculateUsersByActivity(any(), anyString(), anyLong(), anyString(), any()))
                .thenReturn(java.util.Set.of(20L));
        when(handoverMapper.lockAccount(1L,10L)).thenReturn(new BpmSupervisorHandoverMapper.LifecycleAccount());
        service.handover(1L, request());
        var order = inOrder(taskService);
        order.verify(taskService).setVariableLocal("task-1", BpmSupervisorHandoverService.HANDOVER_VARIABLE, true);
        order.verify(taskService).addComment(eq("task-1"), eq("process-1"), anyString(), contains("原主管离职"));
        order.verify(taskService).setOwner("task-1", "10");
        order.verify(taskService).setAssignee("task-1", "20");
        verify(taskService, never()).complete(anyString());
    }

    private BpmSupervisorHandoverReqVO lifecycleRequest() {
        var task = supervisorTask();
        lenient().when(task.getId()).thenReturn("task-1");
        lenient().when(task.getName()).thenReturn("批准");
        when(adminUserApi.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L));
        when(candidateInvoker.calculateUsersByActivity(any(), anyString(), anyLong(), anyString(), any()))
                .thenReturn(java.util.Set.of(20L));
        when(handoverMapper.lockAccount(1L,10L)).thenReturn(new BpmSupervisorHandoverMapper.LifecycleAccount()
                .setDocumentType("TRANSFER").setDocumentNo("T-01").setNickname("原主管"));
        return request().setLifecycleDocumentType("TRANSFER").setLifecycleDocumentNo("T-01");
    }

    @Test void omittedDocumentRejectedBeforeAnyTaskMutation() {
        var req = lifecycleRequest().setLifecycleDocumentType(null).setLifecycleDocumentNo(null);
        assertThrows(ServiceException.class, () -> service.handover(1L, req));
        verify(taskService, never()).setAssignee(any(),any());
        verify(taskService, never()).setVariableLocal(any(),any(),any());
    }

    @Test void changedDocumentRejectedBeforeAnyTaskMutation() {
        var req = lifecycleRequest().setLifecycleDocumentNo("old");
        assertThrows(ServiceException.class, () -> service.handover(1L, req));
        verify(taskService, never()).setAssignee(any(),any());
    }

    @Test void confirmedLifecycleTransferRecordsDocumentAndBothParticipants() {
        var req = lifecycleRequest();
        when(handoverMapper.record(1L, req,"批准","process-1","原主管","接任主管",1L)).thenReturn(1);
        service.handover(1L,req);
        var order = inOrder(handoverMapper,taskService);
        order.verify(handoverMapper).lockAccount(1L,10L);
        order.verify(taskService).setAssignee("task-1","20");
        order.verify(handoverMapper).record(1L,req,"批准","process-1","原主管","接任主管",1L);
    }

    @Test void supervisorChangeCannotTransferAnotherEmployeesTask() {
        supervisorTask();
        assertThrows(ServiceException.class, () -> service.handover(1L, request().setApplicantUserId(31L)));
        verify(taskService, never()).setAssignee(anyString(), anyString());
    }

    @Test void supervisorChangeRejectsARecipientWhoIsNoLongerTheSupervisor() {
        supervisorTask();
        when(adminUserApi.getDirectSupervisorRelation(30L)).thenReturn(new AdminUserDirectSupervisorRespDTO(1L, 30L, 21L, 2L));
        assertThrows(ServiceException.class, () -> service.handover(1L, request().setApplicantUserId(30L)));
        verify(taskService, never()).setAssignee(anyString(), anyString());
    }

    @Test void confirmedSupervisorChangeKeepsApprovalPending() {
        when(candidateInvoker.calculateUsersByActivity(any(), anyString(), anyLong(), anyString(), any()))
                .thenReturn(java.util.Set.of(20L));

        var task = supervisorTask();
        when(task.getId()).thenReturn("task-1");
        when(adminUserApi.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L).setNickname("管理员"));
        when(adminUserApi.getDirectSupervisorRelation(30L)).thenReturn(new AdminUserDirectSupervisorRespDTO(1L, 30L, 20L, 2L));
        service.handover(1L, request().setApplicantUserId(30L));
        verify(handoverMapper,never()).record(any(),any(),any(),any(),any(),any(),any());
        verify(taskService).setAssignee("task-1", "20");
        verify(taskService, never()).complete(anyString());
    }

    @Test void activeUserOutsideCurrentNodeCandidatesCannotReceiveTask() {
        supervisorTask();
        when(candidateInvoker.calculateUsersByActivity(any(), anyString(), anyLong(), anyString(), any()))
                .thenReturn(java.util.Set.of(21L));
        assertThrows(ServiceException.class, () -> service.handover(1L, request()));
        verify(taskService, never()).setAssignee(anyString(), anyString());
        verify(taskService, never()).addComment(anyString(), anyString(), anyString(), anyString());
    }

    @Test void previewIsRestrictedToTheEmployeeAndOriginalSupervisor() {
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(processQuery);
        var process = mock(ProcessInstance.class);
        when(process.getId()).thenReturn("employee-process");
        when(processQuery.list()).thenReturn(java.util.List.of(process));
        when(taskQuery.count()).thenReturn(0L);
        assertEquals(0L, service.getPage(new PageParam(), 10L, 30L).getTotal());
        verify(taskQuery).taskTenantId("1");
        verify(taskQuery).taskAssignee("10");
        verify(processQuery).processInstanceTenantId("1");
        verify(processQuery).startedBy("30");
        verify(taskQuery).processInstanceIdIn(java.util.List.of("employee-process"));
    }
}
