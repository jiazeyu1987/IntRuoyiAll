package cn.iocoder.yudao.module.dcc.service.file;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class DccLifecycleHandoverServiceTest {
 private DccLifecycleHandoverService fixture(boolean duplicate) {
  cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
  var service=new DccLifecycleHandoverService();
  var file=new DccControlledFileDO(); file.setId(10L); file.setMasterId(20L); file.setRequesterId(99L);
  file.setProcessDefinitionKey(DccExternalFileReviewServiceImpl.BPM_PROCESS_DEFINITION_KEY); file.setProcessInstanceId("process"); file.setFileNumber("EXT-TEST"); file.setStatus("PENDING_MATRIX_REVIEW");
  var task=mock(Task.class); when(task.getId()).thenReturn("task"); when(task.getProcessInstanceId()).thenReturn("process");
  when(task.getAssignee()).thenReturn("3"); when(task.getTaskDefinitionKey()).thenReturn("MATRIX_REVIEW");
  var tasks=mock(org.flowable.engine.TaskService.class); var query=mock(org.flowable.task.api.TaskQuery.class,RETURNS_SELF);
  when(tasks.createTaskQuery()).thenReturn(query); when(query.singleResult()).thenReturn(task);
  var files=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper.class);
  when(files.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(file);
  when(files.selectByIdAndTenantForUpdate(1L,10L)).thenReturn(file);
  var masters=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper.class);
  when(masters.selectByIdForUpdate(20L)).thenReturn(new cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO());
  var routes=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileRouteSnapshotMapper.class);
  when(routes.selectListByControlledFileId(10L)).thenReturn(java.util.List.of(
   cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileRouteSnapshotDO.builder().id(30L).stageCode("MATRIX_REVIEW")
    .candidateSourceType("USER").candidateSourceId(3L).candidateSourceIds(duplicate?"3,7":"3,9").resolvedUserIds(duplicate?"3,7":"3,9").build()));
  when(routes.updateById(any(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileRouteSnapshotDO.class))).thenReturn(1);
  var users=mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
  when(users.getUser(7L)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO().setId(7L).setTenantId(1L).setStatus(0).setPostIds(java.util.Set.of()).setNickname("recipient"));
  var runtime=mock(org.flowable.engine.RuntimeService.class);
  when(runtime.getVariable(eq("process"),anyString())).thenReturn(java.util.Map.of("MATRIX_REVIEW",java.util.List.of(3L,9L)));
  var signatures=mock(DccSignatureVerificationService.class);
  var rows=mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper.class);
  when(rows.selectListByControlledFileId(10L)).thenReturn(java.util.List.of());
  java.util.Map<String,Object> dependencies=new java.util.HashMap<>();
  dependencies.put("taskService",tasks); dependencies.put("runtimeService",runtime); dependencies.put("files",files); dependencies.put("masters",masters);
  dependencies.put("routes",routes); dependencies.put("users",users); dependencies.put("signatures",signatures); dependencies.put("signatureRows",rows);
  dependencies.put("signoffs",mock(DccWorkflowSignoffAssignmentService.class)); dependencies.put("readiness",mock(DccControlledFileRouteReadinessService.class));
  dependencies.put("ledger",mock(cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi.class));
  dependencies.put("assignees",mock(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileTaskAssigneeSnapshotMapper.class));
  dependencies.forEach((name,value)->org.springframework.test.util.ReflectionTestUtils.setField(service,name,value));
  return service;
 }
 private cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccLifecycleHandoverReqVO request() {
  var req=new cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccLifecycleHandoverReqVO();
  req.setId("task"); req.setPreviousAssigneeUserId(3L); req.setAssigneeUserId(7L); req.setLifecycleDocumentType("RESIGNATION");
  req.setLifecycleDocumentNo("TEST-HANDOVER"); req.setReason("test"); req.setPassword("test-credential"); return req;
 }
 @Test void userWithoutSystemPostsCanReceiveSignedHandoverWithoutApprovingOrChangingDepartmentObligation() {
  try {
   var service=fixture(false); service.handover(88L,request());
   var signatures=(DccSignatureVerificationService)org.springframework.test.util.ReflectionTestUtils.getField(service,"signatures");
   verify(signatures).verifyPasswordAndCreateWorkflowSignature(eq(88L),eq(10L),eq("task"),eq("process"),eq("MATRIX_REVIEW"),eq("TRANSFER"),eq("test-credential"),anyString());
   var routes=(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileRouteSnapshotMapper)org.springframework.test.util.ReflectionTestUtils.getField(service,"routes");
   verify(routes).updateById(argThat((cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileRouteSnapshotDO row)->"7,9".equals(row.getResolvedUserIds())&&"7,9".equals(row.getCandidateSourceIds())&&Long.valueOf(7).equals(row.getCandidateSourceId())));
   var runtime=(org.flowable.engine.RuntimeService)org.springframework.test.util.ReflectionTestUtils.getField(service,"runtimeService");
   for(var variable:java.util.List.of("PROCESS_START_USER_SELECT_ASSIGNEES","PROCESS_APPROVE_USER_SELECT_ASSIGNEES"))
    verify(runtime).setVariable("process",variable,java.util.Map.of("MATRIX_REVIEW",java.util.List.of(7L,9L)));
   var tasks=(org.flowable.engine.TaskService)org.springframework.test.util.ReflectionTestUtils.getField(service,"taskService");
   verify(tasks).setAssignee("task","7"); verify(tasks,never()).complete(anyString());
   verifyNoInteractions(org.springframework.test.util.ReflectionTestUtils.getField(service,"signoffs"),org.springframework.test.util.ReflectionTestUtils.getField(service,"assignees"));
   var ledger=(cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi)org.springframework.test.util.ReflectionTestUtils.getField(service,"ledger");
   verify(ledger).validateAndLock(3L,7L,"RESIGNATION","TEST-HANDOVER");
   verify(ledger).record(argThat(row->"DCC_TASK".equals(row.getSourceType())&&Long.valueOf(88).equals(row.getActorId())&&Long.valueOf(7).equals(row.getRecipientId())));
   var files=(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper)org.springframework.test.util.ReflectionTestUtils.getField(service,"files");
   verify(files,never()).updateById(any(DccControlledFileDO.class));
  } finally {cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
 }
 @Test void nativeSupervisorAndApprovalHandoverUsesTaskQualificationWhileLegacyKeepsMenuQualification() {
  try {
   for(var key:java.util.List.of(DccControlledFileProcessDefinitionKeys.UPLOAD,DccControlledFileProcessDefinitionKeys.REVISION))
    for(var stage:java.util.List.of("SUPERVISOR_REVIEW","MATRIX_APPROVAL")) {
     var service=fixture(false);
     var files=(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper)org.springframework.test.util.ReflectionTestUtils.getField(service,"files");
     var file=files.selectByIdAndTenantForUpdate(1L,10L);file.setProcessDefinitionKey(key);file.setStatus("PENDING_"+stage);
     var tasks=(org.flowable.engine.TaskService)org.springframework.test.util.ReflectionTestUtils.getField(service,"taskService");
     var task=tasks.createTaskQuery().singleResult();when(task.getTaskDefinitionKey()).thenReturn(stage);
     var routes=(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileRouteSnapshotMapper)org.springframework.test.util.ReflectionTestUtils.getField(service,"routes");
     var route=routes.selectListByControlledFileId(10L).get(0);route.setStageCode(stage);
     var readiness=(DccControlledFileRouteReadinessService)org.springframework.test.util.ReflectionTestUtils.getField(service,"readiness");
     doThrow(new IllegalStateException("recipient has no menu role")).when(readiness).requireReadyParticipants(anyString(),anyList());
     service.handover(88L,request());
     verify(readiness).requireReadyTaskParticipants(stage,java.util.List.of(7L));
     verify(readiness,never()).requireReadyParticipants(anyString(),anyList());
     verify(tasks).setAssignee("task","7");verify(tasks,never()).complete(anyString());
     var wrong=request();wrong.setPreviousAssigneeUserId(4L);
     assertThrows(IllegalStateException.class,()->service.handover(88L,wrong));
    }
   var legacy=fixture(false);
   var readiness=(DccControlledFileRouteReadinessService)org.springframework.test.util.ReflectionTestUtils.getField(legacy,"readiness");
   doThrow(new IllegalStateException("recipient has no menu role")).when(readiness).requireReadyParticipants(anyString(),anyList());
   assertThrows(IllegalStateException.class,()->legacy.handover(88L,request()));
   verify(readiness).requireReadyParticipants("MATRIX_REVIEW",java.util.List.of(7L));
   verify(readiness,never()).requireReadyTaskParticipants(anyString(),anyList());
  } finally {cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
 }
 @Test void duplicateUserRecipientIsRejectedBeforeAdministratorSigns() {
  try {
   var service=fixture(true);
   assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.handover(88L,request()));
   verifyNoInteractions(org.springframework.test.util.ReflectionTestUtils.getField(service,"signatures"),org.springframework.test.util.ReflectionTestUtils.getField(service,"runtimeService"));
   var ledger=(cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi)org.springframework.test.util.ReflectionTestUtils.getField(service,"ledger");
   verify(ledger,never()).record(any());
  } finally {cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
 }

 @Test void nativeUserMatrixSnapshotCannotBypassDepartmentObligation() {
  try {
   var service=fixture(false);
   var files=(cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper)org.springframework.test.util.ReflectionTestUtils.getField(service,"files");
   var file=files.selectByIdAndTenantForUpdate(1L,10L); file.setProcessDefinitionKey(DccControlledFileProcessDefinitionKeys.UPLOAD);
   assertThrows(IllegalStateException.class,()->service.handover(88L,request()));
   verifyNoInteractions(org.springframework.test.util.ReflectionTestUtils.getField(service,"signatures"),org.springframework.test.util.ReflectionTestUtils.getField(service,"signoffs"));
  } finally {cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();}
 }
 @Test void userCandidateCannotReceiveSecondParallelResponsibility() {
  assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->DccLifecycleHandoverService.requireDistinctRecipient("3,7",7L));
  assertDoesNotThrow(()->DccLifecycleHandoverService.requireDistinctRecipient("3,7",9L));
 } @Test void pendingDelegationCannotBeTransferred() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_MATRIX_APPROVAL");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("MATRIX_APPROVAL");
  when(task.getDelegationState()).thenReturn(org.flowable.task.api.DelegationState.PENDING);
  assertEquals("任务正在委派，请先完成委派处理",DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void onlySelectedDepartmentObligationChanges() {
  assertEquals("3,7,9",DccLifecycleHandoverService.replaceAt("3,3,9",3L,7L,1));
  assertThrows(IllegalStateException.class,()->DccLifecycleHandoverService.replaceAt("3,9",3L,7L,1));
 }
 @Test void preservesSeparateDepartmentObligations() {
  assertEquals("7,7,9",DccLifecycleHandoverService.replace("3,3,9",3L,7L));
 }
 @Test void failsWhenOriginalPersonMissingRatherThanInventingMembership() {
  assertThrows(IllegalStateException.class,()->DccLifecycleHandoverService.replace("9",3L,7L));
 }
 @Test void completedStageCannotBeTransferred() {
  var file=new DccControlledFileDO(); file.setStatus("APPROVED");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("MATRIX_APPROVAL");
  assertNotNull(DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void externalDocumentControlReviewIsSupported() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_DOC_CONTROL_REVIEW");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("DOC_CONTROL_REVIEW");
  assertNull(DccLifecycleHandoverService.blocker(file,task));
 }
 @Test void runtimeSnapshotKeepsUnrelatedPeople() {
  assertEquals(java.util.List.of(7L,9L),DccLifecycleHandoverService.replaceMembers(java.util.List.of(3L,9L),3L,7L));
 }
 @Test void reworkIsNotAnApprovalHandover() {
  var file=new DccControlledFileDO(); file.setStatus("PENDING_APPLICANT_REWORK");
  var task=mock(Task.class); when(task.getTaskDefinitionKey()).thenReturn("APPLICANT_REWORK");
  assertNotNull(DccLifecycleHandoverService.blocker(file,task));
 }
}
