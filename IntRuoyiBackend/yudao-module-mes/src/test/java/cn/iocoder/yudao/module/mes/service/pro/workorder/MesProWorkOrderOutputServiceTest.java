package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderConfirmOutputReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrOperationAuditEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditServiceImpl;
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
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@Import({MesProWorkOrderOutputService.class, MesProEdhrOperationAuditServiceImpl.class,
        MesProWorkOrderOutputServiceTest.Transactions.class})
class MesProWorkOrderOutputServiceTest extends BaseDbUnitTest {
    @TestConfiguration
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Transactions {}

    private static final long ORDER = 9007199254740993L;
    private static final long DECISION = 9007199254740995L;
    private static final String MAX = "999999999999999999.999999";
    @Resource private DataSource dataSource;
    @Resource private MesProWorkOrderOutputService service;
    @Resource private MesProWorkOrderMapper orders;
    @Resource private MesProEdhrOperationAuditEventMapper events;
    @MockitoBean private MesMarketReleaseAccess marketReleaseAccess;
    @MockitoSpyBean private MesProEdhrOperationAuditService audit;
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepareReleasedOrder() {
        login();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("""
                INSERT INTO mes_pro_work_order (id, tenant_id, status, release_decision_id, released_by,
                    released_at, finish_date, quantity_produced, output_accounting_status, output_accounting_reason)
                VALUES (?, 1, 2, ?, 7, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 'PENDING', '缺少计量凭据')
                """, ORDER, DECISION);
        jdbc.update("""
                INSERT INTO mes_pro_edhr_release_transaction (id, tenant_id, work_order_id, batch_execution_id,
                    release_decision_id, release_status, approved_by, approval_signature_id)
                VALUES (11, 1, ?, 22, ?, 'RELEASED', 7, 33)
                """, ORDER, DECISION);
        jdbc.update("""
                INSERT INTO mes_pro_edhr_release_decision (id, tenant_id, work_order_id, batch_execution_id,
                    release_transaction_id, decision_status, actor_user_id, idempotency_key, payload_hash,
                    signoff_evidence_hash, audit_snapshot_json, decided_at)
                VALUES (?, 1, ?, 22, 11, 'RELEASED', 7, 'release', 'payload', 'signature', '{}', CURRENT_TIMESTAMP)
                """, DECISION, ORDER);
    }

