package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.*;

/** Read-only progress evidence. Never changes a failed inspection or its PQC review status. */
@Component
public class MesPqcConcessionProgressResolver {
    private final MesProEdhrNonconformanceReviewMapper reviews;

    public MesPqcConcessionProgressResolver(MesProEdhrNonconformanceReviewMapper reviews) {
        this.reviews = reviews;
    }

    public Set<Long> completedTaskIds(MesProcessPoolActiveOrderDO order, List<MesPqcInspectionTaskDO> tasks) {
        var candidates = tasks.stream().filter(task ->
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                        && task.getSubmittedEventId() != null && task.getId() != null
                        && order.getTenantId() != null && Objects.equals(order.getTenantId(), task.getTenantId())
                        && Objects.equals(order.getId(), task.getActiveOrderId())
                        && Objects.equals(order.getWorkOrderId(), task.getWorkOrderId())
                        && Objects.equals(order.getRouteId(), task.getRouteId())
                        && Objects.equals(order.getRouteVersionId(), task.getRouteVersionId())).toList();
        if (candidates.isEmpty()) return Set.of();
        var latestReviews = reviews.selectLatestBySourceIds(SOURCE_TYPE_PQC_SUBMISSION,
                candidates.stream().map(MesPqcInspectionTaskDO::getSubmittedEventId).distinct().toList(),
                order.getTenantId());
        Set<Long> completed = new HashSet<>();
        for (var task : candidates) {
            for (var review : latestReviews) {
                if (Objects.equals(task.getSubmittedEventId(), review.getSourceId())
                        && isValidConcession(order, review)) completed.add(task.getId());
            }
        }
        return Set.copyOf(completed);
    }

    private boolean isValidConcession(MesProcessPoolActiveOrderDO order, MesProEdhrNonconformanceReviewDO review) {
        // Whole-order dispositions and prose references do not establish task-level coverage.
        if (!SOURCE_TYPE_PQC_SUBMISSION.equals(review.getSourceType())
                || !Objects.equals(order.getTenantId(), review.getTenantId())
                || !Objects.equals(order.getId(), review.getActiveOrderId())
                || !Objects.equals(order.getWorkOrderId(), review.getWorkOrderId())
                || !STATUS_CLOSED.equals(review.getReviewStatus())
                || !DISPOSITION_CONCESSION_RELEASE.equals(review.getDisposition())
                || review.getClosedAt() == null || review.getUnfrozenAt() == null || review.getVoidedAt() != null
                || review.getQaUserId() == null || review.getId() == null
                || StrUtil.hasBlank(review.getReviewMaterialUrl(), review.getReviewOpinion(),
                        review.getQaSignature(), review.getTraceSnapshotJson())) return false;
        // Malformed stored JSON is surfaced rather than silently treated as valid evidence.
        var trace = JsonUtils.parseTree(review.getTraceSnapshotJson());
        var signature = trace.path("qaSignatureSnapshotJson");
        return trace.path("reviewId").asLong() == review.getId()
                && SOURCE_TYPE_PQC_SUBMISSION.equals(trace.path("sourceType").asText())
                && trace.path("sourceId").asLong() == review.getSourceId()
                && DISPOSITION_CONCESSION_RELEASE.equals(trace.path("disposition").asText())
                && "QA_DISPOSITION".equals(signature.path("actionType").asText())
                && signature.path("reviewId").asLong() == review.getId()
                && signature.path("qaUserId").asLong() == review.getQaUserId()
                && DISPOSITION_CONCESSION_RELEASE.equals(signature.path("disposition").asText())
                && signature.path("signatureId").asLong() > 0
                && ("电子签名#" + signature.path("signatureId").asLong()).equals(review.getQaSignature())
                && !signature.path("aggregateHash").asText().isBlank();
    }
}
