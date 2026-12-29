package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesWorkOrderAbnormalCloseReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesWorkOrderAbnormalCloseServiceTest {
    private final MesProcessPoolActiveOrderMapper orders = mock(MesProcessPoolActiveOrderMapper.class);
    private final MesProWorkOrderMapper workOrders = mock(MesProWorkOrderMapper.class);
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications = mock(MesProcessPoolActiveOrderReleaseApplicationMapper.class);
    private final MesProEdhrNonconformanceReviewService reviews = mock(MesProEdhrNonconformanceReviewService.class);
    private final MesProEdhrDeviationMapper deviations = mock(MesProEdhrDeviationMapper.class);
    private final MesProcessPoolWorkOrderAbnormalMapper abnormalities = mock(MesProcessPoolWorkOrderAbnormalMapper.class);
    private final ElectronicSignatureService signatures = mock(ElectronicSignatureService.class);
    private final MesProcessPoolTeamMaintenanceAuditMapper audits = mock(MesProcessPoolTeamMaintenanceAuditMapper.class);
    private final DccElectronicSignatureAuthorizationService authorization = mock(DccElectronicSignatureAuthorizationService.class);
    private final MesWorkOrderAbnormalCloseService service = new MesWorkOrderAbnormalCloseService(mock(GxpAuditService.class),
            mock(AdminUserApi.class), authorization, orders, workOrders, applications, reviews, deviations, abnormalities, signatures, audits);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 18, 18, 0);
    private final MesProcessPoolActiveOrderDO order = MesProcessPoolActiveOrderDO.builder().id(11L).leaderUserId(2L)
            .activeStatus("ACTIVE").businessStatus("ACTIVE").workOrderId(5L).version(4).joinedAt(now.minusHours(2)).build();
    private final MesProWorkOrderDO work = MesProWorkOrderDO.builder().id(5L).code("881MO090889").batchCode("34126020001").build();
    private final MesProcessPoolWorkOrderAbnormalDO issue = MesProcessPoolWorkOrderAbnormalDO.builder().id(33L)
            .workOrderId(5L).reportedAt(now.minusHours(1)).reporterUserId(2L).abnormalReasonCode("ACTIVE_ORDER_ABNORMAL")
            .reportStatus("REPORTED").abnormalDescription("E2E流程验证").build();

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(9L);
        order.setTenantId(9L);
        work.setTenantId(9L);
        issue.setTenantId(9L);
        when(orders.selectByIdForUpdate(11L)).thenReturn(order);
        when(workOrders.selectByIdForUpdate(5L)).thenReturn(work);
        when(abnormalities.selectLatestOpenForUpdate(9L, 5L)).thenReturn(issue);
        when(authorization.isElectronicSignatureEnabled(2L)).thenReturn(true);
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    private MesWorkOrderAbnormalCloseReqVO preview() {
        // 已持久化的旧 leader_payload 没有异常 ID，只用活跃订单 ID 请求实时处置数据。
        var row = JsonUtils.parseObject("{\"id\":11,\"abnormal\":true,\"workOrderCode\":\"881MO090889\"}", MesTeamLeaderActiveOrderRow.class);
        var live = service.disposition(2L, row.getId());
        assertEquals(row.getWorkOrderCode(), live.workOrderCode());
        assertEquals("33", live.abnormalId());
        assertEquals("34126020001", live.batchCode());
        assertEquals("E2E流程验证", live.abnormalDescription());
        var request = new MesWorkOrderAbnormalCloseReqVO();
        request.setActiveOrderId(row.getId());
        request.setAbnormalId(Long.valueOf(live.abnormalId()));
        request.setExpectedVersion(live.expectedVersion());
        request.setCloseRemark("  已核对演练记录  ");
        request.setSignaturePassword(UUID.randomUUID().toString());
        return request;
    }

    private void arrangeSigned() {
        when(signatures.sign(any())).thenAnswer(call -> {
            ElectronicSignatureCommand cmd = call.getArgument(0);
            var adapter = new MesWorkOrderAbnormalSignatureAdapter(orders, abnormalities);
            var actual = adapter.loadAndAuthorize(new SignatureSubjectCommand(2L, cmd.moduleCode(), cmd.actionCode(),
                    cmd.subjectType(), cmd.subjectId(), cmd.expectedSubjectVersion(), cmd.reason()));
            assertEquals(cmd.expectedSubjectVersion(), actual.subjectVersion());
            assertTrue(actual.canonicalContentJson().contains("已核对演练记录"));
            assertFalse(actual.canonicalContentJson().contains(cmd.credential()));
            return new ElectronicSignatureResult(72L, "VALID", now, null, null, actual.subjectVersion(), null, null, null, null);
        });
    }

    @ParameterizedTest @ValueSource(strings = {"REPORTED", "PROCESSING"})
    void oldSummaryCanCloseExactlyOneLiveReportWithEvidence(String status) {
        issue.setReportStatus(status);
        var request = preview();
        arrangeSigned();
        when(abnormalities.closeOpen(issue, "已核对演练记录", now)).thenReturn(1);
        when(audits.insert(any(MesProcessPoolTeamMaintenanceAuditDO.class))).thenReturn(1);
        service.close(2L, request);
        var capture = ArgumentCaptor.forClass(MesProcessPoolTeamMaintenanceAuditDO.class);
        verify(audits).insert(capture.capture());
        var audit = capture.getValue();
        assertEquals(11L, audit.getTargetId());
        assertEquals(2L, audit.getOperatorUserId());
        assertTrue(audit.getBeforeSnapshot().contains("E2E流程验证"));
        assertTrue(audit.getAfterSnapshot().contains("\"signatureId\":72"));
        assertFalse(audit.getAfterSnapshot().contains(request.getSignaturePassword()));
        when(abnormalities.selectLatestOpenForUpdate(9L, 5L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.close(2L, request));
        verify(signatures).sign(any());
        verify(abnormalities).closeOpen(issue, "已核对演练记录", now);
    }

    @ParameterizedTest @ValueSource(strings = {"otherLeader", "tenant", "frozen", "removed", "closed", "version", "replaced",
            "changed", "oldCycle", "workOrder", "release", "ncr", "deviation", "blank", "unsigned", "unauthorized", "batch",
            "wrongId", "wrongVersion", "workMismatch", "otherSource", "changedStatus"})
    void staleOrUnauthorizedSubmissionCannotSignOrWrite(String scenario) {
        var request = preview();
        switch (scenario) {
            case "otherLeader" -> order.setLeaderUserId(99L);
            case "tenant" -> issue.setTenantId(99L);
            case "frozen" -> work.setTemporaryFrozen(true);
            case "removed" -> order.setActiveStatus("REMOVED");
            case "closed" -> issue.setReportStatus("CLOSED");
            case "version" -> order.setVersion(5);
            case "replaced" -> issue.setId(34L);
            case "changed" -> issue.setAbnormalDescription("另一条说明");
            case "oldCycle" -> issue.setReportedAt(now.minusDays(2));
            case "workOrder" -> issue.setWorkOrderId(99L);
            case "release" -> when(applications.selectListByActiveOrderIdsForUpdate(List.of(11L)))
                    .thenReturn(List.of(new MesProcessPoolActiveOrderReleaseApplicationDO()));
            case "ncr" -> doThrow(new ServiceException(409, "待QA处置")).when(reviews).ensureWorkOrderNotFrozen(eq(5L), anyString());
            case "deviation" -> when(deviations.selectOne(any())).thenReturn(new MesProEdhrDeviationDO());
            case "blank" -> request.setCloseRemark(" ");
            case "unsigned" -> request.setSignaturePassword("");
            case "unauthorized" -> when(authorization.isElectronicSignatureEnabled(2L)).thenReturn(false);
            case "batch" -> work.setBatchCode("changed");
            case "wrongId" -> request.setAbnormalId(34L);
            case "wrongVersion" -> request.setExpectedVersion("f".repeat(64));
            case "workMismatch" -> work.setId(99L);
            case "otherSource" -> issue.setAbnormalReasonCode("OTHER");
            case "changedStatus" -> issue.setReportStatus("PROCESSING");
            default -> fail(scenario);
        }
        assertThrows(ServiceException.class, () -> service.close(2L, request));
        verifyNoInteractions(signatures, audits);
        verify(abnormalities, never()).closeOpen(any(), any(), any());
    }

    @Test void rejectsForeignReadBeforeExposingReport() {
        assertThrows(ServiceException.class, () -> service.disposition(3L, 11L));
        verifyNoInteractions(abnormalities, signatures, audits);
    }

    @Test void failedSignatureCannotUpdate() {
        var request = preview();
        when(signatures.sign(any())).thenThrow(new ServiceException(403, "签名失败"));
        assertThrows(ServiceException.class, () -> service.close(2L, request));
        verify(abnormalities, never()).closeOpen(any(), any(), any());
        verifyNoInteractions(audits);
    }

    @Test void lostConditionalUpdateFailsTransactionBeforeSuccessAudit() {
        var request = preview();
        arrangeSigned();
        assertThrows(ServiceException.class, () -> service.close(2L, request));
        verify(abnormalities).closeOpen(issue, "已核对演练记录", now);
        verifyNoInteractions(audits);
    }

    @Test void missingAuditFailsTransaction() {
        var request = preview();
        arrangeSigned();
        when(abnormalities.closeOpen(issue, "已核对演练记录", now)).thenReturn(1);
        assertThrows(ServiceException.class, () -> service.close(2L, request));
        verify(audits).insert(any(MesProcessPoolTeamMaintenanceAuditDO.class));
    }
}
