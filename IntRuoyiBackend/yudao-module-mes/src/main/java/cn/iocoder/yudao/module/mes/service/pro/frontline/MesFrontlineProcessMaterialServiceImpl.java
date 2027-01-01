package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteOutputFactors;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotResolver;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickSelection;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFrontlineFeedbackErrorCodeConstants.PRO_FRONTLINE_PROCESS_MATERIAL_INVALID;

@Service
public class MesFrontlineProcessMaterialServiceImpl implements MesFrontlineProcessMaterialService {

    private static final String BATCH_USE_CONFIGS_KEY = "batchUseConfigs";
    private static final String INPUT_MATERIAL_IDS_KEY = "inputMaterialIds";
    private static final String OUTPUT_MATERIAL_IDS_KEY = "outputMaterialIds";

    private final ActiveOrderSnapshotResolver activeOrderSnapshotResolver;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProRouteVersionMapper routeVersionMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesMdItemMapper itemMapper;
    private final MesProRouteVersionSnapshotResolver routeSnapshotResolver;

    public MesFrontlineProcessMaterialServiceImpl(
            ActiveOrderSnapshotResolver activeOrderSnapshotResolver,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProRouteVersionMapper routeVersionMapper,
            MesProWorkOrderMapper workOrderMapper,
            MesMdItemMapper itemMapper,
            MesProRouteVersionSnapshotResolver routeSnapshotResolver) {
        this.activeOrderSnapshotResolver = activeOrderSnapshotResolver;
        this.processSnapshotMapper = processSnapshotMapper;
        this.routeVersionMapper = routeVersionMapper;
        this.workOrderMapper = workOrderMapper;
        this.itemMapper = itemMapper;
        this.routeSnapshotResolver = routeSnapshotResolver;
    }

    @Override
    public List<MesFrontlineProcessMaterial> listFrozenMaterials(Long activeOrderId, Long routeId,
                                                                 Long routeProcessId, Long processId) {
        ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder = activeOrderSnapshotResolver
                .requireEffective(activeOrderId);
        return listFrozenMaterials(activeOrder, routeId, routeProcessId, processId);
    }

    @Override
    public List<MesFrontlineProcessMaterial> listArchivedFrozenMaterials(Long activeOrderId, Long routeId,
                                                                         Long routeProcessId, Long processId) {
        ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder = activeOrderSnapshotResolver
                .requireFormalSource(activeOrderId);
        return listFrozenMaterials(activeOrder, routeId, routeProcessId, processId);
    }

