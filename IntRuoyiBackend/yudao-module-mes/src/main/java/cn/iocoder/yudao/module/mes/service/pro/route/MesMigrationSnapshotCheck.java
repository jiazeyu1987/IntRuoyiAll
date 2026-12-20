package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMigrationMapper.OrderRoute;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;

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

    void requireComplete(Long item, OrderRoute order) {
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
                if (process.getId() == null || !tenant.equals(process.getTenantId()) || !order.activeId().equals(process.getActiveOrderId())
                        || !order.workOrderId().equals(process.getWorkOrderId()) || !order.routeId().equals(process.getRouteId())
                        || !order.versionId().equals(process.getRouteVersionId()) || process.getRouteProcessId() == null
                        || !executions.add(process.getRouteProcessId()) || process.getProcessId() == null
                        || !process.getProcessId().equals(expected.remove(node))
                        || !validConfig(process, node, active.getErpFixedQuantitySnapshot())) {
                    throw invalidParamException("工单 {} 的工序 {} 快照缺失、重复或不一致", order.workOrderId(), node);
                }
            }
        } catch (JSONException | IllegalArgumentException e) {
            throw invalidParamException("工单 {} 的工艺或工序快照格式错误，不能迁移", order.workOrderId());
        }
    }

    private static boolean validConfig(MesProcessPoolActiveOrderProcessSnapshotDO p, Long node, BigDecimal quantity) {
        var factor = p.getProductionQuantityFactorSnapshot();
        if (p.getProcessCodeSnapshot() == null || p.getProcessCodeSnapshot().isBlank()
                || p.getProcessNameSnapshot() == null || p.getProcessNameSnapshot().isBlank()
                || p.getErpFixedQuantitySnapshot() == null || quantity.compareTo(p.getErpFixedQuantitySnapshot()) != 0
                || factor == null || factor.signum() <= 0 || p.getPlannedQuantitySnapshot() == null
                || quantity.multiply(factor).setScale(6, RoundingMode.HALF_UP).compareTo(p.getPlannedQuantitySnapshot()) != 0
                || !"FROZEN".equals(p.getParameterSnapshotState()) || p.getOveragePercentSnapshot() == null
                || !intact(p.getProductionConfigSnapshotJson(), p.getProductionConfigSnapshotSha256())
                || !intact(p.getParameterSnapshotJson(), p.getParameterSnapshotSha256())
                || !intact(p.getLossReasonSnapshotJson(), p.getLossReasonSnapshotSha256())
                || !intact(p.getDeviceSelectionSnapshotJson(), p.getDeviceSelectionSnapshotSha256())) return false;
        var config = JSON.parseObject(p.getProductionConfigSnapshotJson());
        if (config == null || MesRouteOutputFactors.materialProblem(config) != null) return false;
        // 报工只读取冻结的输出系数，不能在迁移时用新工艺的值补齐。
        var factors = config.getJSONObject("outputMaterialQuantityFactors");
        int outputs = config.getJSONArray("outputMaterialIds").size();
        if (outputs > 0 && (factors == null || factors.size() != outputs)) return false;
        MesRouteMaterialGroups.validateSnapshot(config, p);
        MesRouteLossCoefficient.read(config);
        return node.equals(config.getLong("routeProcessId")) && p.getProcessId().equals(config.getLong("processId"))
                && (!config.containsKey("routeVersionId") || p.getRouteVersionId().equals(config.getLong("routeVersionId")))
                && config.getJSONArray("inputMaterialIds") != null
                && config.getBigDecimal("overagePercent") != null && p.getOveragePercentSnapshot().compareTo(config.getBigDecimal("overagePercent")) == 0
                && matches(config, "parameterRules", p.getParameterSnapshotJson())
                && matches(config, "lossReasons", p.getLossReasonSnapshotJson())
                && matches(config, "deviceSelectionGroups", p.getDeviceSelectionSnapshotJson());
    }

    private static boolean matches(JSONObject config, String key, String json) {
        return config.getJSONArray(key) != null && config.getJSONArray(key).equals(JSON.parseArray(json));
    }

    private static boolean intact(String json, String digest) {
        return json != null && !json.isBlank() && DigestUtil.sha256Hex(json).equals(digest);
    }
}
