package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesRouteMaterialGroupVO;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 路线的每个方向独立分组，组间同时满足。订单保存完整规则、选择依据和实际物料，执行不再重查清单或型号。 */
public final class MesRouteMaterialGroups {
    public static final String INPUT = "inputMaterialGroups";
    public static final String OUTPUT = "outputMaterialGroups";
    public static final String INPUT_CODES = "inputGroupMaterialCodes";
    public static final String OUTPUT_CODES = "outputGroupMaterialCodes";
    private static final String DECISIONS = "materialGroupSelections";
    private static final List<String> SIDES = List.of(INPUT, OUTPUT);
    private static final Set<String> MODES = Set.of("ALL", "ANY", "ORDER_LIST", "MODEL");

    private MesRouteMaterialGroups() {}

    public static boolean configured(JSONObject config) {
        return config != null && (config.get(INPUT) != null || config.get(OUTPUT) != null || config.get(DECISIONS) != null);
    }

    private static String idsKey(String side) {
        return INPUT.equals(side) ? "inputMaterialIds" : "outputMaterialIds";
    }

    private static String label(String side, int index) {
        return (INPUT.equals(side) ? "输入" : "输出") + "物料第" + (index + 1) + "组";
    }

    public static List<MesRouteMaterialGroupVO> read(JSONObject config, String side) {
        if (config.get(side) == null) return null;
        if (!(config.get(side) instanceof JSONArray array)) throw invalidParamException("{} 格式错误", side);
        for (Object raw : array) {
            if (!(raw instanceof JSONObject group) || !(group.get("materialIds") instanceof JSONArray ids)
                    || ids.stream().anyMatch(id -> id == null || !id.toString().matches("[1-9][0-9]*"))
                    || group.get("modelByMaterialId") != null && !(group.get("modelByMaterialId") instanceof JSONObject)) {
                throw invalidParamException("{} 的候选物料或型号格式错误", side);
            }
        }
        return array.toJavaList(MesRouteMaterialGroupVO.class);
    }

    public static void validateRoute(JSONObject config) {
        if (!configured(config)) return;
        if (config.get(DECISIONS) != null) throw invalidParamException("路线中不能保存订单的选料结果");
        if (!(config.get("inputMaterialIds") instanceof JSONArray) || !(config.get("outputMaterialIds") instanceof JSONArray)) {
            throw invalidParamException("工序分组缺少输入或输出物料清单");
        }
        validate(config.getJSONArray("inputMaterialIds").toJavaList(Long.class), read(config, INPUT),
                config.getJSONArray("outputMaterialIds").toJavaList(Long.class), read(config, OUTPUT),
                config.getString(MesOutputCompletionRule.MODE));
    }

    public static void validate(List<Long> inputs, List<MesRouteMaterialGroupVO> inputGroups,
                                List<Long> outputs, List<MesRouteMaterialGroupVO> outputGroups, String legacyMode) {
        if (inputGroups == null && outputGroups == null) return;
        if (outputGroups != null && legacyMode != null && !MesOutputCompletionRule.ALL.equals(legacyMode)) {
            throw invalidParamException("分组输出不能同时使用任一完成规则");
        }
        if (inputs == null || outputs == null || !Collections.disjoint(inputs, outputs)) {
            throw invalidParamException("工序输入输出物料列表缺失或重复");
        }
        validateSide(INPUT, inputs, inputGroups);
        validateSide(OUTPUT, outputs, outputGroups);
    }

    private static void validateSide(String side, List<Long> ids, List<MesRouteMaterialGroupVO> groups) {
        if (groups == null) return;
        if (groups.isEmpty()) throw invalidParamException("{} 不能为空", side);
        Set<Long> seen = new LinkedHashSet<>();
        for (int i = 0; i < groups.size(); i++) {
            var group = groups.get(i);
            String name = label(side, i);
            if (group == null || group.getMode() == null || !MODES.contains(group.getMode())
                    || group.getMaterialIds() == null || group.getMaterialIds().isEmpty()) {
                throw invalidParamException("{}未指定有效规则或物料", name);
            }
            var members = group.getMaterialIds();
            if (("ANY".equals(group.getMode()) || "MODEL".equals(group.getMode())) && members.size() < 2) {
                throw invalidParamException("{}至少需要两种候选物料", name);
            }
            for (Long id : members) {
                if (id == null || id <= 0 || !seen.add(id)) throw invalidParamException("{}物料无效或重复：{}", name, id);
            }
            var models = group.getModelByMaterialId();
            if ("MODEL".equals(group.getMode())) {
                Set<String> unique = new HashSet<>();
                if (models == null || models.size() != members.size()) throw invalidParamException("{}型号规则不完整", name);
                for (Long id : members) {
                    String model = models.get(id.toString());
                    if (model == null || model.isBlank() || !unique.add(model.trim())) {
                        throw invalidParamException("{}型号缺失或重复：{}", name, id);
                    }
                }
            } else if (models != null && !models.isEmpty()) {
                throw invalidParamException("{}不适用型号规则", name);
            }
        }
        if (seen.size() != ids.size() || !seen.equals(new HashSet<>(ids))) {
            throw invalidParamException("{}分组必须覆盖每种候选物料且仅一次", INPUT.equals(side) ? "输入" : "输出");
        }
    }

