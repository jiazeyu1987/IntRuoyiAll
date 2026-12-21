package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.builder.StaticSqlSource;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.reflection.ParamNameResolver;
import org.apache.ibatis.scripting.defaults.DefaultParameterHandler;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

/** 仅访问本类新建的 H2 内存库，执行 Mapper 原始动态 SQL 和实际命名参数。 */
class MesPendingMigrationReplanH2Test {
    private final Configuration configuration = new Configuration();
    private Connection db;
    private String url;

    @BeforeEach
    void setUp() throws Exception {
        TenantContextHolder.setTenantId(9L);
        url = "jdbc:h2:mem:pending_replan_" + UUID.randomUUID() + ";MODE=MySQL;LOCK_TIMEOUT=5000";
        db = DriverManager.getConnection(url);
        execute(db, """
                CREATE TABLE mes_pro_work_order(tenant_id BIGINT,id BIGINT,deleted INT,product_id BIGINT,
                  PRIMARY KEY(tenant_id,id));
                CREATE TABLE mes_pro_schedule_order(tenant_id BIGINT,id BIGINT PRIMARY KEY,deleted INT,
                  work_order_id BIGINT,product_id BIGINT,route_id BIGINT,status INT,removed_from_schedule INT);
                CREATE TABLE mes_pro_route_product(tenant_id BIGINT,item_id BIGINT,deleted INT,route_id BIGINT);
                CREATE TABLE mes_pro_route_product_migration(tenant_id BIGINT,item_id BIGINT,deleted INT,
                  source_route_id BIGINT,target_route_id BIGINT,published_target_version_id BIGINT,
                  status VARCHAR,future_only INT);
                CREATE TABLE mes_pro_work_order_route_pin(tenant_id BIGINT,work_order_id BIGINT);
                INSERT INTO mes_pro_work_order VALUES(9,88,0,30),(9,89,0,30),(99,88,0,30);
                INSERT INTO mes_pro_schedule_order VALUES(9,77,0,88,30,1,1,0);
                INSERT INTO mes_pro_route_product VALUES(9,30,0,2);
                INSERT INTO mes_pro_route_product_migration VALUES(9,30,0,1,2,21,'APPLIED',1);
                """);
    }

