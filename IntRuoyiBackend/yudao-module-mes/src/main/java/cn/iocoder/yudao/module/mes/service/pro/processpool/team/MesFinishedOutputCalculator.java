package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/** 从已冻结的生产事实计算成品实产量，不做工序进度折算，也不再扣损耗。 */
@lombok.extern.slf4j.Slf4j
public final class MesFinishedOutputCalculator {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // MES 数量字段 DECIMAL(24, 6)。
    private static final int QUANTITY_PRECISION = 24;
    private static final int QUANTITY_SCALE = 6;

    private MesFinishedOutputCalculator() {}

    public record Candidate(@JsonSerialize(using = ToStringSerializer.class) Long snapshotId, String processName) {}
    public record Result(Long snapshotId, Long productId, BigDecimal quantity, String reason) {}

    public static List<Candidate> candidates(MesProcessPoolActiveOrderDO order, Long productId,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        var candidates = uniqueById(snapshots, MesProcessPoolActiveOrderProcessSnapshotDO::getId).values().stream()
                .filter(row -> outputsProduct(order, productId, row))
                .map(row -> new Candidate(row.getId(), row.getProcessNameSnapshot())).toList();
        // 不单独过滤坏项，避免多个候选被误判为唯一候选而自动选中。
        if (candidates.stream().anyMatch(c -> c.processName() == null || c.processName().isBlank())) {
            log.warn("[finished-output] invalid candidate name activeOrderId={} productId={}", order.getId(), productId);
            return List.of();
        }
        return candidates;
    }

    private static boolean outputsProduct(MesProcessPoolActiveOrderDO order, Long productId,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        if (order == null || order.getId() == null || order.getWorkOrderId() == null
                || productId == null || productId <= 0 || snapshot == null || snapshot.getId() == null
                || !order.getId().equals(snapshot.getActiveOrderId())
                || !order.getWorkOrderId().equals(snapshot.getWorkOrderId())
                || !Objects.equals(order.getTenantId(), snapshot.getTenantId())
                || !Objects.equals(order.getRouteId(), snapshot.getRouteId())
                || !Objects.equals(order.getRouteVersionId(), snapshot.getRouteVersionId())
                || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null) {
            return false;
        }
        // 路线候选规格不等于本单实际冻结的输出规格。
        JsonNode config = object(snapshot.getProductionConfigSnapshotJson());
        if (config == null || !config.path("outputMaterialIds").isArray()) return false;
        Set<Long> ids = new HashSet<>();
        for (JsonNode item : config.get("outputMaterialIds")) {
            Long id = positiveId(item);
            if (id == null || !ids.add(id)) return false;
        }
        return ids.contains(productId);
    }

