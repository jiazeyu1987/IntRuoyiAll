package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmnVariableConstants;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.impl.cfg.StandaloneInMemProcessEngineConfiguration;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class DccSignoffTaskExpanderTest {
    ProcessEngine engine;
    DccSignoffTaskExpander expander;
    @BeforeEach void setup() {
        var candidates=mock(BpmTaskCandidateInvoker.class);
        when(candidates.calculateUserListByTask(any())).thenReturn(List.of(99L,77L));
        when(candidates.calculateUsersByTask(any())).thenReturn(Set.of(500L));
        var behavior=new BpmActivityBehaviorFactory();behavior.setTaskCandidateInvoker(candidates);
        var config=new StandaloneInMemProcessEngineConfiguration();
        config.setJdbcUrl("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1");
        config.setDatabaseSchemaUpdate("true");config.setAsyncExecutorActivate(false);
        config.setDisableIdmEngine(true);config.setActivityBehaviorFactory(behavior);
        engine=config.buildProcessEngine();
        expander=new DccSignoffTaskExpander();
        ReflectionTestUtils.setField(expander,"runtimeService",engine.getRuntimeService());
        ReflectionTestUtils.setField(expander,"taskService",engine.getTaskService());
        engine.getRepositoryService().createDeployment().tenantId("163").addString("multiple.bpmn20.xml", """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="dcc-test">
              <process id="multiple-signoff" isExecutable="true">
                <startEvent id="start"/><sequenceFlow id="s1" sourceRef="start" targetRef="MATRIX_REVIEW"/>
                <userTask id="MATRIX_REVIEW"><multiInstanceLoopCharacteristics isSequential="false">
                  <loopCardinality>2</loopCardinality><completionCondition>${nrOfCompletedInstances == nrOfInstances}</completionCondition>
                </multiInstanceLoopCharacteristics></userTask>
                <sequenceFlow id="s2" sourceRef="MATRIX_REVIEW" targetRef="MATRIX_APPROVAL"/>
                <userTask id="MATRIX_APPROVAL"/><sequenceFlow id="s3" sourceRef="MATRIX_APPROVAL" targetRef="end"/>
                <endEvent id="end"/>
              </process>
            </definitions>
            """).deploy();
    }
    @AfterEach void close() { if(engine!=null) engine.close(); }

    @Test void eachSelectedPersonHasAnIndependentParallelTaskAndApprovalWaitsForEveryone() {
        var runtime=engine.getRuntimeService();var tasks=engine.getTaskService();
        var process=runtime.startProcessInstanceByKeyAndTenantId("multiple-signoff",
                Map.of(BpmnVariableConstants.PROCESS_INSTANCE_VARIABLE_DCC_TASK_OBLIGATION_IDS,
                        Map.of("MATRIX_REVIEW",List.of("department-1","department-2"))),"163");
        var first=tasks.createTaskQuery().processInstanceId(process.getId()).taskAssignee("99").singleResult();
        var added=expander.expand(first,"department-1",List.of(
                new AdminUserRespDTO().setId(100L).setNickname("甲"),
                new AdminUserRespDTO().setId(101L).setNickname("乙")));
        assertEquals(List.of(100L,101L),added.stream().map(DccSignoffMembers.Member::userId).toList());
        assertEquals(4,tasks.createTaskQuery().processInstanceId(process.getId()).count());
        assertEquals(4,java.util.stream.Stream.concat(java.util.stream.Stream.of(first.getId()),
                java.util.stream.Stream.concat(added.stream().map(DccSignoffMembers.Member::taskId),
                        tasks.createTaskQuery().taskAssignee("77").list().stream().map(org.flowable.task.api.Task::getId))).distinct().count());
        // A later member can sign first; completing the original department task cannot skip them.
        tasks.complete(added.get(1).taskId());tasks.complete(first.getId());
        tasks.complete(tasks.createTaskQuery().taskAssignee("77").singleResult().getId());
        assertEquals(0,tasks.createTaskQuery().taskDefinitionKey("MATRIX_APPROVAL").count());
        tasks.complete(added.get(0).taskId());
        assertEquals(1,tasks.createTaskQuery().taskDefinitionKey("MATRIX_APPROVAL").count());
        assertEquals(4,engine.getHistoryService().createHistoricTaskInstanceQuery().taskDefinitionKey("MATRIX_REVIEW").finished().count());
    }
}
