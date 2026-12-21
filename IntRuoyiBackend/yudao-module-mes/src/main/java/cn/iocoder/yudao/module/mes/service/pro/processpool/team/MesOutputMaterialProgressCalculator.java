package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProductionPayloadId;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;

public final class MesOutputMaterialProgressCalculator {

    private static final String ROUTE_VERSION_SOURCE = "ROUTE_VERSION";

    private MesOutputMaterialProgressCalculator() {
    }

    /** 每道工序等权；超产最多贡献一道完整工序，不能替代其他工序。 */
    public static BigDecimal processCompletionRatio(BigDecimal approvedQuantity, BigDecimal targetQuantity) {
        if (targetQuantity == null || targetQuantity.signum() <= 0) {
            throw new IllegalArgumentException("生产进度缺少有效的工序目标数量");
        }
        return approvedQuantity.max(BigDecimal.ZERO).min(targetQuantity)
                .divide(targetQuantity, 18, RoundingMode.DOWN);
    }

    public static BigDecimal productionProgressPercent(Collection<BigDecimal> processRatios) {
        if (processRatios.isEmpty()) throw new IllegalArgumentException("生产进度缺少正式工序");
        // 向下保留六位，避免尚未达标的数量被四舍五入成100%而通过完工判断。
        return processRatios.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(processRatios.size()), 6, RoundingMode.DOWN);
    }

    /** 生产完成进度只取当前分配所绑定的已批准报工；待审批数量仍供用量、剩余量和超产校验使用。 */
    public static List<MesProcessPoolReportAllocationDO> approvedAllocations(
            Collection<MesProcessPoolReportAllocationDO> allocations,
            Collection<MesProcessPoolSubmissionReviewDO> reviews) {
        Map<Long, MesProcessPoolSubmissionReviewDO> reviewsById = new LinkedHashMap<>();
        reviews.forEach(review -> reviewsById.put(review.getId(), review));
        return allocations.stream().filter(allocation -> {
            MesProcessPoolSubmissionReviewDO review = reviewsById.get(allocation.getReviewId());
            return MesProcessPoolSubmissionReviewDO.hasApprovedReviewEvidence(review)
                    && Objects.equals(allocation.getEventId(), review.getEventId())
                    && MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION.equals(review.getLeaderType());
        }).toList();
    }

    public static BigDecimal calculateConservativeProcessProgress(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            List<MesProProcessPoolEventDO> productionEvents,
            Collection<MesProcessPoolReportAllocationDO> currentAllocations) {
        return calculateProcessQuantity(activeOrder, snapshot, productionEvents, currentAllocations, true);
    }

    /** 有输出物料时按各物料累计产出除以配置系数后取最大值并向下取整。 */
    public static BigDecimal calculateMaximumProcessQuantity(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            List<MesProProcessPoolEventDO> productionEvents,
            Collection<MesProcessPoolReportAllocationDO> currentAllocations) {
        return calculateProcessQuantity(activeOrder, snapshot, productionEvents, currentAllocations, false);
    }

    private static BigDecimal calculateProcessQuantity(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            List<MesProProcessPoolEventDO> productionEvents,
            Collection<MesProcessPoolReportAllocationDO> currentAllocations,
            boolean calculateCompletion) {
        OutputScope scope = parseOutputScope(activeOrder, snapshot);
        List<Long> outputMaterialIds = scope.materialIds();
        Map<Long, BigDecimal> currentAllocationQuantityByEventId =
                currentAllocationQuantityByEventId(activeOrder, snapshot, currentAllocations);
        if (currentAllocationQuantityByEventId.isEmpty()) {
            return zero(snapshot);
        }
        if (outputMaterialIds.isEmpty()) {
            return calculateAllocatedProductionQuantity(activeOrder, snapshot,
                    productionEvents, currentAllocationQuantityByEventId);
        }
        Map<Long, BigDecimal> outputQuantities = calculateMaterialQuantities(activeOrder, snapshot,
                scope, productionEvents, currentAllocationQuantityByEventId);
        Map<Long, BigDecimal> factors = scope.outputV1LastEventId() != null
                ? unitFactors(outputMaterialIds)
                : parseRequiredOutputMaterialQuantityFactors(activeOrder, scope);
        // 报工任选时先分规格累计并按各自系数折算，不能把两种规格拼成一份达标数量。
        boolean requireEveryOutputMaterial = calculateCompletion
                && !MesOutputCompletionRule.REPORT_ANY.equals(scope.config().getString(MesOutputCompletionRule.MODE));
        return convertOutputs(snapshot, outputQuantities, factors, requireEveryOutputMaterial);
    }

    private static BigDecimal convertOutputs(MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                             Map<Long, BigDecimal> outputQuantities, Map<Long, BigDecimal> factors,
                                             boolean requireEveryOutputMaterial) {
        BigDecimal progress = null;
        for (Long materialId : factors.keySet()) {
            BigDecimal materialQuantity = outputQuantities.get(materialId)
                    .divide(factors.get(materialId), 0, RoundingMode.DOWN);
            progress = progress == null
                    ? materialQuantity
                    : requireEveryOutputMaterial ? progress.min(materialQuantity) : progress.max(materialQuantity);
        }
        return (progress == null ? zero(snapshot) : progress).setScale(scale(snapshot), RoundingMode.UNNECESSARY);
    }

    record ReportProjection(BigDecimal previous, BigDecimal projected) {}

    /** 任选报工的超量提醒也按同一规格累计，不能把上次的最大值直接加到本次的另一种规格上。 */
    static ReportProjection projectSingleOutput(MesProcessPoolActiveOrderDO order,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot, List<MesProProcessPoolEventDO> events,
            Collection<MesProcessPoolReportAllocationDO> allocations, Long materialId, BigDecimal quantity) {
        OutputScope scope = parseOutputScope(order, snapshot);
        var factors = parseRequiredOutputMaterialQuantityFactors(order, scope);
        if (!factors.containsKey(materialId)) throw sourceMissing(order, "PRODUCTION_OUTPUT_MATERIAL_SCOPE");
        var totals = calculateMaterialQuantities(order, snapshot, scope, events,
                currentAllocationQuantityByEventId(order, snapshot, allocations));
        BigDecimal previous = convertOutputs(snapshot, totals, factors, false);
        totals.merge(materialId, quantity, BigDecimal::add);
        return new ReportProjection(previous, convertOutputs(snapshot, totals, factors, false));
    }

    /** Actual per-output totals, including CURRENT submissions awaiting leader review. */
    public static Map<Long, BigDecimal> cumulativeOutputQuantities(
            MesProcessPoolActiveOrderDO order, MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            List<MesProProcessPoolEventDO> events, Collection<MesProcessPoolReportAllocationDO> allocations) {
        OutputScope scope = parseOutputScope(order, snapshot);
        Map<Long, BigDecimal> quantitiesByEvent = currentAllocationQuantityByEventId(order, snapshot, allocations);
        if (scope.materialIds().isEmpty()) {
            calculateAllocatedProductionQuantity(order, snapshot, events, quantitiesByEvent);
            return Map.of();
        }
        return calculateMaterialQuantities(order, snapshot, scope, events, quantitiesByEvent);
    }

    /** Limit allocation by independently reported production quantity and remaining process target. */
    public static BigDecimal calculateAvailableAllocationQuantity(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            BigDecimal planned,
            MesProProcessPoolEventDO currentEvent,
            List<MesProProcessPoolEventDO> previousEvents,
            Collection<MesProcessPoolReportAllocationDO> previousAllocations) {
        parseOutputScope(activeOrder, snapshot);
        if (planned == null || planned.signum() <= 0) {
            throw sourceMissing(activeOrder, "PLANNED_QUANTITY_SNAPSHOT");
        }
        Map<Long, BigDecimal> previousByEvent =
                currentAllocationQuantityByEventId(activeOrder, snapshot, previousAllocations);
        if (currentEvent == null || currentEvent.getId() == null) {
            throw sourceMissing(activeOrder, "PRODUCTION_EVENT_FOR_CURRENT_ALLOCATION");
        }
        BigDecimal pool = currentEvent.getReportOutputQuantity();
        if (pool == null || pool.signum() <= 0) {
            throw sourceMissing(activeOrder, "PRODUCTION_REPORT_OUTPUT_QUANTITY");
        }
        validateProductionEventIdentity(activeOrder, snapshot, currentEvent);
        BigDecimal previousProductionQuantity = calculateAllocatedProductionQuantity(
                activeOrder, snapshot, previousEvents, previousByEvent);
        return planned.subtract(previousProductionQuantity).max(BigDecimal.ZERO).min(pool);
    }

    private static Map<Long, BigDecimal> calculateMaterialQuantities(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            OutputScope scope,
            List<MesProProcessPoolEventDO> productionEvents,
            Map<Long, BigDecimal> currentAllocationQuantityByEventId) {
        // 历史报工保留签署时的整组候选行，未选规格只能为零，且不计入累计数量。
        Set<Long> previousScope = scope.previousScope();
        Map<Long, BigDecimal> quantitiesByMaterial = new LinkedHashMap<>();
        scope.materialIds().forEach(materialId -> quantitiesByMaterial.put(materialId, zero(snapshot)));
        Set<Long> matchedEventIds = new LinkedHashSet<>();
        for (MesProProcessPoolEventDO event : productionEvents == null
                ? List.<MesProProcessPoolEventDO>of() : productionEvents) {
            BigDecimal allocatedQuantity = event == null || event.getId() == null
                    ? null : currentAllocationQuantityByEventId.get(event.getId());
            if (allocatedQuantity == null) {
                continue;
            }
            validateProductionEventIdentity(activeOrder, snapshot, event);
            matchedEventIds.add(event.getId());
            BigDecimal poolQuantity = event.getReportOutputQuantity();
            if (poolQuantity == null || poolQuantity.signum() <= 0 || allocatedQuantity.compareTo(poolQuantity) > 0) {
                throw sourceMissing(activeOrder, "PRODUCTION_REPORT_OUTPUT_QUANTITY");
            }
            List<JSONObject> eventDetails = parseProductionMaterialDetails(activeOrder, event);
            Set<Long> detailIds = new LinkedHashSet<>();
            for (JSONObject detail : eventDetails) {
                Long materialId = parseMaterialId(activeOrder, detail.get("materialId"), "PRODUCTION_MATERIAL_ID");
                if (!detailIds.add(materialId)) {
                    throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_DUPLICATE");
                }
                BigDecimal outputQuantity = detail.getBigDecimal("outputQuantity");
                if (outputQuantity == null || outputQuantity.signum() < 0) {
                    throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_QUANTITY");
                }
                if (!quantitiesByMaterial.containsKey(materialId)) {
                    if (previousScope.contains(materialId) && outputQuantity.signum() == 0) continue;
                    if (previousScope.contains(materialId)) {
                        throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                                "{}：原报工含非本单规格的产出，请先核对报工，不能重算", snapshot.getProcessNameSnapshot());
                    }
                    throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_SCOPE");
                }
                BigDecimal materialAllocation = outputQuantity.multiply(allocatedQuantity)
                        .divide(poolQuantity, scale(snapshot) + 24, RoundingMode.HALF_UP);
                quantitiesByMaterial.merge(materialId, materialAllocation, BigDecimal::add);
            }
            boolean preWatermarkEvent = scope.outputV1LastEventId() != null
                    && event.getId() <= scope.outputV1LastEventId();
            if (!preWatermarkEvent) {
                boolean complete = detailIds.equals(quantitiesByMaterial.keySet());
                if (scope.outputV1LastEventId() == null) {
                    complete = complete || detailIds.equals(previousScope);
                }
                if (!complete) throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_COMPLETENESS");
            }
        }
        if (!matchedEventIds.containsAll(currentAllocationQuantityByEventId.keySet())) {
            throw sourceMissing(activeOrder, "PRODUCTION_EVENT_FOR_CURRENT_ALLOCATION");
        }
        return quantitiesByMaterial;
    }

    private static Map<Long, BigDecimal> parseRequiredOutputMaterialQuantityFactors(
            MesProcessPoolActiveOrderDO activeOrder,
            OutputScope scope) {
        List<Long> outputMaterialIds = scope.materialIds();
        JSONObject rawFactors = scope.config().getJSONObject("outputMaterialQuantityFactors");
        Set<String> expected = outputMaterialIds.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.toSet());
        if (rawFactors == null || !rawFactors.keySet().equals(expected)) {
            throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_QUANTITY_FACTORS");
        }
        Map<Long, BigDecimal> factors = new LinkedHashMap<>();
        for (Long materialId : outputMaterialIds) {
            BigDecimal factor = rawFactors.getBigDecimal(String.valueOf(materialId));
            if (factor == null || factor.signum() <= 0) {
                throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_QUANTITY_FACTOR");
            }
            factors.put(materialId, factor);
        }
        return Map.copyOf(factors);
    }

    private static BigDecimal calculateAllocatedProductionQuantity(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            List<MesProProcessPoolEventDO> productionEvents,
            Map<Long, BigDecimal> currentAllocationQuantityByEventId) {
        Set<Long> matchedEventIds = new LinkedHashSet<>();
        BigDecimal progress = zero(snapshot);
        for (MesProProcessPoolEventDO event : productionEvents == null
                ? List.<MesProProcessPoolEventDO>of() : productionEvents) {
            BigDecimal allocatedQuantity = event == null || event.getId() == null
                    ? null : currentAllocationQuantityByEventId.get(event.getId());
            if (allocatedQuantity == null) {
                continue;
            }
            validateProductionEventIdentity(activeOrder, snapshot, event);
            matchedEventIds.add(event.getId());
            BigDecimal reportedProductionQuantity = event.getReportOutputQuantity();
            if (reportedProductionQuantity == null || reportedProductionQuantity.signum() <= 0
                    || allocatedQuantity.compareTo(reportedProductionQuantity) > 0) {
                throw sourceMissing(activeOrder, "PRODUCTION_REPORT_OUTPUT_QUANTITY");
            }
            progress = progress.add(allocatedQuantity);
        }
        if (!matchedEventIds.containsAll(currentAllocationQuantityByEventId.keySet())) {
            throw sourceMissing(activeOrder, "PRODUCTION_EVENT_FOR_CURRENT_ALLOCATION");
        }
        return progress.setScale(scale(snapshot), RoundingMode.HALF_UP);
    }

    private static Map<Long, BigDecimal> currentAllocationQuantityByEventId(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
            Collection<MesProcessPoolReportAllocationDO> currentAllocations) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (MesProcessPoolReportAllocationDO allocation : currentAllocations == null
                ? List.<MesProcessPoolReportAllocationDO>of() : currentAllocations) {
            if (allocation == null) {
                throw sourceMissing(activeOrder, "REPORT_ALLOCATION");
            }
            if (!Objects.equals(id(activeOrder), allocation.getActiveOrderId())
                    || !Objects.equals(workOrderId(activeOrder), allocation.getWorkOrderId())
                    || !Objects.equals(snapshot.getRouteProcessId(), allocation.getRouteProcessId())
                    || !Objects.equals(snapshot.getProcessId(), allocation.getProcessId())) {
                continue;
            }
            if (allocation.getAllocatedQuantity() == null || allocation.getAllocatedQuantity().signum() < 0) {
                throw sourceMissing(activeOrder, "REPORT_ALLOCATION_QUANTITY");
            }
            if (allocation.getAllocatedQuantity().signum() == 0) {
                continue;
            }
            if (allocation.getEventId() == null || allocation.getEventId() <= 0) {
                throw sourceMissing(activeOrder, "REPORT_ALLOCATION_EVENT_ID");
            }
            result.merge(allocation.getEventId(), allocation.getAllocatedQuantity(), BigDecimal::add);
        }
        return result;
    }

    private record OutputScope(JSONObject config, List<Long> materialIds, Set<Long> previousScope,
                               Long outputV1LastEventId) {}

    /** The marked historical route contract defined one output material unit as one process unit. */
    private static Map<Long, BigDecimal> unitFactors(List<Long> materialIds) {
        Map<Long, BigDecimal> factors = new LinkedHashMap<>();
        materialIds.forEach(materialId -> factors.put(materialId, BigDecimal.ONE));
        return Map.copyOf(factors);
    }

    /** 仅已核验并带事件边界的旧版单位计量合同有效；缺少系数本身不是旧版凭据。 */
    public static boolean verifiedV1Output(MesProcessPoolActiveOrderProcessSnapshotDO snapshot, JSONObject config) {
        return snapshot.getOutputV1LastEventId() != null && snapshot.getOutputV1LastEventId() > 0
                && ROUTE_VERSION_SOURCE.equals(snapshot.getProductionConfigMigrationSource())
                && snapshot.getProductionConfigSnapshotJson() != null
                && MesDeviceSelectionSnapshotCodec.sha256(snapshot.getProductionConfigSnapshotJson())
                        .equals(snapshot.getProductionConfigSnapshotSha256())
                && !config.containsKey("outputMaterialQuantityFactors")
                && config.getJSONArray("outputMaterialIds") != null && !config.getJSONArray("outputMaterialIds").isEmpty();
    }

    private static OutputScope parseOutputScope(MesProcessPoolActiveOrderDO activeOrder,
                                                 MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        String configJson = snapshot == null ? null : snapshot.getProductionConfigSnapshotJson();
        if (configJson == null || configJson.isBlank()) {
            throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_IDS_REQUIRED");
        }
        JSONObject config;
        try {
            config = JSON.parseObject(configJson);
        } catch (RuntimeException ex) {
            throw sourceMissing(activeOrder, "PRODUCTION_CONFIG_SNAPSHOT_JSON");
        }
        JSONArray rawIds = config == null ? null : config.getJSONArray("outputMaterialIds");
        if (rawIds == null) {
            throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_IDS_REQUIRED");
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Object rawId : rawIds) {
            Long materialId = parseMaterialId(activeOrder, rawId, "PRODUCTION_OUTPUT_MATERIAL_IDS");
            if (!normalized.add(materialId)) {
                throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_DUPLICATE");
            }
        }
        List<Long> outputs = List.copyOf(normalized);
        MesRouteMaterialGroups.validateSnapshot(config, snapshot);
        var candidates = MesOutputCompletionRule.candidates(config, outputs);
        Long outputV1LastEventId = snapshot.getOutputV1LastEventId();
        if (outputV1LastEventId != null && !verifiedV1Output(snapshot, config)) {
            throw sourceMissing(activeOrder, "PRODUCTION_OUTPUT_MATERIAL_V1_MIGRATION_MARKER");
        }
        return new OutputScope(config, outputs,
                config.getBooleanValue("outputRuleRecalculated") ? candidates : Set.of(), outputV1LastEventId);
    }

    private static void validateProductionEventIdentity(MesProcessPoolActiveOrderDO activeOrder,
                                                       MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                       MesProProcessPoolEventDO event) {
        if (event.getWorkOrderId() == null
                || !Objects.equals(routeId(activeOrder), event.getRouteId())
                || !Objects.equals(snapshot.getRouteProcessId(), event.getRouteProcessId())
                || !Objects.equals(snapshot.getProcessId(), event.getProcessId())
                || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            throw sourceMissing(activeOrder, "PRODUCTION_EVENT_IDENTITY");
        }
    }

    private static List<JSONObject> parseProductionMaterialDetails(MesProcessPoolActiveOrderDO activeOrder,
                                                                  MesProProcessPoolEventDO event) {
        String rawPayload = event.getRawPayload();
        if (rawPayload == null || rawPayload.isBlank()) {
            throw sourceMissing(activeOrder, "PRODUCTION_RAW_PAYLOAD");
        }
        JSONObject payload;
        try {
            payload = JSON.parseObject(rawPayload);
        } catch (RuntimeException ex) {
            throw sourceMissing(activeOrder, "PRODUCTION_RAW_PAYLOAD_JSON");
        }
        JSONArray rawDetails = payload == null ? null : payload.getJSONArray("materialDetails");
        if (rawDetails == null || rawDetails.isEmpty()) {
            throw sourceMissing(activeOrder, "PRODUCTION_MATERIAL_DETAILS");
        }
        Set<Long> eventMaterialIds = new LinkedHashSet<>();
        java.util.ArrayList<JSONObject> details = new java.util.ArrayList<>();
        for (Object rawDetail : rawDetails) {
            JSONObject detail = toJsonObject(activeOrder, rawDetail);
            Long materialId = parseMaterialId(activeOrder, detail.get("materialId"), "PRODUCTION_MATERIAL_ID");
            if (!eventMaterialIds.add(materialId)) {
                throw sourceMissing(activeOrder, "PRODUCTION_MATERIAL_DUPLICATE");
            }
            details.add(detail);
        }
        return List.copyOf(details);
    }

    private static JSONObject toJsonObject(MesProcessPoolActiveOrderDO activeOrder, Object value) {
        if (value instanceof JSONObject object) {
            return object;
        }
        try {
            return value == null ? null : JSON.parseObject(JSON.toJSONString(value));
        } catch (RuntimeException ex) {
            throw sourceMissing(activeOrder, "PRODUCTION_MATERIAL_DETAIL_JSON");
        }
    }

    private static Long parseMaterialId(MesProcessPoolActiveOrderDO activeOrder, Object value, String field) {
        // Fastjson 的小数、指数及超界大整数不能通过 Number.longValue() 截断成另一物料。
        Long materialId = null;
        if (value instanceof Integer || value instanceof Long) {
            materialId = ((Number) value).longValue();
        } else if (value instanceof String text) {
            materialId = MesProductionPayloadId.positiveDecimal(text);
        }
        if (materialId == null || materialId <= 0) {
            throw sourceMissing(activeOrder, field);
        }
        return materialId;
    }

    private static Long id(MesProcessPoolActiveOrderDO activeOrder) {
        return activeOrder == null ? null : activeOrder.getId();
    }

    private static Long workOrderId(MesProcessPoolActiveOrderDO activeOrder) {
        return activeOrder == null ? null : activeOrder.getWorkOrderId();
    }

    private static Long routeId(MesProcessPoolActiveOrderDO activeOrder) {
        return activeOrder == null ? null : activeOrder.getRouteId();
    }

    private static BigDecimal zero(MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return BigDecimal.ZERO.setScale(scale(snapshot), RoundingMode.HALF_UP);
    }

    private static int scale(MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        BigDecimal plannedQuantity = snapshot == null ? null : snapshot.getPlannedQuantitySnapshot();
        return plannedQuantity == null ? 6 : Math.max(6, plannedQuantity.scale());
    }

    private static RuntimeException sourceMissing(MesProcessPoolActiveOrderDO activeOrder, String field) {
        return exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                activeOrder == null ? null : activeOrder.getId(), field);
    }
}
