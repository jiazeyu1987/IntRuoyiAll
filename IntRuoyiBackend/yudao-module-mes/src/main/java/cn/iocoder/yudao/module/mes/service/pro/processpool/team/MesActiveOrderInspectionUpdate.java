package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import com.alibaba.fastjson.JSON;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 比较项目而不是版本内的自增 ID。已签证据不改身份、不复制为新版本检验。 */
final class MesActiveOrderInspectionUpdate {
    private record Key(Long regulation, String process, String rule, String item) {}
    private record Source(Long version, Long process, String item, String type) {}
    private final Map<Long, MesQaInspectionRegulationProcessDO> processes = new LinkedHashMap<>();
    private final Map<Source, MesQaInspectionRegulationItemDO> items = new LinkedHashMap<>();
    final List<MesPqcInspectionTaskDO> patches = new ArrayList<>();
    final List<MesPqcInspectionTaskDO> additions = new ArrayList<>();
    final List<MesActiveOrderUpdate.Change> changes = new ArrayList<>();

    MesActiveOrderInspectionUpdate(List<MesQaInspectionRegulationProcessDO> processRows,
                                   List<MesQaInspectionRegulationItemDO> itemRows) {
        for (var process : processRows) {
            if (process.getProcessCode() == null || process.getProcessCode().isBlank()
                    || processes.put(process.getId(), process) != null) {
                throw invalidParamException("检验工序编码缺失或重复，不能更新");
            }
        }
        for (var item : itemRows) {
            var source = new Source(item.getRegulationVersionId(), item.getQaProcessId(),
                    item.getItemCode().trim(), MesTeamLeaderActiveOrderServiceImpl.normalizeInspectionType(item.getInspectionType()));
            if (items.put(source, item) != null) throw invalidParamException("检验项目重复：{}", item.getItemCode());
        }
    }

    void compare(MesProcessPoolActiveOrderDO order, Long targetRoute, Set<Long> frozenVersions,
                 List<MesPqcInspectionTaskDO> existing, List<MesPqcInspectionTaskDO> target) {
        Map<Key, MesPqcInspectionTaskDO> previous = new LinkedHashMap<>();
        for (var task : existing) {
            if (!Objects.equals(task.getActiveOrderId(), order.getId())
                    || !Objects.equals(task.getWorkOrderId(), order.getWorkOrderId())
                    || !Objects.equals(task.getRouteId(), order.getRouteId())
                    || !Objects.equals(task.currentRouteVersionId(), order.getRouteVersionId())
                    || !frozenVersions.contains(task.currentRegulationVersionId()) || task.getId() == null) {
                throw invalidParamException("检验任务与订单冻结版本不一致，不能更新");
            }
            if (!"CONFIRMED".equals(task.getTaskStatus()) && !"PENDING".equals(task.getTaskStatus())) {
                throw invalidParamException("检验任务 {} 处于 {}，请先处理复核或撤销状态", task.getId(), task.getTaskStatus());
            }
            if ("CONFIRMED".equals(task.getTaskStatus()) != (task.getSubmittedEventId() != null)) {
                throw invalidParamException("检验任务 {} 的提交证据异常", task.getId());
            }
            if (previous.put(key(task), task) != null) throw invalidParamException("旧检验计划中项目无法唯一对应");
        }
        var seen = new java.util.HashSet<Key>();
        for (var next : target) {
            Key key = key(next);
            if (!seen.add(key)) throw invalidParamException("新检验计划中项目无法唯一对应");
            var old = previous.remove(key);
            String name = processes.get(next.getQaProcessId()).getProcessName() + " · "
                    + item(next).getItemName() + "（" + next.getQaItemCode() + "）";
            if (old == null) {
                add(next, name, "新增检验");
                continue;
            }
            boolean sameVersion = Objects.equals(old.currentRegulationVersionId(), next.currentRegulationVersionId())
                    && Objects.equals(old.currentQaProcessId(), next.currentQaProcessId());
            boolean confirmed = "CONFIRMED".equals(old.getTaskStatus());
            if (!sameVersion && (!confirmed || !equivalent(old, next))) {
                retire(old);
                add(next, name, confirmed ? "要求变化，重新检验" : "更新待检任务");
                continue;
            }
            if (sameVersion && Objects.equals(order.getRouteVersionId(), targetRoute)) continue;
            var patch = new MesPqcInspectionTaskDO().setId(old.getId());
            if (confirmed) {
                patch.setPlanRouteVersionId(targetRoute).setPlanRegulationVersionId(next.currentRegulationVersionId())
                        .setPlanQaProcessId(next.currentQaProcessId());
                if (!sameVersion) changes.add(new MesActiveOrderUpdate.Change(name, "保留已检结果", "检验要求和抽样计划一致"));
            } else {
                patch.setRouteVersionId(targetRoute);
            }
            patches.add(patch);
        }
        for (var old : previous.values()) {
            if ("CONFIRMED".equals(old.getTaskStatus())) {
                throw invalidParamException("新版移除了已检项目 {}，请先由质量人员处理，不能直接移除", old.getQaItemCode());
            }
            retire(old);
            changes.add(new MesActiveOrderUpdate.Change(old.getQaItemCode(), "取消未检项目", "保留旧任务历史"));
        }
    }

