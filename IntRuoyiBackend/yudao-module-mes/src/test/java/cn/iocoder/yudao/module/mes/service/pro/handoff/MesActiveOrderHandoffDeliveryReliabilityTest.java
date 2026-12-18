package cn.iocoder.yudao.module.mes.service.pro.handoff;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.handoff.*;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApiImpl;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyMessageMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyTemplateDO;
import cn.iocoder.yudao.module.system.service.notify.*;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.notification.MesReleaseTaskNotificationPlatformSender;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
/** Real handoff mapper, H2 transaction and Spring afterCommit/REQUIRES_NEW proxies; real platform idempotent sender/message SQL; audit policy is an isolated boundary. */
class MesActiveOrderHandoffDeliveryReliabilityTest {
 JdbcTemplate jdbc;DataSourceTransactionManager manager;MesActiveOrderHandoffDeliveryMapper mapper;MesActiveOrderHandoffTaskMapper tasks;
 MesActiveOrderHandoffDeliveryService service;MesActiveOrderHandoffDeliveryTransactionService attempts;MesActiveOrderHandoffAudit audit;NotifyMessageSendApi sender;MesActiveOrderHandoffTaskDO task;
 @BeforeEach void fixture()throws Exception{
 var ds=new DriverManagerDataSource("jdbc:h2:mem:handoff_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1","sa","");jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);
 jdbc.execute("CREATE TABLE mes_active_order_handoff_delivery(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT,handoff_task_id BIGINT,user_id BIGINT,business_key VARCHAR(255),template_params_json CLOB,status VARCHAR(16),attempt_count INT,row_version INT,last_attempt_at TIMESTAMP,sent_at TIMESTAMP,system_message_id BIGINT,last_error_summary VARCHAR(512),creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,deleted BOOLEAN DEFAULT FALSE,UNIQUE(tenant_id,handoff_task_id,user_id),UNIQUE(tenant_id,business_key))");
 jdbc.execute("CREATE TABLE system_tenant_notify_message(id BIGINT AUTO_INCREMENT PRIMARY KEY,tenant_id BIGINT NOT NULL,user_id BIGINT NOT NULL,user_type INT NOT NULL,business_key VARCHAR(255),template_id BIGINT,source_template_id BIGINT,template_code VARCHAR(128),template_type INT,template_nickname VARCHAR(255),template_content VARCHAR(12000),template_params VARCHAR(12000),read_status BOOLEAN DEFAULT FALSE,read_time TIMESTAMP,creator VARCHAR(64),updater VARCHAR(64),create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,deleted BOOLEAN DEFAULT FALSE,UNIQUE(tenant_id,business_key))");
 var config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);var factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(new com.baomidou.mybatisplus.core.config.GlobalConfig().setDbConfig(new com.baomidou.mybatisplus.core.config.GlobalConfig.DbConfig().setIdType(com.baomidou.mybatisplus.annotation.IdType.AUTO)).setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler()));com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,new com.baomidou.mybatisplus.core.config.GlobalConfig().setDbConfig(new com.baomidou.mybatisplus.core.config.GlobalConfig.DbConfig().setIdType(com.baomidou.mybatisplus.annotation.IdType.AUTO)).setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler()));config.addMapper(MesActiveOrderHandoffDeliveryMapper.class);config.addMapper(NotifyMessageMapper.class);var sf=Objects.requireNonNull(factory.getObject());var sessions=new SqlSessionTemplate(sf);mapper=sessions.getMapper(MesActiveOrderHandoffDeliveryMapper.class);
 tasks=mock(MesActiveOrderHandoffTaskMapper.class);audit=mock(MesActiveOrderHandoffAudit.class);
 var templates=mock(NotifyTemplateService.class);var template=new NotifyTemplateDO().setId(9001L).setCode(MesActiveOrderHandoffContract.TEMPLATE).setStatus(0).setType(1).setNickname("交接通知").setContent("{reason}").setParams(List.of("activeOrderId","taskName","actionUrl","reason","handoffTaskId","handoffType"));
 when(templates.getNotifyTemplateByCodeFromCache(MesActiveOrderHandoffContract.TEMPLATE)).thenReturn(template);when(templates.formatNotifyTemplateContent(anyString(),anyMap())).thenAnswer(i->i.<Map<String,Object>>getArgument(1).get("reason").toString());
 var messages=new NotifyMessageServiceImpl();ReflectionTestUtils.setField(messages,"notifyMessageMapper",sessions.getMapper(NotifyMessageMapper.class));
 var sendTarget=new NotifySendServiceImpl();ReflectionTestUtils.setField(sendTarget,"notifyTemplateService",templates);ReflectionTestUtils.setField(sendTarget,"notifyMessageService",messages);
 var api=new NotifyMessageSendApiImpl();ReflectionTestUtils.setField(api,"notifySendService",tx(sendTarget));sender=spy(api);
 var platformTarget=new MesReleaseTaskNotificationPlatformSender();ReflectionTestUtils.setField(platformTarget,"notifyMessageSendApi",sender);var platformSender=(MesReleaseTaskNotificationPlatformSender)tx(platformTarget);
 var kernel=new MesActiveOrderHandoffDeliveryTransactionService();ReflectionTestUtils.setField(kernel,"mapper",mapper);ReflectionTestUtils.setField(kernel,"audit",audit);attempts=(MesActiveOrderHandoffDeliveryTransactionService)tx(kernel);
 var target=new MesActiveOrderHandoffDeliveryService();ReflectionTestUtils.setField(target,"mapper",mapper);ReflectionTestUtils.setField(target,"tasks",tasks);ReflectionTestUtils.setField(target,"transactions",attempts);ReflectionTestUtils.setField(target,"platformSender",platformSender);ReflectionTestUtils.setField(target,"audit",audit);service=(MesActiveOrderHandoffDeliveryService)tx(target);
 ReflectionTestUtils.setField(target,"notificationExecutor",(org.springframework.core.task.TaskExecutor)Runnable::run);
 TenantContextHolder.setTenantId(1L);task=MesActiveOrderHandoffContractTest.review().setTaskType("PRODUCTION_HANDOFF")
 .setSourceType("ACTIVE_ORDER").setSourceId(413L).setRoundId(413L).setRouteProcessId(null).setResponsibilitySnapshotJson("{}")
 .setActionUrl("/mes/pro/feedback/edhr-batch-production-fill?activeOrderId=413&cycleId=413&handoffTaskId=1900000000000000001&roundId=413&handoffType=PRODUCTION_HANDOFF");when(tasks.selectById(task.getId())).thenAnswer(i->task);
 when(tasks.isCurrentTodo(1L,task.getId())).thenReturn(true);
 }
 Object tx(Object target){var p=new ProxyFactory(target);p.setProxyTargetClass(true);p.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));return p.getProxy();}
 // Closing the JdbcTemplate connection then retires this isolated database. SHUTDOWN closes
 // the connection before Spring can read SQL warnings and masks otherwise valid assertions.
 @AfterEach void clear(){TenantContextHolder.clear();jdbc.execute("SET DB_CLOSE_DELAY 0");}
 void commit(){new TransactionTemplate(manager).executeWithoutResult(s->service.schedule(task));}
 MesActiveOrderHandoffDeliveryDO row(){return mapper.forTask(1L,task.getId()).get(0);}
 @Test void rollbackRemovesIntentAndNeverCallsPlatform(){assertThrows(IllegalStateException.class,()->new TransactionTemplate(manager).executeWithoutResult(s->{service.schedule(task);throw new IllegalStateException("business failed");}));assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM mes_active_order_handoff_delivery",Integer.class));verifyNoInteractions(sender);assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));}
 @Test void afterBusinessCommitRealPlatformMessageIsIndependentlyCommitted(){commit();assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));Long message=jdbc.queryForObject("SELECT id FROM system_tenant_notify_message",Long.class);assertEquals(message,row().getSystemMessageId());assertEquals("SENT",row().getStatus());}
 @Test void activeOrderJoinNeverCreatesDeliveryOrMessage() {
  task.setResponsibilitySnapshotJson("{\"activeOrderJoin\":true}");commit();
  assertTrue(mapper.forTask(1L,task.getId()).isEmpty());verifyNoInteractions(sender);
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }
 @Test void sameTaskScheduleReplayCreatesZeroDuplicateRows(){commit();commit();assertEquals(1,mapper.forTask(1L,task.getId()).size());assertEquals("SENT",row().getStatus());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));verify(sender,times(1)).sendSingleMessageIdempotentlyToAdmin(any());}
 @Test void failureIsDurableVisibleAndOwnReasonedRetryRecovers(){doThrow(new IllegalStateException("platform unavailable")).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();var failed=row();assertEquals("FAILED",failed.getStatus());assertEquals(1,failed.getAttemptCount());assertEquals("IllegalStateException",failed.getLastErrorSummary());reset(sender);assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,""));assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),344L,"原收件人重试"));service.retry(failed.getId(),failed.getRowVersion(),343L,"原收件人重试");assertEquals("SENT",row().getStatus());assertEquals(2,row().getAttemptCount());}
 @Test void platformSuccessButSentAuditFailureCanRecoverWithoutDuplicateMessage(){var once=new AtomicBoolean(true);doAnswer(i->{if("delivery-sent".equals(i.getArgument(0))&&once.getAndSet(false))throw new IllegalStateException("ACK audit rejected");return null;}).when(audit).append(anyString(),anyString(),anyString(),anyLong(),anyInt(),any(),any(),anyString());commit();var failed=row();assertEquals("FAILED",failed.getStatus());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));service.retry(failed.getId(),failed.getRowVersion(),343L,"恢复真实发送回执");assertEquals("SENT",row().getStatus());assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));verify(sender,times(2)).sendSingleMessageIdempotentlyToAdmin(any());}
 @Test void oldAttemptAckCannotOverwriteNewSent(){doThrow(new IllegalStateException()).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();var failed=row();var first=attempts.recordAttempt(failed.getId(),failed.getRowVersion(),"尝试一");var second=attempts.recordAttempt(failed.getId(),first.getRowVersion(),"尝试二");attempts.recordSent(second.getId(),second.getRowVersion(),903L,"正式成功");assertThrows(RuntimeException.class,()->attempts.recordFailed(first.getId(),first.getRowVersion(),"old failure","旧回执"));assertEquals("SENT",row().getStatus());assertEquals(903L,row().getSystemMessageId());}
 @Test void retiredCycleCannotRetryPendingNotification(){doThrow(new IllegalStateException()).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();var failed=row();task.setStatus("CANCELED");assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,"旧周期重试"));assertEquals("FAILED",row().getStatus());}
 MesActiveOrderHandoffTaskDO productionReview(){
  var review=MesActiveOrderHandoffContractTest.review().setTaskType("PRODUCTION_REVIEW").setRouteProcessId(91L);
  return review.setActionUrl(review.getActionUrl().replace("pqc-leader","production-leader").replace("PQC_REVIEW","PRODUCTION_REVIEW"));
 }
 @Test void productionReviewCreatesNoDeliveryIntentMessageOrAsyncNotification() {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  task=productionReview();commit();commit();
  assertTrue(mapper.forTask(1L,task.getId()).isEmpty());assertTrue(queued.isEmpty());verifyNoInteractions(sender);
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }
 @Test void productionReviewCannotRetryHistoricalNotification() {
  doThrow(new IllegalStateException("offline")).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();
  var failed=row();task=productionReview();clearInvocations(sender);
  assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,"重试历史生产复核通知"));
  assertEquals(failed.getAttemptCount(),row().getAttemptCount());verifyNoInteractions(sender);
 }
 @Test void queuedHistoricalProductionReviewCannotDeliver() {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  commit();task=productionReview();queued.get(0).run();
  verifyNoInteractions(sender);assertEquals("PENDING",row().getStatus());
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }
 @Test void pqcReviewKeepsResponsibilityWithoutNotificationIntentOrPlatformMessage() {
  task=MesActiveOrderHandoffContractTest.review();commit();
  assertTrue(mapper.forTask(1L,task.getId()).isEmpty());verifyNoInteractions(sender);
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }
 @Test void pqcReviewCannotRetryHistoricalNotification() {
  doThrow(new IllegalStateException("offline")).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();
  var failed=row();task=MesActiveOrderHandoffContractTest.review();clearInvocations(sender);
  assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,"重试历史通知"));
  assertEquals(failed.getAttemptCount(),row().getAttemptCount());verifyNoInteractions(sender);
 }
 @Test void queuedHistoricalPqcReviewCannotDeliver() {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  commit();task=MesActiveOrderHandoffContractTest.review();queued.get(0).run();
  verifyNoInteractions(sender);assertEquals("PENDING",row().getStatus());
 }
 @Test void canceledPqcReceptionCannotScheduleNewNotifications() {
  task.setTaskType("PQC_HANDOFF");
  assertThrows(RuntimeException.class,this::commit);
  assertTrue(mapper.forTask(1L,task.getId()).isEmpty());verifyNoInteractions(sender);
 }
 @Test void canceledPqcReceptionCannotRetryHistoricalFailedNotification() {
  doThrow(new IllegalStateException("offline")).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();
  var failed=row();task.setTaskType("PQC_HANDOFF");clearInvocations(sender);
  assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,"重试旧通知"));
  assertEquals(failed.getAttemptCount(),row().getAttemptCount());verifyNoInteractions(sender);
 }
 @Test void committedIntentReturnsBeforeQueuedDeliveryAndRestoresTenantAndActor() {
  var queued=new ArrayList<Runnable>();
  ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  var origin=org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("origin",null,List.of());
  var worker=org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("worker",null,List.of());
  org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(origin);
  try {
   commit();assertEquals("PENDING",row().getStatus());verifyNoInteractions(sender);assertEquals(1,queued.size());
   org.springframework.security.core.context.SecurityContextHolder.clearContext();
   org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(worker);
   TenantContextHolder.setTenantId(2L);
   doAnswer(i->{assertEquals(1L,TenantContextHolder.getTenantId());assertSame(origin,org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());return i.callRealMethod();}).when(sender).sendSingleMessageIdempotentlyToAdmin(any());
   queued.get(0).run();
   assertEquals(2L,TenantContextHolder.getTenantId());assertSame(worker,org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());
   TenantContextHolder.setTenantId(1L);assertEquals("SENT",row().getStatus());
  } finally {org.springframework.security.core.context.SecurityContextHolder.clearContext();}
 }
 @Test void enqueueFailureKeepsCommittedPendingIntentForOwnRetry() {
  ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)r->{throw new java.util.concurrent.RejectedExecutionException("queue full");});
  commit();var pending=row();assertEquals("PENDING",pending.getStatus());assertEquals(0,pending.getAttemptCount());verifyNoInteractions(sender);
  service.retry(pending.getId(),pending.getRowVersion(),343L,"原收件人补发排队失败的通知");assertEquals("SENT",row().getStatus());
 }
 @Test void rolledBackBusinessNeverQueuesDelivery() {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  assertThrows(IllegalStateException.class,()->new TransactionTemplate(manager).executeWithoutResult(s->{service.schedule(task);throw new IllegalStateException("rollback");}));
  assertTrue(queued.isEmpty());assertTrue(mapper.forTask(1L,task.getId()).isEmpty());verifyNoInteractions(sender);
 }
 @Test void cycleCanceledBeforeWorkerRunsCannotDeliverStaleAction() {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  commit();task.setStatus("CANCELED");queued.get(0).run();verifyNoInteractions(sender);assertEquals("PENDING",row().getStatus());
 }
 @Test void completedOrderWithLegacyTodoCannotSendQueuedOrRetriedNotification() {
  var queued=new ArrayList<Runnable>();
  ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  commit();when(tasks.isCurrentTodo(1L,task.getId())).thenReturn(false);
  queued.get(0).run();var pending=row();assertEquals("PENDING",pending.getStatus());
  assertFalse(service.notificationDeliveryEnabled(task));
  assertThrows(RuntimeException.class,()->service.retry(pending.getId(),pending.getRowVersion(),343L,"旧待办重试"));
  assertEquals(0,row().getAttemptCount());verifyNoInteractions(sender);
 }
 @Test void receiptLookupIsScopedToOriginalUserTenantTaskAndLiveRows() {
  jdbc.update("INSERT INTO mes_active_order_handoff_delivery(tenant_id,handoff_task_id,user_id,deleted) VALUES (1,101,343,FALSE),(1,102,344,FALSE),(2,103,343,FALSE),(1,104,343,TRUE),(1,105,343,FALSE)");
  assertEquals(Set.of(101L),service.ownReceiptTaskIds(List.of(101L,102L,103L,104L),343L));
  assertTrue(service.ownReceiptTaskIds(List.of(),343L).isEmpty());
 }
 @Test void listKeepsOwnHistoricalReceiptButHidesRetiredTasksWithoutOne() {
  jdbc.update("INSERT INTO mes_active_order_handoff_delivery(tenant_id,handoff_task_id,user_id,deleted) VALUES (1,101,343,FALSE),(1,102,344,FALSE)");
  var handoff=mock(MesActiveOrderHandoffService.class);
  var ownRows=List.of(
    new MesActiveOrderHandoffTaskDO().setId(101L).setTaskType("QA_DECISION_HANDOFF"),
    new MesActiveOrderHandoffTaskDO().setId(102L).setTaskType("PRODUCTION_REVIEW"),
    new MesActiveOrderHandoffTaskDO().setId(103L).setStatus("TODO").setTaskType("PRODUCTION_HANDOFF").setResponsibilitySnapshotJson("{}"),
    new MesActiveOrderHandoffTaskDO().setId(104L).setTaskType("PRODUCTION_HANDOFF").setResponsibilitySnapshotJson("{\"activeOrderJoin\":true}"));
  when(tasks.isCurrentTodo(1L,103L)).thenReturn(true);
  when(handoff.listOwnTasks(343L)).thenReturn(ownRows);
  var controller=new cn.iocoder.yudao.module.mes.controller.admin.pro.handoff.MesActiveOrderHandoffController();
  ReflectionTestUtils.setField(controller,"handoff",handoff);ReflectionTestUtils.setField(controller,"delivery",service);
  try(var security=mockStatic(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.class)) {
   security.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserId).thenReturn(343L);
   var rows=controller.own(false).getData();
   assertEquals(List.of(101L,102L,103L,104L),rows.stream().map(MesActiveOrderHandoffTaskDO::getId).toList());
   assertFalse(rows.get(0).isNotificationDeliveryEnabled());assertTrue(rows.get(0).isNotificationReceiptAvailable());
   assertFalse(rows.get(1).isNotificationDeliveryEnabled());assertFalse(rows.get(1).isNotificationReceiptAvailable());
   assertFalse(rows.get(3).isNotificationDeliveryEnabled());assertFalse(rows.get(3).isNotificationReceiptAvailable());
   assertTrue(rows.get(2).isNotificationDeliveryEnabled());assertTrue(rows.get(2).isNotificationReceiptAvailable());
  }
  verifyNoInteractions(sender);
 }
 @Test void receiptDeliveryPolicyMatchesAllSupportedHandoffTypes() {
  for(String type:MesActiveOrderHandoffContract.TYPES)
   assertEquals("PRODUCTION_HANDOFF".equals(type),service.notificationDeliveryEnabled(new MesActiveOrderHandoffTaskDO().setId(task.getId()).setStatus("TODO").setTaskType(type).setResponsibilitySnapshotJson("{}")),type);
  assertThrows(RuntimeException.class,()->service.notificationDeliveryEnabled(new MesActiveOrderHandoffTaskDO().setTaskType("UNKNOWN")));
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"NCR_FREEZE_NOTICE","NCR_DISPOSITION_NOTICE","QA_DECISION_HANDOFF"})
 void informationOnlyResultIsDeliveredOnceToOriginalRecipient(String type) {
  task=retiredEdhrTask(type);
  if ("QA_DECISION_HANDOFF".equals(type))
   task.setNotificationOnly(true).setStatus("DONE").setReason("void：已作废")
     .setActionUrl(task.getActionUrl().replace("/mes/pro/process-pool/production-leader","/user/profile")+"&tab=notifyMessage");
  commit();commit();
  assertEquals("SENT",row().getStatus());
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message WHERE user_id=343 AND tenant_id=1",Integer.class));
 }
 MesActiveOrderHandoffTaskDO retiredEdhrTask(String type) {
  if(Set.of("PRODUCTION_RETURN","PQC_RETURN").contains(type)) {
   boolean production="PRODUCTION_RETURN".equals(type);
   var result=MesActiveOrderHandoffContractTest.review().setTaskType(type).setSourceType("PROCESS_POOL_EVENT")
     .setSourceId(176L).setRoundId(700L).setCandidateUserSnapshot("343").setRouteProcessId(production?91L:null)
     .setNotificationOnly(false).setStatus("TODO");
   return result.setActionUrl("/mes/pro/feedback/edhr-batch-"+(production?"production":"pqc")
     +"-fill?activeOrderId=413&eventId=176&handoffTaskId="+result.getId()+"&roundId=700&handoffType="+type
     +"&returnTaskId="+result.getId()+"&rejectedReviewId=700");
  }
  var result=MesActiveOrderHandoffContractTest.review().setTaskType(type).setSourceType("NONCONFORMANCE_REVIEW")
    .setSourceId(91L).setRoundId(91L).setCandidateUserSnapshot("343").setRouteProcessId(null);
  boolean notice=type.startsWith("NCR_");
  String path=notice?"/user/profile":("QA_REVIEW".equals(type)?"/mes/pro/feedback/edhr-nonconformance-review":"/mes/pro/process-pool/production-leader");
  if(notice)result.setNotificationOnly(true).setStatus("DONE");
  return result.setActionUrl(path+"?activeOrderId=413&reviewId=91&handoffTaskId="+result.getId()+"&roundId=91&handoffType="+type+(notice?"&tab=notifyMessage":""));
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"QA_REVIEW","QA_DECISION_HANDOFF","PRODUCTION_RETURN","PQC_RETURN"})
 void retiredEdhrTasksCreateNoNotificationIntentOrMessage(String type) {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  task=retiredEdhrTask(type);commit();commit();
  assertTrue(mapper.forTask(1L,task.getId()).isEmpty());assertTrue(queued.isEmpty());verifyNoInteractions(sender);
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"QA_REVIEW","QA_DECISION_HANDOFF","PRODUCTION_RETURN","PQC_RETURN"})
 void retiredEdhrTasksCannotRetryHistoricalNotification(String type) {
  doThrow(new IllegalStateException("offline")).when(sender).sendSingleMessageIdempotentlyToAdmin(any());commit();
  var failed=row();task=retiredEdhrTask(type);clearInvocations(sender);
  var error=assertThrows(RuntimeException.class,()->service.retry(failed.getId(),failed.getRowVersion(),343L,"历史通知重试"));
  assertTrue(error.getMessage().contains("已停用"));assertEquals(failed.getAttemptCount(),row().getAttemptCount());verifyNoInteractions(sender);
 }
 @org.junit.jupiter.params.ParameterizedTest
 @org.junit.jupiter.params.provider.ValueSource(strings={"QA_REVIEW","QA_DECISION_HANDOFF","PRODUCTION_RETURN","PQC_RETURN"})
 void queuedHistoricalEdhrNotificationCannotDeliver(String type) {
  var queued=new ArrayList<Runnable>();ReflectionTestUtils.setField(service,"notificationExecutor",(org.springframework.core.task.TaskExecutor)queued::add);
  commit();task=retiredEdhrTask(type);queued.get(0).run();
  verifyNoInteractions(sender);assertEquals("PENDING",row().getStatus());
  assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM system_tenant_notify_message",Integer.class));
 }

}