    public record Choice(String key, String label, Map<String, String> options) {}

    private static String key(Long version, Long process, String side, int index) {
        return version + ":" + process + ":" + side + ":" + index;
    }

    public static List<Choice> choices(JSONObject route, Long version, String processName,
                                       Function<List<Long>, List<MesMdItemDO>> items) {
        List<Choice> result = new ArrayList<>();
        for (String side : SIDES) {
            var groups = read(route, side);
            if (groups == null) continue;
            for (int i = 0; i < groups.size(); i++) {
                var group = groups.get(i);
                if (!"ANY".equals(group.getMode())) continue;
                Map<String, String> options = new LinkedHashMap<>();
                for (var item : items.apply(group.getMaterialIds())) {
                    if (item.getCode() == null || item.getCode().isBlank() || !group.getMaterialIds().contains(item.getId())) {
                        throw invalidParamException("{}：候选物料主档异常", processName);
                    }
                    options.put(item.getId().toString(), item.getCode() + " " + item.getName());
                }
                if (options.size() != group.getMaterialIds().size()) throw invalidParamException("{}：候选物料主档缺失", processName);
                result.add(new Choice(key(version, route.getLong("routeProcessId"), side, i),
                        processName + " · " + label(side, i), options));
            }
        }
        return result;
    }

    /** choices 为本次事务自己的副本，已消费的选择移除，全部工序完成后不得剩余。 */
    public static void freeze(JSONObject route, JSONObject snapshot, Long version, Long order, String processName,
                              Map<String, Long> choices, String spec,
                              Function<List<Long>, List<MesMdItemDO>> items,
                              Supplier<List<MesKingdeeProductionMaterialListDO>> rows) {
        validateRoute(route);
        JSONObject decisions = new JSONObject(true);
        snapshot.put("materialGroupVersionId", version);
        snapshot.put("materialGroupWorkOrderId", order);
        snapshot.put(DECISIONS, decisions);
        List<MesKingdeeProductionMaterialListDO> orderRows = null;
        for (String side : SIDES) {
            var groups = read(route, side);
            if (groups == null) continue;
            snapshot.put(side, route.get(side));
            List<Long> candidates = route.getJSONArray(idsKey(side)).toJavaList(Long.class);
            var masters = items.apply(candidates);
            JSONObject codes = new JSONObject(true);
            Set<String> uniqueCodes = new HashSet<>();
            for (var item : masters) {
                if (!candidates.contains(item.getId()) || item.getCode() == null || item.getCode().isBlank()
                        || !uniqueCodes.add(item.getCode().trim()) || codes.put(item.getId().toString(), item.getCode().trim()) != null) {
                    throw invalidParamException("{}：分组候选物料身份或编码无效、重复", processName);
                }
            }
            if (codes.size() != candidates.size()) throw invalidParamException("{}：分组候选物料主档不完整", processName);
            snapshot.put(INPUT.equals(side) ? INPUT_CODES : OUTPUT_CODES, codes);
            JSONArray effective = new JSONArray();
            for (int i = 0; i < groups.size(); i++) {
                var group = groups.get(i);
                var ids = group.getMaterialIds();
                String name = processName + "：" + label(side, i);
                String key = key(version, snapshot.getLong("routeProcessId"), side, i);
                JSONObject decision = new JSONObject(true);
                Long selected;
                switch (group.getMode()) {
                    case "ALL" -> { effective.addAll(ids); continue; }
                    case "ANY" -> {
                        selected = choices.remove(key);
                        if (selected == null || !ids.contains(selected)) throw invalidParamException("{}请任选一种有效物料", name);
                    }
                    case "ORDER_LIST" -> {
                        if (orderRows == null) orderRows = rows.get();
                        var members = masters.stream().filter(item -> ids.contains(item.getId())).toList();
                        var match = MesOutputCompletionRule.matchOrderList(ids, members, orderRows, order, name,
                                INPUT.equals(side) ? InputReplacements.read(snapshot) : List.of());
                        selected = match.id();
                        decision.put("code", match.code());
                        decision.put("bills", JSON.toJSON(match.bills()));
                    }
                    case "MODEL" -> {
                        if (spec == null || spec.isBlank()) throw invalidParamException("{}缺少生产工单规格型号", name);
                        selected = ids.stream().filter(id -> spec.trim().equals(group.getModelByMaterialId().get(id.toString()).trim()))
                                .findFirst().orElseThrow(() -> invalidParamException("{}无法匹配工单型号：{}", name, spec));
                        decision.put("model", spec.trim());
                    }
                    default -> throw invalidParamException("{}规则无效", name);
                }
                decision.put("materialId", selected);
                decisions.put(key, decision);
                effective.add(selected);
            }
            snapshot.put(idsKey(side), effective);
            if (OUTPUT.equals(side)) {
                JSONObject factors = snapshot.getJSONObject("outputMaterialQuantityFactors");
                JSONObject selectedFactors = new JSONObject(true);
                for (Object id : effective) selectedFactors.put(id.toString(), factors.getBigDecimal(id.toString()));
                snapshot.put("outputMaterialQuantityFactors", selectedFactors);
            }
        }
        validateFrozen(snapshot);
    }

