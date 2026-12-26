package cn.iocoder.yudao.module.mes.service.pro.routecheck;

import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.InspectionItem;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.InspectionProcess;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.Check;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.Source;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordReader.compact;

/** 一次检查的临时结果。只允许执行本次由服务端重新计算出的变更，不接收页面拼出的快照。 */
public final class RouteRecordComparison {
    public record Selection(int id, String direction, BigDecimal factor) {}
    public record Row(int id, String category, String process, String field, String status, String location,
                      String original, String document, String current, String reason, String action) {}
    private final List<Row> rows = new ArrayList<>();
    private final Map<Integer, Consumer<Selection>> changes = new HashMap<>();
    private final Set<String> changedSections = new LinkedHashSet<>();
    List<Row> rows() { return List.copyOf(rows); }

    void add(String type, String process, String field, String status, Source source,
             String value, String system, String reason) {
        offer(type, process, field, status, source, value, system, reason, "", null);
    }

    void offer(String type, String process, String field, String status, Source source,
               String value, String system, String reason, String action, Consumer<Selection> effect) {
        int id = rows.size() + 1;
        rows.add(new Row(id, type, process, field, status, source == null ? "文件无此项" : source.location(),
                source == null ? "" : source.text(), value, system, reason, action));
        if (effect != null) changes.put(id, effect);
    }

    Set<String> apply(List<Selection> selections) {
        if (selections == null || selections.isEmpty()) throw invalidParamException("请至少选择一项明确的变更");
        Map<Integer, Selection> byId = new HashMap<>();
        for (var selected : selections) {
            if (selected == null || !changes.containsKey(selected.id()) || byId.put(selected.id(), selected) != null) {
                throw invalidParamException("所选差异无效、重复或需人工确认，请重新检查");
            }
        }
        for (Row row : rows) {
            if (!byId.containsKey(row.id)) continue;
            changes.get(row.id).accept(byId.get(row.id));
            changedSections.add(switch (row.category) {
                case "检验项目" -> "qa";
                case "物料" -> "batchUseConfigs";
                case "关键标记" -> "flowGraph";
                default -> throw invalidParamException("不能直接应用：" + row.category);
            });
        }
        return Set.copyOf(changedSections);
    }

    private static String key(String p, String item) { return compact(p) + "\n" + compact(item); }
    private static String display(List<String> types, Integer quantity, String tool) {
        return String.join("、", types.stream().map(v -> switch (v) {
            case "FIRST" -> "首检" + (quantity == null ? "（缺少数量）" : quantity + "支");
            case "PATROL" -> "抽检";
            case "FINAL" -> "末检";
            default -> v;
        }).toList()) + "；" + Objects.toString(tool, "");
    }

    /** 只标出两份原件都明确列出的子项目次序冲突；不把自检方法变成 QA 标准。 */
    void compareFileOrder(List<RouteRecordReader.Step> steps, List<Check> checks) {
        for (var step : steps) for (Source instruction : step.instructions()) {
            String process = compact(step.name()).replaceFirst("工序$", "");
            String raw = compact(instruction.text());
            Map<String, Integer> offsets = new LinkedHashMap<>();
            List<String> positions = new ArrayList<>();
            for (Check check : checks) {
                if (!process.equals(compact(check.process()))) continue;
                String name = compact(check.name()).replaceFirst("^.*/", "");
                int offset = raw.indexOf(name + ":");
                if (offset < 0 || offsets.containsKey(name)) continue;
                offsets.put(name, offset);
                positions.add(check.source().location());
            }
            var sorted = offsets.keySet().stream().sorted(Comparator.comparing(offsets::get)).toList();
            if (!sorted.equals(new ArrayList<>(offsets.keySet()))) {
                add("检验顺序", step.name(), "生产自检 / 检验记录", "冲突", instruction,
                        String.join(" → ", sorted), "检验记录：" + String.join(" → ", offsets.keySet()),
                        "两个文件的列出顺序不同，请确认适用顺序。检验记录：" + String.join("、", positions));
            }
        }
    }

