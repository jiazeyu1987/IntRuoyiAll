package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionLossCondition;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer;
import com.alibaba.fastjson.JSON;
import java.util.Objects;
import java.util.List;

/** Shared interpretation of the frozen HAS_ACTUAL_LOSS condition. */
public final class MesProEdhrConditionalLossRequirement {
    private MesProEdhrConditionalLossRequirement() { }

    public static boolean isConditionalLoss(MesProEdhrBatchExecutionTaskDO task) {
        return "CONDITIONAL_REQUIRED".equals(task.getRequiredPolicy())
                && "LOSS_REPORT".equals(task.getFormSlotType());
    }

    public static boolean required(MesProEdhrBatchExecutionTaskDO task, Boolean hasActualLoss) {
        if (!isConditionalLoss(task)) return !Boolean.FALSE.equals(task.getRequiredFlag());
        var condition = JSON.parseObject(task.getRequiredConditionJson());
        if (condition == null || !"HAS_ACTUAL_LOSS".equals(condition.getString("type"))) {
            throw new IllegalStateException("unsupported conditional loss form: " + task.getRequiredConditionJson());
        }
        // Absence of a formal decision never establishes no loss.
        return !Boolean.FALSE.equals(task.getRequiredFlag()) && !Boolean.FALSE.equals(hasActualLoss);
    }

    static Boolean processDecision(MesProEdhrBatchExecutionTaskDO task, MesCompletionBackfillReceipt receipt) {
        if (receipt == null) return null;
        if (receipt.getLossConditionFactsJson() == null || receipt.getLossConditionFactsJson().isBlank()) {
            throw new IllegalStateException("正式完工回执缺少逐工序损耗条件");
        }
        // Task identities use the published route, whereas conditions and blockers use the execution route.
        var snapshot = receipt.getFormalSourceSnapshotJson() == null ? null
                : MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(receipt.getFormalSourceSnapshotJson());
        Long mapped = null;
        if (snapshot != null) {
            for (var node : snapshot.path("snapshots")) {
                if (!node.hasNonNull("publishedRouteProcessId")
                        || !Objects.equals(task.getRouteProcessId(), node.get("publishedRouteProcessId").asLong())) continue;
                if (mapped != null || !Objects.equals(task.getProcessId(), node.path("processId").asLong())
                        || !node.hasNonNull("routeProcessId")) throw new IllegalStateException("冻结损耗工序映射不一致");
                mapped = node.get("routeProcessId").asLong();
            }
        }
        Long routeProcessId = mapped == null ? task.getRouteProcessId() : mapped;
        var facts = JSON.parseArray(receipt.getLossConditionFactsJson(), MesTeamLeaderActiveOrderCompletionLossCondition.class);
        var processFacts = facts.stream().filter(fact -> Objects.equals(task.getProcessId(), fact.getProcessId())
                && Objects.equals(routeProcessId, fact.getRouteProcessId())).toList();
        if (processFacts.isEmpty() && "PENDING".equals(receipt.getLossReportStatus()) && snapshot != null) {
            // Tx-B already verified the complete pending contract. Never waive another process's missing facts.
            for (var blocker : snapshot.path("pendingLossSources")) {
                if ("LOSS_SOURCE_NOT_FORMED".equals(blocker.path("blockerType").asText())
                        && Objects.equals(routeProcessId, blocker.path("routeProcessId").asLong())
                        && Objects.equals(task.getProcessId(), blocker.path("processId").asLong())) return null;
            }
        }
        if (processFacts.isEmpty() || processFacts.stream().anyMatch(fact -> fact.getHasActualLoss() == null)) {
            throw new IllegalStateException("工序缺少正式完工损耗条件：" + task.getProcessId());
        }
        return processFacts.stream().anyMatch(fact -> Boolean.TRUE.equals(fact.getHasActualLoss()));
    }

    public static Boolean formalDecision(List<MesProEdhrBatchExecutionOriginDO> origins) {
        if (origins == null || origins.isEmpty()) return null;
        if (origins.stream().anyMatch(origin -> Boolean.TRUE.equals(origin.getHasActualLoss()))) return true;
        return origins.stream().anyMatch(origin -> origin.getHasActualLoss() == null) ? null : false;
    }
}
