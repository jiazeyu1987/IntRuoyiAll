package cn.iocoder.yudao.module.bpm.service.task;
import cn.iocoder.yudao.module.bpm.dal.mysql.task.BpmSupervisorHandoverMapper;
import cn.iocoder.yudao.module.bpm.controller.admin.task.vo.task.BpmSupervisorHandoverReqVO;
import org.junit.jupiter.api.*;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
/** Actual mapper + shared Spring transaction boundary, not real Flowable engine acceptance. */
class BpmLifecycleHandoverSqlTest {
 JdbcTemplate jdbc; BpmSupervisorHandoverMapper mapper; TransactionTemplate tx;
 @BeforeEach void setup() throws Exception {
  var ds=new JdbcDataSource(); ds.setURL("jdbc:h2:mem:lifecycle_"+System.nanoTime()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
  jdbc=new JdbcTemplate(ds);
  jdbc.execute(Files.readString(Path.of("../sql/mysql/20261202_bpm_lifecycle_handover.sql")).replace("ENGINE=InnoDB DEFAULT CHARSET=utf8mb4",""));
  new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
    new org.springframework.core.io.FileSystemResource("../sql/mysql/20261202_bpm_lifecycle_handover_domains.sql")).execute(ds);
  jdbc.execute("CREATE TABLE ACT_RU_TASK(ID_ VARCHAR(64), ASSIGNEE_ VARCHAR(64), TENANT_ID_ VARCHAR(64))");
  jdbc.update("INSERT INTO ACT_RU_TASK VALUES('task-1','10','1')");
  var f=new SqlSessionFactoryBean(); f.setDataSource(ds);
  var c=new org.apache.ibatis.session.Configuration(); c.addMapper(BpmSupervisorHandoverMapper.class); f.setConfiguration(c);
  mapper=new SqlSessionTemplate(f.getObject()).getMapper(BpmSupervisorHandoverMapper.class);
  tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
 }
 void insert(long tenant,long from,long to,String name) {
  var r=new BpmSupervisorHandoverReqVO().setId("task-1").setPreviousAssigneeUserId(from).setAssigneeUserId(to)
    .setLifecycleDocumentType("TRANSFER").setLifecycleDocumentNo("T-01").setReason("confirmed reason");
  assertEquals(1,mapper.record(tenant,r,name,"process","Previous","Recipient",99L));
 }
 @Test void mineAndCountExcludeOtherTenantsAndNonParticipants() {
  insert(1,10,20,"Approval");insert(1,30,10,"Approval");insert(1,30,40,"Approval");insert(2,10,20,"Approval");
  assertEquals(2,mapper.countMine(1L,10L)); var rows=mapper.mine(1L,10L,0,10);
  assertEquals(2,rows.size()); assertEquals("移入",rows.get(0).get("direction"));assertEquals("移出",rows.get(1).get("direction"));
  assertEquals(1,mapper.mine(1L,10L,1,1).size()); assertEquals(1,mapper.countMine(2L,10L));assertEquals(0,mapper.countMine(1L,999L));
 }
 @Test void failedInsertRollsBackTaskAssigneeOnSharedDatasource() {
  assertThrows(RuntimeException.class,()->tx.execute(s-> {
   assertNotNull(mapper.lockTask("task-1","1"));jdbc.update("UPDATE ACT_RU_TASK SET ASSIGNEE_='20'");
   insert(1,10,20,null); return null;
  }));
  assertEquals("10",jdbc.queryForObject("SELECT ASSIGNEE_ FROM ACT_RU_TASK",String.class));assertEquals(0,mapper.countMine(1L,10L));
 }
 @Test void successfulInsertAndAssigneeCommitTogether() {
  tx.executeWithoutResult(s->{mapper.lockTask("task-1","1");jdbc.update("UPDATE ACT_RU_TASK SET ASSIGNEE_='20'");insert(1,10,20,"Approval");});
  assertEquals("20",jdbc.queryForObject("SELECT ASSIGNEE_ FROM ACT_RU_TASK",String.class));assertEquals(1,mapper.countMine(1L,20L));
 }
 @Test void domainRecordsPreserveSourceAndParticipantIsolation() {
  var r=new cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO()
    .setSourceType("EDHR_TASK").setTaskId("42").setTaskName("填写批记录").setPreviousUserId(10L)
    .setRecipientId(20L).setDocumentType("TRANSFER").setDocumentNo("T-01").setReason("人员转岗").setActorId(99L);
  assertEquals(1,mapper.recordDomain(1L,r,"Previous","Recipient"));
  r.setSourceType("DCC_TASK").setProcessInstanceId("dcc-process");
  assertEquals(1,mapper.recordDomain(1L,r,"Previous","Recipient"));
  assertEquals(1,mapper.recordDomain(2L,r,"Other","Recipient"));
  insert(1,10,20,"Ordinary approval");
  var rows=mapper.mine(1L,20L,0,10);
  assertEquals(3,rows.size());assertEquals("BPM",rows.get(0).get("sourcetype"));
  assertEquals("DCC_TASK",rows.get(1).get("sourcetype"));assertEquals("EDHR_TASK",rows.get(2).get("sourcetype"));
  assertEquals(0,mapper.countMine(1L,99L));assertEquals(1,mapper.countMine(2L,20L));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM bpm_lifecycle_handover WHERE source_type='EDHR_TASK' AND process_instance_id IS NULL",Integer.class));
 }
}
