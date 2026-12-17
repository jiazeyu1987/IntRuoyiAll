package cn.iocoder.yudao.module.mes.service.pro.frontline;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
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
 @jakarta.annotation.Resource private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
 @jakarta.annotation.Resource private MesQaInspectionRegulationProcessMapper regulationProcessMapper;
    public boolean requiresCurrentStandardFallback(MesPqcInspectionTaskDO task) {
        if (task == null || !"PATROL".equals(task.getInspectionType())) return false;
        if (task.getInspectionSamplingPlanJson() == null || task.getInspectionSamplingPlanJson().isBlank()
                || task.getInspectionItemPlanJson() == null || task.getInspectionItemPlanJson().isBlank()) return false;
        Map<String, Integer> frozenItems = MesPqcInspectionItemPlan.requireItems(task);
        Map<String, Map<String, Object>> rawEvidence = JsonUtils.parseObject(task.getInspectionSamplingPlanJson(),
                new com.fasterxml.jackson.core.type.TypeReference<LinkedHashMap<String,
                        Map<String, Object>>>() { });
        if (rawEvidence == null || rawEvidence.isEmpty() || !rawEvidence.keySet().equals(frozenItems.keySet())) {
            return false;
        }
        Set<String> legacyFields = Set.of("standard", "totalQuantity", "inspectionLevel", "sampleCode",
                "nominalSampleSize", "inspectionQuantity", "fullInspection");
        return rawEvidence.values().stream().allMatch(item -> item != null
                && item.keySet().equals(legacyFields));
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
                rules.putAll(requireHistoricalRules(task));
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
                throw invalidCurrentAql(task, "任务冻结规程的抽样水平或AQL无效");
            }
            throw ex;
        }
    }

    private MesQaInspectionRegulationVersionDO requireFrozenVersion(MesPqcInspectionTaskDO task) {
        Long versionId = task.getRegulationVersionId();
        MesQaInspectionRegulationVersionDO version = versionId == null
                ? null : regulationVersionMapper.selectById(versionId);
        if (version == null || task.getQaRegulationId() != null
                && !Objects.equals(task.getQaRegulationId(), version.getRegulationId())) {
            throw invalidCurrentAql(task, "无法确认巡检任务冻结的检验规程版本");
        }
        return version;
    }

    private Long requireFrozenQaProcessId(MesPqcInspectionTaskDO task,
                                          MesQaInspectionRegulationVersionDO frozenVersion) {
        MesQaInspectionRegulationProcessDO frozenProcess = task.getQaProcessId() == null ? null
                : regulationProcessMapper.selectById(task.getQaProcessId());
        if (frozenProcess == null || !Objects.equals(frozenVersion.getId(),
                frozenProcess.getRegulationVersionId())) {
            throw invalidCurrentAql(task, "无法确认巡检任务对应的检验规程工序");
        }
        return frozenProcess.getId();
    }

    /** Validates a frozen legacy record without applying a newer AQL adjustment or changing its JSON. */
    public void validateHistoricalSamplingEvidence(MesPqcInspectionTaskDO task) {
        if (!requiresCurrentStandardFallback(task)) {
            MesPqcInspectionItemPlan.requireSampling(task);
            return;
        }
        requireHistoricalRules(task);
    }

    private Map<String, MesQcSamplingPlan.Rule> requireHistoricalRules(MesPqcInspectionTaskDO task) {
        Map<String, MesQcSamplingPlan.Evidence> evidence = MesPqcInspectionItemPlan.requireSampling(task);
        Map<String, Integer> frozenPlan = MesPqcInspectionItemPlan.require(task, evidence);
        MesQaInspectionRegulationVersionDO version = requireFrozenVersion(task);
        Long processId = requireFrozenQaProcessId(task, version);
        Map<String, MesQcSamplingPlan.Rule> frozenRules = new LinkedHashMap<>();
        for (var item : regulationItemMapper.selectListByVersionId(version.getId())) {
            String code = item.getItemCode() == null ? null : item.getItemCode().trim();
            if (!Objects.equals(processId, item.getQaProcessId()) || code == null
                    || !frozenPlan.containsKey(code)
                    || !"PATROL".equals(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc
                    .MesPqcInspectionRulePlan.normalizeType(item.getInspectionType()))) continue;
            if (frozenRules.putIfAbsent(code, new MesQcSamplingPlan.Rule(item.getInspectionLevel(), item.getAql())) != null) {
                throw invalidCurrentAql(task, "任务冻结规程包含重复巡检项目");
            }
        }
        if (!frozenRules.keySet().equals(frozenPlan.keySet()) || !evidence.keySet().equals(frozenPlan.keySet())) {
            throw invalidCurrentAql(task, "历史抽样证据、冻结规程与任务项目不一致");
        }
        for (var entry : evidence.entrySet()) {
            var rule = frozenRules.get(entry.getKey());
            var row = entry.getValue();
            if (rule == null || rule.inspectionLevel() == null || !isValidAql(rule.aql()) || row == null
                    || !Objects.equals(rule.inspectionLevel(), row.inspectionLevel())) {
                throw invalidCurrentAql(task, "历史抽样证据无法由任务冻结规程确认，itemCode=" + entry.getKey());
            }
        }
        return frozenRules;
    }

    private RuntimeException invalidCurrentAql(MesPqcInspectionTaskDO task, String reason) {
        return exception(PRO_PQC_SAMPLING_EVIDENCE_REQUIRED,
                task.getActiveOrderId(), task.getId())
                .setMessage(reason + "，activeOrderId=" + task.getActiveOrderId() + "，taskId=" + task.getId());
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