    private List<MesFrontlineProcessMaterial> listFrozenMaterials(
            ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder, Long routeId,
            Long routeProcessId, Long processId) {
        MesProcessPoolActiveOrderProcessSnapshotDO frozenProcess = requireIdentity(
                activeOrder, routeId, routeProcessId, processId);
        MesProWorkOrderDO workOrder = requireWorkOrder(activeOrder);
        MesProRouteVersionDO routeVersion = requireRouteVersion(activeOrder);
        FrozenMaterialIds materialIds = parseFrozenMaterialIds(activeOrder, routeVersion, frozenProcess.publishedNodeId());
        JSONObject config;
        try {
            config = JSON.parseObject(frozenProcess.getProductionConfigSnapshotJson());
        } catch (RuntimeException ex) {
            throw invalid("冻结工序生产物料配置无效");
        }
        if (config == null) throw invalid("冻结工序生产物料配置无效");
        List<Long> effectiveOutputs = parseFrozenConfigMaterialIds(config.get("outputMaterialIds"), "输出");
        List<Long> effectiveInputs = parseFrozenConfigMaterialIds(config.get("inputMaterialIds"), "输入");
        MesRouteMaterialGroups.validateSnapshot(config, frozenProcess);
        boolean recalculatedGroups = config.getBooleanValue("outputRuleRecalculated")
                && config.get(MesRouteMaterialGroups.OUTPUT) != null;
        Object expectedOutputGroups = recalculatedGroups
                ? requireRecalculatedOutputGroups(activeOrder, frozenProcess, materialIds, config, effectiveOutputs)
                : materialIds.outputGroups();
        if (!Objects.equals(materialIds.inputGroups(), config.get(MesRouteMaterialGroups.INPUT))
                || !Objects.equals(expectedOutputGroups, config.get(MesRouteMaterialGroups.OUTPUT))
                || !MesRouteMaterialGroups.candidates(config, MesRouteMaterialGroups.INPUT, effectiveInputs)
                .equals(new LinkedHashSet<>(materialIds.inputIds()))
                || !MesOutputCompletionRule.candidates(config, effectiveOutputs)
                .equals(new LinkedHashSet<>(materialIds.outputIds()))) {
            throw invalid("冻结工序生产物料与工艺路线物料不一致");
        }
        List<Long> allIds = new ArrayList<>(effectiveInputs);
        allIds.addAll(effectiveOutputs);
        List<Long> masterIds = new ArrayList<>(allIds);
        if (recalculatedGroups) {
            masterIds = new ArrayList<>(new LinkedHashSet<>(masterIds));
            for (Long id : materialIds.outputIds()) if (!masterIds.contains(id)) masterIds.add(id);
        }
        Map<Long, MesMdItemDO> items = requireMaterialMasters(masterIds);
        for (String key : List.of(MesRouteMaterialGroups.INPUT_CODES, MesRouteMaterialGroups.OUTPUT_CODES)) {
            JSONObject codes = config.getJSONObject(key);
            if (codes == null) continue;
            for (Long id : masterIds) {
                String code = codes.getString(id.toString());
                if (code != null && !code.equals(items.get(id).getCode())) throw invalid("物料编码与冻结记录不一致：" + code);
            }
        }
        List<MesFrontlineProcessMaterial> result = new ArrayList<>();
        var classes = cn.iocoder.yudao.module.mes.service.pro.route.InputBalanceClasses.read(config, effectiveInputs);
        var replacements = cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements.frozen(config);
        var units = config.getJSONObject("inputUnits");
        var quantities = config.getJSONObject("inputBomQuantities");
        for (var input : toMaterials(effectiveInputs, items, workOrder.getId(), MesFrontlineProcessMaterial.ROLE_INPUT)) {
            var key = input.materialId().toString();
            result.add(new MesFrontlineProcessMaterial(input.materialId(), input.materialCode(), input.materialName(),
                    input.materialSpecification(), input.materialRole(), quantities == null ? null : quantities.getBigDecimal(key),
                    input.batchCodes(), null, null, null, List.of(), List.of(), List.of(), null, null, null,
                    classes.get(key), units == null ? null : units.getString(key),
                    replacements.applies(input.materialId()) ? replacements : null));
        }
        result.addAll(toMaterials(effectiveOutputs, items, workOrder.getId(),
                MesFrontlineProcessMaterial.ROLE_OUTPUT));
        JSONObject factors = config.getJSONObject("outputMaterialQuantityFactors");
        Set<String> expected = effectiveOutputs.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.toSet());
        boolean unitContract = frozenProcess.getOutputV1LastEventId() != null;
        if (unitContract && !MesOutputMaterialProgressCalculator.verifiedV1Output(frozenProcess, config)) {
            throw invalid("旧版产出计量核验标记与快照不符");
        }
        if ((!unitContract && !expected.isEmpty() && factors == null)
                || (factors != null && !expected.equals(factors.keySet()))) {
            throw invalid("输出物料系数与冻结物料不一致");
        }
        java.math.BigDecimal orderQuantity = frozenProcess.getErpFixedQuantitySnapshot();
        if (!expected.isEmpty() && (orderQuantity == null || orderQuantity.signum() <= 0)) {
            throw invalid("冻结生产订单数量缺失");
        }
        final JSONObject frozenFactors = factors;
        final java.math.BigDecimal frozenOrderQuantity = orderQuantity;
        result = result.stream().map(material -> {
            if (!MesFrontlineProcessMaterial.ROLE_OUTPUT.equals(material.materialRole())) return material;
            java.math.BigDecimal factor = unitContract ? java.math.BigDecimal.ONE
                    : frozenFactors.getBigDecimal(String.valueOf(material.materialId()));
            if (factor == null || factor.signum() <= 0) throw invalid("输出物料系数缺失或不大于 0");
            return new MesFrontlineProcessMaterial(material.materialId(), material.materialCode(), material.materialName(),
                    material.materialSpecification(), material.materialRole(), material.bomQuantity(), material.batchCodes(),
                    material.requestedQuantity(), material.actualQuantity(), material.baseActualQuantity(),
                    material.sourcePickListIds(), material.sourcePickListNos(), material.sourcePickListItemIds(),
                    material.sourceSnapshotHash(), factor, frozenOrderQuantity.multiply(factor));
        }).toList();
        var selection = OrderPickSelection.read(activeOrder.pickSelectionJson());
        if (OrderPickSelection.manual(selection)) {
            String hash = selection.source().hash();
            return result.stream().map(m -> selection.withEvidence(m, hash)).toList();
        }
        return List.copyOf(result);
    }

    /** 输入仍归属锁定版本，重算输出只消费已记录的发布版本和选料依据，不随当前清单漂移。 */
    private Object requireRecalculatedOutputGroups(ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder,
            MesProcessPoolActiveOrderProcessSnapshotDO frozen, FrozenMaterialIds original,
            JSONObject config, List<Long> effectiveOutputs) {
        Long sourceId = config.getLong("outputRuleSourceVersionId");
        if (sourceId == null || sourceId <= 0 || original.config() == null || original.outputGroups() != null
                || !MesOutputCompletionRule.ALL.equals(MesOutputCompletionRule.mode(original.config()))) {
            throw invalid("重算产出缺少有效的原始规则或来源版本");
        }
        var locked = routeSnapshotResolver.resolveVersion(activeOrder.routeVersionId());
        var source = routeSnapshotResolver.resolveVersion(sourceId);
        if (!Objects.equals(activeOrder.routeId(), locked.routeId())
                || !Objects.equals(activeOrder.routeId(), source.routeId())) {
            throw invalid("重算产出来源版本与锁定路线不一致");
        }
        Long lockedNode = requireUniqueProcessNode(locked.routeSnapshotJson(), frozen.getProcessId());
        Long sourceNode = requireUniqueProcessNode(source.routeSnapshotJson(), frozen.getProcessId());
        if (!Objects.equals(lockedNode, frozen.publishedNodeId())) {
            throw invalid("重算产出的原始工序与锁定版本不一致");
        }
        MesProRouteVersionDO sourceVersion = MesProRouteVersionDO.builder().id(sourceId)
                .routeId(source.routeId()).routeSnapshotJson(source.routeSnapshotJson()).build();
        FrozenMaterialIds published = parseFrozenMaterialIds(activeOrder, sourceVersion, sourceNode);
        if (published.config() == null) throw invalid("重算产出来源版本缺少工序物料配置");
        MesRouteMaterialGroups.validateRoute(published.config());
        var groups = MesRouteMaterialGroups.read(published.config(), MesRouteMaterialGroups.OUTPUT);
        if (groups == null || groups.stream().noneMatch(group -> "ORDER_LIST".equals(group.getMode()))
                || groups.stream().anyMatch(group -> !Set.of("ALL", "ORDER_LIST").contains(group.getMode()))
                || !Objects.equals(published.outputGroups(), config.get(MesRouteMaterialGroups.OUTPUT))
                || !new LinkedHashSet<>(original.outputIds()).equals(new LinkedHashSet<>(published.outputIds()))) {
            throw invalid("重算产出分组或候选物料与来源版本不一致");
        }
        JSONObject oldFactors = MesRouteOutputFactors.requireForFreeze(original.config(), frozen.getProcessNameSnapshot());
        JSONObject sourceFactors = MesRouteOutputFactors.requireForFreeze(published.config(), frozen.getProcessNameSnapshot());
        JSONObject frozenFactors = config.getJSONObject("outputMaterialQuantityFactors");
        if (frozenFactors == null || !oldFactors.keySet().equals(sourceFactors.keySet())
                || !frozenFactors.keySet().equals(effectiveOutputs.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.toSet()))) {
            throw invalid("重算产出系数与原始规则或来源版本不一致");
        }
        for (String id : oldFactors.keySet()) {
            if (oldFactors.getBigDecimal(id).compareTo(sourceFactors.getBigDecimal(id)) != 0
                    || frozenFactors.containsKey(id) && (frozenFactors.getBigDecimal(id) == null
                    || sourceFactors.getBigDecimal(id).compareTo(frozenFactors.getBigDecimal(id)) != 0)) {
                throw invalid("重算产出系数与原始规则或来源版本不一致");
            }
        }
        JSONObject selections = config.getJSONObject("materialGroupSelections");
        for (int index = 0; index < groups.size(); index++) {
            if (!"ORDER_LIST".equals(groups.get(index).getMode())) continue;
            String key = frozen.getRouteVersionId() + ":" + frozen.publishedNodeId() + ":"
                    + MesRouteMaterialGroups.OUTPUT + ":" + index;
            JSONObject decision = selections.getJSONObject(key);
            JSONArray bills = decision.getJSONArray("bills");
            if (bills == null || bills.isEmpty() || bills.stream().anyMatch(bill -> !(bill instanceof String text)
                    || text.isBlank()) || new LinkedHashSet<>(bills).size() != bills.size()) {
                throw invalid("重算产出缺少有效的冻结用料清单单号");
            }
        }
        return published.outputGroups();
    }

    private Long requireUniqueProcessNode(String snapshotJson, Long processId) {
        JSONArray nodes = JSON.parseObject(snapshotJson).getJSONObject("configSnapshots")
                .getJSONObject("flowGraph").getJSONArray("nodes");
        List<JSONObject> matches = nodes.stream().map(node -> (JSONObject) node)
                .filter(node -> Objects.equals(processId, node.getLong("processId"))).toList();
        if (matches.size() != 1) throw invalid("重算产出的新旧版本无法唯一对应工序");
        return matches.get(0).getLong("routeProcessId");
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO requireIdentity(
            ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder, Long routeId,
            Long routeProcessId, Long processId) {
        if (!Objects.equals(activeOrder.routeId(), routeId)) {
            throw invalid("活跃订单与当前路线不一致");
        }
        MesProcessPoolActiveOrderProcessSnapshotDO processSnapshot = processSnapshotMapper
                .selectByActiveOrderAndProcess(activeOrder.activeOrderId(), routeProcessId, processId);
        if (processSnapshot == null
                || !Objects.equals(processSnapshot.getActiveOrderId(), activeOrder.activeOrderId())
                || !Objects.equals(processSnapshot.getWorkOrderId(), activeOrder.workOrderId())
                || !Objects.equals(processSnapshot.getRouteId(), activeOrder.routeId())
                || !Objects.equals(processSnapshot.getRouteVersionId(), activeOrder.routeVersionId())
                || !Objects.equals(processSnapshot.getRouteProcessId(), routeProcessId)
                || !Objects.equals(processSnapshot.getProcessId(), processId)) {
            throw invalid("当前工序不属于活跃订单冻结版本");
        }
        return processSnapshot;
    }

    private MesProWorkOrderDO requireWorkOrder(ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(activeOrder.workOrderId());
        if (workOrder == null || !Objects.equals(workOrder.getId(), activeOrder.workOrderId())) {
            throw invalid("活跃订单生产工单缺失或身份不一致");
        }
        return workOrder;
    }

    private MesProRouteVersionDO requireRouteVersion(ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(activeOrder.routeVersionId());
        if (routeVersion == null || !Objects.equals(routeVersion.getId(), activeOrder.routeVersionId())
                || !Objects.equals(routeVersion.getRouteId(), activeOrder.routeId())
                || routeVersion.getRouteSnapshotJson() == null || routeVersion.getRouteSnapshotJson().isBlank()) {
            throw invalid("活跃订单锁定工艺版本缺失或身份不一致");
        }
        return routeVersion;
    }

    private FrozenMaterialIds parseFrozenMaterialIds(
            ActiveOrderSnapshotResolver.ActiveOrderSnapshot activeOrder,
            MesProRouteVersionDO routeVersion,
            Long routeProcessId) {
        JSONObject snapshot;
        try {
            snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        } catch (RuntimeException ex) {
            throw invalid("锁定工艺版本物料快照 JSON 无效");
        }
        if (snapshot == null || !Objects.equals(snapshot.getLong("routeId"), activeOrder.routeId())) {
            throw invalid("锁定工艺版本物料快照路线身份不一致");
        }
        JSONObject configSnapshots = snapshot.getJSONObject("configSnapshots");
        Object rawBatchUseConfigs = configSnapshots == null ? null : configSnapshots.get(BATCH_USE_CONFIGS_KEY);
        List<JSONObject> rows = normalizeRows(rawBatchUseConfigs);
        JSONObject matched = null;
        for (JSONObject row : rows) {
            if (row == null || !Objects.equals(row.getLong("routeProcessId"), routeProcessId)) {
                continue;
            }
            if (matched != null) {
                throw invalid("冻结工序批记录配置重复：" + routeProcessId);
            }
            matched = row;
        }
        List<Long> inputIds = matched == null
                ? List.of() : parseRoleMaterialIds(matched.get(INPUT_MATERIAL_IDS_KEY), "输入");
        List<Long> outputIds = matched == null
                ? List.of() : parseRoleMaterialIds(matched.get(OUTPUT_MATERIAL_IDS_KEY), "输出");
        Set<Long> overlap = new LinkedHashSet<>(inputIds);
        overlap.retainAll(outputIds);
        if (!overlap.isEmpty()) {
            throw invalid("冻结工序输入输出物料重复：" + overlap);
        }
        return new FrozenMaterialIds(inputIds, outputIds,
                matched == null ? null : matched.get(MesRouteMaterialGroups.INPUT),
                matched == null ? null : matched.get(MesRouteMaterialGroups.OUTPUT), matched);
    }

    private List<Long> parseRoleMaterialIds(Object rawMaterialIds, String roleName) {
        if (rawMaterialIds == null) {
            return List.of();
        }
        if (!(rawMaterialIds instanceof JSONArray materialIds)) {
            throw invalid("冻结工序" + roleName + "物料配置结构无效");
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Object rawMaterialId : materialIds) {
            if (!(rawMaterialId instanceof Number number) || number.longValue() <= 0) {
                throw invalid("冻结工序报工物料身份缺失");
            }
            Long materialId = number.longValue();
            if (!normalized.add(materialId)) {
                throw invalid("冻结工序" + roleName + "物料重复：" + materialId);
            }
        }
        return List.copyOf(normalized);
    }

    private List<Long> parseFrozenConfigMaterialIds(Object rawMaterialIds, String roleName) {
        if (rawMaterialIds == null) {
            throw invalid("冻结生产配置缺少" + roleName + "物料列表");
        }
        if (!(rawMaterialIds instanceof JSONArray materialIds)) {
            throw invalid("冻结生产配置" + roleName + "物料结构无效");
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Object rawMaterialId : materialIds) {
            if (!(rawMaterialId instanceof Number number) || number.longValue() <= 0
                    || !normalized.add(number.longValue())) {
                throw invalid("冻结生产配置" + roleName + "物料身份缺失或重复");
            }
        }
        return List.copyOf(normalized);
    }

    private List<JSONObject> normalizeRows(Object rawConfigs) {
        List<JSONObject> rows = new ArrayList<>();
        if (rawConfigs == null) {
            return rows;
        }
        if (rawConfigs instanceof JSONObject object) {
            for (Object value : object.values()) {
                rows.add(toJsonObject(value));
            }
            return rows;
        }
        if (rawConfigs instanceof JSONArray array) {
            for (Object value : array) {
                rows.add(toJsonObject(value));
            }
            return rows;
        }
        throw invalid("冻结工序批记录配置结构无效");
    }

    private JSONObject toJsonObject(Object value) {
        if (value instanceof JSONObject object) {
            return object;
        }
        try {
            return value == null ? null : JSON.parseObject(JSON.toJSONString(value));
        } catch (RuntimeException ex) {
            throw invalid("冻结工序报工物料快照结构无效");
        }
    }

    private Map<Long, MesMdItemDO> requireMaterialMasters(List<Long> materialIds) {
        if (materialIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> expectedMaterialIds = new LinkedHashSet<>(materialIds);
        List<MesMdItemDO> items = itemMapper.selectListByIds(materialIds);
        Map<Long, MesMdItemDO> itemsById = items == null ? Map.of() : items.stream()
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toMap(MesMdItemDO::getId, item -> item,
                        (left, ignored) -> left, LinkedHashMap::new));
        if (!itemsById.keySet().equals(expectedMaterialIds)) {
            Set<Long> missing = new LinkedHashSet<>(expectedMaterialIds);
            missing.removeAll(itemsById.keySet());
            throw invalid("冻结工序报工物料主档缺失：" + missing);
        }
        return itemsById;
    }

    private List<MesFrontlineProcessMaterial> toMaterials(List<Long> materialIds,
                                                           Map<Long, MesMdItemDO> itemsById,
                                                           Long workOrderId,
                                                           String materialRole) {
        return materialIds.stream().map(itemsById::get)
                .map(item -> toMaterial(item, workOrderId, materialRole))
                .sorted(Comparator
                        .comparing(MesFrontlineProcessMaterial::materialCode,
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(MesFrontlineProcessMaterial::materialId))
                .toList();
    }

    private MesFrontlineProcessMaterial toMaterial(MesMdItemDO item, Long workOrderId, String materialRole) {
        String code = normalize(item.getCode());
        String name = normalize(item.getName());
        if (code == null || name == null) {
            throw invalid("冻结工序报工物料缺少编码或名称：" + item.getId());
        }
        // Production records the configured inputs. Formal quantities and lots are frozen at completion.
        return new MesFrontlineProcessMaterial(item.getId(), code, name,
                normalize(item.getSpecification()), materialRole, null, List.of(),
                null, null, null, List.of(), List.of(), List.of(), null);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private static ServiceException invalid(String detail) {
        return exception(PRO_FRONTLINE_PROCESS_MATERIAL_INVALID, detail);
    }

    private record FrozenMaterialIds(List<Long> inputIds, List<Long> outputIds, Object inputGroups, Object outputGroups,
                                     JSONObject config) {
    }
}
