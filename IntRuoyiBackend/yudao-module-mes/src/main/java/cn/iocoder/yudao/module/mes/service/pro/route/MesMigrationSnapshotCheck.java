package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMigrationMapper.OrderRoute;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOutputMaterialProgressCalculator;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只核验原订单，不能用当前正式版本补齐或重建历史工序。 */
@Component
@RequiredArgsConstructor
class MesMigrationSnapshotCheck {
    private final MesProcessPoolActiveOrderMapper activeOrders;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processes;
    private final MesProRouteVersionMapper versions;
    private final MesQaInspectionRegulationVersionMapper qaVersions;
    private final MesProRouteSnapshotCanonicalizer canonicalizer;

    // 这里只核验能否原样保留，不能把这个结果当作允许旧单报工的依据。
    List<String> requirePreservable(Long item, OrderRoute order) {
        List<String> unmetered = new ArrayList<>();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var active = activeOrders.selectByIdForUpdate(order.activeId());
        if (active == null || !tenant.equals(active.getTenantId()) || !order.workOrderId().equals(active.getWorkOrderId())
                || !order.routeId().equals(active.getRouteId()) || !order.versionId().equals(active.getRouteVersionId())
                || active.getErpFixedQuantitySnapshot() == null || active.getErpFixedQuantitySnapshot().signum() <= 0
                || active.getQaRegulationId() == null || active.getQaRegulationVersionId() == null) {
            throw invalidParamException("工单 {} 的活跃订单、数量或检验版本缺失或不符", order.workOrderId());
        }
        var qa = qaVersions.selectByIdForUpdate(active.getQaRegulationVersionId());
        if (qa == null || !tenant.equals(qa.getTenantId()) || !active.getQaRegulationId().equals(qa.getRegulationId())
                || !("PUBLISHED".equals(qa.getLifecycleStatus()) || "RETIRED".equals(qa.getLifecycleStatus()))) {
            throw invalidParamException("工单 {} 原检验规程版本不可用", order.workOrderId());
        }
        var version = versions.selectByIdForUpdate(order.versionId());
        if (version == null || !order.routeId().equals(version.getRouteId()) || version.getRouteSnapshotJson() == null
                || !("ACTIVE".equals(version.getLifecycleStatus()) || "SUPERSEDED".equals(version.getLifecycleStatus()))) {
            throw invalidParamException("工单 {} 原工艺版本不可用", order.workOrderId());
        }
        var frozen = processes.selectListByActiveOrderIdForUpdate(order.activeId());
        try {
            var json = version.getRouteSnapshotJson();
            String problem = MesProRouteVersionSnapshotValidator.configSnapshotProblem(json);
            if (problem != null) throw invalidParamException("工单 {} 原工艺快照不完整：{}", order.workOrderId(), problem);
            var root = JSON.parseObject(json);
            var config = root == null ? null : root.getJSONObject("configSnapshots");
            var graph = config == null ? null : config.getJSONObject("flowGraph");
            var nodes = graph == null ? null : graph.getJSONArray("nodes");
            if (nodes == null || nodes.isEmpty() || nodes.size() != frozen.size()
                    || !order.routeId().equals(root.getLong("routeId"))
                    || !canonicalizer.sha256(json).equals(version.getRouteSnapshotSha256())
                    || MesProRouteProductMigrationPlan.Side.rows(config.get("products")).stream()
                    .filter(row -> row instanceof JSONObject p && item.equals(p.getLong("itemId"))).count() != 1) {
                throw invalidParamException("工单 {} 原工艺、产品或工序快照不完整", order.workOrderId());
            }
            var expected = new HashMap<Long, Long>();
            for (int i = 0; i < nodes.size(); i++) {
                var node = nodes.getJSONObject(i);
                if (node == null || node.getLong("routeProcessId") == null || node.getLong("processId") == null
                        || expected.put(node.getLong("routeProcessId"), node.getLong("processId")) != null) {
                    throw invalidParamException("工单 {} 的原工艺节点缺失或重复", order.workOrderId());
                }
            }
            var executions = new HashSet<Long>();
            for (var process : frozen) {
                // 升版可保留旧执行编号，正式节点以升版时另存的编号为准。
                Long node = process.publishedNodeId();
                String problemAtNode;
                if (process.getId() == null || !tenant.equals(process.getTenantId()) || !order.activeId().equals(process.getActiveOrderId())
                        || !order.workOrderId().equals(process.getWorkOrderId()) || !order.routeId().equals(process.getRouteId())
                        || !order.versionId().equals(process.getRouteVersionId())) {
                    problemAtNode = "工序快照与原订单、工艺或版本不一致";
                } else if (process.getRouteProcessId() == null || !executions.add(process.getRouteProcessId())
                        || process.getProcessId() == null || !process.getProcessId().equals(expected.remove(node))) {
                    problemAtNode = "执行工序缺失、重复或与原工艺节点不符";
                } else {
                    try {
                        problemAtNode = configProblem(process, node, active.getErpFixedQuantitySnapshot(), config, unmetered);
                    } catch (JSONException | IllegalArgumentException e) {
                        throw invalidParamException("工单 {} 的工序 {} 配置快照格式错误，不能迁移", order.workOrderId(), node);
                    }
                }
                if (problemAtNode != null) {
                    throw invalidParamException("工单 {} 的工序 {}：{}，不能迁移", order.workOrderId(), node, problemAtNode);
                }
            }
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidParamException("工单 {} 的工艺或工序快照格式错误，不能迁移", order.workOrderId());
        }
        return unmetered.stream().sorted().toList();
    }

