package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;

/** Resolves production-report quantity from the immutable material factors used when the report was submitted. */
@Component
public class MesProcessPoolProductionOutputQuantityResolver {

    @Resource
    private MesProcessPoolActiveOrderProcessSnapshotMapper snapshotMapper;

    public Map<Long, BigDecimal> requireOutputMaterialFactors(MesProProcessPoolEventDO event) {
        ObjectNode payload = requirePayload(event);
        JsonNode rawMaterials = payload.get("materialDetails");
        boolean hasMaterialRows = rawMaterials != null && rawMaterials.isArray() && !rawMaterials.isEmpty();
        if (rawMaterials != null && !rawMaterials.isArray()) {
            throw invalid("rawPayload.materialDetails");
        }

        JsonNode process = payload.path("activeOrderProcess");
        JsonNode snapshotIdNode = process.path("activeOrderProcessSnapshotId");
        if (!hasMaterialRows && (snapshotIdNode.isMissingNode() || snapshotIdNode.isNull())) {
            return Map.of();
        }

        long selectedOrderId = requirePositiveLong(payload.get("activeOrderId"), "rawPayload.activeOrderId");
        if (event.getRouteProcessId() == null || event.getProcessId() == null
                || requirePositiveLong(process.get("activeOrderId"), "rawPayload.activeOrderProcess.activeOrderId")
                != selectedOrderId
                || requirePositiveLong(process.get("routeProcessId"), "rawPayload.activeOrderProcess.routeProcessId")
                != event.getRouteProcessId()
                || requirePositiveLong(process.get("processId"), "rawPayload.activeOrderProcess.processId")
                != event.getProcessId()) {
            throw invalid("rawPayload.activeOrderProcess.identity");
        }
        long snapshotId = requirePositiveLong(snapshotIdNode, "rawPayload.activeOrderProcess.activeOrderProcessSnapshotId");
        MesProcessPoolActiveOrderProcessSnapshotDO snapshot = snapshotMapper.selectById(snapshotId);
        long tenantId = TenantContextHolder.getRequiredTenantId();
        if (snapshot == null || !Objects.equals(snapshot.getId(), snapshotId)
                || !Objects.equals(snapshot.getTenantId(), tenantId)
                || !Objects.equals(event.getTenantId(), tenantId)
                || !Objects.equals(snapshot.getActiveOrderId(), selectedOrderId)
                || !Objects.equals(snapshot.getWorkOrderId(), event.getWorkOrderId())
                || !Objects.equals(snapshot.getRouteId(), event.getRouteId())
                || !Objects.equals(snapshot.getRouteProcessId(), event.getRouteProcessId())
                || !Objects.equals(snapshot.getProcessId(), event.getProcessId())
                || snapshot.getRouteVersionId() == null || snapshot.getRouteVersionId() <= 0) {
            throw invalid("productionOutputQuantity.snapshotIdentity");
        }

        JsonNode config = parseObject(snapshot.getProductionConfigSnapshotJson(),
                "productionOutputQuantity.productionConfigSnapshot");
        if (config.hasNonNull(MesRouteMaterialGroups.INPUT) || config.hasNonNull(MesRouteMaterialGroups.OUTPUT)
                || config.hasNonNull("materialGroupSelections")) {
            MesRouteMaterialGroups.validateSnapshot(com.alibaba.fastjson.JSON.parseObject(
                    snapshot.getProductionConfigSnapshotJson()), snapshot);
        }
        JsonNode rawIds = config.get("outputMaterialIds");
        if (rawIds == null || !rawIds.isArray()) {
            throw invalid("productionOutputQuantity.outputMaterialIds");
        }
        Set<Long> configuredIds = new LinkedHashSet<>();
        for (JsonNode rawId : rawIds) {
            long materialId = requirePositiveLong(rawId, "productionOutputQuantity.outputMaterialIds[]");
            if (!configuredIds.add(materialId)) {
                throw invalid("productionOutputQuantity.outputMaterialIds.duplicate");
            }
        }

        Set<Long> submittedIds = new LinkedHashSet<>();
        if (rawMaterials != null) {
            for (JsonNode material : rawMaterials) {
                long materialId = requirePositiveLong(material.get("materialId"), "rawPayload.materialDetails.materialId");
                if (!submittedIds.add(materialId)) {
                    throw invalid("rawPayload.materialDetails.duplicateMaterialId");
                }
            }
        }
        if (!configuredIds.equals(submittedIds)) {
            throw invalid("productionOutputQuantity.submittedMaterialIdentity");
        }

        if (snapshot.getOutputV1LastEventId() != null) {
            if (!MesOutputMaterialProgressCalculator.verifiedV1Output(snapshot,
                    com.alibaba.fastjson.JSON.parseObject(snapshot.getProductionConfigSnapshotJson()))) {
                throw invalid("productionOutputQuantity.v1Marker");
            }
            return configuredIds.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                    id -> id, id -> BigDecimal.ONE));
        }
        JsonNode rawFactors = config.get("outputMaterialQuantityFactors");
        if (configuredIds.isEmpty()) {
            if (rawFactors != null && (!rawFactors.isObject() || !rawFactors.isEmpty())) {
                throw invalid("productionOutputQuantity.outputMaterialQuantityFactors");
            }
            return Map.of();
        }
        if (rawFactors == null || !rawFactors.isObject() || rawFactors.size() != configuredIds.size()) {
            throw invalid("productionOutputQuantity.outputMaterialQuantityFactors");
        }

        Map<Long, BigDecimal> factors = new LinkedHashMap<>();
        for (Long materialId : configuredIds) {
            JsonNode factorNode = rawFactors.get(String.valueOf(materialId));
            if (factorNode == null || !factorNode.isNumber()) {
                throw invalid("productionOutputQuantity.factor." + materialId);
            }
            BigDecimal factor = factorNode.decimalValue();
            if (factor.signum() <= 0) {
                throw invalid("productionOutputQuantity.factor." + materialId);
            }
            factors.put(materialId, factor);
        }
        return Map.copyOf(factors);
    }

    public BigDecimal calculateAndValidateCorrection(MesProProcessPoolEventDO event,
            MesProcessPoolProductionReportCorrectionCommand command) {
        Map<Long, BigDecimal> factors = requireOutputMaterialFactors(event);
        List<MesProcessPoolProductionReportCorrectionCommand.MaterialDetailCommand> requested =
                command.getMaterialDetails() == null ? List.of() : command.getMaterialDetails();
        if (factors.isEmpty()) {
            if (!requested.isEmpty() || command.getOutputQuantity().signum() <= 0) {
                throw invalid("productionOutputQuantity.materialDetails");
            }
            return command.getOutputQuantity();
        }

        Map<Long, MesProcessPoolProductionReportCorrectionCommand.MaterialDetailCommand> requestedById =
                new LinkedHashMap<>();
        for (var material : requested) {
            if (material == null || material.getMaterialId() == null
                    || requestedById.putIfAbsent(material.getMaterialId(), material) != null) {
                throw invalid("productionOutputQuantity.materialDetails.duplicateOrMissingId");
            }
        }
        if (!requestedById.keySet().equals(factors.keySet())) {
            throw invalid("productionOutputQuantity.materialDetails.scope");
        }

        BigDecimal calculated = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : factors.entrySet()) {
            BigDecimal materialOutput = requestedById.get(entry.getKey()).getOutputQuantity();
            if (materialOutput == null || materialOutput.signum() < 0) {
                throw invalid("productionOutputQuantity.materialDetails.quantity." + entry.getKey());
            }
            calculated = calculated.max(materialOutput.divide(entry.getValue(), 0, RoundingMode.DOWN));
        }
        if (command.getOutputQuantity().compareTo(calculated) != 0) {
            throw invalid("productionOutputQuantity.mismatch:expected=" + calculated.toPlainString());
        }
        return calculated;
    }

    private ObjectNode requirePayload(MesProProcessPoolEventDO event) {
        if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType())) {
            throw invalid("productionOutputQuantity.event");
        }
        return parseObject(event.getRawPayload(), "productionOutputQuantity.rawPayload");
    }

    private ObjectNode parseObject(String json, String field) {
        try {
            JsonNode value = JsonUtils.parseTree(json);
            if (value instanceof ObjectNode object) {
                return object;
            }
        } catch (RuntimeException ex) {
            throw invalid(field);
        }
        throw invalid(field);
    }

    private long requirePositiveLong(JsonNode value, String field) {
        Long id = MesProductionPayloadId.positive(value);
        if (id == null) throw invalid(field);
        return id;
    }

    private RuntimeException invalid(String field) {
        return exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, field);
    }
}