    void compareQa(List<Check> checks, MesQaInspectionRegulationSaveReqVO request) {
        List<InspectionProcess> processes = request.getProcesses();
        if (processes == null) throw invalidParamException("所选规程缺少工序快照");
        processes.sort(Comparator.comparing(InspectionProcess::getSort));
        Map<String, List<InspectionItem>> system = new LinkedHashMap<>();
        for (var process : processes) {
            process.getItems().sort(Comparator.comparing(InspectionItem::getItemSort));
            for (var item : process.getItems()) system.computeIfAbsent(key(process.getProcessName(), item.getItemName()),
                    k -> new ArrayList<>()).add(item);
        }
        var file = checks.stream().collect(Collectors.groupingBy(c -> key(c.process(), c.name()), LinkedHashMap::new, Collectors.toList()));
        var order = new ArrayList<>(file.keySet());
        var common = order.stream().filter(k -> system.containsKey(k) && system.get(k).size() == 1 && file.get(k).size() == 1).toList();
        var ordered = system.keySet().stream().filter(common::contains).toList();
        for (Check c : checks) {
            String key = key(c.process(), c.name());
            var existing = system.getOrDefault(key, List.of());
            var groups = processes.stream().filter(p -> compact(p.getProcessName()).equals(compact(c.process()))).toList();
            String wanted = display(c.types(), c.first(), c.tool());
            if (existing.size() > 1 || file.get(key).size() > 1 || groups.size() > 1) {
                add("检验项目", c.process(), c.name(), "冲突", c.source(), wanted, existing.size() + "项", "工序或项目重名，无法唯一定位");
            } else if (existing.isEmpty()) {
                if (c.types().contains("FINAL")) {
                    add("检验项目", c.process(), c.name(), "冲突", c.source(), wanted, "", "末检适用性需按整个工序核对");
                } else {
                    offer("检验项目", c.process(), c.name(), "新增", c.source(), wanted, "",
                            "仅写入原件列明的项目、检验类型、首检数量和器具原文。自动生成内部编码，标准等留空待补。",
                            "QA_ADD", ignored -> insert(processes, c, order));
                }
            } else {
                var old = existing.get(0);
                if (common.indexOf(key) != ordered.indexOf(key)) {
                    add("检验顺序", c.process(), c.name(), "修改", c.source(), "共同项目第" + (common.indexOf(key) + 1) + "项",
                            "共同项目第" + (ordered.indexOf(key) + 1) + "项", "只比较双方已有项目的相对顺序，请在检验规程中调整");
                }
                var types = old.getApplicableInspectionTypes();
                String current = display(types, old.getFirstInspectionQuantity(), old.getInspectionTool());
                boolean toolMatches = compact(old.getInspectionTool()).replaceFirst(":$", "").equals(compact(c.tool()));
                boolean sameTypes = new HashSet<>(types).equals(new HashSet<>(c.types()));
                boolean firstMatches = Objects.equals(c.first(), old.getFirstInspectionQuantity());
                if (sameTypes && toolMatches && !firstMatches && c.first() != null) {
                    offer("检验项目", c.process(), c.name(), "修改", c.source(), wanted, current,
                            "只修改首检数量，不更改抽样方案原文或接受标准，请提交前复核。", "QA_FIRST", ignored -> old.setFirstInspectionQuantity(c.first()));
                } else {
                    boolean same = toolMatches && sameTypes && firstMatches;
                    add("检验项目", c.process(), c.name(), same ? "一致" : "修改", c.source(), wanted, current,
                            same ? "只核对记录表可见字段，不代表标准已批准" : "涉及抽样或器具绑定，请在规程中核定");
                }
                if (compact(old.getStandardText()).isEmpty() || compact(old.getInspectionMethod()).isEmpty()) {
                    add("规程完整性", c.process(), c.name(), "冲突", c.source(), "记录表不能代替规程",
                            "缺少" + (compact(old.getStandardText()).isEmpty() ? "接受标准 " : "")
                                    + (compact(old.getInspectionMethod()).isEmpty() ? "检验方法" : ""), "请补充批准依据");
                }
            }
        }
        for (var p : processes) for (var item : p.getItems()) {
            String k = key(p.getProcessName(), item.getItemName());
            if (file.containsKey(k)) continue;
            String current = display(item.getApplicableInspectionTypes(), item.getFirstInspectionQuantity(), item.getInspectionTool());
            if (system.get(k).size() > 1) {
                add("检验项目", p.getProcessName(), item.getItemName(), "冲突", null, "", current, "系统同名项目不唯一");
            } else {
                offer("检验项目", p.getProcessName(), item.getItemName(), "删除", null, "", current,
                        "仅在确认文件覆盖全部项目后勾选；删除最后一项会移除空检验工序。", "QA_REMOVE", ignored -> {
                            p.getItems().remove(item);
                            if (p.getItems().isEmpty()) processes.remove(p);
                            renumber(processes);
                        });
            }
        }
    }

    private static void insert(List<InspectionProcess> processes, Check check, List<String> order) {
        var p = processes.stream().filter(g -> compact(g.getProcessName()).equals(compact(check.process()))).findFirst().orElse(null);
        int rank = order.indexOf(key(check.process(), check.name()));
        if (p == null) {
            p = new InspectionProcess();
            p.setProcessCode("PQC-P-" + UUID.randomUUID());
            p.setProcessName(check.process());
            p.setItems(new ArrayList<>());
            int index = 0;
            while (index < processes.size()) {
                var group = processes.get(index);
                if (group.getItems().stream().anyMatch(i -> order.indexOf(key(group.getProcessName(), i.getItemName())) > rank)) break;
                index++;
            }
            processes.add(index, p);
        }
        InspectionItem item = new InspectionItem();
        item.setItemCode("PQC-" + UUID.randomUUID());
        item.setItemName(check.name());
        item.setApplicableInspectionTypes(check.types());
        item.setFirstInspectionQuantity(check.first());
        item.setInspectionTool(check.tool().isBlank() ? null : check.tool());
        item.setSourceOriginalItem(check.process() + " / " + check.name());
        item.setSourceOriginalExcerpt(check.source().text());
        item.setSourceNote("检验记录 " + check.source().location());
        int pos = 0;
        while (pos < p.getItems().size() && order.indexOf(key(check.process(), p.getItems().get(pos).getItemName())) < rank) pos++;
        p.getItems().add(pos, item);
        renumber(processes);
    }

    private static void renumber(List<InspectionProcess> processes) {
        for (int p = 0; p < processes.size(); p++) {
            var group = processes.get(p);
            group.setSort(p + 1);
            for (int i = 0; i < group.getItems().size(); i++) group.getItems().get(i).setItemSort(i + 1);
        }
    }
}
