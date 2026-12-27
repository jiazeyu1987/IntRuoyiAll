package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSupplementBatchCodeReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderWorkOrderService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import({MesProWorkOrderBatchCodeService.class, MesProEdhrOperationAuditServiceImpl.class, MesActiveOrderWorkOrderService.class,
        MesProWorkOrderBatchCodeServiceTest.Transactions.class})
class MesProWorkOrderBatchCodeServiceTest extends BaseDbUnitTest {
    @TestConfiguration
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Transactions {}

    @Resource private DataSource dataSource;
    @Resource private MesProWorkOrderBatchCodeService service;
    @Resource private MesActiveOrderWorkOrderService leader;
    @MockitoBean private MesPackagingLeaderAccess packaging;
    @MockitoBean private MesMdItemMapper items;
    @MockitoBean private MesProcessPoolTeamMaintenanceAuditMapper teamAudits;
    @Resource private MesProWorkOrderMapper orders;
    @Resource private MesProEdhrOperationAuditEventMapper events;
    @MockitoBean private MesMarketReleaseAccess marketReleaseAccess;
    @MockitoBean private GxpAuditService ledger;
    @MockitoBean private MesProcessPoolActiveOrderMapper activeOrders;
    @MockitoBean private MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    @MockitoBean private MesReportAllocationReleaseStateService releaseState;
    @MockitoSpyBean private MesProEdhrOperationAuditService audit;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        login(1L);
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("""
                INSERT INTO mes_pro_work_order (id, tenant_id, code, status, quantity, remark)
                VALUES (51, 1, 'WO-51', 1, 13, '原备注')
                """);
    }

    private static void login(Long tenantId) {
        var actor = new LoginUser().setId(91L).setTenantId(tenantId).setInfo(Map.of(LoginUser.INFO_KEY_NICKNAME, "补录员"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private void supplement(String code) {
        service.supplement(new MesProWorkOrderSupplementBatchCodeReqVO(51L, code));
    }

    @Test
    void correctionChecksPreviousCodeAndRollsBackWhenAuditFails() {
        jdbc.update("UPDATE mes_pro_work_order SET batch_code = 'OLD' WHERE id = 51");
        var cycle = MesProcessPoolActiveOrderDO.builder().id(81L).workOrderId(51L).leaderUserId(91L)
                .activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        when(activeOrders.selectById(81L)).thenReturn(cycle);
        when(activeOrders.selectAllByWorkOrderIdForUpdate(51L)).thenReturn(List.of(cycle));
        when(teamAudits.insert(any(MesProcessPoolTeamMaintenanceAuditDO.class))).thenReturn(1, 0);
        leader.correctBatchCode(91L, 81L, "OLD", " 00123 ");
        assertEquals("00123", orders.selectById(51L).getBatchCode());
        assertEquals("原备注", orders.selectById(51L).getRemark());
        assertThrows(ServiceException.class, () -> leader.correctBatchCode(91L, 81L, "OLD", "STALE"));
        assertThrows(IllegalStateException.class, () -> leader.correctBatchCode(91L, 81L, "00123", "NO-AUDIT"));
        assertEquals("00123", orders.selectById(51L).getBatchCode());
        when(receipts.selectFirstByWorkOrderIdForUpdate(51L)).thenReturn(new MesProcessPoolActiveOrderCompletionReceiptDO());
        assertThrows(ServiceException.class, () -> leader.correctBatchCode(91L, 81L, "00123", "LOCKED"));
        verify(teamAudits, times(2)).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }

    @Test
    void onlyBatchChangesAndAuditRecordsActualActorAndValues() throws Exception {
        jdbc.update("UPDATE mes_pro_work_order SET batch_code = '   ' WHERE id = 51");
        var before = orders.selectById(51L);
        assertTrue(service.isCandidate(before));
        supplement(" 00106164 ");
        var locks = inOrder(ledger, activeOrders, receipts);
        locks.verify(ledger).acquireLedgerLock();
        locks.verify(activeOrders).selectAllByWorkOrderIdForUpdate(51L);
        locks.verify(receipts).selectFirstByWorkOrderIdForUpdate(51L);
        var saved = orders.selectById(51L);
        assertEquals("00106164", saved.getBatchCode());
        assertEquals(before.getRemark(), saved.getRemark());
        assertEquals(before.getQuantity(), saved.getQuantity());
        assertEquals(before.getStatus(), saved.getStatus());
        assertFalse(service.isCandidate(saved));
        assertThrows(ServiceException.class, () -> supplement("another"));
        assertEquals("00106164", orders.selectById(51L).getBatchCode());
        var log = events.selectListByObject("WORK_ORDER", "51");
        assertEquals(1, log.size());
        var event = log.get(0);
        assertEquals(91L, event.getActorUserId());
        assertEquals("SUPPLEMENT_BATCH_CODE", event.getOperationType());
        assertEquals("mes:pro-work-order:update", event.getPermissionCode());
        var details = new ObjectMapper().readTree(event.getMetadataJson());
        assertEquals("1", details.get("tenantId").textValue());
        assertEquals("   ", details.get("previousBatchCode").textValue());
        assertEquals("00106164", details.get("batchCode").textValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"tenant_id = 2", "deleted = 1", "status = 3", "status = 99", "temporary_frozen = TRUE",
            "release_decision_id = 7", "released_by = 91", "released_at = CURRENT_TIMESTAMP", "batch_code = 'ERP'"})
    void orderBoundaryIsCheckedUnderLock(String change) {
        jdbc.update("UPDATE mes_pro_work_order SET " + change + " WHERE id = 51");
        var before = orders.selectById(51L);
        if (before != null) assertFalse(service.isCandidate(before));
        assertThrows(ServiceException.class, () -> supplement("106164"));
        assertEquals(before, orders.selectById(51L));
        assertTrue(events.selectListByObject("WORK_ORDER", "51").isEmpty());
    }

    @Test
    void rejectsInvalidValuesMissingOrForeignActorAndIgnoredTenantBeforeLocking() {
        for (String value : List.of("", "　 ", "-", "--", "—", "A\n2", "X".repeat(65))) {
            assertThrows(ServiceException.class, () -> supplement(value));
        }
        assertThrows(ServiceException.class, () -> supplement(null));
        TenantContextHolder.setIgnore(true);
        try {
            assertThrows(ServiceException.class, () -> supplement("106164"));
        } finally {
            TenantContextHolder.setIgnore(false);
        }
        login(2L);
        assertThrows(ServiceException.class, () -> supplement("106164"));
        SecurityContextHolder.clearContext();
        assertThrows(ServiceException.class, () -> supplement("106164"));
        verifyNoInteractions(ledger);
    }

    @Test
    void protectsHistoricalCompletionReleaseApplicationAndReleasedTransactionWithoutOrderFlags() {
        var cycle = new MesProcessPoolActiveOrderDO().setId(81L).setWorkOrderId(51L).setBusinessStatus("RELEASED");
        when(activeOrders.selectAllByWorkOrderIdForUpdate(51L)).thenReturn(List.of(cycle));
        assertThrows(ServiceException.class, () -> supplement("106164"));
        cycle.setBusinessStatus("COMPLETED");
        assertThrows(ServiceException.class, () -> supplement("106164"));
        cycle.setBusinessStatus("REWORKED");
        when(receipts.selectFirstByWorkOrderIdForUpdate(51L))
                .thenReturn(new MesProcessPoolActiveOrderCompletionReceiptDO()).thenReturn(null);
        assertThrows(ServiceException.class, () -> supplement("106164"));
        when(releaseState.findReleaseApplicationLockedActiveOrderIdsForUpdate(List.of(81L)))
                .thenReturn(Set.of(81L)).thenReturn(Set.of());
        assertThrows(ServiceException.class, () -> supplement("106164"));
        jdbc.update("INSERT INTO mes_pro_edhr_release_transaction (tenant_id, work_order_id, release_status) VALUES (1, 51, 'RELEASED')");
        assertThrows(ServiceException.class, () -> supplement("106164"));
        assertNull(orders.selectById(51L).getBatchCode());
        assertTrue(events.selectListByObject("WORK_ORDER", "51").isEmpty());
    }

    @Test
    void auditFailureRollsBackBatch() {
        doThrow(new IllegalStateException("audit failed")).when(audit).recordInCallerTransaction(any());
        assertThrows(IllegalStateException.class, () -> supplement("106164"));
        assertNull(orders.selectById(51L).getBatchCode());
    }

    @Test
    void competingSubmissionsCommitOneBatchAndOneAudit() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var tasks = List.of("106164", "106165").stream().map(code -> pool.submit(() -> {
                TenantContextHolder.setTenantId(1L);
                login(1L);
                try {
                    start.await(5, TimeUnit.SECONDS);
                    supplement(code);
                    return code;
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContextHolder.clear();
                }
            })).toList();
            int rejected = 0;
            for (var task : tasks) {
                try {
                    assertEquals(task.get(10, TimeUnit.SECONDS), orders.selectById(51L).getBatchCode());
                } catch (ExecutionException ex) {
                    assertInstanceOf(ServiceException.class, ex.getCause());
                    rejected++;
                }
            }
            assertEquals(1, rejected);
            assertEquals(1, events.selectListByObject("WORK_ORDER", "51").size());
        } finally {
            pool.shutdownNow();
        }
    }
}
