package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMigrationMapper;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MesMigratedScheduleEligibilityTest {
    @Test
    void onlyAppliedMigrationAndUntouchedPlanCanRebuild() throws Exception {
        String eligibility = String.join(" ", MesProRouteProductMigrationMapper.class
                .getMethod("selectMigratedUnstartedPlan", Long.class, Long.class, Long.class)
                .getAnnotation(Select.class).value()).replace("#{id}", "77").replace("#{source}", "1").replace("#{target}", "2");
        String conflict = String.join(" ", MesProRouteProductMigrationMapper.class
                .getMethod("lockUnmatchedSchedule", Long.class, Long.class).getAnnotation(Select.class).value())
                .replace("#{itemId}", "30").replace("#{source}", "1");
        try (var db = DriverManager.getConnection("jdbc:h2:mem:migrated_schedule;MODE=MySQL");
             var sql = db.createStatement()) {
            sql.execute("""
                    CREATE TABLE mes_pro_schedule_order(tenant_id INT,id INT,deleted INT,work_order_id INT,product_id INT,
                      route_id INT,route_version_id INT,status INT,frozen INT,quantity INT,removed_from_schedule INT,
                      reentry_blocked INT,manual_finished INT,completed_quantity INT,progress_percent INT);
                    CREATE TABLE mes_pro_work_order(tenant_id INT,id INT,deleted INT,product_id INT,status INT,
                      quantity INT,quantity_produced INT,released_at TIMESTAMP,release_decision_id INT,finish_date TIMESTAMP);
                    CREATE TABLE mes_pro_route_version(tenant_id INT,id INT,deleted INT,route_id INT,lifecycle_status VARCHAR);
                    CREATE TABLE mes_pro_route_product(tenant_id INT,item_id INT,deleted INT,route_id INT);
                    CREATE TABLE mes_pro_route_product_migration(tenant_id INT,item_id INT,deleted INT,source_route_id INT,
                      target_route_id INT,published_target_version_id INT,status VARCHAR,future_only INT);
                    CREATE TABLE mes_pro_schedule_order_process(tenant_id INT,schedule_order_id INT,deleted INT,
                      reported_quantity INT,progress_percent INT,actual_start_time TIMESTAMP,actual_end_time TIMESTAMP,route_version_id INT);
                    CREATE TABLE mes_pro_work_order_route_pin(tenant_id INT,work_order_id INT);
                    CREATE TABLE mes_pro_process_pool_active_order(tenant_id INT,work_order_id INT,deleted INT,
                      id INT,active_status VARCHAR,route_id INT,route_version_id INT);
                    CREATE TABLE mes_pro_edhr_batch_execution(tenant_id INT,work_order_id INT,deleted INT,status INT,
                      id INT,product_id INT,route_id INT);
                    CREATE TABLE mes_pro_edhr_release_decision(tenant_id INT,id INT,deleted INT,work_order_id INT,
                      batch_execution_id INT,release_transaction_id INT,decision_status VARCHAR);
                    CREATE TABLE mes_pro_edhr_release_transaction(tenant_id INT,id INT,deleted INT,work_order_id INT,
                      batch_execution_id INT,release_decision_id INT,release_status VARCHAR);
                    CREATE TABLE mes_pro_task(tenant_id INT,work_order_id INT,deleted INT,status INT,produced_quantity INT,
                      item_id INT,route_id INT,finish_date TIMESTAMP,qualify_quantity INT,unqualify_quantity INT,changed_quantity INT);
                    CREATE TABLE mes_pro_feedback(tenant_id INT,work_order_id INT,deleted INT,schedule_order_id INT);
                    INSERT INTO mes_pro_schedule_order VALUES(9,77,0,88,30,1,10,1,0,50,0,0,0,NULL,NULL);
                    INSERT INTO mes_pro_work_order VALUES(9,88,0,30,1,50,0,NULL,NULL,NULL);
                    INSERT INTO mes_pro_route_version VALUES(9,10,0,1,'SUPERSEDED');
                    INSERT INTO mes_pro_route_version VALUES(9,11,0,1,'ACTIVE');
                    INSERT INTO mes_pro_route_version VALUES(9,12,0,1,'DRAFT');
                    INSERT INTO mes_pro_route_version VALUES(2,13,0,1,'ACTIVE');
                    INSERT INTO mes_pro_route_version VALUES(9,14,0,2,'ACTIVE');
                    INSERT INTO mes_pro_route_version VALUES(9,15,0,1,'SUPERSEDED');
                    INSERT INTO mes_pro_route_version VALUES(9,16,1,1,'ACTIVE');
                    INSERT INTO mes_pro_route_version VALUES(9,17,0,NULL,'ACTIVE');
                    INSERT INTO mes_pro_route_version VALUES(9,18,0,1,NULL);
                    INSERT INTO mes_pro_schedule_order_process VALUES(9,77,0,0,NULL,NULL,NULL,10);
                    INSERT INTO mes_pro_route_product VALUES(9,30,0,2);
                    INSERT INTO mes_pro_feedback VALUES(99,88,0,77);
                    ALTER TABLE mes_pro_schedule_order ADD code VARCHAR DEFAULT 'SCH-77';
                    ALTER TABLE mes_pro_work_order ADD code VARCHAR DEFAULT 'MO-88';
                    """);
            assertFalse(matches(sql, conflict));
            assertFalse(matches(sql, eligibility));
            sql.execute("INSERT INTO mes_pro_route_product_migration VALUES(9,30,0,1,2,21,'APPLIED',1)");
            assertTrue(matches(sql, eligibility));
            db.setAutoCommit(false);
            checkProcessVersionEligibility(db, sql, conflict, eligibility);
            sql.execute("INSERT INTO mes_pro_task VALUES(9,88,0,0,0,30,1,NULL,0,0,0)");
            assertTrue(matches(sql, eligibility));
            assertFalse(matches(sql, conflict));
            var untouched = db.setSavepoint();
            for (String change : List.of("qualify_quantity=1", "unqualify_quantity=1", "changed_quantity=1",
                    "produced_quantity=NULL", "qualify_quantity=NULL", "status=NULL", "status=2")) {
                sql.execute("UPDATE mes_pro_task SET " + change);
                assertFalse(matches(sql, eligibility), change);
                assertTrue(matches(sql, conflict), change);
                db.rollback(untouched);
            }
            db.rollback();
            // 已完成或取消的生产单只留下旧计划，绝不能进入重排。活跃版本不符、已有执行事实仍阻断。
            for (int terminal : List.of(2, 3)) {
                sql.execute("UPDATE mes_pro_work_order SET status=" + terminal);
                assertFalse(matches(sql, conflict));
                assertFalse(matches(sql, eligibility));
                var point = db.setSavepoint();
                for (String change : List.of(
                        "UPDATE mes_pro_schedule_order SET route_version_id=NULL",
                        "UPDATE mes_pro_schedule_order SET product_id=31",
                        "UPDATE mes_pro_schedule_order SET status=2",
                        "UPDATE mes_pro_schedule_order_process SET reported_quantity=1",
                        "INSERT INTO mes_pro_feedback VALUES(9,88,0,77)",
                        "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'ACTIVE',1,11)",
                        "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'VERSION_UPGRADE_PENDING',1,10)")) {
                    sql.execute(change);
                    assertTrue(matches(sql, conflict), change);
                    db.rollback(point);
                }
                db.rollback();
            }
            // 任务随生产订单关闭，排产本身未执行。即使已发布未来绑定，旧计划也不能据此重排。
            sql.execute("UPDATE mes_pro_work_order SET status=2,finish_date=TIMESTAMP '2026-12-06 10:00:00'");
            sql.execute("INSERT INTO mes_pro_task VALUES(9,88,0,4,0,30,1,TIMESTAMP '2026-12-06 10:00:00',0,0,0)");
            sql.execute("INSERT INTO mes_pro_task VALUES(9,88,0,5,0,30,1,NULL,0,0,0)");
            sql.execute("INSERT INTO mes_pro_task VALUES(99,88,0,1,2,30,1,NULL,2,0,0)");
            assertFalse(matches(sql, conflict));
            assertFalse(matches(sql, eligibility));
            checkProcessVersionEligibilityForStatus(db, sql, conflict, eligibility, false);
            var closed = db.setSavepoint();
            for (String change : List.of(
                    "UPDATE mes_pro_work_order SET status=1,finish_date=NULL",
                    "UPDATE mes_pro_work_order SET status=3",
                    "UPDATE mes_pro_work_order SET quantity_produced=1",
                    "UPDATE mes_pro_work_order SET release_decision_id=9",
                    "UPDATE mes_pro_work_order SET finish_date=NULL",
                    "UPDATE mes_pro_task SET finish_date=NULL",
                    "UPDATE mes_pro_task SET finish_date=TIMESTAMP '2026-12-07 10:00:00'",
                    "UPDATE mes_pro_task SET route_id=2",
                    "UPDATE mes_pro_task SET item_id=31",
                    "UPDATE mes_pro_task SET produced_quantity=NULL",
                    "UPDATE mes_pro_task SET qualify_quantity=1",
                    "UPDATE mes_pro_task SET unqualify_quantity=1",
                    "UPDATE mes_pro_task SET changed_quantity=1",
                    "UPDATE mes_pro_task SET changed_quantity=1 WHERE status=5",
                    "INSERT INTO mes_pro_task VALUES(9,88,0,1,0,30,1,NULL,0,0,0)",
                    "UPDATE mes_pro_schedule_order_process SET route_version_id=999",
                    "UPDATE mes_pro_schedule_order_process SET actual_start_time=CURRENT_TIMESTAMP",
                    "UPDATE mes_pro_schedule_order_process SET reported_quantity=1",
                    "INSERT INTO mes_pro_feedback VALUES(9,88,0,NULL)",
                    "INSERT INTO mes_pro_feedback VALUES(9,NULL,0,77)",
                    "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'ACTIVE',1,11)")) {
                sql.execute(change);
                assertTrue(matches(sql, conflict), change);
                assertFalse(matches(sql, eligibility), change);
                db.rollback(closed);
            }
            checkReleasedHistory(db, sql, conflict, eligibility);
            db.rollback();
            for (String change : List.of(
                    "UPDATE mes_pro_route_product_migration SET status='PENDING'",
                    "UPDATE mes_pro_route_product_migration SET future_only=0",
                    "UPDATE mes_pro_route_product SET route_id=3",
                    "UPDATE mes_pro_schedule_order SET frozen=1",
                    "INSERT INTO mes_pro_edhr_batch_execution VALUES(9,88,0,10,9,30,1)",
                    "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'ACTIVE',1,10)",
                    "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'CLOSED',1,10)")) {
                sql.execute(change);
                assertFalse(matches(sql, eligibility), change);
                db.rollback();
            }
            for (String change : List.of(
                    "UPDATE mes_pro_schedule_order_process SET reported_quantity=1",
                    "UPDATE mes_pro_schedule_order_process SET actual_start_time=CURRENT_TIMESTAMP",
                    "UPDATE mes_pro_schedule_order_process SET deleted=1",
                    "INSERT INTO mes_pro_work_order_route_pin VALUES(9,88)",
                    "INSERT INTO mes_pro_feedback VALUES(9,88,0,77)",
                    "INSERT INTO mes_pro_task(tenant_id,work_order_id,deleted,status,produced_quantity) VALUES(9,88,0,1,0)",
                    "UPDATE mes_pro_work_order SET release_decision_id=11")) {
                sql.execute(change);
                assertFalse(matches(sql, eligibility), change);
                assertTrue(matches(sql, conflict), change);
                db.rollback();
            }
        }
    }

    private void checkProcessVersionEligibility(java.sql.Connection db, Statement sql, String conflict,
                                                String eligibility)
            throws SQLException {
        var original = db.setSavepoint();
        // 同时覆盖正常重排与 status=2/3 的历史保留；后两者始终不能重排。
        for (int status : List.of(1, 2, 3)) {
            sql.execute("UPDATE mes_pro_work_order SET status=" + status);
            checkProcessVersionEligibilityForStatus(db, sql, conflict, eligibility, status == 1);
            db.rollback(original);
        }
    }

    private void checkProcessVersionEligibilityForStatus(java.sql.Connection db, Statement sql, String conflict,
                                                         String eligibility, boolean canRebuild)
            throws SQLException {
        var version = db.setSavepoint();
        // 表头仍固定在同租户、原路线的 SUPERSEDED 版本 10。
        assertFalse(matches(sql, conflict));
        assertEquals(canRebuild, matches(sql, eligibility));
        for (String change : List.of(
                "UPDATE mes_pro_schedule_order_process SET route_version_id=11",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=15",
                "INSERT INTO mes_pro_schedule_order_process VALUES(9,77,0,0,NULL,NULL,NULL,11)",
                "INSERT INTO mes_pro_schedule_order_process VALUES(9,77,1,0,NULL,NULL,NULL,12)",
                "INSERT INTO mes_pro_schedule_order_process VALUES(2,77,0,0,NULL,NULL,NULL,12)",
                "INSERT INTO mes_pro_schedule_order_process VALUES(9,78,0,0,NULL,NULL,NULL,12)")) {
            sql.execute(change);
            assertFalse(matches(sql, conflict), change);
            assertEquals(canRebuild, matches(sql, eligibility), change);
            db.rollback(version);
        }
        for (String change : List.of(
                "UPDATE mes_pro_schedule_order_process SET route_version_id=12",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=13",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=14",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=16",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=17",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=18",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=NULL",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=999",
                "INSERT INTO mes_pro_schedule_order_process VALUES(9,77,0,0,NULL,NULL,NULL,12)")) {
            sql.execute(change);
            assertTrue(matches(sql, conflict), change);
            assertFalse(matches(sql, eligibility), change);
            db.rollback(version);
        }
    }

    private void checkReleasedHistory(java.sql.Connection db, Statement sql, String conflict, String eligibility)
            throws SQLException {
        // 放行的成品数量与这张旧排产的工序产量是两份证据，不补录、不互相替代。
        sql.execute("""
                UPDATE mes_pro_work_order SET released_at=CURRENT_TIMESTAMP,release_decision_id=9,quantity_produced=NULL;
                INSERT INTO mes_pro_edhr_release_decision VALUES(9,9,0,88,11,12,'RELEASED');
                INSERT INTO mes_pro_edhr_release_transaction VALUES(9,12,0,88,11,9,'RELEASED');
                INSERT INTO mes_pro_edhr_batch_execution VALUES(9,88,0,30,11,30,1);
                """);
        assertFalse(matches(sql, conflict));
        assertFalse(matches(sql, eligibility));
        checkProcessVersionEligibilityForStatus(db, sql, conflict, eligibility, false);
        var released = db.setSavepoint();
        sql.execute("UPDATE mes_pro_work_order SET quantity_produced=50");
        sql.execute("UPDATE mes_pro_task SET finish_date=TIMESTAMP '2026-12-06 10:00:00.001' WHERE status=4");
        assertFalse(matches(sql, conflict));
        assertFalse(matches(sql, eligibility));
        db.rollback(released);
        for (String change : List.of(
                "UPDATE mes_pro_work_order SET status=1",
                "UPDATE mes_pro_work_order SET status=3",
                "UPDATE mes_pro_work_order SET release_decision_id=NULL",
                "UPDATE mes_pro_work_order SET released_at=NULL",
                "UPDATE mes_pro_work_order SET finish_date=NULL",
                "UPDATE mes_pro_edhr_release_decision SET decision_status='REJECTED'",
                "UPDATE mes_pro_edhr_release_decision SET deleted=1",
                "UPDATE mes_pro_edhr_release_decision SET tenant_id=2",
                "UPDATE mes_pro_edhr_release_decision SET work_order_id=99",
                "UPDATE mes_pro_edhr_release_decision SET release_transaction_id=99",
                "UPDATE mes_pro_edhr_release_transaction SET deleted=1",
                "UPDATE mes_pro_edhr_release_transaction SET tenant_id=2",
                "UPDATE mes_pro_edhr_release_transaction SET work_order_id=99",
                "UPDATE mes_pro_edhr_release_transaction SET release_decision_id=99",
                "UPDATE mes_pro_edhr_release_transaction SET batch_execution_id=99",
                "UPDATE mes_pro_edhr_release_transaction SET release_status='WITHDRAWN'",
                "UPDATE mes_pro_edhr_batch_execution SET status=10",
                "UPDATE mes_pro_edhr_batch_execution SET status=50",
                "UPDATE mes_pro_edhr_batch_execution SET status=60",
                "UPDATE mes_pro_edhr_batch_execution SET deleted=1",
                "UPDATE mes_pro_edhr_batch_execution SET work_order_id=99",
                "UPDATE mes_pro_edhr_batch_execution SET tenant_id=2",
                "UPDATE mes_pro_edhr_batch_execution SET product_id=31",
                "UPDATE mes_pro_edhr_batch_execution SET route_id=2",
                "UPDATE mes_pro_schedule_order SET route_version_id=NULL",
                "UPDATE mes_pro_schedule_order_process SET route_version_id=999",
                "UPDATE mes_pro_schedule_order_process SET actual_start_time=CURRENT_TIMESTAMP",
                "UPDATE mes_pro_schedule_order_process SET reported_quantity=1",
                "UPDATE mes_pro_task SET status=1",
                "UPDATE mes_pro_task SET finish_date=NULL",
                "UPDATE mes_pro_task SET route_id=2",
                "UPDATE mes_pro_task SET item_id=31",
                "UPDATE mes_pro_task SET changed_quantity=1 WHERE status=5",
                "UPDATE mes_pro_task SET produced_quantity=1",
                "INSERT INTO mes_pro_feedback VALUES(9,88,0,77)",
                "INSERT INTO mes_pro_process_pool_active_order VALUES(9,88,0,55,'ACTIVE',1,11)")) {
            sql.execute(change);
            assertTrue(matches(sql, conflict), change);
            assertFalse(matches(sql, eligibility), change);
            db.rollback(released);
        }
        // 即使没有任务，也不能从普通未开工分支绕过已失效的放行凭据。
        sql.execute("DELETE FROM mes_pro_task WHERE tenant_id=9");
        assertFalse(matches(sql, conflict));
        sql.execute("UPDATE mes_pro_edhr_release_transaction SET release_status='WITHDRAWN'");
        try (var rows = sql.executeQuery(conflict)) {
            assertTrue(rows.next());
            assertTrue(rows.getString("reason").contains("放行决定与事务"));
        }
    }

    private boolean matches(Statement sql, String query) throws SQLException {
        try (var rows = sql.executeQuery(query)) {
            return rows.next();
        }
    }
}
