package cn.iocoder.yudao.module.mes.service.pro.batchrecordreport;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecordreport.MesProBatchRecordReportDO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordDraftPreview.Change;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.SerializerFeature;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** 用与保存相同的排版及规则生成器按表号、坐标比较，不触发设计器修复或自动规则回写。 */
final class MesProBatchRecordDraftDiff {
    private MesProBatchRecordDraftDiff() {}

    static void compare(List<MesProBatchRecordParsedTable> tables, List<MesProBatchRecordReportDO> current,
                        MesProBatchRecordJimuReportGateway gateway, List<Change> changes, List<String> blockers,
                        List<String> snapshot) {
        Map<Integer, MesProBatchRecordReportDO> old = new LinkedHashMap<>();
        for (MesProBatchRecordReportDO report : current) {
            Integer index = report.getSourceTableIndex();
            if (index == null || StrUtil.isBlank(report.getReportId()) || old.putIfAbsent(index, report) != null) {
                blockers.add("当前批记录表号或报表标识缺失、重复：" + index);
            }
        }
        Map<Integer, MesProBatchRecordParsedTable> incoming = new LinkedHashMap<>();
        tables.forEach(table -> incoming.put(table.getSourceTableIndex(), table));
        var indexes = new LinkedHashSet<>(incoming.keySet());
        indexes.addAll(old.keySet());
        for (Integer index : indexes) {
            var report = old.get(index);
            var table = incoming.get(index);
            String label = "表 " + index;
            changes.add(Change.compare(label + " · 标题", report == null ? null : report.getTableTitle(),
                    table == null ? null : table.getTableTitle()));
            if (report == null) {
                // 新表的完整正文已在预览中展示；没有旧单元格可迁移。
                continue;
            }
            String source = gateway.getReportJsonReadOnly(report.getReportId());
            snapshot.add(report.getReportId());
            snapshot.add(source);
            JSONObject existing = JSON.parseObject(source);
            if (existing == null || !(existing.get("rows") instanceof JSONObject rows) || rows.isEmpty()) {
                blockers.add(label + " 的当前报表正文缺失，无法核对差异");
                continue;
            }
            if (table == null) {
                continue;
            }
            JSONObject proposed = JSON.parseObject(gateway.previewReportJson(table, report.getReportCode()));
            compareCells(label, existing, proposed, changes);
        }
    }

    static void compareCells(String label, JSONObject existing, JSONObject proposed, List<Change> changes) {
        Map<String, String> before = contents(existing);
        Map<String, String> after = contents(proposed);
        var keys = new LinkedHashSet<>(before.keySet());
        keys.addAll(after.keySet());
        for (String key : keys) {
            if (!Objects.equals(before.get(key), after.get(key))) {
                changes.add(Change.compare(label + " · " + key, before.get(key), after.get(key)));
            }
        }
    }

    private static Map<String, String> contents(JSONObject root) {
        Map<String, String> values = new TreeMap<>();
        put(values, "合并范围", root.get("merges"));
        put(values, "辅助行", root.get(MesProBatchRecordCellRuleSupport.ASSIST_ROWS_KEY));
        JSONObject rows = root.getJSONObject("rows");
        for (String rowKey : rows.keySet()) {
            if (!rowKey.matches("\\d+")) continue;
            JSONObject cells = rows.getJSONObject(rowKey).getJSONObject("cells");
            if (cells == null) continue;
            for (String colKey : cells.keySet()) {
                JSONObject cell = cells.getJSONObject(colKey);
                String pos = "第" + (Integer.parseInt(rowKey) + 1) + "行第" + (Integer.parseInt(colKey) + 1) + "列";
                put(values, pos + " 正文", StrUtil.emptyToNull(cell.getString("text")));
                put(values, pos + " 填写项", cell.get("fillForm"));
                put(values, pos + " 字段及附件规则", cell.get(MesProBatchRecordCellRuleSupport.CELL_RULE_KEY));
                put(values, pos + " 签名", cell.get(MesProBatchRecordCellRuleSupport.SIGNATURE_KEY));
            }
        }
        return values;
    }

    private static void put(Map<String, String> values, String key, Object value) {
        if (value != null) {
            values.put(key, value instanceof String text ? text : JSON.toJSONString(value, SerializerFeature.MapSortField));
        }
    }
}
