package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import lombok.Data;
import lombok.experimental.Accessors;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** The same approved facts used by completion and release, never a UI sum of submission history. */
@Data
@Accessors(chain = true)
public class MesFormalProductionLossSummary {
    private String determinationMode;
    private String status;
    private BigDecimal lossQuantity;
    private List<Source> sources = List.of();
    private List<MesTeamLeaderActiveOrderReleaseBlocker> blockers = List.of();

    @Data
    @Accessors(chain = true)
    public static class Source {
        private Long routeProcessId;
        private Long processId;
        private String eventId;
        private String feedbackId;
        private String reviewId;
        private BigDecimal lossQuantity;
        private List<MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail> lossDetails;
    }

    public static MesFormalProductionLossSummary fromRead(MesTeamLeaderActiveOrderReleaseLossSourceReadResult result) {
        Objects.requireNonNull(result, "FORMAL_LOSS_READ_RESULT_REQUIRED");
        Objects.requireNonNull(result.getProcessSources(), "FORMAL_LOSS_SOURCES_REQUIRED");
        Objects.requireNonNull(result.getBlockers(), "FORMAL_LOSS_BLOCKERS_REQUIRED");
        boolean invalid = result.getBlockers().stream().anyMatch(b -> !"LOSS_SOURCE_NOT_FORMED".equals(b.getBlockerType()));
        return new MesFormalProductionLossSummary()
                .setDeterminationMode(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE)
                .setStatus(invalid ? "INVALID" : result.getBlockers().isEmpty() ? "VERIFIED" : "PENDING")
                .setLossQuantity(!result.getBlockers().isEmpty() ? null : result.getProcessSources().stream()
                        .map(s -> Objects.requireNonNull(s.getFormalLossQuantity(), "FORMAL_LOSS_QUANTITY_REQUIRED"))
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .setSources(invalid ? List.of() : result.getProcessSources().stream().map(s -> new Source()
                        .setRouteProcessId(s.getSnapshot().getRouteProcessId()).setProcessId(s.getSnapshot().getProcessId())
                        .setEventId(String.valueOf(s.getEvent().getId())).setFeedbackId(String.valueOf(s.getFeedback().getId()))
                        .setReviewId(String.valueOf(s.getReview().getId())).setLossQuantity(s.getFormalLossQuantity())
                        .setLossDetails(s.getLossDetails())).toList())
                .setBlockers(result.getBlockers());
    }

    public static MesFormalProductionLossSummary fromReceipt(MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        var conditions = JsonUtils.parseArray(receipt.getLossConditionFactsJson(), MesTeamLeaderActiveOrderCompletionLossCondition.class);
        if (MesPendingLossFacts.PENDING.equals(receipt.getLossReportStatus())) {
            if (!MesPendingLossFacts.isPending(receipt)) throw new IllegalStateException("PENDING_LOSS_RECEIPT_INVALID");
            var frozen = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(receipt.getFormalSourceSnapshotJson());
            return new MesFormalProductionLossSummary().setStatus(MesPendingLossFacts.PENDING)
                    .setDeterminationMode(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE)
                    .setBlockers(MesPendingLossFacts.missingSources(frozen)).setSources(sources(conditions));
        }
        if (receipt.getLossQuantity() == null || receipt.getLossQuantity().signum() < 0
                || receipt.getHasActualLoss() == null || conditions == null || conditions.isEmpty())
            throw new IllegalStateException("FORMAL_LOSS_RECEIPT_FACTS_REQUIRED");
        boolean simulation = conditions.stream().anyMatch(c -> MesCompletionLossCheck.LEGACY_SIMULATION.equals(c.getDeterminationMode()));
        boolean current = conditions.stream().allMatch(c -> MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE
                .equals(c.getDeterminationMode()) || (MesCompletionLossCheck.LEGACY_SIMULATION.equals(c.getDeterminationMode())
                && c.getLossQuantity() != null && c.getLossQuantity().signum() == 0));
        boolean historical = conditions.stream().allMatch(c -> c.getDeterminationMode() == null
                || c.getDeterminationMode().isBlank());
        if (!current && !historical)
            throw new IllegalStateException("FORMAL_LOSS_RECEIPT_POLICY_MISMATCH");
        var summary = new MesFormalProductionLossSummary()
                .setDeterminationMode(simulation ? MesCompletionLossCheck.LEGACY_SIMULATION
                        : current ? MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE : "HISTORICAL_SIGNED")
                .setStatus(current ? "FROZEN" : "HISTORICAL_FROZEN").setLossQuantity(receipt.getLossQuantity());
        // Historical signed receipts are shown as signed. They are never silently recomputed under a new rule.
        if (!current) return summary;
        BigDecimal total = BigDecimal.ZERO;
        for (var condition : conditions) {
            if (!validCurrentCondition(condition)) throw new IllegalStateException("FORMAL_LOSS_RECEIPT_SOURCE_REQUIRED");
            total = total.add(condition.getLossQuantity());
        }
        if (total.compareTo(receipt.getLossQuantity()) != 0 || !Objects.equals(total.signum() > 0, receipt.getHasActualLoss()))
            throw new IllegalStateException("FORMAL_LOSS_RECEIPT_TOTAL_MISMATCH");
        return summary.setSources(sources(conditions));
    }

    static boolean validCurrentCondition(MesTeamLeaderActiveOrderCompletionLossCondition condition) {
        if (!MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE.equals(condition.getDeterminationMode())
                && !(MesCompletionLossCheck.LEGACY_SIMULATION.equals(condition.getDeterminationMode())
                && condition.getLossQuantity() != null && condition.getLossQuantity().signum() == 0)) return false;
        if (condition.getEventId() == null || condition.getFeedbackId() == null || condition.getReviewId() == null
                || condition.getEventId() <= 0 || condition.getFeedbackId() <= 0 || condition.getReviewId() <= 0
                || condition.getLossQuantity() == null || condition.getLossQuantity().signum() < 0
                || condition.getLossDetails() == null
                || !Objects.equals(condition.getLossQuantity().signum() > 0, condition.getHasActualLoss())
                || !Objects.equals(condition.getLossQuantity().signum() > 0
                ? MesTeamLeaderActiveOrderCompletionLossCondition.REQUIRED : MesTeamLeaderActiveOrderCompletionLossCondition.NO_LOSS,
                condition.getStatus()))
            return false;
        BigDecimal detailTotal = BigDecimal.ZERO;
        for (var item : condition.getLossDetails()) {
            if (item == null || item.getReasonId() == null || item.getReasonCode() == null || item.getReasonCode().isBlank()
                    || item.getReasonName() == null || item.getReasonName().isBlank()
                    || item.getQuantity() == null || item.getQuantity().signum() <= 0)
                return false;
            detailTotal = detailTotal.add(item.getQuantity());
        }
        if (detailTotal.compareTo(condition.getLossQuantity()) != 0)
            return false;
        return true;
    }

    private static List<Source> sources(List<MesTeamLeaderActiveOrderCompletionLossCondition> conditions) {
        return conditions.stream().map(c -> new Source()
                .setRouteProcessId(c.getRouteProcessId()).setProcessId(c.getProcessId())
                .setEventId(String.valueOf(c.getEventId())).setFeedbackId(String.valueOf(c.getFeedbackId()))
                .setReviewId(String.valueOf(c.getReviewId())).setLossQuantity(c.getLossQuantity())
                .setLossDetails(c.getLossDetails())).toList();
    }
}