    private static void login() {
        var actor = new LoginUser().setId(91L).setTenantId(1L).setInfo(Map.of(LoginUser.INFO_KEY_NICKNAME, "核实员"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null, List.of()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private MesProWorkOrderConfirmOutputReqVO request(String quantity, String evidence) {
        return new MesProWorkOrderConfirmOutputReqVO(ORDER, DECISION, quantity, evidence);
    }

    private Map<Long, String> visibleDecisions() {
        return service.confirmableDecisionIds(List.of(orders.selectById(ORDER)));
    }

    @Test
    void exactQuantityIsRecordedWithEvidenceWithoutResigningOrChangingRelease() throws Exception {
        var before = orders.selectById(ORDER);
        assertEquals(Map.of(ORDER, Long.toString(DECISION)), visibleDecisions());
        service.confirmOutput(request(MAX, "　 入库单 RK-001 \n"));
        var saved = orders.selectById(ORDER);
        assertEquals(new BigDecimal(MAX), saved.getQuantityProduced());
        assertEquals("RECORDED", saved.getOutputAccountingStatus());
        assertEquals("人工确认", saved.getOutputAccountingReason());
        assertEquals(before.getReleasedBy(), saved.getReleasedBy());
        assertEquals(before.getReleasedAt(), saved.getReleasedAt());
        assertEquals(before.getFinishDate(), saved.getFinishDate());
        assertEquals(DECISION, saved.getReleaseDecisionId());
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM mes_pro_edhr_release_transaction t
                JOIN mes_pro_edhr_release_decision d ON t.release_decision_id = d.id
                WHERE d.id = ? AND t.approved_by = 7 AND t.approval_signature_id = 33
                  AND d.actor_user_id = 7 AND d.signoff_evidence_hash = 'signature'
                  AND d.decision_status = 'RELEASED' AND t.release_status = 'RELEASED'
                """, Integer.class, DECISION));
        assertTrue(visibleDecisions().isEmpty());
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("5", "另一凭证")));
        var log = events.selectListByObject("WORK_ORDER", Long.toString(ORDER));
        assertEquals(1, log.size());
        var event = log.get(0);
        assertEquals(91L, event.getActorUserId());
        assertEquals("核实员", event.getActorUsername());
        assertEquals(22L, event.getBatchExecutionId());
        assertEquals("CONFIRM_OUTPUT", event.getOperationType());
        assertNotNull(event.getAuditHash());
        // 直接读回审计表，核对字段白名单，不能只检查传给审计服务的对象。
        String persisted = jdbc.queryForObject("SELECT metadata_json FROM mes_pro_edhr_operation_audit_event WHERE id = ?",
                String.class, event.getId());
        assertEquals(event.getMetadataJson(), persisted);
        var details = new ObjectMapper().readTree(persisted);
        var keys = new HashSet<String>();
        details.fieldNames().forEachRemaining(keys::add);
        assertEquals(Set.of("tenantId", "workOrderId", "releaseDecisionId", "releaseTransactionId", "actorUserId",
                "source", "previousStatus", "previousReason", "previousQuantity", "status", "quantity", "evidence"), keys);
        assertEquals("1", details.get("tenantId").textValue());
        assertEquals(Long.toString(ORDER), details.get("workOrderId").textValue());
        assertEquals("11", details.get("releaseTransactionId").textValue());
        assertEquals("91", details.get("actorUserId").textValue());
        assertEquals("RECORDED", details.get("status").textValue());
        assertEquals("MANUAL", details.get("source").textValue());
        assertEquals("PENDING", details.get("previousStatus").textValue());
        assertEquals("缺少计量凭据", details.get("previousReason").textValue());
        assertEquals(0, new BigDecimal(details.get("previousQuantity").textValue()).signum());
        assertEquals(Long.toString(DECISION), details.get("releaseDecisionId").textValue());
        assertEquals(MAX, details.get("quantity").textValue());
        assertEquals("入库单 RK-001", details.get("evidence").textValue());
    }

    @Test
    void historicalNullQuantityCanBeConfirmedOnlyWithTrimmedEvidence() throws Exception {
        jdbc.update("UPDATE mes_pro_work_order SET quantity_produced = NULL, output_accounting_status = NULL, output_accounting_reason = NULL WHERE id = ?", ORDER);
        assertEquals(Map.of(ORDER, Long.toString(DECISION)), visibleDecisions());
        service.confirmOutput(request("0.000001", " " + "凭".repeat(300) + "\t"));
        assertEquals(new BigDecimal("0.000001"), orders.selectById(ORDER).getQuantityProduced());
        var event = events.selectListByObject("WORK_ORDER", Long.toString(ORDER)).get(0);
        var details = new ObjectMapper().readTree(event.getMetadataJson());
        assertTrue(details.get("previousQuantity").isNull());
        assertTrue(details.get("previousStatus").isNull());
        assertEquals("凭".repeat(300), details.get("evidence").textValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE mes_pro_work_order SET status = 1", "UPDATE mes_pro_work_order SET status = 3",
            "UPDATE mes_pro_work_order SET output_accounting_status = 'RECORDED'",
            "UPDATE mes_pro_work_order SET quantity_produced = 1", "UPDATE mes_pro_work_order SET quantity_produced = -1",
            "UPDATE mes_pro_work_order SET tenant_id = 2", "UPDATE mes_pro_work_order SET release_decision_id = NULL",
            "UPDATE mes_pro_edhr_release_decision SET decision_status = 'REJECTED'",
            "UPDATE mes_pro_edhr_release_decision SET work_order_id = 4",
            "UPDATE mes_pro_edhr_release_decision SET deleted = TRUE",
            "UPDATE mes_pro_edhr_release_decision SET tenant_id = 2",
            "UPDATE mes_pro_edhr_release_transaction SET release_decision_id = 4",
            "UPDATE mes_pro_edhr_release_transaction SET tenant_id = 2",
            "UPDATE mes_pro_edhr_release_transaction SET release_status = 'WITHDRAWN'",
            "UPDATE mes_pro_edhr_release_transaction SET batch_execution_id = 55"
    })
    void invalidOrdersAreNeitherOfferedNorWritable(String change) {
        jdbc.update(change);
        var before = orders.selectById(ORDER);
        if (before != null) assertTrue(visibleDecisions().isEmpty());
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("2", "单据-12")));
        assertEquals(before, orders.selectById(ORDER));
        assertTrue(events.selectListByObject("WORK_ORDER", Long.toString(ORDER)).isEmpty());
    }

    @Test
    void rejectsStaleDecisionAndForeignOrMissingActor() {
        var stale = new MesProWorkOrderConfirmOutputReqVO(ORDER, DECISION - 1, "2", "凭证");
        assertThrows(ServiceException.class, () -> service.confirmOutput(stale));
        ((LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).setTenantId(2L);
        assertTrue(visibleDecisions().isEmpty());
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("2", "凭证")));
        SecurityContextHolder.clearContext();
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("2", "凭证")));
    }

    @Test
    void invalidDecimalOrMissingEvidenceNeverChangesOrder() {
        for (String value : List.of("", "0", "0.000000", "-1", "1e3", " 5", "1.", ".1", "+1", "1.0000001", "1000000000000000000")) {
            assertThrows(ServiceException.class, () -> service.confirmOutput(request(value, "凭证")), value);
        }
        assertThrows(ServiceException.class, () -> service.confirmOutput(request(null, "凭证")));
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("1", null)));
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("1", " \n\t　")));
        assertThrows(ServiceException.class, () -> service.confirmOutput(request("1", "单".repeat(301))));
        assertEquals("PENDING", orders.selectById(ORDER).getOutputAccountingStatus());
    }

    @Test
    void auditFailureRollsBackQuantityAndOriginalReason() {
        doThrow(new IllegalStateException("audit failed")).when(audit).recordInCallerTransaction(any());
        var before = orders.selectById(ORDER);
        assertThrows(IllegalStateException.class, () -> service.confirmOutput(request("2", "凭证-1")));
        assertEquals(before, orders.selectById(ORDER));
    }

    @Test
    void concurrentRequestsCanCommitOnlyOneQuantityAndOneAudit() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var tasks = List.of("2", "3").stream().map(value -> pool.submit(() -> {
                TenantContextHolder.setTenantId(1L);
                login();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    service.confirmOutput(request(value, "单据-" + value));
                    return value;
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContextHolder.clear();
                }
            })).toList();
            int rejected = 0;
            for (var task : tasks) {
                try {
                    String committed = task.get(10, TimeUnit.SECONDS);
                    assertEquals(0, new BigDecimal(committed).compareTo(orders.selectById(ORDER).getQuantityProduced()));
                } catch (ExecutionException e) {
                    assertInstanceOf(ServiceException.class, e.getCause());
                    rejected++;
                }
            }
            assertEquals(1, rejected);
            assertEquals(1, events.selectListByObject("WORK_ORDER", Long.toString(ORDER)).size());
        } finally {
            pool.shutdownNow();
        }
    }
}
