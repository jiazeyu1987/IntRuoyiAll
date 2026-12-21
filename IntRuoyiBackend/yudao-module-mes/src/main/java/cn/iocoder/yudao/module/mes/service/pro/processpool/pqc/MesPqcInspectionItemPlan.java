package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingTable;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED;

/** A QA stage is one task. Each inspection item retains its own frozen sample quantity. */
public final class MesPqcInspectionItemPlan {
    private MesPqcInspectionItemPlan() { }

    public static Map<String, MesQcSamplingPlan.Evidence> requireSampling(MesPqcInspectionTaskDO task) {
        // FIRST/FINAL tasks start with their fixed QA item plan; total-based evidence is frozen at submission.
        if (!"PATROL".equals(task.getInspectionType())
                && (task.getInspectionSamplingPlanJson() == null || task.getInspectionSamplingPlanJson().isBlank())) {
            return Map.of();
        }
        if (task.getInspectionSamplingPlanJson() == null || task.getInspectionSamplingPlanJson().isBlank())
            throw exception(PRO_PQC_SAMPLING_EVIDENCE_REQUIRED, task.getActiveOrderId(), task.getId());
        Map<String, MesQcSamplingPlan.Evidence> evidence =
                JsonUtils.parseObject(task.getInspectionSamplingPlanJson(), new TypeReference<LinkedHashMap<String,
                        MesQcSamplingPlan.Evidence>>() { });
        // Task generation serializes an empty map for FIRST/FINAL before total-based sampling is submitted.
        if (!"PATROL".equals(task.getInspectionType()) && evidence != null && evidence.isEmpty()) {
            return Map.of();
        }
        validateSampling(task, requireItems(task), evidence);
        return evidence;
    }

    // 只有原始七字段格式才是表 1 计划。含 AQL 字段但值损坏的新版证据不能按旧版解释。
    public static boolean isTableOnePlan(MesPqcInspectionTaskDO task, Set<String> items) {
        String json = task.getInspectionSamplingPlanJson();
        if (json == null || json.isBlank()) return false;
        var raw = JsonUtils.parseTree(json);
        if (!raw.isObject() || raw.isEmpty() || raw.size() != items.size()) return false;
        for (String code : items) {
            var row = raw.path(code);
            if (row.size() != 7 || !row.path("standard").isTextual() || !row.path("inspectionLevel").isTextual()
                    || !row.path("sampleCode").isTextual() || !row.path("fullInspection").isBoolean()
                    || !row.path("totalQuantity").isIntegralNumber() || !row.path("nominalSampleSize").isIntegralNumber()
                    || !row.path("inspectionQuantity").isIntegralNumber()) return false;
        }
        return true;
    }

    private static void validateLegacyTableOneEvidence(Map<String, MesQcSamplingPlan.Evidence> evidence,
                                                        Map<String, Integer> quantities) {
        Long lot = null;
        for (var entry : evidence.entrySet()) {
            var row = entry.getValue();
            if (row == null || row.totalQuantity() <= 0 || row.aql() != null
                    || !MesQcSamplingTable.STANDARD.equals(row.standard())
                    || row.inspectionLevel() == null || row.sampleCode() == null
                    || row.nominalSampleSize() == null || row.inspectionQuantity() <= 0) {
                throw new IllegalStateException("Legacy PQC Table 1 evidence is incomplete");
            }
            if (lot != null && lot != row.totalQuantity()) {
                throw new IllegalStateException("同一检验任务的旧版抽样批量不一致");
            }
            lot = row.totalQuantity();
            MesQcSamplingTable.LookupResult expected;
            try {
                expected = MesQcSamplingTable.lookup(row.totalQuantity(),
                        MesQcSamplingTable.InspectionLevel.valueOf(row.inspectionLevel()));
            } catch (RuntimeException ex) {
                throw new IllegalStateException("Legacy PQC Table 1 evidence has an invalid batch or level", ex);
            }
            if (!expected.sampleCode().equals(row.sampleCode())
                    || expected.nominalSampleSize() != row.nominalSampleSize()
                    || row.inspectionQuantity() != row.nominalSampleSize()
                    || row.fullInspection() != (row.inspectionQuantity() == row.totalQuantity())
                    || !Integer.valueOf(row.inspectionQuantity()).equals(quantities.get(entry.getKey()))) {
                throw new IllegalStateException("Legacy PQC Table 1 evidence does not match its frozen item plan");
            }
        }
    }

    public static Map<String, Integer> require(MesPqcInspectionTaskDO task) {
        requireSampling(task);
        Map<String, Integer> parsed = requireItems(task);
        if (!Integer.valueOf(parsed.values().stream().mapToInt(Integer::intValue).max().orElseThrow())
                .equals(task.getPlannedInspectionQuantity())) {
            throw new IllegalStateException("PQC task sampling quantity does not match its frozen item plan");
        }
        return parsed;
    }

