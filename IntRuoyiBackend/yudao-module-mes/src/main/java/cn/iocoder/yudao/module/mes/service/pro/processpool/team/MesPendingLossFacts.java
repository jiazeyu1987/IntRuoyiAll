package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;

/** 待核实不是零损耗。仅允许缺少反馈的冻结工序，不能替代无效签名或不匹配的来源。 */
public final class MesPendingLossFacts {
    public static final String PENDING = "PENDING";
    public static final String NOT_FORMED = "LOSS_SOURCE_NOT_FORMED";

    private MesPendingLossFacts() {}

    static boolean missingFeedback(MesTeamLeaderActiveOrderReleaseBlocker b) {
        return b != null && NOT_FORMED.equals(b.getBlockerType()) && "ROUTE_PROCESS".equals(b.getObjectType())
                && b.getProcessId() != null && b.getProcessId() > 0 && b.getRouteProcessId() != null
                && b.getRouteProcessId() > 0 && b.getRouteProcessId().toString().equals(b.getObjectId());
    }

    static boolean isPending(MesTeamLeaderActiveOrderCompletionBackfillDraft draft) {
        return isPending(draft.getLossReportStatus(), draft.getHasActualLoss(), draft.getLossQuantity(),
                draft.getLossRecordId(), draft.getZeroLossConfirmationSnapshot(), draft.getLossConditionFactsJson(),
                draft.getFormalSourceSnapshotJson());
    }

    public static boolean isPending(MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        return isPending(receipt.getLossReportStatus(), receipt.getHasActualLoss(), receipt.getLossQuantity(),
                receipt.getLossRecordId(), receipt.getZeroLossConfirmationSnapshot(), receipt.getLossConditionFactsJson(),
                receipt.getFormalSourceSnapshotJson());
    }

    static List<MesTeamLeaderActiveOrderReleaseBlocker> missingSources(JsonNode seed) {
        return JsonUtils.parseArray(seed.path("pendingLossSources").toString(), MesTeamLeaderActiveOrderReleaseBlocker.class);
    }

    /** 所有冻结工序必须恰好归入“有正式证据”或“待核实”之一；同工序可有多笔真实报工。 */
    public static boolean isPending(String status, Boolean actual, BigDecimal quantity, Long recordId,
                                    String zeroConfirmation, String factsJson, String sourceJson) {
        if (!PENDING.equals(status) || actual != null || quantity != null || recordId != null || zeroConfirmation != null
                || factsJson == null || factsJson.isBlank() || sourceJson == null || sourceJson.isBlank()) return false;
        var seed = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(sourceJson);
        if (!seed.path("snapshots").isArray() || !seed.path("pendingLossSources").isArray()
                || seed.path("pendingLossSources").isEmpty() || !seed.path("orderExceptions").isArray()) return false;
        var remaining = new HashSet<String>();
        for (var snapshot : seed.get("snapshots")) {
            String route = snapshot.path("routeProcessId").asText();
            String process = snapshot.path("processId").asText();
            if (!route.matches("[1-9][0-9]*") || !process.matches("[1-9][0-9]*")
                    || !remaining.add(route + ":" + process)) return false;
        }
        var missing = missingSources(seed);
        // Match process identities against the structured snapshot, not localized warning text.
        long notices = MesOrderException.fromSnapshot(sourceJson).stream()
                .filter(issue -> NOT_FORMED.equals(issue.code())).count();
        if (notices != missing.size()) return false;
        for (var b : missing) {
            if (!missingFeedback(b) || !remaining.remove(b.getRouteProcessId() + ":" + b.getProcessId())) return false;
        }
        var known = JsonUtils.parseArray(factsJson, MesTeamLeaderActiveOrderCompletionLossCondition.class);
        if (known == null) return false;
        var covered = new HashSet<String>();
        var events = new HashSet<Long>();
        for (var c : known) {
            if (c == null || c.getSourceHash() == null || c.getSourceHash().isBlank()
                    || !events.add(c.getEventId()) || !MesFormalProductionLossSummary.validCurrentCondition(c)) return false;
            covered.add(c.getRouteProcessId() + ":" + c.getProcessId());
        }
        return remaining.equals(covered);
    }
}
