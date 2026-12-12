package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.definition.BpmProcessDefinitionInfoMapper;
import cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionServiceImpl;
import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class DccBuiltinWorkflowServiceTest {
    ProcessEngine engine;
    DccBuiltinWorkflowService builtin;
    BpmProcessDefinitionServiceImpl definitions;
    TransactionTemplate transaction;
    Map<String,BpmProcessDefinitionInfoDO> metadata=new HashMap<>();
    @BeforeEach void setup() {
        var data=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        var jdbc=new JdbcTemplate(data);jdbc.execute("CREATE TABLE system_tenant(id BIGINT PRIMARY KEY,deleted INT DEFAULT 0)");
        jdbc.update("INSERT INTO system_tenant(id) VALUES(163),(164)");
        var manager=new DataSourceTransactionManager(data);transaction=new TransactionTemplate(manager);
        var config=new SpringProcessEngineConfiguration();config.setDataSource(data);config.setTransactionManager(manager);
        config.setDatabaseSchemaUpdate("true");config.setAsyncExecutorActivate(false);config.setDisableIdmEngine(true);
        var candidates=mock(cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker.class);
        when(candidates.calculateUsersByTask(any())).thenReturn(Set.of(99L));
        when(candidates.calculateUserListByTask(any())).thenReturn(List.of(99L));
        var behavior=new cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory();
        behavior.setTaskCandidateInvoker(candidates);config.setActivityBehaviorFactory(behavior);
        engine=config.buildProcessEngine();definitions=new BpmProcessDefinitionServiceImpl();
        var mapper=mock(BpmProcessDefinitionInfoMapper.class);
        when(mapper.insert(any(BpmProcessDefinitionInfoDO.class))).thenAnswer(c->{var row=c.<BpmProcessDefinitionInfoDO>getArgument(0);metadata.put(row.getProcessDefinitionId(),row);return 1;});
        when(mapper.selectByProcessDefinitionId(any())).thenAnswer(c->metadata.get(c.getArgument(0)));
        ReflectionTestUtils.setField(definitions,"repositoryService",engine.getRepositoryService());
        ReflectionTestUtils.setField(definitions,"processDefinitionMapper",mapper);
        builtin=new DccBuiltinWorkflowService();ReflectionTestUtils.setField(builtin,"repositoryService",engine.getRepositoryService());
        ReflectionTestUtils.setField(builtin,"definitions",definitions);ReflectionTestUtils.setField(builtin,"jdbc",jdbc);
        TenantContextHolder.setTenantId(163L);
    }
    @AfterEach void close() {TenantContextHolder.clear();if(engine!=null)engine.close();}
    @Test void emptyTenantInstallsFixedUploadAndRevisionWithoutAnAdministratorModel() {
        var contracts=new DccApplicationExecutionContractService();
        ReflectionTestUtils.setField(contracts,"definitions",definitions);
        ReflectionTestUtils.setField(contracts,"builtinWorkflows",builtin);
        for(var key:List.of(DccControlledFileProcessDefinitionKeys.UPLOAD,DccControlledFileProcessDefinitionKeys.REVISION,DccControlledFileProcessDefinitionKeys.OBSOLETE)) {
            var prepared=transaction.execute(s->contracts.preparePublicPreview(key));
            assertEquals(DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key)?DccApplicationExecutionContractService.PUBLIC:DccApplicationExecutionContractService.PUBLIC_V2,prepared.executionContract());
            var first=definitions.getProcessDefinition(prepared.processDefinitionId());
            assertEquals(first.getId(),transaction.execute(s->builtin.require(key)).getId());
            assertEquals("163",first.getTenantId());assertFalse(metadata.get(first.getId()).getVisible());
            assertNull(metadata.get(first.getId()).getAutoApprovalType());
            var graph=definitions.getProcessDefinitionBpmnModel(first.getId());
            assertNotNull(graph.getMainProcess().getFlowElement("SUPERVISOR_REVIEW"));
            assertNotNull(graph.getMainProcess().getFlowElement("MATRIX_REVIEW"));
            assertNotNull(graph.getMainProcess().getFlowElement("MATRIX_APPROVAL"));
            if(DccControlledFileProcessDefinitionKeys.OBSOLETE.equals(key)) {
                assertNull(graph.getMainProcess().getFlowElement("DOC_CONTROL_REVIEW"));
                assertNull(graph.getMainProcess().getFlowElement("TRAINING"));
            } else {
                assertNotNull(graph.getMainProcess().getFlowElement("DOC_CONTROL_REVIEW"));
                assertNotNull(graph.getMainProcess().getFlowElement("TRAINING"));
            }
        }
        assertEquals(0,engine.getRepositoryService().createModelQuery().count());
        assertEquals(3,engine.getRepositoryService().createProcessDefinitionQuery().count());
    }
    @Test void administratorPublishedLatestModelCannotReplaceTheFixedBusinessRoute() {
        String uploadId=transaction.execute(s->builtin.require(DccControlledFileProcessDefinitionKeys.UPLOAD)).getId();
        for(String key:List.of(DccControlledFileProcessDefinitionKeys.UPLOAD,DccControlledFileProcessDefinitionKeys.OBSOLETE)) {
        var fixed=transaction.execute(s->builtin.require(key));
        engine.getRepositoryService().createDeployment().tenantId("163").addString("manual.bpmn20.xml",("""
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL" targetNamespace="manual">
              <process id="%s" isExecutable="true"><startEvent id="start"/>
                <sequenceFlow id="flow" sourceRef="start" targetRef="end"/><endEvent id="end"/>
              </process>
            </definitions>
            """).formatted(key)).deploy();
        assertNotEquals(fixed.getId(),definitions.getActiveProcessDefinition(key).getId());
        assertEquals(fixed.getId(),transaction.execute(s->builtin.require(key)).getId());
        }
        TenantContextHolder.setTenantId(164L);var other=transaction.execute(s->builtin.require(DccControlledFileProcessDefinitionKeys.UPLOAD));
        assertEquals("164",other.getTenantId());assertNotEquals(uploadId,other.getId());
    }
    @Test void suspendedOrAlteredInternalDefinitionFailsExplicitly() {
        var fixed=transaction.execute(s->builtin.require(DccControlledFileProcessDefinitionKeys.UPLOAD));
        engine.getRepositoryService().suspendProcessDefinitionById(fixed.getId());
        assertThrows(IllegalStateException.class,()->transaction.execute(s->builtin.require(fixed.getKey())));
        assertEquals(1,engine.getRepositoryService().createProcessDefinitionQuery().count());
    }
    @Test void bothRoutesKeepSelfSupervisorApprovalAndOptionalTrainingInFixedOrder() {
        for(var key:List.of(DccControlledFileProcessDefinitionKeys.UPLOAD,DccControlledFileProcessDefinitionKeys.REVISION))
            for(boolean training:List.of(false,true)) {
                var fixed=transaction.execute(s->builtin.require(key));
                var process=engine.getRuntimeService().createProcessInstanceBuilder().tenantId("163")
                        .processDefinitionId(fixed.getId()).variables(Map.of("needTraining",training,
                                "effectiveMode","AFTER_STANDARDIZATION_SIGNATURE")).start();
                for(var stage:List.of("SUPERVISOR_REVIEW","MATRIX_REVIEW","MATRIX_APPROVAL","DOC_CONTROL_REVIEW")) {
                    var task=engine.getTaskService().createTaskQuery().processInstanceId(process.getId()).singleResult();
                    assertNotNull(task);assertEquals(stage,task.getTaskDefinitionKey());assertEquals("99",task.getAssignee());
                    engine.getTaskService().complete(task.getId());
                }
                if(training) {
                    var waiting=engine.getRuntimeService().createExecutionQuery().processInstanceId(process.getId()).activityId("TRAINING").singleResult();
                    assertNotNull(waiting);assertEquals(1,engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId()).count());
                    engine.getRuntimeService().trigger(waiting.getId());
                }
                assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(process.getId()).count());
            }
    }
}
