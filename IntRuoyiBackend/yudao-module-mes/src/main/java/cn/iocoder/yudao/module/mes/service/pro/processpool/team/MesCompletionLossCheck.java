package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import com.alibaba.fastjson2.JSONObject;

import java.util.List;
import java.util.Objects;

/** 只认旧版 Stage1 生成器的明确零损耗记录。不能用工序名称、进度或计划数量推断归属。 */
record MesCompletionLossCheck(List<MesOrderException> blockers, List<MesOrderException> pending,
                              String reviewKey, MesOrderException warning) {
    static final String LEGACY_SIMULATION = "STAGE1_SIMULATION_ZERO_REVIEW";

    // 这里只识别旧格式；之后仍必须通过统一的模拟会话签名核验、分配和复核校验。
    static boolean legacyZeroCandidate(MesTeamLeaderActiveOrderReleaseLossReportPlanCommand command,
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot, MesProProcessPoolEventDO event,
            MesProcessPoolReportAllocationDO allocation, JSONObject payload) {
        String run = event.getSimulationRunId();
        return command.isCompletionCheck() && allocation != null && payload != null
                && !payload.containsKey("activeOrderProcess") && !payload.containsKey("zeroLossConfirmed")
                && !payload.containsKey("lossDecision") && !payload.containsKey("hasActualLoss")
                && "SIMULATED_PRODUCTION_SUBMIT".equals(event.getTemplateType())
                && Boolean.TRUE.equals(event.getSimulated()) && Boolean.TRUE.equals(allocation.getSimulated())
                && "STAGE1".equals(event.getSimulationStage()) && "STAGE1".equals(allocation.getSimulationStage())
                && run != null && !run.isBlank() && run.equals(allocation.getSimulationRunId())
                && Boolean.TRUE.equals(payload.get("simulated")) && "STAGE1".equals(payload.get("simulationStage"))
                && run.equals(payload.get("simulationRunId")) && "active-order-simulate-completion".equals(payload.get("source"))
                && command.getTenantId().equals(event.getTenantId()) && command.getTenantId().equals(allocation.getTenantId())
                && command.getWorkOrderId().equals(event.getWorkOrderId())
                && command.getActiveOrderId().toString().equals(payload.getString("activeOrderId"))
                && snapshot.getRouteProcessId().toString().equals(payload.getString("routeProcessId"))
                && snapshot.getProcessId().toString().equals(payload.getString("processId"))
                && command.getProcessSnapshots().stream().filter(row -> row.getRouteProcessId().equals(snapshot.getRouteProcessId())
                        && row.getProcessId().equals(snapshot.getProcessId())).count() == 1
                && payload.get("lossQuantity") instanceof Number && payload.getBigDecimal("lossQuantity").signum() == 0
                && payload.get("lossDetails") instanceof List<?> details && details.isEmpty();
    }

    static boolean matchesReview(MesProProcessPoolEventDO event, MesProFeedbackDO feedback,
            MesProcessPoolSubmissionReviewDO review, MesProProcessPoolEventRevisionDO revision) {
        if (revision != null || review.getSourceRevisionId() != null || !Boolean.TRUE.equals(review.getSimulated())
                || !event.getTenantId().equals(review.getTenantId())
                || !"ACTIVE_ORDER_SIMULATION".equals(feedback.getChannel())
                || !MesProFeedbackStatusEnum.FINISHED.getStatus().equals(feedback.getStatus())
                || feedback.getLaborScrapQuantity() == null || feedback.getLaborScrapQuantity().signum() != 0
                || feedback.getMaterialScrapQuantity() == null || feedback.getMaterialScrapQuantity().signum() != 0
                || feedback.getOtherScrapQuantity() == null || feedback.getOtherScrapQuantity().signum() != 0
                || !"STAGE1".equals(review.getSimulationStage()) || !event.getSimulationRunId().equals(review.getSimulationRunId())
                || !Objects.equals(review.getLeaderUserId(), event.getSignatureUserId())) return false;
        var signature = JsonUtils.parseTree(review.getReviewSignatureSnapshotJson());
        return signature != null && signature.path("simulated").isBoolean() && signature.path("simulated").booleanValue()
                && "STAGE1".equals(signature.path("simulationStage").asText())
                && event.getSimulationRunId().equals(signature.path("simulationRunId").asText())
                && review.getReviewSignatureId().toString().equals(signature.path("signatureId").asText())
                && review.getLeaderUserId().toString().equals(signature.path("actorId").asText())
                && event.getId().toString().equals(signature.path("objectId").asText())
                && event.getId().toString().equals(signature.path("processPoolEventId").asText())
                && "TEAM_LEADER_REVIEW".equals(signature.path("actionType").asText())
                && "PRODUCTION_SUBMIT".equals(signature.path("eventType").asText())
                && "PRODUCTION".equals(signature.path("leaderType").asText())
                && "APPROVED".equals(signature.path("reviewStatus").asText());
    }

    static MesCompletionLossCheck inspect(MesTeamLeaderActiveOrderReleaseLossSourceReadResult result,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        var pending = new java.util.ArrayList<MesOrderException>();
        var blockers = new java.util.ArrayList<MesOrderException>();
        for (var b : result.getBlockers()) {
            String name = snapshots.stream().filter(s -> Objects.equals(s.getRouteProcessId(), b.getRouteProcessId())
                    && Objects.equals(s.getProcessId(), b.getProcessId())).map(MesProcessPoolActiveOrderProcessSnapshotDO::getProcessNameSnapshot)
                    .filter(Objects::nonNull).findFirst().orElse("损耗来源");
            String source = b.getObjectId() == null ? "" : "（" + b.getObjectType() + " #" + b.getObjectId() + "）";
            if (MesPendingLossFacts.missingFeedback(b)) {
                pending.add(new MesOrderException(b.getBlockerType(), name + source
                        + "：缺少已复核的生产反馈，损耗待核实，不按零损耗计算。"));
            } else {
                blockers.add(new MesOrderException(b.getBlockerType(), name + source + "：" + b.getReason() + "。" + b.getSuggestion()));
            }
        }
        if (!blockers.isEmpty()) return new MesCompletionLossCheck(List.copyOf(blockers), List.copyOf(pending), null, null);
        var legacy = result.getProcessSources().stream().filter(s -> LEGACY_SIMULATION.equals(s.getDeterminationMode())).toList();
        if (legacy.isEmpty()) return new MesCompletionLossCheck(List.of(), List.copyOf(pending), null, null);
        // 预览和锁定提交均从源记录重算。任何报工、分配或复核发生变化，均须重新核对。
        var key = DigestUtil.sha256Hex(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(
                JsonUtils.toJsonString(legacy)));
        var warning = new MesOrderException(LEGACY_SIMULATION, "有 " + legacy.size()
                + " 条旧版模拟报工缺少嵌套工序快照。已核对本单工序、分配及模拟会话，报工和反馈损耗均为 0。仅作模拟记录，不代表正式生产签名，须人工复核。");
        return new MesCompletionLossCheck(List.of(), List.copyOf(pending), key, warning);
    }
}