    @AfterEach
    void close() throws Exception {
        try {
            if (db != null) db.close();
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void batchesOnlyRequestedOrdersAndReturnsEachWorkOrderOnce() throws Exception {
        execute(db, """
                INSERT INTO mes_pro_schedule_order VALUES(9,78,0,88,30,1,0,0),(9,79,0,89,30,1,1,0);
                INSERT INTO mes_pro_route_product_migration VALUES(9,30,0,1,2,22,'APPLIED',1);
                """);
        assertEquals(List.of(88L, 89L), query(db, List.of(89L, 88L, 88L), false));
        assertEquals(List.of(89L), query(db, List.of(89L), true));
        assertEquals(List.of(), query(db, List.of(90L), false));
        assertEquals(List.of(), query(db, List.of(), false));
        assertEquals(List.of(), query(db, null, true));
    }

    @Test
    void excludesNonMigrationUnappliedAndNonFutureOnlyBindings() throws Exception {
        assertExcludedAfterEachChange(List.of(
                "DELETE FROM mes_pro_route_product_migration",
                "UPDATE mes_pro_route_product_migration SET status='PENDING'",
                "UPDATE mes_pro_route_product_migration SET future_only=0",
                "UPDATE mes_pro_route_product_migration SET deleted=1",
                "UPDATE mes_pro_route_product_migration SET published_target_version_id=NULL",
                "UPDATE mes_pro_route_product_migration SET source_route_id=3",
                "UPDATE mes_pro_route_product_migration SET target_route_id=3",
                "UPDATE mes_pro_route_product_migration SET item_id=31",
                "UPDATE mes_pro_route_product SET route_id=1",
                "UPDATE mes_pro_route_product SET route_id=3",
                "UPDATE mes_pro_route_product SET deleted=1",
                "UPDATE mes_pro_route_product SET item_id=31"));
    }

    @Test
    void requiresSameTenantWorkOrderProductAndUnpinnedEffectiveSchedule() throws Exception {
        assertExcludedAfterEachChange(List.of(
                "UPDATE mes_pro_work_order SET deleted=1",
                "UPDATE mes_pro_schedule_order SET tenant_id=99",
                "UPDATE mes_pro_route_product SET tenant_id=99",
                "UPDATE mes_pro_route_product_migration SET tenant_id=99",
                "UPDATE mes_pro_schedule_order SET work_order_id=89",
                "UPDATE mes_pro_schedule_order SET product_id=31",
                "UPDATE mes_pro_work_order SET product_id=31",
                "UPDATE mes_pro_schedule_order SET deleted=1",
                "UPDATE mes_pro_schedule_order SET removed_from_schedule=1",
                "UPDATE mes_pro_schedule_order SET status=3",
                "UPDATE mes_pro_schedule_order SET status=4",
                "INSERT INTO mes_pro_work_order_route_pin VALUES(9,88)"));
        execute(db, "INSERT INTO mes_pro_work_order_route_pin VALUES(99,88),(9,89)");
        assertEquals(List.of(88L), query(db, List.of(88L), true));
        TenantContextHolder.setTenantId(99L);
        assertEquals(List.of(), query(db, List.of(88L), false));
    }

    @Test
    void replanToCurrentBindingRemovesBlockInBothModes() throws Exception {
        assertEquals(List.of(88L), query(db, List.of(88L), false));
        execute(db, "UPDATE mes_pro_schedule_order SET route_id=2");
        assertEquals(List.of(), query(db, List.of(88L), false));
        assertEquals(List.of(), query(db, List.of(88L), true));
    }

    @Test
    void candidateSqlHasNoLocksAndSubmissionLocksEveryQueryBlock() throws Exception {
        String read = bound(List.of(88L, 89L), false).getSql().replaceAll("\\s+", " ");
        String locked = bound(List.of(88L), true).getSql().replaceAll("\\s+", " ");
        assertFalse(read.contains("FOR UPDATE"));
        assertTrue(read.contains("SELECT DISTINCT w.id"));
        assertFalse(locked.contains("SELECT DISTINCT w.id"));
        assertEquals(1, locked.split("FOR UPDATE", -1).length - 1);
        assertTrue(locked.contains("LIMIT 1 FOR UPDATE"));
        assertFalse(locked.contains("EXISTS (SELECT"));
        assertTrue(locked.trim().endsWith("FOR UPDATE"));
        assertFalse(read.contains("88"));
        assertEquals(3, bound(List.of(88L, 89L), false).getParameterMappings().size());
    }

    @Test
    void candidateDoesNotLockButSubmissionLocksScheduleAgainstConcurrentReplan() throws Exception {
        db.setAutoCommit(false);
        try (Connection other = DriverManager.getConnection(url)) {
            execute(other, "SET LOCK_TIMEOUT 150");
            assertEquals(List.of(88L), query(db, List.of(88L), false));
            execute(other, "UPDATE mes_pro_schedule_order SET status=0 WHERE id=77");
            assertEquals(List.of(88L), query(db, List.of(88L), true));
            SQLException failure = assertThrows(SQLException.class,
                    () -> execute(other, "UPDATE mes_pro_schedule_order SET route_id=2 WHERE id=77"));
            assertEquals(50200, failure.getErrorCode());
            db.commit();
            execute(other, "UPDATE mes_pro_schedule_order SET route_id=2 WHERE id=77");
            assertEquals(List.of(), query(db, List.of(88L), true));
        }
    }

    @Test
    void submissionWaitsForReplanAndUsesCommittedSchedule() throws Exception {
        db.setAutoCommit(false);
        execute(db, "SELECT id FROM mes_pro_work_order WHERE tenant_id=9 AND id=88 FOR UPDATE");
        execute(db, "UPDATE mes_pro_schedule_order SET route_id=2 WHERE id=77");
        var worker = Executors.newSingleThreadExecutor();
        var started = new CountDownLatch(1);
        try {
            var pending = worker.submit(() -> {
                TenantContextHolder.setTenantId(9L);
                try (Connection other = DriverManager.getConnection(url)) {
                    other.setAutoCommit(false);
                    started.countDown();
                    var result = query(other, List.of(88L), true);
                    other.commit();
                    return result;
                } finally {
                    TenantContextHolder.clear();
                }
            });
            assertTrue(started.await(2, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> pending.get(150, TimeUnit.MILLISECONDS));
            db.commit();
            assertEquals(List.of(), pending.get(3, TimeUnit.SECONDS));
        } finally {
            db.rollback();
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(3, TimeUnit.SECONDS));
        }
    }

    private void assertExcludedAfterEachChange(List<String> changes) throws Exception {
        db.setAutoCommit(false);
        for (String change : changes) {
            assertEquals(List.of(88L), query(db, List.of(88L), false), change);
            execute(db, change);
            assertEquals(List.of(), query(db, List.of(88L), false), change);
            assertEquals(List.of(), query(db, List.of(88L), true), change);
            db.rollback();
        }
    }

    private BoundSql bound(Collection<Long> ids, boolean lockRows) throws Exception {
        Method method = MesProRouteProductMapper.class.getMethod("selectPendingMigrationReplanIds",
                Collection.class, boolean.class);
        Object parameters = new ParamNameResolver(configuration, method).getNamedParams(new Object[]{ids, lockRows});
        return new XMLLanguageDriver().createSqlSource(configuration,
                String.join(" ", method.getAnnotation(Select.class).value()), Map.class).getBoundSql(parameters);
    }

    private List<Long> query(Connection connection, Collection<Long> ids, boolean lockRows) throws Exception {
        BoundSql sql = bound(ids, lockRows);
        MappedStatement statement = new MappedStatement.Builder(configuration, "pendingMigrationReplan",
                new StaticSqlSource(configuration, sql.getSql(), sql.getParameterMappings()), SqlCommandType.SELECT).build();
        try (var prepared = connection.prepareStatement(sql.getSql())) {
            ParameterHandler parameters = new DefaultParameterHandler(statement, sql.getParameterObject(), sql);
            parameters.setParameters(prepared);
            try (var rows = prepared.executeQuery()) {
                List<Long> result = new ArrayList<>();
                while (rows.next()) result.add(rows.getLong(1));
                return result;
            }
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
