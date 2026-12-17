package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlineActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineOrderProjectCodeService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlinePqcContextService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineReworkContextService;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderRow;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderService;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActiveOrderSummaryTest {
    private final MesPackagingLeaderAccess access = mock(MesPackagingLeaderAccess.class);
    private EmbeddedDatabase db;
    private JdbcTemplate sql;
    private ActiveOrderSummaryReader reader;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(1L);
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        sql = new JdbcTemplate(db);
        sql.execute("CREATE TABLE mes_pro_active_order_dirty(tenant_id BIGINT, active_order_id BIGINT, writer BIGINT)");
        sql.execute("""
                CREATE TABLE mes_pro_active_order_summary(tenant_id BIGINT,active_order_id BIGINT,
                    leader_user_id BIGINT, sort_order BIGINT, joined_at BIGINT, leader_visible INT,
                    production_visible INT,pqc_visible INT,leader_payload VARCHAR, production_payload VARCHAR,
                    pqc_payload VARCHAR, stage1_source_id BIGINT,revision BIGINT)
                """);
        reader = new ActiveOrderSummaryReader(new NamedParameterJdbcTemplate(db), access);
        add(1, 101, 11, 2, 1, 1, 1);
        add(1, 102, 11, 1, 1, 0, 1);
        add(1, 103, 12, 3, 1, 1, 0);
        add(1, 104, 11, 4, 0, 0, 1);
        add(2, 105, 11, 1, 1, 1, 1);
    }

    private void add(long tenant, long id, long leader, long sort, int visible, int production, int pqc) {
        var row = new MesTeamLeaderActiveOrderRow().setId(id).setWorkOrderCode("WO-" + id)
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
        when(access.isPackagingLeader(12L)).thenReturn(true);
        assertEquals(3, reader.leaderList(12L).size());
        assertThrows(NullPointerException.class, () -> reader.production(null));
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
    void failureRollsBackSourceAndLeavesUnacknowledgedKeysBlockingOnlyTheirTenant() {
        sql.update("INSERT INTO mes_pro_active_order_dirty VALUES(1,101,0)");
        assertThrows(IllegalStateException.class, () -> reader.leaderList(11L));
        assertThrows(IllegalStateException.class, () -> reader.production(11L));
        assertThrows(IllegalStateException.class, reader::pqc);
        TenantContextHolder.setTenantId(2L);
        assertEquals(1, reader.pqc().size());
        var orders = mock(MesProcessPoolActiveOrderMapper.class);
        when(orders.selectByIds(List.of(101L))).thenThrow(new IllegalStateException("source unavailable"));
        var writer = new ActiveOrderSummaryWriter(new NamedParameterJdbcTemplate(db), orders,
                mock(MesTeamLeaderActiveOrderService.class), mock(MesFrontlinePqcContextService.class),
                mock(MesFrontlineOrderProjectCodeService.class), mock(MesFrontlineReworkContextService.class));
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
