package cn.iocoder.yudao.module.mes.service.pro.routecheck;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService.Identity;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.*;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.compact;

/** 只比较所选版本的配置，禁止用当前工艺库回填历史参数，禁止按物料名称猜编码。 */
final class RouteSnapshotComparison {
    private final RouteRecordComparison result;
    private final Map<Long, Identity> devices;
    private final Map<Long, MesMdItemDO> materials;
    private final Map<String, List<MesMdItemDO>> candidates;

    RouteSnapshotComparison(RouteRecordComparison result, Map<Long, Identity> devices,
                            List<MesMdItemDO> materials, List<MesMdItemDO> candidates) {
        this.result = result;
        this.devices = devices;
        this.materials = materials.stream().collect(Collectors.toMap(MesMdItemDO::getId, i -> i));
        this.candidates = candidates.stream().collect(Collectors.groupingBy(MesMdItemDO::getCode));
    }

    static List<JSONObject> entries(JSONObject container, String key) {
        if (!(container.get(key) instanceof JSONArray array)) throw invalidParamException("路线快照缺少列表：" + key);
        List<JSONObject> list = new ArrayList<>();
        for (var row : array) {
            if (!(row instanceof JSONObject obj)) throw invalidParamException("路线配置格式错误：" + key);
            list.add(obj);
        }
        return list;
    }

    static Set<Long> materialIds(JSONObject configs) {
        Set<Long> ids = new LinkedHashSet<>();
        for (var row : entries(configs, "batchUseConfigs")) for (String key : List.of("inputMaterialIds", "outputMaterialIds")) {
            if (row.get(key) != null) ids.addAll(row.getJSONArray(key).toJavaList(Long.class));
        }
        return ids;
    }

    static Long nodeId(JSONObject node) {
        return node.get("routeProcessId") == null ? node.getLong("clientRouteProcessId") : node.getLong("routeProcessId");
    }

    private static Map<Long, JSONObject> index(JSONObject configs, String key) {
        Map<Long, JSONObject> map = new LinkedHashMap<>();
        for (var row : entries(configs, key)) {
            Long id = nodeId(row);
            if (id == null || map.put(id, row) != null) throw invalidParamException(key + " 中工序编号缺失或重复");
        }
        return map;
    }

    void compare(JSONObject configs, Production records) {
        var steps = records.steps();
        var header = records.summary();
        Set<String> detail = steps.stream().flatMap(s -> s.materials().keySet().stream()).collect(Collectors.toSet());
        header.forEach((code, origin) -> {
            if (!detail.contains(code)) result.add("物料汇总", "汇总表", code, "冲突", origin, code, "工序表未列出",
                    "文件内部不一致：请核对汇总编码与工序用料，不按名称自动替换");
        });
        JSONObject graph = configs.getJSONObject("flowGraph");
        if (graph == null) throw invalidParamException("路线缺少工序图");
        var batch = index(configs, "batchUseConfigs");
        var production = index(configs, "productionProcessConfigs");
        var nodes = new ArrayList<>(index(graph, "nodes").values());
        if (nodes.stream().anyMatch(n -> n.getInteger("sort") == null || compact(n.getString("processName")).isBlank())) {
            throw invalidParamException("路线缺少工序名称或排序");
        }
        nodes.sort(Comparator.comparing(n -> n.getInteger("sort")));
        var byName = nodes.stream().collect(Collectors.groupingBy(n -> compact(n.getString("processName"))));
        var file = steps.stream().collect(Collectors.groupingBy(s -> compact(s.name())));
        for (int i = 0; i < steps.size(); i++) {
            var step = steps.get(i);
            String name = compact(step.name());
            var matches = byName.getOrDefault(name, List.of());
            if (file.get(name).size() != 1 || matches.size() > 1) {
                result.add("工序", step.name(), "名称", "冲突", step.title(), step.name(), matches.size() + "项", "重名工序须人工定位");
                continue;
            }
            if (matches.isEmpty()) {
                result.add("工序", step.name(), "名称", "新增", step.title(), step.name(), "", "须在路线编辑器选择工序主档并核定连线");
                continue;
            }
            var node = matches.get(0);
            String existing = node.getString("processName");
            result.add("工序", step.name(), "名称", step.name().equals(existing) ? "一致" : "修改", step.title(), step.name(), existing, "");
            int sort = node.getIntValue("sort");
            boolean ordered = i + 1 == sort && nodes.indexOf(node) == i;
            result.add("顺序", step.name(), "序号", ordered ? "一致" : "修改", step.title(), "第" + (i + 1) + "道", "第" + sort + "道",
                    ordered ? "" : "请在流程图核定前后依赖，不自动改线");
            Boolean wasKey = node.getBoolean("keyFlag");
            String before = mark(wasKey), after = mark(step.keyFlag());
            if (step.keyFlag() == null) {
                result.add("关键标记", step.name(), "关键/特殊", "冲突", step.title(), after, before, "原件标记缺失或同时勾选");
            } else if (!step.keyFlag().equals(wasKey)) {
                result.offer("关键标记", step.name(), "关键/特殊", "修改", step.title(), after, before, "仅更改关键标记", "KEY",
                        ignored -> node.put("keyFlag", step.keyFlag()));
            } else result.add("关键标记", step.name(), "关键/特殊", "一致", step.title(), after, before, "");
            var id = nodeId(node);
            compareMaterials(step, batch.get(id), header);
            compareProduction(step, production.get(id));
        }
        for (var node : nodes) {
            String name = node.getString("processName");
            if (!file.containsKey(compact(name))) result.add("工序", name, "名称", "删除", null, "", name, "需核定上下游依赖及工序绑定");
        }
        compareLinks(graph, nodes, steps);
    }