    private static String configProblem(MesProcessPoolActiveOrderProcessSnapshotDO p, Long node, BigDecimal quantity,
                                        JSONObject original, List<String> unmetered) {
        var factor = p.getProductionQuantityFactorSnapshot();
        if (p.getProcessCodeSnapshot() == null || p.getProcessCodeSnapshot().isBlank()
                || p.getProcessNameSnapshot() == null || p.getProcessNameSnapshot().isBlank()) return "工序编码或名称缺失";
        if (p.getErpFixedQuantitySnapshot() == null || quantity.compareTo(p.getErpFixedQuantitySnapshot()) != 0)
            return "冻结的生产数量与活跃订单不一致";
        if (factor == null || factor.signum() <= 0 || p.getPlannedQuantitySnapshot() == null
                || quantity.multiply(factor).setScale(6, RoundingMode.HALF_UP).compareTo(p.getPlannedQuantitySnapshot()) != 0)
            return "工序计划数量与冻结数量、生产系数不符";
        if (!"FROZEN".equals(p.getParameterSnapshotState())) return "工序参数未冻结";
        if (p.getProductionConfigMigrationSource() == null || p.getProductionConfigMigratedAt() == null)
            return "生产配置冻结来源或时间缺失";
        if (!intact(p.getProductionConfigSnapshotJson(), p.getProductionConfigSnapshotSha256())) return "生产配置快照缺失或校验值不符";
        if (!intact(p.getParameterSnapshotJson(), p.getParameterSnapshotSha256())) return "参数快照缺失或校验值不符";
        if (!intact(p.getLossReasonSnapshotJson(), p.getLossReasonSnapshotSha256())) return "损耗原因快照缺失或校验值不符";
        if (!intact(p.getDeviceSelectionSnapshotJson(), p.getDeviceSelectionSnapshotSha256())) return "设备选择快照缺失或校验值不符";
        var config = JSON.parseObject(p.getProductionConfigSnapshotJson());
        if (config == null || !node.equals(config.getLong("routeProcessId")) || !p.getProcessId().equals(config.getLong("processId"))
                || (config.containsKey("routeVersionId") && !p.getRouteVersionId().equals(config.getLong("routeVersionId"))))
            return "生产配置中的工序或工艺版本不符";
        if (config.getJSONArray("inputMaterialIds") == null) return "输入物料清单缺失";
        String materialProblem = MesRouteOutputFactors.materialProblem(config);
        if (materialProblem != null) return materialProblem;
        // 只沿用原快照的计量合同，绝不从迁入路线取系数，也不根据物料编码猜测。
        if (p.getOutputV1LastEventId() != null) {
            if (!MesOutputMaterialProgressCalculator.verifiedV1Output(p, config)) return "旧版产出计量核验标记与快照不符";
        } else {
            var factors = config.getJSONObject("outputMaterialQuantityFactors");
            int outputs = config.getJSONArray("outputMaterialIds").size();
            if (outputs > 0 && (factors == null || factors.size() != outputs)) {
                if (!matchesUnmeteredOriginal(p, node, config, original)) {
                    return "冻结输出系数不完整，且无已核验的旧版计量标记或一致的原版物料记录";
                }
                unmetered.add(p.getId() + ":" + p.getProductionConfigSnapshotSha256());
            }
        }
        MesRouteMaterialGroups.validateSnapshot(config, p);
        MesRouteLossCoefficient.read(config);
        if (p.getOveragePercentSnapshot() == null || config.getBigDecimal("overagePercent") == null
                || p.getOveragePercentSnapshot().compareTo(config.getBigDecimal("overagePercent")) != 0) return "超产上限快照不符";
        // 入池时参数单独由 Jackson 保存，再经 Fastjson 写入生产配置，后者省略对象的空属性。
        // 两份原文的摘要已分别核对；比较时按入池写法投影，不改动记录或丢弃非空属性。
        var parameters = JSON.parseArray(p.getParameterSnapshotJson());
        var embedded = config.getJSONArray("parameterRules");
        if (parameters == null || embedded == null || !JSON.parseArray(JSON.toJSONString(parameters))
                .equals(JSON.parseArray(JSON.toJSONString(embedded)))) return "生产配置与冻结参数不一致";
        if (!matches(config, "lossReasons", p.getLossReasonSnapshotJson())) return "生产配置与损耗原因不一致";
        if (!matches(config, "deviceSelectionGroups", p.getDeviceSelectionSnapshotJson())) return "生产配置与设备选择不一致";
        return null;
    }

