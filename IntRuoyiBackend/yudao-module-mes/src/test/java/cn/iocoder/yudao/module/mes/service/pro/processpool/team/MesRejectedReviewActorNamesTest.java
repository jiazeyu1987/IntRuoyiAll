package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesRejectedReviewActorNamesTest {
    private static final LocalDateTime REVIEWED = LocalDateTime.of(2026, 12, 27, 2, 4);
    private final ElectronicSignatureQueryService signatures = mock(ElectronicSignatureQueryService.class);
    private ElectronicSignatureVerifiedFactService verifiedSignatureFacts;

    @BeforeEach void verifiedPort() {
        MesVerifiedConsumerFixture.wire(this, signatures, 1L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PRODUCTION", "PQC"})
    void rejectedReviewerUsesFrozenNameWhileIdentityTimeAndAuditFieldsStayUnchanged(String leaderType) {
        var rejected = operation("REJECTED", "操作人编号：103");
        var approved = operation("SUCCESS", "批准时的姓名").setId(22L);
        var review = review().setLeaderType(leaderType).setReviewRemark("请更正数量");
        var evidence = evidence(70L, 11L, 103L, "签名时的姓名", true, leaderType);
        stub(evidence);

        MesRejectedReviewActorNames.attach(List.of(rejected, approved), 1L, id -> review,
                verifiedSignatureFacts::requireVerifiedFact);

        assertEquals("签名时的姓名", rejected.getActorName());
        assertEquals(103L, rejected.getActorUserId());
        assertEquals(21L, rejected.getId());
        assertEquals("21", rejected.getSourceId());
        assertEquals("SUBMISSION_REVIEW", rejected.getSourceType());
        assertEquals(REVIEWED, rejected.getOccurredAt());
        assertEquals("REJECTED", rejected.getResultStatus());
        assertEquals("请更正数量", rejected.getReviewOpinion());
        assertNull(rejected.getSignatureId());
        assertEquals("批准时的姓名", approved.getActorName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"生产报工组长驳回", "撤回批准 #20（生产报工）"})
    void oldAndNewWithdrawalsKeepOriginalApprovalAndBothFrozenNames(String source) {
        var prior = review().setId(20L).setReviewStatus("APPROVED").setReviewSignatureId(69L)
                .setLeaderUserId(104L).setReviewSignatureUserId(104L).setReviewedAt(REVIEWED.minusMinutes(1));
        var withdrawal = review().setSupersededReviewId(20L).setReviewRemark("重新核对时长");
        var approved = operation("SUCCESS", "操作人编号：104").setId(20L).setActorUserId(104L)
                .setOccurredAt(prior.getReviewedAt());
        var returned = operation("REJECTED", "操作人编号：103");
        stub(evidence(69L, 11L, 104L, "原批准人", true, "PRODUCTION", "生产报工组长复核"));
        stub(evidence(70L, 11L, 103L, "撤回人", true, "PRODUCTION", source));
        MesRejectedReviewActorNames.attach(List.of(approved, returned), 1L, id -> id == 20L ? prior : withdrawal,
                verifiedSignatureFacts::requireVerifiedFact);
        assertEquals("原批准人", approved.getActorName());
        assertEquals("SUCCESS", approved.getResultStatus());
        assertEquals("撤回人", returned.getActorName());
        assertEquals("WITHDRAWN", returned.getResultStatus());
        assertEquals("重新核对时长", returned.getReviewOpinion());
        assertEquals("REJECTED", withdrawal.getReviewStatus());
        assertEquals("APPROVED", prior.getReviewStatus());
    }

    @Test void anotherRoundsWithdrawalCannotBePresentedAsThisOne() {
        var review = review().setSupersededReviewId(20L);
        stub(evidence(70L, 11L, 103L, "撤回人", true, "PRODUCTION", "撤回批准 #19（生产报工）"));
        assertThrows(IllegalStateException.class, () -> MesRejectedReviewActorNames.attach(
                List.of(operation("REJECTED", "操作人编号：103")), 1L, id -> review, verifiedSignatureFacts::requireVerifiedFact));
    }

    @Test void rejectingACorrectedSubmissionIsNotAWithdrawal() {
        var review = review().setSupersededReviewId(20L).setSourceRevisionId(32L).setReviewRemark("仍需核对");
        var rejected = operation("REJECTED", "操作人编号：103");
        stub(evidence(70L, 11L, 103L, "复核人", true));
        MesRejectedReviewActorNames.attach(List.of(rejected), 1L, id -> review, verifiedSignatureFacts::requireVerifiedFact);
        assertEquals("REJECTED", rejected.getResultStatus());
        assertEquals("仍需核对", rejected.getReviewOpinion());
    }

    @Test void anotherReviewerOrTenantCannotSupplyTheName() {
        var rejected = operation("REJECTED", "操作人编号：103");
        var review = review().setLeaderUserId(104L);
        assertThrows(IllegalStateException.class, () -> MesRejectedReviewActorNames.attach(
                List.of(rejected), 1L, id -> review, verifiedSignatureFacts::requireVerifiedFact));
        review.setLeaderUserId(103L).setTenantId(2L);
        assertThrows(IllegalStateException.class, () -> MesRejectedReviewActorNames.attach(
                List.of(rejected), 1L, id -> review, verifiedSignatureFacts::requireVerifiedFact));
        assertEquals("操作人编号：103", rejected.getActorName());
        verifyNoInteractions(signatures);
    }

    @Test void signatureOfAnotherEventCannotSupplyTheName() {
        stub(evidence(70L, 12L, 103L, "另一笔签名", true));
        assertThrows(IllegalStateException.class, () -> MesRejectedReviewActorNames.attach(
                List.of(operation("REJECTED", "操作人编号：103")), 1L, id -> review(),
                verifiedSignatureFacts::requireVerifiedFact));
    }

    @Test void missingLegacyFrozenNameKeepsThePersistedActorNumberWithoutLookingUpCurrentPersonnel() {
        stub(evidence(70L, 11L, 103L, "当前目录中的姓名", false));
        var rejected = operation("REJECTED", "操作人编号：103");
        MesRejectedReviewActorNames.attach(List.of(rejected), 1L, id -> review(),
                verifiedSignatureFacts::requireVerifiedFact);
        assertEquals("操作人编号：103", rejected.getActorName());
    }

    @Test void verificationFailureIsPropagated() {
        var failure = new IllegalStateException("签名事实未通过完整核验");
        var rejected = operation("REJECTED", "操作人编号：103");
        var thrown = assertThrows(IllegalStateException.class, () -> MesRejectedReviewActorNames.attach(
                List.of(rejected), 1L, id -> review(), id -> { throw failure; }));
        assertSame(failure, thrown);
        assertEquals("操作人编号：103", rejected.getActorName());
    }

    private static MesTeamLeaderActiveOrderDetail.OperationFact operation(String status, String name) {
        return new MesTeamLeaderActiveOrderDetail.OperationFact().setId(21L).setSourceType("SUBMISSION_REVIEW")
                .setSourceId("21").setActorUserId(103L).setActorName(name).setOccurredAt(REVIEWED).setResultStatus(status);
    }

    private static MesProcessPoolSubmissionReviewDO review() {
        var review = new MesProcessPoolSubmissionReviewDO().setId(21L).setEventId(11L).setLeaderUserId(103L)
                .setLeaderType("PRODUCTION").setReviewStatus("REJECTED").setReviewedAt(REVIEWED)
                .setReviewSignatureId(70L).setReviewSignatureUserId(103L);
        review.setTenantId(1L);
        return review;
    }

    private void stub(ElectronicSignatureEvidenceDTO evidence) {
        when(signatures.getById(evidence.id())).thenReturn(evidence);
        when(signatures.verifyEvidence(evidence.id())).thenReturn(verification(evidence));
    }

    static ElectronicSignatureEvidenceDTO evidence(long signatureId, long eventId, long signerId,
                                                    String name, boolean frozenIdentity) {
        return evidence(signatureId, eventId, signerId, name, frozenIdentity, "PRODUCTION");
    }

    private static ElectronicSignatureEvidenceDTO evidence(long signatureId, long eventId, long signerId,
                                                            String name, boolean frozenIdentity, String leaderType) {
        return evidence(signatureId, eventId, signerId, name, frozenIdentity, leaderType, "生产报工组长驳回");
    }

    private static ElectronicSignatureEvidenceDTO evidence(long signatureId, long eventId, long signerId,
                                                            String name, boolean frozenIdentity, String leaderType, String source) {
        String action = "TEAM_LEADER_REVIEW";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action, null, null, null,
                null, null, null, null, "PROCESS_POOL_EVENT", eventId, source,
                "PQC".equals(leaderType) ? "REJECTED" : null, null, null, null, null);
        var content = JSON.parseObject(MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject, action, "驳回复核"));
        if (frozenIdentity) content.put("signatureIdentity", Map.of("domain", "SYSTEM_USER", "tenantId", 1L,
                "signerId", signerId, "operatorId", signerId, "displayName", name));
        return new ElectronicSignatureEvidenceDTO(signatureId, "MES", action, "MES_BATCH_RECORD", subject,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject), signerId, action, action, "驳回复核",
                REVIEWED, "SERVER_CLOCK:" + REVIEWED, "SESSION_PLUS_PASSWORD", "content", "evidence", "SHA-256",
                "system-local-v1", "p1", "VALID", null, null, null, null, content.toJSONString(), null, null, null,
                "当前目录中的姓名");
    }

    static ElectronicSignatureVerificationDTO verification(ElectronicSignatureEvidenceDTO evidence) {
        return new ElectronicSignatureVerificationDTO(evidence.id(), "VALID", evidence.contentHash(), evidence.contentHash(),
                evidence.evidenceHash(), evidence.evidenceHash(), evidence.algorithm(), evidence.keyVersion(),
                "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT", "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND",
                "CONSISTENT", List.of(), REVIEWED, "V1");
    }
}