    private static String mark(Boolean key) { return key == null ? "未明确" : key ? "关键" : "非关键"; }

    private static String endpoint(JSONObject edge, String sortKey, String idKey, List<JSONObject> nodes) {
        var sort = edge.getInteger(sortKey);
        var id = edge.getLong(idKey);
        var found = nodes.stream().filter(n -> sort != null ? sort.equals(n.getInteger("sort")) : nodeId(n).equals(id)).toList();
        if (found.size() != 1) throw invalidParamException("连线无法定位到唯一工序，请先核对流程图");
        return found.get(0).getString("processName");
    }

    private void compareLinks(JSONObject graph, List<JSONObject> nodes, List<Step> steps) {
        var actual = new ArrayList<String>();
        for (var edge : entries(graph, "edges")) actual.add(endpoint(edge, "sourceSort", "sourceRouteProcessId", nodes)
                + " → " + endpoint(edge, "targetSort", "targetRouteProcessId", nodes));
        for (var edge : entries(graph, "boundaryEdges")) {
            String n = endpoint(edge, "routeProcessSort", "routeProcessId", nodes);
            actual.add(switch (edge.getString("boundaryType")) {
                case "START" -> "开始 → " + n;
                case "END" -> n + " → 结束";
                default -> throw invalidParamException("首尾连线类型不明确");
            });
        }
        for (int i = 0; i <= steps.size(); i++) {
            String from = i == 0 ? "开始" : steps.get(i - 1).name();
            String to = i == steps.size() ? "结束" : steps.get(i).name();
            String expected = from + " → " + to;
            boolean present = actual.remove(expected);
            result.add("连线", from, "文件相邻顺序", present ? "一致" : "冲突", steps.get(Math.min(i, steps.size() - 1)).title(),
                    expected, present ? expected : "", present ? "" : "表序不等于工艺依赖，请人工核对");
        }
        for (String line : actual) result.add("连线", "流程图", "非相邻连线", "冲突", null, "", line, "请核对并行或分支工艺");
    }

