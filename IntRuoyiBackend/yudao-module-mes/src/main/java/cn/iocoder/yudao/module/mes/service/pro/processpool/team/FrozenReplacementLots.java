package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import java.util.*;

/** 在完工回执中保存工序输入到领料原行的引用。归档打印沿用同一份完工证据。 */
public final class FrozenReplacementLots {
    public static final String KEY = "mappedInputLots";
    public static final String ORIGINAL_CODES = "replacementInputCodes";
    private FrozenReplacementLots() {}

    public static List<Map<String,Object>> capture(List<MesProcessPoolActiveOrderProcessSnapshotDO> processes,
                                                   MappedMaterialEvidence evidence) {
        List<Map<String,Object>> result = new ArrayList<>();
        for (var process : processes) {
            String json = process.getProductionConfigSnapshotJson();
            if (json == null || !json.contains("\"" + InputReplacements.KEY + "\"")) continue;
            var config = JSON.parseObject(json);
            var rules = InputReplacements.frozen(config);
            for (Long input : config.getJSONArray("inputMaterialIds").toJavaList(Long.class)) {
                if (!rules.applies(input)) continue;
                var resolved = evidence.forInput(rules, input, true);
                String original = config.getJSONObject(ORIGINAL_CODES).getString(input.toString());
                var row = new LinkedHashMap<String,Object>();
                row.put("node", process.publishedNodeId());
                row.put("process", process.getProcessNameSnapshot());
                row.put("input", input);
                row.put("code", original);
                if (!resolved.registrationRequirements().isEmpty()) {
                    row.put("registrationRequirements", resolved.registrationRequirements());
                }
                if (resolved.warning() != null) row.put("warning", resolved.warning());
                var values = new LinkedHashMap<String,String>();
                var keys = new ArrayList<String>();
                var itemIds = new ArrayList<Long>();
                var bills = new LinkedHashSet<String>();
                for (var part : resolved.materials()) {
                    var lots = new TreeSet<String>();
                    for (var line : part.picks()) {
                        keys.add(line.lineKey());
                        itemIds.add(line.itemId());
                        bills.add(line.billNo());
                        if (line.lotNumber() != null && !line.lotNumber().isBlank()) lots.add(line.lotNumber().trim());
                    }
                    if (!lots.isEmpty()) values.put(part.materialCode(), String.join("、", lots));
                }
                row.put("lines", keys);
                row.put("pickItemIds", itemIds);
                row.put("bills", List.copyOf(bills));
                row.put("lots", values);
                result.add(row);
            }
        }
        return result;
    }

    static Set<Long> mappedPickIds(JSONObject sources) {
        JSONArray rows = sources.getJSONArray(KEY);
        if (rows == null) return Set.of();
        var ids = new HashSet<Long>();
        for (Object raw : rows) {
            ids.addAll(((JSONObject) raw).getJSONArray("pickItemIds").toJavaList(Long.class));
        }
        return ids;
    }
}
