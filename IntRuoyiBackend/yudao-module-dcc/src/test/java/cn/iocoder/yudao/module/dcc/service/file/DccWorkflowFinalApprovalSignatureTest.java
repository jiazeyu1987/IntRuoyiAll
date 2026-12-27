package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DccWorkflowFinalApprovalSignatureTest {
    @BeforeEach void setTenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @ParameterizedTest
    @CsvSource({"APPROVE,false", "APPROVE,true", "REJECT,false", "REJECT,true"})
    void finalApprovalAndRejectionUseRealUnifiedSigningWithOptionalCompletionTime(String action, boolean withCompletion) {
        var unified = new ElectronicSignatureServiceImpl(Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC));
        var users = mock(AdminUserApi.class);
        var records = mock(ElectronicSignatureRecordMapper.class);
        var audit = mock(GxpAuditService.class);
        ReflectionTestUtils.setField(unified, "adminUserApi", users);
        ReflectionTestUtils.setField(unified, "signatureRecordMapper", records);
        ReflectionTestUtils.setField(unified, "gxpAuditService", audit);
        DccDelayedSignatureRoundtripTest.configureSigner(unified, users);
        var adapter = new DccControlledFileSignatureSubjectAdapter();
        var evidenceService = mock(DccControlledFileSignatureEvidenceService.class);
        when(evidenceService.createEvidence(any())).thenReturn(DccControlledFileSignatureEvidence.builder()
                .revisionId(10L).versionNo("A/1").sourceFileHash("source-hash").evidenceHash("domain-hmac").build());
        ReflectionTestUtils.setField(adapter, "signatureEvidenceService", evidenceService);
        ReflectionTestUtils.setField(unified, "subjectAdapters", List.of(adapter));
        when(records.insert(any(ElectronicSignatureRecordDO.class))).thenAnswer(call -> {
            call.<ElectronicSignatureRecordDO>getArgument(0).setId(71L);
            return 1;
        });
        String reason = "REJECT".equals(action) ? "批准退回\n补齐外来文件输出凭证" : "";
        var intent = prepare("DOC_CONTROL_APPROVAL", action, reason);
        String subject = DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L, "final-task", "DOC_CONTROL_APPROVAL",
                action, "DOC_CONTROL_APPROVAL_" + action, intent);
        try (var login = mockStatic(SecurityFrameworkUtils.class);
             var scope = DccControlledFileSignatureSubjectAdapter.openIntent(intent, null, null, "文控批准")) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            var result = unified.sign(new ElectronicSignatureCommand("DCC", action, "DCC_CONTROLLED_FILE", subject,
                    DccControlledFileSignatureSubjectAdapter.subjectVersion(subject), " final credential ", reason,
                    "final-command", withCompletion ? "2026-12-24T11:22:33" : null, withCompletion ? "Asia/Shanghai" : null));
            assertEquals(71L, result.signatureId());
            var saved = ArgumentCaptor.forClass(ElectronicSignatureRecordDO.class);
            verify(records).insert(saved.capture());
            var record = saved.getValue();
            assertEquals(action, record.getActionCode());
            assertEquals("final-round", record.getProcessInstanceId());
            assertEquals("final-task", record.getTaskId());
            assertEquals("DOC_CONTROL_APPROVAL", record.getNodeCode());
            assertEquals(32, record.getNodeOrder());
            assertEquals(reason, record.getReason());
            assertEquals(LocalDateTime.of(2026, 12, 25, 20, 0), record.getSignedAt());
            assertEquals(withCompletion ? LocalDateTime.of(2026, 12, 24, 11, 22, 33) : null, record.getBusinessOccurredAt());
            assertEquals("final-round", JsonUtils.parseTree(record.getCanonicalContentJson()).path("processInstanceId").asText());
            verify(users).reauthenticateForSignature(99L, " final credential ");
            verify(audit).append(any());
        }
    }

    @Test
    void finalApprovalFollowsDocumentReviewAndPrecedesDistributionWithoutAcceptingUnknownStages() {
        var adapter = new DccControlledFileSignatureSubjectAdapter();
        int previous = -1;
        for (String stage : List.of("DOC_CONTROL_REVIEW", "DOC_CONTROL_APPROVAL", "DISTRIBUTION")) {
            var intent = prepare(stage, "APPROVE", "同意");
            try (var scope = DccControlledFileSignatureSubjectAdapter.openIntent(intent, null, null, "审批通过")) {
                String subject = DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L, "final-task", stage,
                        "APPROVE", stage + "_APPROVE", intent);
                int order = adapter.loadAndAuthorize(new SignatureSubjectCommand(99L, "DCC", "APPROVE", "DCC_CONTROLLED_FILE",
                        subject, DccControlledFileSignatureSubjectAdapter.subjectVersion(subject), "同意")).nodeOrder();
                assertTrue(previous < order);
                previous = order;
            }
        }
        var intent = prepare("UNKNOWN", "APPROVE", "同意");
        try (var scope = DccControlledFileSignatureSubjectAdapter.openIntent(intent, null, null, "审批通过")) {
            String subject = DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L, "final-task", "UNKNOWN",
                    "APPROVE", "UNKNOWN_APPROVE", intent);
            assertThrows(IllegalArgumentException.class, () -> adapter.loadAndAuthorize(new SignatureSubjectCommand(
                    99L, "DCC", "APPROVE", "DCC_CONTROLLED_FILE", subject,
                    DccControlledFileSignatureSubjectAdapter.subjectVersion(subject), "同意")));
        }
    }

    private static DccControlledFileSignatureEvidence prepare(String stage, String action, String reason) {
        var request = DccControlledFileSignatureEvidenceCreateReq.builder()
                .tenantId(1L).controlledFileId(10L).taskId("final-task").processInstanceId("final-round")
                .signerUserId(99L).meaningCode(stage + "_" + action).reasonText(reason).authenticationMethod("PASSWORD").build();
        return DccControlledFileSignatureEvidence.builder().revisionId(10L).versionNo("A/1")
                .processInstanceId("final-round").evidencePayloadVersion("v4-workflow")
                .recordHashSnapshot("source-hash").sourceFileHash("source-hash").evidenceHash("")
                .canonicalPayload(JsonUtils.toJsonString(request)).build();
    }
}
