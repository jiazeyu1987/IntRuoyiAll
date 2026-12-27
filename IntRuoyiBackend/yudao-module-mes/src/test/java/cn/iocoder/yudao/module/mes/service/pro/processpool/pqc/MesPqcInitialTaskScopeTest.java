package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.LongValue;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class MesPqcInitialTaskScopeTest {
    @Test
    void admissionDayIsSharedByProgressFillingAndLockedCompletionWithoutChangingHistory() throws Exception {
        var dataSource = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        var config = new MybatisConfiguration(new Environment("pqc", new JdbcTransactionFactory(), dataSource));
        var plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(() -> new LongValue(7L)));
        config.addInterceptor(plugins);
        config.addMapper(MesPqcInspectionTaskMapper.class);
        config.addMapper(MesPqcProcessInspectionAggregateDetailMapper.class);
        try (var session = new MybatisSqlSessionFactoryBuilder().build(config).openSession();
             var sql = session.getConnection().createStatement()) {
            sql.execute("CREATE TABLE mes_pro_process_pool_active_order (id BIGINT, tenant_id BIGINT, "
                    + "joined_at TIMESTAMP, simulated INT, deleted INT, active_status VARCHAR(20) DEFAULT 'ACTIVE')");
            sql.execute("INSERT INTO mes_pro_process_pool_active_order (id,tenant_id,joined_at,simulated,deleted) VALUES (1, 7, '2026-12-16 22:36:54', 0, 0),"
                    + "(2, 7, '2026-12-17 00:05:00', 0, 0)");
            sql.execute("CREATE TABLE mes_pqc_inspection_task (id BIGINT PRIMARY KEY," + columns(MesPqcInspectionTaskDO.class) + ")");
            sql.execute("CREATE TABLE mes_pqc_process_inspection_aggregate_detail (id BIGINT PRIMARY KEY,"
                    + columns(MesPqcProcessInspectionAggregateDetailDO.class) + ")");
            String insert = "INSERT INTO mes_pqc_inspection_task (id, tenant_id, active_order_id, business_date, "
                    + "inspection_group_no, round_no, deleted, task_status) ";
            sql.execute(insert + "SELECT X,7,1,'2026-12-16',1,1,0,'CONFIRMED' FROM SYSTEM_RANGE(1,46)");
            sql.execute(insert + "SELECT X,7,1,'2026-12-17',1,1,0,CASE WHEN X=47 THEN 'CONFIRMED' ELSE 'PENDING' END "
                    + "FROM SYSTEM_RANGE(47,92)");
            var mapper = session.getMapper(MesPqcInspectionTaskMapper.class);
            var history = mapper.selectListByActiveOrderId(1L);
            assertEquals(92, history.size());
            assertEquals(new BigDecimal("51.086957"), MesPqcInspectionProgress.calculateInspectionProgressPercent(history, 0));
            sql.execute(insert + "VALUES (93,7,1,'2026-12-15',1,1,0,'PENDING'),(94,7,1,'2026-12-16',2,1,0,'PENDING'),"
                    + "(95,7,1,'2026-12-16',1,2,0,'PENDING'),(96,7,2,'2026-12-17',1,1,0,'PENDING'),"
                    + "(97,7,1,'2026-12-16',1,1,0,'CANCELLED'),(98,8,1,'2026-12-16',1,1,0,'PENDING')");
            assertEquals(Set.of(2L), mapper.selectActiveOrderIdsByTaskStatus(List.of(1L, 2L), "PENDING"));
            assertEquals(48, mapper.selectInitialListByActiveOrderIds(List.of(1L, 2L)).size());
            assertEquals(47, mapper.selectInitialListByActiveOrderId(1L).size());
            assertNull(mapper.selectInitialByIdForUpdate(48L));
            var tasks = mapper.selectEffectiveListByActiveOrderIdForUpdate(1L);
            assertEquals(46, tasks.size());
            assertEquals(new BigDecimal("100.000000"), MesPqcInspectionProgress.calculateInspectionProgressPercent(tasks, 0));
            assertEquals(tasks.size(), mapper.selectEffectiveListByActiveOrderId(1L).size());
            sql.execute("INSERT INTO mes_pqc_process_inspection_aggregate_detail (id,tenant_id,active_order_id,pqc_task_id,deleted) "
                    + "VALUES (1,7,1,1,0),(2,7,1,47,0),(3,7,1,999,0)");
            var details = session.getMapper(MesPqcProcessInspectionAggregateDetailMapper.class);
            for (boolean lock : List.of(false, true)) {
                assertEquals(List.of(1L, 999L), details.selectInitialDetails(1L, lock).stream()
                        .map(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId).toList());
            }
            assertEquals(3, details.selectListByActiveOrderId(1L).size());
            sql.execute("UPDATE mes_pqc_inspection_task SET daily_production_quantity=5000,inspection_type='PATROL' WHERE id=47");
            sql.execute("UPDATE mes_pqc_inspection_task SET daily_production_quantity=5000,inspection_type='FIRST' WHERE id=48");
            sql.execute("UPDATE mes_pqc_inspection_task SET daily_production_quantity=5000,inspection_type='FINAL' WHERE id=49");
            session.clearCache();
            assertEquals(48, mapper.selectEffectiveListByActiveOrderId(1L).size());
            assertEquals(5000L, mapper.selectInitialByIdForUpdate(48L).getDailyProductionQuantity());
            assertNull(mapper.selectInitialByIdForUpdate(49L));
            assertEquals(List.of(1L, 47L, 999L), details.selectInitialDetails(1L, true).stream()
                    .map(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId).toList());
            sql.execute("CREATE TABLE mes_pro_active_order_dirty (tenant_id BIGINT, active_order_id BIGINT, "
                    + "writer BIGINT, PRIMARY KEY (tenant_id, active_order_id))");
            String migration = java.nio.file.Files.readString(java.nio.file.Path.of(
                    "../sql/mysql/20261217_mes_pqc_initial_task_summary.sql"));
            sql.execute(migration);
            sql.execute(migration);
            try (var keys = sql.executeQuery("SELECT tenant_id, active_order_id FROM mes_pro_active_order_dirty")) {
                assertTrue(keys.next());
                assertEquals(7L, keys.getLong(1));
                assertEquals(1L, keys.getLong(2));
                assertFalse(keys.next());
            }
            tasks.get(0).setTaskStatus("SUBMITTED");
            assertEquals(new BigDecimal("97.826087"), MesPqcInspectionProgress.calculateInspectionProgressPercent(tasks, 0));
            assertEquals(new BigDecimal("100.000000"), MesPqcInspectionProgress.calculateInspectionProgressPercent(
                    tasks, 0, Set.of(tasks.get(0).getId())));
            assertTrue(MesPqcInspectionProgress.calculateInspectionProgressPercent(tasks, 1,
                    Set.of(tasks.get(0).getId())).compareTo(BigDecimal.valueOf(100)) < 0);
        }
    }

    @Test
    void simulationUsesAdmissionBatchForAllInitialQueriesAndKeepsAppendHistory() throws Exception {
        try (var session = newSession(7L); var sql = session.getConnection().createStatement()) {
            sql.execute("INSERT INTO mes_pro_process_pool_active_order VALUES "
                    + "(1,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(2,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(3,7,'2026-12-16 23:59:59',1,1,'ACTIVE'),"
                    + "(4,8,'2026-12-16 23:59:59',1,0,'ACTIVE')");
            sql.execute("INSERT INTO mes_pqc_inspection_task (id,tenant_id,active_order_id,business_date,"
                    + "inspection_group_no,round_no,deleted,task_status,work_order_id,route_process_id,process_id,"
                    + "regulation_version_id,qa_process_id,inspection_rule_key,submitted_event_id) VALUES "
                    + "(1,7,1,'2026-12-16',1,1,0,'CONFIRMED',10,20,30,40,50,'rule',100),"
                    + "(2,7,1,'2026-12-16',1,1,0,'PENDING',10,20,30,40,50,'pending',NULL),"
                    + "(3,7,1,'2026-12-17',1,1,0,'PENDING',10,20,30,40,50,'rule',300),"
                    + "(4,7,1,'2026-12-16',2,1,0,'PENDING',10,20,30,40,50,'rule',400),"
                    + "(5,7,1,'2026-12-16',1,2,0,'PENDING',10,20,30,40,50,'rule',500),"
                    + "(6,7,1,'2026-12-15',1,1,0,'PENDING',10,20,30,40,50,'rule',600),"
                    + "(7,7,1,'2026-12-16',1,1,0,'CANCELLED',10,20,30,40,50,'cancelled',NULL),"
                    + "(8,7,2,'2026-12-17',1,1,0,'PENDING',11,20,30,40,50,'rule',800),"
                    + "(9,8,1,'2026-12-16',1,1,0,'PENDING',10,20,30,40,50,'rule',900),"
                    + "(10,7,3,'2026-12-16',1,1,0,'PENDING',12,20,30,40,50,'rule',NULL),"
                    + "(11,7,4,'2026-12-16',1,1,0,'PENDING',13,20,30,40,50,'rule',NULL),"
                    + "(12,7,1,'2026-12-16',1,1,1,'PENDING',10,20,30,40,50,'rule',NULL)");
            var mapper = session.getMapper(MesPqcInspectionTaskMapper.class);
            Set<Long> initialIds = Set.of(1L, 2L, 7L);
            assertEquals(initialIds, taskIds(mapper.selectInitialListByActiveOrderId(1L)));
            assertEquals(initialIds, taskIds(mapper.selectInitialListByActiveOrderIdForUpdate(1L)));
            assertEquals(initialIds, taskIds(mapper.selectInitialListByActiveOrderIds(List.of(1L, 2L, 3L, 4L))));
            assertEquals(Set.of(1L, 2L), taskIds(mapper.selectEffectiveListByActiveOrderId(1L)));
            assertEquals(Set.of(1L, 2L), taskIds(mapper.selectEffectiveListByActiveOrderIdForUpdate(1L)));
            assertEquals(Set.of(2L), taskIds(mapper.selectListByActiveOrderIdsAndStatuses(
                    List.of(1L, 2L), List.of("PENDING"))));
            assertEquals(Set.of(1L), mapper.selectActiveOrderIdsByTaskStatus(List.of(1L, 2L), "PENDING"));
            assertEquals(2L, mapper.selectPendingByActiveOrderProcess(1L, 20L, 30L).getId());
            assertEquals(2L, mapper.selectPendingByQaOverlayIdentity(1L, 40L, 50L, "pending").getId());
            assertNull(mapper.selectPendingByQaOverlayIdentity(1L, 40L, 50L, "rule"));
            assertEquals(1L, mapper.selectLatestSubmittedForWorkOrder(10L).getId());
            assertEquals(new BigDecimal("50.000000"), MesPqcInspectionProgress.calculateInspectionProgressPercent(
                    mapper.selectEffectiveListByActiveOrderId(1L), 0));
            assertEquals(1L, mapper.selectInitialByIdForUpdate(1L).getId());
            for (long id : List.of(3L, 4L, 5L, 6L, 8L, 9L, 10L, 11L, 12L)) {
                assertNull(mapper.selectInitialByIdForUpdate(id), "excluded task " + id);
            }
            // 没有加入日首批时返回空，不把其他日期的任务当作首批。
            assertTrue(mapper.selectInitialListByActiveOrderId(2L).isEmpty());
            assertTrue(mapper.selectEffectiveListByActiveOrderIdForUpdate(2L).isEmpty());
            assertNull(mapper.selectPendingByActiveOrderProcess(2L, 20L, 30L));
            assertNull(mapper.selectLatestSubmittedForWorkOrder(11L));
            assertEquals(Set.of(1L, 2L, 3L, 4L, 5L, 6L, 7L), taskIds(mapper.selectListByActiveOrderId(1L)));
            assertNotNull(mapper.selectByIdForUpdate(3L));

            sql.execute("INSERT INTO mes_pqc_process_inspection_aggregate_detail "
                    + "(id,tenant_id,active_order_id,pqc_task_id,deleted) VALUES "
                    + "(1,7,1,1,0),(2,7,1,3,0),(3,7,1,4,0),(4,7,1,5,0),"
                    + "(5,7,1,6,0),(6,7,1,999,0),(7,8,1,1,0)");
            var details = session.getMapper(MesPqcProcessInspectionAggregateDetailMapper.class);
            for (boolean lock : List.of(false, true)) {
                assertEquals(Set.of(1L, 999L), details.selectInitialDetails(1L, lock).stream()
                        .map(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId).collect(Collectors.toSet()));
            }
            assertEquals(6, details.selectListByActiveOrderId(1L).size());
        }
    }

    @Test
    void updatedPlanExcludesReplacedInspectionsWithoutChangingSignedEvidence() throws Exception {
        try (var session = newSession(7L); var sql = session.getConnection().createStatement()) {
            sql.execute("INSERT INTO mes_pro_process_pool_active_order VALUES (1,7,'2026-12-16 10:00:00',0,0,'ACTIVE')");
            sql.execute("INSERT INTO mes_pqc_inspection_task (id,tenant_id,active_order_id,business_date,"
                    + "inspection_group_no,round_no,deleted,task_status,route_version_id,regulation_version_id,qa_process_id) VALUES "
                    + "(1,7,1,'2026-12-16',1,1,0,'CONFIRMED',11,21,31),(2,7,1,'2026-12-16',1,1,0,'CONFIRMED',11,21,32)");
            sql.execute("INSERT INTO mes_pqc_process_inspection_aggregate_detail "
                    + "(id,tenant_id,active_order_id,pqc_task_id,deleted) VALUES (1,7,1,1,0),(2,7,1,2,0)");
            var mapper = session.getMapper(MesPqcInspectionTaskMapper.class);
            assertEquals(1, mapper.updateById(new MesPqcInspectionTaskDO().setId(1L).setSuperseded(true)));
            assertEquals(1, mapper.updateById(new MesPqcInspectionTaskDO().setId(2L)
                    .setPlanRouteVersionId(12L).setPlanRegulationVersionId(22L).setPlanQaProcessId(42L)));
            assertEquals(Set.of(2L), taskIds(mapper.selectInitialListByActiveOrderId(1L)));
            assertEquals(Set.of(2L), taskIds(mapper.selectEffectiveListByActiveOrderIdForUpdate(1L)));
            assertNull(mapper.selectInitialByIdForUpdate(1L));
            var history = mapper.selectListByActiveOrderId(1L);
            assertEquals(Set.of(1L, 2L), taskIds(history));
            assertTrue(history.get(0).getSuperseded());
            assertEquals("CONFIRMED", history.get(0).getTaskStatus());
            var kept = history.get(1);
            assertEquals(List.of(11L, 21L, 32L), List.of(kept.getRouteVersionId(), kept.getRegulationVersionId(), kept.getQaProcessId()));
            assertEquals(List.of(12L, 22L, 42L), List.of(kept.currentRouteVersionId(), kept.currentRegulationVersionId(), kept.currentQaProcessId()));
            var details = session.getMapper(MesPqcProcessInspectionAggregateDetailMapper.class);
            assertEquals(List.of(2L), details.selectInitialDetails(1L, true).stream()
                    .map(MesPqcProcessInspectionAggregateDetailDO::getPqcTaskId).toList());
            assertEquals(2, details.selectListByActiveOrderId(1L).size());
        }
    }

    @Test
    void simulationMigrationQueuesOnlyAffectedActiveOrdersAndIsIdempotentAcrossTenants() throws Exception {
        try (var session = newSession(7L); var sql = session.getConnection().createStatement()) {
            sql.execute("CREATE TABLE mes_pro_active_order_dirty (tenant_id BIGINT, active_order_id BIGINT, "
                    + "writer BIGINT, PRIMARY KEY (tenant_id, active_order_id))");
            sql.execute("INSERT INTO mes_pro_process_pool_active_order VALUES "
                    + "(1,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(2,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(3,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(4,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(5,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(6,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(7,7,'2026-12-16 23:59:59',1,0,'REMOVED'),"
                    + "(8,7,'2026-12-16 23:59:59',1,1,'ACTIVE'),"
                    + "(9,7,'2026-12-16 23:59:59',0,0,'ACTIVE'),"
                    + "(10,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(11,7,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(1,8,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(4,8,'2026-12-16 23:59:59',1,0,'ACTIVE'),"
                    + "(11,8,'2026-12-16 23:59:59',1,0,'ACTIVE')");
            sql.execute("INSERT INTO mes_pqc_inspection_task (id,tenant_id,active_order_id,business_date,"
                    + "inspection_group_no,round_no,deleted,task_status) VALUES "
                    + "(101,7,1,'2026-12-16',1,1,0,'CONFIRMED'),(102,7,1,'2026-12-17',1,1,0,'PENDING'),"
                    + "(201,7,2,'2026-12-16',1,1,0,'CONFIRMED'),(202,7,2,'2026-12-16',2,1,0,'PENDING'),"
                    + "(301,7,3,'2026-12-16',1,1,0,'CONFIRMED'),(302,7,3,'2026-12-16',1,2,0,'PENDING'),"
                    + "(401,7,4,'2026-12-15',1,1,0,'PENDING'),(501,7,5,'2026-12-16',1,1,0,'PENDING'),"
                    + "(701,7,7,'2026-12-17',1,1,0,'PENDING'),(801,7,8,'2026-12-17',1,1,0,'PENDING'),"
                    + "(901,7,9,'2026-12-17',1,1,0,'PENDING'),(1001,7,10,'2026-12-17',1,1,1,'PENDING'),"
                    + "(1801,8,1,'2026-12-16',1,1,0,'CONFIRMED'),(4801,8,4,'2026-12-17',1,1,0,'PENDING'),"
                    + "(11801,8,11,'2026-12-17',1,1,0,'PENDING')");
            sql.execute("INSERT INTO mes_pqc_process_inspection_aggregate_detail "
                    + "(id,tenant_id,active_order_id,pqc_task_id,deleted) VALUES (1,7,1,102,0),(2,8,4,4801,0)");
            sql.execute("INSERT INTO mes_pro_active_order_dirty VALUES (7,1,123),(7,99,456),(8,1,789)");
            var ordersBefore = rows(sql, "SELECT * FROM mes_pro_process_pool_active_order ORDER BY tenant_id,id");
            var tasksBefore = rows(sql, "SELECT * FROM mes_pqc_inspection_task ORDER BY id");
            var evidenceBefore = rows(sql, "SELECT * FROM mes_pqc_process_inspection_aggregate_detail ORDER BY id");
            String migration = Files.readString(Path.of("../sql/mysql/20261217_mes_pqc_simulated_initial_task_summary.sql"));
            assertTrue(migration.lines().findFirst().orElseThrow()
                    .contains("dependsOn=20261217_mes_pqc_initial_task_summary;"));
            sql.execute(migration);
            var expected = List.of(List.of("7", "1", "0"), List.of("7", "2", "0"),
                    List.of("7", "3", "0"), List.of("7", "4", "0"), List.of("7", "99", "456"),
                    List.of("8", "1", "789"), List.of("8", "4", "0"), List.of("8", "11", "0"));
            String queueQuery = "SELECT tenant_id,active_order_id,writer FROM mes_pro_active_order_dirty "
                    + "ORDER BY tenant_id,active_order_id";
            assertEquals(expected, rows(sql, queueQuery));
            sql.execute(migration);
            assertEquals(expected, rows(sql, queueQuery));
            assertEquals(ordersBefore, rows(sql, "SELECT * FROM mes_pro_process_pool_active_order ORDER BY tenant_id,id"));
            assertEquals(tasksBefore, rows(sql, "SELECT * FROM mes_pqc_inspection_task ORDER BY id"));
            assertEquals(evidenceBefore, rows(sql, "SELECT * FROM mes_pqc_process_inspection_aggregate_detail ORDER BY id"));
        }
    }

    private static SqlSession newSession(long tenantId) throws Exception {
        var dataSource = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        var config = new MybatisConfiguration(new Environment("pqc", new JdbcTransactionFactory(), dataSource));
        var plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(() -> new LongValue(tenantId)));
        config.addInterceptor(plugins);
        config.addMapper(MesPqcInspectionTaskMapper.class);
        config.addMapper(MesPqcProcessInspectionAggregateDetailMapper.class);
        var session = new MybatisSqlSessionFactoryBuilder().build(config).openSession();
        try (var sql = session.getConnection().createStatement()) {
            sql.execute("CREATE TABLE mes_pro_process_pool_active_order (id BIGINT,tenant_id BIGINT,"
                    + "joined_at TIMESTAMP,simulated INT,deleted INT,active_status VARCHAR(20),PRIMARY KEY(tenant_id,id))");
            sql.execute("CREATE TABLE mes_pqc_inspection_task (id BIGINT PRIMARY KEY," + columns(MesPqcInspectionTaskDO.class) + ")");
            sql.execute("CREATE TABLE mes_pqc_process_inspection_aggregate_detail (id BIGINT PRIMARY KEY,"
                    + columns(MesPqcProcessInspectionAggregateDetailDO.class) + ")");
        } catch (Exception e) {
            session.close();
            throw e;
        }
        return session;
    }

    private static Set<Long> taskIds(List<MesPqcInspectionTaskDO> tasks) {
        return tasks.stream().map(MesPqcInspectionTaskDO::getId).collect(Collectors.toSet());
    }

    private static List<List<String>> rows(Statement sql, String query) throws Exception {
        var rows = new ArrayList<List<String>>();
        try (var result = sql.executeQuery(query)) {
            while (result.next()) {
                var row = new ArrayList<String>();
                for (int column = 1; column <= result.getMetaData().getColumnCount(); column++) {
                    row.add(result.getString(column));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private static String columns(Class<?> type) {
        return TableInfoHelper.getTableInfo(type).getFieldList().stream()
                .map(field -> field.getColumn() + switch (field.getColumn()) {
                    case "daily_production_quantity", "pqc_task_id", "active_order_id", "tenant_id", "round_no", "inspection_group_no", "deleted" -> " BIGINT";
                    case "superseded" -> " INT NOT NULL DEFAULT 0";
                    case "plan_route_version_id", "plan_regulation_version_id", "plan_qa_process_id",
                         "route_version_id", "regulation_version_id", "qa_process_id" -> " BIGINT";
                    case "business_date" -> " DATE";
                    default -> " VARCHAR(128)";
                }).collect(Collectors.joining(","));
    }
}
