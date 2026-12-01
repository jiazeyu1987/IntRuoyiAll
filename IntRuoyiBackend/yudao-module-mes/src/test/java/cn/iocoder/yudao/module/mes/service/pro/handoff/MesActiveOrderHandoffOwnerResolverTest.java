package cn.iocoder.yudao.module.mes.service.pro.handoff;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamLeaderScopeMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MesActiveOrderHandoffOwnerResolverTest {
 MesActiveOrderHandoffOwnerResolver service;AdminUserMapper users;PermissionApi permissions;MesProcessPoolTeamLeaderScopeMapper scopes;MesProductionSignatureEvidenceService evidence;ElectronicSignatureQueryService signatures;MesPqcInspectionTaskMapper pqcTasks;
 @BeforeEach void setup(){TenantContextHolder.setTenantId(1L);service=new MesActiveOrderHandoffOwnerResolver();users=mock(AdminUserMapper.class);permissions=mock(PermissionApi.class);scopes=mock(MesProcessPoolTeamLeaderScopeMapper.class);evidence=mock(MesProductionSignatureEvidenceService.class);signatures=mock(ElectronicSignatureQueryService.class);pqcTasks=mock(MesPqcInspectionTaskMapper.class);for(var e:Map.of("users",users,"permissions",permissions,"scopes",scopes,"productionEvidence",evidence,"signatureQuery",signatures,"pqcTasks",pqcTasks).entrySet())ReflectionTestUtils.setField(service,e.getKey(),e.getValue());cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture.wire(service,signatures,1L);}
 @AfterEach void clear(){TenantContextHolder.clear();}
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"PRODUCTION","PQC"})
 void historicalSignerSurvivesExpiredCreateGrantWhileNewHandlingStillRequiresIt(String kind) {
  var user=AdminUserDO.builder().id(kind.equals("PRODUCTION")?342L:344L).status(0).build();user.setTenantId(1L);
  when(users.selectById(user.getId())).thenReturn(user);
  MesProProcessPoolEventDO event;
  if(kind.equals("PRODUCTION")){event=production("SYSTEM_USER");bind(event,"SYSTEM_USER");}
  else {
   event=pqcEvent().setSignatureId(902L).setSignatureUserId(344L)
           .setSignatureSnapshot("{\"performedBy\":{\"actorType\":\"SYSTEM_USER\",\"actorId\":\"344\"}}");
   when(pqcTasks.selectById(55L)).thenReturn(pqcTask());
   var reader=mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionSignatureIdentityReader.class);
   ReflectionTestUtils.setField(service,"signatureIdentities",reader);
   when(reader.read(902L,176L,413L,"PQC_SUBMIT")).thenReturn(
           new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignatureId(902L));
  }
  assertEquals(user.getId(),service.originalActor(event));
  verifyNoInteractions(permissions);
  assertThrows(RuntimeException.class,()->service.user(user.getId(),"mes:pro-feedback:create"));
  user.setStatus(1);assertThrows(RuntimeException.class,()->service.originalActor(event));
  user.setStatus(0);user.setTenantId(2L);assertThrows(RuntimeException.class,()->service.originalActor(event));
 }

 @Test void formalLeaderSelfSubmissionHasTheSameUniqueEmployeeResponsibility(){var e=pqcEvent().setActualEmployeeId(343L);when(pqcTasks.selectById(55L)).thenReturn(pqcTask());when(scopes.selectActiveScopesByLeaderType("PQC")).thenReturn(List.of(scope(343L,"EMPLOYEE",null)));allowUser(343L,"mes:pro-process-pool-team-leader:review");assertEquals(343L,service.pqcLeader(e));}
 @Test void unsignedPqcEventCannotImpersonateItsFormalEmployeeOrLeader(){var e=pqcEvent().setSignatureUserId(344L);assertThrows(RuntimeException.class,()->service.originalActor(e));verifyNoInteractions(pqcTasks,scopes,users,permissions,signatures);}
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
 void ambiguousEmployeeOrLeaderSelfResponsibilityCannotResolveReview(boolean self){var e=pqcEvent().setActualEmployeeId(self?343L:344L);when(pqcTasks.selectById(55L)).thenReturn(pqcTask());var other=scope(349L,"EMPLOYEE",null).setEmployeeUserId(self?343L:344L);when(scopes.selectActiveScopesByLeaderType("PQC")).thenReturn(List.of(scope(343L,"EMPLOYEE",null),other));assertThrows(RuntimeException.class,()->service.pqcLeader(e));verifyNoInteractions(users,permissions);}
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"disabledScope","foreignScope","wrongType","wrongLeaderType","noScope","disabledLeader","foreignLeader","missingReviewGrant"})
 void onlyCurrentEnabledFormalPqcPersonnelCanOwnReview(String defect){var e=pqcEvent();when(pqcTasks.selectById(55L)).thenReturn(pqcTask());var row=scope(343L,"EMPLOYEE",null);var account=allowUser(343L,"mes:pro-process-pool-team-leader:review");switch(defect){case "disabledScope"->row.setEnabled(false);case "foreignScope"->row.setTenantId(2L);case "wrongType"->row.setScopeType("PROCESS");case "wrongLeaderType"->row.setLeaderType("PRODUCTION");case "disabledLeader"->account.setStatus(1);case "foreignLeader"->account.setTenantId(2L);case "missingReviewGrant"->when(permissions.hasAnyPermissions(343L,"mes:pro-process-pool-team-leader:review")).thenReturn(false);case "noScope"->{}default->throw new IllegalArgumentException(defect);}when(scopes.selectActiveScopesByLeaderType("PQC")).thenReturn("noScope".equals(defect)?List.of():List.of(row));assertThrows(RuntimeException.class,()->service.pqcLeader(e));}



 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"eventType","eventTenant","mesIdentity","sourceType","missingTask","taskId","taskTenant","taskStatus","taskCycle","workOrder","route","qaProcess","submittedEvent","routeProcess","process"})
 void inconsistentFormalPqcSourceCannotResolveAnyLeader(String defect){
  var e=pqcEvent();var task=pqcTask();when(pqcTasks.selectById(55L)).thenReturn(task);
  switch(defect){
   case "eventType" -> e.setEventType("PRODUCTION_SUBMIT");
   case "eventTenant" -> e.setTenantId(2L);
   case "mesIdentity" -> e.setProcessId(15L).setRouteProcessId(91L);
   case "sourceType" -> e.setFeedbackSourceType("UNRELATED_SOURCE");
   case "missingTask" -> when(pqcTasks.selectById(55L)).thenReturn(null);
   case "taskId" -> task.setId(56L);
   case "taskTenant" -> task.setTenantId(2L);
   case "taskStatus" -> task.setTaskStatus("PENDING");
   case "taskCycle" -> task.setActiveOrderId(null);
   case "workOrder" -> task.setWorkOrderId(275L);
   case "route" -> task.setRouteId(99L);
   case "qaProcess" -> task.setQaProcessId(986L);
   case "submittedEvent" -> task.setSubmittedEventId(177L);
   case "routeProcess" -> task.setRouteProcessId(91L);
   case "process" -> task.setProcessId(15L);
   default -> throw new IllegalArgumentException(defect);
  }
  assertThrows(RuntimeException.class,()->service.pqcLeader(e));verifyNoInteractions(scopes,users,permissions);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"SUBMITTED","CONFIRMED"})
 void formalSubmittedAndConfirmedTaskSuppliesStageWithoutPayloadInference(String status){var e=pqcEvent().setRawPayload("{}");var task=pqcTask().setTaskStatus(status);when(pqcTasks.selectById(55L)).thenReturn(task);assertSame(task,service.pqcTask(e));assertNull(task.getRouteProcessId());assertNull(e.getProcessId());assertNull(e.getRouteProcessId());verifyNoInteractions(scopes,users,permissions);}
 @Test void profileSignatureRemainsValidWithoutInventedSystemReceiver(){var e=production("MES_EMPLOYEE_PROFILE");bind(e,"MES_EMPLOYEE_PROFILE");var identity=service.submissionIdentity(e);assertEquals("MES_EMPLOYEE_PROFILE",identity.domain());assertEquals(342L,identity.signerId());assertEquals("正式档案签名人",service.initiatorSnapshot(1L,e).get("name"));assertEquals("MES_EMPLOYEE_PROFILE",service.initiatorSnapshot(1L,e).get("domain"));assertThrows(RuntimeException.class,()->service.originalActor(e));verifyNoInteractions(users,permissions);}
 @Test void wrongIdentityDomainAndCanonicalSignerAreRejected(){var e=production("MES_EMPLOYEE_PROFILE");bind(e,"SYSTEM_USER");assertThrows(RuntimeException.class,()->service.submissionIdentity(e));bind(e,"DEVICE");assertThrows(RuntimeException.class,()->service.submissionIdentity(e));}
 void bind(MesProProcessPoolEventDO e,String domain){
  when(evidence.isValidForEvent(e)).thenReturn(true);
  String subject=cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
          0L,"PRODUCTION_SUBMIT",null,null,null,null,null,null,null,"MES_ACTIVE_ORDER",413L,null,null,null,null,null,null);
  var content=com.alibaba.fastjson.JSON.parseObject(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject,"PRODUCTION_SUBMIT","reason"));
  content.put("signatureIdentity",Map.of("domain",domain,"tenantId",1L,"signerId",342L,"operatorId",1L,"displayName","正式档案签名人"));
  var dto=new ElectronicSignatureEvidenceDTO(901L,"MES","PRODUCTION_SUBMIT","MES_BATCH_RECORD",subject,
          cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject),342L,"PRODUCTION_SUBMIT","生产提交","reason",
          java.time.LocalDateTime.of(2026,10,7,10,0),"time",("MES_EMPLOYEE_PROFILE".equals(domain)?"SESSION_PLUS_EMPLOYEE_PROFILE_PASSWORD":"SESSION_PLUS_SELECTED_USER_PASSWORD"),"c","e","SHA-256","v1","p1","VALID",null,null,null,null,content.toJSONString(),null,null,null,"正式档案签名人");
  when(signatures.getById(901L)).thenReturn(dto);
  when(signatures.verifyEvidence(901L)).thenReturn(new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO(
          901L,"VALID","c","c","e","e","SHA-256","v1","LOCAL_DIGEST_TIME_AND_CREATION_AUDIT","CONSISTENT","CONSISTENT","SERVER_CLOCK","NOT_BOUND","CONSISTENT",List.of(),java.time.LocalDateTime.of(2026,10,7,10,1),"V1"));
 }
 AdminUserDO allowUser(Long id,String permission){var user=AdminUserDO.builder().id(id).status(0).build();user.setTenantId(1L);when(users.selectById(id)).thenReturn(user);when(permissions.hasAnyPermissions(id,permission)).thenReturn(true);return user;}
 static MesProProcessPoolEventDO production(String domain){var e=MesProProcessPoolEventDO.builder().id(176L).eventType("PRODUCTION_SUBMIT").signatureId(901L).actualEmployeeId(342L).signatureUserId(342L).deviceAccountId(1L).rawPayload("{\"activeOrderId\":413,\"signatureIdentityDomain\":\""+domain+"\"}").build();e.setTenantId(1L);return e;}
 static MesProcessPoolTeamLeaderScopeDO scope(Long leader,String type,Long process){var s=MesProcessPoolTeamLeaderScopeDO.builder().leaderUserId(leader).leaderType("PQC").scopeType(type).employeeUserId(344L).processId(process).enabled(true).build();s.setTenantId(1L);return s;}
 static MesProProcessPoolEventDO pqcEvent(){var e=MesProProcessPoolEventDO.builder().id(176L).eventType("PQC_INSPECTION").actualEmployeeId(344L).workOrderId(274L).routeId(98L).qaProcessId(985L).feedbackSourceType("MES_PQC_INSPECTION_TASK").feedbackSourceId(55L).rawPayload("{\"activeOrderId\":413,\"pqcTaskId\":55}").build();e.setTenantId(1L);return e;}
 static MesPqcInspectionTaskDO pqcTask(){var task=new MesPqcInspectionTaskDO().setId(55L).setActiveOrderId(413L).setWorkOrderId(274L).setRouteId(98L).setRouteVersionId(17L).setRouteProcessId(null).setProcessId(null).setQaProcessId(985L).setQaItemCode("").setInspectionRuleKey("FIRST").setInspectionItemPlanJson("{\"A\":1}").setPlannedInspectionQuantity(1).setRegulationVersionId(19L).setSubmittedEventId(176L).setTaskStatus("SUBMITTED");task.setTenantId(1L);return task;}
 @Test void profileUsesExactOriginalLeaderAndNeverCollidingSystemAccount(){
  var event=production("MES_EMPLOYEE_PROFILE").setWorkOrderId(274L);bind(event,"MES_EMPLOYEE_PROFILE");
  var profiles=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper.class);
  var orders=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class);
  ReflectionTestUtils.setField(service,"profiles",profiles);ReflectionTestUtils.setField(service,"orders",orders);
  var profile=MesProcessPoolTeamEmployeeProfileDO.builder().id(342L).leaderUserId(341L).employeeType("TEMPORARY").enabled(true).build();profile.setTenantId(1L);
  var order=MesProcessPoolActiveOrderDO.builder().id(413L).workOrderId(274L).leaderUserId(341L).build();order.setTenantId(1L);
  when(profiles.selectById(342L)).thenReturn(profile);when(orders.selectById(413L)).thenReturn(order);
  var leader=AdminUserDO.builder().id(341L).status(0).build();leader.setTenantId(1L);when(users.selectById(341L)).thenReturn(leader);
  when(permissions.hasAnyPermissions(341L,"mes:pro-process-pool-team-leader:review")).thenReturn(true);
  assertEquals(341L,service.profileProductionLeader(event));verify(users,never()).selectById(342L);
  profile.setLeaderUserId(349L);assertThrows(RuntimeException.class,()->service.profileProductionLeader(event));
  profile.setLeaderUserId(341L);profile.setTenantId(2L);assertThrows(RuntimeException.class,()->service.profileProductionLeader(event));
  profile.setTenantId(1L);profile.setSystemUserId(342L);assertThrows(RuntimeException.class,()->service.profileProductionLeader(event));
 }


 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"mixed","missingFormal","collision","foreignTemp","disabledTemp","wrongLeader"})
 void actualProductionIdentityDomainsAreUnambiguousAndOnlyFormalUsersReceivePersonalTasks(String defect){
  var profiles=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper.class);
  ReflectionTestUtils.setField(service,"profiles",profiles);
  var order=MesProcessPoolActiveOrderDO.builder().id(413L).leaderUserId(341L).build();order.setTenantId(1L);
  var formal=MesProcessPoolTeamEmployeeProfileDO.builder().id(70L).leaderUserId(341L).employeeType("FORMAL").systemUserId(342L).enabled(true).build();formal.setTenantId(1L);
  var temporary=MesProcessPoolTeamEmployeeProfileDO.builder().id(71L).leaderUserId(341L).employeeType("TEMPORARY").enabled(true).build();temporary.setTenantId(1L);
  var f=new MesProcessPoolTeamLeaderScopeDO().setLeaderUserId(341L).setLeaderType("PRODUCTION").setScopeType("EMPLOYEE").setEmployeeUserId(342L).setEnabled(true);f.setTenantId(1L);
  var temp=new MesProcessPoolTeamLeaderScopeDO().setLeaderUserId(341L).setLeaderType("PRODUCTION").setScopeType("EMPLOYEE").setEmployeeUserId(71L).setEnabled(true);temp.setTenantId(1L);
  switch(defect){case "missingFormal"->formal.setSystemUserId(343L);case "collision"->{temporary.setId(342L);temp.setEmployeeUserId(342L);}case "foreignTemp"->temporary.setTenantId(2L);case "disabledTemp"->temporary.setEnabled(false);case "wrongLeader"->temporary.setLeaderUserId(349L);case "mixed"->{}default->throw new IllegalArgumentException(defect);}
  when(scopes.selectActiveScopesByLeader(341L,"PRODUCTION")).thenReturn(List.of(f,temp));
  when(profiles.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(formal,temporary));
  var employee=AdminUserDO.builder().id(342L).status(0).build();employee.setTenantId(1L);
  when(users.selectById(342L)).thenReturn(employee);
  if("mixed".equals(defect)){assertEquals("342",service.productionEmployees(order));verify(users,never()).selectById(71L);verifyNoInteractions(permissions);}
  else assertThrows(RuntimeException.class,()->service.productionEmployees(order));
 }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings={"missing","disabled","foreign"})
  void productionHandoffWithoutCreatePermissionStillRejectsInvalidSystemIdentity(String defect) {
   var profiles=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper.class);
   ReflectionTestUtils.setField(service,"profiles",profiles);
   var order=MesProcessPoolActiveOrderDO.builder().id(413L).leaderUserId(341L).build();order.setTenantId(1L);
   var profile=MesProcessPoolTeamEmployeeProfileDO.builder().id(70L).leaderUserId(341L).employeeType("FORMAL").systemUserId(342L).enabled(true).build();profile.setTenantId(1L);
   var scope=new MesProcessPoolTeamLeaderScopeDO().setLeaderUserId(341L).setLeaderType("PRODUCTION").setScopeType("EMPLOYEE").setEmployeeUserId(342L).setEnabled(true);scope.setTenantId(1L);
   when(scopes.selectActiveScopesByLeader(341L,"PRODUCTION")).thenReturn(List.of(scope));
   when(profiles.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(profile));
   if(!"missing".equals(defect)) {
    var employee=AdminUserDO.builder().id(342L).status("disabled".equals(defect)?1:0).build();employee.setTenantId("foreign".equals(defect)?2L:1L);
    when(users.selectById(342L)).thenReturn(employee);
   }
   assertThrows(RuntimeException.class,()->service.productionEmployees(order));verifyNoInteractions(permissions);
  }

  @Test void frozenHandlersAndCorrectorSurviveRemovedInspectorScopesWithoutGrantingSelfReview(){
   var task=frozenResponsibilityFixture();allowUser(343L,"mes:pro-process-pool-team-leader:review");allowUser(343L,"mes:pro-process-pool:event-revision:update");
   assertEquals(List.of(343L),service.frozenPqcReviewers(pqcEvent(),task));
   assertDoesNotThrow(()->service.assertPqcLeaderCorrector(pqcEvent(),343L));
   allowUser(344L,"mes:pro-process-pool:event-revision:update");assertThrows(RuntimeException.class,()->service.assertPqcLeaderCorrector(pqcEvent(),344L));
   verifyNoInteractions(scopes);assertEquals("343",task.getCandidateUserSnapshot());
  }
  @Test void productionNumberSerializerPreservesSnowflakeReviewIdentityAndHandlers(){
   var task=frozenResponsibilityFixture();
   long eventId=2116486795638337536L,leaderId=2116486795638337537L,qaId=2116486795638337538L;
   var event=pqcEvent().setId(eventId).setQaProcessId(qaId);
   var pqc=pqcTask().setSubmittedEventId(eventId).setQaProcessId(qaId);
   when(pqcTasks.selectById(55L)).thenReturn(pqc);allowUser(leaderId,"mes:pro-process-pool-team-leader:review");
   task.setSourceId(eventId).setRoundId(eventId).setCandidateUserSnapshot(String.valueOf(leaderId));
   var original=cn.iocoder.yudao.framework.common.util.json.JsonUtils.getObjectMapper();
   var module=new com.fasterxml.jackson.databind.module.SimpleModule();
   module.addSerializer(Long.class,cn.iocoder.yudao.framework.common.util.json.databind.NumberSerializer.INSTANCE);
   var runtimeMapper=original.copy().registerModule(module);
   try {
    cn.iocoder.yudao.framework.common.util.json.JsonUtils.init(runtimeMapper);
    var snapshot=new LinkedHashMap<String,Object>();
    snapshot.put("identityDomain","SYSTEM_USER");snapshot.put("activeOrderId",413L);snapshot.put("workOrderId",274L);
    snapshot.put("pqcTaskId",55L);snapshot.put("qaProcessId",qaId);snapshot.put("routeVersionId",17L);snapshot.put("regulationVersionId",19L);
    snapshot.put("sourceType","PROCESS_POOL_EVENT");snapshot.put("sourceId",eventId);snapshot.put("roundId",eventId);snapshot.put("userIds",List.of(leaderId));
    task.setResponsibilitySnapshotJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(snapshot));
    assertTrue(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).path("sourceId").isTextual());
    assertEquals(List.of(leaderId),service.frozenPqcReviewers(event,task));
    task.setResponsibilitySnapshotJson(task.getResponsibilitySnapshotJson().replace(String.valueOf(eventId),String.valueOf(eventId+1)));
    assertThrows(RuntimeException.class,()->service.frozenPqcReviewers(event,task));
   } finally {cn.iocoder.yudao.framework.common.util.json.JsonUtils.init(original);}
  }
  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings={"0343","+343","343.0","3.43e2"," 343","9223372036854775808","0","-343","abc"})
  void invalidFrozenHandlerStringsCannotGrantReview(String invalid){
   var task=frozenResponsibilityFixture();allowUser(343L,"mes:pro-process-pool-team-leader:review");
   var snapshot=(com.fasterxml.jackson.databind.node.ObjectNode)cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(task.getResponsibilitySnapshotJson());
   snapshot.putArray("userIds").add(invalid);task.setResponsibilitySnapshotJson(snapshot.toString());
   assertThrows(RuntimeException.class,()->service.frozenPqcReviewers(pqcEvent(),task));
  }
  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings={"disabled","foreign","noReviewPermission","noRevisionPermission","missing","conflictingSnapshot"})
  void frozenPqcResponsibilityStillRequiresExactTenantAndCurrentHandlingPermissions(String defect){
   var task=frozenResponsibilityFixture();var leader=allowUser(343L,"mes:pro-process-pool-team-leader:review");when(permissions.hasAnyPermissions(343L,"mes:pro-process-pool:event-revision:update")).thenReturn(true);
   var mapper=(cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper)ReflectionTestUtils.getField(service,"handoffTasks");
   switch(defect){case "disabled"->leader.setStatus(1);case "foreign"->leader.setTenantId(2L);
    case "noReviewPermission"->when(permissions.hasAnyPermissions(343L,"mes:pro-process-pool-team-leader:review")).thenReturn(false);
    case "noRevisionPermission"->when(permissions.hasAnyPermissions(343L,"mes:pro-process-pool:event-revision:update")).thenReturn(false);
    case "missing"->when(mapper.byIdentity(413L,"PQC_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(null);
    case "conflictingSnapshot"->{var n=(com.fasterxml.jackson.databind.node.ObjectNode)cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(task.getResponsibilitySnapshotJson());n.putArray("userIds").add(349L);task.setResponsibilitySnapshotJson(n.toString());}
    default->throw new IllegalArgumentException(defect);}
   assertThrows(RuntimeException.class,()->service.assertPqcLeaderCorrector(pqcEvent(),343L));verifyNoInteractions(scopes);
  }
  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings={"valid","multiple","missing","unsigned","wrongBefore","wrongCurrent","missingDiff","brokenChain"})
  void patrolTaskAssociationFollowsOnlyVerifiedContinuousCorrections(String scenario) {
   var handoff=frozenResponsibilityFixture();
   allowUser(343L,"mes:pro-process-pool-team-leader:review");
   var event=pqcEvent().setFeedbackSourceId(57L).setRawPayload("{\"pqcTaskId\":57}");
   when(pqcTasks.selectById(57L)).thenReturn(pqcTask().setId(57L));
   var revisions=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper.class);
   var verified=mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesCorrectionSignatureEvidenceReader.class);
   ReflectionTestUtils.setField(service,"eventRevisions",revisions);
   ReflectionTestUtils.setField(service,"correctionEvidence",verified);
   var first=MesProProcessPoolEventRevisionDO.builder().id(1L).beforePayload("{\"pqcTaskId\":55}")
    .afterPayload("{\"pqcTaskId\":57}").build();
   var second=MesProProcessPoolEventRevisionDO.builder().id(2L).beforePayload("{\"pqcTaskId\":56}")
    .afterPayload("{\"pqcTaskId\":57}").build();
   boolean multiple=Set.of("multiple","brokenChain").contains(scenario);
   if(multiple)first.setAfterPayload("{\"pqcTaskId\":56}");
   if("wrongBefore".equals(scenario))first.setBeforePayload("{\"pqcTaskId\":54}");
   if("wrongCurrent".equals(scenario))event.setRawPayload("{\"pqcTaskId\":57,\"changed\":true}");
   if("brokenChain".equals(scenario))second.setBeforePayload("{\"pqcTaskId\":56,\"changed\":true}");
   when(revisions.selectListByEventId(176L)).thenReturn("missing".equals(scenario)?List.of():multiple?List.of(second,first):List.of(first));
   when(verified.read(any(),any())).thenAnswer(call->{
    if("unsigned".equals(scenario))throw new IllegalStateException("invalid signature");
    MesProProcessPoolEventRevisionDO revision=call.getArgument(1);
    var before=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(revision.getBeforePayload()).path("pqcTaskId").asText();
    var after=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(revision.getAfterPayload()).path("pqcTaskId").asText();
    assertEquals(Long.valueOf(after),call.getArgument(0,MesProProcessPoolEventDO.class).getFeedbackSourceId());
    var diff=MesProProcessPoolEventRevisionDiffDO.builder().fieldCode("PQC.TASK_ID").beforeValue(before).afterValue(after).build();
    return new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesCorrectionSignatureEvidenceReader.Verified(null,null,"signer","missingDiff".equals(scenario)?List.of():List.of(diff));
   });
   if(Set.of("valid","multiple").contains(scenario)) {
    assertEquals(List.of(343L),service.frozenPqcReviewers(event,handoff));
    assertTrue(handoff.getResponsibilitySnapshotJson().contains("55"));
   } else assertThrows(RuntimeException.class,()->service.frozenPqcReviewers(event,handoff));
   verifyNoInteractions(scopes);
  }

  cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO frozenResponsibilityFixture(){
   when(pqcTasks.selectById(55L)).thenReturn(pqcTask());
   var orders=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper.class);ReflectionTestUtils.setField(service,"orders",orders);
   var order=MesProcessPoolActiveOrderDO.builder().id(413L).workOrderId(274L).routeId(98L).activeStatus("ACTIVE").build();order.setTenantId(1L);when(orders.selectById(413L)).thenReturn(order);
   var mapper=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper.class);ReflectionTestUtils.setField(service,"handoffTasks",mapper);
   var task=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.MesActiveOrderHandoffTaskDO().setId(991L).setActiveOrderId(413L).setWorkOrderId(274L).setRouteProcessId(null)
    .setTaskType("PQC_REVIEW").setSourceType("PROCESS_POOL_EVENT").setSourceId(176L).setRoundId(176L).setStatus("TODO").setCandidateUserSnapshot("343");task.setTenantId(1L);
   var n=new LinkedHashMap<String,Object>();n.put("identityDomain","SYSTEM_USER");n.put("activeOrderId",413L);n.put("workOrderId",274L);n.put("routeId",98L);n.put("routeProcessId",null);n.put("processId",null);n.put("qaProcessId",985L);n.put("regulationVersionId",19L);
   n.put("sourceType","PROCESS_POOL_EVENT");n.put("sourceId",176L);n.put("roundId",176L);n.put("userIds",List.of(343L));n.put("pqcTaskId",55L);n.put("routeVersionId",17L);
   task.setResponsibilitySnapshotJson(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(n));
   when(mapper.byIdentity(413L,"PQC_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(task);return task;
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(strings={"create","pqc_permission","pqc_leader_permission","pqc_packaging_leader_permission","none","disabled","foreign"})
  void pqcSubmitterRequiresPqcRoleAndStrictIdentityWithoutCreatePermission(String grant){
   var user=AdminUserDO.builder().id(344L).status(0).build();user.setTenantId(1L);when(users.selectById(344L)).thenReturn(user);
   if("create".equals(grant))when(permissions.hasAnyPermissions(344L,"mes:pro-feedback:create")).thenReturn(true);
   if(Set.of("pqc_permission","pqc_leader_permission","pqc_packaging_leader_permission").contains(grant))when(permissions.hasAnyRoles(344L,"pqc_permission","pqc_leader_permission","pqc_packaging_leader_permission")).thenReturn(true);
   if("disabled".equals(grant))user.setStatus(1);if("foreign".equals(grant))user.setTenantId(2L);
   if(Set.of("pqc_permission","pqc_leader_permission","pqc_packaging_leader_permission").contains(grant))assertDoesNotThrow(()->service.qualifiedPqcSubmitter(344L));
   else assertThrows(RuntimeException.class,()->service.qualifiedPqcSubmitter(344L));verifyNoInteractions(scopes);
  }

}
