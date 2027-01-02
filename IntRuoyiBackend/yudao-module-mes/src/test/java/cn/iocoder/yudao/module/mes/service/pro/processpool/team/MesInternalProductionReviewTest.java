package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.MesVerifiedConsumerFixture;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesBatchRecordSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesInternalProductionReviewTest {
    private final MesProProcessPoolEventMapper events = mock(MesProProcessPoolEventMapper.class);
    private final MesProcessPoolSubmissionReviewMapper reviews = mock(MesProcessPoolSubmissionReviewMapper.class);
    private final MesSubmissionSignatureIdentityReader signers = mock(MesSubmissionSignatureIdentityReader.class);
    private final ElectronicSignatureQueryService signatures = mock(ElectronicSignatureQueryService.class);
    private ElectronicSignatureVerifiedFactService verifiedSignatureFacts;
    private MesInternalProductionReview service;
    private final MesProProcessPoolEventDO first = row(1, false), last = row(2, true), next = row(3, false);

    @BeforeEach void prepare() {
        MesVerifiedConsumerFixture.wire(this, signatures, 1L);
        service = new MesInternalProductionReview(events, reviews, signers, verifiedSignatureFacts);
        when(events.selectById(2L)).thenReturn(last);
        when(events.selectInternalSubmissions(eq(10L), eq(20L), eq(30L), anyBoolean())).thenReturn(List.of(first, last, next));
        when(signers.readInternalSource(first, 10L)).thenReturn(new MesTeamLeaderActiveOrderDetail.SignatureDetail()
                .setSignatureId(101L).setSignerName("计件人").setSignedAt(first.getServerSubmitTime()));
    }

    @Test void displayedItemsBindExactSourceVersionAndDoNotIncludeLaterEntries() {
        var scope = service.displayed(2L, last.getRawPayload());
        assertEquals(List.of(MesInternalProductionReview.Source.of(first)), scope.sources());
        assertEquals(1, scope.items().size());
        var context = new MesSubmissionReviewExpectedContext().setInternalReviewHash(scope.hash(2L));
        assertEquals(scope.sources(), service.forApproval(last, context).sources());
        first.setRawPayload(first.getRawPayload().replace("支架", "更正后支架"));
        assertThrows(ServiceException.class, () -> service.forApproval(last, context));
    }

    @Test void approvalBindsEarlierLossOnceAndWithdrawalReopensIt() {
        var scope = service.displayed(2L, last.getRawPayload());
        var review = approval(scope);
        when(reviews.selectLatestByEventId(2L)).thenReturn(review);
        var approved = service.approved(List.of(first, last, next), false);
        assertSame(review, approved.get(1L));
        assertNull(approved.get(3L));
        first.setSignatureId(501L);
        assertThrows(ServiceException.class, () -> service.approved(List.of(first, last), false));
        review.setReviewStatus("REJECTED");
        assertTrue(service.approved(List.of(first, last), false).isEmpty());
    }

    @Test void oldApprovalWithoutNamedSourcesDoesNotCoverAnyInternalLoss() {
        var legacy = approval(service.displayed(2L, last.getRawPayload())).setReviewSignatureSnapshotJson("{}");
        when(reviews.selectLatestByEventId(2L)).thenReturn(legacy);
        var approved = service.approved(List.of(first, last), false);
        assertNull(approved.get(1L));
        assertSame(legacy, approved.get(2L));
    }

    @Test void missingStaleOrForeignApprovalScopeCannotBeSigned() {
        assertThrows(ServiceException.class, () -> service.forApproval(last, new MesSubmissionReviewExpectedContext()));
        var scope = service.displayed(2L, last.getRawPayload());
        first.setRouteProcessId(99L);
        assertThrows(ServiceException.class, () -> service.forApproval(last,
                new MesSubmissionReviewExpectedContext().setInternalReviewHash(scope.hash(2L))));
    }

    private MesProcessPoolSubmissionReviewDO approval(MesInternalProductionReview.Scope scope) {
        var review = new MesProcessPoolSubmissionReviewDO().setId(90L).setEventId(2L).setReviewStatus("APPROVED")
                .setLeaderUserId(103L).setLeaderType("PRODUCTION").setReviewSignatureId(70L).setReviewSignatureUserId(103L);
        review.setTenantId(1L);
        var hash = scope.hash(2L);
        review.setReviewSignatureSnapshotJson(JsonUtils.toJsonString(Map.of("expectedReview",
                Map.of("internalReviewHash", hash), "internalSources", scope.sources())));
        String action = "TEAM_LEADER_REVIEW";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action, null, null, null,
                null, null, null, null, "PROCESS_POOL_EVENT", 2L, "生产报工组长复核", null, null, null, null, null);
        String reason = "组长批准生产报工:PRODUCTION:2" + MesInternalProductionReview.signedSuffix(hash);
        var time = last.getServerSubmitTime().plusMinutes(2);
        var evidence = new ElectronicSignatureEvidenceDTO(70L, "MES", action, "MES_BATCH_RECORD", subject,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject), 103L, action, action, reason,
                time, "SERVER_CLOCK:" + time, "SESSION_PLUS_PASSWORD", "content", "evidence", "SHA-256",
                "system-local-v1", "p1", "VALID", null, null, null, null,
                MesBatchRecordSignatureSubjectAdapter.canonicalBusinessContent(subject, action, reason), null, null, null, "班长");
        when(signatures.getById(70L)).thenReturn(evidence);
        when(signatures.verifyEvidence(70L)).thenReturn(MesRejectedReviewActorNamesTest.verification(evidence));
        return review;
    }

    private static MesProProcessPoolEventDO row(long id, boolean last) {
        var event = MesProProcessPoolEventDO.builder().id(id).routeId(30L).workOrderId(20L)
                .routeProcessId(40L).processId(50L).signatureId(id + 100L).feedbackSourceId(id + 1000L)
                .serverSubmitTime(LocalDateTime.of(2026, 12, 31, 13, 0).plusMinutes(id))
                .eventType(last ? "PRODUCTION_SUBMIT" : "INTERNAL_SUBMIT")
                .rawPayload(JsonUtils.toJsonString(Map.of("activeOrderId", 10L, "internalProcess",
                        Map.of("name", "支架", "sequence", last ? 2 : 1, "count", 2),
                        "outputQuantity", 10, "lossQuantity", 0, "inputLosses", List.of(), "inputLossReasons", List.of()))).build();
        event.setTenantId(1L);
        return event;
    }
}
