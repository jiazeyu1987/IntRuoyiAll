package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesCompletionWithdrawalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineExecutionStateGuard;
import cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class MesActiveOrderCompletionWithdrawalService {
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper workOrders;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    private final MesCompletionWithdrawalMapper changes;
    private final MesTeamLeaderActiveOrderCompletionProgressPort progress;
    private final MesProEdhrWorkTaskService tasks;
    private final MesActiveOrderHandoffService handoffs;
    private final MesProEdhrNonconformanceReviewService reviews;
    private final MesReleaseRehearsalService rehearsals;
    private final MesPackagingLeaderAccess packaging;
    private final ApprovalAuthorityApi authority;
    private final GxpAuditService audit;
    private final MesReleaseAffectedStateCollector states;
    private final MesActiveOrderActionLog log;

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @MesWorkflowOperation("WITHDRAW_COMPLETION")
    public void withdraw(Long actor, Long orderId, Long applicationId, Integer expectedVersion, String reason) {
        require(actor != null && orderId != null && applicationId != null && expectedVersion != null && expectedVersion > 0
                        && (reason == null || reason.length() <= 200),
                "请核对申请信息");
        Long tenant = TenantContextHolder.getRequiredTenantId();
        // 和 PQC 决策使用相同的加锁顺序。首次读取只用于定位批次。
        audit.acquireLedgerLock();
        authority.lockTenantApprovalAuthority(tenant);
        var source = applications.selectById(applicationId);
        require(source != null && tenant.equals(source.getTenantId()) && orderId.equals(source.getActiveOrderId())
                && source.getBatchExecutionId() != null, "未找到本订单的完工申请");
        var batch = batches.selectByTenantIdAndIdForUpdate(tenant, source.getBatchExecutionId());
        var order = orders.selectByIdForUpdate(orderId);
        require(order != null && tenant.equals(order.getTenantId()) && "ACTIVE".equals(order.getActiveStatus())
                && "COMPLETED".equals(order.getBusinessStatus()) && order.getReleaseDecisionId() == null
                && order.getReleasedAt() == null && (actor.equals(order.getLeaderUserId()) || packaging.canAccess(actor, order)),
                "订单已变化或不在当前班长的办理范围内，请刷新");
        var work = workOrders.selectByIdForUpdate(order.getWorkOrderId());
        require(MesFrontlineExecutionStateGuard.isExecutableWorkOrder(work, tenant), "生产工单已冻结、关闭或放行，不能撤销完工");
        var rounds = applications.selectListByActiveOrderIdsForUpdate(List.of(orderId)).stream()
                .filter(row -> !MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN.equals(row.getApplicationStatus()))
                .filter(row -> !(MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(row.getApplicationStatus())
                        && !Objects.equals(source.getBatchExecutionId(), row.getBatchExecutionId())
                        && changes.countRetiredCompletionHistory(tenant, row.getId(), orderId, work.getId()) == 1)).toList();
        var app = rounds.stream().filter(row -> applicationId.equals(row.getId())).findFirst().orElse(null);
        require(app != null && tenant.equals(app.getTenantId())
                && orderId.equals(app.getActiveOrderId()) && work.getId().equals(app.getWorkOrderId())
                && expectedVersion.equals(app.getVersion()) && app.getPqcReleaseWorkTaskId() != null
                && MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(app.getApplicationStatus())
                && app.getPqcDecision() == null && app.getReleaseTransactionId() == null && !rehearsals.hasPqcSignature(app),
                "申请已变化或PQC已处理，请刷新订单");
        require(batch != null && batch.getId().equals(app.getBatchExecutionId()) && tenant.equals(batch.getTenantId())
                && work.getId().equals(batch.getWorkOrderId()) && Objects.equals(work.getBatchCode(), batch.getBatchCode())
                && Objects.equals(app.getBatchCode(), batch.getBatchCode()), "本次申请与生产批次不一致");
        reviews.ensureWorkOrderNotFrozen(work.getId(), "撤销完工");
        require(!reviews.isBatchFrozen(batch.getId()), "该批次正在进行不合格评审，不能撤销完工");

        var receipt = receipts.selectByActiveOrderIdForUpdate(orderId);
        require(receipt != null && receipt.getId() != null && tenant.equals(receipt.getTenantId())
                && orderId.equals(receipt.getActiveOrderId()) && work.getId().equals(receipt.getWorkOrderId())
                && receipt.getCompletedBy() != null && receipt.getCompletedAt() != null
                && receipt.getCompletedVersion() != null && app.getSourceSnapshotHash() != null
                && order.getRouteId() != null && order.getRouteVersionId() != null
                && order.getRouteId().equals(receipt.getRouteId()) && order.getRouteVersionId().equals(receipt.getRouteVersionId())
                && order.getRouteId().equals(app.getRouteId()) && order.getRouteVersionId().equals(app.getRouteVersionId())
                && order.getRouteId().equals(batch.getRouteId()) && order.getRouteVersionId().equals(batch.getRouteVersionId())
                && receipt.getBatchRecordId() != null && receipt.getProcessInspectionId() != null
                && receipt.getBatchCode() != null && receipt.getBatchCode().equals(batch.getBatchCode())
                && "BACKFILL_SUCCEEDED".equals(receipt.getReceiptStatus())
                && MesTeamLeaderActiveOrderCompletionReceiptHash.compute(receipt).equals(receipt.getReceiptHash())
                && batch.getId().equals(states.completionBatchId(receipt.getId())), "完工回执与本次申请不一致，不能撤销");
        var chain = requireCompletionChain(app, rounds, receipt);
        require(MesOrderException.confirmedIncomplete(receipt.getFormalSourceSnapshotJson(), MesOrderException.PQC_INCOMPLETE),
                "仅可撤销检验未完成时提交的完工申请");
        var production = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer
                .parseExact(receipt.getFormalSourceSnapshotJson()).path("completions");
        require(production.isArray(), "完工回执缺少工序来源，不能撤销");
        var percent = progress.read(actor, order).getInspectionProgressPercent();
        require(percent != null && percent.signum() >= 0 && percent.compareTo(BigDecimal.valueOf(100)) < 0,
                "当前检验进度不满足撤销条件，请刷新订单");

        String note = reason == null || reason.isBlank() ? null : reason.trim();
        var before = snapshot(app, receipt, MesReleaseFlowStatus.PQC_RELEASE_PENDING, expectedVersion);
        require(changes.withdraw(tenant, orderId, applicationId, expectedVersion, actor) == 1, "申请已变化，请刷新订单");
        tasks.cancelPqcReleaseTaskForWithdrawal(app, note);
        String context = "ACTIVE_ORDER_COMPLETION:" + orderId + ":" + receipt.getId();
        int retired = chain.size() == 1
                ? changes.retireGeneratedBatch(tenant, batch.getId(), context, actor, app.getPqcReleaseWorkTaskId())
                : changes.retireRevokedReleaseBatch(tenant, batch.getId(), context, actor, orderId, work.getId(),
                        app.getSourceSnapshotHash(), chain.stream().map(MesProcessPoolActiveOrderReleaseApplicationDO::getId).toList());
        require(retired == 1, "本轮批次已进入后续处理或存在变更申请，不能撤销完工");
        require(changes.retireBackfills(tenant, orderId, work.getId(), applicationId, receipt.getBatchRecordId(),
                receipt.getProcessInspectionId(), receipt.getLossRecordId()) == (receipt.getLossRecordId() == null ? 2 : 3),
                "本轮完工资料不完整，不能撤销");
        require(changes.retireReceipt(tenant, orderId, receipt.getId(), applicationId) == 1, "完工回执已变化，请刷新订单");
        require(changes.detachProduction(tenant, work.getId(), receipt.getBatchRecordId(), actor) == production.size(),
                "本轮工序回填记录已变化，不能撤销");
        require(changes.resume(tenant, orderId, order.getVersion(), actor) == 1, "订单状态已变化，请刷新订单");
        handoffs.resumeAfterWithdrawal(orderId, actor, receipt.getId(), receipt.getCompletedAt());
        var details = new java.util.LinkedHashMap<String, Object>();
        details.put("reason", note);
        details.put("applicationId", applicationId);
        details.put("receiptId", receipt.getId());
        details.put("batchExecutionId", batch.getId());
        details.put("inspectionProgressPercent", percent);
        log.record(actor, orderId, "WITHDRAW_COMPLETION", details);
        audit.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId("mes.pqc-release.withdraw")
                .subjectId("MES_PQC_RELEASE_APPLICATION:" + applicationId).subjectVersion(String.valueOf(expectedVersion + 1))
                .reason(note).reasonCode("MES_PQC_RELEASE_WITHDRAW").reasonSource(note == null ? "SYSTEM" : "USER")
                .beforeState(before).afterState(snapshot(app, receipt, MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN, expectedVersion + 1))
                .idempotencyKey("PQC_RELEASE_WITHDRAW:" + applicationId).requestId("MES-PQC-WITHDRAW:" + applicationId)
                .resultStatus("SUCCESS").sourceType("SERVICE_METHOD")
                .sourceLocator(MesActiveOrderCompletionWithdrawalService.class.getName() + "#withdraw")
                .links(List.of(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER", orderId.toString(), null, null),
                        new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION", applicationId.toString(),
                                expectedVersion.toString(), app.getSourceSnapshotHash()),
                        new GxpAuditRelation("SOURCE", "BATCH_EXECUTION", batch.getId().toString(), null, null),
                        new GxpAuditRelation("WORK_TASK", "EDHR_WORK_TASK", app.getPqcReleaseWorkTaskId().toString(), null, null)))
                .evidences(List.of(new GxpAuditEvidence("FORMAL_RELEASE_APPLICATION", applicationId.toString(),
                        expectedVersion.toString(), app.getSourceSnapshotHash(), "PQC_RELEASE"),
                        new GxpAuditEvidence("COMPLETION_RECEIPT", receipt.getId().toString(),
                                String.valueOf(receipt.getCompletedVersion()), receipt.getReceiptHash(), "PQC_RELEASE")))
                .build());
    }

    // A reopened PQC round keeps the original completion source. Only its exact revoked ancestors
    // may accompany the current pending round. Earlier withdrawn completion rounds are excluded.
    static List<MesProcessPoolActiveOrderReleaseApplicationDO> requireCompletionChain(
            MesProcessPoolActiveOrderReleaseApplicationDO current,
            List<MesProcessPoolActiveOrderReleaseApplicationDO> rounds,
            MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        var remaining = new java.util.HashMap<Long, MesProcessPoolActiveOrderReleaseApplicationDO>();
        for (var row : rounds) require(remaining.put(row.getId(), row) == null, "放行申请轮次重复");
        var chain = new java.util.ArrayList<MesProcessPoolActiveOrderReleaseApplicationDO>();
        var row = current;
        while (row != null) {
            require(remaining.remove(row.getId()) != null && Objects.equals(current.getTenantId(), row.getTenantId())
                    && Objects.equals(current.getActiveOrderId(), row.getActiveOrderId())
                    && Objects.equals(current.getWorkOrderId(), row.getWorkOrderId())
                    && Objects.equals(current.getBatchExecutionId(), row.getBatchExecutionId())
                    && Objects.equals(current.getBatchCode(), row.getBatchCode())
                    && Objects.equals(current.getRouteId(), row.getRouteId())
                    && Objects.equals(current.getRouteVersionId(), row.getRouteVersionId())
                    && Objects.equals(current.getSourceSnapshotHash(), row.getSourceSnapshotHash())
                    && Objects.equals(receipt.getCompletedBy(), row.getAppliedBy()), "放行历史与原完工来源不一致");
            if (!row.getId().equals(current.getId())) {
                require(MesReleaseFlowStatus.PQC_APPROVAL_REVOKED.equals(row.getApplicationStatus())
                        && "APPROVE".equals(row.getPqcDecision()) && row.getPqcDecidedBy() != null
                        && row.getPqcDecidedAt() != null && row.getPqcReleaseWorkTaskId() != null,
                        "存在未撤销或不完整的生产放行历史");
            }
            chain.add(row);
            String key = row.getRequestIdempotencyKey();
            if (key == null || !key.startsWith("PQC_REOPEN:")) break;
            String previous = key.substring("PQC_REOPEN:".length());
            require(previous.matches("[1-9][0-9]*"), "生产放行重开来源不完整");
            final Long previousId;
            try { previousId = Long.valueOf(previous); }
            catch (NumberFormatException ex) { throw invalidParamException("生产放行重开来源不完整"); }
            row = remaining.get(previousId);
            require(row != null, "缺少已撤销的生产放行历史");
        }
        require(remaining.isEmpty(), "订单已有其他放行记录，不能撤销完工");
        return List.copyOf(chain);
    }

    private GxpAuditStateEnvelope snapshot(MesProcessPoolActiveOrderReleaseApplicationDO app,
            MesProcessPoolActiveOrderCompletionReceiptDO receipt, String status, int version) {
        var state = states.captureWithdrawal(app.getActiveOrderId(), app.getWorkOrderId(),
                app.getBatchExecutionId(), app.getId(), receipt.getId());
        return GxpAuditStateEnvelope.builder().state(status).objectVersion(String.valueOf(version))
                .canonicalJson(JsonUtils.toJsonString(state)).build();
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw invalidParamException(reason);
    }
}
