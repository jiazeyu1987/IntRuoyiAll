package cn.iocoder.yudao.module.mes.service.pro.frontline;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import java.util.*;
import java.util.stream.Collectors;
import java.math.BigDecimal;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

@org.springframework.stereotype.Component
public class MesPqcSamplingRecalculation {
 @jakarta.annotation.Resource private MesQaInspectionRegulationItemMapper regulationItemMapper;
 @jakarta.annotation.Resource private MesQaInspectionRegulationMapper regulationMapper;
 @jakarta.annotation.Resource private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
 @jakarta.annotation.Resource private MesQaInspectionRegulationProcessMapper regulationProcessMapper;
    public boolean requiresCurrentStandardFallback(MesPqcInspectionTaskDO task) {
        if (task == null || !"PATROL".equals(task.getInspectionType())) return false;
        if (task.getInspectionSamplingPlanJson() == null || task.getInspectionSamplingPlanJson().isBlank()) return true;
        Map<String, MesQcSamplingPlan.Evidence> evidence;
        try {
            evidence = JsonUtils.parseObject(task.getInspectionSamplingPlanJson(),
                    new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String,
                            MesQcSamplingPlan.Evidence>>() { });
        } catch (RuntimeException ex) {
            return true;
        }
        return evidence == null || evidence.isEmpty() || evidence.values().stream()
                .anyMatch(item -> item == null || item.inspectionLevel() == null || !isValidAql(item.aql()));
    }

