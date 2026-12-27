package cn.iocoder.yudao.module.mes.service.pro.route;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 路线未配置的输出物料按每支 1 个计算。只在读路线、生成新快照时补齐，不改写已冻结订单。 */
public final class MesRouteOutputFactors {
    static final BigDecimal DEFAULT_FACTOR = BigDecimal.ONE;

    private MesRouteOutputFactors() {}

    public static String snapshotProblem(String snapshotJson) {
        JSONObject root = JSON.parseObject(snapshotJson);
        return problem(root == null ? null : root.getJSONObject("configSnapshots"));
    }

    static void requireForPublish(String snapshotJson) {
        String issue = snapshotProblem(snapshotJson);
        if (issue != null) throw invalidParamException("{}", issue);
    }

    public static String problem(JSONObject configs) {
        if (configs == null || !(configs.get("batchUseConfigs") instanceof JSONArray batches)) {
            return "工艺流程缺少工序物料配置，请补齐后重新发布";
        }
        for (Object raw : batches) {
            if (!(raw instanceof JSONObject batch)) return "工艺流程的工序物料配置格式错误，请核对后重新发布";
            try {
                MesRouteMaterialGroups.validateRoute(batch);
            } catch (cn.iocoder.yudao.framework.common.exception.ServiceException ex) {
                return processName(configs, batch.getString("routeProcessId")) + "：" + ex.getMessage();
            }
            // 与物料无关的批记录配置不参与系数检查。
            if (!batch.containsKey("outputMaterialIds") && !batch.containsKey("outputMaterialQuantityFactors")) continue;
            String issue = materialProblem(batch);
            if (issue != null) {
                return message(processName(configs, batch.getString("routeProcessId")), issue);
            }
        }
        return null;
    }

    private static String processName(JSONObject configs, String routeProcessId) {
        JSONObject graph = configs.getJSONObject("flowGraph");
        if (graph != null && graph.get("nodes") instanceof JSONArray nodes) {
            for (Object raw : nodes) {
                if (raw instanceof JSONObject node && Objects.equals(routeProcessId, node.getString("routeProcessId"))
                        && node.getString("processName") != null && !node.getString("processName").isBlank()) {
                    return node.getString("processName");
                }
            }
        }
        return "工序编号 " + routeProcessId;
    }

    private static String message(String processName, String issue) {
        return processName + "：" + issue + "。请在工艺流程中逐项核对输出系数并发布新版本";
    }

    public static JSONObject requireForFreeze(JSONObject batch, String processName) {
        String issue = materialProblem(batch);
        if (issue != null) throw invalidParamException("{}", message(processName, issue));
        return completeValidated(batch);
    }

    static JSONObject completeValidated(JSONObject batch) {
        JSONObject configured = batch.getJSONObject("outputMaterialQuantityFactors");
        JSONObject result = new JSONObject(true);
        for (Object id : batch.getJSONArray("outputMaterialIds")) {
            String key = String.valueOf(id);
            result.put(key, configured != null && configured.containsKey(key)
                    ? configured.getBigDecimal(key) : DEFAULT_FACTOR);
        }
        return result;
    }

    static String materialProblem(JSONObject batch) {
        Object outputs = batch.get("outputMaterialIds");
        Object raw = batch.get("outputMaterialQuantityFactors");
        if (!(outputs instanceof JSONArray ids)) return "输出物料清单格式错误";
        Set<String> expected = new HashSet<>();
        for (Object id : ids) {
            String key = String.valueOf(id);
            try {
                long value = Long.parseLong(key);
                if (value <= 0 || !key.equals(Long.toString(value)) || !expected.add(key)) return "输出物料编号无效或重复";
            } catch (NumberFormatException ex) {
                return "输出物料编号无效";
            }
        }
        if (raw == null) return null;
        if (!(raw instanceof JSONObject factors) || !expected.containsAll(factors.keySet())) {
            return "输出系数与输出物料不匹配";
        }
        for (Object value : factors.values()) {
            try {
                if (new BigDecimal(String.valueOf(value)).signum() <= 0) return "输出物料系数必须大于 0";
            } catch (NumberFormatException ex) {
                return "输出物料系数必须是大于 0 的数字";
            }
        }
        return null;
    }
}
