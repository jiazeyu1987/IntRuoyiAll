package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesInputReplacementVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import java.util.*;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 工艺原物料保持原 ID。ERP 编码只用于查找原单，不改变库存和工艺物料主档。 */
public final class InputReplacements {
    public static final String KEY = "inputReplacements";
    public static final String ENABLED = "inputReplacementEnabled";
    private InputReplacements() {}

    /** 旧版本没有总开关，沿用该版本原有的映射配置。显式关闭始终优先。 */
    public static boolean enabled(JSONObject configs) {
        if (configs.containsKey(ENABLED)) {
            if (configs.get(ENABLED) instanceof Boolean value) return value;
            throw invalidParamException("工艺版本的物料映射开关无效");
        }
        var processes = configs.getJSONArray("batchUseConfigs");
        if (processes == null) return false;
        for (int i = 0; i < processes.size(); i++) {
            var rows = processes.getJSONObject(i).getJSONArray(KEY);
            if (rows != null && !rows.isEmpty()) return true;
        }
        return false;
    }

    private static boolean groupEnabled(MesInputReplacementVO row) {
        return !Boolean.FALSE.equals(row.getEnabled());
    }

    public static List<MesInputReplacementVO> read(JSONObject config) {
        var rows = config.getJSONArray(KEY);
        return rows == null ? List.of() : rows.toJavaList(MesInputReplacementVO.class);
    }

    public static void validate(List<Long> inputs, List<MesInputReplacementVO> rows,
                                Function<String, MesMdItemDO> lookup) {
        if (rows == null || rows.isEmpty()) return;
        var available = new HashSet<>(inputs.stream().map(String::valueOf).toList());
        var seen = new HashSet<List<String>>();
        var switches = new HashMap<List<String>, Boolean>();
        for (var row : rows) {
            if (row == null || row.getInputIds() == null || row.getInputIds().isEmpty()
                    || !available.containsAll(row.getInputIds())
                    || new HashSet<>(row.getInputIds()).size() != row.getInputIds().size()) {
                throw invalidParamException("请选择当前工序的原输入物料");
            }
            var product = requireItem(row.getProductCode(), lookup);
            var actual = requireItem(row.getMaterialCode(), lookup);
            row.setProductCode(product.getCode());
            row.setMaterialCode(actual.getCode());
            row.setPlan(Objects.toString(row.getPlan(), "").trim());
            row.setUnit(Objects.toString(row.getUnit(), "").trim());
            if (row.getQuantity() != null && (row.getQuantity().signum() <= 0 || row.getUnit().isEmpty())) {
                throw invalidParamException("填写每套用量时，请提供正数和对应单位");
            }
            for (String id : row.getInputIds()) {
                var previous = switches.putIfAbsent(List.of(row.getProductCode(), id, row.getPlan()), groupEnabled(row));
                if (previous != null && previous != groupEnabled(row)) {
                    throw invalidParamException("同一组配套物料必须一起启用或停用");
                }
                if (!seen.add(List.of(row.getProductCode(), id, row.getPlan(), row.getMaterialCode()))) {
                    throw invalidParamException("同一方案重复指定了相同的替换物料：{}", row.getMaterialCode());
                }
            }
        }
    }

    private static MesMdItemDO requireItem(String code, Function<String, MesMdItemDO> lookup) {
        if (code == null || code.isBlank()) throw invalidParamException("请选择适用产品和实际物料");
        var item = lookup.apply(code.trim());
        if (item == null || !code.trim().equals(item.getCode())) {
            throw invalidParamException("物料主档中找不到编码：{}", code);
        }
        return item;
    }

    public static List<MesInputReplacementVO> activeRows(JSONObject configs, JSONObject process) {
        if (!process.containsKey(KEY) || !enabled(configs)) return List.of();
        return read(process).stream().filter(InputReplacements::groupEnabled).toList();
    }

    public static void freeze(List<MesInputReplacementVO> candidates, JSONObject order, String productCode) {
        var rows = candidates.stream().filter(r -> groupEnabled(r) && r.getProductCode().equals(productCode)).toList();
        if (!rows.isEmpty()) order.put(KEY, JSON.toJSON(rows));
    }

    private static final String CONFLICTS = "ambiguousReplacementCodes";

    private static final String PLANNED = "plannedReplacementCodes";

    public static void freezePlan(JSONObject snapshot,
            List<cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO> list,
            Long workOrderId) {
        var candidates = new HashSet<String>();
        read(snapshot).forEach(row -> candidates.add(row.getMaterialCode()));
        var planned = list.stream().filter(row -> Objects.equals(workOrderId, row.getWorkOrderId())
                        && row.getRequiredQuantity() != null && row.getRequiredQuantity().signum() > 0
                        && row.getChildMaterialCode() != null)
                .map(row -> row.getChildMaterialCode().trim()).filter(candidates::contains).distinct().sorted().toList();
        if (!planned.isEmpty()) snapshot.put(PLANNED, JSON.toJSON(planned));
    }

