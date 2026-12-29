package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.*;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Actual ordinary Workflow entry, H2 matrix/attributes/routes and registered full definition.
 * Organizational/current-account/readiness permissions and approval-center ownership are isolated external ports. */
class DccNativeUploadSupervisorWorkflowTest extends DccNewActionBaselinePreparationDatabaseTest {
    org.springframework.beans.factory.ObjectProvider<DccDirectSupervisorSource> supervisorProvider;
    DccDirectSupervisorSource organization;
    DccControlledFileApprovalRouteAssigneeResolver nativeResolver;
    String publicId;
    DccElectronicSignatureManagementServiceImpl nativeVerifier;
    DccWorkflowSignoffAssignmentService signoff;
    Runnable beforeDocumentApproval=()->{};
    byte[] nativeSourceContent;
    String nativeUploadModelPath(){return "IntRuoyiBackend/config/dcc-workflow-v6/upload.bpmn20.xml";}
    @BeforeEach void nativeSources(TestInfo info)throws Exception{
        if(!DccNativeUploadSupervisorWorkflowTest.class.isAssignableFrom(info.getTestMethod().orElseThrow().getDeclaringClass()))return;
        var builtin=mock(DccBuiltinWorkflowService.class);
        when(builtin.require(anyString())).thenAnswer(c->definitions.getActiveProcessDefinition(c.getArgument(0)));
        wire(contracts,"builtinWorkflows",builtin);
        cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.setLoginUser(new cn.iocoder.yudao.framework.security.core.LoginUser().setId(99L).setTenantId(1L).setUserType(2),new org.springframework.mock.web.MockHttpServletRequest());
        jdbc.update("UPDATE dcc_category_approval_route_node SET candidate_source_type='USER',candidate_source_ids='99',subject_type='USER' WHERE route_id=31 AND stage_type='DOC_CONTROL'");
        Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.isRegularFile(root.resolve("AGENTS.md")))root=root.getParent();publicId=deploy(Files.readString(root.resolve(nativeUploadModelPath())));
        when(definitions.getActiveProcessDefinition(DccControlledFileProcessDefinitionKeys.UPLOAD)).thenAnswer(c->engine.getRepositoryService().createProcessDefinitionQuery().processDefinitionId(publicId).singleResult());
        var users=mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);when(users.getUser(anyLong())).thenAnswer(c->new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(c.getArgument(0)).setTenantId(1L).setStatus(0).setPostIds(Set.of()).setUsername("native-actor").setNickname("正式节点候选"));when(users.getUserList(any())).thenAnswer(c->c.<Collection<Long>>getArgument(0).stream().map(users::getUser).toList());var departments=mock(cn.iocoder.yudao.module.system.api.dept.DeptApi.class);when(departments.getDeptList(any())).thenReturn(List.of(new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO().setId(51L).setName("正式会签部门").setStatus(0).setLeaderUserId(99L)));
        supervisorProvider=mock(org.springframework.beans.factory.ObjectProvider.class);organization=mock(DccDirectSupervisorSource.class);when(supervisorProvider.getIfAvailable()).thenReturn(organization);when(organization.require(any())).thenAnswer(c->{var context=c.<DccDirectSupervisorSource.Context>getArgument(0);return new DccDirectSupervisorSource.Evidence(context.tenantId(),context.requesterId(),88L,"ISOLATED_FORMAL_ORGANIZATION","native-actor-99","v1");});
        nativeResolver=new DccControlledFileApprovalRouteAssigneeResolver();wire(nativeResolver,"adminUserApi",users,"deptApi",departments,"nativeSupervisors",supervisorProvider,"nativeSourceTokens",tokens);
        var ready=new DccControlledFileRouteReadinessService();var permissionsPort=mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);when(permissionsPort.hasAnyPermissions(anyLong(),any(String[].class))).thenReturn(true);var authorization=mock(DccElectronicSignatureAuthorizationService.class);when(authorization.getAuthorizationMap(any())).thenAnswer(c->{var result=new HashMap<Long,Boolean>();c.<Collection<Long>>getArgument(0).forEach(id->result.put(id,true));return result;});var images=mock(DccElectronicSignatureImageService.class);when(images.requireActiveSnapshot(anyLong())).thenReturn(DccElectronicSignatureImageSnapshot.builder().imageId(10L).fileId(10L).verifiedStatus("VALID").build());wire(ready,"adminUserApi",users,"permissionApi",permissionsPort,"signatureAuthorizationService",authorization,"signatureImageService",images);
        var attachmentRows=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileAttachmentMapper.class);
        when(attachmentRows.selectListByControlledFileId(anyLong())).thenReturn(List.of());
        var attachmentService=new DccControlledFileAttachmentServiceImpl();
        wire(attachmentService,"attachmentMapper",attachmentRows,"controlledFileMapper",files,"users",users,
                "permissionSupport",permissions,"projectAccessService",access,
                "assignmentScopeService",ReflectionTestUtils.getField(workflow,"assignmentScopeService"));
        wire(workflow,"attachmentService",attachmentService);
        wire(workflow,"approvalRouteAssigneeResolver",nativeResolver,"routeReadinessService",ready,"adminUserApi",users,"deptApi",departments,"approvalMatrixTokens",tokens);jdbc.update("UPDATE dcc_controlled_file SET prepared_workflow_contract=?,prepared_process_definition_id=?,prepared_definition_digest=?,draft_approval_matrix_json=? WHERE id=20",DccApplicationExecutionContractService.PUBLIC_V2,publicId,DccLifecycleEffectiveContractResolver.definitionDigest(engine.getRepositoryService().getBpmnModel(publicId)),matrixSources.read(2L).canonical());
    }
    @AfterEach void clearNativeAuthentication(){org.springframework.security.core.context.SecurityContextHolder.clearContext();}
    @AfterEach void clearTaskNativeProcesses(){if(engine!=null)for(var process:engine.getRuntimeService().createProcessInstanceQuery().list())if("20".equals(process.getBusinessKey())||files.selectById(Long.valueOf(process.getBusinessKey()))!=null)engine.getRuntimeService().deleteProcessInstance(process.getId(),"task-owned native IC31 cleanup");}
    DccControlledFileRoutePreviewReqVO nativePreview(){var req=new DccControlledFileRoutePreviewReqVO();req.setCategoryId(2L);req.setDccProjectCodeId(5L);req.setActionType("NEW");req.setApplicationContextKey("ordinary-native-20");req.setExecutionContract(DccApplicationExecutionContractService.PUBLIC_V2);req.setExpectedProcessDefinitionId(publicId);req.setExpectedDefinitionDigest(files.selectById(20L).getPreparedDefinitionDigest());req.setSelectedSignoffDepartmentIds(List.of(51L));return req;}
    @Test void ordinaryPublicPreviewWithoutSystemPostsUsesAuthoritativeSourceAndReturnsEveryNode(){
        var before=files.selectById(20L);var result=tx().execute(s->workflow.previewRoute(99L,nativePreview()));assertTrue(result.getReady());assertEquals(List.of("SUPERVISOR_REVIEW","MATRIX_REVIEW","MATRIX_APPROVAL","DOC_CONTROL_REVIEW"),result.getNodes().stream().map(r->r.getStageCode()).toList());assertEquals(List.of(88L),result.getNodes().get(0).getResolvedUserIds());assertNotNull(result.getSupervisorSourceDigest());assertNotNull(result.getSupervisorSourceToken());assertTrue(result.getBlockers().isEmpty());assertEquals(before,files.selectById(20L));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());assertEquals(0L,routeSnapshots.selectCount(null));
    }
    @Test void absentProviderIsAccuratePreviewNotReadyAndDoesNotCreateSnapshotsOrBpm(){
        when(supervisorProvider.getIfAvailable()).thenReturn(null);var result=tx().execute(s->workflow.previewRoute(99L,nativePreview()));assertFalse(result.getReady());assertTrue(result.getBlockers().stream().anyMatch(r->"DIRECT_SUPERVISOR_SOURCE_NOT_CONFIGURED".equals(r.getReasonCode())));assertNull(result.getSupervisorSourceDigest());assertNull(result.getSupervisorSourceToken());assertEquals(0L,routeSnapshots.selectCount(null));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());
    }
    void actualNativeSubmissionPorts()throws Exception{
        engine.close();var candidates=mock(cn.iocoder.yudao.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker.class);when(candidates.calculateUserListByTask(any())).thenAnswer(c->{var execution=c.<org.flowable.engine.delegate.DelegateExecution>getArgument(0);var start=(Map<String,List<Long>>)execution.getVariable("PROCESS_START_USER_SELECT_ASSIGNEES");var approve=(Map<String,List<Long>>)execution.getVariable("PROCESS_APPROVE_USER_SELECT_ASSIGNEES");var ids=start.get(execution.getCurrentActivityId());if(ids==null)ids=approve.get(execution.getCurrentActivityId());assertNotNull(ids);return ids;});when(candidates.calculateUsersByTask(any())).thenAnswer(c->new LinkedHashSet<>(candidates.calculateUserListByTask(c.getArgument(0))));var behavior=new cn.iocoder.yudao.module.bpm.framework.flowable.core.behavior.BpmActivityBehaviorFactory();behavior.setTaskCandidateInvoker(candidates);var config=new org.flowable.spring.SpringProcessEngineConfiguration();config.setDataSource(jdbc.getDataSource());config.setTransactionManager(transactions);config.setDatabaseSchemaUpdate("true");config.setAsyncExecutorActivate(false);config.setDisableIdmEngine(true);config.setActivityBehaviorFactory(behavior);jdbc.execute("SET MODE LEGACY");try{engine=config.buildProcessEngine();}finally{jdbc.execute("SET MODE MYSQL");}
        Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.isRegularFile(root.resolve("AGENTS.md")))root=root.getParent();publicId=deploy(Files.readString(root.resolve(nativeUploadModelPath())));jdbc.update("UPDATE dcc_controlled_file SET prepared_process_definition_id=?,prepared_definition_digest=? WHERE id=20",publicId,DccLifecycleEffectiveContractResolver.definitionDigest(engine.getRepositoryService().getBpmnModel(publicId)));
        var info=new cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO();when(definitions.getProcessDefinitionInfo(anyString())).thenReturn(info);when(definitions.canUserStartProcessDefinition(info,99L)).thenReturn(true);var starter=spy(new cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl());wire(starter,"runtimeService",engine.getRuntimeService(),"historyService",engine.getHistoryService(),"processDefinitionService",definitions,"adminUserApi",ReflectionTestUtils.getField(workflow,"adminUserApi"));doReturn(new cn.iocoder.yudao.module.bpm.controller.admin.task.vo.instance.BpmApprovalDetailRespVO().setActivityNodes(new ArrayList<>())).when(starter).getApprovalDetail(eq(99L),any());var api=new cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApiImpl();wire(api,"processInstanceService",starter);
        wire(starter,"approvalProcessOwnershipService",mock(cn.iocoder.yudao.module.bpm.approval.service.ownership.ApprovalProcessOwnershipService.class));
        var bound=new DccBoundWorkflowContractResolver();wire(bound,"definitions",definitions,"processes",starter,"rounds",rounds,"attributes",attributeRows,"routes",routeSnapshots,"nativeSourceTokens",tokens);wire(contracts,"boundContracts",bound);
        wire(workflow,"bpmProcessInstanceApi",api,"routeSnapshotMapper",routeSnapshots,"taskAssigneeSnapshotMapper",sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper.class),"checkoutMapper",sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileCheckoutMapper.class),"publicUploadPlacementService",mock(cn.iocoder.yudao.module.dcc.service.file.DccPublicUploadPlacementService.class),"platformAdapter",mock(DccControlledContentAdapter.class));
    }
    <T> T sqlMapper(Class<T> type){var template=cn.hutool.extra.spring.SpringUtil.getBean(org.mybatis.spring.SqlSessionTemplate.class);return template.getMapper(type);}
    private DccWorkflowSigningFixture signatureFixture;

    @AfterEach void releaseSignatureFixture() {
        if (signatureFixture != null) signatureFixture.close();
    }

    void signedNativePorts()throws Exception{
        try(var pdf=new org.apache.pdfbox.pdmodel.PDDocument();var out=new java.io.ByteArrayOutputStream()){pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());pdf.save(out);nativeSourceContent=out.toByteArray();}
        var users=(cn.iocoder.yudao.module.system.api.user.AdminUserApi)ReflectionTestUtils.getField(workflow,"adminUserApi");var storage=mock(cn.iocoder.yudao.module.infra.service.file.FileService.class);when(storage.getFile(100L)).thenReturn(cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO.builder().id(100L).configId(1L).path("ic31-native-source.pdf").build());when(storage.getFileContent(1L,"ic31-native-source.pdf")).thenReturn(nativeSourceContent);var props=new DccSignatureEvidenceProperties();props.setHmacSecret("ic31-native-real-DCC-HMAC");props.setKeyVersion("ic31-test-key");var evidence=new DccControlledFileSignatureEvidenceServiceImpl();wire(evidence,"controlledFileMapper",files,"fileService",storage,"signatureEvidenceProperties",props);
        var accounts=mock(cn.iocoder.yudao.module.system.service.user.AdminUserService.class);when(accounts.getUser(anyLong())).thenAnswer(c->cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO.builder().id(c.getArgument(0)).username("signer-"+c.getArgument(0)).nickname("正式签名账号").signatureCredentialType("PASSWORD").postIds(Set.of()).build());var posts=mock(cn.iocoder.yudao.module.system.service.dept.PostService.class);var post=new cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO();post.setId(10L);post.setName("QA");when(posts.getPostList(any())).thenReturn(List.of(post));var permissions=mock(cn.iocoder.yudao.module.system.service.permission.PermissionService.class);when(permissions.getUserRoleIdListByUserId(any())).thenAnswer(c->Long.valueOf(100L).equals(c.getArgument(0))?Set.of():Set.of(10L));var roles=mock(cn.iocoder.yudao.module.system.service.permission.RoleService.class);var role=new cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO();role.setId(10L);role.setName("文控");when(roles.getRoleList(any())).thenAnswer(c->c.<Collection<Long>>getArgument(0).isEmpty()?List.of():List.of(role));var images=mock(DccElectronicSignatureImageService.class);when(images.requireSigningSnapshot(any())).thenReturn(DccElectronicSignatureImageSnapshot.builder().imageId(10L).versionNo(1).fileId(101L).fileUrl("workflow-sign.png").sha256("a".repeat(64)).contentType("image/png").fileSize(10L).imageStatus("ACTIVE").verifiedStatus("VALID").build());when(images.verifySignatureSnapshot(any(DccControlledFileSignatureDO.class))).thenReturn(DccElectronicSignatureImageSnapshot.builder().content(new byte[]{1}).build());
        signatureFixture = new DccWorkflowSigningFixture(jdbc, cn.hutool.extra.spring.SpringUtil.getBean(org.mybatis.spring.SqlSessionTemplate.class),
                accounts, images, evidence, true);
        var signing=new DccSignatureVerificationServiceImpl();var rows=sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper.class);wire(signing,"adminUserService",accounts,"postService",posts,"permissionService",permissions,"roleService",roles,"signatureImageService",images,"signatureEvidenceService",evidence,"signatureQueryService",signatureFixture.query,"electronicSignatureAuthorizationService",mock(DccElectronicSignatureAuthorizationService.class),"electronicSignatureService",signatureFixture.signatures);nativeVerifier=new DccElectronicSignatureManagementServiceImpl();wire(nativeVerifier,"signatureQueryService",signatureFixture.query,"signatureMapper",rows,"controlledFileMapper",files,"signatureEvidenceProperties",props,"fileService",storage,"signatureImageService",images);
        var taskReads=spy(new cn.iocoder.yudao.module.bpm.service.task.BpmTaskServiceImpl());wire(taskReads,"taskService",engine.getTaskService(),"historyService",engine.getHistoryService());doAnswer(c->{var request=c.<cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmTaskApproveReqVO>getArgument(1);var task=taskReads.validateTask(c.getArgument(0),request.getId());engine.getTaskService().setVariableLocal(task.getId(),"TASK_STATUS",2);engine.getRuntimeService().setVariable(task.getProcessInstanceId(),"PROCESS_LAST_APPROVER_USER_ID",c.getArgument(0));engine.getTaskService().complete(task.getId());return null;}).when(taskReads).approveTask(any(),any());
        var relationFiles=new cn.iocoder.yudao.module.dcc.service.file.relations.DccLatestControlledFileResolverImpl();wire(relationFiles,"fileMapper",files,"masterMapper",masters,"jdbc",jdbc);var stage=new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStageSnapshotService(new cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStore(jdbc,mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class)),new cn.iocoder.yudao.module.dcc.dal.mysql.file.DccRelationStageSnapshotMapper(jdbc),mock(DccControlledFileQueryService.class),relationFiles,mock(cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationAccessPolicy.class));wire(stage,"rounds",rounds);Path root=Path.of("").toAbsolutePath();while(root!=null&&!Files.isRegularFile(root.resolve("AGENTS.md")))root=root.getParent();var event=java.util.regex.Pattern.compile("CREATE TABLE IF NOT EXISTS dcc_relation_controlled_event \\(.*?\\) ENGINE=InnoDB;",java.util.regex.Pattern.DOTALL).matcher(Files.readString(root.resolve("IntRuoyiBackend/sql/mysql/20260930_dcc_d_relations.sql")));assertTrue(event.find());jdbc.execute(event.group().replace(" ENGINE=InnoDB;",";"));
        signoff=new DccWorkflowSignoffAssignmentService();wire(signoff,"remediationService",mock(cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationRemediationService.class));wire(signoff,"deptApi",ReflectionTestUtils.getField(workflow,"deptApi"),"fileMapper",files,"masterMapper",masters,"snapshotMapper",sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper.class),"bpmTaskService",taskReads,"definitions",definitions,"taskService",engine.getTaskService(),"runtimeService",engine.getRuntimeService(),"adminUserApi",users,"readinessService",ReflectionTestUtils.getField(workflow,"routeReadinessService"),"signatureService",signing,"signatureMapper",rows,"relationStageService",stage,"rounds",rounds);var owner=new DccApprovalFileOwnerSelectionService();wire(owner,"users",users,"files",files,"signatures",rows);var lifecycle=new DccControlledFileLifecycleService();var effective=new DccLifecycleEffectiveContractResolver();wire(effective,"boundContracts",ReflectionTestUtils.getField(contracts,"boundContracts"));var datePolicy=new DccWorkflowDatePolicy();datePolicy.setZoneId("Asia/Shanghai");wire(lifecycle,"controlledFileMapper",files,"masterMapper",masters,"effectiveContractResolver",effective,"datePolicy",datePolicy,"versionPolicy",DccControlledFileVersionPolicy.defaultPolicy(),"approvalSignatureMapper",rows,"signatureManagementService",nativeVerifier);
        var stateAudit=new DccWorkflowFileStateAudit();wire(stateAudit,"jdbcTemplate",jdbc,"auditService",mock(cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService.class));wire(lifecycle,"bpmTaskService",taskReads,"jdbcTemplate",jdbc,"fileStateAudit",stateAudit,"eventPublisher",mock(org.springframework.context.ApplicationEventPublisher.class));
        wire(workflow,"bpmTaskService",taskReads,"signatureVerificationService",signing,"signoffAssignmentService",signoff,"fileOwnerSelection",owner,"runtimeService",engine.getRuntimeService(),"permissionApi",mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class),"lifecycleService",lifecycle);var permissionApi=(cn.iocoder.yudao.module.system.api.permission.PermissionApi)ReflectionTestUtils.getField(workflow,"permissionApi");when(permissionApi.hasAnyPermissions(anyLong(),any(String[].class))).thenAnswer(c->Arrays.stream(c.<String[]>getArgument(1)).noneMatch(p->p.equals("dcc:controlled-file:review")||p.equals("dcc:controlled-file:approve")));
    }
    void nativeLogin(Long actor){cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.setLoginUser(new cn.iocoder.yudao.framework.security.core.LoginUser().setId(actor).setTenantId(1L).setUserType(2),new org.springframework.mock.web.MockHttpServletRequest());}
    @Test void realPreviewSubmissionSupervisorAndLaterNativeStagesEachRequireIndependentHmac()throws Exception{
        actualNativeSubmissionPorts();signedNativePorts();var p=nativePreview();p.setControlledFileId(20L);var preview=tx().execute(s->workflow.previewRoute(99L,p));tx().executeWithoutResult(s->workflow.submitWorkingIteration(99L,20L,nativeSubmitRequest(preview)));String bpm=files.selectById(20L).getProcessInstanceId();var supervisor=engine.getTaskService().createTaskQuery().processInstanceId(bpm).singleResult();nativeLogin(88L);var command=new DccControlledFileApproveTaskReqVO();command.setTaskId(supervisor.getId());command.setPassword("isolated-native-password");command.setReason("正式主管本轮独立签名通过");tx().executeWithoutResult(s->workflow.approveTask(88L,20L,command));assertEquals("PENDING_MATRIX_REVIEW",files.selectById(20L).getStatus());var review=engine.getTaskService().createTaskQuery().processInstanceId(bpm).includeTaskLocalVariables().singleResult();nativeLogin(99L);command.setTaskId(review.getId());command.setReason("实际会签本轮签名");assertThrows(RuntimeException.class,()->tx().execute(s->workflow.approveTask(99L,20L,command)));var assign=new DccSignoffAssignmentReqVO();assign.setTaskId(review.getId());assign.setAssigneeUserIds(java.util.List.of(99L));assign.setPassword("isolated-native-password");assign.setReason("负责人本轮独立指派本人");tx().executeWithoutResult(s->signoff.assign(99L,20L,assign));tx().executeWithoutResult(s->workflow.approveTask(99L,20L,command));var approval=engine.getTaskService().createTaskQuery().processInstanceId(bpm).singleResult();command.setTaskId(approval.getId());command.setReason("批准独立签名并选择负责人");tx().executeWithoutResult(s->workflow.approveTask(99L,20L,command));assertEquals("PENDING_DOC_CONTROL_REVIEW",files.selectById(20L).getStatus());var signatures=sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper.class).selectListByControlledFileId(20L);assertEquals(4,signatures.size());assertEquals(Set.of("SUPERVISOR_REVIEW_APPROVE","MATRIX_REVIEW_ASSIGN","MATRIX_REVIEW_APPROVE","MATRIX_APPROVAL_APPROVE"),signatures.stream().map(DccControlledFileSignatureDO::getMeaningCode).collect(java.util.stream.Collectors.toSet()));signatures.forEach(signature->assertEquals("VALID",nativeVerifier.verifySignatureEvidence(signature.getId()).getVerificationStatus()));assertEquals(88L,signatures.stream().filter(signature->"SUPERVISOR_REVIEW_APPROVE".equals(signature.getMeaningCode())).findFirst().orElseThrow().getActorId());assertEquals(99L,files.selectById(20L).getFileOwnerUserId());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_relation_stage_snapshot WHERE process_instance_id=?",Integer.class,bpm));beforeDocumentApproval.run();var doc=engine.getTaskService().createTaskQuery().processInstanceId(bpm).singleResult();command.setTaskId(doc.getId());command.setFileOwnerUserId(null);command.setReason("Document control independent signature");tx().executeWithoutResult(s->workflow.approveTask(99L,20L,command));var completed=sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper.class).selectListByControlledFileId(20L);assertEquals(5,completed.size());completed.forEach(signature->assertEquals("VALID",nativeVerifier.verifySignatureEvidence(signature.getId()).getVerificationStatus()));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());var contract=contracts.resolveBoundExecution(files.selectById(20L));DccFrozenApprovalSignatures.requireComplete(files.selectById(20L),routeSnapshots.selectListByControlledFileId(20L),completed,sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper.class).selectListByControlledFileId(20L),contract);
    }
    DccControlledFileSubmitIterationReqVO nativeSubmitRequest(DccControlledFileRouteReadinessRespVO preview){var request=new DccControlledFileSubmitIterationReqVO();request.setIdempotencyKey("IC31-INITIAL-SUBMIT");request.setRevisionChangeType("INITIAL");request.setNeedTraining(false);request.setEffectiveMode("AFTER_STANDARDIZATION_SIGNATURE");request.setSelectedSignoffDepartmentIds(List.of(51L));request.setSelectedDistributionDepartmentIds(List.of());request.setProjectAttributes(actual);request.setExecutionContract(DccApplicationExecutionContractService.PUBLIC_V2);request.setExpectedProcessDefinitionId(publicId);request.setExpectedDefinitionDigest(files.selectById(20L).getPreparedDefinitionDigest());request.setApplicationContextKey("ordinary-native-20");request.setExpectedApprovalRouteId(preview.getRouteId());request.setExpectedApprovalRouteVersionNo(preview.getRouteVersionNo());request.setExpectedApprovalMatrixDigest(preview.getMatrixDigest());request.setApprovalMatrixBaselineToken(preview.getApprovalMatrixBaselineToken());request.setExpectedSupervisorSourceDigest(preview.getSupervisorSourceDigest());request.setSupervisorSourceToken(preview.getSupervisorSourceToken());var attachments=(DccControlledFileAttachmentServiceImpl)ReflectionTestUtils.getField(workflow,"attachmentService");var manifest=tx().execute(s0->attachments.readOrdinaryAttachmentManifest(99L,20L));request.setExpectedOrdinaryAttachmentIds(manifest.attachmentIds());request.setExpectedOrdinaryAttachmentManifestHash(manifest.payloadHash());return request;}
    @Test void ordinaryWorkingSubmissionFreezesRealSupervisorProofStartsExactBpmAndReplayIgnoresTodaySource()throws Exception{
        actualNativeSubmissionPorts();var p=nativePreview();p.setControlledFileId(20L);var preview=tx().execute(s->workflow.previewRoute(99L,p));assertTrue(preview.getReady());var request=nativeSubmitRequest(preview);var sourceBefore=jdbc.queryForList("SELECT * FROM dcc_project_application_attributes");Long result=tx().execute(s->workflow.submitWorkingIteration(99L,20L,request));assertEquals(20L,result);var file=files.selectById(20L);assertEquals("PENDING_SUPERVISOR_REVIEW",file.getStatus());assertNotNull(file.getProcessInstanceId());var task=engine.getTaskService().createTaskQuery().processInstanceId(file.getProcessInstanceId()).singleResult();assertEquals("SUPERVISOR_REVIEW",task.getTaskDefinitionKey());assertEquals("88",task.getAssignee());assertEquals(publicId,task.getProcessDefinitionId());var snapshots=routeSnapshots.selectListByControlledFileId(20L);assertEquals(4,snapshots.size());var runtime=JsonUtils.parseObject(snapshots.get(0).getRuntimeApprovalNodesJson(),Map.class);assertTrue(runtime.containsKey("nativeSupervisorSource"));assertEquals(1,rounds.require("UPLOAD",20L,file.getProcessInstanceId()));assertTrue(attributeRows.find("UPLOAD",20L,1).getSubmitted());
        var frozen=jdbc.queryForList("SELECT * FROM dcc_controlled_file_route_snapshot");when(supervisorProvider.getIfAvailable()).thenReturn(null);clearInvocations(organization);assertEquals(Long.valueOf(20L),tx().execute(s->workflow.submitWorkingIteration(99L,20L,request)));assertEquals(frozen,jdbc.queryForList("SELECT * FROM dcc_controlled_file_route_snapshot"));verifyNoInteractions(organization);assertEquals(1,engine.getRuntimeService().createProcessInstanceQuery().count());
        var reader=new cn.iocoder.yudao.module.bpm.service.task.BpmProcessInstanceServiceImpl();wire(reader,"runtimeService",engine.getRuntimeService(),"historyService",engine.getHistoryService());var bound=new DccBoundWorkflowContractResolver();wire(bound,"definitions",definitions,"processes",reader,"rounds",rounds,"attributes",attributeRows,"routes",routeSnapshots);if(Arrays.stream(bound.getClass().getDeclaredFields()).anyMatch(f->f.getName().equals("nativeSourceTokens")))wire(bound,"nativeSourceTokens",tokens);var summary=new DccApplicationRoundSummary();summary.setControlledFileId(20L);summary.setApplicationType("UPLOAD");summary.setAttributeRound(1);summary.setBpmRound(file.getProcessInstanceId());assertEquals(DccBoundWorkflowContractResolver.RoundContractStatus.READY,bound.resolveRoundFlowContract(file,summary).status());var changed=JsonUtils.parseObject(snapshots.get(0).getRuntimeApprovalNodesJson(),Map.class);((Map<String,Object>)changed.get("nativeSupervisorSource")).put("sourceDigest","f".repeat(64));jdbc.update("UPDATE dcc_controlled_file_route_snapshot SET runtime_approval_nodes_json=? WHERE controlled_file_id=20",JsonUtils.toJsonString(changed));assertThrows(IllegalArgumentException.class,()->bound.resolveRoundFlowContract(file,summary));
    }
    @Test void changedPreviewSourceRejectsWorkingSubmissionAndAllEarlierUpdatesRollBack()throws Exception{
        actualNativeSubmissionPorts();var p=nativePreview();p.setControlledFileId(20L);var preview=tx().execute(s->workflow.previewRoute(99L,p));var request=nativeSubmitRequest(preview);var before=files.selectById(20L);var attrs=attributeRows.find("UPLOAD",20L,1);doReturn(new DccDirectSupervisorSource.Evidence(1L,99L,89L,"ISOLATED_FORMAL_ORGANIZATION","native-actor-99","v2")).when(organization).require(any());assertThrows(IllegalArgumentException.class,()->tx().execute(s->workflow.submitWorkingIteration(99L,20L,request)));assertEquals(before,files.selectById(20L));assertEquals(attrs,attributeRows.find("UPLOAD",20L,1));assertEquals(0L,routeSnapshots.selectCount(null));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());
    }
    @Test void missingProviderAndMalformedProofCannotSubmitPublicWorkingDraft()throws Exception{
        actualNativeSubmissionPorts();var p=nativePreview();p.setControlledFileId(20L);var preview=tx().execute(s->workflow.previewRoute(99L,p));var request=nativeSubmitRequest(preview);var before=files.selectById(20L);var saved=attributeRows.find("UPLOAD",20L,1);when(supervisorProvider.getIfAvailable()).thenReturn(null);assertThrows(DccControlledFileApprovalRouteAssigneeResolver.NativeSupervisorNotReadyException.class,()->tx().execute(s->workflow.submitWorkingIteration(99L,20L,request)));assertEquals(before,files.selectById(20L));assertEquals(saved,attributeRows.find("UPLOAD",20L,1));assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());when(supervisorProvider.getIfAvailable()).thenReturn(organization);request.setSupervisorSourceToken("forged-source-token");assertThrows(IllegalArgumentException.class,()->tx().execute(s->workflow.submitWorkingIteration(99L,20L,request)));assertEquals(before,files.selectById(20L));assertEquals(0L,routeSnapshots.selectCount(null));
    }
    @Test void ordinaryDirectNewUploadUsesSamePreviewProofAndActualInsertSnapshotFreezeAndExactBpm()throws Exception{
        var directories=mock(cn.iocoder.yudao.module.dcc.dal.mysql.directory.DccFileDirectoryMapper.class);when(directories.selectById(3L)).thenReturn(cn.iocoder.yudao.module.dcc.dal.dataobject.directory.DccFileDirectoryDO.builder().id(3L).active(true).name("SOP").build());when(directories.selectEnabledList()).thenReturn(List.of(cn.iocoder.yudao.module.dcc.dal.dataobject.directory.DccFileDirectoryDO.builder().id(3L).active(true).name("SOP").build()));wire(workflow,"directoryMapper",directories);
        actualNativeSubmissionPorts();when(permissions.hasUploadProjectCategory(99L,5L,2L)).thenReturn(true);when(permissions.hasCategoryPermission(2L,99L,cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.UPLOAD)).thenReturn(true);var taxonomy=mock(cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyAdminService.class);var path=new cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyPath(6L,"1","2","3",null,null);when(taxonomy.resolveActivePath(6L)).thenReturn(path);when(taxonomy.listActiveDescendantIds(6L)).thenReturn(List.of(6L));when(taxonomy.listActiveDescendantPaths(6L)).thenReturn(List.of(path));when(taxonomy.resolveActiveCategoryId(6L)).thenReturn(2L);var physical=mock(cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper.class);when(physical.selectById(101L)).thenReturn(cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO.builder().id(101L).name("NativeNew.pdf").type("application/pdf").size(8L).build());var bodyPort=mock(DccControlledFileSourceOwnershipService.class);when(bodyPort.prepareSubmissionSource(101L,false)).thenReturn(new DccControlledFilePreparedSource(101L,101L,"a".repeat(64),false));var tickets=mock(cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketService.class);when(tickets.resolveForBinding(any())).thenReturn(new cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketBoundFile("native-test-ticket",101L,"NativeNew.pdf","application/pdf",8L));
        wire(workflow,"fileTypeTaxonomyAdminService",taxonomy,"fileMapper",physical,"sourceOwnershipService",bodyPort,"uploadTicketService",tickets,"revisionService",new DccControlledFileRevisionServiceImpl(),"submitMutex",new DccControlledFileSubmitMutex(),"nameClaimService",mock(DccControlledFileNameClaimService.class));jdbc.update("UPDATE dcc_project_code SET project_code='IC31-PROJECT' WHERE id=5");var placement=mock(DccPublicUploadPlacementService.class);when(placement.create(eq(99L),any(DccControlledFileSubmitReqVO.class),any(java.util.function.Function.class))).thenAnswer(c->{var request=c.<DccControlledFileSubmitReqVO>getArgument(1);return c.<java.util.function.Function<DccDerivedUploadStorage,Long>>getArgument(2).apply(new DccDerivedUploadStorage(1L,99L,5L,500L,2L,1L,3L,3L,false));});wire(workflow,"publicUploadPlacementService",placement);
        Path root=Path.of("").toAbsolutePath();
        while(root!=null&&!Files.isRegularFile(root.resolve("AGENTS.md")))root=root.getParent();
        publicId=deploy(Files.readString(root.resolve(nativeUploadModelPath())));
        var p=nativePreview();p.setApplicationContextKey("direct-native-NEW");
        var preview=tx().execute(s->workflow.previewRoute(99L,p));
        assertTrue(preview.getReady(),()->String.valueOf(preview.getBlockers()));
        assertNotNull(preview.getSupervisorSourceToken());
        var request=new DccControlledFileSubmitReqVO();
        request.setIdempotencyKey("IC31-DIRECT-NEW");request.setCategoryId(2L);request.setDccProjectCodeId(5L);
        request.setProjectFolderId(500L);request.setProjectFolderChangeReason("真实选定项目目录");
        request.setFileTypeTaxonomyId(6L);request.setFileName("NativeNew");request.setFileNumber("NEW-31");
        request.setVersionNo("A/1");request.setChangeType("NEW");request.setProcessType("CONTROLLED_FILE");
        request.setNeedTraining(false);request.setEffectiveMode("AFTER_STANDARDIZATION_SIGNATURE");
        request.setSelectedSignoffDepartmentIds(List.of(51L));request.setSelectedDistributionDepartmentIds(List.of());
        request.setProjectAttributes(actual);request.setOriginalUploadTicket("native-test-ticket");
        request.setSessionId(DccSourceUploadSession.scope(DccSourceUploadSession.newUploadPrefix(5L,6L,"NativeNew"),"ic31-direct"));
        request.setApplicationContextKey("direct-native-NEW");request.setExecutionContract(preview.getExecutionContract());
        request.setExpectedProcessDefinitionId(preview.getPreparedProcessDefinitionId());
        request.setExpectedDefinitionDigest(preview.getPreparedDefinitionDigest());
        request.setExpectedApprovalRouteId(preview.getRouteId());request.setExpectedApprovalRouteVersionNo(preview.getRouteVersionNo());
        request.setExpectedApprovalMatrixDigest(preview.getMatrixDigest());request.setApprovalMatrixBaselineToken(preview.getApprovalMatrixBaselineToken());
        request.setExpectedSupervisorSourceDigest(preview.getSupervisorSourceDigest());request.setSupervisorSourceToken(preview.getSupervisorSourceToken());
        Long created=tx().execute(s->workflow.submitControlledFile(99L,request));
        assertNotEquals(20L,created);var file=files.selectById(created);
        assertEquals("PENDING_SUPERVISOR_REVIEW",file.getStatus());
        assertEquals(publicId,engine.getRuntimeService().createProcessInstanceQuery().processInstanceId(file.getProcessInstanceId()).singleResult().getProcessDefinitionId());
        assertEquals("88",engine.getTaskService().createTaskQuery().processInstanceId(file.getProcessInstanceId()).singleResult().getAssignee());
        assertEquals(4,routeSnapshots.selectListByControlledFileId(created).size());
        assertTrue(attributeRows.find("UPLOAD",created,1).getSubmitted());
        assertEquals(actual,attributes.readValue(attributeRows.find("UPLOAD",created,1).getActualAttributesJson()));
        assertEquals(1,rounds.require("UPLOAD",created,file.getProcessInstanceId()));
        verify(organization,atLeastOnce()).require(new DccDirectSupervisorSource.Context(1L,99L,null,5L,"UPLOAD"));
    }
    @Test void rejectedNativeSourcePreviewRetainsOldMatrixAndCreatesNewSupervisorExpectation()throws Exception{
        actualNativeSubmissionPorts();var p=nativePreview();p.setControlledFileId(20L);var preview=tx().execute(s->workflow.previewRoute(99L,p));tx().executeWithoutResult(s->workflow.submitWorkingIteration(99L,20L,nativeSubmitRequest(preview)));var old=files.selectById(20L);engine.getRuntimeService().deleteProcessInstance(old.getProcessInstanceId(),"task-owned formal rejected source");jdbc.update("UPDATE dcc_controlled_file SET status='REJECTED' WHERE id=20");var snapshotsBefore=routeSnapshots.selectListByControlledFileId(20L);var target=new DccControlledFileDO();org.springframework.beans.BeanUtils.copyProperties(files.selectById(20L),target);target.setId(21L);target.setVersionNo("A/2");target.setStatus("WORKING");target.setProcessInstanceId(null);target.setReworkPredecessorControlledFileId(20L);target.setSubmitIdempotencyKey(null);target.setSubmitPayloadHash(null);target.setSubmittedTime(null);files.insert(target);tx().executeWithoutResult(s->{int number=rounds.reserveDraft(5L,"UPLOAD",21L);attributes.beginDraft(99L,5L,"UPLOAD",21L,number);});currentMatrix(2);jdbc.update("UPDATE dcc_category_approval_route_node SET candidate_source_type='USER',candidate_source_ids='99',subject_type='USER' WHERE route_id=32 AND stage_type='DOC_CONTROL'");doReturn(new DccDirectSupervisorSource.Evidence(1L,99L,89L,"ISOLATED_FORMAL_ORGANIZATION","native-actor-99","v2")).when(organization).require(any());p.setControlledFileId(21L);p.setApplicationContextKey("native-new-round-21");var result=tx().execute(s->workflow.previewRoute(99L,p));assertTrue(result.getReady());assertEquals(31L,result.getMatrixBefore().getRouteId());assertEquals(31L,result.getMatrixAfter().getRouteId());assertFalse(result.getMatrixChangeRequired());assertEquals(List.of(89L),result.getNodes().get(0).getResolvedUserIds());assertNotEquals(preview.getSupervisorSourceDigest(),result.getSupervisorSourceDigest());assertEquals(snapshotsBefore,routeSnapshots.selectListByControlledFileId(20L));
    }

    private org.flowable.task.api.Task prepareMultipleSignoff() throws Exception {
        actualNativeSubmissionPorts(); signedNativePorts();
        var users=(cn.iocoder.yudao.module.system.api.user.AdminUserApi)ReflectionTestUtils.getField(workflow,"adminUserApi");
        when(users.getUser(anyLong())).thenAnswer(c->new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                .setId(c.getArgument(0)).setTenantId(1L).setDeptId(51L).setStatus(0).setPostIds(Set.of())
                .setUsername("signer-"+c.getArgument(0)).setNickname("Signer "+c.getArgument(0)));
        var departments = (cn.iocoder.yudao.module.system.api.dept.DeptApi)
                ReflectionTestUtils.getField(workflow, "deptApi");
        when(departments.getChildDeptList(51L)).thenReturn(List.of(
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO()
                        .setId(52L).setParentId(51L).setLeaderUserId(100L).setStatus(0),
                new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO()
                        .setId(53L).setParentId(51L).setLeaderUserId(101L).setStatus(0)));
        var expander=new DccSignoffTaskExpander();
        wire(expander,"runtimeService",engine.getRuntimeService(),"taskService",engine.getTaskService());
        wire(signoff,"taskExpander",expander);
        wire(signoff,"remediationService",mock(cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationRemediationService.class));
        var p=nativePreview();p.setControlledFileId(20L);
        var preview=tx().execute(s->workflow.previewRoute(99L,p));
        var submission=nativeSubmitRequest(preview);
        var rows=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileAttachmentMapper.class);
        when(rows.selectListByControlledFileId(anyLong())).thenReturn(List.of());
        var attachments=new DccControlledFileAttachmentServiceImpl();
        wire(attachments,"attachmentMapper",rows,"controlledFileMapper",files,"users",users,
                "permissionSupport",permissions,"projectAccessService",access,
                "assignmentScopeService",ReflectionTestUtils.getField(workflow,"assignmentScopeService"));
        wire(workflow,"attachmentService",attachments);
        var manifest=tx().execute(s0->attachments.readOrdinaryAttachmentManifest(99L,20L));
        submission.setExpectedOrdinaryAttachmentIds(manifest.attachmentIds());
        submission.setExpectedOrdinaryAttachmentManifestHash(manifest.payloadHash());
        tx().executeWithoutResult(s->workflow.submitWorkingIteration(99L,20L,submission));
        var supervisor=engine.getTaskService().createTaskQuery().processInstanceId(files.selectById(20L).getProcessInstanceId()).singleResult();
        approveMultipleSignoffTask(88L,supervisor.getId(),null);
        return engine.getTaskService().createTaskQuery().processInstanceId(files.selectById(20L).getProcessInstanceId()).includeTaskLocalVariables().singleResult();
    }
    private void approveMultipleSignoffTask(long actor,String taskId,Long owner) {
        nativeLogin(actor);var request=new DccControlledFileApproveTaskReqVO();request.setTaskId(taskId);
        request.setPassword("isolated-native-password");request.setReason("Independent signed decision");request.setFileOwnerUserId(owner);
        tx().executeWithoutResult(s->workflow.approveTask(actor,20L,request));
    }
    private DccSignoffAssignmentReqVO multipleSignoffRequest(String taskId) {
        var request=new DccSignoffAssignmentReqVO();request.setTaskId(taskId);request.setAssigneeUserIds(List.of(101L,99L,100L));
        request.setPassword("isolated-native-password");request.setReason("Self and two colleagues");return request;
    }
    @Test void peopleWithoutReviewOrApproveMenusSignIndependentlyBeforeApprovalAndDocumentControl() throws Exception {
        var readiness=(DccControlledFileRouteReadinessService)ReflectionTestUtils.getField(workflow,"routeReadinessService");
        var readinessPermissions=(cn.iocoder.yudao.module.system.api.permission.PermissionApi)ReflectionTestUtils.getField(readiness,"permissionApi");
        when(readinessPermissions.hasAnyPermissions(anyLong(),any(String[].class))).thenReturn(false);
        // Keep external account/signature services isolated; all workflow authorization decisions remain real.
        var original=prepareMultipleSignoff();nativeLogin(99L);
        var invalid = multipleSignoffRequest(original.getId());
        invalid.setAssigneeUserIds(List.of(99L, 102L));
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> tx().executeWithoutResult(s -> signoff.assign(99L, 20L, invalid)));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM dcc_file_signature_fact WHERE controlled_file_id=20", Integer.class));
        tx().executeWithoutResult(s->signoff.assign(99L,20L,multipleSignoffRequest(original.getId())));
        var snapshots=sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper.class);
        var members=DccSignoffMembers.read(snapshots.selectListByControlledFileId(20L).stream()
                .filter(row->"MATRIX_REVIEW".equals(row.getStageCode())).findFirst().orElseThrow());
        assertEquals(List.of(99L,100L,101L),members.stream().map(DccSignoffMembers.Member::userId).toList());
        assertThrows(RuntimeException.class,()->approveMultipleSignoffTask(100L,original.getId(),null));
        approveMultipleSignoffTask(100L,members.get(1).taskId(),null);
        approveMultipleSignoffTask(99L,members.get(0).taskId(),null);
        assertEquals("PENDING_MATRIX_REVIEW",files.selectById(20L).getStatus());
        assertEquals(0,engine.getTaskService().createTaskQuery().taskDefinitionKey("MATRIX_APPROVAL").count());
        approveMultipleSignoffTask(101L,members.get(2).taskId(),null);
        var approval=engine.getTaskService().createTaskQuery().singleResult();assertEquals("MATRIX_APPROVAL",approval.getTaskDefinitionKey());
        jdbc.update("UPDATE ACT_RU_TASK SET TENANT_ID_='2' WHERE ID_=?",approval.getId());
        assertThrows(RuntimeException.class,()->approveMultipleSignoffTask(99L,approval.getId(),null));
        jdbc.update("UPDATE ACT_RU_TASK SET TENANT_ID_='1' WHERE ID_=?",approval.getId());
        assertThrows(RuntimeException.class,()->approveMultipleSignoffTask(100L,approval.getId(),null));
        approveMultipleSignoffTask(99L,approval.getId(),null);
        assertThrows(RuntimeException.class,()->approveMultipleSignoffTask(99L,approval.getId(),null));
        var doc=engine.getTaskService().createTaskQuery().singleResult();assertEquals("DOC_CONTROL_REVIEW",doc.getTaskDefinitionKey());
        approveMultipleSignoffTask(99L,doc.getId(),null);
        var signed=sqlMapper(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper.class).selectListByControlledFileId(20L);
        assertEquals(7,signed.size());
        signed.forEach(row->assertNull(row.getActorPostNamesSnapshot()));
        assertTrue(signed.stream().anyMatch(row->Long.valueOf(100L).equals(row.getActorId())));
        signed.stream().filter(row->Long.valueOf(100L).equals(row.getActorId()))
                .forEach(row->assertTrue(row.getActorRoleNamesSnapshot()==null||row.getActorRoleNamesSnapshot().isBlank()));
        signed.stream().filter(row->!Long.valueOf(100L).equals(row.getActorId()))
                .forEach(row->assertTrue(row.getActorRoleNamesSnapshot().contains("文控")));
        signed.forEach(row->assertEquals("VALID",nativeVerifier.verifySignatureEvidence(row.getId()).getVerificationStatus()));
        DccFrozenApprovalSignatures.requireComplete(files.selectById(20L),routeSnapshots.selectListByControlledFileId(20L),
                signed,snapshots.selectListByControlledFileId(20L),contracts.resolveBoundExecution(files.selectById(20L)));
        assertEquals(0,engine.getRuntimeService().createProcessInstanceQuery().count());
    }
    @Test void failedMultipleTaskExpansionRollsBackTasksSignaturesAndDepartmentAssignment() throws Exception {
        var original=prepareMultipleSignoff();nativeLogin(99L);
        var actual=(DccSignoffTaskExpander)ReflectionTestUtils.getField(signoff,"taskExpander");
        var failing=spy(actual);
        doAnswer(c->{c.callRealMethod();throw new IllegalStateException("Late expansion failure");})
                .when(failing).expand(any(),anyString(),anyList());
        wire(signoff,"taskExpander",failing);
        assertThrows(IllegalStateException.class,()->tx().executeWithoutResult(s->signoff.assign(99L,20L,multipleSignoffRequest(original.getId()))));
        assertEquals(1,engine.getTaskService().createTaskQuery().taskDefinitionKey("MATRIX_REVIEW").count());
        assertEquals("99",engine.getTaskService().createTaskQuery().taskId(original.getId()).singleResult().getAssignee());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_file_signature_fact WHERE controlled_file_id=20",Integer.class));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_task_assignee_snapshot WHERE controlled_file_id=20 AND assignment_signature_id IS NOT NULL",Integer.class));
        wire(signoff,"taskExpander",actual);
        tx().executeWithoutResult(s->signoff.assign(99L,20L,multipleSignoffRequest(original.getId())));
        assertEquals(3,engine.getTaskService().createTaskQuery().taskDefinitionKey("MATRIX_REVIEW").count());
    }
}
