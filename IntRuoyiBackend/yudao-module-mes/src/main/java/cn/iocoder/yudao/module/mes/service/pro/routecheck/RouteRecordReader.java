package cn.iocoder.yudao.module.mes.service.pro.routecheck;

import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordDocParser;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordParsedCell;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordParsedTable;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 读取记录表的明示数据。空白“实际”栏、生产自检说明和 QA 接受标准不是同一类数据。 */
@Component
@RequiredArgsConstructor
public class RouteRecordReader {
    private final MesProBatchRecordDocParser word;
    private static final Pattern MATERIAL = Pattern.compile("(?<![A-Z0-9.])[A-Z]+\\d{2,}(?:\\.\\d+){2,}(?![A-Z0-9.])");
    private static final Pattern DEVICE = Pattern.compile("(?<![A-Z0-9.])[A-Z]{1,3}\\d{5,}(?![A-Z0-9.])");
    private static final Pattern BASIS = Pattern.compile("(?:PP|PQC)-[A-Za-z0-9_-]+-\\d+");
    private static final Set<String> SAMPLE = Set.of("首检", "抽检", "巡检", "末检");

    record Source(String location, String text) {}
    record Production(List<Step> steps, Map<String, Source> summary) {}
    record Parameter(String name, String value, Set<String> devices, boolean reference, Source source) {}
    record Step(String name, Boolean keyFlag, Source title, Map<String, Source> materials,
                Map<String, Source> devices, List<Parameter> parameters, List<Source> instructions) {}
    record Check(String process, String name, List<String> types, Integer first, String tool, Source source) {}

