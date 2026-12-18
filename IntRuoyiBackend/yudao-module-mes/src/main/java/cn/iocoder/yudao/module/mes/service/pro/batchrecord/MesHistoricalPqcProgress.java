package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONException;
import com.alibaba.fastjson.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED;

/** 旧版按工序阶段建任务。列表只核对任务归属和项目，不推算抽样数，也不改写签名时的依据。 */
public final class MesHistoricalPqcProgress {
    private MesHistoricalPqcProgress() {}

    public static boolean needsPreview(MesProcessPoolActiveOrderDO order, List<MesPqcInspectionTaskDO> tasks) {
        for (var task : tasks) {
            if (task.getInspectionType() == null || StrUtil.isNotBlank(task.getQaItemCode())) continue;
            if (StrUtil.isBlank(task.getInspectionItemPlanJson())) return true;
            if (!"PATROL".equals(task.getInspectionType())) continue;
            JSONObject sampling = readPlan(order, task.getInspectionSamplingPlanJson());
            if (sampling == null || sampling.isEmpty()) return true;
            // 旧矩阵只冻结了检验水平、批量和样本量，没有 AQL 字段。
            if (sampling.values().stream().anyMatch(item -> item instanceof JSONObject rule
                    && !rule.containsKey("aql"))) return true;
        }
        return false;
    }

    static Function<MesPqcInspectionTaskDO, Set<String>> requireStageItems(
            MesProcessPoolActiveOrderDO order, List<MesPqcInspectionTaskDO> tasks, MesPqcQaRuleData rules) {
        Map<Stage, Set<String>> stages = new HashMap<>();
        for (Long id : MesPqcQaSources.requireVersionIds(order)) {
            var version = rules.versionsById().get(id);
            var processes = rules.processesByVersionId().getOrDefault(id, List.of());
            var items = rules.itemsByVersionId().getOrDefault(id, List.of());
            if (version == null || !id.equals(version.getId()) || processes.isEmpty() || items.isEmpty()) {
                throw unavailable(order, "缺少订单冻结的检验规程、工序或项目，版本=" + id);
            }
            try {
                MesPqcInspectionRulePlan.require(version);
            } catch (IllegalArgumentException ex) {
                throw unavailable(order, ex.getMessage());
            }
            Set<Long> processIds = new HashSet<>();
            for (var process : processes) {
                if (process.getId() == null || !id.equals(process.getRegulationVersionId())
                        || !processIds.add(process.getId())) throw unavailable(order, "历史检验工序归属不唯一");
            }
            for (var item : items) {
                var stage = new Stage(id, item.getQaProcessId(), MesPqcInspectionRulePlan.normalizeType(item.getInspectionType()));
                if (!id.equals(item.getRegulationVersionId()) || !processIds.contains(item.getQaProcessId())
                        || StrUtil.isBlank(item.getItemCode()) || !stages.computeIfAbsent(stage, key -> new HashSet<>())
                        .add(item.getItemCode().trim())) throw unavailable(order, "历史检验项目缺失、重复或归属不符");
            }
        }
        Set<Long> seen = new HashSet<>();
        for (var task : tasks) {
            var version = rules.versionsById().get(task.currentRegulationVersionId());
            Set<String> expected = stages.get(Stage.of(task));
            if (task.getId() == null || !seen.add(task.getId()) || expected == null || version == null
                    || !Objects.equals(order.getId(), task.getActiveOrderId())
                    || !Objects.equals(order.getWorkOrderId(), task.getWorkOrderId())
                    || !Objects.equals(order.getRouteId(), task.getRouteId())
                    || !Objects.equals(order.getRouteVersionId(), task.currentRouteVersionId())
                    || !Objects.equals(order.getTenantId(), task.getTenantId())
                    || (task.getQaRegulationId() != null && !task.getQaRegulationId().equals(version.getRegulationId()))
                    || !Objects.equals(task.getInspectionRuleKey(), task.getInspectionType())
                    || !Objects.equals(task.getShiftCode(), task.getInspectionType())
                    || task.getRoundNo() == null || task.getRoundNo() < 1
                    || (!"PATROL".equals(task.getInspectionType()) && task.getRoundNo() != 1)) {
                throw unavailable(order, "检验任务与订单冻结规程不匹配，任务=" + task.getId());
            }
            // 混合订单中的拆分任务由正式单项目计划校验，不套用旧整组快照。
            if (StrUtil.isNotBlank(task.getQaItemCode())) continue;
            JSONObject plan = readPlan(order, task.getInspectionItemPlanJson());
            JSONObject sampling = readPlan(order, task.getInspectionSamplingPlanJson());
            String taskItemCode = StrUtil.trim(task.getQaItemCode());
            if ((taskItemCode == null
                    ? plan != null && !expected.equals(plan.keySet())
                    : plan == null || plan.size() != 1 || !plan.containsKey(taskItemCode) || !expected.contains(taskItemCode))
                    || (sampling != null && !sampling.isEmpty()
                    && (!expected.containsAll(sampling.keySet()) || ("PATROL".equals(task.getInspectionType())
                    && taskItemCode == null && !expected.equals(sampling.keySet()))))) {
                throw unavailable(order, "检验任务项目与历史规程不一致，任务=" + task.getId());
            }
        }
        return task -> stages.get(Stage.of(task));
    }

    private static JSONObject readPlan(MesProcessPoolActiveOrderDO order, String json) {
        if (StrUtil.isBlank(json)) return null;
        try {
            JSONObject plan = JSON.parseObject(json);
            if (plan == null) throw unavailable(order, "检验任务快照为空");
            return plan;
        } catch (JSONException ex) {
            throw unavailable(order, "检验任务快照格式错误");
        }
    }

    static ServiceException unavailable(MesProcessPoolActiveOrderDO order, String reason) {
        return new ServiceException(PRO_PQC_SAMPLING_EVIDENCE_REQUIRED)
                .setMessage("历史检验进度无法核实：" + reason + "，activeOrderId=" + order.getId());
    }

    private record Stage(Long versionId, Long processId, String type) {
        static Stage of(MesPqcInspectionTaskDO task) {
            return new Stage(task.currentRegulationVersionId(), task.currentQaProcessId(), task.getInspectionType());
        }
    }
}
