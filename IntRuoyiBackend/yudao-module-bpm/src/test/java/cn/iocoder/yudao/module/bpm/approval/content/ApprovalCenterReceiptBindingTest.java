package cn.iocoder.yudao.module.bpm.approval.content;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.*;
import cn.iocoder.yudao.module.bpm.dal.dataobject.approval.BpmApprovalReviewReceiptDO;
import cn.iocoder.yudao.module.signature.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ApprovalCenterReceiptBindingTest {
    @Test void completedTimeIsProjectedWithoutRewritingTheSealedReceipt() {
        var original = new ApprovalDecisionReceipt("1","key","2","3","hash","APPROVE",
                "RELEASED","2026-12-30T17:54:11+08:00", null);
        String json = JsonUtils.toJsonString(original);
        assertFalse(ApprovalContentJson.parse(json).has("completedAt"));
        assertFalse(ApprovalContentJson.parse(json).has("signerName"));
        assertFalse(ApprovalContentJson.parse(json).has("signedAt"));
        var row = new BpmApprovalReviewReceiptDO();
        row.setResponseJson(json);
        row.setVerifiedCompletedAt(LocalDateTime.of(2026,12,29,17,54,4));
        row.setVerifiedSignerName("原签署人");
        row.setVerifiedSignedAt(LocalDateTime.of(2026,12,30,17,54,11));
        var response = new ApprovalCenterReceiptService(null,null,null,null,null).response(row);
        assertEquals("2026-12-29T17:54:04+08:00", response.completedAt());
        assertEquals("原签署人", response.signerName());
        assertEquals("2026-12-30T17:54:11+08:00", response.signedAt());
        assertEquals(original.committedAt(), response.committedAt());
        assertEquals(json, row.getResponseJson());
        assertNull(original.completedAt());
    }

    @Test void receiptWithoutManualBusinessTimeUsesTheSameOriginalSigningTime() {
        var original = new ApprovalDecisionReceipt("1","key","2","3","hash","APPROVE",
                "RELEASED","2026-12-30T17:54:11+08:00", null);
        var row = new BpmApprovalReviewReceiptDO();
        row.setResponseJson(JsonUtils.toJsonString(original));
        var signedAt = LocalDateTime.of(2026,12,30,17,54,11);
        row.setVerifiedCompletedAt(SignatureBusinessTime.completedAt(null, signedAt));
        row.setVerifiedSignerName("冻结姓名");
        row.setVerifiedSignedAt(signedAt);

        var response = new ApprovalCenterReceiptService(null,null,null,null,null).response(row);

        assertEquals("冻结姓名", response.signerName());
        assertEquals(response.signedAt(), response.completedAt());
        assertEquals(original, JsonUtils.parseObject(row.getResponseJson(), ApprovalDecisionReceipt.class));
    }

    @Test void sameKeyCannotReplayThroughAnotherModuleAndNoAuthenticationRuns() {
        var identity=new ApprovalIdentity(1L,"EDHR","EDHR_WORK_TASK","2",null,"EDHR_RELEASE","3");
        var old=new BpmApprovalReviewReceiptDO();old.setIdentityJson(ApprovalCenterReviewFacade.identityJson(identity));
        var receipts=mock(ApprovalCenterReceiptService.class);when(receipts.findVerified(eq(4L),anyString())).thenReturn(old);
        var auth=mock(ElectronicSignatureAuthenticationFacade.class);
        var facade=new ApprovalCenterReviewFacade(mock(ApprovalReviewPrepareService.class),receipts,auth,mock(ApprovalCenterReviewExecutor.class));
        var command=new ApprovalTaskReviewCommand().setModuleCode(ApprovalModuleCode.BPM).setSourceTaskType("EDHR_WORK_TASK").setSourceTaskId("2").setResult(ApprovalTaskReviewResult.APPROVE).setReason("reviewed").setIdempotencyKey(UUID.randomUUID().toString());
        assertThrows(IllegalArgumentException.class,()->facade.review(4L,command));
        assertThrows(IllegalArgumentException.class,()->ApprovalCenterReviewFacade.requestHash(4L,identity,command));
        verifyNoInteractions(auth);
    }

    @Test void sameModuleSameKeyReplaysProducerIdentityWithNullProcessWithoutAuthentication() {
        var identity=new ApprovalIdentity(1L,"EDHR","EDHR_WORK_TASK","2",null,"EDHR_RELEASE","3");
        var identityJson=ApprovalCenterReviewFacade.identityJson(identity);
        assertTrue(ApprovalContentJson.parse(identityJson).has("processInstanceId"));
        assertTrue(ApprovalContentJson.parse(identityJson).get("processInstanceId").isNull());
        var command=new ApprovalTaskReviewCommand().setModuleCode(ApprovalModuleCode.EDHR)
                .setSourceTaskType("EDHR_WORK_TASK").setSourceTaskId("2").setResult(ApprovalTaskReviewResult.APPROVE)
                .setReason("").setIdempotencyKey(UUID.randomUUID().toString())
                .setPrepareId(UUID.randomUUID().toString()).setExpectedSubjectVersion("EDHR1:version")
                .setExpectedContentHash("a".repeat(64)).setContentPolicyVersion("approval-content-v1");
        var old=new BpmApprovalReviewReceiptDO();old.setIdentityJson(identityJson);
        old.setRequestHash(ApprovalCenterReviewFacade.requestHash(4L,identity,command));
        var receipts=mock(ApprovalCenterReceiptService.class);
        when(receipts.findVerified(4L,command.getIdempotencyKey())).thenReturn(old);
        var response=new ApprovalDecisionReceipt("receipt",command.getIdempotencyKey(),command.getPrepareId(),"signature","b".repeat(64),"APPROVE","RELEASED","2026-10-10T00:00:00Z", null);
        when(receipts.response(old)).thenReturn(response);
        var prepares=mock(ApprovalReviewPrepareService.class);var auth=mock(ElectronicSignatureAuthenticationFacade.class);
        var executor=mock(ApprovalCenterReviewExecutor.class);
        var facade=new ApprovalCenterReviewFacade(prepares,receipts,auth,executor);
        assertSame(response,facade.review(4L,command));
        verifyNoInteractions(prepares,auth,executor);
    }

    @Test void blankOpinionCannotBeUsedForOtherSubjectsOrRejection() {
        for (var subject : List.of("EDHR_RELEASE", "EDHR_FORM")) {
            for (var result : ApprovalTaskReviewResult.values()) {
                if ("EDHR_RELEASE".equals(subject) && result == ApprovalTaskReviewResult.APPROVE) continue;
                var identity = new ApprovalIdentity(1L, "EDHR", "EDHR_WORK_TASK", "2", null, subject, "3");
                var old = new BpmApprovalReviewReceiptDO(); old.setIdentityJson(ApprovalCenterReviewFacade.identityJson(identity));
                var receipts = mock(ApprovalCenterReceiptService.class);
                when(receipts.findVerified(eq(4L), anyString())).thenReturn(old);
                var auth = mock(ElectronicSignatureAuthenticationFacade.class);
                var executor = mock(ApprovalCenterReviewExecutor.class);
                var facade = new ApprovalCenterReviewFacade(mock(ApprovalReviewPrepareService.class), receipts, auth, executor);
                var command = new ApprovalTaskReviewCommand().setModuleCode(ApprovalModuleCode.EDHR)
                        .setSourceTaskType("EDHR_WORK_TASK").setSourceTaskId("2").setResult(result)
                        .setReason(" ").setIdempotencyKey(UUID.randomUUID().toString());
                var error = assertThrows(IllegalArgumentException.class, () -> facade.review(4L, command));
                assertEquals(result == ApprovalTaskReviewResult.REJECT
                        ? "APPROVAL_REVIEW_REASON_REQUIRED" : "APPROVAL_REVIEW_REASON_INVALID", error.getMessage());
                verifyNoInteractions(auth, executor);
            }
        }
    }

    @Test void receiptRejectsValidSignatureFromWrongDomainSubjectOrStablePrepareContext() {
        var row=new BpmApprovalReviewReceiptDO();row.setTenantId(1L);row.setActorId(4L);row.setOperatorId(4L);row.setIdentityDomain("SYSTEM_USER");row.setIdempotencyKey(UUID.randomUUID().toString());row.setPrepareId(UUID.randomUUID().toString());row.setActionCode("APPROVE");row.setReason("reviewed");row.setRequestHash("a".repeat(64));row.setSubjectVersion("EDHR1:"+"b".repeat(64));row.setPreviewContentHash("c".repeat(64));row.setContentPolicyVersion("approval-content-v1");row.setIdentityJson(ApprovalCenterReviewFacade.identityJson(new ApprovalIdentity(1L,"EDHR","EDHR_WORK_TASK","2",null,"EDHR_RELEASE","3")));
        var content=ApprovalContentJson.parse("{\"evidenceFormatVersion\":\"V2\",\"commandHashVersion\":\"V2\",\"signatureIdentity\":{\"domain\":\"SYSTEM_USER\",\"signerId\":\"4\",\"operatorId\":\"4\",\"tenantId\":\"1\"}}");
        var fact=mock(ElectronicSignatureVerifiedFactService.VerifiedSignatureFact.class);
        when(fact.tenantId()).thenReturn(1L);when(fact.moduleCode()).thenReturn("BPM");when(fact.subjectType()).thenReturn("BPM_APPROVAL_TASK");when(fact.subjectId()).thenReturn("EDHR_RELEASE:3");when(fact.actionCode()).thenReturn("APPROVE");when(fact.reason()).thenReturn("reviewed");when(fact.idempotencyKey()).thenReturn("AC:"+row.getIdempotencyKey()+":CENTER");when(fact.taskId()).thenReturn("2");
        var stable=new LinkedHashMap<String,Object>();stable.put("itemCode","CENTER");stable.put("centerRequestHash",row.getRequestHash());stable.put("prepareId",row.getPrepareId());stable.put("contentPolicyVersion",row.getContentPolicyVersion());stable.put("previewContentHash",row.getPreviewContentHash());stable.put("identity",ApprovalContentJson.parse(row.getIdentityJson()));
        var request=new LinkedHashMap<String,Object>();request.put("commandHashVersion","V2");request.put("tenantId","1");request.put("operatorId","4");request.put("identityDomain","SYSTEM_USER");request.put("actorId","4");request.put("moduleCode","BPM");request.put("actionCode","APPROVE");request.put("subjectType","BPM_APPROVAL_TASK");request.put("stableSubjectKey",stable);request.put("expectedSubjectVersion",row.getSubjectVersion());request.put("reason","reviewed");request.put("idempotencyKey","AC:"+row.getIdempotencyKey()+":CENTER");request.put("businessOccurredAt",null);request.put("businessTimeZone",null);
        when(fact.commandHash()).thenReturn(ElectronicSignatureV2Protocol.hash(request));
        assertDoesNotThrow(()->ApprovalCenterReceiptService.requireCenterSignatureBinding(row,fact,content));
        var wrongDomain=content.deepCopy();((com.fasterxml.jackson.databind.node.ObjectNode)wrongDomain.get("signatureIdentity")).put("domain","MES_EMPLOYEE_PROFILE");
        assertThrows(IllegalStateException.class,()->ApprovalCenterReceiptService.requireCenterSignatureBinding(row,fact,wrongDomain));
        when(fact.subjectId()).thenReturn("EDHR_RELEASE:999");
        assertThrows(IllegalStateException.class,()->ApprovalCenterReceiptService.requireCenterSignatureBinding(row,fact,content));
        when(fact.subjectId()).thenReturn("EDHR_RELEASE:3");row.setPrepareId(UUID.randomUUID().toString());
        assertThrows(IllegalStateException.class,()->ApprovalCenterReceiptService.requireCenterSignatureBinding(row,fact,content));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"2026-12-23T11:12:13", "2026-12-23T11:12:00"})
    void receiptRebuildsOriginalTimeFromVerifiedFactRegardlessOfCurrentRequest(String completedAt) {
        var fixture = new TimedReceiptFixture(completedAt);
        var before = RequestContextHolder.getRequestAttributes();
        try {
            RequestContextHolder.resetRequestAttributes();
            assertDoesNotThrow(fixture::verify);
            var request = new MockHttpServletRequest();
            request.addHeader(SignatureBusinessTime.HEADER, "2026-12-24T16:17:18");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
            assertDoesNotThrow(fixture::verify);
            when(fixture.fact.businessOccurredAt()).thenReturn(completedAt == null
                    ? LocalDateTime.parse("2026-12-23T11:12:13") : null);
            var error = assertThrows(IllegalStateException.class, fixture::verify);
            assertEquals("APPROVAL_RECEIPT_SIGNATURE_COMMAND_MISMATCH", error.getMessage());
        } finally { RequestContextHolder.setRequestAttributes(before); }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"2026-12-23T11:12:13"})
    void successfulReleaseRetryRequiresOriginalTimeDeclaration(String originalTime) {
        var before = RequestContextHolder.getRequestAttributes();
        try {
            bindTime(originalTime);
            var identity = new ApprovalIdentity(1L, "EDHR", "EDHR_WORK_TASK", "2", null, "EDHR_RELEASE", "3");
            var command = new ApprovalTaskReviewCommand().setModuleCode(ApprovalModuleCode.EDHR)
                    .setSourceTaskType("EDHR_WORK_TASK").setSourceTaskId("2").setResult(ApprovalTaskReviewResult.APPROVE)
                    .setReason("同意放行").setIdempotencyKey(UUID.randomUUID().toString())
                    .setPrepareId(UUID.randomUUID().toString()).setExpectedSubjectVersion("EDHR1:version")
                    .setExpectedContentHash("a".repeat(64)).setContentPolicyVersion("approval-content-v1");
            var old = new BpmApprovalReviewReceiptDO();
            old.setIdentityJson(ApprovalCenterReviewFacade.identityJson(identity));
            old.setRequestHash(ApprovalCenterReviewFacade.requestHash(4L, identity, command));
            var receipts = mock(ApprovalCenterReceiptService.class);
            when(receipts.findVerified(4L, command.getIdempotencyKey())).thenReturn(old);
            var response = new ApprovalDecisionReceipt("receipt", command.getIdempotencyKey(), command.getPrepareId(),
                    "signature", "b".repeat(64), "APPROVE", "RELEASED", "2026-12-25T09:00:00+08:00", null);
            when(receipts.response(old)).thenReturn(response);
            var prepares = mock(ApprovalReviewPrepareService.class);
            var authentication = mock(ElectronicSignatureAuthenticationFacade.class);
            var executor = mock(ApprovalCenterReviewExecutor.class);
            var facade = new ApprovalCenterReviewFacade(prepares, receipts, authentication, executor);

            assertSame(response, facade.review(4L, command));
            for (var changed : new String[] {null, "2026-12-23T11:12:13", "2026-12-23T11:12:14"}) {
                if (Objects.equals(originalTime, changed)) continue;
                bindTime(changed);
                var error = assertThrows(IllegalArgumentException.class, () -> facade.review(4L, command));
                assertEquals("APPROVAL_IDEMPOTENCY_CONFLICT", error.getMessage());
            }
            verify(receipts, times(1)).response(old);
            verifyNoInteractions(prepares, authentication, executor);
        } finally { RequestContextHolder.setRequestAttributes(before); }
    }

    private static void bindTime(String time) {
        var request = new MockHttpServletRequest();
        if (time != null) request.addHeader(SignatureBusinessTime.HEADER, time);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private static final class TimedReceiptFixture {
        final BpmApprovalReviewReceiptDO row = new BpmApprovalReviewReceiptDO();
        final ElectronicSignatureVerifiedFactService.VerifiedSignatureFact fact =
                mock(ElectronicSignatureVerifiedFactService.VerifiedSignatureFact.class);
        final com.fasterxml.jackson.databind.JsonNode content = ApprovalContentJson.parse("""
                {"evidenceFormatVersion":"V2","commandHashVersion":"V2","signatureIdentity":{
                 "domain":"SYSTEM_USER","signerId":"4","operatorId":"4","tenantId":"1"}}
                """);

        TimedReceiptFixture(String completedAt) {
            row.setTenantId(1L); row.setActorId(4L); row.setOperatorId(4L); row.setIdentityDomain("SYSTEM_USER");
            row.setIdempotencyKey(UUID.randomUUID().toString()); row.setPrepareId(UUID.randomUUID().toString());
            row.setActionCode("APPROVE"); row.setReason("同意放行"); row.setRequestHash("a".repeat(64));
            row.setSubjectVersion("EDHR1:" + "b".repeat(64)); row.setPreviewContentHash("c".repeat(64));
            row.setContentPolicyVersion("approval-content-v1");
            row.setIdentityJson(ApprovalCenterReviewFacade.identityJson(
                    new ApprovalIdentity(1L, "EDHR", "EDHR_WORK_TASK", "2", null, "EDHR_RELEASE", "3")));
            when(fact.tenantId()).thenReturn(1L); when(fact.moduleCode()).thenReturn("BPM");
            when(fact.subjectType()).thenReturn("BPM_APPROVAL_TASK"); when(fact.subjectId()).thenReturn("EDHR_RELEASE:3");
            when(fact.actionCode()).thenReturn("APPROVE"); when(fact.reason()).thenReturn(row.getReason());
            when(fact.idempotencyKey()).thenReturn("AC:" + row.getIdempotencyKey() + ":CENTER");
            when(fact.taskId()).thenReturn("2");
            when(fact.businessOccurredAt()).thenReturn(completedAt == null ? null : LocalDateTime.parse(completedAt));
            var stable = new LinkedHashMap<String, Object>();
            stable.put("itemCode", "CENTER"); stable.put("centerRequestHash", row.getRequestHash());
            stable.put("prepareId", row.getPrepareId()); stable.put("contentPolicyVersion", row.getContentPolicyVersion());
            stable.put("previewContentHash", row.getPreviewContentHash());
            stable.put("identity", ApprovalContentJson.parse(row.getIdentityJson()));
            // Use the signing protocol with an explicit original declaration, independently of receipt reconstruction.
            var command = new cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand("BPM", "APPROVE",
                    "BPM_APPROVAL_TASK", "EDHR_RELEASE:3", row.getSubjectVersion(), null, row.getReason(),
                    "AC:" + row.getIdempotencyKey() + ":CENTER", completedAt, completedAt == null ? null : "Asia/Shanghai");
            var request = new cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest(command, null,
                    null, JsonUtils.parseTree(JsonUtils.toJsonString(stable)), null, null);
            var signer = new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(1L, "SYSTEM_USER",
                    4L, 4L, UUID.randomUUID().toString(), 1L, row.getIdempotencyKey());
            when(fact.commandHash()).thenReturn(ElectronicSignatureV2Protocol.requestHash(request, signer));
        }

        void verify() { ApprovalCenterReceiptService.requireCenterSignatureBinding(row, fact, content); }
    }
}
