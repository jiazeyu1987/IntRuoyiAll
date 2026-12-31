package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderReleaseApplicationPersistenceService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus.*;

@Service
@RequiredArgsConstructor
public class MesPqcProductionReleaseRevocationService {
    private final GxpAuditService audit;
    private final ApprovalAuthorityApi authority;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper workOrders;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrWorkTaskMapper tasks;
    private final MesProEdhrWorkTaskService taskService;
    private final MesProEdhrReleaseServiceImpl releases;
    private final MesEdhrBatchLifecycleGuard lifecycle;
    private final MesProEdhrNonconformanceReviewService reviews;
    private final MesProductionReleaseRequiredCandidateResolver candidates;
    private final MesTeamLeaderActiveOrderReleaseApplicationPersistenceService persistence;
    private final MesReleaseAffectedStateCollector states;

    public record Request(@NotNull @Positive Long applicationId, @NotNull @Positive Long pqcReleaseWorkTaskId,
                          @NotNull @Positive Integer expectedVersion, @Size(max = 200) String reason) {}

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long revoke(Long actor, Request request) {
        require(actor != null && request != null && (request.reason() == null || request.reason().length() <= 200),
                "请核对生产放行申请");
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        // 同生产签批和上市审批的加锁顺序。首次查询仅定位批次，锁定后重读决定。
        audit.acquireLedgerLock();
        authority.lockTenantApprovalAuthority(tenant);
        var source = applications.selectById(request.applicationId());
        require(source != null && tenant.equals(source.getTenantId()) && source.getBatchExecutionId() != null,
                "未找到当前租户的生产放行申请");
        var batch = batches.selectByTenantIdAndIdForUpdate(tenant, source.getBatchExecutionId());
        var order = orders.selectByIdForUpdate(source.getActiveOrderId());
        var work = workOrders.selectByIdForUpdate(source.getWorkOrderId());
        var app = applications.selectByIdForUpdate(request.applicationId());
        requireRevocable(app, actor, request, tenant);
        require(batch != null && order != null && work != null && tenant.equals(batch.getTenantId())
                && tenant.equals(order.getTenantId()) && tenant.equals(work.getTenantId())
                && batch.getId().equals(app.getBatchExecutionId()) && order.getId().equals(app.getActiveOrderId())
                && work.getId().equals(order.getWorkOrderId()) && work.getId().equals(batch.getWorkOrderId())
                && work.getId().equals(app.getWorkOrderId()) && Objects.equals(batch.getBatchCode(), app.getBatchCode())
                && "ACTIVE".equals(order.getActiveStatus()) && "COMPLETED".equals(order.getBusinessStatus())
                && order.getReleaseDecisionId() == null && order.getReleasedAt() == null
                && work.getReleaseDecisionId() == null && work.getReleasedAt() == null
                && List.of(0, 10, 20).contains(batch.getStatus()), "工单或批次已变更、冻结或上市放行，不能撤销");
        var latest = applications.selectLatestByActiveOrderId(order.getId());
        require(latest != null && app.getId().equals(latest.getId()), "不能撤销历史轮次的生产放行");
        var task = tasks.selectByIdAndTenantForUpdate(app.getPqcReleaseWorkTaskId(), tenant);
        require(task != null
                && "PQC_PRODUCTION_RELEASE".equals(task.getTaskType()) && "RELEASE_APPLICATION".equals(task.getBusinessScopeType())
                && app.getId().equals(task.getBusinessScopeId()) && work.getId().equals(task.getWorkOrderId())
                && batch.getId().equals(task.getBatchExecutionId()) && "DONE".equals(task.getStatus())
                && "APPROVE".equals(task.getReason()) && app.getPqcDecidedAt().equals(task.getCompletedAt())
                && task.getCandidateUserSnapshot() != null && Arrays.stream(task.getCandidateUserSnapshot().split(","))
                .map(String::trim).anyMatch(app.getPqcDecidedBy().toString()::equals), "原生产放行任务与签署记录不一致");
        require(Arrays.stream(task.getCandidateUserSnapshot().split(",")).map(String::trim)
                        .anyMatch(actor.toString()::equals)
                && candidates.resolveRequiredCandidates(tenant, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER)
                        .candidateUserIds().contains(actor), "当前人员不在生产放行候选办理范围内");
        lifecycle.requireReleaseAllowed(batch.getId());
        reviews.ensureWorkOrderNotFrozen(work.getId(), "撤销生产放行");
        reviews.ensureBatchNotFrozen(batch.getId(), "撤销生产放行");
        var before = capture(app, app.getApplicationStatus(), app.getVersion());
        if (MANAGER_RELEASE_PENDING.equals(app.getApplicationStatus())) {
            releases.withdrawPendingMarketForPqc(app, batch, actor, "生产放行已撤销，关联申请 " + app.getId());
        } else {
            require(app.getReleaseApprovalWorkTaskId() == null && app.getReleaseTransactionId() == null,
                    "放行资料与上市审批状态不一致，请刷新");
        }
        cancelOpenDuties(app, reason);
        require(applications.compareAndSetStatus(app.getId(), app.getVersion(), app.getApplicationStatus(),
                PQC_APPROVAL_REVOKED) == 1, "生产放行已变化，请刷新");
        var next = reopen(app, tenant, actor);
        audit.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId("mes.pqc.production-release.revoke")
                .subjectId("MES_PQC_RELEASE_APPLICATION:" + app.getId()).subjectVersion(String.valueOf(app.getVersion() + 1))
                .beforeState(before).afterState(capture(app, PQC_APPROVAL_REVOKED, app.getVersion() + 1))
                .reason(reason).reasonCode("PQC_APPROVAL_REVOKED").reasonSource(reason == null ? "SYSTEM" : "USER")
                .idempotencyKey("PQC_REVOKE:" + app.getId()).requestId("PQC_REVOKE:" + app.getId())
                .sourceType("SERVICE_METHOD").sourceLocator(MesPqcProductionReleaseRevocationService.class.getName() + "#revoke")
                .resultStatus("SUCCESS").links(List.of(
                        new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION", app.getId().toString(),
                                app.getVersion().toString(), app.getSourceSnapshotHash()),
                        new GxpAuditRelation("RESULT", "RELEASE_APPLICATION", next.toString(), "2", app.getSourceSnapshotHash())))
                .build());
        return next;
    }

    static void requireRevocable(MesProcessPoolActiveOrderReleaseApplicationDO app, Long actor, Request request, Long tenant) {
        require(app != null && tenant.equals(app.getTenantId()) && app.getId().equals(request.applicationId())
                && app.getApplicationStatus() != null && MesReleaseFlowStatus.isAllowedTransition(
                app.getApplicationStatus(), PQC_APPROVAL_REVOKED) && "APPROVE".equals(app.getPqcDecision())
                && app.getPqcDecidedAt() != null && app.getPqcDecidedBy() != null && app.getQaClosureReviewId() == null
                && request.expectedVersion().equals(app.getVersion())
                && request.pqcReleaseWorkTaskId().equals(app.getPqcReleaseWorkTaskId()),
                "申请已变化，仅可在上市放行前撤销当前生产放行，请刷新");
    }

    private void cancelOpenDuties(MesProcessPoolActiveOrderReleaseApplicationDO app, String reason) {
        var open = tasks.selectList(new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .apply("tenant_id = {0}", app.getTenantId())
                .eq(MesProEdhrWorkTaskDO::getBatchExecutionId, app.getBatchExecutionId())
                .in(MesProEdhrWorkTaskDO::getStatus, "TODO", "DOING", "OVERDUE")
                .and(q -> q.nested(upload -> upload.eq(MesProEdhrWorkTaskDO::getTaskType, "DOSSIER_COMPLETE")
                        .eq(MesProEdhrWorkTaskDO::getResponsibilitySourceType, MesReleaseAttachmentUploadService.SOURCE)
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "ACTIVE_ORDER_DOSSIER")
                        .eq(MesProEdhrWorkTaskDO::getBusinessScopeId, app.getActiveOrderId())
                        .eq(MesProEdhrWorkTaskDO::getReviewSourceId, app.getId()))
                        .or().nested(report -> report.eq(MesProEdhrWorkTaskDO::getTaskType, "FILL")
                                .eq(MesProEdhrWorkTaskDO::getBusinessScopeType, "RELEASE_REPORT_NODE")))
                .last("FOR UPDATE"));
        for (var duty : open) {
            require(tasks.updateById(new MesProEdhrWorkTaskDO().setId(duty.getId()).setStatus("CANCELED")
                    .setCompletedAt(LocalDateTime.now()).setReason(reason)) == 1, "放行资料待办已变化，请刷新");
            taskService.revokeRuntimeTaskEntitlement(duty);
        }
    }

    // 复用原完工来源，新建独立申请和待办，不改写已签署的决定、附件和任务。
    private Long reopen(MesProcessPoolActiveOrderReleaseApplicationDO app, Long tenant, Long actor) {
        String key = "PQC_REOPEN:" + app.getId();
        var pending = new MesProcessPoolActiveOrderReleaseApplicationDO()
                .setActiveOrderId(app.getActiveOrderId()).setWorkOrderId(app.getWorkOrderId())
                .setWorkOrderCode(app.getWorkOrderCode()).setBatchCode(app.getBatchCode()).setProductId(app.getProductId())
                .setRouteId(app.getRouteId()).setRouteVersionId(app.getRouteVersionId())
                .setApplicationStatus(PQC_RELEASE_PENDING).setVersion(1).setSourceSnapshotHash(app.getSourceSnapshotHash())
                .setAppliedBy(app.getAppliedBy()).setAppliedAt(LocalDateTime.now())
                .setRequestIdempotencyKey(key).setBusinessIdempotencyKey(DigestUtil.sha256Hex(key))
                .setRemark("撤销生产放行后重新待审，原申请 " + app.getId());
        var next = persistence.persistPending(pending,
                candidates.resolveRequiredCandidates(tenant, MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER), actor);
        require(next.getApplicationId() != null && next.getPqcReleaseWorkTaskId() != null
                && applications.bindP3BatchExecution(next.getApplicationId(), next.getVersion(), app.getBatchExecutionId()) == 1,
                "无法恢复待生产放行申请");
        return next.getApplicationId();
    }

    private GxpAuditStateEnvelope capture(MesProcessPoolActiveOrderReleaseApplicationDO app, String status, int version) {
        var snapshot = states.capture(app.getBatchExecutionId(), app.getId(), app.getReleaseTransactionId(), null, false);
        return GxpAuditStateEnvelope.builder().state(status).objectVersion(String.valueOf(version))
                .canonicalJson(JsonUtils.toJsonString(snapshot)).build();
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw invalidParamException(message);
    }
}