    public static Result calculate(MesProcessPoolActiveOrderDO order, Long productId, Long selectedSnapshotId,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolReportAllocationDO> allocations, List<MesProProcessPoolEventDO> events,
            List<MesProcessPoolSubmissionReviewDO> reviews) {
        if (selectedSnapshotId == null) return new Result(null, productId, null, "未选择成品产出工序");
        var selected = uniqueById(snapshots, MesProcessPoolActiveOrderProcessSnapshotDO::getId).get(selectedSnapshotId);
        if (!outputsProduct(order, productId, selected)) {
            return new Result(selectedSnapshotId, productId, null, "无法确认所选工序输出本单产品");
        }
        if (allocations == null || events == null || reviews == null) {
            return new Result(selectedSnapshotId, productId, null, "缺少报工分配或审批记录");
        }
        var eventsById = uniqueById(events, MesProProcessPoolEventDO::getId);
        var reviewsById = uniqueById(reviews, MesProcessPoolSubmissionReviewDO::getId);
        Set<Long> allocationIds = new HashSet<>();
        Set<Long> eventIds = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (var row : allocations) {
            if (!currentAllocation(selected, row) || row.getReviewId() == null) continue;
            var review = reviewsById.get(row.getReviewId());
            if (review == null || row.getEventId() == null || !row.getEventId().equals(review.getEventId())
                    || !Objects.equals(order.getTenantId(), review.getTenantId())) {
                return new Result(selectedSnapshotId, productId, null, "无法确认报工审批归属");
            }
            if (!MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(review.getReviewStatus())
                    || !MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(review.getLeaderType())) continue;
            if (!MesProcessPoolSubmissionReviewDO.hasApprovedReviewEvidence(review)) {
                return new Result(selectedSnapshotId, productId, null, "缺少生产审批签署凭据");
            }
            if (row.getId() == null || !allocationIds.add(row.getId()) || !eventIds.add(row.getEventId())) {
                return new Result(selectedSnapshotId, productId, null, "报工分配编号缺失或重复分配");
            }
            // 共享报工可来自其他订单和路线，目标节点由分配行确定，来源必须是同一生产工序。
            var event = eventsById.get(row.getEventId());
            if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())
                    || !Objects.equals(order.getTenantId(), event.getTenantId())
                    || !selected.getProcessId().equals(event.getProcessId())) {
                return new Result(selectedSnapshotId, productId, null, "无法确认生产报工来源");
            }
            JsonNode payload = object(event.getRawPayload());
            BigDecimal actual = productOutput(payload, productId);
            if (actual == null) return new Result(selectedSnapshotId, productId, null, "成品产出明细缺失或异常");
            BigDecimal pool = event.getReportOutputQuantity();
            BigDecimal reported = quantity(payload.path("outputQuantity"));
            if (pool == null || reported == null || pool.compareTo(reported) != 0) {
                return new Result(selectedSnapshotId, productId, null, "报工原始产量缺失或与分配基数不一致");
            }
            BigDecimal allocated = row.getAllocatedQuantity();
            if (!MesProductionOutputSource.hasOutputSource(row) || allocated.compareTo(pool) > 0) {
                return new Result(selectedSnapshotId, productId, null, "报工数量或分配数量异常");
            }
            if (allocated.signum() == 0) {
                // 折算不足一件时，零分配只标记整笔物料归属，不能按比例除以零。
                if (!MesProductionOutputSource.matches(event, row) || !selectedSnapshotId.equals(positiveId(
                        payload.path("activeOrderProcess").path("activeOrderProcessSnapshotId")))) {
                    return new Result(selectedSnapshotId, productId, null, "无法确认零分配报工的物料归属");
                }
            }
            BigDecimal share = exactShare(actual, allocated, pool);
            if (share == null) return new Result(selectedSnapshotId, productId, null, "成品分配数量无法精确到六位小数");
            total = total.add(share);
        }
        if (eventIds.isEmpty()) return new Result(selectedSnapshotId, productId, null, "所选工序没有已批准的生产报工");
        if (total.precision() > QUANTITY_PRECISION) return new Result(selectedSnapshotId, productId, null, "成品数量超出可记录范围");
        return new Result(selectedSnapshotId, productId, total, null);
    }

    /** 以百万分之一为单位验余数，避免把循环小数或超精度尾数悄悄舍掉。 */
    private static BigDecimal exactShare(BigDecimal actual, BigDecimal allocated, BigDecimal pool) {
        BigDecimal numerator = allocated.signum() == 0 ? actual : actual.multiply(allocated);
        BigDecimal denominator = allocated.signum() == 0 ? BigDecimal.ONE : pool;
        BigDecimal[] parts = numerator.movePointRight(QUANTITY_SCALE).divideAndRemainder(denominator);
        return parts[1].signum() == 0 ? new BigDecimal(parts[0].toBigIntegerExact(), QUANTITY_SCALE) : null;
    }

    private static boolean currentAllocation(MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            MesProcessPoolReportAllocationDO row) {
        return row != null && MesProcessPoolReportAllocationDO.LIFECYCLE_CURRENT.equals(row.getLifecycleStatus())
                && snapshot.getActiveOrderId().equals(row.getActiveOrderId())
                && snapshot.getWorkOrderId().equals(row.getWorkOrderId())
                && Objects.equals(snapshot.getTenantId(), row.getTenantId())
                && snapshot.getRouteProcessId().equals(row.getRouteProcessId())
                && snapshot.getProcessId().equals(row.getProcessId());
    }

    private static BigDecimal productOutput(JsonNode payload, Long productId) {
        if (payload == null || !payload.path("materialDetails").isArray()) return null;
        BigDecimal actual = null;
        for (JsonNode detail : payload.get("materialDetails")) {
            if (!productId.equals(positiveId(detail.path("materialId")))) continue;
            if (actual != null) return null;
            actual = quantity(detail.path("outputQuantity"));
            if (actual == null) return null;
        }
        return actual;
    }

    private static BigDecimal quantity(JsonNode node) {
        if (!node.isNumber() && !node.isTextual()) return null;
        try {
            BigDecimal value = new BigDecimal(node.asText().trim()).stripTrailingZeros();
            if (value.signum() < 0 || value.scale() > QUANTITY_SCALE
                    || (long) value.precision() - value.scale() > QUANTITY_PRECISION - QUANTITY_SCALE) return null;
            return value;
        } catch (NumberFormatException | ArithmeticException ex) {
            return null;
        }
    }

    private static Long positiveId(JsonNode node) {
        if (!node.isIntegralNumber() && !node.isTextual()) return null;
        try {
            long id = Long.parseLong(node.asText().trim());
            return id > 0 ? id : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static JsonNode object(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            JsonNode node = JSON.readTree(json);
            return node != null && node.isObject() ? node : null;
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    /** 重复主键不能任选一条；仅当所选工序实际引用它时才标为待核实。 */
    private static <T> Map<Long, T> uniqueById(List<T> rows, Function<T, Long> idOf) {
        Map<Long, T> result = new LinkedHashMap<>();
        if (rows == null) return result;
        for (T row : rows) {
            if (row == null) continue;
            Long id = idOf.apply(row);
            if (id != null) result.put(id, result.containsKey(id) ? null : row);
        }
        return result;
    }
}