    public record Frozen(List<MesInputReplacementVO> rows, Set<String> conflicts, Set<String> planned,
                         Long routeProcessId) {
        public Match resolve(Long inputId, Set<String> codes) {
            if (planned.isEmpty()) return match(rows, inputId, codes, conflicts);
            var present = new HashSet<>(planned);
            present.addAll(codes);
            return match(rows, inputId, present, conflicts);
        }
        public boolean applies(Long inputId) {
            return rows.stream().anyMatch(row -> row.getInputIds().contains(inputId.toString()));
        }
    }

    public static Frozen frozen(JSONObject config) {
        return new Frozen(read(config), codes(config, CONFLICTS), codes(config, PLANNED), config.getLong("routeProcessId"));
    }

    private static Set<String> codes(JSONObject config, String field) {
        var values = config.getJSONArray(field);
        return values == null ? Set.of() : Set.copyOf(values.toJavaList(String.class));
    }

    public static void freezeConflicts(List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
                                       Function<List<Long>,List<MesMdItemDO>> lookup) {
        if (snapshots.stream().noneMatch(s -> s.getProductionConfigSnapshotJson() != null
                && s.getProductionConfigSnapshotJson().contains("\"" + KEY + "\""))) return;
        Map<Long,List<MesInputReplacementVO>> rules = new LinkedHashMap<>();
        Map<Long,Set<String>> effective = new LinkedHashMap<>();
        var ids = new LinkedHashSet<Long>();
        for (var snapshot : snapshots) {
            var config = JSON.parseObject(snapshot.getProductionConfigSnapshotJson());
            var inputs = config.getJSONArray("inputMaterialIds");
            rules.put(snapshot.getRouteProcessId(), read(config));
            effective.put(snapshot.getRouteProcessId(), new HashSet<>(inputs.toJavaList(String.class)));
            var scoped = frozen(config);
            for (Long id : inputs.toJavaList(Long.class)) {
                if (!scoped.applies(id)) ids.add(id);
            }
        }
        var direct = new HashSet<String>();
        if (!ids.isEmpty()) lookup.apply(List.copyOf(ids)).forEach(item -> direct.add(item.getCode()));
        var conflicts = ambiguous(rules, effective, direct);
        if (conflicts.isEmpty()) return;
        for (var snapshot : snapshots) {
            var relevant = rules.get(snapshot.getRouteProcessId()).stream().map(MesInputReplacementVO::getMaterialCode)
                    .filter(conflicts::contains).distinct().sorted().toList();
            if (relevant.isEmpty()) continue;
            var config = JSON.parseObject(snapshot.getProductionConfigSnapshotJson(), com.alibaba.fastjson.parser.Feature.OrderedField);
            config.put(CONFLICTS, relevant);
            var json = JSON.toJSONString(config);
            snapshot.setProductionConfigSnapshotJson(json).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(json));
        }
    }

    public record Match(List<MesInputReplacementVO> lines, String warning) {
        public List<String> codes() {
            return lines.stream().map(MesInputReplacementVO::getMaterialCode).distinct().toList();
        }
        public boolean complete(Set<String> issued) {
            return warning == null && !lines.isEmpty() && issued.containsAll(codes());
        }
    }

    /** 同一方案内各行配套。不同方案同时命中时只能报告冲突，不按行序选。 */
    public static Match match(List<MesInputReplacementVO> rows, Long input, Set<String> present,
                              Set<String> ambiguous) {
        var plans = new LinkedHashMap<String,List<MesInputReplacementVO>>();
        for (var row : rows) {
            if (row.getInputIds().contains(input.toString())) {
                plans.computeIfAbsent(row.getPlan(), ignored -> new ArrayList<>()).add(row);
            }
        }
        if (plans.isEmpty()) return new Match(List.of(), null);
        var hits = plans.values().stream().filter(lines -> lines.stream()
                .anyMatch(row -> present.contains(row.getMaterialCode()))).toList();
        if (hits.size() > 1) return new Match(List.of(), "多套替换方案同时命中，待核对");
        if (hits.isEmpty() && plans.size() > 1) return new Match(List.of(), "替换方案待核对");
        var lines = hits.isEmpty() ? plans.values().iterator().next() : hits.get(0);
        var conflicts = lines.stream().map(MesInputReplacementVO::getMaterialCode).filter(ambiguous::contains).toList();
        if (!conflicts.isEmpty()) return new Match(List.of(), "物料 " + String.join("、", conflicts) + " 去向待核对");
        return new Match(List.copyOf(lines), null);
    }

    /** 同一原行只有一个去向。显式共享的一行可同时供本工序多个输入引用。 */
    public static Set<String> ambiguous(Map<Long,List<MesInputReplacementVO>> byProcess,
                                        Map<Long,Set<String>> effective, Set<String> directInputs) {
        Map<String, List<Object>> owners = new HashMap<>();
        var conflicts = new HashSet<String>();
        byProcess.forEach((process, rows) -> {
            var selected = effective.get(process);
            for (var row : rows) {
                var ids = row.getInputIds().stream().filter(selected::contains).sorted().toList();
                if (ids.isEmpty()) continue;
                var code = row.getMaterialCode();
                List<Object> owner = List.of(process, ids);
                var previous = owners.putIfAbsent(code, owner);
                if ((previous != null && !owner.equals(previous)) || directInputs.contains(code)) conflicts.add(code);
            }
        });
        return conflicts;
    }
}
