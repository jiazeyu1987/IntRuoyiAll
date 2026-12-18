package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.businessapproval.model.*;
import cn.iocoder.yudao.module.bpm.businessapproval.service.BusinessApprovalEffectExecutor;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.version.MesProRouteVersionCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductMigrationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteVersionSnapshotIdentityWriter.toSnapshotJson;

/** 只有 BPM 的受理、终审事件能推进已提交的迁移。普通版本入口看不到可单独发布的迁移候选。 */
@Component
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class MesProRouteProductMigrationApproval implements BusinessApprovalEffectExecutor {
    static final String OBJECT_TYPE = "ROUTE_PRODUCT_MIGRATION";
    static final String CODE = "MES_ROUTE_PRODUCT_MIGRATION_PUBLISH";
    static final String PROCESS = "mes-route-batch-change-approval-v1";

    private final MesProRouteProductMigrationService service;
    private final MesProRouteVersionMapper versions;
    private final MesProRouteProductMapper products;
    private final ObjectProvider<MesProRouteVersionWorkflowService> workflow;
    private final ObjectProvider<MesProRouteVersionLifecycleService> lifecycle;
    private final MesProRouteControlledContentAdapter content;
    private final MesProRouteDeviceIdentitySnapshotService devices;
    private final PermissionApi permissions;

    @Override public String getExecutorCode() { return CODE; }
    @Override public String getBpmProcessDefinitionKey() { return PROCESS; }

    @Override
    public void precheck(BusinessApprovalContext context) {
        service.verifyAll(service.members(requireContext(context, "DRAFT")), List.of(context.getApplicantUserId()));
    }

    @Override
    public BusinessApprovalEffectResult executeDirect(BusinessApprovalContext context, BusinessApprovalRequest request) {
        throw invalidParamException("跨路线产品迁移不能直接生效，请提交审批");
    }

    @Override
    public BusinessApprovalEffectResult markPending(BusinessApprovalContext context, BusinessApprovalRequest request) {
        var draft = requireContext(context, "DRAFT");
        requireBpm(request);
        var submitted = LocalDateTime.now();
        for (var row : service.members(draft)) {
            service.requireDraftProjects(row, context.getApplicantUserId());
            row.setApplicantId(context.getApplicantUserId());
            if (row == draft) row.setApprovalRequestId(request.getRequestId());
            row.setProcessInstanceId(request.getProcessInstanceId());
            row.setSubmittedTime(submitted);
            service.save(row, "PENDING");
        }
        return BusinessApprovalEffectResult.pending("PENDING");
    }

    @Override
    public BusinessApprovalEffectResult executeApproved(BusinessApprovalContext context, BusinessApprovalRequest request, Long actor) {
        var draft = pending(context, request, actor);
        if (actor.equals(draft.getApplicantId()) || !permissions.getUserIdsWithAllPermissions(List.of(actor),
                "mes:pro-route:version-publish", "bpm:task:update").contains(actor)) {
            throw invalidParamException("须由有路线发布和审批权限的其他审批人通过迁移");
        }
        if (!permissions.getUserIdsWithAllPermissions(List.of(draft.getApplicantId()), "mes:pro-route:update",
                "mes:pro-route:version-create", "mes:pro-route:version-submit").contains(draft.getApplicantId())) {
            throw invalidParamException("提交人已没有产品迁移权限");
        }
        var rows = service.members(draft);
        var plans = service.verifyAll(rows, List.of(draft.getApplicantId(), actor));
        // 先准备全部版本，再按来源、各目标顺序发布，失败回滚整个审批事务。
        Long source = prepare(plans.get(0).source(), draft, actor);
        var targets = new LinkedHashMap<Long, Long>();
        for (var plan : plans) {
            targets.computeIfAbsent(plan.target().active().getRouteId(), id -> prepare(plan.target(), draft, actor));
        }
        publish(source, actor);
        targets.values().forEach(id -> publish(id, actor));
        for (var row : rows) {
            var owners = products.selectListByItemId(row.getItemId());
            if (owners.size() != 1 || !row.getTargetRouteId().equals(owners.get(0).getRouteId())) {
                throw invalidParamException(row.getItemCode() + " 迁移后正式归属核对失败");
            }
            row.setDecisionBy(actor);
            row.setPublishedSourceVersionId(source);
            row.setPublishedTargetVersionId(targets.get(row.getTargetRouteId()));
            service.save(row, "APPLIED");
        }
        return BusinessApprovalEffectResult.completed("APPLIED");
    }

    private Long prepare(MesProRouteProductMigrationPlan.Side side, MesProRouteProductMigrationDO draft, Long actor) {
        var command = new MesProRouteVersionCreateReqVO();
        command.setRouteId(side.active().getRouteId());
        command.setSourceRouteVersionId(side.active().getId());
        command.setChangeReason("产品迁移 #" + draft.getId() + "：" + draft.getReason());
        var candidate = workflow.getObject().createCandidate(command);
        if (!"DRAFT".equals(candidate.getLifecycleStatus()) || !Boolean.FALSE.equals(candidate.getActive())
                || !side.active().getId().equals(candidate.getSourceRouteVersionId())
                || !side.active().getRouteId().equals(candidate.getRouteId())) throw invalidParamException("路线候选版本冲突");
        // 以已核对的原正式版本为准，不把审批期间的其他当前配置捎入本次发布。
        side.root().put("routeVersionId", side.active().getId());
        var update = new MesProRouteVersionDO();
        update.setId(candidate.getId());
        MesProRouteVersionSnapshotIdentityWriter.apply(update, toSnapshotJson(side.root()));
        if (versions.updateById(update) != 1) throw invalidParamException("迁移版本保存失败");
        devices.captureDraft(candidate.getId());
        candidate.setRouteSnapshotJson(update.getRouteSnapshotJson());
        candidate.setRouteSnapshotSha256(update.getRouteSnapshotSha256());
        content.recordSubmitted(candidate, draft.getApplicantId(), draft.getProcessInstanceId());
        update = new MesProRouteVersionDO();
        update.setId(candidate.getId());
        update.setSubmittedBy(draft.getApplicantId());
        update.setSubmittedTime(draft.getSubmittedTime());
        update.setApprovalProcessInstanceId(draft.getProcessInstanceId());
        update.setLifecycleStatus("READY_TO_PUBLISH");
        if (versions.updateById(update) != 1) throw invalidParamException("迁移版本审批状态保存失败");
        candidate.setApprovalProcessInstanceId(draft.getProcessInstanceId());
        candidate.setLifecycleStatus("READY_TO_PUBLISH");
        content.recordApproved(candidate, actor, "BUSINESS_APPROVAL:" + draft.getApprovalRequestId() + ":APPROVED:" + candidate.getId());
        return candidate.getId();
    }

    private void publish(Long id, Long actor) {
        var result = lifecycle.getObject().publishCandidate(id, actor);
        if (result == null || !id.equals(result.getId()) || !Boolean.TRUE.equals(result.getActive())
                || !"ACTIVE".equals(result.getLifecycleStatus())) throw invalidParamException("迁移未能发布所有路线");
    }

    @Override
    public BusinessApprovalEffectResult reject(BusinessApprovalContext context, BusinessApprovalRequest request, Long actor, String reason) {
        var draft = pending(context, request, actor);
        for (var row : service.members(draft)) {
            service.requireDraftProjects(row, actor);
            row.setDecisionBy(actor);
            row.setDecisionReason(reason);
            service.save(row, "REJECTED");
        }
        return BusinessApprovalEffectResult.rejected("REJECTED");
    }

    @Override
    public BusinessApprovalEffectResult cancel(BusinessApprovalContext context, BusinessApprovalRequest request, Long actor, String reason) {
        var draft = pending(context, request, actor);
        for (var row : service.members(draft)) {
            service.requireDraftProjects(row, actor);
            row.setDecisionBy(actor);
            row.setDecisionReason(reason);
            service.save(row, "CANCELLED");
        }
        return BusinessApprovalEffectResult.cancelled("CANCELLED");
    }

    private MesProRouteProductMigrationDO pending(BusinessApprovalContext context, BusinessApprovalRequest request, Long actor) {
        requireBpm(request);
        var row = requireContext(context, "PENDING");
        if (actor == null || actor <= 0 || !request.getRequestId().equals(row.getApprovalRequestId())
                || !request.getProcessInstanceId().equals(row.getProcessInstanceId())
                || !context.getApplicantUserId().equals(row.getApplicantId())) throw invalidParamException("迁移审批单或操作人不匹配");
        row.setDecisionBy(actor);
        return row;
    }

    private void requireBpm(BusinessApprovalRequest request) {
        if (request == null || request.getRequestId() == null || request.getProcessInstanceId() == null
                || request.getProcessInstanceId().isBlank() || !TenantContextHolder.getRequiredTenantId().equals(request.getTenantId())
                || request.getPolicyMode() != BusinessApprovalPolicyMode.BPM_REQUIRED
                || !CODE.equals(request.getEffectExecutorCode()) || !PROCESS.equals(request.getProcessDefinitionKey())) {
            throw invalidParamException("产品迁移审批流程身份无效");
        }
    }

    private MesProRouteProductMigrationDO requireContext(BusinessApprovalContext context, String status) {
        if (context == null || !TenantContextHolder.getRequiredTenantId().equals(context.getTenantId())
                || !"MES".equals(context.getDataDomain()) || !"MES".equals(context.getSystemCode())
                || !OBJECT_TYPE.equals(context.getObjectType()) || !"PUBLISH".equals(context.getActionCode())
                || !"DRAFT".equals(context.getObjectState()) || context.getApplicantUserId() == null
                || context.getObjectId() == null || !context.getObjectId().matches("[1-9][0-9]*")) {
            throw invalidParamException("产品迁移审批上下文无效");
        }
        var draft = service.lock(Long.valueOf(context.getObjectId()), status);
        if (!Objects.equals(draft.getFingerprint(), context.getObjectVersion()) || !Objects.equals(draft.getReason(), context.getReason())) {
            throw invalidParamException("审批内容与迁移单不一致");
        }
        return draft;
    }
}
