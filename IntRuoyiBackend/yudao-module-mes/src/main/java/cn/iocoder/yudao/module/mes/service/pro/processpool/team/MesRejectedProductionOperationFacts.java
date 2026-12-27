package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDetailReadMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderActiveOrderDetailReadDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionPayloadId;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderExecutionOperationFacts.fact;

/** Read-only history. Neither a quantity source nor a binding for the signature viewer. */
final class MesRejectedProductionOperationFacts {
    private MesRejectedProductionOperationFacts() { }

    static List<MesTeamLeaderActiveOrderDetail.OperationFact> read(MesProcessPoolActiveOrderDO order,
            List<MesTeamLeaderActiveOrderDetailReadDO> rows, MesProcessPoolActiveOrderDetailReadMapper details,
            MesProcessPoolSubmissionReviewMapper reviews, MesProProcessPoolEventRevisionMapper revisions,
            MesCorrectionSignatureEvidenceReader corrections, Function<MesProcessPoolSubmissionReviewDO, String> reviewName) {
        var facts = new ArrayList<MesTeamLeaderActiveOrderDetail.OperationFact>();
        var events = details.selectRejectedProductionTrace(order.getTenantId(), order.getId(),
                order.getWorkOrderId(), order.getRouteId());
        for (var event : events) {
            if (Boolean.TRUE.equals(event.getSimulated()) || "SIMULATED_PRODUCTION_SUBMIT".equals(event.getTemplateType())) continue;
            require(order.getTenantId() != null && order.getTenantId().equals(event.getTenantId())
                    && "PRODUCTION_SUBMIT".equals(event.getEventType())
                    && Objects.equals(order.getWorkOrderId(), event.getWorkOrderId())
                    && Objects.equals(order.getRouteId(), event.getRouteId()));
            var process = rows.stream().filter(row -> order.getId().equals(row.getActiveOrderId())
                    && order.getWorkOrderId().equals(row.getWorkOrderId())
                    && row.getRouteProcessId().equals(event.getRouteProcessId())
                    && row.getProcessId().equals(event.getProcessId())).findFirst()
                    .orElseThrow(() -> new IllegalStateException("驳回报工与本周期工序不一致"));
            String name = process.getProcessName();
            var history = reviews.selectListByEventId(event.getId()).stream()
                    .filter(r -> order.getTenantId().equals(r.getTenantId()) && event.getId().equals(r.getEventId())
                            && "PRODUCTION".equals(r.getLeaderType()) && !Boolean.TRUE.equals(r.getSimulated())).toList();
            require(history.stream().anyMatch(r -> "REJECTED".equals(r.getReviewStatus())));
            var changes = revisions.selectListByEventId(event.getId()).stream()
                    .filter(r -> MesProProcessPoolEventRevisionDO.STATUS_EFFECTIVE.equals(r.getRevisionStatus()))
                    .sorted(Comparator.comparing(MesProProcessPoolEventRevisionDO::getServerRevisionTime)
                            .thenComparing(MesProProcessPoolEventRevisionDO::getId)).toList();
            // Correction updates raw_payload in place. Only the earliest before-image is the first submission.
            var current = payload(event.getRawPayload(), process);
            var original = changes.isEmpty() ? current : payload(changes.get(0).getBeforePayload(), process);
            facts.add(fact("PROCESS_POOL_EVENT", event.getId(), "PRODUCTION_SUBMIT",
                    "提交生产记录：" + name + quantities(original), event.getActualEmployeeId(),
                    originalName(event), event.getServerSubmitTime(), "SUCCESS"));
            for (var review : history) {
                boolean rejected = "REJECTED".equals(review.getReviewStatus());
                require(rejected || "APPROVED".equals(review.getReviewStatus()));
                String action = review.withdrawsProductionApproval() ? "撤回生产报工批准："
                        : rejected ? "驳回生产记录：" : "复核生产记录：";
                facts.add(fact("SUBMISSION_REVIEW", review.getId(), "PRODUCTION_REVIEW",
                        action + name, review.getLeaderUserId(), null,
                        review.getReviewedAt(), review.getReviewStatus())
                        .setReviewOpinion(rejected ? review.getReviewRemark() : null));
            }
            for (var change : changes) {
                require(order.getTenantId().equals(change.getTenantId()) && event.getId().equals(change.getEventId())
                        && order.getWorkOrderId().equals(change.getWorkOrderId()) && order.getRouteId().equals(change.getRouteId())
                        && process.getRouteProcessId().equals(change.getRouteProcessId())
                        && process.getProcessId().equals(change.getProcessId()));
                if (change != changes.get(0)) payload(change.getBeforePayload(), process);
                var after = payload(change.getAfterPayload(), process);
                var signed = corrections.read(event, change);
                String actor = signed.signerName();
                String action = "补正生产记录：" + name + quantities(after);
                if (!Objects.equals(change.getModifiedByUserId(), change.getRevisionSignatureUserId())) {
                    // The employee signed on the leader's terminal. Resolve the operator from that exact
                    // returned round, never from today's directory or the employee's signature.
                    require(cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionReturnCorrectionIdentity
                            .matches(event, change));
                    Long returnedId = after.get("supersededReviewId").longValue();
                    var returned = history.stream().filter(r -> returnedId.equals(r.getId())
                            && "REJECTED".equals(r.getReviewStatus())
                            && change.getModifiedByUserId().equals(r.getLeaderUserId())
                            && !r.getReviewedAt().isAfter(change.getServerRevisionTime())).toList();
                    require(returned.size() == 1);
                    actor = reviewName.apply(returned.get(0));
                    action += "（签署人：" + signed.signerName() + "）";
                }
                facts.add(fact("PROCESS_POOL_EVENT_REVISION", change.getId(), "PRODUCTION_CORRECTION",
                        action, change.getModifiedByUserId(), actor,
                        change.getServerRevisionTime(), "SUCCESS").setReviewOpinion(change.getChangeReason()));
            }
        }
        return facts;
    }