    private void compareMaterials(Step step, JSONObject batch, Map<String, Source> header) {
        if (batch == null) {
            result.add("物料", step.name(), "工序配置", "冲突", step.title(), String.join("、", step.materials().keySet()), "", "未配置批记录工序");
            return;
        }
        boolean grouped = MesRouteMaterialGroups.configured(batch) || !MesOutputCompletionRule.ALL.equals(MesOutputCompletionRule.mode(batch));
        Map<String, List<String>> uses = new LinkedHashMap<>();
        for (String key : List.of("inputMaterialIds", "outputMaterialIds")) {
            if (batch.get(key) == null) continue;
            for (Long id : batch.getJSONArray(key).toJavaList(Long.class)) {
                var master = materials.get(id);
                if (master == null || compact(master.getCode()).isBlank()) {
                    result.add("物料", step.name(), "编码", "冲突", null, "", "ID " + id, "主档或编码缺失");
                    continue;
                }
                String code = master.getCode();
                uses.computeIfAbsent(code, k -> new ArrayList<>()).add(key.startsWith("input") ? "输入" : "输出");
            }
        }
        for (var entry : step.materials().entrySet()) {
            String code = entry.getKey();
            var source = entry.getValue();
            var sides = uses.remove(code);
            var masters = candidates.getOrDefault(code, List.of());
            if (!header.isEmpty() && !header.containsKey(code)) {
                result.add("物料", step.name(), code, "冲突", source, code,
                        sides == null ? "" : String.join("及", sides) + " " + code, "汇总表未列此编码，请核定是否属于汇总范围");
            } else if (sides != null) {
                result.add("物料", step.name(), code, "一致", source, code, String.join("及", sides) + " " + code,
                        grouped ? "仅编码对应；配置有选用规则，需按订单核对" : "仅比对同工序编码");
            } else if (masters.size() != 1 || !CommonStatusEnum.isEnable(masters.get(0).getStatus())) {
                result.add("物料", step.name(), code, "冲突", source, code, "", "找不到唯一启用的物料主档");
            } else if (grouped || source.text().contains("□") || !Boolean.TRUE.equals(batch.getBoolean("enabled"))) {
                result.add("物料", step.name(), code, "新增", source, code, "", "涉及候选选项、分组或未启用的工序，请在物料分组中核定");
            } else {
                var master = masters.get(0);
                result.offer("物料", step.name(), code, "新增", source, code, master.getName(),
                        "确认属于必需物料后指定方向；输出必须填写系数", "MATERIAL_ADD", selection -> {
                            if (!"INPUT".equals(selection.direction()) && !"OUTPUT".equals(selection.direction()))
                                throw invalidParamException("请明确物料方向：" + code);
                            boolean output = "OUTPUT".equals(selection.direction());
                            String key = output ? "outputMaterialIds" : "inputMaterialIds";
                            if (batch.get(key) == null) batch.put(key, new JSONArray());
                            batch.getJSONArray(key).add(master.getId());
                            if (output) {
                                if (selection.factor() == null || selection.factor().signum() <= 0 || selection.factor().scale() > 6)
                                    throw invalidParamException("请填写有效输出系数：" + code);
                                if (batch.get("outputMaterialQuantityFactors") == null) batch.put("outputMaterialQuantityFactors", new JSONObject());
                                batch.getJSONObject("outputMaterialQuantityFactors").put(master.getId().toString(), selection.factor());
                            }
                        });
            }
        }
        uses.forEach((code, sides) -> result.add("物料", step.name(), code, "删除", null, "", String.join("及", sides) + " " + code,
                "记录未列出该编码，删除前请核对清单、流转和产出规则"));
    }

    private void compareProduction(Step step, JSONObject config) {
        if (config == null) {
            result.add("设备", step.name(), "生产配置", "冲突", step.title(), String.join("、", step.devices().keySet()), "", "缺少工序生产快照，无法检查设备和参数");
            return;
        }
        Set<String> used = new LinkedHashSet<>();
        for (var group : entries(config, "deviceSelectionGroups")) {
            for (Long id : group.getJSONArray("deviceIds").toJavaList(Long.class)) used.add(devices.get(id).deviceCode());
        }
        for (var item : step.devices().entrySet()) {
            boolean found = used.remove(item.getKey());
            result.add("设备", step.name(), item.getKey(), found ? "一致" : "新增", item.getValue(), item.getKey(), found ? item.getKey() : "",
                    found ? "仅比对设备编码" : "请核对台账、设备组和参数绑定");
        }
        for (String code : used) result.add("设备", step.name(), code, "删除", null, "", code, "请核对设备关联的工艺参数");
        Set<Parameter> matched = new HashSet<>();
        for (var rule : entries(config, "parameterRules")) {
            Identity device = devices.get(rule.getLong("deviceId"));
            if (device == null) throw invalidParamException(step.name() + "的参数未绑定版本设备");
            String name = rule.getString("parameterName"), code = device.deviceCode();
            var options = step.parameters().stream().filter(p -> compact(p.name()).equalsIgnoreCase(compact(name))
                    && (p.devices().isEmpty() || p.devices().contains(code))).toList();
            matched.addAll(options);
            var source = options.isEmpty() ? step.title() : options.get(0).source();
            String wanted = options.stream().map(Parameter::value).distinct().collect(Collectors.joining("；"));
            String status = "冲突", reason;
            if (!step.devices().containsKey(code)) reason = "文件工序没有该设备";
            else if (options.isEmpty()) reason = "文件中没有同名同设备参数，不能按近似名称推断";
            else if (options.size() != 1) reason = "候选档位不唯一，请按设备和型号核对";
            else {
                var verdict = parameterVerdict(options.get(0), rule);
                status = verdict[0];
                reason = verdict[1];
            }
            result.add("参数", step.name(), code + " · " + name, status, source, wanted, describeParameter(rule), reason);
        }
        for (var p : step.parameters()) if (!matched.contains(p)) {
            result.add("参数", step.name(), p.name(), "新增", p.source(), p.value(), "", "未找到对应设备参数，请在工艺库中核定");
        }
    }

