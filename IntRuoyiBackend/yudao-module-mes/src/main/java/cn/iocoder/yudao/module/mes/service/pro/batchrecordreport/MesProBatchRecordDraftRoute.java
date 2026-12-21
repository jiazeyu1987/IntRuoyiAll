package cn.iocoder.yudao.module.mes.service.pro.batchrecordreport;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.service.pro.batchrecordreport.MesProBatchRecordDraftPreview.Change;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 仅匹配冻结的正式工序。预览和写入使用同一份匹配结果，不重建图、不补齐其他用途配置。 */
record MesProBatchRecordDraftRoute(MesProRouteDO route, MesProRouteVersionDO active,
                                   MesProRouteVersionDO candidate, JSONObject snapshot, List<Binding> bindings) {
    record Binding(Long routeProcessId, Integer tableIndex, String tableTitle,
                   JSONObject config, JSONArray reports, int mainIndex) {
        void replaceMain(JSONObject replacement) {
            if (mainIndex < 0) {
                int max = 0;
                for (int i = 0; i < reports.size(); i++) {
                    max = Math.max(max, reports.getJSONObject(i).getIntValue("reportSort"));
                }
                replacement.put("reportSort", max + 1);
                reports.add(replacement);
            } else {
                JSONObject old = reports.getJSONObject(mainIndex);
                // 保留原有必填条件、角色、归档可见性、排序和填写范围；不能复用正式绑定的行主键。
                old.remove("routeBindingId");
                for (String field : List.of("batchRecordReportId", "reportId", "reportCode", "reportName",
                        "batchRecordDefinitionId", "batchRecordVersionId", "sourceTableIndex", "tableTitle",
                        "permissionScopeId", "recordCategorySnapshotHash", "slotConfigSnapshotHash")) {
                    old.put(field, replacement.get(field));
                }
            }
            config.put("batchRecordBindingSnapshotExplicit", true);
        }
    }

    static MesProBatchRecordDraftRoute inspect(MesProRouteDO route, MesProRouteVersionDO active,
            MesProRouteVersionDO candidate, List<MesProBatchRecordParsedTable> tables,
            List<Change> changes, List<String> blockers) {
        if (active == null || !Boolean.TRUE.equals(active.getActive()) || !"ACTIVE".equals(active.getLifecycleStatus())
                || !Objects.equals(route.getId(), active.getRouteId())) {
            blockers.add("缺少有效的正式路线版本，不会按 Word 自动重建路线");
            return null;
        }
        if (candidate != null && (!Boolean.FALSE.equals(candidate.getActive())
                || !"DRAFT".equals(candidate.getLifecycleStatus())
                || !Objects.equals(route.getId(), candidate.getRouteId())
                || !Objects.equals(active.getId(), candidate.getSourceRouteVersionId()))) {
            blockers.add("路线候选 " + candidate.getVersionNo() + " 非可编辑草稿或来源已变更：" + candidate.getLifecycleStatus());
            return null;
        }
        try {
            verifySnapshot(active);
            if (candidate != null) verifySnapshot(candidate);
            JSONObject snapshot = JSON.parseObject((candidate == null ? active : candidate).getRouteSnapshotJson());
            if (!Objects.equals(route.getId(), snapshot.getLong("routeId"))) {
                throw new IllegalArgumentException("路线快照归属不一致");
            }
            JSONObject configs = snapshot.getJSONObject("configSnapshots");
            if (configs == null || configs.getJSONObject("flowGraph") == null) {
                throw new IllegalArgumentException("缺少 configSnapshots.flowGraph");
            }
            // 这两项在发布前另行配置。快照未包含时原样保留，不补空数组，也不在导入时要求分配人员。
            for (String key : List.of("routeStartProductionLeaders", "batchRecordAttachmentOwners")) {
                if (configs.containsKey(key)) requireArray(configs, key);
            }
            List<JSONObject> nodes = new ArrayList<>();
            for (Object node : requireArray(configs.getJSONObject("flowGraph"), "nodes")) nodes.add((JSONObject) node);
            nodes.sort(Comparator.comparing(node -> node.getInteger("sort"), Comparator.nullsLast(Integer::compareTo)));
            Map<Long, JSONObject> byId = new HashMap<>();
            for (Object value : requireArray(configs, "batchUseConfigs")) {
                JSONObject config = (JSONObject) value;
                Long id = config.getLong("routeProcessId");
                if (id == null || byId.putIfAbsent(id, config) != null) {
                    throw new IllegalArgumentException("批记录配置工序标识缺失或重复：" + id);
                }
            }
            // 产品、批号、物料平衡、装配包装等信息表保留在草稿正文，不占工序序号。绑定始终用原表号。
            List<MesProBatchRecordParsedTable> processes = new ArrayList<>();
            for (var table : tables) {
                if (isProcessRecord(table.getTableTitle())) {
                    processes.add(table);
                } else if (table.getRows() != null && table.getRows().stream().anyMatch(row ->
                        MesProBatchRecordSharedPageTitleRules.detectTitleType(row)
                                == MesProBatchRecordSharedPageTitleRules.SharedPageTitleType.PROCESS_RECORD
                        || row.stream().anyMatch(cell -> StrUtil.contains(cell.getText(), "生产操作及自检记录")))) {
                    blockers.add("表 " + table.getSourceTableIndex() + " 有工序记录正文，但工序标题未识别，不能跳过");
                }
            }
            if (processes.isEmpty()) blockers.add("Word 未识别到工序生产记录，不能生成逐工序绑定候选");
            processes.sort(Comparator.comparing(MesProBatchRecordParsedTable::getSourceTableIndex));
            List<Binding> bindings = new ArrayList<>();
            Set<Integer> sorts = new HashSet<>();
            for (int i = 0; i < Math.max(nodes.size(), processes.size()); i++) {
                JSONObject node = i < nodes.size() ? nodes.get(i) : null;
                var table = i < processes.size() ? processes.get(i) : null;
                String title = table == null ? null : MesProBatchRecordRouteGenerationServiceImpl.normalizeProcessName(table);
                String name = node == null ? null : StrUtil.trim(node.getString("processName"));
                String label = "工序 " + (i + 1);
                changes.add(Change.compare(label, name, title));
                if (node == null || table == null || !Objects.equals(name, title)) {
                    blockers.add(label + " 名称或顺序不一致：路线「" + StrUtil.nullToEmpty(name) + "」 / Word「"
                            + StrUtil.nullToEmpty(title) + "」，请先核对工艺路线");
                    continue;
                }
                Long id = node.getLong("routeProcessId");
                JSONObject config = byId.remove(id);
                if (id == null || id <= 0 || config == null || node.getLong("processId") == null
                        || node.getInteger("sort") == null || !sorts.add(node.getInteger("sort"))
                        || (config.get("processId") != null && !Objects.equals(config.getLong("processId"), node.getLong("processId")))) {
                    blockers.add(label + " 工序身份、排序或用途配置缺失、冲突");
                    continue;
                }
                requireArray(config, "formBindings");
                JSONArray reports = requireArray(config, "batchRecordReports");
                int main = -1;
                for (int j = 0; j < reports.size(); j++) {
                    JSONObject report = reports.getJSONObject(j);
                    if (StrUtil.isBlank(report.getString("formSlotType")) || StrUtil.isBlank(report.getString("batchRecordReportId"))) {
                        throw new IllegalArgumentException(label + " 原绑定缺少类型或报表标识");
                    }
                    if (!"MAIN".equals(report.getString("formSlotType"))) continue;
                    if (main != -1) throw new IllegalArgumentException(label + " 存在多条主批记录绑定");
                    main = j;
                }
                changes.add(Change.compare(label + " · " + name + " · 主批记录",
                        main < 0 ? null : reports.getJSONObject(main).getString("batchRecordReportId"),
                        "草稿表 " + table.getSourceTableIndex() + " · " + table.getTableTitle()));
                bindings.add(new Binding(id, table.getSourceTableIndex(), table.getTableTitle(), config, reports, main));
            }
            if (!byId.isEmpty()) blockers.add("存在未匹配的批记录用途配置：" + byId.keySet());
            return new MesProBatchRecordDraftRoute(route, active, candidate, snapshot, bindings);
        } catch (IllegalArgumentException | com.alibaba.fastjson.JSONException | ClassCastException ex) {
            blockers.add("路线快照无效：" + ex.getMessage());
            return null;
        }
    }

    static boolean isProcessRecord(String title) {
        return StrUtil.trimToEmpty(title).endsWith("工序生产记录");
    }

    private static void verifySnapshot(MesProRouteVersionDO version) {
        if (!MesProRouteSnapshotCanonicalizer.FORMAT_VERSION.equals(version.getRouteSnapshotFormatVersion())
                || !new MesProRouteSnapshotCanonicalizer().sha256(version.getRouteSnapshotJson())
                .equals(version.getRouteSnapshotSha256())) {
            throw new IllegalArgumentException(version.getVersionNo() + " 快照格式或摘要校验失败");
        }
    }

    private static JSONArray requireArray(JSONObject parent, String key) {
        if (!(parent.get(key) instanceof JSONArray array) || array.stream().anyMatch(v -> !(v instanceof JSONObject))) {
            throw new IllegalArgumentException("缺少或无效的独立配置 " + key);
        }
        return array;
    }
}
