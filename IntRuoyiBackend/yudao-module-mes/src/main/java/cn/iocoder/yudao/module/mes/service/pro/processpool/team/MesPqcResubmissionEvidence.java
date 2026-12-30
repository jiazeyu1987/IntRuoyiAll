package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionPayloadId;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Projects signed owner resubmissions without replacing the original event or its review history. */
final class MesPqcResubmissionEvidence {
    private MesPqcResubmissionEvidence() { }

    static List<Resubmission> read(MesProProcessPoolEventDO event, Long activeOrderId,
            List<MesProProcessPoolEventRevisionDO> revisions, List<MesProcessPoolSubmissionReviewDO> reviews,
            Function<MesProProcessPoolEventRevisionDO, MesCorrectionSignatureEvidenceReader.Verified> verify) {
        var effective = revisions.stream().filter(r -> MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE.equals(r.getRevisionStatus()))
                .sorted(Comparator.comparing(MesProProcessPoolEventRevisionDO::getId)).toList();
        List<Resubmission> result = new ArrayList<>();
        for (var revision : effective) {
            require(revision.getAfterPayload() != null && !revision.getAfterPayload().isBlank());
            var after = JsonUtils.parseTree(revision.getAfterPayload());
            require(after != null && after.isObject());
            if (!after.has("pqcResubmissionRejectedReviewId")) continue;
            require(revision.getBeforePayload() != null && !revision.getBeforePayload().isBlank());
            var before = JsonUtils.parseTree(revision.getBeforePayload());
            require(before != null && before.isObject());
            var rejectedId = after.path("pqcResubmissionRejectedReviewId");
            // Later leader corrections can retain this marker. Only its signed change is a new resubmission.
            if (rejectedId.equals(before.path("pqcResubmissionRejectedReviewId"))) continue;
            require(event != null && Objects.equals(TenantContextHolder.getRequiredTenantId(), event.getTenantId())
                    && "PQC_INSPECTION".equals(event.getEventType()) && !Boolean.TRUE.equals(event.getSimulated())
                    && "MES_PQC_INSPECTION_TASK".equals(event.getFeedbackSourceType())
                    && "MES_PQC_INSPECTION_TASK".equals(event.getRecordbookSourceType())
                    && event.getFeedbackSourceId() != null && Objects.equals(event.getFeedbackSourceId(), event.getRecordbookSourceId())
                    && activeOrderId != null && Objects.equals(activeOrderId,
                        MesProductionPayloadId.positive(JsonUtils.parseTree(event.getRawPayload()).path("activeOrderId"))));
            require(rejectedId.isIntegralNumber() && rejectedId.canConvertToLong() && rejectedId.longValue() > 0
                    && Objects.equals(event.getId(), revision.getEventId())
                    && Objects.equals(event.getTenantId(), revision.getTenantId())
                    && Objects.equals(event.getActualEmployeeId(), revision.getRevisionSignatureUserId())
                    && after.path("supersededReviewId").isIntegralNumber() && after.path("supersededReviewId").canConvertToLong()
                    && rejectedId.longValue() == after.path("supersededReviewId").longValue());
            var matches = reviews.stream().filter(r -> Objects.equals(r.getId(), rejectedId.longValue())).toList();
            require(matches.size() == 1);
            var rejected = matches.get(0);
            require(Objects.equals(event.getId(), rejected.getEventId())
                    && Objects.equals(event.getTenantId(), rejected.getTenantId())
                    && "PQC".equals(rejected.getLeaderType()) && "REJECTED".equals(rejected.getReviewStatus())
                    && rejected.getReviewedAt() != null && revision.getServerRevisionTime() != null
                    && !revision.getServerRevisionTime().isBefore(rejected.getReviewedAt()));
            var verified = verify.apply(revision);
            require(verified.changes().stream().anyMatch(d -> "PQC.RESUBMISSION_REJECTED_REVIEW_ID".equals(d.getFieldCode())
                    && String.valueOf(rejectedId.longValue()).equals(d.getAfterValue())));
            var evidence = verified.evidence();
            require("FIELD_CHANGE".equals(evidence.actionCode())
                    && Objects.equals(revision.getRevisionSignatureId(), evidence.id())
                    && Objects.equals(revision.getRevisionSignatureUserId(), evidence.actorId())
                    && !Objects.equals(event.getSignatureId(), evidence.id())
                    && reviews.stream().noneMatch(r -> Objects.equals(r.getReviewSignatureId(), evidence.id())));
            var signature = new MesTeamLeaderActiveOrderDetail.SignatureDetail().setSignatureId(evidence.id())
                    .setSignerName(verified.signerName()).setSignedAt(evidence.signedAt())
                    .setBusinessOccurredAt(evidence.businessOccurredAt()).setRole("PQC_RESUBMIT");
            var fact = MesActiveOrderExecutionOperationFacts.fact("PROCESS_POOL_EVENT_REVISION", revision.getId(),
                    "PQC_RESUBMIT", "重新提交过程检验记录", evidence.actorId(), verified.signerName(),
                    revision.getServerRevisionTime(), "SUCCESS")
                    .setSignatureId(evidence.id()).setSignedAt(evidence.signedAt())
                    .setBusinessOccurredAt(evidence.businessOccurredAt()).setReviewOpinion(revision.getChangeReason());
            result.add(new Resubmission(signature, fact));
        }
        return List.copyOf(result);
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalStateException("PQC重提证据与原提交、退回轮次不一致");
    }

    record Resubmission(MesTeamLeaderActiveOrderDetail.SignatureDetail signature,
                        MesTeamLeaderActiveOrderDetail.OperationFact operation) { }
}