    private static JsonNode payload(String json, MesTeamLeaderActiveOrderDetailReadDO row) {
        var value = JsonUtils.parseTree(json);
        require(value != null && row.getActiveOrderId().equals(MesProductionPayloadId.positive(value.get("activeOrderId"))));
        var process = value.path("activeOrderProcess");
        require(row.getActiveOrderId().equals(MesProductionPayloadId.positive(process.get("activeOrderId")))
                && row.getSnapshotId().equals(MesProductionPayloadId.positive(process.get("activeOrderProcessSnapshotId")))
                && row.getRouteProcessId().equals(MesProductionPayloadId.positive(process.get("routeProcessId")))
                && row.getProcessId().equals(MesProductionPayloadId.positive(process.get("processId"))));
        return value;
    }

    private static String quantities(JsonNode value) {
        require(value.hasNonNull("outputQuantity") && value.hasNonNull("lossQuantity"));
        var output = new BigDecimal(value.get("outputQuantity").asText());
        var loss = new BigDecimal(value.get("lossQuantity").asText());
        return "（产出 " + output.stripTrailingZeros().toPlainString() + "，损耗 " + loss.stripTrailingZeros().toPlainString() + "）";
    }

    private static String originalName(MesProProcessPoolEventDO event) {
        if (event.getSignatureSnapshot() == null) return null;
        var snapshot = JsonUtils.parseTree(event.getSignatureSnapshot());
        if (!snapshot.hasNonNull("canonicalContentJson")) return null;
        var identity = JsonUtils.parseTree(snapshot.get("canonicalContentJson").asText()).path("signatureIdentity");
        if (!identity.hasNonNull("displayName")) return null;
        require(event.getSignatureId() != null && event.getSignatureId().equals(MesProductionPayloadId.positive(snapshot.get("signatureId")))
                && event.getActualEmployeeId().equals(MesProductionPayloadId.positive(snapshot.get("actorId")))
                && event.getTenantId().equals(MesProductionPayloadId.positive(identity.get("tenantId")))
                && event.getActualEmployeeId().equals(MesProductionPayloadId.positive(identity.get("signerId"))));
        return identity.get("displayName").asText();
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalStateException("驳回报工履历与原始提交证据不一致");
    }
}
