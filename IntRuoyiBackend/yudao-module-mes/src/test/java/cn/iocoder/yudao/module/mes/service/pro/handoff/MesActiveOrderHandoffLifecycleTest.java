package cn.iocoder.yudao.module.mes.service.pro.handoff;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MesActiveOrderHandoffLifecycleTest {
 MesActiveOrderHandoffService service;MesActiveOrderHandoffTaskMapper tasks;MesProcessPoolActiveOrderMapper orders;MesProProcessPoolEventMapper events;MesProcessPoolSubmissionReviewMapper reviews;MesActiveOrderHandoffOwnerResolver owners;MesActiveOrderHandoffDeliveryService delivery;MesProProcessPoolEventRevisionMapper revisions;MesSignedReturnCorrectionResolver corrections;
 MesProcessPoolActiveOrderDO order;MesProProcessPoolEventDO event;
 MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshots;MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot;
 @BeforeEach void fixture(){TenantContextHolder.setTenantId(1L);service=new MesActiveOrderHandoffService();
        { org.springframework.test.util.ReflectionTestUtils.setField(service, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class));tasks=mock(MesActiveOrderHandoffTaskMapper.class);orders=mock(MesProcessPoolActiveOrderMapper.class);events=mock(MesProProcessPoolEventMapper.class);reviews=mock(MesProcessPoolSubmissionReviewMapper.class);owners=mock(MesActiveOrderHandoffOwnerResolver.class);delivery=mock(MesActiveOrderHandoffDeliveryService.class);revisions=mock(MesProProcessPoolEventRevisionMapper.class);corrections=mock(MesSignedReturnCorrectionResolver.class); }
 for(var entry:Map.of("tasks",tasks,"orders",orders,"events",events,"reviews",reviews,"owners",owners,"delivery",delivery,"revisions",revisions,"correctionResolver",corrections).entrySet())ReflectionTestUtils.setField(service,entry.getKey(),entry.getValue());ReflectionTestUtils.setField(service,"audit",mock(MesActiveOrderHandoffAudit.class));ReflectionTestUtils.setField(service,"pqcTasks",mock(MesPqcInspectionTaskMapper.class));
 var workOrders=mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper.class);processSnapshots=mock(MesProcessPoolActiveOrderProcessSnapshotMapper.class);
 ReflectionTestUtils.setField(service,"workOrders",workOrders);ReflectionTestUtils.setField(service,"processSnapshots",processSnapshots);
 var wo=cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(274L).code("EDHR-413").build();wo.setTenantId(1L);when(workOrders.selectById(274L)).thenReturn(wo);
 processSnapshot=MesProcessPoolActiveOrderProcessSnapshotDO.builder().activeOrderId(413L).workOrderId(274L).routeId(98L).routeVersionId(301L).routeProcessId(91L).processId(15L).processNameSnapshot("组装（冻结名称）").build();processSnapshot.setTenantId(1L);
 when(processSnapshots.selectListByActiveOrderId(413L)).thenReturn(List.of(processSnapshot));
 when(owners.initiatorSnapshot(anyLong(),any())).thenAnswer(i->Map.<String,Object>of("domain","SYSTEM_USER","id",i.<Long>getArgument(0),"name","实际发起人"));
 order=MesProcessPoolActiveOrderDO.builder().id(413L).workOrderId(274L).routeId(98L).routeVersionId(301L).leaderUserId(341L).activeStatus("ACTIVE").businessStatus("ACTIVE").joinedAt(LocalDateTime.of(2026,12,16,10,0)).build();order.setTenantId(1L);when(orders.selectByIdForUpdate(413L)).thenReturn(order);when(orders.selectById(413L)).thenReturn(order);
 event=MesProProcessPoolEventDO.builder().id(176L).eventType("PRODUCTION_SUBMIT").actualEmployeeId(342L).signatureUserId(342L).signatureId(901L).deviceAccountId(1L).routeProcessId(91L).rawPayload("{\"activeOrderId\":413}").build();event.setTenantId(1L);when(events.selectById(176L)).thenReturn(event);
 when(tasks.isCurrentTodo(eq(1L),anyLong())).thenReturn(true);
 when(tasks.insert(any(MesActiveOrderHandoffTaskDO.class))).thenReturn(1);when(owners.productionLeader(order)).thenReturn(341L);when(owners.submissionProductionLeader(event,order)).thenReturn(341L);
 when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER",342L,342L));
  ReflectionTestUtils.setField(service,"deadlineService",mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrTaskDeadlineService.class));
  ReflectionTestUtils.setField(owners,"handoffTasks",tasks);ReflectionTestUtils.setField(owners,"orders",orders);
  when(owners.frozenPqcReviewers(any(),any())).thenCallRealMethod();
 }
 @Test void frontlineCanReadWithdrawalFlagsOutsideSubmissionTransaction() {
  var proxy = new ProxyFactory(service);
  proxy.setProxyTargetClass(true);
  var manager = new DataSourceTransactionManager(mock(DataSource.class));
  proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
  var readService = (MesActiveOrderHandoffService) proxy.getProxy();
  assertEquals(Set.of(), readService.productionWithdrawalTaskIds(List.of()));
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"SYSTEM_USER","MES_EMPLOYEE_PROFILE"})
 void ordinaryProductionRejectionClosesReviewWithoutCreatingReturn(String domain) {
  when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity(domain,342L,342L));
  when(owners.profileProductionLeader(event)).thenReturn(341L);
  var rejected=review(700L).setLeaderType("PRODUCTION");
  when(reviews.selectById(700L)).thenReturn(rejected);
  when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
  var original=MesActiveOrderHandoffContractTest.review().setRouteProcessId(91L).setTaskType("PRODUCTION_REVIEW")
      .setRoundId(176L).setCandidateUserSnapshot("341");
  when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(original);
  stubClose(original,341L,700L);
  service.reviewed(176L,700L);
  assertEquals("DONE",original.getStatus());
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
  assertEquals(342L,event.getActualEmployeeId());
  assertEquals(901L,event.getSignatureId());
 }

 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"SYSTEM_USER","MES_EMPLOYEE_PROFILE","HISTORICAL"})
 void cancelOnlyOriginalPendingReturnAndPermitNewProduction(String kind) {
  event.setWorkOrderId(274L);
  boolean profile="MES_EMPLOYEE_PROFILE".equals(kind);
  boolean historical="HISTORICAL".equals(kind);
  if(profile) {
   when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity(kind,342L,342L));
   when(owners.profileProductionLeader(event)).thenReturn(341L);
  }
  var rejected=review(700L).setLeaderType("PRODUCTION");
  var task=new MesActiveOrderHandoffTaskDO().setId(21L).setActiveOrderId(413L).setWorkOrderId(274L)
      .setRouteProcessId(91L).setSourceId(176L).setRoundId(700L).setStatus("TODO").setRowVersion(0)
      .setTaskType(historical?"PRODUCTION_RETURN":"PRODUCTION_REVIEW")
      .setSourceType(historical?"PROCESS_POOL_EVENT":MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW)
      .setCandidateUserSnapshot(historical?"342":"341")
      .setResponsibilitySnapshotJson(profile?"{\"correctionOrigin\":\"LEADER_PROFILE_RETURN\"}":"{\"correctionOrigin\":\"LEADER_PRODUCTION_RETURN\"}");
  task.setTenantId(1L);
  when(tasks.byIdentity(413L,task.getTaskType(),task.getSourceType(),176L,700L)).thenReturn(task);
  when(tasks.pendingProductionReturns(1L,413L,91L)).thenAnswer(i->"TODO".equals(task.getStatus())?List.of(task):List.of());
  when(tasks.lock(21L)).thenReturn(task);
  when(tasks.selectById(21L)).thenReturn(task);
  when(tasks.close(eq(1L),eq(21L),eq(0),eq("CANCELED"),eq(341L),eq(9901L),any())).thenAnswer(i->{
   task.setStatus("CANCELED").setRowVersion(1).setCompletionSourceId(9901L);return 1;
  });
  String domain=profile?kind:"SYSTEM_USER";
  when(reviews.selectBatchIds(List.of(700L))).thenReturn(List.of(rejected));
  service.requireNoPendingProductionReturn(413L,91L,343L,domain);
  assertDoesNotThrow(()->service.requireNoPendingProductionReturn(413L,91L,342L,domain));
  assertEquals("TODO",task.getStatus());
  assertThrows(RuntimeException.class,()->service.requireWrongEmployeeReturn(event,rejected,349L));
  assertSame(task,service.requireWrongEmployeeReturn(event,rejected,341L));
  assertThrows(RuntimeException.class,()->service.cancelWrongEmployeeReturn(task,341L,null));
  service.cancelWrongEmployeeReturn(task,341L,9901L);
  assertEquals("CANCELED",task.getStatus());
  assertEquals("REJECTED",rejected.getReviewStatus());
  assertThrows(RuntimeException.class,()->service.requireWrongEmployeeReturn(event,rejected,341L));
  service.requireNoPendingProductionReturn(413L,91L,342L,domain);
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }

 @Test void withdrawnApprovalBlocksOnlyTheOriginalEmployeeOrderProcessAndIdentityDomain() {
  var task = new MesActiveOrderHandoffTaskDO().setId(21L).setSourceId(176L).setStatus("TODO")
      .setTaskType("PRODUCTION_REVIEW").setSourceType(MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW).setRoundId(700L);
  when(tasks.pendingProductionReturns(1L,413L,91L)).thenReturn(List.of(task));
  var withdrawal = review(700L).setLeaderType("PRODUCTION").setSupersededReviewId(699L).setReviewRound(1);
  when(reviews.selectBatchIds(List.of(700L))).thenReturn(List.of(withdrawal));
  var denied=assertThrows(RuntimeException.class,()->service.requireNoPendingProductionReturn(413L,91L,342L,"SYSTEM_USER"));
  assertTrue(denied.getMessage().contains("先修改原报工"));
  service.requireNoPendingProductionReturn(413L,91L,343L,"SYSTEM_USER");
  service.requireNoPendingProductionReturn(413L,91L,342L,"MES_EMPLOYEE_PROFILE");
  service.requireNoPendingProductionReturn(414L,91L,342L,"SYSTEM_USER");
  service.requireNoPendingProductionReturn(413L,92L,342L,"SYSTEM_USER");
  when(tasks.pendingProductionReturns(1L,413L,91L)).thenReturn(List.of());
  service.requireNoPendingProductionReturn(413L,91L,342L,"SYSTEM_USER");
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
 void leaderCorrectionConsumesExactOriginalReturnAndCreatesNewReview(boolean historicalEmployeeTask) {
  event.setWorkOrderId(274L);
  var rejected=review(700L).setLeaderType("PRODUCTION");
  when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
  var returned=new MesActiveOrderHandoffTaskDO().setId(21L).setActiveOrderId(413L).setWorkOrderId(274L)
      .setRouteProcessId(91L).setSourceId(176L).setRoundId(700L).setStatus("TODO").setRowVersion(0)
      .setTaskType(historicalEmployeeTask?"PRODUCTION_RETURN":"PRODUCTION_REVIEW")
      .setSourceType(historicalEmployeeTask?"PROCESS_POOL_EVENT":MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW)
      .setCandidateUserSnapshot(historicalEmployeeTask?"342":"341")
      .setResponsibilitySnapshotJson("{\"correctionOrigin\":\"LEADER_PRODUCTION_RETURN\"}");
  returned.setTenantId(1L);
  when(tasks.byIdentity(413L,returned.getTaskType(),returned.getSourceType(),176L,700L)).thenReturn(returned);
  assertSame(returned,service.requireProductionLeaderReturn(event,rejected,341L));
  assertThrows(RuntimeException.class,()->service.requireProductionLeaderReturn(event,rejected,349L));
  var revision=MesProProcessPoolEventRevisionDO.builder().id(800L).build();
  when(revisions.selectById(800L)).thenReturn(revision);when(revisions.selectListByEventId(176L)).thenReturn(List.of(revision));
  stubClose(returned,341L,800L);
  service.completeProductionLeaderReturnCorrection(176L,700L,800L,341L);
  verify(corrections).verifyProductionLeaderRevision(event,rejected,revision,341L);
  assertEquals("DONE",returned.getStatus());assertEquals(800L,returned.getCompletionSourceId());
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  assertEquals("PRODUCTION_REVIEW",captured.getValue().getTaskType());assertEquals("341",captured.getValue().getCandidateUserSnapshot());
  assertEquals(MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION,captured.getValue().getSourceType());
  assertEquals(800L,captured.getValue().getRoundId());assertEquals(341L,captured.getValue().getInitiatedBy());
  assertTrue(captured.getValue().getResponsibilitySnapshotJson().contains("LEADER_PRODUCTION_CORRECTION"));
  verify(events,never()).insert(any(MesProProcessPoolEventDO.class));
 }

 @Test void originalEmployeeCanResubmitLeaderAssignedReturnWithoutOpeningLeaderReviewOrCreatingAnotherReport() {
  event.setWorkOrderId(274L).setRawPayload("{\"activeOrderId\":413,\"supersededReviewId\":700,\"count\":3}");
  var previous = review(700L).setLeaderType("PRODUCTION");
  when(reviews.selectById(700L)).thenReturn(previous);
  when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(previous);
  var task = new MesActiveOrderHandoffTaskDO().setId(21L).setActiveOrderId(413L).setWorkOrderId(274L)
      .setRouteProcessId(91L).setSourceId(176L).setRoundId(700L).setStatus("TODO").setRowVersion(0)
      .setTaskType("PRODUCTION_REVIEW").setSourceType(MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW)
      .setCandidateUserSnapshot("341").setResponsibilitySnapshotJson("{\"correctionOrigin\":\"LEADER_PRODUCTION_RETURN\"}");
  task.setTenantId(1L);
  when(tasks.byIdentity(413L,task.getTaskType(),task.getSourceType(),176L,700L)).thenReturn(task);
  when(tasks.productionReturnsForSigner(eq(1L),eq(342L),nullable(Long.class))).thenReturn(List.of(task));
  when(owners.originalActor(event)).thenReturn(342L);
  assertEquals(List.of(task),service.listOwnReturnTasks(342L,"PRODUCTION"));
  assertTrue(service.listOwnTasks(342L).isEmpty());
  assertThrows(RuntimeException.class,()->service.findOwnReturn(176L,700L,343L));
  assertThrows(RuntimeException.class,()->service.findOwnReturn(176L,701L,342L));
  var revision = MesProProcessPoolEventRevisionDO.builder().id(800L).eventId(176L).revisionStatus("EFFECTIVE")
      .modifiedByUserId(342L).revisionSignatureUserId(342L).revisionSignatureId(902L)
      .revisionSignatureSnapshot("{\"signatureId\":902,\"actorId\":342,\"signedAt\":\"2026-10-05T10:30:00\"}")
      .afterPayload(event.getRawPayload()).changeReason("修改数量").build();
  revision.setTenantId(1L);
  when(revisions.selectById(800L)).thenReturn(revision);
  stubClose(task,342L,800L);
  service.completeReturnAndScheduleReview(176L,700L,800L,342L);
  assertEquals("DONE", task.getStatus());
  assertEquals(342L, task.getCompletedBy());
  assertEquals("REJECTED", previous.getReviewStatus());
  var next = ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);
  verify(tasks).insert(next.capture());
  assertEquals("PRODUCTION_REVIEW",next.getValue().getTaskType());
  assertEquals("341",next.getValue().getCandidateUserSnapshot());
  assertEquals(800L,next.getValue().getRoundId());
  verify(events,never()).insert(any(MesProProcessPoolEventDO.class));
 }

 @Test void routeUpgradeKeepsOriginalProcessIdentityAndNameForHandoff() {
  service.productionSubmitted(413L,176L,342L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  var frozen=JsonUtils.parseTree(captured.getValue().getResponsibilitySnapshotJson());
  assertEquals(91L,captured.getValue().getRouteProcessId());assertEquals(15L,frozen.path("processId").longValue());
  assertEquals(301L,frozen.path("routeVersionId").longValue());assertEquals("组装（冻结名称）",frozen.path("processName").asText());
 }
 @Test void handoffRejectsProcessFromAnotherFrozenVersion() {
  processSnapshot.setRouteVersionId(302L);
  assertThrows(RuntimeException.class,()->service.productionSubmitted(413L,176L,342L));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 @Test void handoffRejectsCrossTenantFrozenProcess() {
  processSnapshot.setTenantId(2L);
  assertThrows(RuntimeException.class,()->service.productionSubmitted(413L,176L,342L));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }
 @Test void handoffRejectsProcessFromAnotherWorkOrder() {
  processSnapshot.setWorkOrderId(275L);
  assertThrows(RuntimeException.class,()->service.productionSubmitted(413L,176L,342L));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }
 @Test void handoffRejectsMissingOrAmbiguousFrozenProcess() {
  when(processSnapshots.selectListByActiveOrderId(413L)).thenReturn(List.of());
  assertThrows(RuntimeException.class,()->service.productionSubmitted(413L,176L,342L));
  when(processSnapshots.selectListByActiveOrderId(413L)).thenReturn(List.of(processSnapshot,processSnapshot));
  assertThrows(RuntimeException.class,()->service.productionSubmitted(413L,176L,342L));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }
 @Test void crossTeamSubmissionAssignsOnlyItsOwnLeaderWithoutConsumingOriginalTeamHandoff() {
  when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER",342L,342L));
  when(owners.submissionProductionLeader(event,order)).thenReturn(350L);
  service.productionSubmitted(413L,176L,342L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  assertEquals("PRODUCTION_REVIEW",captured.getValue().getTaskType());
  assertEquals("350",captured.getValue().getCandidateUserSnapshot());
  assertEquals(341L,order.getLeaderUserId());
  verify(tasks,never()).close(anyLong(),anyLong(),anyInt(),anyString(),anyLong(),anyLong(),any());
 }
 @Test void activeOrderJoinKeepsProductionAndPqcResponsibilitiesWithoutPersonalDispatch() {
  when(owners.productionEmployees(order)).thenReturn("342,346");
  var mapper=(MesPqcInspectionTaskMapper)ReflectionTestUtils.getField(service,"pqcTasks");
  var source=pqcSource().setTaskStatus("PENDING");
  when(mapper.selectInitialListByActiveOrderId(413L)).thenReturn(List.of(source));
  when(mapper.selectById(55L)).thenReturn(source);when(owners.pqcEmployees()).thenReturn("344");
  service.productionReady(413L,341L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);
  verify(tasks,times(3)).insert(captured.capture());
  assertEquals(List.of("342","346","344"),captured.getAllValues().stream().map(MesActiveOrderHandoffTaskDO::getCandidateUserSnapshot).toList());
  for(var task:captured.getAllValues()) {
   assertTrue(JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).path("activeOrderJoin").asBoolean());
   assertFalse(task.getNotificationOnly());
   assertEquals("TODO",task.getStatus());assertNull(task.getRouteProcessId());
   MesActiveOrderHandoffContract.validate(task);
  }
  verifyNoInteractions(delivery);
 }
 @Test void productionSubmitClosesOnlyActualEmployeesInitialTask() {
  var own=initialProductionTask(10L,"342");var other=initialProductionTask(11L,"346");
  when(tasks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(own,other));
  stubClose(own,342L,176L);service.productionSubmitted(413L,176L,342L);
  assertEquals("DONE",own.getStatus());assertEquals("TODO",other.getStatus());
  verify(tasks,never()).lock(other.getId());
 }
 MesActiveOrderHandoffTaskDO initialProductionTask(Long id,String actor) {
  var task=new MesActiveOrderHandoffTaskDO().setId(id).setActiveOrderId(413L).setWorkOrderId(274L)
   .setTaskType("PRODUCTION_HANDOFF").setSourceType("ACTIVE_ORDER").setSourceId(413L)
   .setRoundId(Long.valueOf(actor)).setCandidateUserSnapshot(actor).setNotificationOnly(false).setStatus("TODO").setRowVersion(0);
  task.setTenantId(1L);return task;
 }
 @Test void formalPqcTaskCreatesActionableExactSourceWithoutRevivingCanceledMessages() {
  var source=pqcSource().setTaskStatus("PENDING");
  var mapper=(MesPqcInspectionTaskMapper)ReflectionTestUtils.getField(service,"pqcTasks");
  when(mapper.selectById(55L)).thenReturn(source);when(owners.pqcEmployees()).thenReturn("344,347");
  service.pqcReady(55L,341L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  var task=captured.getValue();assertFalse(task.getNotificationOnly());assertEquals("TODO",task.getStatus());
  assertEquals("PQC_INSPECTION_TASK",task.getSourceType());assertEquals(55L,task.getSourceId());assertNull(task.getRouteProcessId());
  assertFalse(JsonUtils.parseTree(task.getResponsibilitySnapshotJson()).has("activeOrderJoin"));
  assertTrue(task.getActionUrl().contains("pqcTaskId=55"));verifyNoInteractions(delivery);
  when(tasks.byIdentity(413L,"PQC_HANDOFF","PQC_INSPECTION_TASK",55L,55L)).thenReturn(task);
  service.pqcReady(55L,341L);verify(tasks,times(1)).insert(any(MesActiveOrderHandoffTaskDO.class));
  when(tasks.selectById(task.getId())).thenReturn(task);
  when(tasks.isCurrentTodo(1L,task.getId())).thenReturn(true);
  assertTrue(service.navigationContext(task.getId(),344L).processable());
  assertThrows(RuntimeException.class,()->service.navigationContext(task.getId(),348L));
  source.setTaskStatus("CANCELLED");assertThrows(RuntimeException.class,()->service.navigationContext(task.getId(),344L));
 }
 @Test void signedPqcSubmitClosesOriginalInspectionHandoffThenSchedulesReview() {
  pqcSource();when(owners.originalActor(event)).thenReturn(344L);when(owners.pqcLeader(event)).thenReturn(343L);
  var task=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_HANDOFF").setSourceType("PQC_INSPECTION_TASK")
   .setSourceId(55L).setRoundId(55L).setCandidateUserSnapshot("344").setRouteProcessId(null)
   .setActionUrl("/mes/pro/feedback/edhr-batch-pqc-fill?activeOrderId=413&pqcTaskId=55&handoffTaskId=1900000000000000001&roundId=55&handoffType=PQC_HANDOFF");
  when(tasks.byIdentity(413L,"PQC_HANDOFF","PQC_INSPECTION_TASK",55L,55L)).thenReturn(task);stubClose(task,344L,176L);
  service.pqcSubmitted(55L,176L,344L);assertEquals("DONE",task.getStatus());
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  assertEquals("PQC_REVIEW",captured.getValue().getTaskType());
 }
 @Test void withdrawalRestoresOriginalPendingInspectionHandoffWithAudit() {
  var original=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_HANDOFF").setStatus("CANCELED")
          .setRowVersion(1).setCompletionSourceId(991L).setCompletedBy(341L);
  var restored=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_HANDOFF").setStatus("TODO").setRowVersion(2);
  var audit=mock(MesActiveOrderHandoffAudit.class);
  ReflectionTestUtils.setField(service,"audit",audit);
  when(tasks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(original));
  when(tasks.resumeAfterWithdrawal(1L,original.getId(),1,991L)).thenReturn(1);
  when(tasks.selectById(original.getId())).thenReturn(restored);
  service.resumeAfterWithdrawal(413L,341L,991L,LocalDateTime.now());
  verify(audit).append(eq("task-restored"),anyString(),eq("MES_HANDOFF_TASK"),eq(original.getId()),
          eq(2),eq(original),eq(restored),contains("991"));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }
 @Test void pqcCancelAndRestoreKeepOriginalTaskAndFrozenRecipients() {
  var source=pqcSource().setTaskStatus("PENDING");
  var mapper=(MesPqcInspectionTaskMapper)ReflectionTestUtils.getField(service,"pqcTasks");
  when(mapper.selectById(55L)).thenReturn(source);when(owners.pqcEmployees()).thenReturn("344");service.pqcReady(55L,341L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  var task=captured.getValue();var frozen=task.getResponsibilitySnapshotJson();
  when(tasks.byIdentity(413L,"PQC_HANDOFF","PQC_INSPECTION_TASK",55L,55L)).thenReturn(task);
  when(tasks.lock(task.getId())).thenReturn(task);when(tasks.selectById(task.getId())).thenReturn(task);
  when(tasks.close(eq(1L),eq(task.getId()),eq(0),eq("CANCELED"),eq(344L),eq(55L),any())).thenAnswer(i->{
   task.setStatus("CANCELED").setRowVersion(1).setCompletedBy(344L).setCompletionSourceId(55L);return 1;});
  source.setTaskStatus("CANCELLED");service.cancelPqcHandoff(55L,344L);assertEquals("CANCELED",task.getStatus());
  when(tasks.reopen(1L,task.getId(),1)).thenAnswer(i->{task.setStatus("TODO").setRowVersion(2).setCompletedBy(null).setCompletionSourceId(null);return 1;});
  source.setTaskStatus("PENDING").setRoundNo(2);service.restorePqcHandoff(55L,344L);
  verify(tasks,never()).reopen(any(),any(),any());
  source.setRoundNo(1);task.setCompletionSourceId(900L);
  assertThrows(RuntimeException.class,()->service.restorePqcHandoff(55L,344L));
  task.setCompletionSourceId(55L);service.restorePqcHandoff(55L,344L);
  assertEquals("TODO",task.getStatus());assertEquals("344",task.getCandidateUserSnapshot());assertEquals(frozen,task.getResponsibilitySnapshotJson());
  verify(tasks,times(1)).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 @Test void reviewDispositionRequiresFrozenTaskAndBusinessPermission() {
  assertThrows(RuntimeException.class,()->service.assertQaCanDispose(91L,413L,345L));
  var task=qaTask(91L);when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(task);
  assertDoesNotThrow(()->service.assertQaCanDispose(91L,413L,345L));
  assertThrows(RuntimeException.class,()->service.assertQaCanDispose(91L,413L,346L));
  task.setStatus("CANCELED");assertThrows(RuntimeException.class,()->service.assertQaCanDispose(91L,413L,345L));
  verify(owners,atLeastOnce()).user(345L,"mes:pro-edhr-nonconformance-review:dispose");
 }
 @Test void explicitReviewerCreatesOneFrozenTaskWithoutInboxNotice() {
  var review=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
    .setId(91L).setActiveOrderId(413L).setWorkOrderId(274L).setReviewStatus("pending_review").setNonconformanceReason("检验异常");
  service.qaReviewCreated(review,345L,343L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  var task=captured.getValue();assertEquals("QA_REVIEW",task.getTaskType());assertEquals("345",task.getCandidateUserSnapshot());
  assertEquals(91L,task.getSourceId());assertEquals(91L,task.getRoundId());assertFalse(task.getNotificationOnly());assertEquals("TODO",task.getStatus());
  assertTrue(task.getActionUrl().startsWith("/mes/pro/feedback/edhr-nonconformance-review?"));
  assertEquals("91",MesActiveOrderHandoffContract.actionQuery(task).get("reviewId"));
  verify(owners).user(345L,"mes:pro-edhr-nonconformance-review:dispose");
  verify(owners,never()).user(345L,"mes:pro-edhr-nonconformance-review:query");
  verifyNoInteractions(delivery);
  when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(task);
  service.qaReviewCreated(review,345L,343L);verify(tasks,times(1)).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
  assertThrows(RuntimeException.class,()->service.qaReviewCreated(review,346L,343L));
 }
 @Test void missingOrUnqualifiedReviewerCannotCreateTask() {
  var review=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
    .setId(91L).setActiveOrderId(413L).setWorkOrderId(274L).setReviewStatus("pending_review");
  assertThrows(RuntimeException.class,()->service.qaReviewCreated(review,null,343L));
  doThrow(new IllegalStateException("not a tenant QA")).when(owners).user(345L,"mes:pro-edhr-nonconformance-review:dispose");
  assertThrows(RuntimeException.class,()->service.qaReviewCreated(review,345L,343L));verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 @Test void dispositionCompletesFrozenQaTaskAndCreatesLeaderTodoWithoutInboxNotice() {
  var review=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
    .setId(91L).setWorkOrderId(274L).setReviewStatus("closed").setQaUserId(345L)
    .setClosedAt(LocalDateTime.now()).setDisposition("concession_release").setReviewOpinion("评审材料已核实");
  var task=qaTask(91L);when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(task);stubClose(task,345L,91L);
  service.qaDisposed(review,413L,null,345L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  assertEquals("QA_DECISION_HANDOFF",captured.getValue().getTaskType());assertEquals("341",captured.getValue().getCandidateUserSnapshot());
  assertEquals("TODO",captured.getValue().getStatus());assertFalse(captured.getValue().getNotificationOnly());verifyNoInteractions(delivery);
  verify(tasks).close(eq(1L),eq(task.getId()),eq(0),eq("DONE"),eq(345L),eq(91L),eq(review.getClosedAt()));
 }
 @Test void voidDispositionCreatesCompletedNotificationOnlyResult(){
  var review=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
    .setId(92L).setWorkOrderId(274L).setReviewStatus("closed").setQaUserId(345L)
    .setClosedAt(LocalDateTime.now()).setDisposition("void").setReviewOpinion("批次作废");
  var task=qaTask(92L);when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",92L,92L)).thenReturn(task);stubClose(task,345L,92L);
  service.qaDisposed(review,413L,null,345L);
  var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  assertEquals("DONE",captured.getValue().getStatus());assertTrue(captured.getValue().getNotificationOnly());verify(delivery).schedule(captured.getValue());
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"concession_release","rework","void"})
 void qaOutcomeNotifiesOriginalFrozenRecipients(String disposition) {
  var review=disposedReview(disposition);var frozen=frozenNotice();
  Long successor=null;
  if("rework".equals(disposition)) {
   successor=414L;var next=MesProcessPoolActiveOrderDO.builder().id(414L).workOrderId(274L).routeId(98L)
     .leaderUserId(349L).activeStatus("ACTIVE").build();next.setTenantId(1L);
   when(orders.selectByIdForUpdate(414L)).thenReturn(next);when(owners.productionLeader(next)).thenReturn(349L);
   when(owners.productionEmployees(next)).thenReturn("348");order.setActiveStatus("REWORK");
  }else if("void".equals(disposition))order.setActiveStatus("VOID");
  service.qaDisposed(review,413L,successor,345L);
  var capture=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks,atLeastOnce()).insert(capture.capture());
  var created=capture.getAllValues();var result=created.stream().filter(t->"NCR_DISPOSITION_NOTICE".equals(t.getTaskType())).findFirst().orElseThrow();
  assertEquals("rework".equals(disposition)?"341,342,344":"342,344",result.getCandidateUserSnapshot());
  assertEquals(413L,result.getActiveOrderId());assertEquals(91L,result.getSourceId());assertEquals(91L,result.getRoundId());
  assertTrue(result.getNotificationOnly());assertEquals("DONE",result.getStatus());assertNull(result.getDueTime());
  assertEquals(345L,result.getCompletedBy());assertEquals(91L,result.getCompletionSourceId());assertNotNull(result.getCompletedAt());
  assertEquals("/user/profile",java.net.URI.create(result.getActionUrl()).getPath());
  assertEquals("notifyMessage",MesActiveOrderHandoffContract.actionQuery(result).get("tab"));
  assertTrue(result.getReason().contains("NCR-91"));assertTrue(result.getReason().contains(review.getReviewOpinion()));
  assertTrue(result.getReason().contains(switch(disposition){case "concession_release"->"让步不代替PQC生产放行或上市批准";case "rework"->"原周期不得继续正常生产";default->"停止正常推进";}));
  assertEquals(1,created.stream().filter(t->"QA_DECISION_HANDOFF".equals(t.getTaskType())).count());
  assertEquals("341,342,344",frozen.getCandidateUserSnapshot());verify(delivery).schedule(result);
  verify(owners,never()).productionEmployees(order); // Never recalculate the original frozen recipients.
  when(tasks.selectById(result.getId())).thenReturn(result);
  var context=service.navigationContext(result.getId(),342L);assertFalse(context.processable());
  assertThrows(RuntimeException.class,()->service.navigationContext(result.getId(),348L));
  assertThrows(RuntimeException.class,()->MesActiveOrderHandoffContract.validate(result.setStatus("TODO")));
 }
 @Test void qaResultReplayKeepsOriginalRecipientsAndDoesNotResend() {
  var review=disposedReview("concession_release");frozenNotice();service.qaDisposed(review,413L,null,345L);
  var capture=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks,times(2)).insert(capture.capture());
  for(var t:capture.getAllValues())when(tasks.byIdentity(413L,t.getTaskType(),"NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(t);
  service.qaDisposed(review,413L,null,345L);
  verify(tasks,times(2)).insert(any(MesActiveOrderHandoffTaskDO.class));verify(delivery).schedule(argThat(t -> "NCR_DISPOSITION_NOTICE".equals(t.getTaskType())));
 }
 @Test void formalDispositionQueuesReadOnlyOutcome() {
  var review=disposedReview("concession_release");frozenNotice();
  assertDoesNotThrow(()->service.qaDisposed(review,413L,null,345L));
  verify(tasks,times(2)).insert(any(MesActiveOrderHandoffTaskDO.class));verify(delivery).schedule(argThat(t -> "NCR_DISPOSITION_NOTICE".equals(t.getTaskType())));
 }
 @Test void resultRejectsForeignFreezeSnapshotAndDoesNotAddDuplicateLeaderNotice() {
  var review=disposedReview("concession_release");var frozen=frozenNotice();frozen.setTenantId(2L);
  assertThrows(RuntimeException.class,()->service.qaDisposed(review,413L,null,345L));
  verify(tasks,times(1)).insert(any(MesActiveOrderHandoffTaskDO.class));
  frozen.setTenantId(1L);frozen.setCandidateUserSnapshot("341");
  var handoff=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(handoff.capture());
  when(tasks.byIdentity(413L,"QA_DECISION_HANDOFF","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(handoff.getValue());
  service.qaDisposed(review,413L,null,345L);verify(tasks,times(1)).insert(any(MesActiveOrderHandoffTaskDO.class));
 }
 private cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO disposedReview(String disposition) {
  var review=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO()
    .setId(91L).setActiveOrderId(413L).setWorkOrderId(274L).setReviewCode("NCR-91").setReviewStatus("closed").setQaUserId(345L)
    .setClosedAt(LocalDateTime.now()).setDisposition(disposition).setReviewOpinion("QA正式处置意见");review.setTenantId(1L);
  var qa=qaTask(91L);when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(qa);stubClose(qa,345L,91L);
  return review;
 }
 private MesActiveOrderHandoffTaskDO frozenNotice() {
  var frozen=new MesActiveOrderHandoffTaskDO().setId(1900000000000000002L).setActiveOrderId(413L).setWorkOrderId(274L)
    .setTaskType("NCR_FREEZE_NOTICE").setSourceType("NONCONFORMANCE_REVIEW").setSourceId(91L).setRoundId(91L)
    .setCandidateUserSnapshot("341,342,344").setNotificationOnly(true).setStatus("DONE")
    .setActionUrl("/user/profile?activeOrderId=413&reviewId=91&handoffTaskId=1900000000000000002&roundId=91&handoffType=NCR_FREEZE_NOTICE&tab=notifyMessage");
  frozen.setTenantId(1L);when(tasks.byIdentity(413L,"NCR_FREEZE_NOTICE","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(frozen);return frozen;
 }
 private MesActiveOrderHandoffTaskDO qaTask(Long reviewId) {
  return MesActiveOrderHandoffContractTest.review().setTaskType("QA_REVIEW").setSourceType("NONCONFORMANCE_REVIEW")
    .setSourceId(reviewId).setRoundId(reviewId).setCandidateUserSnapshot("345");
 }
 @Test void oldCycleQaCandidateCannotDispose(){order.setActiveStatus("VOID");var task=MesActiveOrderHandoffContractTest.review().setCandidateUserSnapshot("345");when(tasks.byIdentity(413L,"QA_REVIEW","NONCONFORMANCE_REVIEW",91L,91L)).thenReturn(task);assertThrows(RuntimeException.class,()->service.assertQaCanDispose(91L,413L,345L));}
 @Test void voidResultRemainsReadOnlyAfterOrderDeletion(){var t=MesActiveOrderHandoffContractTest.review().setTaskType("QA_DECISION_HANDOFF").setSourceType("NONCONFORMANCE_REVIEW").setSourceId(91L).setRoundId(91L).setCandidateUserSnapshot("341").setStatus("DONE").setReason("void：正式作废").setActionUrl("/user/profile?activeOrderId=413&reviewId=91&handoffTaskId=1900000000000000001&roundId=91&handoffType=QA_DECISION_HANDOFF&tab=notifyMessage");when(tasks.selectById(t.getId())).thenReturn(t);when(orders.selectById(413L)).thenReturn(null);var context=service.navigationContext(t.getId(),341L);assertFalse(context.current());assertFalse(context.processable());assertEquals(91L,context.task().getSourceId());}
 @Test void canceledNotificationNeverResolvesToLatestOrder(){var t=MesActiveOrderHandoffContractTest.review().setStatus("CANCELED");when(tasks.selectById(t.getId())).thenReturn(t);assertThrows(RuntimeException.class,()->service.navigationContext(t.getId(),343L));verifyNoInteractions(events);}
 private MesActiveOrderHandoffTaskDO completedTask(){return MesActiveOrderHandoffContractTest.review().setStatus("DONE").setCompletedBy(343L).setCompletedAt(LocalDateTime.of(2026,10,6,6,30)).setCompletionSourceId(700L).setRowVersion(1);}
 @Test void closedDoneNavigationReturnsOnlyOriginalCompletionWithoutBusinessWrites(){
  var t=completedTask();String original=JsonUtils.toJsonString(t);when(tasks.selectById(t.getId())).thenReturn(t);
  for(String status:List.of("RELEASED","VOID","ARCHIVED")){order.setActiveStatus(status);var c=service.navigationContext(t.getId(),343L);assertSame(t,c.task());assertFalse(c.current());assertFalse(c.processable());assertFalse(c.profileLeaderCorrection());assertEquals(700L,c.task().getCompletionSourceId());assertEquals(original,JsonUtils.toJsonString(t));}
  verify(tasks,times(3)).selectById(t.getId());verifyNoMoreInteractions(tasks);verifyNoInteractions(events,reviews,revisions,delivery);
 }
 @Test void closedDoneCanShowOwnFrozenTaskWithoutReconstructingDeletedSource(){
  var t=completedTask();when(tasks.selectById(t.getId())).thenReturn(t);when(orders.selectById(t.getActiveOrderId())).thenReturn(null);
  var c=service.navigationContext(t.getId(),343L);assertSame(t,c.task());assertFalse(c.current());assertFalse(c.processable());assertEquals(701L,c.task().getRoundId());verifyNoInteractions(events,reviews,revisions,delivery);
 }
 @Test void closedDoneRequiresAllActualCompletionFieldsAndNeverAllowsTodoOrCanceled(){
  order.setActiveStatus("RELEASED");
  for(var t:List.of(completedTask().setCompletedBy(null),completedTask().setCompletedBy(0L),completedTask().setCompletedAt(null),completedTask().setCompletionSourceId(null),completedTask().setCompletionSourceId(0L),completedTask().setStatus("TODO"),completedTask().setStatus("CANCELED"))){when(tasks.selectById(t.getId())).thenReturn(t);assertThrows(RuntimeException.class,()->service.navigationContext(t.getId(),343L));}
  verifyNoInteractions(events,reviews,revisions,delivery);
 }
 @Test void closedDoneRetainsTenantFrozenCandidateAndExactActionSourceRoundGuards(){
  order.setActiveStatus("RELEASED");var wrongTenant=completedTask();wrongTenant.setTenantId(2L);when(tasks.selectById(wrongTenant.getId())).thenReturn(wrongTenant);assertThrows(RuntimeException.class,()->service.navigationContext(wrongTenant.getId(),343L));
  var t=completedTask();when(tasks.selectById(t.getId())).thenReturn(t);assertThrows(RuntimeException.class,()->service.navigationContext(t.getId(),344L));
  for(String url:List.of(t.getActionUrl().replace("activeOrderId=413","activeOrderId=414"),t.getActionUrl().replace("eventId=176","eventId=177"),t.getActionUrl().replace("roundId=701","roundId=702"),t.getActionUrl()+"&eventId=176","https://outside.invalid"+t.getActionUrl())){var altered=completedTask().setActionUrl(url);when(tasks.selectById(altered.getId())).thenReturn(altered);assertThrows(RuntimeException.class,()->service.navigationContext(altered.getId(),343L));}
  verifyNoInteractions(events,reviews,revisions,delivery);
 }
 @Test void activeDoneStillUsesExistingCurrentReadonlySourcePath(){var t=completedTask();when(tasks.selectById(t.getId())).thenReturn(t);var c=service.navigationContext(t.getId(),343L);assertTrue(c.current());assertFalse(c.processable());assertSame(t,c.task());verifyNoInteractions(events,reviews,revisions,delivery);}
 @Test void completedBusinessStatusStillAllowsFormalLeaderContinuation(){order.setBusinessStatus("COMPLETED");when(tasks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());assertDoesNotThrow(()->service.productionLeaderContinued(413L,341L,227L));assertThrows(RuntimeException.class,()->service.productionLeaderContinued(413L,342L,227L));}
 @Test void correctionCompletesOriginalReturnAndCreatesExactRevisionReview(){var t=MesActiveOrderHandoffContractTest.review().setRouteProcessId(91L).setTaskType("PRODUCTION_RETURN").setRoundId(700L).setCandidateUserSnapshot("342");when(tasks.own(1L,342L)).thenReturn(List.of(t));when(tasks.lock(t.getId())).thenReturn(t);when(tasks.selectById(t.getId())).thenReturn(t);when(tasks.close(eq(1L),eq(t.getId()),eq(0),eq("DONE"),eq(342L),eq(800L),any())).thenAnswer(i->{t.setStatus("DONE").setRowVersion(1).setCompletionSourceId(800L);return 1;});
 var previous=review(700L);when(reviews.selectById(700L)).thenReturn(previous);event.setRawPayload("{\"activeOrderId\":413,\"supersededReviewId\":700,\"count\":3}");var revision=MesProProcessPoolEventRevisionDO.builder().id(800L).eventId(176L).revisionStatus("EFFECTIVE").modifiedByUserId(342L).revisionSignatureUserId(342L).revisionSignatureId(902L).revisionSignatureSnapshot("{\"signatureId\":902,\"actorId\":342,\"signedAt\":\"2026-10-05T10:30:00\"}").afterPayload(event.getRawPayload()).changeReason("本人核对后改值").build();revision.setTenantId(1L);when(revisions.selectById(800L)).thenReturn(revision);
 service.completeReturnAndScheduleReview(176L,700L,800L,342L);assertEquals("DONE",t.getStatus());var c=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(c.capture());assertEquals(176L,c.getValue().getSourceId());assertEquals(800L,c.getValue().getRoundId());assertEquals("341",c.getValue().getCandidateUserSnapshot());verify(corrections).verifyRevision(event,previous,revision,342L);assertEquals("REJECTED",previous.getReviewStatus());}
 @Test void formalLeaderPqcCorrectionClosesOriginalReturnWithActualLeaderAndFreezesExplicitSource(){pqcSource();var previous=review(700L).setLeaderType("PQC").setLeaderUserId(343L);when(reviews.selectById(700L)).thenReturn(previous);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(previous);var revision=new MesProProcessPoolEventRevisionDO().setId(800L).setEventId(176L).setChangeReason("原责任组长正式更正");when(revisions.selectById(800L)).thenReturn(revision);when(revisions.selectListByEventId(176L)).thenReturn(List.of(revision));when(owners.originalActor(event)).thenReturn(344L);var returned=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_RETURN").setRoundId(700L).setCandidateUserSnapshot("344");when(tasks.byIdentity(413L,"PQC_RETURN","PROCESS_POOL_EVENT",176L,700L)).thenReturn(returned);when(tasks.lock(returned.getId())).thenReturn(returned);when(tasks.selectById(returned.getId())).thenReturn(returned);when(tasks.close(eq(1L),eq(returned.getId()),eq(0),eq("DONE"),eq(343L),eq(800L),any())).thenAnswer(i->{returned.setStatus("DONE").setRowVersion(1).setCompletedBy(343L).setCompletionSourceId(800L);return 1;});service.completeLeaderPqcCorrectionAndScheduleReview(176L,700L,800L,343L);assertEquals(343L,returned.getCompletedBy());var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());assertEquals("PQC_REVIEW",captured.getValue().getTaskType());assertEquals("343",captured.getValue().getCandidateUserSnapshot());assertEquals(343L,captured.getValue().getInitiatedBy());assertTrue(captured.getValue().getResponsibilitySnapshotJson().contains("LEADER_PQC_CORRECTION"));assertPqcStage(captured.getValue(),800L);verify(corrections).verifyLeaderPqcRevision(event,previous,revision,343L);}
  @Test void submittedPqcReviewUsesFormalTaskStageWithoutMutatingQaEvent(){
   pqcSource();when(owners.originalActor(event)).thenReturn(344L);
   when(owners.pqcLeader(event)).thenReturn(343L);
  service.pqcSubmitted(55L,176L,344L);var c=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(c.capture());
  assertEquals("PQC_REVIEW",c.getValue().getTaskType());assertEquals("343",c.getValue().getCandidateUserSnapshot());assertPqcStage(c.getValue(),176L);
  verify(owners).pqcLeader(event);assertNull(event.getRouteProcessId());assertNull(event.getProcessId());assertEquals(985L,event.getQaProcessId());
 }
 @Test void rejectedPqcReviewCreatesOnlyTheOriginalTaskStageReturn(){
  pqcSource();var rejected=review(700L).setLeaderType("PQC").setLeaderUserId(343L).setReviewSignatureUserId(343L);
  when(reviews.selectById(700L)).thenReturn(rejected);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
  var reviewTask=MesActiveOrderHandoffContractTest.review().setRoundId(176L);
  when(tasks.byIdentity(413L,"PQC_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(reviewTask);stubClose(reviewTask,343L,700L);
  when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER",344L,1L));
  service.reviewed(176L,700L);var c=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(c.capture());
  assertEquals("PQC_RETURN",c.getValue().getTaskType());assertEquals("344",c.getValue().getCandidateUserSnapshot());assertPqcStage(c.getValue(),700L);
  assertEquals("TODO",c.getValue().getStatus());assertFalse(c.getValue().getNotificationOnly());verifyNoInteractions(delivery);
  assertTrue(c.getValue().getReason().startsWith(rejected.getReviewRemark()));assertEquals("DONE",reviewTask.getStatus());
  verify(owners,never()).pqcLeader(any());assertNull(event.getRouteProcessId());assertNull(event.getProcessId());
 }
 @Test void approvedPqcTaskAlreadyConfirmedByAggregationClosesItsReviewWithoutCreatingReturn(){
  pqcSource().setTaskStatus("CONFIRMED");var approved=review(700L).setLeaderType("PQC").setLeaderUserId(343L).setReviewSignatureUserId(343L).setReviewStatus("APPROVED");
  when(reviews.selectById(700L)).thenReturn(approved);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(approved);
  var reviewTask=MesActiveOrderHandoffContractTest.review().setRoundId(176L);when(tasks.byIdentity(413L,"PQC_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(reviewTask);stubClose(reviewTask,343L,700L);
  service.reviewed(176L,700L);assertEquals("DONE",reviewTask.getStatus());verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);assertNull(event.getProcessId());assertNull(event.getRouteProcessId());
 }

 @Test void productionApprovalDoesNotRequireOrCreatePqcHandoff() {
  var approved=review(700L).setReviewStatus("APPROVED");when(reviews.selectById(700L)).thenReturn(approved);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(approved);
  var reviewTask=MesActiveOrderHandoffContractTest.review().setRouteProcessId(91L).setTaskType("PRODUCTION_REVIEW").setRoundId(176L).setCandidateUserSnapshot("341");when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(reviewTask);stubClose(reviewTask,341L,700L);
  when(tasks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
  service.reviewed(176L,700L);
  assertEquals("DONE",reviewTask.getStatus());
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
 void successfulPqcSubmissionCreatesReviewWithoutReceptionNotification(boolean self) {
  pqcSource();Long actor=self?343L:344L;event.setActualEmployeeId(actor).setSignatureUserId(actor);when(owners.originalActor(event)).thenReturn(actor);
  when(owners.pqcLeader(event)).thenReturn(343L);
  service.pqcSubmitted(55L,176L,actor);
  var c=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(c.capture());
  assertEquals("PQC_REVIEW",c.getValue().getTaskType());assertEquals("343",c.getValue().getCandidateUserSnapshot());assertPqcStage(c.getValue(),176L);
  verify(tasks,never()).close(any(),any(),any(),any(),any(),any(),any());
  verify(delivery).schedule(c.getValue());
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"missingSignature","wrongSignatureActor","confirmedBeforeSubmit","missingLeader"})
 void invalidSubmissionCannotCreatePqcReview(String defect) {
  var pqc=pqcSource();when(owners.originalActor(event)).thenReturn(344L);when(owners.pqcLeader(event)).thenReturn(343L);
  switch(defect) {
   case "missingSignature" -> when(owners.originalActor(event)).thenThrow(new IllegalStateException("missing signature"));
   case "wrongSignatureActor" -> when(owners.originalActor(event)).thenReturn(345L);
   case "confirmedBeforeSubmit" -> pqc.setTaskStatus("CONFIRMED");
   case "missingLeader" -> when(owners.pqcLeader(event)).thenThrow(new IllegalStateException("missing leader"));
  }
  assertThrows(RuntimeException.class,()->service.pqcSubmitted(55L,176L,344L));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
 void ownPqcCorrectionPreservesExactReturnedStageAndRejectsAlteredStage(boolean alteredReturn){
  pqcSource();var returned=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_RETURN").setRoundId(700L).setCandidateUserSnapshot("344");
  if(alteredReturn)returned.setRouteProcessId(92L);
  when(tasks.own(1L,344L)).thenReturn(List.of(returned));stubClose(returned,344L,800L);
  var previous=review(700L).setLeaderType("PQC").setLeaderUserId(343L);when(reviews.selectById(700L)).thenReturn(previous);
  event.setRawPayload("{\"activeOrderId\":413,\"pqcTaskId\":55,\"supersededReviewId\":700,\"inspectionQuantity\":3}");
  var revision=MesProProcessPoolEventRevisionDO.builder().id(800L).eventId(176L).revisionStatus("EFFECTIVE").modifiedByUserId(344L).revisionSignatureUserId(344L).revisionSignatureId(902L).revisionSignatureSnapshot("{\"signatureId\":902,\"actorId\":344,\"signedAt\":\"2026-10-05T10:30:00\"}").afterPayload(event.getRawPayload()).changeReason("本人核对后改值").build();revision.setTenantId(1L);when(revisions.selectById(800L)).thenReturn(revision);
  if(alteredReturn){assertThrows(RuntimeException.class,()->service.completeReturnAndScheduleReview(176L,700L,800L,344L));assertEquals("TODO",returned.getStatus());verify(tasks,never()).close(any(),any(),any(),any(),any(),any(),any());verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);return;}
  service.completeReturnAndScheduleReview(176L,700L,800L,344L);var c=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(c.capture());
  assertEquals("PQC_REVIEW",c.getValue().getTaskType());assertEquals("343",c.getValue().getCandidateUserSnapshot());assertEquals("DONE",returned.getStatus());assertPqcStage(c.getValue(),800L);
  assertEquals("OWN_RETURN_CORRECTION",JsonUtils.parseTree(c.getValue().getResponsibilitySnapshotJson()).path("correctionOrigin").asText());verify(corrections).verifyRevision(event,previous,revision,344L);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"callerTask","orderCycle","orderWorkOrder","orderRoute","orderTenant","taskTenant","missingQaProcess","productionProcess","taskRoute","missingRegulation"})
 void pqcStageMismatchStopsBeforeHandoffWrites(String defect){
  var source=pqcSource();when(owners.originalActor(event)).thenReturn(344L);
  Long callerTask=55L;
  switch(defect){
   case "callerTask" -> callerTask=56L;
   case "orderCycle" -> order.setId(414L);
   case "orderWorkOrder" -> order.setWorkOrderId(275L);
   case "orderRoute" -> order.setRouteId(99L);
   case "orderTenant" -> order.setTenantId(2L);
   case "taskTenant" -> source.setTenantId(2L);
   case "missingQaProcess" -> source.setQaProcessId(null);
   case "productionProcess" -> source.setProcessId(16L);
   case "taskRoute" -> source.setRouteId(99L);
   case "missingRegulation" -> source.setRegulationVersionId(null);
   default -> throw new IllegalArgumentException(defect);
  }
  Long actualCaller=callerTask;assertThrows(RuntimeException.class,()->service.pqcSubmitted(actualCaller,176L,344L));
  verify(tasks,never()).selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));verify(tasks,never()).close(any(),any(),any(),any(),any(),any(),any());verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
 MesPqcInspectionTaskDO pqcSource(){event.setEventType("PQC_INSPECTION").setRouteProcessId(null).setProcessId(null).setQaProcessId(985L).setActualEmployeeId(344L).setSignatureUserId(344L).setWorkOrderId(274L).setRouteId(98L).setFeedbackSourceType("MES_PQC_INSPECTION_TASK").setFeedbackSourceId(55L).setRawPayload("{\"activeOrderId\":413,\"pqcTaskId\":55}");var source=MesActiveOrderHandoffOwnerResolverTest.pqcTask().setBusinessDate(order.getJoinedAt().toLocalDate()).setInspectionGroupNo(1).setRoundNo(1);when(owners.pqcTask(event)).thenReturn(source);return source;}
 void stubClose(MesActiveOrderHandoffTaskDO task,Long actor,Long source){when(tasks.lock(task.getId())).thenReturn(task);when(tasks.selectById(task.getId())).thenReturn(task);when(tasks.close(eq(1L),eq(task.getId()),eq(0),eq("DONE"),eq(actor),eq(source),any())).thenAnswer(i->{task.setStatus("DONE").setRowVersion(1).setCompletedBy(actor).setCompletionSourceId(source);return 1;});}
 void assertPqcStage(MesActiveOrderHandoffTaskDO task,Long round){assertEquals(413L,task.getActiveOrderId());assertEquals(274L,task.getWorkOrderId());assertNull(task.getRouteProcessId());assertEquals(176L,task.getSourceId());assertEquals(round,task.getRoundId());var snapshot=JsonUtils.parseTree(task.getResponsibilitySnapshotJson());assertFalse(snapshot.hasNonNull("processId"));assertFalse(snapshot.hasNonNull("routeProcessId"));assertEquals("整单",snapshot.path("processName").asText());assertEquals(55L,snapshot.path("pqcTaskId").longValue());assertEquals(985L,snapshot.path("qaProcessId").longValue());assertEquals(17L,snapshot.path("routeVersionId").longValue());assertEquals(19L,snapshot.path("regulationVersionId").longValue());assertTrue(task.getReason().contains("工序：整单"));}

 static MesProcessPoolSubmissionReviewDO review(Long id){var r=MesProcessPoolSubmissionReviewDO.builder().id(id).eventId(176L).leaderUserId(341L).reviewSignatureUserId(341L).reviewSignatureId(905L).reviewStatus("REJECTED").reviewRemark("次数错误，请本人核对").reviewedAt(LocalDateTime.of(2026,10,5,10,0)).reviewRound(0).build();r.setTenantId(1L);return r;}

 @Test void archivedSourceReviewPreservesAllocationWithoutPqcReceptionNotification(){
  order.setActiveStatus("ARCHIVED");var approved=review(700L).setReviewStatus("APPROVED");
  when(reviews.selectById(700L)).thenReturn(approved);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(approved);
  var sourceTask=MesActiveOrderHandoffContractTest.review().setRouteProcessId(91L).setTaskType("PRODUCTION_REVIEW").setRoundId(176L).setCandidateUserSnapshot("341")
      .setStatus("DONE").setCompletionSourceId(700L);
  when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(sourceTask);when(tasks.lock(sourceTask.getId())).thenReturn(sourceTask);
  var target=MesProcessPoolActiveOrderDO.builder().id(414L).workOrderId(275L).routeId(98L).leaderUserId(341L).activeStatus("ACTIVE").build();target.setTenantId(1L);
  when(orders.selectByIdForUpdate(414L)).thenReturn(target);
  var allocation=MesProcessPoolReportAllocationDO.builder().id(772L).eventId(176L).activeOrderId(414L).workOrderId(275L).routeProcessId(91L).processId(15L)
      .allocatedQuantity(new java.math.BigDecimal("120")).lifecycleStatus("CURRENT").build();
  var allocations=mock(MesProcessPoolReportAllocationMapper.class);ReflectionTestUtils.setField(service,"allocations",allocations);
  when(allocations.selectListByEventIdForUpdate(176L)).thenReturn(List.of(allocation));
  var pqc=(MesPqcInspectionTaskMapper)ReflectionTestUtils.getField(service,"pqcTasks");
  var inspection=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO().setId(56L).setActiveOrderId(414L)
      .setWorkOrderId(275L).setRouteId(98L).setRouteProcessId(91L).setProcessId(15L).setTaskStatus("PENDING");inspection.setTenantId(1L);
  when(pqc.selectInitialListByActiveOrderId(414L)).thenReturn(List.of(inspection));
  var workOrders=(cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper)ReflectionTestUtils.getField(service,"workOrders");
  var wo=cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(275L).code("TARGET-B").build();wo.setTenantId(1L);when(workOrders.selectById(275L)).thenReturn(wo);
  service.allocationReviewed(176L,700L,List.of(allocation));
  verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
  assertEquals("DONE",sourceTask.getStatus());assertEquals(700L,sourceTask.getCompletionSourceId());verify(pqc,never()).selectInitialListByActiveOrderId(413L);
 }
 @Test void profileReturnHasActionableExactLeaderCorrectionThenIndependentReviewRound(){
  event.setWorkOrderId(274L);when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("MES_EMPLOYEE_PROFILE",342L,1L));
  when(owners.profileProductionLeader(event)).thenReturn(341L);
  when(reviews.selectById(699L)).thenReturn(review(699L).setLeaderType("PRODUCTION").setReviewStatus("APPROVED"));
  var previous=review(700L).setLeaderType("PRODUCTION").setReviewRound(1).setSupersededReviewId(699L);when(reviews.selectById(700L)).thenReturn(previous);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(previous);
  var original=MesActiveOrderHandoffContractTest.review().setRouteProcessId(91L).setTaskType("PRODUCTION_REVIEW").setRoundId(176L).setCandidateUserSnapshot("341");
  when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(original);when(tasks.lock(original.getId())).thenReturn(original);when(tasks.selectById(original.getId())).thenReturn(original);
  original.setStatus("DONE").setCompletionSourceId(699L).setCompletedBy(341L).setRowVersion(1);
  service.reviewed(176L,700L);var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
  var returned=captured.getValue();assertEquals("341",returned.getCandidateUserSnapshot());assertFalse(returned.getNotificationOnly());assertTrue(returned.getResponsibilitySnapshotJson().contains("LEADER_PROFILE_RETURN"));
  when(tasks.selectById(returned.getId())).thenReturn(returned);when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT_REJECTED_REVIEW",176L,700L)).thenReturn(returned);when(tasks.lock(returned.getId())).thenReturn(returned);
  assertTrue(service.navigationContext(returned.getId(),341L).profileLeaderCorrection());
  assertThrows(RuntimeException.class,()->service.navigationContext(returned.getId(),342L));
  var revision=MesProProcessPoolEventRevisionDO.builder().id(800L).eventId(176L).modifiedByUserId(341L).revisionSignatureUserId(341L).revisionSignatureId(902L).revisionStatus("EFFECTIVE").build();revision.setTenantId(1L);
  when(revisions.selectById(800L)).thenReturn(revision);when(revisions.selectListByEventId(176L)).thenReturn(List.of(revision));
  when(tasks.close(eq(1L),eq(returned.getId()),eq(0),eq("DONE"),eq(341L),eq(800L),any())).thenAnswer(i->{returned.setStatus("DONE").setRowVersion(1).setCompletionSourceId(800L);return 1;});
  service.completeProfileLeaderCorrection(176L,700L,800L,341L);verify(corrections).verifyProfileLeaderRevision(event,previous,revision,341L);
  var rounds=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks,times(2)).insert(rounds.capture());var pending=rounds.getAllValues().get(1);
  assertEquals(800L,pending.getRoundId());assertEquals("341",pending.getCandidateUserSnapshot());assertFalse(pending.getNotificationOnly());assertTrue(pending.getResponsibilitySnapshotJson().contains("LEADER_PROFILE_CORRECTION"));
  when(tasks.selectById(pending.getId())).thenReturn(pending);when(corrections.find(event,previous)).thenReturn(revision);
  var context=service.navigationContext(pending.getId(),341L);assertTrue(context.processable());assertFalse(context.profileLeaderCorrection());
  when(corrections.find(event,previous)).thenReturn(null);assertThrows(RuntimeException.class,()->service.navigationContext(pending.getId(),341L));
  assertEquals("REJECTED",previous.getReviewStatus());assertEquals(342L,event.getSignatureUserId());assertEquals(901L,event.getSignatureId());
 }

 @Test void equalPqcSignedRoundNavigatesOnlyAfterActualCorrectionResolverAcceptsLatestRevision(){
  pqcSource();var previous=review(176L).setLeaderType("PQC").setLeaderUserId(343L);
  when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(previous);
  var task=MesActiveOrderHandoffContractTest.review().setTaskType("PQC_REVIEW")
      .setSourceType(MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION).setSourceId(176L).setRoundId(176L).setCandidateUserSnapshot("343");
  task.setActionUrl(task.getActionUrl().replace("roundId=701","roundId=176"));
  when(tasks.selectById(task.getId())).thenReturn(task);
  var revision=new MesProProcessPoolEventRevisionDO().setId(176L).setEventId(176L);
  when(corrections.find(event,previous)).thenReturn(revision);
  var context=service.navigationContext(task.getId(),343L);assertTrue(context.processable());assertFalse(context.profileLeaderCorrection());
  verify(corrections).find(event,previous);assertNull(event.getProcessId());assertNull(event.getRouteProcessId());
  when(corrections.find(event,previous)).thenReturn(null);assertThrows(RuntimeException.class,()->service.navigationContext(task.getId(),343L));
  when(corrections.find(event,previous)).thenReturn(new MesProProcessPoolEventRevisionDO().setId(177L));
  assertThrows(RuntimeException.class,()->service.navigationContext(task.getId(),343L));
  assertEquals("REJECTED",previous.getReviewStatus());verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));
 }


 @Test void reviewerSnapshotSurvivesPersonnelChangesWithoutReceptionTask() {
   pqcSource();when(owners.originalActor(event)).thenReturn(344L);when(owners.pqcLeader(event)).thenReturn(343L);
   service.pqcSubmitted(55L,176L,344L);
   var capture=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(capture.capture());var review=capture.getValue();
   when(owners.pqcLeader(event)).thenThrow(new IllegalStateException("personnel changed"));
   when(tasks.byIdentity(413L,"PQC_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(review);
   assertDoesNotThrow(()->service.assertCanReviewPqcEvent(176L,null,343L));
   assertThrows(RuntimeException.class,()->service.assertCanReviewPqcEvent(176L,null,344L));
   when(tasks.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(review));
   when(events.selectBatchIds(anyCollection())).thenReturn(List.of(event));when(orders.selectBatchIds(anyCollection())).thenReturn(List.of(order));
   var batchPqc=mock(MesPqcInspectionTaskMapper.class);ReflectionTestUtils.setField(owners,"pqcTasks",batchPqc);
   when(batchPqc.selectBatchIds(anyCollection())).thenReturn(List.of(MesActiveOrderHandoffOwnerResolverTest.pqcTask()));
   when(owners.frozenPqcReviewEventIds(anyList(),anyList(),anyLong())).thenCallRealMethod();
   assertEquals(Set.of(176L),service.listOwnPqcReviewEventIds(343L));
   verify(owners,times(1)).pqcLeader(event);
 }
 @Test void missingInspectorPermissionPreventsReviewCreation() {
   pqcSource();when(owners.originalActor(event)).thenReturn(344L);
   doThrow(new IllegalStateException("PQC grant missing")).when(owners).qualifiedPqcSubmitter(344L);
   assertThrows(RuntimeException.class,()->service.pqcSubmitted(55L,176L,344L));
   verify(tasks,never()).insert(any(MesActiveOrderHandoffTaskDO.class));verifyNoInteractions(delivery);
 }
  @Test void exactSignedReviewRoundAndDoneReplayKeepFrozenResponsibility(){
   pqcSource();when(owners.originalActor(event)).thenReturn(344L);when(owners.pqcLeader(event)).thenReturn(343L);
   service.pqcSubmitted(55L,176L,344L);var capture=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(capture.capture());var review=capture.getValue();
   review.setSourceType(MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION).setRoundId(800L).setStatus("DONE");
   var n=(com.fasterxml.jackson.databind.node.ObjectNode)JsonUtils.parseTree(review.getResponsibilitySnapshotJson());n.put("sourceType",MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION).put("roundId",800L);review.setResponsibilitySnapshotJson(n.toString());
   review.setActionUrl(review.getActionUrl().replace("roundId=176","roundId=800"));
   var revision=new MesProProcessPoolEventRevisionDO().setId(800L).setEventId(176L).setRevisionStatus("EFFECTIVE");revision.setTenantId(1L);when(revisions.selectById(800L)).thenReturn(revision);
   when(tasks.byIdentity(413L,"PQC_REVIEW",MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION,176L,800L)).thenReturn(review);
   assertDoesNotThrow(()->service.assertCanReviewPqcEvent(176L,800L,343L));assertThrows(RuntimeException.class,()->service.assertCanReviewPqcEvent(176L,null,343L));
   revision.setTenantId(2L);assertThrows(RuntimeException.class,()->service.assertCanReviewPqcEvent(176L,800L,343L));
  }

  @Test void equalEventReviewAndRevisionIdsPersistIndependentRoundsAndReplaySameRound() throws Exception {
  var fixture=new cn.iocoder.yudao.module.mes.service.pro.MesSa36Sa38MapperFixture();
  var ds=fixture.dataSource;
  var jdbc=fixture.jdbc;
  MesActiveOrderHandoffInitialScopeMapperTest.executionTables(fixture);
  jdbc.update("INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,work_order_id,active_status,business_status) VALUES(413,1,274,'ACTIVE','ACTIVE')");
  jdbc.execute("CREATE TABLE mes_active_order_handoff_task(id BIGINT PRIMARY KEY,tenant_id BIGINT,active_order_id BIGINT,work_order_id BIGINT,route_process_id BIGINT,task_type VARCHAR(40),source_type VARCHAR(40),source_id BIGINT,round_id BIGINT,candidate_user_snapshot VARCHAR(100),responsibility_snapshot_json VARCHAR(5000),initiated_by BIGINT,notification_only BOOLEAN,status VARCHAR(20),action_url VARCHAR(1000),reason VARCHAR(2000),row_version INT,completed_by BIGINT,completion_source_id BIGINT,completed_at TIMESTAMP,due_time TIMESTAMP,overdue_notified_at TIMESTAMP,creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,deleted BOOLEAN DEFAULT FALSE,UNIQUE(tenant_id,active_order_id,task_type,source_type,source_id,round_id))");
  var config=new com.baomidou.mybatisplus.core.MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);config.addMapper(MesActiveOrderHandoffTaskMapper.class);
  config.addInterceptor(new MesActiveOrderHandoffInitialScopeMapperTest.BinaryCastForH2());
  var factory=new com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);
  var session=new org.mybatis.spring.SqlSessionTemplate(factory.getObject());var realTasks=session.getMapper(MesActiveOrderHandoffTaskMapper.class);
  ReflectionTestUtils.setField(service,"tasks",realTasks);
  var realResolver=new MesSignedReturnCorrectionResolver();
  var evidence=mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesCorrectionSignatureEvidenceReader.class);
  for(var entry:Map.of("tasks",realTasks,"revisions",revisions,"owners",owners,"correctionEvidence",evidence).entrySet())ReflectionTestUtils.setField(realResolver,entry.getKey(),entry.getValue());
  ReflectionTestUtils.setField(service,"correctionResolver",realResolver);
  event.setWorkOrderId(274L);when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("MES_EMPLOYEE_PROFILE",342L,1L));when(owners.profileProductionLeader(event)).thenReturn(341L);
  service.productionSubmitted(413L,176L,342L);service.productionSubmitted(413L,176L,342L);
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM mes_active_order_handoff_task",Integer.class));
  var initialTask=realTasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L);
  assertFalse(initialTask.getNotificationOnly());
  assertTrue(initialTask.getReason().contains("实际发起人"));
  assertFalse(initialTask.getReason().contains("SYSTEM_USER"));
  assertFalse(initialTask.getReason().contains("EDHR-413"));
  var originalApproval=review(175L).setLeaderType("PRODUCTION").setReviewStatus("APPROVED");
  when(reviews.selectById(175L)).thenReturn(originalApproval);
  when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(originalApproval);
  service.reviewed(176L,175L);
  var rejected=review(176L).setLeaderType("PRODUCTION").setReviewRound(1).setSupersededReviewId(175L);when(reviews.selectById(176L)).thenReturn(rejected);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
  service.reviewed(176L,176L);service.reviewed(176L,176L);
  var returned=realTasks.byIdentity(413L,"PRODUCTION_REVIEW",MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW,176L,176L);
  assertNotNull(returned);assertEquals("TODO",returned.getStatus());assertTrue(service.navigationContext(returned.getId(),341L).profileLeaderCorrection());
  for (var column : List.of("route_process_id", "actual_employee_id", "signature_user_id"))
   jdbc.execute("ALTER TABLE mes_pro_process_pool_event ADD COLUMN " + column + " BIGINT");
  jdbc.update("INSERT INTO mes_pro_process_pool_event(id,tenant_id,deleted,work_order_id,event_type,route_process_id,actual_employee_id,signature_user_id) VALUES(176,1,0,274,'PRODUCTION_SUBMIT',91,342,342)");
  assertEquals(1,realTasks.pendingProductionReturns(1L,413L,91L).size());
  assertTrue(realTasks.pendingProductionReturns(1L,413L,92L).isEmpty());
  assertEquals(1,realTasks.productionReturnsForSigner(1L,342L,null).size());
  assertTrue(realTasks.productionReturnsForSigner(1L,343L,176L).isEmpty());
  assertTrue(realTasks.productionReturnsForSigner(1L,342L,177L).isEmpty());
  assertTrue(realTasks.productionReturnsForSigner(2L,342L,176L).isEmpty());
  jdbc.execute("CREATE ALIAS FIND_IN_SET FOR '"+MesActiveOrderHandoffInitialScopeMapperTest.class.getName()+".findInSet'");
  assertTrue(service.listOwnReturnTasks(342L,"PRODUCTION").isEmpty());
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM mes_active_order_handoff_task",Integer.class));
  var before=event.getRawPayload();event.setRawPayload("{\"activeOrderId\":413,\"supersededReviewId\":176,\"count\":3}");
  var revision=MesProProcessPoolEventRevisionDO.builder().id(176L).eventId(176L).revisionStatus("EFFECTIVE").modifiedByUserId(341L).revisionSignatureUserId(341L)
    .revisionSignatureId(902L).revisionSignatureSnapshot("{\"signatureId\":902,\"actorId\":341,\"signedAt\":\"2026-10-05T11:00:00\"}")
    .serverRevisionTime(LocalDateTime.of(2026,10,5,11,0)).beforePayload(before).afterPayload(event.getRawPayload()).build();revision.setTenantId(1L);
  when(revisions.selectById(176L)).thenReturn(revision);when(revisions.selectListByEventId(176L)).thenReturn(List.of(revision));
  service.completeProfileLeaderCorrection(176L,176L,176L,341L);service.completeProfileLeaderCorrection(176L,176L,176L,341L);
  var pending=realTasks.byIdentity(413L,"PRODUCTION_REVIEW",MesActiveOrderHandoffContract.EVENT_SIGNED_REVISION,176L,176L);
  assertNotNull(pending);assertNotEquals(returned.getId(),pending.getId());assertEquals("TODO",pending.getStatus());assertEquals("REJECTED",rejected.getReviewStatus());
  assertTrue(realTasks.pendingProductionReturns(1L,413L,91L).isEmpty());
  assertTrue(realTasks.productionReturnsForSigner(1L,342L,176L).isEmpty());
  assertTrue(pending.getResponsibilitySnapshotJson().contains("LEADER_PROFILE_CORRECTION"));assertFalse(service.navigationContext(pending.getId(),341L).profileLeaderCorrection());assertTrue(service.navigationContext(pending.getId(),341L).processable());
  assertEquals(3,jdbc.queryForObject("SELECT COUNT(*) FROM mes_active_order_handoff_task",Integer.class));assertSame(revision,realResolver.find(event,rejected));verify(evidence,atLeastOnce()).require(event,revision);
  assertEquals(342L,event.getSignatureUserId());assertEquals(901L,event.getSignatureId());
  var approved=review(177L).setReviewStatus("APPROVED").setSourceRevisionId(176L).setLeaderType("PRODUCTION");
  when(reviews.selectById(177L)).thenReturn(approved);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(approved);
  service.reviewed(176L,177L);assertEquals("DONE",realTasks.selectById(pending.getId()).getStatus());assertEquals(177L,realTasks.selectById(pending.getId()).getCompletionSourceId());
  assertEquals("DONE",realTasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L).getStatus());
  assertEquals(176L,realTasks.selectById(returned.getId()).getCompletionSourceId());
 }

 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"valid","wrongOldCompletion","wrongOldActor","previousRejected","roundGap","foreignApproval"})
 void approvedProductionCanStartANewRejectedRoundWithoutRewritingOldCompletion(String defect){
  when(owners.submissionIdentity(event)).thenReturn(new MesActiveOrderHandoffOwnerResolver.SubmissionIdentity("SYSTEM_USER",342L,1L));
  var approved=review(7000L).setReviewStatus("APPROVED").setReviewRound(0).setLeaderType("PRODUCTION");
  var rejected=review(7001L).setReviewStatus("REJECTED").setReviewRound(1).setLeaderType("PRODUCTION").setSupersededReviewId(7000L);
  var original=new MesActiveOrderHandoffTaskDO().setId(5L).setStatus("DONE").setCompletedBy(341L).setCompletionSourceId(7000L);original.setTenantId(1L);
  switch(defect){case "wrongOldCompletion"->original.setCompletionSourceId(6999L);case "wrongOldActor"->original.setCompletedBy(999L);case "previousRejected"->approved.setReviewStatus("REJECTED");case "roundGap"->rejected.setReviewRound(2);case "foreignApproval"->approved.setTenantId(2L);case "valid"->{}default->throw new IllegalArgumentException(defect);}
  when(reviews.selectById(7000L)).thenReturn(approved);when(reviews.selectById(7001L)).thenReturn(rejected);when(reviews.selectLatestByEventIdForUpdate(176L)).thenReturn(rejected);
  when(tasks.byIdentity(413L,"PRODUCTION_REVIEW","PROCESS_POOL_EVENT",176L,176L)).thenReturn(original);when(tasks.lock(5L)).thenReturn(original);
  if("valid".equals(defect)){
   service.reviewed(176L,7001L);assertEquals(7000L,original.getCompletionSourceId());
   var captured=ArgumentCaptor.forClass(MesActiveOrderHandoffTaskDO.class);verify(tasks).insert(captured.capture());
   assertEquals("PRODUCTION_REVIEW",captured.getValue().getTaskType());assertEquals(7001L,captured.getValue().getRoundId());
   assertEquals(MesActiveOrderHandoffContract.EVENT_REJECTED_REVIEW,captured.getValue().getSourceType());
   assertEquals("341",captured.getValue().getCandidateUserSnapshot());
   assertTrue(captured.getValue().getResponsibilitySnapshotJson().contains("LEADER_PRODUCTION_RETURN"));
   assertEquals("TODO",captured.getValue().getStatus());assertFalse(captured.getValue().getNotificationOnly());
   verify(tasks,never()).close(any(),eq(5L),any(),any(),any(),any(),any());
  }else assertThrows(RuntimeException.class,()->service.reviewed(176L,7001L));
 }

  @Test void pqcReviewListQueriesLiveSourcesWithoutStaleResetTasksAndRetainsValidHistory() throws Exception {
   var fixture=new cn.iocoder.yudao.module.mes.service.pro.MesSa36Sa38MapperFixture();
   fixture.table(MesActiveOrderHandoffTaskDO.class,"mes_active_order_handoff_task");
   MesActiveOrderHandoffInitialScopeMapperTest.executionTables(fixture);
   ((com.baomidou.mybatisplus.core.MybatisConfiguration)ReflectionTestUtils.getField(fixture,"configuration"))
           .addInterceptor(new MesActiveOrderHandoffInitialScopeMapperTest.BinaryCastForH2());
   fixture.register(MesActiveOrderHandoffTaskMapper.class);var realTasks=fixture.mapper(MesActiveOrderHandoffTaskMapper.class);ReflectionTestUtils.setField(service,"tasks",realTasks);
   for(long id=413;id<=417;id++)fixture.jdbc.update("INSERT INTO mes_pro_process_pool_active_order(id,tenant_id,active_status,deleted,work_order_id,business_status,joined_at) VALUES(?,?,?,?,274,'ACTIVE','2026-12-16 15:00:00')",id,id==416?2:1,id==414?"ARCHIVED":"ACTIVE",id==417);
   for(long id=176;id<=185;id++)if(id!=178)fixture.jdbc.update("INSERT INTO mes_pro_process_pool_event(id,tenant_id,deleted,work_order_id,event_type,feedback_source_type,feedback_source_id) VALUES(?,?,?,274,'PQC_INSPECTION','MES_PQC_INSPECTION_TASK',55)",id,id==180?2:1,id==179);
   fixture.jdbc.update("INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,work_order_id,business_date,inspection_group_no,round_no,submitted_event_id,task_status) VALUES(55,1,413,274,'2026-12-16',1,1,176,'SUBMITTED')");
   var current=listReviewTask(1L,176L,413L,"TODO");var history=listReviewTask(2L,177L,414L,"DONE");
   for(var task:List.of(current,history,listReviewTask(3L,178L,413L,"DONE"),listReviewTask(4L,179L,413L,"TODO"),listReviewTask(5L,180L,413L,"TODO"),listReviewTask(6L,181L,999L,"TODO"),listReviewTask(7L,182L,416L,"DONE"),listReviewTask(8L,183L,417L,"DONE"),listReviewTask(9L,184L,414L,"TODO"),listReviewTask(10L,185L,413L,"CANCELED"),listReviewTask(11L,176L,413L,"TODO").setCandidateUserSnapshot("3343"))){assertEquals(1,realTasks.insert(task));}
   // A signed correction still needs its approved sibling in the authorization set, not in personal TODOs.
   fixture.jdbc.update("INSERT INTO mes_pro_process_pool_event VALUES(186,1,274,'PQC_INSPECTION','MES_PQC_INSPECTION_TASK',56,0),(187,1,274,'PQC_INSPECTION','MES_PQC_INSPECTION_TASK',57,0)");
   fixture.jdbc.update("INSERT INTO mes_pqc_inspection_task(id,tenant_id,active_order_id,work_order_id,business_date,inspection_group_no,round_no,submitted_event_id,task_status) VALUES(56,1,413,274,'2026-12-16',1,1,186,'CONFIRMED'),(57,1,413,274,'2026-12-16',1,2,187,'CONFIRMED')");
   assertEquals(1, realTasks.insert(listReviewTask(12L,186L,413L,"DONE")));
   assertEquals(1, realTasks.insert(listReviewTask(13L,187L,413L,"DONE")));
   fixture.jdbc.execute("CREATE ALIAS FIND_IN_SET FOR '"+MesActiveOrderHandoffInitialScopeMapperTest.class.getName()+".findInSet'");
   when(events.selectBatchIds(anyCollection())).thenAnswer(i->i.<Collection<Long>>getArgument(0).stream().map(id->new MesProProcessPoolEventDO().setId(id)).toList());
   when(owners.frozenPqcReviewEventIds(anyList(),anyList(),eq(343L))).thenAnswer(i->i.<List<MesActiveOrderHandoffTaskDO>>getArgument(0).stream().map(MesActiveOrderHandoffTaskDO::getSourceId).collect(java.util.stream.Collectors.toSet()));
   assertEquals(Set.of(176L,186L),service.listOwnPqcReviewEventIds(343L,null,null,null,false));
   assertEquals(Set.of(176L,186L),service.validateOwnPqcReviewEvents(343L,Set.of(176L,186L,187L)));
   assertEquals(List.of(176L),service.listOwnTasks(343L).stream().map(MesActiveOrderHandoffTaskDO::getSourceId).toList());
   assertFalse(realTasks.isCurrentTodo(1L,12L));
   assertEquals(Set.of(176L,177L,184L,185L,186L,187L),service.listOwnPqcReviewEventIds(343L,null,null,null,true));
   assertEquals(Set.of(185L),service.listOwnPqcReviewEventIds(343L,185L,null));
   verify(events,times(2)).selectBatchIds(Set.of(176L,186L));
   verify(events).selectBatchIds(Set.of(176L,177L,184L,185L,186L,187L));
   assertEquals(13,fixture.jdbc.queryForObject("SELECT COUNT(*) FROM mes_active_order_handoff_task",Integer.class));
   // A live row with corrupt frozen identity is still rejected, rather than removed by the source filter.
   current.setActionUrl(current.getActionUrl().replace("roundId=176","roundId=999"));assertEquals(1,realTasks.updateById(current));
   assertThrows(RuntimeException.class,()->service.listOwnPqcReviewEventIds(343L));
  }
  MesActiveOrderHandoffTaskDO listReviewTask(Long id,Long sourceId,Long activeId,String status){
   var task=new MesActiveOrderHandoffTaskDO().setId(id).setActiveOrderId(activeId).setWorkOrderId(274L).setRouteProcessId(null).setTaskType("PQC_REVIEW").setSourceType("PROCESS_POOL_EVENT").setSourceId(sourceId).setRoundId(sourceId).setCandidateUserSnapshot("343").setStatus(status).setRowVersion(0);
   task.setTenantId(1L);task.setActionUrl("/mes/pro/process-pool/pqc-leader?activeOrderId="+activeId+"&eventId="+sourceId+"&handoffTaskId="+id+"&roundId="+sourceId+"&handoffType=PQC_REVIEW");return task;
  }

}