    // 只有两份已验摘要的原始记录都没有系数字段，且物料逐一相同，才允许只固定原版本。
    // 不接受部分系数、显式空值、配置不明或缺失的节点；不推断旧系数，不补标记。
    private static boolean matchesUnmeteredOriginal(MesProcessPoolActiveOrderProcessSnapshotDO p, Long node,
                                                      JSONObject frozen, JSONObject original) {
        if (!"ROUTE_VERSION".equals(p.getProductionConfigMigrationSource())
                || frozen.containsKey("outputMaterialQuantityFactors")) return false;
        var batches = original.getJSONArray("batchUseConfigs");
        if (batches == null) return false;
        JSONObject match = null;
        for (int i = 0; i < batches.size(); i++) {
            var batch = batches.getJSONObject(i);
            if (batch == null || !node.equals(batch.getLong("routeProcessId"))) continue;
            if (match != null) return false;
            match = batch;
        }
        return match != null && !match.containsKey("outputMaterialQuantityFactors")
                && (!match.containsKey("processId") || p.getProcessId().equals(match.getLong("processId")))
                && sameIds(match, frozen, "inputMaterialIds") && sameIds(match, frozen, "outputMaterialIds");
    }

    private static boolean sameIds(JSONObject original, JSONObject frozen, String field) {
        if (!(original.get(field) instanceof com.alibaba.fastjson.JSONArray ids)) return false;
        return ids.stream().map(String::valueOf).toList().equals(
                frozen.getJSONArray(field).stream().map(String::valueOf).toList());
    }

    private static boolean matches(JSONObject config, String key, String json) {
        return config.getJSONArray(key) != null && config.getJSONArray(key).equals(JSON.parseArray(json));
    }

    private static boolean intact(String json, String digest) {
        return json != null && !json.isBlank() && DigestUtil.sha256Hex(json).equals(digest);
    }
}
