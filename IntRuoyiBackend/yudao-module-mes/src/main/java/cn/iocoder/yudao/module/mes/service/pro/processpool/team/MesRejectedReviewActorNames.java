package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesSignatureContentProtocol;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService.VerifiedSignatureFact;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/** Build the read-only return history from the exact signed review rounds. */
final class MesRejectedReviewActorNames {
    private MesRejectedReviewActorNames() { }

    static void attach(List<MesTeamLeaderActiveOrderDetail.OperationFact> operations, Long tenantId,
                       Function<Long, MesProcessPoolSubmissionReviewDO> reviews,
                       Function<Long, VerifiedSignatureFact> signatures) {
        for (var operation : operations) {
            if (!"SUBMISSION_REVIEW".equals(operation.getSourceType())
                    || !"REJECTED".equals(operation.getResultStatus())) continue;
            var review = reviews.apply(operation.getId());
            require(review != null && Objects.equals(review.getId(), operation.getId())
                    && Objects.equals(review.getTenantId(), tenantId)
                    && Objects.equals(review.getLeaderUserId(), operation.getActorUserId())
                    && Objects.equals(review.getReviewedAt(), operation.getOccurredAt())
                    && "REJECTED".equals(review.getReviewStatus())
                    && Set.of("PRODUCTION", "PQC").contains(review.getLeaderType() == null ? "" : review.getLeaderType())
                    && !Boolean.TRUE.equals(review.getSimulated())
                    && review.getEventId() != null);
            String name = signedName(review, tenantId, signatures);
            if (name != null) operation.setActorName(name);
            if (review.getReviewRemark() != null) operation.setReviewOpinion(review.getReviewRemark());
            if (review.withdrawsProductionApproval()) {
                var prior = reviews.apply(review.getSupersededReviewId());
                require(prior != null && Objects.equals(prior.getId(), review.getSupersededReviewId())
                        && Objects.equals(prior.getEventId(), review.getEventId())
                        && "APPROVED".equals(prior.getReviewStatus()) && "PRODUCTION".equals(prior.getLeaderType())
                        && prior.getReviewedAt() != null && !prior.getReviewedAt().isAfter(review.getReviewedAt()));
                var previous = operations.stream().filter(f -> "SUBMISSION_REVIEW".equals(f.getSourceType())
                        && Objects.equals(f.getId(), prior.getId())).toList();
                require(previous.size() == 1 && "SUCCESS".equals(previous.get(0).getResultStatus())
                        && Objects.equals(previous.get(0).getActorUserId(), prior.getLeaderUserId())
                        && Objects.equals(previous.get(0).getOccurredAt(), prior.getReviewedAt()));
                String approver = signedName(prior, tenantId, signatures);
                if (approver != null) previous.get(0).setActorName(approver);
                // Only the read model changes. The signed review and its REJECTED workflow status remain intact.
                operation.setResultStatus("WITHDRAWN");
            }
        }
    }

    static String signedName(MesProcessPoolSubmissionReviewDO review, Long tenantId,
                             Function<Long, VerifiedSignatureFact> signatures) {
        require(Objects.equals(review.getTenantId(), tenantId) && !Boolean.TRUE.equals(review.getSimulated())
                && review.getReviewSignatureId() != null && review.getLeaderUserId() != null
                && Objects.equals(review.getReviewSignatureUserId(), review.getLeaderUserId()));
        var signature = signatures.apply(review.getReviewSignatureId());
        require(signature != null && Objects.equals(signature.id(), review.getReviewSignatureId())
                && Objects.equals(signature.tenantId(), tenantId)
                && Objects.equals(signature.actorId(), review.getLeaderUserId())
                && "TEAM_LEADER_REVIEW".equals(signature.actionCode()));
        final MesSignatureContentProtocol.VerifiedMesSignatureContent content;
        try {
            content = MesSignatureContentProtocol.parseVerifiedContent(signature, tenantId);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("复核操作人的签名身份无效", ex);
        }
        var subject = content.subject();
        boolean approved = "APPROVED".equals(review.getReviewStatus());
        // Legacy withdrawals used the rejection label. Their linked approved round distinguishes them.
        boolean productionSource = "PRODUCTION".equals(review.getLeaderType()) && subject.approvalResult().isEmpty()
                && ((approved ? "生产报工组长复核" : "生产报工组长驳回").equals(subject.reviewSourceName())
                    || review.withdrawsProductionApproval()
                        && MesReportAllocationCommandService.withdrawalSource(review.getSupersededReviewId())
                                .equals(subject.reviewSourceName()));
        require("PROCESS_POOL_EVENT".equals(subject.reviewSourceType())
                && Objects.equals(String.valueOf(review.getEventId()), subject.reviewSourceId())
                && (productionSource || review.getReviewStatus().equals(subject.approvalResult())));
        var identity = content.identity();
        if (identity == null || identity.displayName() == null || identity.displayName().isBlank()) return null;
        require("SYSTEM_USER".equals(identity.domain()) && Objects.equals(identity.signerId(), review.getLeaderUserId()));
        return identity.displayName();
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalStateException("驳回复核操作人与原始签名证据不一致");
    }
}
