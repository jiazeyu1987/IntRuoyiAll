package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesSignatureContentProtocol;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesTeamLeaderReviewSignatureContext;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesCorrectionSignatureEvidenceReader;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Objects;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_FIELD_CHANGE;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_PQC_PATROL_ROUND_CORRECTION;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW;

/** 只展示当前检验事件的已核验签名，不用人员档案昵称或复核记录创建时间代替。 */
@Component
@RequiredArgsConstructor
public class MesFrontlinePqcReviewSignatureReader {
    private final ElectronicSignatureVerifiedFactService signatures;
    private final MesProProcessPoolEventRevisionMapper revisions;
    private final MesCorrectionSignatureEvidenceReader correctionSignatures;

    public Evidence read(MesProProcessPoolEventDO event, MesProcessPoolSubmissionReviewDO review) {
        var fact = signatures.requireVerifiedFact(review.getReviewSignatureId());
        if (!Objects.equals(fact.actorId(), review.getReviewSignatureUserId()) || fact.signedAt() == null) {
            throw invalid();
        }
        // 已汇总的检验由组长更正时，系统生成的通过记录绑定的是本次更正签名。
        if (ACTION_FIELD_CHANGE.equals(fact.actionCode()) || ACTION_PQC_PATROL_ROUND_CORRECTION.equals(fact.actionCode())) {
            var revision = revisions.selectBySignatureId(fact.id());
            if (!"APPROVED".equals(review.getReviewStatus()) || revision == null
                    || !Objects.equals(revision.getEventId(), event.getId())
                    || !Objects.equals(revision.getRevisionSignatureId(), fact.id())
                    || !Objects.equals(revision.getRevisionSignatureUserId(), fact.actorId())) {
                throw invalid();
            }
            var correction = correctionSignatures.read(event, revision);
            return new Evidence(correction.signerName(), fact.signedAt(), fact.businessOccurredAt());
        }
        var content = MesSignatureContentProtocol.parseVerifiedContent(fact, TenantContextHolder.getRequiredTenantId());
        var identity = content.identity();
        var subject = content.subject();
        if (!ACTION_TEAM_LEADER_REVIEW.equals(fact.actionCode())
                || !MesTeamLeaderReviewSignatureContext.SOURCE_TYPE.equals(subject.reviewSourceType())
                || !String.valueOf(event.getId()).equals(subject.reviewSourceId())
                || !Objects.equals(review.getReviewStatus(), subject.approvalResult())
                || identity == null || !"SYSTEM_USER".equals(identity.domain())
                || identity.displayName() == null || identity.displayName().isBlank()) {
            throw invalid();
        }
        return new Evidence(identity.displayName(), fact.signedAt(), fact.businessOccurredAt());
    }

    private static IllegalStateException invalid() {
        return new IllegalStateException("PQC复核电子签名与正式复核记录不一致");
    }

    public record Evidence(String signerName, LocalDateTime signedAt, LocalDateTime businessOccurredAt) {}
}
