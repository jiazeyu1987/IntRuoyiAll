package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.Set;

/** Locked, authoritative progress snapshot used by the completion gate. */
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderCompletionProgress {

    private java.util.List<MesOrderException> orderExceptions = java.util.List.of();
    private java.util.List<MesFinishedOutputCalculator.Candidate> outputCandidates = java.util.List.of();
    private java.util.List<MesOrderException> productionBlockers = java.util.List.of();
    private java.util.List<MesOrderException> lossBlockers = java.util.List.of();
    private String simulationLossReviewKey;
    private BigDecimal productionProgressPercent;
    private BigDecimal inspectionProgressPercent;
    /** Only task-level QA decisions verified while reading this locked progress snapshot. */
    private Set<Long> concessionTaskIds = Set.of();

    public boolean isProductionIncomplete() {
        return productionProgressPercent.compareTo(BigDecimal.valueOf(100)) < 0;
    }

    public boolean isDoubleComplete() {
        return productionProgressPercent != null
                && inspectionProgressPercent != null
                && productionProgressPercent.compareTo(BigDecimal.valueOf(100)) == 0
                && inspectionProgressPercent.compareTo(BigDecimal.valueOf(100)) == 0;
    }
}
