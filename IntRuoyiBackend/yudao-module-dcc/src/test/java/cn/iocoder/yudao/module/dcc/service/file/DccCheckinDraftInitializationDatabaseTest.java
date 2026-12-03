package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.*;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import cn.iocoder.yudao.module.dcc.dal.dataobject.route.DccCategoryApprovalRouteDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.dcc.service.audit.DccControlledFileAccessAuditService;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.*;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.flowable.engine.ProcessEngine;
import org.flowable.spring.SpringProcessEngineConfiguration;
import javax.sql.DataSource;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** H09: actual Query/A initializer/B/SQL/body ownership, Spring transactions and real V4 Flowable.
 * Account/category/storage/route readiness and platform integration are explicit external test ports.
 * No initializer, snapshot, round, lifecycle Mapper, version allocation or body ownership is mocked. */
@Import({DccWorkingApplicationDraftInitializer.class,DccApplicationRoundService.class,
        DccProjectApplicationSnapshotService.class,DccProjectAttributesService.class,
        DccControlledFileAccessAuditService.class,DccCheckinDraftInitializationDatabaseTest.Beans.class})
@TestPropertySource(properties="spring.datasource.url=jdbc:h2:mem:dcc_c_checkin_h08;MODE=MYSQL;DATABASE_TO_UPPER=false;NON_KEYWORDS=value;LOCK_TIMEOUT=5000")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DccCheckinDraftInitializationDatabaseTest extends BaseDbUnitTest {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccSourceNameReservationMapper g25Reservations;

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods=false)
    static class Beans {
        @org.springframework.context.annotation.Bean JdbcTemplate jdbc(DataSource source){return new JdbcTemplate(source);}
    }
    @Resource DccWorkingApplicationDraftInitializer initializer;
    @Resource DccProjectApplicationSnapshotService snapshots;
    @Resource DccProjectAttributesService attributes;
    @Resource DccApplicationRoundService rounds;
    @Resource DccControlledFileAccessAuditService audit;
    @Resource(name="dccControlledFileMapper") DccControlledFileMapper files;
    @Resource DccControlledFileMasterMapper masters;
    @Resource DccControlledFileCheckoutMapper checkouts;
    @Resource DccControlledFileNameClaimMapper claims;
    @Resource DccControlledFileSourceOwnershipMapper ownership;
    @Resource DccControlledFileRelatedFileMapper relations;
    @Resource DccControlledFileRouteSnapshotMapper routes;
    @Resource DccControlledFileTaskAssigneeSnapshotMapper obligations;
    @MockitoSpyBean DccProjectCodeMapper projects;
    @Resource DccProjectApplicationAttributesMapper attributeRows;
    @Resource DccProjectCodeAssignmentFileMapper assignmentFiles;
    @Resource DccControlledFileDistributionRecipientMapper recipients;
    @Resource FileMapper infraFiles;
    @Resource DataSource dataSource;
    @Resource PlatformTransactionManager manager;
    @Resource org.mybatis.spring.SqlSessionTemplate sql;
    @MockitoBean DccProjectAccessService access;
    @MockitoBean DccControlledFileCategoryPermissionSupport permissions;
    JdbcTemplate jdbc;
    DccControlledFileQueryServiceImpl query;
    DccControlledFileWorkflowServiceImpl workflow;
    DccApplicationExecutionContractService executionContracts;
    final Map<String,String> legacyDefinitionIds=new HashMap<>();
    DccControlledFileRevisionServiceImpl revisions;
    DccControlledFileSourceOwnershipService bodies;
    DccControlledFileRelatedFileServiceImpl related;
    DccControlledFileAssignmentScopeService scope;
    FileService storage;
    ProcessEngine engine;
    final Map<String,byte[]> bytes=new ConcurrentHashMap<>();
    final Map<Long,String> bodyPaths=new ConcurrentHashMap<>();
    final AtomicLong bodyIds=new AtomicLong(1000);
    final DccProjectAttributes nmpa=attrs("NMPA"),ce=attrs("CE"),fda=attrs("FDA");
    final DccControlledFileVersionPolicy policy=DccControlledFileVersionPolicy.defaultPolicy();
    static DccProjectAttributes attrs(String market){return new DccProjectAttributes(List.of(market),null,"Y","N","N",null);}
    TransactionTemplate tx(){return new TransactionTemplate(manager);}
    static void wire(Object bean,Object... pairs){for(int i=0;i<pairs.length;i+=2)ReflectionTestUtils.setField(bean,(String)pairs[i],pairs[i+1]);}
    static void defaults(Object bean){for(var f:bean.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())
            &&(f.getAnnotation(Resource.class)!=null || f.getAnnotation(org.springframework.beans.factory.annotation.Autowired.class)!=null))
        ReflectionTestUtils.setField(bean,f.getName(),mock(f.getType()));}

    @BeforeEach void seed() throws Exception {
        TenantContextHolder.setTenantId(1L);jdbc=new JdbcTemplate(dataSource);
        try(var connection=dataSource.getConnection()){assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"));}
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_application_round_link(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,project_id BIGINT,application_type VARCHAR(16),application_id BIGINT,bpm_round VARCHAR(64),attribute_round INT,UNIQUE(tenant_id,application_type,application_id,bpm_round),UNIQUE(tenant_id,application_type,application_id,attribute_round))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS infra_file(id BIGINT PRIMARY KEY,tenant_id BIGINT,config_id BIGINT,name VARCHAR(256),path VARCHAR(1024),url VARCHAR(1024),type VARCHAR(128),size BIGINT,creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP,update_time TIMESTAMP,deleted BIT DEFAULT 0)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_current_file_relation(tenant_id BIGINT NOT NULL,source_master_id BIGINT NOT NULL,related_master_id BIGINT NOT NULL,PRIMARY KEY(tenant_id,source_master_id,related_master_id))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS dcc_current_file_relation_set(tenant_id BIGINT NOT NULL,source_master_id BIGINT NOT NULL,controlled_file_id BIGINT NOT NULL,row_version BIGINT NOT NULL DEFAULT 0,PRIMARY KEY(tenant_id,source_master_id))");
        jdbc.update("DELETE FROM dcc_current_file_relation");jdbc.update("DELETE FROM dcc_current_file_relation_set");
        jdbc.update("DELETE FROM dcc_application_round_link");jdbc.update("DELETE FROM dcc_controlled_file_source_ownership");jdbc.update("DELETE FROM dcc_controlled_file_related_file");jdbc.update("DELETE FROM infra_file");bytes.clear();bodyPaths.clear();
        jdbc.update("INSERT INTO dcc_project_code(id,tenant_id,project_name,project_code,status,default_attributes_json,deleted) VALUES(5,1,'C-H08','C-H08','ENABLE',?,0)",attributes.encode(nmpa));
        jdbc.update("INSERT INTO dcc_controlled_file_master(id,tenant_id,category_id,directory_id,file_name,file_number,dcc_project_code_id,file_type_taxonomy_leaf_id,normalized_file_number,status,deleted) VALUES(10,1,2,3,'SOP','N-1',5,6,'N-1','ACTIVE_CHAIN',0)");
        var stored=new FileDO();stored.setId(100L);stored.setConfigId(1L);stored.setName("SOP.pdf");stored.setPath("original/SOP.pdf");stored.setUrl("isolated-test");stored.setType("application/pdf");stored.setSize(4L);infraFiles.insert(stored);bytes.put(stored.getPath(),new byte[]{1,2,3,4});
        storage=mock(FileService.class);
        when(storage.getFileContent(anyLong(),anyString())).thenAnswer(c->bytes.get(c.getArgument(1)));
        when(storage.createFileAndReturnId(any(byte[].class),anyString(),anyString(),anyString())).thenAnswer(c->{
            long id=bodyIds.incrementAndGet();String path=c.getArgument(2);byte[] data=c.getArgument(0);
            var row=new FileDO();row.setId(id);row.setConfigId(1L);row.setName(c.getArgument(1));row.setPath(path);row.setUrl("isolated-test");row.setType(c.getArgument(3));row.setSize((long)data.length);infraFiles.insert(row);bytes.put(path,data.clone());bodyPaths.put(id,path);return id;
        });
        doAnswer(c->{Long id=c.getArgument(0);String path=bodyPaths.remove(id);if(path!=null)bytes.remove(path);infraFiles.deleteById(id);return null;}).when(storage).deleteFile(anyLong());
        bodies=new DccControlledFileSourceOwnershipService();wire(bodies,"controlledFileMapper",files,"ownershipMapper",ownership,"fileMapper",infraFiles,"fileService",storage);
        var configs=mock(cn.iocoder.yudao.module.infra.service.file.FileConfigService.class);
        var client=mock(cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient.class);
        when(configs.getFileClient(1L)).thenReturn(client);
        doAnswer(c->{String path=c.getArgument(0);bytes.remove(path);bodyPaths.entrySet().removeIf(e->e.getValue().equals(path));return null;}).when(client).delete(anyString());
        wire(bodies,"fileConfigService",configs);
        files.insert(working(20L,null,"A/1"));
        when(permissions.hasCategoryPermission(any(),any(),any())).thenReturn(true);
        when(permissions.hasFilePermission(any(),any(),any())).thenReturn(true);
        scope=new DccControlledFileAssignmentScopeService();defaults(scope);wire(scope,"assignmentFileMapper",assignmentFiles,"distributionRecipientMapper",recipients);
        related=new DccControlledFileRelatedFileServiceImpl();defaults(related);wire(related,"controlledFileMapper",files,"controlledFileMasterMapper",masters,"relatedFileMapper",relations);
        var relationResolver=new cn.iocoder.yudao.module.dcc.service.file.relations.DccLatestControlledFileResolverImpl();
        wire(relationResolver,"fileMapper",files,"masterMapper",masters,"jdbc",jdbc);
        wire(related,"latestFileResolver",relationResolver,
                "relationStore",new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStore(jdbc,mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class)),
                "relationAccessPolicy",mock(cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationAccessPolicy.class));
        var names=new DccControlledFileNameClaimService();org.springframework.test.util.ReflectionTestUtils.setField(names,"reservationMapper",g25Reservations);wire(names,"claimMapper",claims,"masterMapper",masters,"fileMapper",files);
        query=new DccControlledFileQueryServiceImpl();defaults(query);
        wire(query,"controlledFileMapper",files,"controlledFileMasterMapper",masters,"projectCodeMapper",projects,
            "checkoutMapper",checkouts,"versionPolicy",policy,"sourceOwnershipMapper",ownership,"sourceOwnershipService",bodies,
            "fileMapper",infraFiles,"relatedFileService",related,"permissionSupport",permissions,"projectAccessService",access,
            "assignmentScopeService",scope,"nameClaimService",names,"lifecycleAuditService",audit);
        // Reflection permits the pre-hook RED to compile without replacing the actual initializer by a mock.
        if(Arrays.stream(query.getClass().getDeclaredFields()).anyMatch(f->f.getName().equals("workingApplicationDraftInitializer")))
            wire(query,"workingApplicationDraftInitializer",initializer);
        var directory=mock(DccDirectoryAccessPermissionService.class);when(directory.hasDirectoryManagementPermission(anyLong())).thenReturn(true);
        wire(query,"directoryAccessPermissionService",directory);
        revisions=new DccControlledFileRevisionServiceImpl();defaults(revisions);
        var dates=new DccWorkflowDatePolicy();dates.setZoneId("Asia/Singapore");
        wire(revisions,"fileMapper",files,"masterMapper",masters,"checkoutMapper",checkouts,"projectAccessService",access,
            "permissionSupport",permissions,"sourceOwnershipService",bodies,"relatedFileService",related,"nameClaimService",names,
            "versionPolicy",policy,"assignmentScopeService",scope,"datePolicy",dates);
        workflow=new DccControlledFileWorkflowServiceImpl();defaults(workflow);
        wire(workflow,"controlledFileMapper",files,"controlledFileMasterMapper",masters,"projectCodeMapper",projects,"checkoutMapper",checkouts,
            "revisionService",revisions,"applicationRoundService",rounds,"projectApplicationSnapshots",snapshots,"projectAttributesService",attributes,
            "workingApplicationDraftInitializer",initializer,"versionPolicy",policy,"workflowDatePolicy",dates,"projectAccessService",access,
            "categoryPermissionSupport",permissions,"routeSnapshotMapper",routes,"taskAssigneeSnapshotMapper",obligations,"assignmentScopeService",scope);
        var readiness=mock(DccControlledFileRouteReadinessService.class);
        when(readiness.evaluateDepartments(any(),any(),any(),any())).thenAnswer(c->{
            var route=new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute(DccCategoryApprovalRouteDO.builder().id(30L).versionNo(1).actionType(c.getArgument(3)).build(),
                List.of(node(1,"MATRIX_REVIEW","DEPT",51L),node(2,"MATRIX_APPROVAL","USER",99L),node(3,"DOC_CONTROL_REVIEW","USER",99L)));
            return new DccControlledFileRouteReadinessService.RouteReadinessEvaluation(route,DccControlledFileRouteReadinessRespVO.builder().ready(true).build());
        });
        var dept=mock(DeptApi.class);when(dept.getDeptList(any())).thenAnswer(call->{java.util.Collection<Long> selected=call.getArgument(0);return selected.stream().map(id->{if(!Long.valueOf(51L).equals(id))throw new IllegalArgumentException("unknown fixture department");return new DeptRespDTO().setId(51L).setName("质量部").setLeaderUserId(99L).setStatus(0);}).toList();});
        var users=mock(AdminUserApi.class);when(users.getUserList(any())).thenReturn(List.of(new AdminUserRespDTO().setId(99L).setNickname("真实测试申请人")));
        wire(workflow,"routeReadinessService",readiness,"approvalRouteAssigneeResolver",new DccControlledFileApprovalRouteAssigneeResolver(),"deptApi",dept,"adminUserApi",users);
        if(engine==null){
            var candidatePort=mock(BpmTaskCandidateInvoker.class);when(candidatePort.calculateUserListByTask(any())).thenReturn(List.of(99L));when(candidatePort.calculateUsersByTask(any())).thenReturn(Set.of(99L));
            var factory=new BpmActivityBehaviorFactory();factory.setTaskCandidateInvoker(candidatePort);
            var cfg=new SpringProcessEngineConfiguration();cfg.setDataSource(dataSource);cfg.setTransactionManager(manager);cfg.setDatabaseSchemaUpdate("true");cfg.setAsyncExecutorActivate(false);cfg.setDisableIdmEngine(true);cfg.setActivityBehaviorFactory(factory);
            // Flowable's H2 DDL uses the legacy IDENTITY type. Only engine schema installation uses LEGACY;
            // all DCC business transactions execute in the repository's explicit MYSQL-mode H2 fixture.
            jdbc.execute("SET MODE LEGACY");try{engine=cfg.buildProcessEngine();}finally{jdbc.execute("SET MODE MYSQL");}
            String text=Files.readString(Path.of("../sql/mysql/20260930_dcc_a_workflow_bpmn_v4.sql"));
            for(String type:List.of("upload","revision")){String marker="SET @dcc_"+type+"_bpmn = '";int start=text.indexOf(marker)+marker.length();String xml=text.substring(start,text.indexOf("';",start));var deployment=engine.getRepositoryService().createDeployment().tenantId("1").addString(type+".bpmn20.xml",xml).deploy();var definition=engine.getRepositoryService().createProcessDefinitionQuery().deploymentId(deployment.getId()).singleResult();legacyDefinitionIds.put(definition.getKey(),definition.getId());}
        }
        var definitions=mock(cn.iocoder.yudao.module.bpm.service.definition.BpmProcessDefinitionService.class);
        when(definitions.getProcessDefinition(anyString())).thenAnswer(c->engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionId(c.getArgument(0)).singleResult());
        when(definitions.getProcessDefinitionBpmnModel(anyString())).thenAnswer(c->engine.getRepositoryService().getBpmnModel(c.getArgument(0)));
        var processReader=new cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl();wire(processReader,"runtimeService",engine.getRuntimeService(),"historyService",engine.getHistoryService());
        var processes=mock(cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceService.class);
        when(processes.getProcessInstance(anyString())).thenAnswer(c->processReader.getProcessInstance(c.getArgument(0)));
        when(processes.getHistoricProcessInstance(anyString())).thenAnswer(c->processReader.getHistoricProcessInstance(c.getArgument(0)));
        executionContracts=new DccApplicationExecutionContractService();wire(executionContracts,"definitions",definitions,"files",files);
        var boundContracts=new DccBoundWorkflowContractResolver();wire(boundContracts,"definitions",definitions,"processes",processes,"rounds",rounds,"attributes",attributeRows);
        var effectiveContracts=new DccLifecycleEffectiveContractResolver();wire(effectiveContracts,"boundContracts",boundContracts);
        var transitions=new DccExecutionDefinitionTransitions();
        String uploadDefinition=legacyDefinitionIds.get(DccControlledFileProcessDefinitionKeys.UPLOAD),revisionDefinition=legacyDefinitionIds.get(DccControlledFileProcessDefinitionKeys.REVISION);
        transitions.setDefinitionTransitions(List.of(new DccExecutionDefinitionTransitions.Transition(uploadDefinition,
                DccLifecycleEffectiveContractResolver.definitionDigest(engine.getRepositoryService().getBpmnModel(uploadDefinition)),revisionDefinition,
                DccLifecycleEffectiveContractResolver.definitionDigest(engine.getRepositoryService().getBpmnModel(revisionDefinition)))));
        wire(executionContracts,"rounds",rounds,"effectiveContractResolver",effectiveContracts,"sourceAttributes",attributeRows,
                "projectAccess",access,"categoryPermissions",permissions,"transitions",transitions,"masters",masters,"processes",processes,"boundContracts",boundContracts);
        wire(workflow,"executionContracts",executionContracts,"effectiveContractResolver",effectiveContracts);
        wire(query,"executionContracts",executionContracts,"applicationRoundService",rounds);
        wire(revisions,"executionContracts",executionContracts,"applicationRoundService",rounds);
        var bpm=mock(BpmProcessInstanceApi.class);
        when(bpm.createProcessInstance(anyLong(),any())).thenAnswer(c->{BpmProcessInstanceCreateReqDTO req=c.getArgument(1);engine.getIdentityService().setAuthenticatedUserId(c.getArgument(0).toString());try{return engine.getRuntimeService().startProcessInstanceByKeyAndTenantId(req.getProcessDefinitionKey(),req.getBusinessKey(),req.getVariables(),"1").getId();}finally{engine.getIdentityService().setAuthenticatedUserId(null);}});
        wire(workflow,"bpmProcessInstanceApi",bpm);
        wire(query,"attachmentService",a21EmptyAttachmentPort());
        a21WireCurrentReadProjection(query);
        wire(revisions,"attachmentService",a21EmptyAttachmentPort());
        wire(workflow,"attachmentService",a21EmptyAttachmentPort());
        var categoryPort=mock(cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryMapper.class);
        var category=cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO.builder().id(2L).active(true).lifecycleStage("OUTPUT").approvalSourceMode("PUBLIC_MATRIX").build();
        when(categoryPort.selectById(2L)).thenReturn(category);
        wire(workflow,"categoryMapper",categoryPort);

        query=transactionProxy(query);workflow=transactionProxy(workflow);
    }
    @SuppressWarnings("unchecked") <T> T transactionProxy(T bean){var factory=new org.springframework.aop.framework.ProxyFactory(bean);factory.setProxyTargetClass(true);factory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(manager,new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));return (T)factory.getProxy();}
    @AfterEach void cleanup(){if(engine!=null)for(var p:engine.getRuntimeService().createProcessInstanceQuery().list())engine.getRuntimeService().deleteProcessInstance(p.getId(),"isolated C test cleanup");jdbc.update("DELETE FROM dcc_application_round_link");TenantContextHolder.clear();}
    @AfterAll void close(){if(engine!=null)engine.close();}
    DccControlledFileDO working(Long id,Long predecessor,String version){return DccControlledFileDO.builder().id(id).tenantId(1L).masterId(10L).categoryId(2L).directoryId(3L)
        .dccProjectCodeId(5L).fileTypeTaxonomyId(6L).fileNumber("N-1").fileName("SOP").title("SOP").sourceOriginalFileName("SOP.pdf")
        .sourceFileId(100L).originalFileId(100L).sourceSha256(bodies.inspectSource(100L).sourceSha256()).requesterId(99L).submitterId(99L)
        .versionNo(version).changeType("NEW").processType("CONTROLLED_FILE").status("WORKING").predecessorControlledFileId(predecessor).build();}
    DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode node(int stage,String code,String source,Long sourceId){return new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(stage,code,code,stage,source,sourceId,List.of(sourceId),stage==1?"ALL":"ANY",stage==1?100:null,true,List.of(99L));}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    void initial(){tx().executeWithoutResult(s->{initializer.initialize(99L,null,20L,ce);workflow.prepareLegacyWorkingApplication(99L,20L,legacyDefinitionIds.get(DccControlledFileProcessDefinitionKeys.UPLOAD));});}
    void changeDefault(){jdbc.update("UPDATE dcc_project_code SET default_attributes_json=? WHERE id=5",attributes.encode(fda));}
    void checkout(Long id){var r=new DccControlledFileCheckoutReqVO();r.setReason("C actual edit");tx().execute(s->query.checkoutControlledFile(99L,id,r));}
    DccControlledFileCheckinReqVO edit(String remark){var r=a21ExplicitCheckinRequest();r.setRemark(remark);r.setChangeDescription("C real checkin "+remark);return r;}
    Long checkin(Long id,String remark){checkout(id);return tx().execute(s->query.checkinControlledFile(99L,id,edit(remark))).getId();}
    DccControlledFileSubmitIterationReqVO request(String intent){var r=new DccControlledFileSubmitIterationReqVO();r.setRevisionChangeType(intent);r.setIdempotencyKey("C-"+UUID.randomUUID());r.setChangeDescription("C selected actual body");r.setNeedTraining(false);r.setEffectiveDate(LocalDate.of(2099,12,20));r.setProjectAttributes(ce);r.setSelectedSignoffDepartmentIds(List.of(51L));r.setEffectiveMode("PRESET_DATE");r.setSelectedDistributionDepartmentIds(List.of());String key="INITIAL".equals(intent)?DccControlledFileProcessDefinitionKeys.UPLOAD:DccControlledFileProcessDefinitionKeys.REVISION;String definition=legacyDefinitionIds.get(key);r.setExecutionContract(DccApplicationExecutionContractService.LEGACY);r.setExpectedProcessDefinitionId(definition);r.setExpectedDefinitionDigest(DccLifecycleEffectiveContractResolver.definitionDigest(engine.getRepositoryService().getBpmnModel(definition)));return r;}
    void controlled(String version){
        // Fixture preparation establishes a real exact bound source before its controlled baseline fact.
        // This does not claim approval completion, lifecycle activation or an E2E business action.
        initial();String bpm=engine.getRuntimeService().createProcessInstanceBuilder().processDefinitionId(legacyDefinitionIds.get(DccControlledFileProcessDefinitionKeys.UPLOAD))
                .businessKey("20").variables(Map.of("controlledFileId",20L,"PROCESS_DCC_TASK_OBLIGATION_IDS",Map.of("MATRIX_REVIEW",List.of("controlled-fixture")))).start().getId();
        tx().executeWithoutResult(s->snapshots.submitReservedDraft(99L,5L,"UPLOAD",20L,rounds.requireDraft("UPLOAD",20L),bpm,ce));
        jdbc.update("UPDATE dcc_controlled_file SET process_instance_id=?,process_definition_key=? WHERE id=20",bpm,DccControlledFileProcessDefinitionKeys.UPLOAD);
        engine.getRuntimeService().deleteProcessInstance(bpm,"isolated prepared baseline history");
        jdbc.update("UPDATE dcc_controlled_file SET version_no=?,status='ACTIVE',controlled_time=?,revision_change_type='INITIAL' WHERE id=20",version,LocalDateTime.of(2026,10,1,12,0));jdbc.update("UPDATE dcc_controlled_file_master SET latest_controlled_file_id=20,current_active_controlled_file_id=20 WHERE id=10");
        // The newly controlled fixture baseline has its legitimate authoritative empty set.
        jdbc.update("INSERT INTO dcc_current_file_relation_set(tenant_id,source_master_id,controlled_file_id,row_version) VALUES(1,10,20,0)");}


    @Test void actualInitializerProxyRequiresOuterTransaction(){assertThrows(IllegalTransactionStateException.class,()->initializer.initialize(99L,null,20L,ce));assertEquals(0,count("dcc_application_round_link"));}
    @Test void twoCheckinsThenOrdinarySaveKeepDirectSourceAndManualActual(){
        initial();changeDefault();long first=checkin(20L,"one");long second=checkin(first,"two");
        assertEquals("A/1-1",files.selectById(first).getVersionNo());assertEquals("A/1-2",files.selectById(second).getVersionNo());
        var one=snapshots.readReservedDraft(99L,5L,"UPLOAD",first);var two=snapshots.readReservedDraft(99L,5L,"UPLOAD",second);
        assertEquals(20L,one.getSourceApplicationId());assertEquals(first,two.getSourceApplicationId());assertEquals(one.getApplicationRound(),two.getSourceApplicationRound());
        assertEquals(nmpa,attributes.readValue(two.getDefaultSourceJson()));assertEquals(ce,attributes.readValue(two.getActualAttributesJson()));
        tx().executeWithoutResult(s->workflow.saveWorkingApplicationAttributes(99L,second,attrs("MADSAP")));
        assertEquals(attrs("MADSAP"),attributes.readValue(snapshots.readReservedDraft(99L,5L,"UPLOAD",second).getActualAttributesJson()));
        assertEquals(ce,attributes.readValue(one.getActualAttributesJson()));assertEquals(3,count("dcc_application_round_link"));
    }
    @ParameterizedTest @ValueSource(strings={"INITIAL","PARTIAL_A1","PARTIAL_A9","REPLACEMENT"})
    void realTwoCheckinsSaveAndV4SubmissionPreserveFacts(String branch){
        boolean isInitial=branch.equals("INITIAL");String base=branch.equals("PARTIAL_A9")?"A/9":branch.equals("REPLACEMENT")?"A/3":"A/1";
        if(isInitial)initial();else controlled(base);changeDefault();
        long first=checkin(20L,"first");jdbc.update("UPDATE dcc_project_code SET default_attributes_json=? WHERE id=5",attributes.encode(attrs("MADSAP")));long second=checkin(first,"second");
        String type=isInitial?"UPLOAD":"REVISION";
        tx().executeWithoutResult(s->workflow.saveWorkingApplicationAttributes(99L,second,ce));
        var req=request(isInitial?"INITIAL":branch.equals("REPLACEMENT")?"REPLACEMENT":"PARTIAL");
        long candidate=tx().execute(s->workflow.submitWorkingIteration(99L,second,a29ExpectedServerManifest(second,req)));var result=files.selectById(candidate);
        assertEquals(isInitial?"A/1":branch.equals("PARTIAL_A1")?"A/2":"B/1",result.getVersionNo());assertEquals(req.getRevisionChangeType(),result.getRevisionChangeType());
        assertEquals(second,result.getSelectedIterationControlledFileId());assertEquals(files.selectById(second).getSourceSha256(),result.getSourceSha256());
        assertEquals("WORKING",files.selectById(second).getStatus());assertNull(result.getControlledTime());
        int round=rounds.require(type,candidate,result.getProcessInstanceId());var frozen=attributeRows.find(type,candidate,round);
        assertTrue(frozen.getSubmitted());assertEquals(isInitial?nmpa:fda,attributes.readValue(frozen.getDefaultSourceJson()));assertEquals(ce,attributes.readValue(frozen.getActualAttributesJson()));
        assertNotNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(result.getProcessInstanceId()).singleResult());
        assertEquals(String.valueOf(candidate),engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(result.getProcessInstanceId()).singleResult().getBusinessKey());
        assertTrue(engine.getTaskService().createTaskQuery().processInstanceId(result.getProcessInstanceId()).count()>0);
        assertEquals(isInitial?null:20L,masters.selectById(10L).getCurrentActiveControlledFileId());assertEquals(isInitial?null:20L,masters.selectById(10L).getLatestControlledFileId());
        assertEquals(Long.valueOf(candidate),tx().execute(s->workflow.submitWorkingIteration(99L,second,a29ExpectedServerManifest(second,req))));
        req.setEffectiveDate(LocalDate.of(2099,12,21));assertThrows(RuntimeException.class,()->tx().execute(s->workflow.submitWorkingIteration(99L,second,a29ExpectedServerManifest(second,req))));
    }
    @Test void olderSelectedIterationUsesSelectedBodyWhileLatestRemainsWorking(){initial();long first=checkin(20L,"older");long latest=checkin(first,"latest");
        String firstBefore=JsonUtils.toJsonString(files.selectById(first));
        String latestBefore=JsonUtils.toJsonString(files.selectById(latest));
        long candidate=tx().execute(s->workflow.submitWorkingIteration(99L,first,a29ExpectedServerManifest(first,request("INITIAL"))));
        var saved=files.selectById(candidate);
        assertEquals(first,saved.getSelectedIterationControlledFileId());
        assertEquals(files.selectById(first).getSourceSha256(),saved.getSourceSha256());
        assertEquals("INITIAL",saved.getRevisionChangeType());
        assertEquals(firstBefore,JsonUtils.toJsonString(files.selectById(first)));
        assertEquals(latestBefore,JsonUtils.toJsonString(files.selectById(latest)));
        assertNotNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(saved.getProcessInstanceId()).singleResult());
    }
    @Test void pendingEffectiveControlledBaselineCompletesActualCheckinTransaction(){
        controlled("A/2");
        jdbc.update("UPDATE dcc_controlled_file SET status='CONTROLLED_PENDING_EFFECTIVE',activated_time=NULL WHERE id=20");
        jdbc.update("UPDATE dcc_controlled_file_master SET current_active_controlled_file_id=NULL WHERE id=10");
        jdbc.execute("CREATE TABLE dcc_controlled_file_attachment(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,controlled_file_id BIGINT,storage_file_id BIGINT,original_file_name VARCHAR(512),content_type VARCHAR(255),file_size BIGINT,file_sha256 VARCHAR(64),sort_no INT,attachment_purpose VARCHAR(32),application_process_instance_id VARCHAR(128),uploaded_by BIGINT,uploaded_username_snapshot VARCHAR(128),uploaded_nickname_snapshot VARCHAR(128),uploaded_at TIMESTAMP,creator VARCHAR(64),create_time TIMESTAMP,updater VARCHAR(64),update_time TIMESTAMP,deleted BOOLEAN DEFAULT FALSE)");
        // This case must exercise the binding guard, not this suite's legacy empty-attachment port.
        var actualAttachments=new DccControlledFileAttachmentServiceImpl();defaults(actualAttachments);
        var actualActor=mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        when(actualActor.getUser(99L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                .setId(99L).setTenantId(1L).setStatus(0));
        when(permissions.hasCategoryPermission(2L,99L,cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.UPLOAD)).thenReturn(true);
        wire(actualAttachments,"controlledFileMapper",files,"checkoutMapper",sql.getMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileCheckoutMapper.class),
                "attachmentMapper",sql.getMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileAttachmentMapper.class),
                "users",actualActor,"permissionSupport",permissions,"projectAccessService",access,"assignmentScopeService",scope,
                "versionPolicy",policy,"publicUploadPlacementService",ReflectionTestUtils.getField(query,"publicUploadPlacementService"));
        wire(query,"attachmentService",actualAttachments);
        long target=checkin(20L,"pending controlled baseline edit");
        var saved=files.selectById(target);
        assertEquals("A/2-1",saved.getVersionNo());assertEquals("WORKING",saved.getStatus());
        assertEquals(20L,saved.getPredecessorControlledFileId());assertEquals(99L,saved.getRequesterId());
        assertEquals("CONTROLLED_PENDING_EFFECTIVE",files.selectById(20L).getStatus());
        assertNull(jdbc.queryForObject("SELECT current_active_controlled_file_id FROM dcc_controlled_file_master WHERE id=10",Long.class));
        assertEquals(target,snapshots.readReservedDraft(99L,5L,"REVISION",target).getApplicationId());
    }
    @Test void controlledBaselineDifferentRequesterStartsNewApplicationWithActualOwner(){
        controlled("A/1");jdbc.update("UPDATE dcc_controlled_file SET requester_id=88 WHERE id=20");
        when(access.hasProjectOwner(99L,5L)).thenReturn(true);changeDefault();long target=checkin(20L,"actual owner");
        assertEquals(99L,files.selectById(target).getRequesterId());var saved=snapshots.readReservedDraft(99L,5L,"REVISION",target);
        assertEquals(fda,attributes.readValue(saved.getDefaultSourceJson()));assertNull(saved.getSourceApplicationId());verify(access,never()).assertProjectEditorOrOwner(88L,5L);
    }
    @Test void rejectedUploadCannotCheckoutOrCheckinAndKeepsOriginalSnapshot() {
        initial();long source=tx().execute(s->workflow.submitWorkingIteration(99L,20L,a29ExpectedServerManifest(20L,request("INITIAL"))));
        String nativeBpm=files.selectById(source).getProcessInstanceId();assertNotNull(engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(nativeBpm).singleResult());
        // A owns BPM rejection/termination. This fixture supplies its persisted rejected fact;
        // native process id and frozen mapping remain real, without claiming the rejection task was exercised.
        jdbc.update("UPDATE dcc_controlled_file SET status='REJECTED' WHERE id=?",source);
        var checkoutFailure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->checkout(source));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKOUT_NOT_ALLOWED.getCode(),checkoutFailure.getCode());
        assertNull(checkouts.selectActiveByMasterIdForRead(1L,10L));
        // An isolated stale lock must not make a rejected upload eligible for checkin.
        var stale=DccControlledFileCheckoutDO.builder().masterId(10L).baseIterationId(source).actorId(99L)
                .baseSourceSha256(files.selectById(source).getSourceSha256()).reason("stale rejected upload lock").status("ACTIVE").build();
        stale.setTenantId(1L);checkouts.insert(stale);
        jdbc.update("UPDATE dcc_controlled_file SET checked_out_by=99 WHERE id=?",source);
        String sourceBefore=JsonUtils.toJsonString(files.selectById(source));
        int round=rounds.require("UPLOAD",source,nativeBpm);
        String snapshotBefore=JsonUtils.toJsonString(attributeRows.find("UPLOAD",source,round));
        int fileCount=count("dcc_controlled_file"),roundCount=count("dcc_application_round_link"),attributeCount=count("dcc_project_application_attributes"),bodyCount=bytes.size();
        var checkinFailure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                ()->tx().execute(s->query.checkinControlledFile(99L,source,edit("rejected upload must not fork"))));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_NOT_ALLOWED.getCode(),checkinFailure.getCode());
        assertEquals(sourceBefore,JsonUtils.toJsonString(files.selectById(source)));
        assertEquals(snapshotBefore,JsonUtils.toJsonString(attributeRows.find("UPLOAD",source,round)));
        assertEquals(fileCount,count("dcc_controlled_file"));assertEquals(roundCount,count("dcc_application_round_link"));
        assertEquals(attributeCount,count("dcc_project_application_attributes"));assertEquals(bodyCount,bytes.size());
        assertEquals(stale.getId(),checkouts.selectActiveByMasterIdForRead(1L,10L).getId());
        verify(storage,never()).createFileAndReturnId(any(),any(),any(),any());
    }
    @ParameterizedTest @ValueSource(strings={"ROUND","ATTRIBUTES","SOURCE_JSON","ACTUAL_JSON"})
    void missingSavedSourceRejectsAndPreservesCheckout(String missing){initial();checkout(20L);
        if(missing.equals("ROUND"))jdbc.update("DELETE FROM dcc_application_round_link");else if(missing.equals("ATTRIBUTES"))jdbc.update("DELETE FROM dcc_project_application_attributes");else if(missing.equals("SOURCE_JSON"))jdbc.update("UPDATE dcc_project_application_attributes SET default_source_json='' WHERE application_id=20");else jdbc.update("UPDATE dcc_project_application_attributes SET actual_attributes_json='' WHERE application_id=20");
        int before=count("dcc_application_round_link");assertThrows(RuntimeException.class,()->tx().execute(s->query.checkinControlledFile(99L,20L,edit("missing"))));
        assertEquals(1,count("dcc_controlled_file"));assertEquals(1,count("infra_file"));assertEquals(0,count("dcc_controlled_file_source_ownership"));assertEquals(before,count("dcc_application_round_link"));assertNotNull(checkouts.selectActiveByMasterIdForRead(1L,10L));assertEquals(99L,files.selectById(20L).getCheckedOutBy());
    }
    @Test void preciseCheckinReplayDoesNotCopyOrInitializeAgain(){initial();checkout(20L);var req=edit("replay");long first=tx().execute(s->query.checkinControlledFile(99L,20L,req)).getId();int bodyCount=bytes.size();int mappings=count("dcc_application_round_link");int attributeCount=count("dcc_project_application_attributes");assertEquals(first,tx().execute(s->query.checkinControlledFile(99L,20L,req)).getId());assertEquals(bodyCount,bytes.size());assertEquals(mappings,count("dcc_application_round_link"));assertEquals(attributeCount,count("dcc_project_application_attributes"));verify(storage,times(1)).createFileAndReturnId(any(),any(),any(),any());}
    @ParameterizedTest @ValueSource(strings={"PROJECT","CATEGORY","ACTOR","TENANT","SCOPE"})
    void permissionFailuresHaveNoNewBusinessWrites(String denied){initial();checkout(20L);
        if(denied.equals("PROJECT"))doThrow(new IllegalArgumentException("VIEW-only project actor")).when(access).assertProjectEditorOrOwner(99L,5L);
        if(denied.equals("CATEGORY")){when(permissions.hasCategoryPermission(any(),any(),any())).thenReturn(false);when(permissions.hasFilePermission(any(),any(),any())).thenReturn(false);}
        if(denied.equals("SCOPE")){var port=mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);when(port.hasAnyPermissions(eq(99L),any(String[].class))).thenAnswer(c->Arrays.asList((String[])c.getArgument(1)).contains("dcc:project-code-assignment:execute"));wire(scope,"permissionApi",port);}
        if(denied.equals("TENANT"))TenantContextHolder.setTenantId(2L);
        Long actor=denied.equals("ACTOR")?88L:99L;
        assertThrows(RuntimeException.class,()->tx().execute(s->query.checkinControlledFile(actor,20L,edit("denied"))));TenantContextHolder.setTenantId(1L);
        assertEquals(1,count("dcc_controlled_file"));assertEquals(1,count("infra_file"));assertEquals(1,count("dcc_application_round_link"));assertEquals(1,count("dcc_project_application_attributes"));assertNotNull(checkouts.selectActiveByMasterIdForRead(1L,10L));verify(storage,never()).createFileAndReturnId(any(),any(),any(),any());
    }
    @ParameterizedTest @ValueSource(strings={"BODY_CLAIM","RELATION","CHECKOUT_CAS","OUTER","CANDIDATE"})
    void lateFailureRollsBackRealFileBodyCheckoutRoundsAttributesAndCandidate(String stage){initial();checkout(20L);
        if(stage.equals("BODY_CLAIM"))jdbc.execute("ALTER TABLE dcc_controlled_file_source_ownership ADD CONSTRAINT c_test_body_fail CHECK (ownership_type <> 'CHECKIN')");
        if(stage.equals("RELATION")){jdbc.update("INSERT INTO dcc_controlled_file_related_file(controlled_file_id,related_controlled_file_id,project_code_id,relation_source,tenant_id,deleted) VALUES(20,777,5,'UPLOAD',1,0)");jdbc.execute("ALTER TABLE dcc_controlled_file_related_file ADD CONSTRAINT c_test_relation_fail CHECK (controlled_file_id=20)");}
        if(stage.equals("CHECKOUT_CAS")){jdbc.execute("ALTER TABLE dcc_controlled_file_checkout ADD CONSTRAINT c_test_checkout_fail CHECK (status <> 'CHECKED_IN')");}
        try{var failure=assertThrows(RuntimeException.class,()->tx().execute(s->{var r=query.checkinControlledFile(99L,20L,edit("late"));if(stage.equals("CANDIDATE")){workflow.submitWorkingIteration(99L,r.getId(),a29ExpectedServerManifest(r.getId(),request("INITIAL")));throw new IllegalStateException("late after actual BPM/candidate freeze");}if(stage.equals("OUTER"))throw new IllegalStateException("late caller after successful Query");return r;}));
            assertEquals(0,failure.getSuppressed().length,()->"failure log unexpectedly failed: "+Arrays.toString(failure.getSuppressed()));}
        finally{if(stage.equals("BODY_CLAIM"))jdbc.execute("ALTER TABLE dcc_controlled_file_source_ownership DROP CONSTRAINT c_test_body_fail");if(stage.equals("CHECKOUT_CAS"))jdbc.execute("ALTER TABLE dcc_controlled_file_checkout DROP CONSTRAINT c_test_checkout_fail");if(stage.equals("RELATION"))jdbc.execute("ALTER TABLE dcc_controlled_file_related_file DROP CONSTRAINT c_test_relation_fail");}
        assertEquals(1,count("dcc_controlled_file"));assertEquals(1,count("infra_file"));assertEquals(0,count("dcc_controlled_file_source_ownership"));assertEquals(1,count("dcc_application_round_link"));assertEquals(1,count("dcc_project_application_attributes"));assertEquals(1,bytes.size());assertNotNull(checkouts.selectActiveByMasterIdForRead(1L,10L));assertEquals(99L,files.selectById(20L).getCheckedOutBy());assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='SUCCESS'",Integer.class)); // SUCCESS means actual business commit, including late outer rollback.
        if (!stage.equals("OUTER") && !stage.equals("CANDIDATE")) {
            var failed=jdbc.queryForMap("SELECT * FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='FAILED'");
            assertEquals(20L,((Number)failed.get("controlled_file_id")).longValue());assertEquals("A/1",failed.get("file_version_no"));
            assertEquals(99L,((Number)failed.get("user_id")).longValue());assertEquals(1L,((Number)failed.get("tenant_id")).longValue());
            assertEquals("LIFECYCLE",failed.get("purpose"));assertNotNull(failed.get("failure_code"));assertNotNull(failed.get("reason"));
        }
    }
    @Test void lifecycleSuccessCommitsWithActualTargetAndFailedReplayDoesNotAddSuccess(){
        initial();checkout(20L);var req=edit("atomic audit");long target=tx().execute(s->query.checkinControlledFile(99L,20L,req)).getId();
        var committed=jdbc.queryForMap("SELECT * FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='SUCCESS'");
        assertEquals(target,((Number)committed.get("controlled_file_id")).longValue());assertEquals("A/1-1",committed.get("file_version_no"));
        assertEquals(99L,((Number)committed.get("user_id")).longValue());assertNull(committed.get("failure_code"));
        assertThrows(IllegalStateException.class,()->tx().execute(s->{query.checkinControlledFile(99L,20L,req);throw new IllegalStateException("late replay outer failure");}));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='SUCCESS'",Integer.class));
        assertEquals(target,tx().execute(s->query.checkinControlledFile(99L,20L,req)).getId());
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='SUCCESS'",Integer.class));
        assertEquals(2,count("dcc_controlled_file"));assertEquals(2,count("dcc_application_round_link"));assertEquals(2,count("dcc_project_application_attributes"));assertEquals(2,bytes.size());
    }
    @Test void successLogDatabaseFailureRollsBackCheckinAndKeepsAccurateSourceFailure(){
        initial();checkout(20L);jdbc.execute("ALTER TABLE dcc_controlled_file_access_log ADD CONSTRAINT c_la_success_fail CHECK (action_type <> 'CHECKIN' OR result <> 'SUCCESS')");
        try{assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->tx().execute(s->query.checkinControlledFile(99L,20L,edit("audit insert fails"))));}
        finally{jdbc.execute("ALTER TABLE dcc_controlled_file_access_log DROP CONSTRAINT c_la_success_fail");}
        assertEquals(1,count("dcc_controlled_file"));assertEquals(1,count("infra_file"));assertEquals(0,count("dcc_controlled_file_source_ownership"));assertEquals(1,count("dcc_application_round_link"));assertEquals(1,count("dcc_project_application_attributes"));assertEquals(1,bytes.size());
        assertNotNull(checkouts.selectActiveByMasterIdForRead(1L,10L));assertEquals(99L,files.selectById(20L).getCheckedOutBy());
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='SUCCESS'",Integer.class));
        var failed=jdbc.queryForMap("SELECT * FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN' AND result='FAILED'");
        assertEquals(20L,((Number)failed.get("controlled_file_id")).longValue());assertEquals("A/1",failed.get("file_version_no"));assertEquals(99L,((Number)failed.get("user_id")).longValue());
        assertEquals("DataIntegrityViolationException",failed.get("failure_code"));assertTrue(failed.get("reason").toString().contains("c_la_success_fail"));
    }
    @Test void failedAttemptLogDatabaseFailureRemainsVisibleWithOriginalBusinessFailure(){
        initial();checkout(20L);jdbc.execute("ALTER TABLE dcc_controlled_file_access_log ADD CONSTRAINT c_la_failure_fail CHECK (action_type <> 'CHECKIN')");
        try{var req=edit("invalid");req.setRemark(null);
            var failure=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->tx().execute(s->query.checkinControlledFile(99L,20L,req)));
            assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_CHECKIN_REQUEST_INVALID.getCode(),failure.getCode());
            assertEquals(1,failure.getSuppressed().length);assertInstanceOf(org.springframework.dao.DataIntegrityViolationException.class,failure.getSuppressed()[0]);
        }finally{jdbc.execute("ALTER TABLE dcc_controlled_file_access_log DROP CONSTRAINT c_la_failure_fail");}
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_access_log WHERE action_type='CHECKIN'",Integer.class));
        assertEquals(1,count("dcc_controlled_file"));assertEquals(1,count("dcc_application_round_link"));assertEquals(1,count("dcc_project_application_attributes"));assertNotNull(checkouts.selectActiveByMasterIdForRead(1L,10L));
    }
    @Test void realProjectLockMustPrecedeMasterAndFileAcrossTwoConnections() throws Exception {initial();checkout(20L);
        var requested=new CountDownLatch(1);var held=new CountDownLatch(1);var release=new CountDownLatch(1);var executor=Executors.newFixedThreadPool(2);
        doAnswer(c->{if(Thread.currentThread().getName().contains("C-checkin"))requested.countDown();return sql.selectOne(DccProjectCodeMapper.class.getName()+".selectByIdForUpdate",Map.of("id",c.getArgument(0)));}).when(projects).selectByIdForUpdate(5L);
        try{
            var owner=executor.submit(()->{TenantContextHolder.setTenantId(1L);try{tx().executeWithoutResult(s->{projects.selectByIdForUpdate(5L);held.countDown();await(release);masters.selectByIdForUpdate(10L);files.selectByIdAndTenantForUpdate(1L,20L);});}finally{TenantContextHolder.clear();}});
            assertTrue(held.await(5,TimeUnit.SECONDS));var edit=executor.submit(()->{Thread.currentThread().setName("C-checkin-lock");TenantContextHolder.setTenantId(1L);try{return tx().execute(s->query.checkinControlledFile(99L,20L,edit("lock")));}finally{TenantContextHolder.clear();}});
            assertTrue(requested.await(5,TimeUnit.SECONDS));release.countDown();owner.get(8,TimeUnit.SECONDS);assertNotNull(edit.get(8,TimeUnit.SECONDS));
        }finally{release.countDown();executor.shutdownNow();}
    }
    static void await(CountDownLatch latch){try{if(!latch.await(8,TimeUnit.SECONDS))throw new IllegalStateException("lock latch timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
    @Test void checkinHoldingProjectSerializesActualBSavedDraftOnAnotherConnection() throws Exception {
        initial();checkout(20L);var projectHeld=new CountDownLatch(1);var release=new CountDownLatch(1);var bRequested=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        doAnswer(c->{String thread=Thread.currentThread().getName();if(thread.equals("B-save-lock"))bRequested.countDown();
            var value=sql.selectOne(DccProjectCodeMapper.class.getName()+".selectByIdForUpdate",Map.of("id",c.getArgument(0)));
            if(thread.equals("C-first-lock") && projectHeld.getCount()>0){projectHeld.countDown();await(release);}return value;
        }).when(projects).selectByIdForUpdate(5L);
        try{
            var c=pool.submit(()->{Thread.currentThread().setName("C-first-lock");TenantContextHolder.setTenantId(1L);try{return tx().execute(s->query.checkinControlledFile(99L,20L,edit("serial"))).getId();}finally{TenantContextHolder.clear();}});
            assertTrue(projectHeld.await(5,TimeUnit.SECONDS));var b=pool.submit(()->{Thread.currentThread().setName("B-save-lock");TenantContextHolder.setTenantId(1L);try{tx().executeWithoutResult(s->snapshots.saveReservedDraft(99L,5L,"UPLOAD",20L,attrs("MADSAP")));}finally{TenantContextHolder.clear();}});
            assertTrue(bRequested.await(5,TimeUnit.SECONDS));release.countDown();long target=c.get(8,TimeUnit.SECONDS);b.get(8,TimeUnit.SECONDS);
            assertEquals(ce,attributes.readValue(snapshots.readReservedDraft(99L,5L,"UPLOAD",target).getActualAttributesJson()));assertEquals(attrs("MADSAP"),attributes.readValue(snapshots.readReservedDraft(99L,5L,"UPLOAD",20L).getActualAttributesJson()));
        }finally{release.countDown();pool.shutdownNow();}
    }
    @Test void realCheckinStartsFreshOwnerApprovalFactsAndPreservesTheSourceSnapshot() {
        initial();
        jdbc.update("UPDATE dcc_controlled_file SET file_owner_user_id=99,file_owner_username_snapshot='old-owner',file_owner_nickname_snapshot='原负责人',file_owner_signature_id=50,file_owner_approval_task_id='old-task',file_owner_process_instance_id='old-bpm',file_owner_selected_time=? WHERE id=20",LocalDateTime.of(2026,10,1,8,0));
        long next=checkin(20L,"fresh owner facts");var saved=files.selectById(next);
        assertNull(saved.getFileOwnerUserId());assertNull(saved.getFileOwnerUsernameSnapshot());assertNull(saved.getFileOwnerNicknameSnapshot());
        assertNull(saved.getFileOwnerSignatureId());assertNull(saved.getFileOwnerApprovalTaskId());assertNull(saved.getFileOwnerProcessInstanceId());assertNull(saved.getFileOwnerSelectedTime());
        var prior=files.selectById(20L);assertEquals(50L,prior.getFileOwnerSignatureId());assertEquals("原负责人",prior.getFileOwnerNicknameSnapshot());assertEquals("old-bpm",prior.getFileOwnerProcessInstanceId());
        assertEquals(LocalDateTime.of(2026,10,1,8,0),prior.getFileOwnerSelectedTime());
    }

    /** A21 fixture: no selected attachment is an explicit read/ready empty list. */
    private static DccControlledFileCheckinReqVO a21ExplicitCheckinRequest() {
        var input = new DccControlledFileCheckinReqVO();
        input.setNeedTraining(false);
        input.setAttachmentUploadTickets(java.util.List.of());
        return input;
    }

    /** Explicit no-ordinary-attachments port for this suite's existing body/round fixtures. */
    private static DccControlledFileAttachmentService a21EmptyAttachmentPort() {
        var port=mock(DccControlledFileAttachmentService.class);
        when(port.readOrdinaryAttachmentManifest(anyLong(),anyLong())).thenAnswer(call->{
            Long fileId=call.getArgument(1);var facts=java.util.List.<DccControlledFileAttachmentService.OrdinaryAttachmentFact>of();
            String canonical=cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(java.util.Arrays.asList(
                    "DCC_ORDINARY_ATTACHMENT_MANIFEST_V1",TenantContextHolder.getRequiredTenantId(),fileId,facts));
            return new DccControlledFileAttachmentService.OrdinaryAttachmentManifest(facts,cn.hutool.crypto.digest.DigestUtil.sha256Hex(canonical));
        });
        return port;
    }

    private DccControlledFileSubmitIterationReqVO a29ExpectedServerManifest(Long selected,DccControlledFileSubmitIterationReqVO input) {
        var attachmentPort=(DccControlledFileAttachmentService)ReflectionTestUtils.getField(query,"attachmentService");
        var manifest=tx().execute(status->attachmentPort.readOrdinaryAttachmentManifest(99L,selected));
        input.setExpectedOrdinaryAttachmentIds(manifest.attachmentIds());input.setExpectedOrdinaryAttachmentManifestHash(manifest.payloadHash());
        return input;
    }

    private static void a21WireCurrentReadProjection(DccControlledFileQueryServiceImpl query) {
        var guard=new DccControlledFileDetailAuthorizationGuard();
        for(var field:guard.getClass().getDeclaredFields()) if(field.getAnnotation(jakarta.annotation.Resource.class)!=null)
            ReflectionTestUtils.setField(guard,field.getName(),mock(field.getType()));
        ReflectionTestUtils.setField(guard,"assignmentScopeService",ReflectionTestUtils.getField(query,"assignmentScopeService"));
        ReflectionTestUtils.setField(query,"detailAuthorizationGuard",guard);
        ReflectionTestUtils.setField(query,"downloadPolicyService",new cn.iocoder.yudao.module.dcc.service.download.DccDownloadPolicyService());
    }
}
