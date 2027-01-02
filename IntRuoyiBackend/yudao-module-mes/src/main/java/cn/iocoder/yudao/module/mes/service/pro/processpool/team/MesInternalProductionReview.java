package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionFieldAuditHasher;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionPayloadId;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED;

/** 末道报工的签名只覆盖当次展示且核验过的内部计件。每笔原始损耗只归入一个有效复核轮次。 */
@Service
@RequiredArgsConstructor
public class MesInternalProductionReview {
    private final MesProProcessPoolEventMapper events;
    private final MesProcessPoolSubmissionReviewMapper reviews;
    private final MesSubmissionSignatureIdentityReader signers;
    private final ElectronicSignatureVerifiedFactService signatures;

    public record Source(Long eventId, Long signatureId, String payloadHash) {
        static Source of(MesProProcessPoolEventDO event) {
            return new Source(event.getId(), event.getSignatureId(),
                    MesProBatchRecordExecutionFieldAuditHasher.sha256(event.getRawPayload()));
        }
    }

    public record Scope(List<Source> sources, List<MesTeamLeaderActiveOrderDetail.InternalSubmission> items) {
        public String hash(Long eventId) {
            return sources.isEmpty() ? null : digest(eventId, sources);
        }
    }

    private static String digest(Long eventId, List<Source> sources) {
        return MesProBatchRecordExecutionFieldAuditHasher.sha256(JsonUtils.toJsonString(List.of(eventId, sources)));
    }

    public static boolean isLastStep(String raw) {
        return raw != null && raw.contains("\"internalProcess\"") && JsonUtils.parseTree(raw).hasNonNull("internalProcess");
    }

    public Scope displayed(Long eventId, String raw) {
        var event = events.selectById(eventId);
        if (event == null || !Objects.equals(raw, event.getRawPayload())) throw changed();
        return scope(event, false);
    }

    Scope forApproval(MesProProcessPoolEventDO event, MesSubmissionReviewExpectedContext expected) {
        var scope = scope(event, true);
        if (!Objects.equals(scope.hash(event.getId()), expected.getInternalReviewHash())) throw changed();
        return scope;
    }

    private Scope scope(MesProProcessPoolEventDO last, boolean lock) {
        Long orderId = MesProductionPayloadId.positive(JsonUtils.parseTree(last.getRawPayload()).path("activeOrderId"));
        if (orderId == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(last.getEventType())) throw changed();
        var rows = events.selectInternalSubmissions(orderId, last.getWorkOrderId(), last.getRouteId(), lock).stream()
                .filter(row -> sameProcess(row, last)).toList();
        var approvals = approved(rows, lock);
        var items = new ArrayList<MesTeamLeaderActiveOrderDetail.InternalSubmission>();
        var sources = new ArrayList<Source>();
        // 已审批只认签名快照。分次提交按原始报工顺序整笔归属，绝不拆分或重算同一损耗。
        for (var row : rows) {
            if (Objects.equals(row.getId(), last.getId())) return new Scope(List.copyOf(sources), List.copyOf(items));
            if (MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT.equals(row.getEventType())) {
                if (approvals.containsKey(row.getId())) continue;
                var identity = signers.readInternalSource(row, orderId);
                items.add(MesTeamLeaderActiveOrderDetail.InternalSubmission.from(row, identity));
                sources.add(Source.of(row));
            } else if (!approvals.containsKey(row.getId())) {
                var review = latest(row.getId(), lock);
                if (review == null) {
                    // 前一笔末道仍待审，其明细随该笔审批。驳回后重新进入可复核范围。
                    items.clear();
                    sources.clear();
                }
            }
        }
        throw changed();
    }

    private MesProcessPoolSubmissionReviewDO latest(Long eventId, boolean lock) {
        return lock ? reviews.selectLatestByEventIdForUpdate(eventId) : reviews.selectLatestByEventId(eventId);
    }

    Map<Long, MesProcessPoolSubmissionReviewDO> approved(List<MesProProcessPoolEventDO> rows, boolean lock) {
        Map<Long, MesProcessPoolSubmissionReviewDO> result = new LinkedHashMap<>();
        Map<Long, MesProProcessPoolEventDO> earlier = new LinkedHashMap<>();
        for (var row : rows) {
            if (MesProProcessPoolEventDO.EVENT_TYPE_INTERNAL_SUBMIT.equals(row.getEventType())) {
                if (earlier.put(row.getId(), row) != null) throw changed();
                continue;
            }
            var review = latest(row.getId(), lock);
            if (review == null || !"APPROVED".equals(review.getReviewStatus())) continue;
            if (!Objects.equals(review.getEventId(), row.getId()) || !Objects.equals(review.getTenantId(), row.getTenantId())
                    || !"PRODUCTION".equals(review.getLeaderType())) throw changed();
            result.put(row.getId(), review);
            if (review.getReviewSignatureSnapshotJson() == null) continue;
            var snapshot = JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
            var expectedHash = snapshot.path("expectedReview").path("internalReviewHash");
            if (!snapshot.has("internalSources") && expectedHash.isMissingNode()) continue;
            if (!snapshot.path("internalSources").isArray() || snapshot.path("internalSources").isEmpty()) throw changed();
            var sources = JsonUtils.parseArray(snapshot.path("internalSources").toString(), Source.class);
            String hash = digest(row.getId(), sources);
            if (!hash.equals(expectedHash.asText())) throw changed();
            var fact = signatures.requireVerifiedFact(review.getReviewSignatureId());
            MesRejectedReviewActorNames.signedName(review, row.getTenantId(), ignored -> fact);
            if (fact.reason() == null || !fact.reason().endsWith(signedSuffix(hash))) throw changed();
            for (var source : sources) {
                var original = earlier.get(source.eventId());
                if (original == null || !sameProcess(original, row) || !Source.of(original).equals(source)
                        || result.putIfAbsent(source.eventId(), review) != null) throw changed();
            }
        }
        return result;
    }

    static String signedSuffix(String hash) {
        return hash == null ? "" : " 内部报工明细摘要 " + hash;
    }

    private static boolean sameProcess(MesProProcessPoolEventDO left, MesProProcessPoolEventDO right) {
        return Objects.equals(left.getTenantId(), right.getTenantId())
                && Objects.equals(left.getWorkOrderId(), right.getWorkOrderId())
                && Objects.equals(left.getRouteId(), right.getRouteId())
                && Objects.equals(left.getRouteProcessId(), right.getRouteProcessId())
                && Objects.equals(left.getProcessId(), right.getProcessId());
    }

    private static RuntimeException changed() {
        return exception(PRO_PROCESS_POOL_SUBMISSION_REVIEW_CONTEXT_CHANGED, "内部工序明细，请刷新后核对");
    }
}
