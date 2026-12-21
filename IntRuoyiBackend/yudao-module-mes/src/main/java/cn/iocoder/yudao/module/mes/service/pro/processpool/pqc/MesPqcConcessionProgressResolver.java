package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrQaDispositionAggregateHash;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.*;

/** Read-only progress evidence. Never changes a failed inspection or its PQC review status. */
@Component
public class MesPqcConcessionProgressResolver {
    private final MesProEdhrNonconformanceReviewMapper reviews;

    public MesPqcConcessionProgressResolver(MesProEdhrNonconformanceReviewMapper reviews) {
        this.reviews = reviews;
    }

    public Set<Long> completedTaskIds(MesProcessPoolActiveOrderDO order, List<MesPqcInspectionTaskDO> tasks) {
        return evidenceByTaskId(order, tasks).keySet();
    }

    public Map<Long, ConcessionEvidence> evidenceByTaskId(MesProcessPoolActiveOrderDO order,
                                                          List<MesPqcInspectionTaskDO> tasks) {
        return evidenceByTaskId(order, tasks, loadReviewLookup(List.of(order), Map.of(order.getId(), tasks)));
    }

    public ReviewLookup loadReviewLookup(Collection<MesProcessPoolActiveOrderDO> orders,
                                         Map<Long, List<MesPqcInspectionTaskDO>> tasksByActiveOrderId) {
        Map<Long, Set<Long>> sourceIdsByTenant = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderDO order : orders) {
            if (order.getTenantId() == null) continue;
            for (MesPqcInspectionTaskDO task : candidateTasks(order,
                    tasksByActiveOrderId.getOrDefault(order.getId(), List.of()))) {
                sourceIdsByTenant.computeIfAbsent(order.getTenantId(), ignored -> new HashSet<>())
                        .add(task.getSubmittedEventId());
            }
        }
        Map<Long, Map<Long, MesProEdhrNonconformanceReviewDO>> reviewsByTenantAndSourceId = new LinkedHashMap<>();
        for (var entry : sourceIdsByTenant.entrySet()) {
            Map<Long, MesProEdhrNonconformanceReviewDO> reviewsBySourceId = reviews.selectLatestBySourceIds(
                            SOURCE_TYPE_PQC_SUBMISSION, entry.getValue(), entry.getKey()).stream()
                    .collect(Collectors.toMap(MesProEdhrNonconformanceReviewDO::getSourceId, review -> review));
            reviewsByTenantAndSourceId.put(entry.getKey(), reviewsBySourceId);
        }
        return new ReviewLookup(reviewsByTenantAndSourceId);
    }

    public Set<Long> completedTaskIds(MesProcessPoolActiveOrderDO order, List<MesPqcInspectionTaskDO> tasks,
                                      ReviewLookup reviewLookup) {
        return evidenceByTaskId(order, tasks, reviewLookup).keySet();
    }

    private Map<Long, ConcessionEvidence> evidenceByTaskId(MesProcessPoolActiveOrderDO order,
                                                            List<MesPqcInspectionTaskDO> tasks,
                                                            ReviewLookup reviewLookup) {
        var candidates = candidateTasks(order, tasks);
        if (candidates.isEmpty()) return Map.of();
        var latestReviewsBySourceId = reviewLookup.reviewsByTenantAndSourceId()
                .getOrDefault(order.getTenantId(), Map.of());
        // Stable task order is part of both completion and release source snapshots.
        Map<Long, ConcessionEvidence> completed = new TreeMap<>();
        for (MesPqcInspectionTaskDO task : candidates) {
            MesProEdhrNonconformanceReviewDO review = latestReviewsBySourceId.get(task.getSubmittedEventId());
            if (review != null && isValidConcession(order, task, review)) {
                completed.put(task.getId(), new ConcessionEvidence(task.getId(), task.getSubmittedEventId(),
                        review.getId(), review.getDisposition(), review.getQaUserId(), review.getQaSignature(),
                        review.getClosedAt(), review.getTraceSnapshotJson()));
            }
        }
        return Collections.unmodifiableMap(completed);
    }

    private List<MesPqcInspectionTaskDO> candidateTasks(MesProcessPoolActiveOrderDO order,
                                                         List<MesPqcInspectionTaskDO> tasks) {
        return tasks.stream().filter(task ->
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                        && belongsToOrder(order, task)).toList();
    }

    private static boolean belongsToOrder(MesProcessPoolActiveOrderDO order, MesPqcInspectionTaskDO task) {
        return task.getSubmittedEventId() != null && task.getId() != null
                && order.getTenantId() != null && Objects.equals(order.getTenantId(), task.getTenantId())
                && Objects.equals(order.getId(), task.getActiveOrderId())
                && Objects.equals(order.getWorkOrderId(), task.getWorkOrderId())
                && Objects.equals(order.getRouteId(), task.getRouteId())
                && Objects.equals(order.getRouteVersionId(), task.getRouteVersionId());
    }

    public static boolean isValidConcession(MesProcessPoolActiveOrderDO order, MesPqcInspectionTaskDO task,
                                             MesProEdhrNonconformanceReviewDO review) {
        // Whole-order dispositions and prose references do not establish task-level coverage.
        if (!SOURCE_TYPE_PQC_SUBMISSION.equals(review.getSourceType())
                || !belongsToOrder(order, task) || !task.getSubmittedEventId().equals(review.getSourceId())
                || !Objects.equals(order.getTenantId(), review.getTenantId())
                || !Objects.equals(order.getId(), review.getActiveOrderId())
                || !Objects.equals(order.getWorkOrderId(), review.getWorkOrderId())
                || !STATUS_CLOSED.equals(review.getReviewStatus())
                || !DISPOSITION_CONCESSION_RELEASE.equals(review.getDisposition())
                || review.getClosedAt() == null || review.getUnfrozenAt() == null || review.getVoidedAt() != null
                || review.getQaUserId() == null || review.getId() == null
                || StrUtil.hasBlank(review.getReviewOpinion(), review.getQaSignature(), review.getTraceSnapshotJson())) return false;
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
                && !signature.path("aggregateHash").asText("").isBlank()
                && (StrUtil.isNotBlank(review.getReviewMaterialUrl())
                    || hasSignedEmptyMaterials(review, signature.path("aggregateHash").asText()));
    }

    // QA 处置允许不附文件。只有签署时明确记录了空清单，才能区分未附文件与处置证据丢失。
    private static boolean hasSignedEmptyMaterials(MesProEdhrNonconformanceReviewDO review, String signedHash) {
        if (!"".equals(review.getReviewMaterialUrl()) || review.getReviewMaterialFileId() != null
                || StrUtil.isBlank(review.getReviewMaterialsJson())) return false;
        var materials = JsonUtils.parseTree(review.getReviewMaterialsJson());
        var active = materials.path("activeMaterials");
        return active.isArray() && active.isEmpty() && materials.path("reviewMaterialEvents").isArray()
                && signedHash.equals(MesEdhrQaDispositionAggregateHash.build(review, review.getDisposition(),
                        review.getReviewMaterialUrl(), review.getReviewMaterialFileId(), review.getReviewMaterialsJson(),
                        review.getReviewOpinion(), review.getQaUserId()));
    }

    /** The original task stays SUBMITTED. The QA decision, not a synthetic approval, closes it. */
    public record ConcessionEvidence(Long taskId, Long submittedEventId, Long reviewId, String disposition,
                                     Long qaUserId, String qaSignature, LocalDateTime closedAt,
                                     String traceSnapshotJson) {}

    public record ReviewLookup(
            Map<Long, Map<Long, MesProEdhrNonconformanceReviewDO>> reviewsByTenantAndSourceId) {
    }
}