    public static Set<Long> candidates(JSONObject config, String side, List<Long> effective) {
        var groups = read(config, side);
        if (groups == null) return Set.copyOf(effective);
        Set<Long> result = new LinkedHashSet<>();
        groups.forEach(group -> result.addAll(group.getMaterialIds()));
        return result;
    }

    public static void validateSnapshot(JSONObject config, MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        if (!configured(config)) return;
        if (!Objects.equals(snapshot.getRouteVersionId(), config.getLong("materialGroupVersionId"))
                || !Objects.equals(snapshot.getWorkOrderId(), config.getLong("materialGroupWorkOrderId"))
                || !Objects.equals(snapshot.publishedNodeId(), config.getLong("routeProcessId"))
                || !Objects.equals(snapshot.getProcessId(), config.getLong("processId"))
                || !DigestUtil.sha256Hex(snapshot.getProductionConfigSnapshotJson()).equals(snapshot.getProductionConfigSnapshotSha256())) {
            throw invalidParamException("冻结物料分组的身份或校验值不一致");
        }
        validateFrozen(config);
    }

    public static void validateFrozen(JSONObject config) {
        if (!configured(config)) return;
        Long version = config.getLong("materialGroupVersionId");
        Long process = config.getLong("routeProcessId");
        JSONObject decisions = config.getJSONObject(DECISIONS);
        if (decisions == null || version == null || process == null || config.getLong("materialGroupWorkOrderId") == null
                || config.get(INPUT) == null && config.get(OUTPUT) == null
                || config.get(OUTPUT) != null && (config.get("outputCandidateMaterialIds") != null
                || !MesOutputCompletionRule.ALL.equals(MesOutputCompletionRule.mode(config)))) {
            throw invalidParamException("工序物料分组未正确冻结");
        }
        Set<String> keys = new HashSet<>();
        for (String side : SIDES) {
            var groups = read(config, side);
            if (groups == null) continue;
            List<Long> candidates = groups.stream().flatMap(group -> group.getMaterialIds().stream()).toList();
            validateSide(side, candidates, groups);
            JSONObject codes = config.getJSONObject(INPUT.equals(side) ? INPUT_CODES : OUTPUT_CODES);
            if (codes == null || codes.size() != candidates.size() || new HashSet<>(codes.values()).size() != candidates.size()
                    || candidates.stream().anyMatch(id -> codes.getString(id.toString()) == null || codes.getString(id.toString()).isBlank())) {
                throw invalidParamException("冻结分组物料编码缺失或重复");
            }
            List<Long> expected = new ArrayList<>();
            for (int i = 0; i < groups.size(); i++) {
                var group = groups.get(i);
                if ("ALL".equals(group.getMode())) {
                    expected.addAll(group.getMaterialIds());
                    continue;
                }
                String key = key(version, process, side, i);
                keys.add(key);
                JSONObject choice = decisions.getJSONObject(key);
                Long id = choice == null ? null : choice.getLong("materialId");
                if (id == null || !group.getMaterialIds().contains(id)
                        || "MODEL".equals(group.getMode()) && !group.getModelByMaterialId().get(id.toString()).trim().equals(choice.getString("model"))
                        || "ORDER_LIST".equals(group.getMode()) && (!codes.getString(id.toString()).equals(choice.getString("code"))
                        || choice.getJSONArray("bills") == null || choice.getJSONArray("bills").isEmpty())) {
                    throw invalidParamException("{}缺少有效的冻结选料依据", label(side, i));
                }
                expected.add(id);
            }
            JSONArray ids = config.getJSONArray(idsKey(side));
            if (ids == null || !expected.equals(ids.toJavaList(Long.class))) throw invalidParamException("工序实际物料与冻结分组不一致");
        }
        if (!keys.equals(decisions.keySet())) throw invalidParamException("冻结工序存在多余的物料选择");
    }
}