    /** 分项任务只能使用本项的冻结计划；整组任务由提交时核对全部项目。 */
    public static boolean matchesTaskItem(MesPqcInspectionTaskDO task) {
        String code = task.getQaItemCode();
        return code == null || code.isBlank() || requireItems(task).keySet().equals(Set.of(code));
    }

    public static Map<String, Integer> requireItems(MesPqcInspectionTaskDO task) {
        if (task == null || task.getInspectionItemPlanJson() == null) {
            throw new IllegalStateException("PQC task has no frozen QA item sampling plan");
        }
        Map<String, Integer> parsed = JsonUtils.parseObject(task.getInspectionItemPlanJson(),
                new TypeReference<LinkedHashMap<String, Integer>>() { });
        validate(parsed);
        return Map.copyOf(parsed);
    }

    public static Map<String, Integer> requireDraftQuantities(MesPqcInspectionTaskDO task,
                                                                  Map<String, Integer> frozenPlan) {
        if (task == null || frozenPlan == null || frozenPlan.isEmpty()) {
            throw new IllegalStateException("PQC task has no frozen QA item sampling plan");
        }
        String json = task.getDraftInspectionItemQuantityJson();
        if (json == null || json.isBlank()) return Map.of();
        Map<String, Integer> parsed = JsonUtils.parseObject(json,
                new TypeReference<LinkedHashMap<String, Integer>>() { });
        if (parsed == null) throw new IllegalStateException("PQC item quantity draft is invalid");
        for (var entry : parsed.entrySet()) {
            Integer minimum = frozenPlan.get(entry.getKey());
            if (minimum == null || entry.getValue() == null || entry.getValue() < minimum) {
                throw new IllegalStateException("PQC item quantity draft does not match its frozen plan");
            }
        }
        return Map.copyOf(parsed);
    }

    public static String encode(Map<String, Integer> plan) {
        validate(plan);
        return JsonUtils.toJsonString(plan);
    }

    /** Actual sampling may be stricter; the frozen QA plan remains the minimum for each item. */
    public static boolean matchesActualQuantities(MesPqcInspectionTaskDO task,
                                                  Map<String, Integer> actual, Integer taskQuantity) {
        return matchesActualQuantities(task, actual, taskQuantity, require(task));
    }

    public static boolean matchesActualQuantities(MesPqcInspectionTaskDO task, Map<String, Integer> actual,
                                                  Integer taskQuantity, Map<String, Integer> plan) {
        return actual != null && plan.keySet().equals(actual.keySet())
                && plan.entrySet().stream().allMatch(entry -> actual.get(entry.getKey()) != null
                && actual.get(entry.getKey()) >= entry.getValue())
                && java.util.Objects.equals(taskQuantity, actual.values().stream()
                .filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).max().orElse(0));
    }

    public static boolean completeSamples(MesPqcInspectionTaskDO task, String itemCode,
                                          java.util.List<Integer> sampleNumbers) {
        return completeSamples(require(task).get(itemCode), sampleNumbers);
    }

    public static boolean completeSamples(Integer minimum, java.util.List<Integer> sampleNumbers) {
        return minimum != null && sampleNumbers != null && sampleNumbers.size() >= minimum
                && sampleNumbers.stream().allMatch(java.util.Objects::nonNull)
                && sampleNumbers.stream().sorted().toList().equals(java.util.stream.IntStream
                .rangeClosed(1, sampleNumbers.size()).boxed().toList());
    }

    private static void validateSampling(MesPqcInspectionTaskDO task, Map<String, Integer> quantities,
                                         Map<String, MesQcSamplingPlan.Evidence> evidence) {
        if (evidence == null || ("PATROL".equals(task.getInspectionType()) &&
                (evidence.isEmpty() || !evidence.keySet().equals(quantities.keySet())))) {
            throw new IllegalStateException("PQC sampling evidence does not match item plan");
        }
        if (!quantities.keySet().containsAll(evidence.keySet())) {
            throw new IllegalStateException("PQC sampling evidence does not match item plan");
        }
        if (!evidence.isEmpty() && isTableOnePlan(task, evidence.keySet())) {
            validateLegacyTableOneEvidence(evidence, quantities);
            return;
        }
        for (var entry : evidence.entrySet()) {
            var rule = entry.getValue();
            if (rule == null) throw new IllegalStateException("PQC matrix sampling evidence is empty");
            var expected = MesQcSamplingPlan.calculate(
                    java.math.BigDecimal.valueOf(rule.totalQuantity()), rule.inspectionLevel(), rule.aql());
            if (!expected.equals(rule) || !Integer.valueOf(rule.inspectionQuantity()).equals(quantities.get(entry.getKey())))
                throw new IllegalStateException("PQC matrix sampling evidence is inconsistent");
        }
    }

    private static void validate(Map<String, Integer> plan) {
        if (plan == null || plan.isEmpty() || plan.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank()
                        || entry.getValue() == null || entry.getValue() <= 0)) {
            throw new IllegalStateException("PQC item sampling plan must contain positive quantities for all items");
        }
    }
}
