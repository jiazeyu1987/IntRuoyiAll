package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import java.util.Set;

public interface MesPqcProcessInspectionAggregationService {

    void aggregateApprovedPqcSubmission(Long eventId, Long reviewId);

    void refreshCorrectedPqcSubmission(Long eventId, Long previousReviewId, Long correctionReviewId);

    void aggregateApprovedPqcSubmissionsForActiveOrder(Long activeOrderId, boolean confirmIncompleteProgress,
                                                       Set<Long> concessionTaskIds);
}