    private void retire(MesPqcInspectionTaskDO old) {
        if ("PENDING".equals(old.getTaskStatus()) && (old.getDraftInspectionItemQuantityJson() != null
                || old.getSubmittedContentHash() != null || !Objects.equals(0, old.getActualInspectionQuantity()))) {
            throw invalidParamException("项目 {} 尚有草稿或提交记录，请先处理", old.getQaItemCode());
        }
        var patch = new MesPqcInspectionTaskDO().setId(old.getId()).setSuperseded(true);
        if ("PENDING".equals(old.getTaskStatus())) patch.setTaskStatus("CANCELLED");
        patches.add(patch);
    }

    private void add(MesPqcInspectionTaskDO next, String name, String action) {
        additions.add(next);
        changes.add(new MesActiveOrderUpdate.Change(name, action, "待检 " + next.getPlannedInspectionQuantity() + " 件"));
    }

    private Key key(MesPqcInspectionTaskDO task) {
        var process = processes.get(task.getQaProcessId());
        if (process == null || !Objects.equals(process.getRegulationVersionId(), task.getRegulationVersionId())
                || task.getQaRegulationId() == null || task.getQaItemCode() == null
                || !MesPqcInspectionItemPlan.require(task).keySet().equals(Set.of(task.getQaItemCode()))) {
            throw invalidParamException("检验任务缺少唯一工序或单项计划，不能更新");
        }
        return new Key(task.getQaRegulationId(), process.getProcessCode(), task.getInspectionRuleKey(), task.getQaItemCode());
    }

    private MesQaInspectionRegulationItemDO item(MesPqcInspectionTaskDO task) {
        var item = items.get(new Source(task.getRegulationVersionId(), task.getQaProcessId(),
                task.getQaItemCode(), task.getInspectionType()));
        if (item == null) throw invalidParamException("缺少检验项目定义：{}", task.getQaItemCode());
        return item;
    }

    private boolean equivalent(MesPqcInspectionTaskDO old, MesPqcInspectionTaskDO next) {
        if (!Objects.equals(old.getInspectionType(), next.getInspectionType())
                || !Objects.equals(old.getShiftCode(), next.getShiftCode())
                || !requirements(item(old)).equals(requirements(item(next)))) return false;
        // 已签巡检/末检使用提交时实际批量，不能与新建待检任务的默认批量直接比较。
        var evidence = MesPqcInspectionItemPlan.requireSampling(old).get(old.getQaItemCode());
        var rule = items.get(new Source(next.getRegulationVersionId(), next.getQaProcessId(),
                next.getQaItemCode(), "PATROL"));
        if (evidence != null) {
            if (rule == null || evidence.aql() == null || !Set.of("PATROL", "FINAL").contains(next.getInspectionType())) return false;
            return evidence.equals(MesQcSamplingPlan.calculate(java.math.BigDecimal.valueOf(evidence.totalQuantity()),
                    rule.getInspectionLevel(), rule.getAql()));
        }
        if ("FINAL".equals(next.getInspectionType()) && rule != null) return false;
        return MesPqcInspectionItemPlan.require(old).equals(MesPqcInspectionItemPlan.require(next))
                && MesPqcInspectionItemPlan.requireSampling(next).isEmpty();
    }

    private static Map<String, Object> requirements(MesQaInspectionRegulationItemDO item) {
        var fields = JSON.parseObject(JSON.toJSONString(item));
        // 仅排除版本内主键、排版和维护字段，方法、标准、限值、设备、抽样等任一变化都要重检。
        fields.keySet().removeAll(Set.of("id", "regulationVersionId", "qaProcessId", "itemSort",
                "createTime", "updateTime", "creator", "updater"));
        return fields;
    }
}
