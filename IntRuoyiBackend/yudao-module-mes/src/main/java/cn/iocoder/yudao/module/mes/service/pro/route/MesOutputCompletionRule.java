package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 路线保留所有候选规格，订单只冻结本单应生产的输出，后续不再随 ERP 同步结果漂移。 */
public final class MesOutputCompletionRule {
    public static final String ALL = "ALL";
    public static final String ANY = "ANY";
    /** 不预选规格，由一线报工时任选一种；每种规格单独累计。 */
    public static final String REPORT_ANY = "REPORT_ANY";
    public static final String MODE = "outputCompletionMode";

    private MesOutputCompletionRule() {}

    public static String mode(String value, int count) {
        // 未设置判定方式的原有工序，业务定义为全部完成。
        if (value == null || ALL.equals(value)) return ALL;
        if (!ANY.equals(value) && !REPORT_ANY.equals(value)) throw invalidParamException("未知的产出完成判定方式：{}", value);
        if (count < 2) throw invalidParamException("任一完成至少需要配置两种候选输出物料");
        return value;
    }

    public static String mode(JSONObject config) {
        JSONArray ids = config.getJSONArray("outputMaterialIds");
        return mode(config.getString(MODE), ids == null ? 0 : ids.size());
    }

    public static void validateReport(JSONObject config, long positiveOutputs) {
        if (REPORT_ANY.equals(config.getString(MODE)) && positiveOutputs != 1) {
            throw invalidParamException("本工序每次只填一种产出物料，其他物料数量请留空或填 0");
        }
    }

    public static void freezeSelection(JSONObject snapshot, Long versionId, Long orderId, String processName,
                                       List<MesMdItemDO> candidates, List<MesKingdeeProductionMaterialListDO> rows) {
        List<Long> ids = snapshot.getJSONArray("outputMaterialIds").toJavaList(Long.class);
        mode(ANY, ids.size());
        var match = matchOrderList(ids, candidates, rows, orderId, processName);
        Long selected = match.id();
        var factors = snapshot.getJSONObject("outputMaterialQuantityFactors");
        var factor = factors.getBigDecimal(selected.toString());
        if (factor == null || factor.signum() <= 0) throw invalidParamException("{}：缺少有效输出系数", processName);
        snapshot.put(MODE, ANY);
        snapshot.put("outputRuleSourceVersionId", versionId);
        snapshot.put("outputCandidateMaterialIds", ids);
        snapshot.put("outputRuleMaterialCode", match.code());
        snapshot.put("outputRuleMaterialBills", match.bills());
        snapshot.put("outputMaterialIds", List.of(selected));
        snapshot.put("outputMaterialQuantityFactors", Map.of(selected.toString(), factor));
    }

    record OrderMatch(Long id, String code, List<String> bills) {}

    static OrderMatch matchOrderList(List<Long> ids, List<MesMdItemDO> candidates,
                                     List<MesKingdeeProductionMaterialListDO> rows, Long orderId, String processName) {
        return matchOrderList(ids, candidates, rows, orderId, processName, List.of());
    }

    static OrderMatch matchOrderList(List<Long> ids, List<MesMdItemDO> candidates,
            List<MesKingdeeProductionMaterialListDO> rows, Long orderId, String processName,
            List<cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig.MesInputReplacementVO> mappings) {
        Map<String, Long> byCode = new LinkedHashMap<>();
        for (MesMdItemDO item : candidates) {
            if (item.getCode() == null || item.getCode().isBlank() || !ids.contains(item.getId())
                    || byCode.putIfAbsent(item.getCode().trim(), item.getId()) != null) {
                throw invalidParamException("{}：候选输出物料编码缺失或重复", processName);
            }
        }
        if (!new LinkedHashSet<>(byCode.values()).equals(new LinkedHashSet<>(ids)) || byCode.size() != ids.size()) {
            throw invalidParamException("{}：候选输出物料主档不完整", processName);
        }
        Set<String> matched = new LinkedHashSet<>();
        Set<String> bills = new LinkedHashSet<>();
        var replaced = new LinkedHashSet<String>();
        var mapped = new LinkedHashMap<String, Set<String>>();
        var positive = new LinkedHashSet<String>();
        for (var rule : mappings) {
            if (ids.stream().anyMatch(id -> rule.getInputIds().contains(id.toString()))) {
                replaced.addAll(rule.getInputIds());
                mapped.put(rule.getMaterialCode(), new LinkedHashSet<>());
            }
        }
        for (var row : rows) {
            String code = row.getChildMaterialCode() == null ? null : row.getChildMaterialCode().trim();
            if (row.getChildMaterialId() != null && (ids.contains(row.getChildMaterialId()) || byCode.containsKey(code))
                    && !row.getChildMaterialId().equals(byCode.get(code))) {
                throw invalidParamException("{}：生产用料清单中的物料编码与主档不一致：{}", processName, code);
            }
            if (!byCode.containsKey(code) && !mapped.containsKey(code)) continue;
            if (!orderId.equals(row.getWorkOrderId()) || row.getRequiredQuantity() == null
                    || row.getRequiredQuantity().signum() < 0 || row.getSourceBillNo() == null || row.getSourceBillNo().isBlank()) {
                throw invalidParamException("{}：生产用料清单中的物料 {} 缺少有效订单、单号或应发数量", processName, code);
            }
            if (row.getRequiredQuantity().signum() > 0) {
                positive.add(code);
                if (mapped.containsKey(code)) mapped.get(code).add(row.getSourceBillNo());
                if (byCode.containsKey(code) && !replaced.contains(byCode.get(code).toString())) {
                    matched.add(code);
                    bills.add(row.getSourceBillNo());
                }
            }
        }
        for (var candidate : byCode.entrySet()) {
            var match = InputReplacements.match(mappings, candidate.getValue(), positive, Set.of());
            if (match.complete(positive)) {
                matched.add(candidate.getKey());
                match.codes().forEach(actual -> bills.addAll(mapped.get(actual)));
            }
        }
        if (matched.size() != 1) {
            throw invalidParamException("{}：按订单用料清单要求恰有一种候选物料应发数量大于零。候选：{}，实际匹配：{}",
                    processName, byCode.keySet(), matched);
        }
        String code = matched.iterator().next();
        return new OrderMatch(byCode.get(code), code, List.copyOf(bills));
    }

    /** 校验订单快照。返回路线候选集合，不能把未解析的任一完成当作全部完成。 */
    public static Set<Long> candidates(JSONObject snapshot, List<Long> effective) {
        if (MesRouteMaterialGroups.configured(snapshot)) {
            MesRouteMaterialGroups.validateFrozen(snapshot);
            if (snapshot.get(MesRouteMaterialGroups.OUTPUT) != null) {
                return MesRouteMaterialGroups.candidates(snapshot, MesRouteMaterialGroups.OUTPUT, effective);
            }
        }
        JSONArray source = snapshot.getJSONArray("outputCandidateMaterialIds");
        String rule = mode(snapshot.getString(MODE), source == null ? effective.size() : source.size());
        if (!ANY.equals(rule)) {
            if (source != null) throw invalidParamException("未预选规格的工序不能含有选用物料快照");
            return Set.copyOf(effective);
        }
        if (source == null) throw invalidParamException("按清单选用的订单工序缺少候选物料");
        Set<Long> ids = new LinkedHashSet<>(source.toJavaList(Long.class));
        if (ids.size() != source.size() || effective.size() != 1 || !ids.contains(effective.get(0))) {
            throw invalidParamException("任一完成的订单工序未冻结唯一适用物料");
        }
        return ids;
    }
}
