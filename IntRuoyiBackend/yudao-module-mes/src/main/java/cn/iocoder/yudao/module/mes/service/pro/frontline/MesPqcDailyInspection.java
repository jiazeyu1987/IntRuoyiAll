package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID;

/** One command changes only one QA process. The first split can size both days atomically. */
public record MesPqcDailyInspection(@NotNull @Positive Long activeOrderId, @NotNull @Positive Long sourceTaskId,
                                    @NotNull LocalDate sourceDate, Long expectedDailyQuantity,
                                    @NotNull LocalDate productionDate, @NotNull @Positive Long quantity,
                                    @NotNull Boolean add, LocalDate initialDate, Long initialQuantity) {

    record Changes(List<MesPqcInspectionTaskDO> updates, List<MesPqcInspectionTaskDO> additions) {}

    Changes plan(List<MesPqcInspectionTaskDO> tasks, MesPqcSamplingRecalculation sampling, long orderQuantity) {
        var source = tasks.stream().filter(t -> sourceTaskId.equals(t.getId()) && activeOrderId.equals(t.getActiveOrderId())
                        && ("FIRST".equals(t.getInspectionType()) || "PATROL".equals(t.getInspectionType()))
                        && sourceDate.equals(t.getBusinessDate()) && Objects.equals(expectedDailyQuantity, t.getDailyProductionQuantity()))
                .findFirst().orElseThrow(() -> exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "工序或产量已更改，请刷新后重试"));
        var process = tasks.stream().filter(t -> activeOrderId.equals(t.getActiveOrderId())
                        && Objects.equals(source.currentRegulationVersionId(), t.currentRegulationVersionId())
                        && Objects.equals(source.currentQaProcessId(), t.currentQaProcessId())
                        && ("FIRST".equals(t.getInspectionType()) || "PATROL".equals(t.getInspectionType())))
                .toList();
        var day = process.stream().filter(t -> sourceDate.equals(t.getBusinessDate())).toList();
        if (day.stream().anyMatch(t -> "CANCELLED".equals(t.getTaskStatus())
                || t.getSubmittedEventId() == null && source.getSubmittedEventId() == null
                && !Objects.equals(t.getDailyProductionQuantity(), expectedDailyQuantity))) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "当天任务已撤销或产量不一致，请核对后重试");
        }
        boolean editable = day.stream().allMatch(t -> "PENDING".equals(t.getTaskStatus()) && t.getSubmittedEventId() == null);
        boolean split = add && editable && expectedDailyQuantity == null;
        if (!add && !editable) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "当天已有签名，不能修改生产日期或产量");
        }
        checkDay(productionDate, quantity);
        if (split) checkDay(initialDate, initialQuantity);
        else if (initialDate != null || initialQuantity != null) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "原日期的检验任务已变化，请刷新后重试");
        }
        if (productionDate.equals(initialDate) || process.stream().anyMatch(t ->
                (!sourceDate.equals(t.getBusinessDate()) || add && !split)
                && (productionDate.equals(t.getBusinessDate()) || t.getBusinessDate().equals(initialDate)))) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "本工序当天已有检验，请合并同一天的产量后修改原记录");
        }
        var changes = new Changes(new ArrayList<>(), new ArrayList<>());
        for (var task : day) {
            if (split || !add) {
                var update = new MesPqcInspectionTaskDO().setId(task.getId());
                configure(task, update, split ? initialDate : productionDate, split ? initialQuantity : quantity, sampling, orderQuantity);
                changes.updates().add(update);
            }
            if (add) {
                // A signed record may have been matched to an equivalent newer QA plan.
                var next = MesPqcInspectionTaskDO.builder()
                        .activeOrderId(activeOrderId).workOrderId(task.getWorkOrderId()).routeId(task.getRouteId())
                        .routeVersionId(task.currentRouteVersionId()).dccProjectCodeId(task.getDccProjectCodeId())
                        .qaRegulationId(task.getQaRegulationId()).regulationVersionId(task.currentRegulationVersionId())
                        .qaProcessId(task.currentQaProcessId())
                        .qaItemCode(task.getQaItemCode()).inspectionType(task.getInspectionType())
                        .inspectionRuleKey(task.getInspectionRuleKey()).roundNo(task.getRoundNo())
                        .shiftCode(task.getShiftCode()).inspectionGroupNo(task.getInspectionGroupNo())
                        .simulated(task.getSimulated()).simulationStage(task.getSimulationStage()).simulationRunId(task.getSimulationRunId())
                        .actualInspectionQuantity(0).taskStatus("PENDING").build();
                configure(task, next, productionDate, quantity, sampling, orderQuantity);
                changes.additions().add(next);
            }
        }
        return changes;
    }

    private static void checkDay(LocalDate date, Long total) {
        if (date == null || date.isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai"))) || total == null || total <= 0) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "请填写实际生产日期和当天合计产量，产量必须是正整数");
        }
    }

    private static void configure(MesPqcInspectionTaskDO source, MesPqcInspectionTaskDO target, LocalDate date,
                                  long total, MesPqcSamplingRecalculation sampling, long orderQuantity) {
        target.setBusinessDate(date).setDailyProductionQuantity(total);
        var plan = new LinkedHashMap<>(MesPqcInspectionItemPlan.require(source));
        if ("PATROL".equals(source.getInspectionType())) {
            var evidence = sampling.calculate(source, orderQuantity);
            if (!plan.keySet().equals(evidence.keySet())) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "巡检项目与抽样规则不一致");
            }
            evidence.forEach((code, rule) -> plan.put(code, rule.inspectionQuantity()));
            target.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
        }
        target.setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(plan));
        target.setPlannedInspectionQuantity(plan.values().stream().mapToInt(Integer::intValue).max().orElseThrow());
        if (target.getId() != null && source.getDraftInspectionItemQuantityJson() != null) {
            // Keep stricter quantities, but never let a previous draft override the new minimum.
            var draft = new LinkedHashMap<>(MesPqcInspectionItemPlan.requireDraftQuantities(
                    source, MesPqcInspectionItemPlan.require(source)));
            draft.entrySet().removeIf(entry -> entry.getValue() <= plan.get(entry.getKey()));
            target.setDraftInspectionItemQuantityJson(JsonUtils.toJsonString(draft));
        }
    }
}