    private static String describeParameter(JSONObject rule) {
        StringJoiner summary = new StringJoiner("；");
        var labels = List.of("标准", "单位", "下限", "上限", "目标", "校验", "适用区间");
        int i = 0;
        for (String k : List.of("standardText", "unit", "lowerLimit", "upperLimit", "defaultValue", "validationMode", "ranges")) {
            if (rule.get(k) != null) summary.add(labels.get(i) + "：" + rule.getString(k));
            i++;
        }
        return summary.toString();
    }

    private static final Pattern NUMBER = Pattern.compile("^(-?\\d+(?:\\.\\d+)?)(?:([-~±])(-?\\d+(?:\\.\\d+)?))?([^0-9]*)$");
    static String[] parameterVerdict(Parameter p, JSONObject rule) {
        String value = compact(p.value());
        String mode = rule.getString("validationMode");
        if (p.reference() && "REQUIRED".equals(mode)) return new String[]{"冲突", "原文是参考值，系统强制校验"};
        if (rule.get("ranges") != null && entries(rule, "ranges").stream().anyMatch(i -> i.get("productSpecification") != null))
            return new String[]{"冲突", "系统按型号区分，需人工核实文件适用型号"};
        if (value.contains("(") || (p.devices().size() > 1 && value.lastIndexOf('□') > 0))
            return new String[]{"冲突", "设备与档位未一一对应"};
        String[] parts = value.replaceFirst("^□", "").split("[□或、]", -1);
        List<String> wanted = new ArrayList<>();
        for (String part : parts) {
            var m = NUMBER.matcher(part);
            if (!m.matches()) {
                if (parts.length == 1 && rule.get("ranges") == null && Set.of("TEXT_STANDARD", "SELECT", "BOOLEAN").contains(rule.getString("valueType")))
                    return new String[]{value.equals(compact(rule.getString("standardText"))) ? "一致" : "修改", "仅比较文字标准"};
                return new String[]{"冲突", "原文不是明确的数值区间，请核对"};
            }
            if (!m.group(4).isEmpty() && !m.group(4).equalsIgnoreCase(compact(rule.getString("unit"))))
                return new String[]{"冲突", "单位不同或未明确"};
            BigDecimal low = new BigDecimal(m.group(1)), high = low;
            if (m.group(2) != null) {
                high = new BigDecimal(m.group(3));
                if (m.group(2).equals("±")) { var delta = high; high = low.add(delta); low = low.subtract(delta); }
            }
            wanted.add(interval(low, high));
        }
        List<String> actual = new ArrayList<>();
        if (rule.get("ranges") != null) {
            for (var range : entries(rule, "ranges")) actual.add(interval(range.getBigDecimal("lowerLimit"), range.getBigDecimal("upperLimit")));
        } else if (rule.get("lowerLimit") != null && rule.get("upperLimit") != null) {
            actual.add(interval(rule.getBigDecimal("lowerLimit"), rule.getBigDecimal("upperLimit")));
        } else return new String[]{"冲突", "仅有目标或单边限制，不能认定为文件固定值"};
        Collections.sort(wanted);
        Collections.sort(actual);
        if (!actual.equals(wanted)) return new String[]{"修改", "区间不同（分段独立比较）"};
        if (!p.reference() && "REFERENCE".equals(mode)) return new String[]{"冲突", "系统仅作提示，文件未标为参考值"};
        return new String[]{"一致", "数值区间对应，校验方式见系统值"};
    }

    private static String interval(BigDecimal lower, BigDecimal upper) {
        return lower.stripTrailingZeros().toPlainString() + "~" + upper.stripTrailingZeros().toPlainString();
    }
}
