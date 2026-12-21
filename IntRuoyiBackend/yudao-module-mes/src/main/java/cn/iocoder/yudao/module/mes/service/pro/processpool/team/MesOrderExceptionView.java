package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import java.time.LocalDateTime;
import java.util.List;

/** Before completion this is a preview; after completion it is the immutable receipt view. */
public record MesOrderExceptionView(List<MesOrderException> orderExceptions, LocalDateTime completedAt, Long completedBy,
                                    List<MesFinishedOutputCalculator.Candidate> outputCandidates, boolean rework,
                                    List<MesOrderException> productionBlockers, List<MesOrderException> lossBlockers,
                                    String simulationLossReviewKey) {
}