    static String compact(String raw) {
        return Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFKC).replaceAll("\\s+", "");
    }

    private static String text(List<MesProBatchRecordParsedCell> row) {
        return row.stream().map(MesProBatchRecordParsedCell::getText).filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining(" | "));
    }

    private static String location(MesProBatchRecordParsedTable table, int row) {
        return "表" + table.getSourceTopLevelTableIndex() + "·分表" + table.getSourceSplitIndex() + "·第" + (row + 1) + "行";
    }

    private static Set<String> codes(String value, Pattern pattern) {
        return pattern.matcher(value).results().map(m -> m.group()).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static void requireBasis(MesProBatchRecordParsedTable table, String prefix, String project) {
        var basis = table.getRows().stream().map(RouteRecordReader::text).flatMap(t -> codes(t, BASIS).stream())
                .filter(code -> code.startsWith(prefix + "-")).collect(Collectors.toSet());
        if (basis.isEmpty() || basis.stream().anyMatch(code -> !code.matches(Pattern.quote(prefix + "-" + project) + "-\\d+(?:-\\d+)*"))) {
            throw invalidParamException(location(table, 0) + "：记录正文依据 " + basis + " 缺失或与项目 " + project + " 不符");
        }
    }

    Production production(byte[] bytes, String fileName, String project) {
        List<Step> steps = new ArrayList<>();
        Map<String, Source> summary = new LinkedHashMap<>();
        for (var table : word.parseWord(bytes, fileName)) {
            String title = table.getTableTitle();
            if (title == null || !title.endsWith("生产记录")) {
                for (int r = 0; r < table.getRows().size(); r++) {
                    String row = text(table.getRows().get(r));
                    if (row.contains("工序生产记录") || row.contains("生产操作及自检记录"))
                        throw invalidParamException(location(table, r) + "：工序标题未识别，不能跳过该表");
                    Source origin = new Source(location(table, r), row);
                    codes(row, MATERIAL).forEach(code -> summary.putIfAbsent(code, origin));
                }
                continue;
            }
            requireBasis(table, "PP", project);
            var rows = table.getRows();
            String head = text(rows.get(0));
            boolean key = compact(head).matches(".*[☑✓✔√■]关键.*");
            boolean ordinary = compact(head).matches(".*[☑✓✔√■]非关键.*");
            Boolean flag = key == ordinary ? null : Boolean.valueOf(key);
            Map<String, Source> materials = new LinkedHashMap<>(), devices = new LinkedHashMap<>();
            Map<String, Parameter> parameters = new LinkedHashMap<>();
            Map<Integer, String> labels = new TreeMap<>();
            Map<Integer, Boolean> reference = new HashMap<>();
            List<Source> instructions = new ArrayList<>();
            boolean afterOperations = false;
            for (int r = 1; r < rows.size(); r++) {
                var row = rows.get(r);
                String raw = text(row);
                if (raw.contains("生产批量汇总") || raw.contains("生产后清场")) break;
                Source source = new Source(location(table, r), raw);
                if (raw.contains("生产自检") && !raw.contains("操作及自检")) afterOperations = true;
                if (afterOperations) {
                    if (raw.contains("检验方法") || raw.contains("合格标准")) instructions.add(source);
                    continue;
                }
                codes(raw, MATERIAL).forEach(code -> materials.putIfAbsent(code, source));
                var rowDevices = codes(raw, DEVICE);
                rowDevices.forEach(code -> devices.putIfAbsent(code, source));
                if (raw.contains("实际") && r > 0) {
                    labels.clear();
                    reference.clear();
                    for (var cell : row) {
                        String label = compact(cell.getText());
                        if (!Set.of("参考值", "参数", "设定值", "标准值").contains(label)) continue;
                        int column = cell.getColumnIndex();
                        var header = rows.get(r - 1).stream().filter(c -> c.getColumnIndex() == column).findFirst()
                                .orElseThrow(() -> invalidParamException(source.location() + "：未定位参数表头"));
                        labels.put(column, header.getText());
                        reference.put(column, label.equals("参考值"));
                    }
                    continue;
                }
                for (var cell : row) {
                    Integer col = cell.getColumnIndex();
                    String value = cell.getText();
                    if (!labels.containsKey(col) || value == null || value.isBlank()) continue;
                    // 中途切换的跨两列表头（如烘干温度、烘干时间）覆盖原列，不能把表头当数值。
                    if (cell.getColSpan() == 2 && value.matches(".*[\\p{IsHan}].*")) {
                        labels.put(col, value);
                        continue;
                    }
                    if (cell.getColSpan() > 1) continue;
                    String name = labels.get(col);
                    var p = new Parameter(name, value, rowDevices, reference.get(col),
                            new Source(source.location() + "·第" + (col + 1) + "列", name + " | " + value));
                    parameters.putIfAbsent(name + "\n" + value + "\n" + rowDevices, p);
                }
            }
            steps.add(new Step(title.substring(0, title.length() - 4).trim(), flag,
                    new Source(location(table, 0), head), materials, devices, List.copyOf(parameters.values()), instructions));
        }
        if (steps.isEmpty()) throw invalidParamException("生产记录中未找到工序生产记录表，请确认文件和表头");
        return new Production(steps, summary);
    }

    /** 按纵向合并的真实范围还原工序/子项；不能仅沿用上一行的非空文本。 */
    List<Check> inspection(byte[] bytes, String fileName, String project) {
        List<Check> result = new ArrayList<>();
        for (var table : word.parseWord(bytes, fileName)) {
            var rows = table.getRows();
            int start = -1;
            for (int i = 0; i < rows.size(); i++) {
                String row = compact(text(rows.get(i)));
                if (row.contains("检验项目") && row.contains("检验设备") && row.contains("检测数量")) {
                    start = i;
                    break;
                }
            }
            if (start < 0) continue;
            requireBasis(table, "PQC", project);
            Map<Integer, MesProBatchRecordParsedCell> span = new TreeMap<>();
            Map<Integer, Integer> until = new HashMap<>();
            int left = rows.get(start).stream().filter(c -> "检验项目".equals(compact(c.getText())))
                    .findFirst().orElseThrow(() -> invalidParamException("请确认检验项目表头位置")).getColumnIndex();
            int lastItemRow = -1;
            for (int i = start + 1; i < rows.size(); i++) {
                String where = location(table, i);
                var row = rows.get(i);
                String raw = text(row);
                if (raw.startsWith("合格数量") || raw.startsWith("备注")) break;
                if (raw.isBlank()) continue;
                int index = i;
                span.keySet().removeIf(k -> until.get(k) < index);
                var cells = row.stream().filter(c -> !compact(c.getText()).isEmpty()).toList();
                var sample = cells.stream().filter(c -> SAMPLE.contains(compact(c.getText()))).findFirst()
                        .orElseThrow(() -> invalidParamException(where + "：无法识别检验类型，不能跳过该行"));
                for (var c : cells) {
                    if (c.getColumnIndex() < left || c.getColumnIndex() >= sample.getColumnIndex()) continue;
                    span.put(c.getColumnIndex(), c);
                    until.put(c.getColumnIndex(), i + Math.max(1, c.getRowSpan()) - 1);
                }
                if (!span.containsKey(left) || span.size() < 2) throw invalidParamException(where + "：检验项目或工序不完整");
                String process = span.get(left).getText().trim();
                var names = span.values().stream().skip(1).toList();
                String name = names.stream().map(c -> c.getText().trim()).collect(Collectors.joining(" / "));
                String type = switch (compact(sample.getText())) {
                    case "首检" -> "FIRST";
                    case "末检" -> "FINAL";
                    case "巡检", "抽检" -> "PATROL";
                    default -> throw invalidParamException(where + "：未知检验类型");
                };
                var tail = cells.subList(cells.indexOf(sample) + 1, cells.size());
                Integer quantity = null;
                if (type.equals("FIRST")) {
                    String count = tail.isEmpty() ? "" : compact(tail.get(0).getText());
                    if (!count.matches("[1-9]\\d{0,6}")) throw invalidParamException(where + "：首检数量不明确");
                    quantity = Integer.valueOf(count);
                }
                String tool = tail.size() >= (quantity == null ? 3 : 4)
                        ? tail.get(tail.size() - 2).getText().trim().replaceFirst("[：:]$", "") : "";
                var source = new Source(where, raw);
                List<String> types = new ArrayList<>();
                if (i <= lastItemRow) {
                    Check prev = result.remove(result.size() - 1);
                    if (!prev.process.equals(process) || !prev.name.equals(name) || prev.types.contains(type)
                            || !tool.isBlank() && !prev.tool.equals(tool)) {
                        throw invalidParamException(where + "：同一合并项目内存在冲突，请核对原件");
                    }
                    types.addAll(prev.types);
                    if (quantity == null) quantity = prev.first;
                    tool = prev.tool;
                    source = new Source(prev.source.location + "–" + (i + 1) + "行", prev.source.text + "\n" + raw);
                } else {
                    lastItemRow = until.get(names.get(names.size() - 1).getColumnIndex());
                }
                types.add(type);
                result.add(new Check(process, name, types, quantity, tool, source));
            }
        }
        if (result.isEmpty()) throw invalidParamException("未识别到检验记录项目，请确认检验项目、检测数量、检验设备表头");
        return result;
    }
}