    private boolean isValidAql(BigDecimal aql) {
        try {
            cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcAqlAdjustmentTable.requireAql(aql);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public Map<String, MesQcSamplingPlan.Evidence> calculate(MesPqcInspectionTaskDO task, long total) {
        Map<String, MesQcSamplingPlan.Rule> rules = new LinkedHashMap<>();
        if ("PATROL".equals(task.getInspectionType())) {
            if (requiresCurrentStandardFallback(task)) {
                var itemPlan = MesPqcInspectionItemPlan.requireItems(task);
                MesQaInspectionRegulationVersionDO currentVersion = requireCurrentVersion(task);
                Long currentQaProcessId = requireCurrentQaProcessId(task, currentVersion);
                var rows = regulationItemMapper.selectListByVersionId(currentVersion.getId());
                for (var item : rows) {
                    String itemCode = item.getItemCode() == null ? null : item.getItemCode().trim();
                    if (!Objects.equals(currentQaProcessId, item.getQaProcessId())
                            || !"PATROL".equals(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc
                                    .MesPqcInspectionRulePlan.normalizeType(item.getInspectionType()))
                            || !itemPlan.containsKey(itemCode)) continue;
                    if (rules.putIfAbsent(item.getItemCode(),
                            new MesQcSamplingPlan.Rule(item.getInspectionLevel(), item.getAql())) != null) {
                        throw invalidCurrentAql(task, "当前检验规程包含重复巡检项目");
                    }
                }
                if (!rules.keySet().equals(itemPlan.keySet())) {
                    throw invalidCurrentAql(task, "当前检验规程与巡检任务项目不一致");
                }
                for (var entry : rules.entrySet()) {
                    if (entry.getValue().inspectionLevel() == null || !isValidAql(entry.getValue().aql())) {
                        throw invalidCurrentAql(task, "当前检验规程缺少有效的巡检抽样水平或AQL，itemCode="
                                + entry.getKey());
                    }
                }
            } else {
                MesPqcInspectionItemPlan.requireSampling(task).forEach((code, evidence) ->
                        rules.put(code, new MesQcSamplingPlan.Rule(evidence.inspectionLevel(), evidence.aql())));
            }
        } else if ("FINAL".equals(task.getInspectionType())) {
            // FINAL uses the shared sampling level stored on the published PATROL row.
            var rows = regulationItemMapper.selectListByVersionId(task.getRegulationVersionId());
            var taskItems = rows.stream().filter(item -> Objects.equals(task.getQaProcessId(), item.getQaProcessId()) && Objects.equals(task.getInspectionType(), item.getInspectionType()))
                    .map(MesQaInspectionRegulationItemDO::getItemCode).collect(Collectors.toSet());
            if (!taskItems.equals(MesPqcInspectionItemPlan.require(task).keySet())) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验任务与已发布规程的项目不一致");
            }
            for (var item : rows) {
                if (!Objects.equals(task.getQaProcessId(), item.getQaProcessId())
                        || !"PATROL".equals(item.getInspectionType()) || !taskItems.contains(item.getItemCode())) continue;
                if (rules.containsKey(item.getItemCode())) throw new IllegalStateException("检验规程包含重复抽样项目");
                rules.put(item.getItemCode(), new MesQcSamplingPlan.Rule(item.getInspectionLevel(), item.getAql()));
            }
        }
        try {
            return samplingForRules(task, total, rules);
        } catch (IllegalArgumentException ex) {
            if ("PATROL".equals(task.getInspectionType()) && requiresCurrentStandardFallback(task)) {
                throw invalidCurrentAql(task, "当前检验规程的抽样水平或AQL无效");
            }
            throw ex;
        }
    }

    private MesQaInspectionRegulationVersionDO requireCurrentVersion(MesPqcInspectionTaskDO task) {
        Long regulationId = task.getQaRegulationId();
        if (regulationId == null && task.getRegulationVersionId() != null) {
            MesQaInspectionRegulationVersionDO boundVersion = regulationVersionMapper.selectById(
                    task.getRegulationVersionId());
            regulationId = boundVersion == null ? null : boundVersion.getRegulationId();
        }
        MesQaInspectionRegulationDO regulation = regulationId == null ? null : regulationMapper.selectById(regulationId);
        Long currentVersionId = regulation == null ? null : regulation.getCurrentVersionId();
        MesQaInspectionRegulationVersionDO currentVersion = currentVersionId == null
                ? null : regulationVersionMapper.selectById(currentVersionId);
        if (currentVersion == null || !Objects.equals(regulationId, currentVersion.getRegulationId())
                || !"PUBLISHED".equals(currentVersion.getLifecycleStatus())) {
            throw invalidCurrentAql(task, "对应检验规程没有有效的当前发布版本");
        }
        return currentVersion;
    }

    private Long requireCurrentQaProcessId(MesPqcInspectionTaskDO task,
                                           MesQaInspectionRegulationVersionDO currentVersion) {
        MesQaInspectionRegulationProcessDO frozenProcess = task.getQaProcessId() == null ? null
                : regulationProcessMapper.selectById(task.getQaProcessId());
        if (frozenProcess == null || !Objects.equals(task.getRegulationVersionId(),
                frozenProcess.getRegulationVersionId())) {
            throw invalidCurrentAql(task, "无法确认巡检任务对应的检验规程工序");
        }
        String processCode = trimToNull(frozenProcess.getProcessCode());
        String processName = trimToNull(frozenProcess.getProcessName());
        List<MesQaInspectionRegulationProcessDO> matches = regulationProcessMapper
                .selectListByVersionId(currentVersion.getId()).stream()
                .filter(process -> processCode != null
                        ? Objects.equals(processCode, trimToNull(process.getProcessCode()))
                        : processName != null && Objects.equals(processName, trimToNull(process.getProcessName())))
                .toList();
        if (matches.size() != 1) {
            throw invalidCurrentAql(task, "当前检验规程中找不到唯一对应工序");
        }
        return matches.get(0).getId();
    }

    private RuntimeException invalidCurrentAql(MesPqcInspectionTaskDO task, String reason) {
        return exception(PRO_PQC_SAMPLING_EVIDENCE_REQUIRED,
                task.getActiveOrderId(), task.getId())
                .setMessage(reason + "，activeOrderId=" + task.getActiveOrderId() + "，taskId=" + task.getId());
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static Map<String, MesQcSamplingPlan.Evidence> samplingForRules(
            MesPqcInspectionTaskDO task, long total, Map<String, MesQcSamplingPlan.Rule> rules) {
        if ("FIRST".equals(task.getInspectionType())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "首检数量按规程固定值执行，不能按批量计算抽样矩阵");
        }
        if (!"FINAL".equals(task.getInspectionType()) && !"PATROL".equals(task.getInspectionType())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验类型无效");
        }
        if (total <= 0) throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验总数必须是正整数");
        var itemCodes = MesPqcInspectionItemPlan.requireItems(task).keySet();
        if (!itemCodes.containsAll(rules.keySet())
                || ("PATROL".equals(task.getInspectionType()) && !rules.keySet().equals(itemCodes))) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验项目缺少已发布的抽样水平或AQL，不能调整检验总数");
        }
        Map<String, MesQcSamplingPlan.Evidence> result = new LinkedHashMap<>();
        rules.forEach((code, rule) -> result.put(code, MesQcSamplingPlan.calculate(
                BigDecimal.valueOf(total), rule.inspectionLevel(), rule.aql())));
        return result;
    }

}
