package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDiffDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesPqcResubmissionEvidenceTest {
    private static final LocalDateTime REJECTED = LocalDateTime.of(2026, 12, 27, 2, 16, 44);
    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void resubmissionUsesOnlyItsOwnCompletionAndSigningTimes() {
        var submission = new MesTeamLeaderActiveOrderDetail.PqcSubmissionDetail();
        var original = new MesTeamLeaderActiveOrderDetail.SignatureDetail().setRole("PQC_SUBMIT")
                .setSignedAt(REJECTED.minusDays(2)).setBusinessOccurredAt(REJECTED.minusDays(3));
        for (var selected : new LocalDateTime[]{null, REJECTED.minusDays(1)}) {
            var rows = MesPqcResubmissionEvidence.read(event(), 10L, List.of(revision(41L, null, 31L)),
                    List.of(review(31L, "REJECTED")), revision -> {
                        var result = verified(revision);
                        when(result.evidence().businessOccurredAt()).thenReturn(selected);
                        return result;
                    });
            var resubmitted = rows.get(0).signature();
            submission.setSubmitterSignatures(List.of(original, resubmitted));
            assertEquals(REJECTED.plusSeconds(1), resubmitted.getSignedAt());
            assertEquals((selected == null ? REJECTED : selected).toLocalDate(), submission.getInspectionDate());
        }
    }

    @Test void rejectedResubmissionProjectsFreshSignatureAndOperationAndKeepsOriginalFacts() {
        var event = event();
        var rejected = review(31L, "REJECTED");
        var approved = review(32L, "APPROVED").setReviewedAt(REJECTED.plusMinutes(10));
        var revision = revision(41L, null, 31L);
        var seen = new ArrayList<Long>();
        var rows = MesPqcResubmissionEvidence.read(event, 10L, List.of(revision), List.of(rejected, approved), r -> {
            seen.add(r.getId());
            return verified(r);
        });
        assertEquals(List.of(41L), seen);
        assertEquals(1, rows.size());
        assertEquals(1041L, rows.get(0).signature().getSignatureId());
        assertEquals("PQC_RESUBMIT", rows.get(0).signature().getRole());
        assertEquals("签署时检验员", rows.get(0).signature().getSignerName());
        assertEquals(REJECTED.plusSeconds(1), rows.get(0).signature().getSignedAt());
        assertEquals("PROCESS_POOL_EVENT_REVISION", rows.get(0).operation().getSourceType());
        assertEquals(41L, rows.get(0).operation().getId());
        assertEquals(1041L, rows.get(0).operation().getSignatureId());
        assertEquals(900L, event.getSignatureId());
        assertEquals("REJECTED", rejected.getReviewStatus());
        assertEquals("APPROVED", approved.getReviewStatus());
    }

    @Test void secondReturnKeepsBothResubmissionsAndInheritedMarkerDoesNotInventAnother() {
        var first = revision(41L, null, 31L);
        var inherited = revision(42L, 31L, 31L);
        var second = revision(43L, 31L, 33L);
        var rows = MesPqcResubmissionEvidence.read(event(), 10L, List.of(second, first, inherited),
                List.of(review(31L, "REJECTED"), review(33L, "REJECTED")), this::verified);
        assertEquals(List.of(1041L, 1043L), rows.stream().map(r -> r.signature().getSignatureId()).toList());
        assertEquals(List.of(41L, 43L), rows.stream().map(r -> r.operation().getId()).toList());
    }

    @Test void effectiveRevisionCannotLoseItsSignedPayloadOrOverflowTheReviewId() {
        var revision = revision(41L, null, 31L);
        for (String invalid : new String[]{null, "", "null", "[]",
                "{\"pqcResubmissionRejectedReviewId\":18446744073709551647,\"supersededReviewId\":31}"}) {
            revision.setAfterPayload(invalid);
            assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event(), 10L,
                    List.of(revision), List.of(review(31L, "REJECTED")), this::verified));
        }
    }

    @Test void mismatchedOwnerTenantEventOrRejectedRoundFails() {
        for (String mismatch : List.of("owner", "tenant", "event", "round", "approval", "time")) {
            var revision = revision(41L, null, 31L);
            var rejected = review(31L, "REJECTED");
            switch (mismatch) {
                case "owner" -> revision.setRevisionSignatureUserId(99L);
                case "tenant" -> revision.setTenantId(2L);
                case "event" -> revision.setEventId(99L);
                case "round" -> rejected.setId(99L);
                case "approval" -> rejected.setReviewStatus("APPROVED");
                case "time" -> revision.setServerRevisionTime(REJECTED.minusSeconds(1));
            }
            assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event(), 10L,
                    List.of(revision), List.of(rejected), r -> { fail("invalid association must fail before signature verification"); return null; }), mismatch);
        }
    }

    @Test void signatureOrAuditFailureIsPropagatedAndCannotBecomeAnOriginalSignature() {
        var failure = new IllegalStateException("签名审计不一致");
        var thrown = assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event(), 10L,
                List.of(revision(41L, null, 31L)), List.of(review(31L, "REJECTED")), r -> { throw failure; }));
        assertSame(failure, thrown);
    }

    @Test void activeOrderIdentityAcceptsExactDecimalStringAndRejectsLooseConversion() {
        for (String value : List.of("10", "\"10\"")) {
            var event = event().setRawPayload("{\"activeOrderId\":" + value + "}");
            assertEquals(1, MesPqcResubmissionEvidence.read(event, 10L, List.of(revision(41L, null, 31L)),
                    List.of(review(31L, "REJECTED")), this::verified).size());
        }
        for (String value : List.of("10.0", "\"10x\"", "\"010\"", "null")) {
            var event = event().setRawPayload("{\"activeOrderId\":" + value + "}");
            assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event, 10L,
                    List.of(revision(41L, null, 31L)), List.of(review(31L, "REJECTED")), this::verified));
        }
    }

    @Test void initialOrReviewSignatureCannotBeRelabeledAsAResubmission() {
        var revision = revision(41L, null, 31L).setRevisionSignatureId(900L);
        assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event(), 10L,
                List.of(revision), List.of(review(31L, "REJECTED")), this::verified));
        revision.setRevisionSignatureId(1041L);
        var rejected = review(31L, "REJECTED").setReviewSignatureId(1041L);
        assertThrows(IllegalStateException.class, () -> MesPqcResubmissionEvidence.read(event(), 10L,
                List.of(revision), List.of(rejected), this::verified));
    }

    private MesCorrectionSignatureEvidenceReader.Verified verified(MesProProcessPoolEventRevisionDO revision) {
        var evidence = mock(ElectronicSignatureEvidenceDTO.class);
        when(evidence.id()).thenReturn(revision.getRevisionSignatureId());
        when(evidence.actorId()).thenReturn(100L);
        when(evidence.signedAt()).thenReturn(REJECTED.plusSeconds(1));
        when(evidence.actionCode()).thenReturn("FIELD_CHANGE");
        var id = JsonUtils.parseTree(revision.getAfterPayload()).path("pqcResubmissionRejectedReviewId").asText();
        return new MesCorrectionSignatureEvidenceReader.Verified(evidence, null, "签署时检验员", List.of(
                new MesProProcessPoolEventRevisionDiffDO().setFieldCode("PQC.RESUBMISSION_REJECTED_REVIEW_ID").setAfterValue(id)));
    }

    private MesProProcessPoolEventDO event() {
        var event = new MesProProcessPoolEventDO().setId(20L).setEventType("PQC_INSPECTION")
                .setFeedbackSourceType("MES_PQC_INSPECTION_TASK").setFeedbackSourceId(200L)
                .setRecordbookSourceType("MES_PQC_INSPECTION_TASK").setRecordbookSourceId(200L)
                .setActualEmployeeId(100L).setSignatureId(900L).setRawPayload("{\"activeOrderId\":10}");
        event.setTenantId(1L);
        return event;
    }
    private MesProcessPoolSubmissionReviewDO review(Long id, String status) {
        var row = new MesProcessPoolSubmissionReviewDO().setId(id).setEventId(20L).setLeaderType("PQC")
                .setReviewStatus(status).setReviewedAt(REJECTED);
        row.setTenantId(1L);
        return row;
    }
    private MesProProcessPoolEventRevisionDO revision(Long id, Long beforeRound, Long afterRound) {
        var revision = new MesProProcessPoolEventRevisionDO().setId(id).setEventId(20L)
                .setRevisionStatus("EFFECTIVE").setRevisionSignatureUserId(100L).setRevisionSignatureId(1000L + id)
                .setChangeReason("退回后重新填写并签名").setServerRevisionTime(REJECTED.plusSeconds(2))
                .setBeforePayload(beforeRound == null ? "{}" : "{\"pqcResubmissionRejectedReviewId\":" + beforeRound + "}")
                .setAfterPayload("{\"pqcResubmissionRejectedReviewId\":" + afterRound + ",\"supersededReviewId\":" + afterRound + "}");
        revision.setTenantId(1L);
        return revision;
    }
}
