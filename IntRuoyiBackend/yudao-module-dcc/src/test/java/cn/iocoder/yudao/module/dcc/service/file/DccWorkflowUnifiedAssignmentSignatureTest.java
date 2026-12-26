package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureServiceImpl;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DccWorkflowUnifiedAssignmentSignatureTest {
    private static DccControlledFileSignatureEvidence prepare(String task, String round, String meaning, String reason) {
        var request = DccControlledFileSignatureEvidenceCreateReq.builder()
                .tenantId(1L).controlledFileId(10L).taskId(task).processInstanceId(round)
                .signerUserId(99L).meaningCode(meaning).reasonText(reason).authenticationMethod("PASSWORD")
                .assignment("MATRIX_REVIEW_ASSIGN".equals(meaning) ? new DccSignoffAssignmentFacts(51L,
                        List.of(new DccSignoffAssignmentFacts.Assignee(99L, 55L)), "a".repeat(64), "b".repeat(64)) : null)
                .build();
        return DccControlledFileSignatureEvidence.builder().revisionId(10L).versionNo("A/1")
                .processInstanceId(round).evidencePayloadVersion("v4-workflow")
                .recordHashSnapshot("source-hash").sourceFileHash("source-hash").evidenceHash("")
                .canonicalPayload(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(request)).build();
    }

    @org.junit.jupiter.api.BeforeEach void setTenant() { TenantContextHolder.setTenantId(1L); }
    @org.junit.jupiter.api.AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test
    void assignmentSignsThroughRealUnifiedServiceAndRegisteredDccAdapter() {
        var unified = new ElectronicSignatureServiceImpl(java.time.Clock.systemUTC());
        var users = mock(AdminUserApi.class);
        var records = mock(ElectronicSignatureRecordMapper.class);
        var audit = mock(GxpAuditService.class);
        ReflectionTestUtils.setField(unified, "adminUserApi", users);
        ReflectionTestUtils.setField(unified, "signatureRecordMapper", records);
        ReflectionTestUtils.setField(unified, "gxpAuditService", audit);
        var adapter = new DccControlledFileSignatureSubjectAdapter();
        var evidenceService = mock(DccControlledFileSignatureEvidenceService.class);
        when(evidenceService.createEvidence(any())).thenReturn(DccControlledFileSignatureEvidence.builder()
                .revisionId(10L).versionNo("A/1").sourceFileHash("source-hash").evidenceHash("domain-hmac").build());
        ReflectionTestUtils.setField(adapter, "signatureEvidenceService", evidenceService);
        ReflectionTestUtils.setField(unified, "subjectAdapters", List.of(adapter));
        DccDelayedSignatureRoundtripTest.configureSigner(unified, users);
        when(records.insert(any(ElectronicSignatureRecordDO.class))).thenAnswer(call -> {
            call.<ElectronicSignatureRecordDO>getArgument(0).setId(71L);
            return 1;
        });
        String opinion = "意见\n第二行\t\"引号\"\\路径" + "甲".repeat(900);
        var evidence = prepare("assignment-task", "round-1", "MATRIX_REVIEW_ASSIGN", opinion);
        String subject = DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L, "assignment-task", "MATRIX_REVIEW",
                "ASSIGN", "MATRIX_REVIEW_ASSIGN", evidence);
        try (var login = mockStatic(SecurityFrameworkUtils.class);
             var scope = DccControlledFileSignatureSubjectAdapter.openIntent(evidence, null, null, "会签指派")) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            var result = unified.sign(new ElectronicSignatureCommand("DCC", "ASSIGN", "DCC_CONTROLLED_FILE", subject,
                    DccControlledFileSignatureSubjectAdapter.subjectVersion(subject), "test-credential", opinion,
                    "assignment-command-1", null, null));
            assertEquals(71L, result.signatureId());
            var saved = ArgumentCaptor.forClass(ElectronicSignatureRecordDO.class);
            verify(records).insert(saved.capture());
            var json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(saved.getValue().getCanonicalContentJson());
            assertEquals(opinion, saved.getValue().getReason());
            assertEquals(opinion, json.path("reason").asText());
            assertEquals("b".repeat(64), json.path("assignment").path("relationPayloadHash").asText());
            assertEquals("ASSIGN", saved.getValue().getActionCode());
            assertEquals("ASSIGN", saved.getValue().getMeaningCode());
            assertNotNull(saved.getValue().getEvidenceHash());
            verify(users).reauthenticateForSignature(99L, "test-credential");
            verify(audit).append(any());
        }
    }

    @Test
    void assignmentDomainVerifierMustNormalizeToTheSignedAssignedOutcome() {
        assertEquals("ASSIGNED", ReflectionTestUtils.invokeMethod(new DccElectronicSignatureManagementServiceImpl(),
                "normalizeTaskActionResult", "ASSIGN"));
    }

    @Test
    void workflowSubjectCarriesItsFrozenRoundAndRejectsActionOrVersionSubstitution() {
        var adapter=new DccControlledFileSignatureSubjectAdapter();
        var evidence = prepare("obsolete-task", "obsolete-round-2", "MATRIX_REVIEW_ASSIGN", "指派本人");
        String subject=DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L,"obsolete-task","MATRIX_REVIEW",
                "ASSIGN","MATRIX_REVIEW_ASSIGN",evidence);
        String version=DccControlledFileSignatureSubjectAdapter.subjectVersion(subject);
        var command = new SignatureSubjectCommand(99L,"DCC","ASSIGN","DCC_CONTROLLED_FILE",subject,version,"指派本人");
        assertThrows(IllegalArgumentException.class, () -> adapter.loadAndAuthorize(command));
        try (var scope = DccControlledFileSignatureSubjectAdapter.openIntent(evidence, null, null, "会签指派")) {
            var snapshot = adapter.loadAndAuthorize(command);
            assertEquals("obsolete-round-2",snapshot.processInstanceId());
            assertTrue(snapshot.canonicalContentJson().contains("\"processInstanceId\":\"obsolete-round-2\""));
            assertThrows(IllegalArgumentException.class,()->adapter.loadAndAuthorize(new SignatureSubjectCommand(
                    99L,"DCC","APPROVE","DCC_CONTROLLED_FILE",subject,version,"同意")));
            assertThrows(IllegalArgumentException.class,()->adapter.loadAndAuthorize(new SignatureSubjectCommand(
                    99L,"DCC","ASSIGN","DCC_CONTROLLED_FILE",subject,"changed-subject-version","指派本人")));
        }
        assertThrows(IllegalArgumentException.class, () -> adapter.loadAndAuthorize(command));
    }
    @Test
    void workflowSignatureNodeOrderMatchesMatrixThenApprovalThenDocumentControl() {
        var adapter=new DccControlledFileSignatureSubjectAdapter();
        java.util.List<Integer> orders=new java.util.ArrayList<>();
        for(String stage:java.util.List.of("MATRIX_REVIEW","MATRIX_APPROVAL","DOC_CONTROL_REVIEW")) {
            var evidence = prepare(stage+"-task", "workflow-round", stage+"_APPROVE", "同意");
            try (var scope = DccControlledFileSignatureSubjectAdapter.openIntent(evidence, null, null, "审核通过")) {
                String subject=DccControlledFileSignatureSubjectAdapter.encodeSubjectId(10L,stage+"-task",stage,
                        "APPROVE",stage+"_APPROVE",evidence);
                orders.add(adapter.loadAndAuthorize(new SignatureSubjectCommand(99L,"DCC","APPROVE","DCC_CONTROLLED_FILE",
                        subject,DccControlledFileSignatureSubjectAdapter.subjectVersion(subject),"同意")).nodeOrder());
            }
        }
        assertTrue(orders.get(0)<orders.get(1));
        assertTrue(orders.get(1)<orders.get(2),"new workflow cannot show document control ahead of completed matrix approval");
    }
}
