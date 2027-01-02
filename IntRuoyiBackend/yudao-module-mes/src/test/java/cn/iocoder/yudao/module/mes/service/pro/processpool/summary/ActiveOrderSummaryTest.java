package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineActiveOrderCandidate;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineOrderProjectCodeService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlinePqcContextService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineReworkContextService;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActiveOrderSummaryTest {
    private final MesPackagingLeaderAccess access = mock(MesPackagingLeaderAccess.class);
    private final MesReleaseRehearsalService signatureFlows = mock(MesReleaseRehearsalService.class);
    private EmbeddedDatabase db;
    private JdbcTemplate sql;
    private ActiveOrderSummaryReader reader;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        sql = new JdbcTemplate(db);
        sql.execute("CREATE TABLE mes_pro_active_order_dirty(tenant_id BIGINT, active_order_id BIGINT, writer BIGINT, "
                + "PRIMARY KEY (tenant_id, active_order_id))");
        sql.execute("""
                CREATE TABLE mes_pro_active_order_summary(tenant_id BIGINT,active_order_id BIGINT,
                    leader_user_id BIGINT, sort_order BIGINT, joined_at BIGINT, leader_visible INT,
                    production_visible INT,pqc_visible INT,leader_payload VARCHAR, production_payload VARCHAR,
                    pqc_payload VARCHAR, stage1_source_id BIGINT,revision BIGINT)
                """);
        reader = new ActiveOrderSummaryReader(new NamedParameterJdbcTemplate(db), access, signatureFlows);
        add(1, 101, 11, 2, 1, 1, 1);
        add(1, 102, 11, 1, 1, 0, 1);
        add(1, 103, 12, 3, 1, 1, 0);
        add(1, 104, 11, 4, 0, 0, 1);
        add(2, 105, 11, 1, 1, 1, 1);
    }

    private void add(long tenant, long id, long leader, long sort, int visible, int production, int pqc) {
        var row = new MesTeamLeaderActiveOrderRow().setId(id).setWorkOrderCode("WO-" + id)
                .setReportedProductionProgressPercent(BigDecimal.valueOf(65)).setProductionProgressPercent(BigDecimal.TEN)
                .setErpFixedQuantitySnapshot(new BigDecimal("2.100000"));
        var inspection = new MesFrontlineActiveOrderRespVO().setActiveOrderId(id).setReadBlocked(true)
                .setReadBlockReason("冻结").setQuantity(BigDecimal.TEN);
        sql.update("INSERT INTO mes_pro_active_order_summary VALUES(?,?,?,?,?,?,?,?,?,?,?,NULL,1)",
                tenant, id, leader, sort, id, visible, production, pqc, JsonUtils.toJsonString(row),
                JsonUtils.toJsonString(ActiveOrderListPayload.production(row)), JsonUtils.toJsonString(inspection));
    }

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
        db.shutdown();
    }

    @Test
    void handlingLeaderGetsWithdrawalOnExistingSummaryWhilePendingAndIncomplete() {
        sql.execute("""
                CREATE TABLE mes_pro_process_pool_active_order_release_application(
                  id BIGINT, active_order_id BIGINT, tenant_id BIGINT, applied_by BIGINT, version INT,
                  application_status VARCHAR, pqc_decision VARCHAR, release_transaction_id BIGINT,
                  pqc_release_work_task_id BIGINT,batch_execution_id BIGINT,deleted INT,
                  work_order_id BIGINT DEFAULT 21,source_snapshot_hash VARCHAR DEFAULT 'source')
                """);
        sql.execute("CREATE TABLE mes_pro_edhr_batch_execution(tenant_id BIGINT,id BIGINT,deleted INT,status INT,active_context_key VARCHAR)");
        sql.execute("CREATE TABLE mes_pro_process_pool_active_order_completion_receipt(tenant_id BIGINT,active_order_id BIGINT,withdrawn_application_id BIGINT,deleted INT)");
        sql.update("""
                INSERT INTO mes_pro_process_pool_active_order_release_application
                (id,active_order_id,tenant_id,applied_by,version,application_status,pqc_decision,release_transaction_id,
                  pqc_release_work_task_id,batch_execution_id,deleted) VALUES
                (701,102,1,11,2,'PQC_RELEASE_PENDING',NULL,NULL,801,501,0),
                (702,102,2,12,2,'PQC_RELEASE_PENDING',NULL,NULL,802,502,0),
                (700,102,1,11,3,'PQC_RELEASE_WITHDRAWN',NULL,NULL,800,500,0)
                """);
        var row = new MesTeamLeaderActiveOrderRow().setId(102L).setReleaseApplicationId(701L)
                .setReleaseApplicationVersion(2).setReleaseApplicationStatus("PQC_RELEASE_PENDING")
                .setInspectionProgressPercent(new BigDecimal("17.8"));
        String update = "UPDATE mes_pro_active_order_summary SET leader_payload=? WHERE active_order_id=102";
        sql.update(update, JsonUtils.toJsonString(row));
        assertTrue(reader.leaderList(11L).get(0).getCompletionWithdrawable());
        when(access.isPackagingLeader(12L)).thenReturn(true);
        assertTrue(reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET application_status='PQC_APPROVAL_REVOKED' WHERE id=700");
        assertNotEquals(Boolean.TRUE, reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("INSERT INTO mes_pro_edhr_batch_execution VALUES(1,500,0,60,NULL)");
        sql.update("INSERT INTO mes_pro_process_pool_active_order_release_application(id,active_order_id,tenant_id,application_status,batch_execution_id,deleted) VALUES(703,102,1,'PQC_RELEASE_WITHDRAWN',500,0)");
        sql.update("INSERT INTO mes_pro_process_pool_active_order_completion_receipt VALUES(1,102,703,0)");
        assertTrue(reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("UPDATE mes_pro_edhr_batch_execution SET status=20 WHERE id=500");
        assertNotEquals(Boolean.TRUE, reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("UPDATE mes_pro_edhr_batch_execution SET status=60 WHERE id=500");
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET source_snapshot_hash='different' WHERE id=703");
        assertNotEquals(Boolean.TRUE, reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET source_snapshot_hash='source' WHERE id=703");
        sql.update("DELETE FROM mes_pro_process_pool_active_order_completion_receipt");
        assertNotEquals(Boolean.TRUE, reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("INSERT INTO mes_pro_process_pool_active_order_completion_receipt VALUES(1,102,703,0)");
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET batch_execution_id=501 WHERE id=700");
        assertTrue(reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET source_snapshot_hash='different' WHERE id=700");
        assertNotEquals(Boolean.TRUE, reader.leaderList(12L).get(0).getCompletionWithdrawable());
        sql.update(update, JsonUtils.toJsonString(row.setInspectionProgressPercent(BigDecimal.valueOf(100))));
        assertNotEquals(Boolean.TRUE, reader.leaderList(11L).get(0).getCompletionWithdrawable());
        sql.update(update, JsonUtils.toJsonString(row.setInspectionProgressPercent(BigDecimal.ZERO)));
        sql.update("UPDATE mes_pro_process_pool_active_order_release_application SET pqc_decision='APPROVE' WHERE id=701");
        assertNotEquals(Boolean.TRUE, reader.leaderList(11L).get(0).getCompletionWithdrawable());
    }

    @Test
    void readsOnlySummaryTablesWithRoleSpecificVisibilityQuantitiesAndOrder() {
        assertEquals(List.of(102L, 101L), reader.leaderList(11L).stream().map(MesTeamLeaderActiveOrderRow::getId).toList());
        var production = reader.production(11L);
        assertEquals(1, production.size());
        assertEquals(101L, production.get(0).getActiveOrderId());
        assertEquals(new BigDecimal("2.100000"), production.get(0).getQuantity());
        var pqc = reader.pqc();
        assertEquals(List.of(104L, 102L, 101L), pqc.stream().map(MesFrontlineActiveOrderRespVO::getActiveOrderId).toList());
        assertEquals("冻结", pqc.get(0).getReadBlockReason());
        assertEquals(BigDecimal.TEN, pqc.get(0).getQuantity());
        assertEquals(BigDecimal.valueOf(65), pqc.get(0).getProductionProgressPercent());
        reader.requirePqcVisible(101L);
        assertThrows(IllegalStateException.class, () -> reader.requirePqcVisible(103L));
        when(access.isPackagingLeader(12L)).thenReturn(true);
        assertEquals(3, reader.leaderList(12L).size());
        assertThrows(NullPointerException.class, () -> reader.production(null));
    }

    @Test
    void bothPickersFollowSubmissionLocksAndRecoverWithoutHidingLeaderOrders() {
        sql.execute("SET MODE MySQL");
        sql.execute("ALTER TABLE mes_pro_active_order_summary ADD work_order_id BIGINT");
        sql.execute("ALTER TABLE mes_pro_active_order_summary ADD refreshed_at TIMESTAMP");
        sql.execute("CREATE TABLE mes_pro_process_pool_active_order(tenant_id BIGINT, id BIGINT, work_order_id BIGINT)");
        sql.execute("""
                CREATE TABLE mes_pro_edhr_nonconformance_review(tenant_id BIGINT, active_order_id BIGINT,
                    work_order_id BIGINT, deleted INT, review_status VARCHAR, disposition VARCHAR)
                """);
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var workOrders = mock(MesProWorkOrderMapper.class);
        var reviews = mock(MesProEdhrNonconformanceReviewMapper.class);
        var releases = mock(MesReportAllocationReleaseStateService.class);
        var leaders = mock(MesTeamLeaderActiveOrderService.class);
        var inspections = mock(MesFrontlinePqcContextService.class);
        var writer = new ActiveOrderSummaryWriter(new NamedParameterJdbcTemplate(db), orders, leaders, inspections,
                mock(MesFrontlineOrderProjectCodeService.class), mock(MesFrontlineReworkContextService.class),
                workOrders, releases, reviews);
        var order = MesProcessPoolActiveOrderDO.builder().id(101L).workOrderId(7L).leaderUserId(11L)
                .activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        order.setTenantId(1L);
        var work = MesProWorkOrderDO.builder().id(7L).status(2).build();
        work.setTenantId(1L);
        var row = new MesTeamLeaderActiveOrderRow().setId(101L).setBusinessStatus("ACTIVE");
        when(orders.selectByIds(List.of(101L))).thenReturn(List.of(order));
        when(workOrders.selectListByIds(List.of(7L))).thenReturn(List.of(work));
        when(leaders.projectActiveOrders(List.of(order))).thenReturn(List.of(row));
        when(inspections.projectActiveOrders(List.of(order))).thenReturn(List.of(pqcCandidate(false)));
        assertPickerVisibility(writer, true, true);
        assertEquals("20 mL", reader.pqc().stream().filter(r -> r.getActiveOrderId() == 101L)
                .findFirst().orElseThrow().getProductSpecification());
        when(releases.findReleaseApplicationLockedActiveOrderIds(List.of(101L))).thenReturn(Set.of(101L));
        assertPickerVisibility(writer, false, false);
        when(releases.findReleaseApplicationLockedActiveOrderIds(List.of(101L))).thenReturn(Set.of());
        assertPickerVisibility(writer, true, true);
        work.setTemporaryFrozen(true);
        assertPickerVisibility(writer, false, false);
        work.setTemporaryFrozen(false).setStatus(3);
        assertPickerVisibility(writer, false, false);
        work.setStatus(1);
        var freeze = new MesProEdhrNonconformanceReviewDO().setWorkOrderId(7L).setActiveOrderId(101L);
        when(reviews.selectBlockingByWorkOrderIds(List.of(7L))).thenReturn(List.of(freeze));
        assertPickerVisibility(writer, false, false);
        when(reviews.selectBlockingByWorkOrderIds(List.of(7L))).thenReturn(List.of());
        when(reviews.selectBlockingPqcSubmissionsByActiveOrderIds(List.of(101L))).thenReturn(List.of(freeze));
        assertPickerVisibility(writer, true, false);
        when(reviews.selectBlockingPqcSubmissionsByActiveOrderIds(List.of(101L))).thenReturn(List.of());
        row.setReadBlocked(true);
        assertPickerVisibility(writer, false, true);
        row.setReadBlocked(false);
        when(inspections.projectActiveOrders(List.of(order))).thenReturn(List.of(pqcCandidate(true)));
        assertPickerVisibility(writer, true, false);
        when(inspections.projectActiveOrders(List.of(order))).thenReturn(List.of(pqcCandidate(false)));
        order.setBusinessStatus("COMPLETED");
        row.setBusinessStatus("COMPLETED");
        assertPickerVisibility(writer, false, false);
    }

    private static MesFrontlineActiveOrderCandidate pqcCandidate(boolean blocked) {
        return new MesFrontlineActiveOrderCandidate(101L, 7L, "WO-7", "工单", 1L, "A", "产品", "20 mL", "B",
                BigDecimal.TEN, 2L, 3L, "R", "路线", null, BigDecimal.ZERO, blocked, blocked ? "规程缺失" : null);
    }

    private void assertPickerVisibility(ActiveOrderSummaryWriter writer, boolean production, boolean pqc) {
        sql.update("INSERT INTO mes_pro_active_order_dirty VALUES(1,101,0)");
        assertEquals(1, writer.initializeBatch());
        assertEquals(production, reader.production(11L).stream().anyMatch(r -> r.getActiveOrderId() == 101L));
        assertEquals(pqc, reader.pqc().stream().anyMatch(r -> r.getActiveOrderId() == 101L));
        assertTrue(reader.leaderList(11L).stream().anyMatch(r -> r.getId() == 101L));
    }

    @Test
    void specificationMigrationQueuesOnlyVisiblePqcOrdersAcrossTenants() throws Exception {
        sql.execute("SET MODE MySQL");
        String migration = Files.readString(Path.of("../sql/mysql/20261225_mes_pqc_order_specification.sql"));
        sql.execute(migration);
        sql.execute(migration);
        assertEquals(List.of("1/101", "1/102", "1/104", "2/105"), sql.query(
                "SELECT tenant_id, active_order_id FROM mes_pro_active_order_dirty ORDER BY tenant_id, active_order_id",
                (rs, i) -> rs.getLong(1) + "/" + rs.getLong(2)));
    }

    @Test
    void migrationOnlyRebuildsCompletedOrdersStillVisibleInEitherPicker() throws Exception {
        sql.execute("SET MODE MySQL");
        sql.execute("""
                CREATE TABLE mes_pro_process_pool_active_order(tenant_id BIGINT, id BIGINT,
                    active_status VARCHAR, business_status VARCHAR, deleted INT)
                """);
        sql.update("UPDATE mes_pro_active_order_summary SET pqc_visible=0 WHERE active_order_id=104");
        sql.execute("""
                INSERT INTO mes_pro_process_pool_active_order VALUES
                (1,101,'ACTIVE','ACTIVE',0), (1,102,'ACTIVE','COMPLETED',0),
                (1,103,'ACTIVE','COMPLETED',0), (1,104,'ACTIVE','COMPLETED',0),
                (1,105,'ACTIVE','COMPLETED',0), (2,105,'ACTIVE','ACTIVE',0)
                """);
        String migration = Files.readString(Path.of("../sql/mysql/20261221_mes_completed_order_picker_summary.sql"));
        sql.execute(migration);
        sql.execute(migration);
        assertEquals(List.of(102L, 103L), sql.queryForList(
                "SELECT active_order_id FROM mes_pro_active_order_dirty ORDER BY active_order_id", Long.class));
        TenantContextHolder.setTenantId(2L);
        assertEquals(List.of(105L), reader.pqc().stream().map(MesFrontlineActiveOrderRespVO::getActiveOrderId).toList());
    }

    @Test
    void completedSignaturesLeaveLeaderPoolBeforeCountPagingFilteringAndLinking() {
        sql.update("UPDATE mes_pro_active_order_summary SET stage1_source_id=101 WHERE active_order_id=102");
        var page = new PageParam();
        page.setPageSize(1);
        assertEquals(2L, reader.leaderPage(11L, page, null).getTotal());
        when(signatureFlows.completedActiveOrderIds()).thenReturn(Set.of(102L));
        var result = reader.leaderPage(11L, page, null);
        assertEquals(1L, result.getTotal());
        assertEquals(101L, result.getList().get(0).getId());
        assertNull(result.getList().get(0).getStage1GeneratedActiveOrderId());
        assertEquals(0L, reader.leaderPage(11L, page, 102L).getTotal());
        assertEquals(List.of(101L), reader.leaderList(11L).stream().map(MesTeamLeaderActiveOrderRow::getId).toList());
        when(access.isPackagingLeader(12L)).thenReturn(true);
        assertEquals(List.of(101L, 103L), reader.leaderList(12L).stream().map(MesTeamLeaderActiveOrderRow::getId).toList());
    }

    @Test
    void lastPageAndHandoffAnchorDoNotLeakAnotherLeadersOrder() {
        sql.update("UPDATE mes_pro_active_order_summary SET stage1_source_id=101 WHERE active_order_id=102");
        var page = new PageParam();
        page.setPageSize(1);
        page.setPageNo(99);
        var result = reader.leaderPage(11L, page, null);
        assertEquals(2L, result.getTotal());
        assertEquals(101L, result.getList().get(0).getId());
        assertEquals("WO-102", result.getList().get(0).getStage1GeneratedWorkOrderCode());
        assertEquals(1L, reader.leaderPage(11L, page, 102L).getTotal());
        assertEquals(0L, reader.leaderPage(11L, page, 103L).getTotal());
        assertEquals(0L, reader.leaderPage(11L, page, 105L).getTotal());
    }

    @Test
    void revisionConflictRollsBackAndReportsAnExplicitConflictInsteadOfAnUnknownWrite() {
        sql.execute("SET MODE MySQL");
        sql.execute("CREATE TABLE mes_pro_process_pool_active_order(tenant_id BIGINT, id BIGINT, work_order_id BIGINT)");
        sql.execute("""
                CREATE TABLE mes_pro_edhr_nonconformance_review(tenant_id BIGINT, active_order_id BIGINT,
                    work_order_id BIGINT, deleted INT, review_status VARCHAR, disposition VARCHAR)
                """);
        sql.update("INSERT INTO mes_pro_active_order_dirty VALUES(1,101,0)");
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        var manager = new DataSourceTransactionManager(db);
        var concurrent = new TransactionTemplate(manager);
        concurrent.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        when(orders.selectByIds(List.of(101L))).thenAnswer(call -> {
            concurrent.executeWithoutResult(status ->
                    sql.update("UPDATE mes_pro_active_order_summary SET revision=2 WHERE tenant_id=1 AND active_order_id=101"));
            return List.of();
        });
        var writer = new ActiveOrderSummaryWriter(new NamedParameterJdbcTemplate(db), orders,
                mock(MesTeamLeaderActiveOrderService.class), mock(MesFrontlinePqcContextService.class),
                mock(MesFrontlineOrderProjectCodeService.class), mock(MesFrontlineReworkContextService.class),
                mock(MesProWorkOrderMapper.class), mock(MesReportAllocationReleaseStateService.class),
                mock(MesProEdhrNonconformanceReviewMapper.class));
        var failure = assertThrows(ServiceException.class, () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
            sql.update("INSERT INTO mes_pro_process_pool_active_order VALUES(1,101,7)");
            writer.initializeBatch();
        }));
        assertEquals(409, failure.getCode());
        assertTrue(failure.getMessage().contains("核对最新记录"));
        assertEquals(0, sql.queryForObject("SELECT COUNT(*) FROM mes_pro_process_pool_active_order", Integer.class));
        assertEquals(2, sql.queryForObject("SELECT revision FROM mes_pro_active_order_summary WHERE active_order_id=101", Integer.class));
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM mes_pro_active_order_dirty", Integer.class));
    }

    @Test
    void failureRollsBackSourceAndLeavesUnacknowledgedKeysBlockingOnlyTheirTenant() {
        sql.update("INSERT INTO mes_pro_active_order_dirty VALUES(1,101,0)");
        var leaderError = assertThrows(ServiceException.class, () -> reader.leaderList(11L));
        assertEquals("活跃订单汇总尚未同步，暂时无法读取订单。请联系管理员同步订单汇总后刷新。", leaderError.getMessage());
        assertEquals(leaderError.getCode(), assertThrows(ServiceException.class, () -> reader.production(11L)).getCode());
        assertEquals(leaderError.getCode(), assertThrows(ServiceException.class, reader::pqc).getCode());
        TenantContextHolder.setTenantId(2L);
        assertEquals(1, reader.pqc().size());
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        when(orders.selectByIds(List.of(101L))).thenThrow(new IllegalStateException("source unavailable"));
        var writer = new ActiveOrderSummaryWriter(new NamedParameterJdbcTemplate(db), orders,
                mock(MesTeamLeaderActiveOrderService.class), mock(MesFrontlinePqcContextService.class),
                mock(MesFrontlineOrderProjectCodeService.class), mock(MesFrontlineReworkContextService.class),
                mock(MesProWorkOrderMapper.class), mock(MesReportAllocationReleaseStateService.class),
                mock(MesProEdhrNonconformanceReviewMapper.class));
        var tx = new TransactionTemplate(new DataSourceTransactionManager(db));
        var ex = assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            sql.update("UPDATE mes_pro_active_order_summary SET revision=9 WHERE active_order_id=101");
            writer.initializeBatch();
        }));
        assertEquals("source unavailable", ex.getMessage());
        assertEquals(2L, TenantContextHolder.getTenantId());
        assertEquals(1, sql.queryForObject("SELECT COUNT(*) FROM mes_pro_active_order_dirty", Integer.class));
        assertEquals(1, sql.queryForObject("SELECT revision FROM mes_pro_active_order_summary WHERE active_order_id=101", Integer.class));
    }
}
