package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.task.BpmLifecycleHandoverApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.*;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Administrative ownership changes only. No form, signature or completion state is rewritten. */
@Service
@RequiredArgsConstructor
public class MesEdhrLifecycleHandoverService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService lifecycleLedger;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi lifecycleAuthority;
    @jakarta.annotation.Resource private MesProEdhrNonconformanceReviewService lifecycleFreezeGuard;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper lifecycleActiveOrders;
    private final MesProEdhrWorkTaskMapper tasks;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProBatchRecordExecutionMapper executions;
    private final MesProEdhrBatchExecutionOriginMapper origins;
    private final MesProEdhrWorkTaskServiceImpl taskService;
    private final AdminUserApi users;
    private final BpmLifecycleHandoverApi records;
    private final MesMarketReleaseHandoverService marketHandovers;
    private final MesProEdhrReleaseTransactionMapper releaseTransactions;
    private final cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplications;
    private final cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseServiceImpl pqcHandovers;
    private final cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper workOrders;
    static final Set<String> ACTIVE = Set.of("TODO", "DOING", "OVERDUE");
    static final Set<String> SUPPORTED = Set.of("FILL", "REWORK", "REVIEW", "APPROVE");

    @Data
    public static class Request {
        @NotNull private Long id;
        @NotNull private Long previousAssigneeUserId;
        @NotNull private Long assigneeUserId;
        @NotBlank private String lifecycleDocumentType;
        @NotBlank private String lifecycleDocumentNo;
        @NotBlank private String reason;
        private String password;
    }
    public record Row(String id, String name, String assigneeUserId, String assigneeName,
                      boolean transferable, String blocker) {}

    public PageResult<Row> page(PageParam page, Long previousUserId) {
        require(previousUserId != null, "请选择原处理人");
        var q = new LambdaQueryWrapperX<MesProEdhrWorkTaskDO>()
                .in(MesProEdhrWorkTaskDO::getStatus, ACTIVE)
                .and(w -> w.eq(MesProEdhrWorkTaskDO::getAssigneeUserId, previousUserId)
                        .or().apply("FIND_IN_SET({0}, REPLACE(REPLACE(REPLACE(REPLACE(candidate_user_snapshot, '[', ''), ']', ''), '\"', ''), ' ', '')) > 0", previousUserId))
                .orderByDesc(MesProEdhrWorkTaskDO::getId);
        var result = tasks.selectPage(page, q);
        var user = users.getUser(previousUserId);
        return new PageResult<>(result.getList().stream().map(t -> {
            String blocker = blocker(t);
            return new Row(t.getId().toString(), t.getTaskType() + " / " + t.getTaskCode(),
                    previousUserId.toString(), user == null ? previousUserId.toString() : user.getNickname(),
                    blocker == null, blocker);
        }).toList(), result.getTotal());
    }

    String blocker(MesProEdhrWorkTaskDO task) {
        if (task == null || !ACTIVE.contains(task.getStatus())) return "任务已完成或不再可办理";
        if (!SUPPORTED.contains(task.getTaskType()) && !Set.of("RELEASE_APPROVE","PQC_PRODUCTION_RELEASE").contains(task.getTaskType())) return "此任务须通过专属业务责任交接：" + task.getTaskType();
        if (task.getBpmTaskId() != null && !task.getBpmTaskId().isBlank()) return "关联 BPM 审批责任，须同步流程任务后才能交接";
        if ("PQC_PRODUCTION_RELEASE".equals(task.getTaskType())) {
            var application = releaseApplications.selectById(task.getBusinessScopeId());
            return application!=null && "PQC_RELEASE_PENDING".equals(application.getApplicationStatus())
                    && "RELEASE_APPLICATION".equals(task.getBusinessScopeType())
                    && Objects.equals(application.getPqcReleaseWorkTaskId(),task.getId()) ? null : "不是当前待办理PQC生产放行申请";
        }
        if (Boolean.TRUE.equals(task.getOwnershipLocked()) && !isFormalMarketReleaseTask(task)) return "任务所有权已锁定";
        if (task.getBatchExecutionId() == null) return "缺少正式批次来源";
        var batch = batches.selectById(task.getBatchExecutionId());
        if (batch == null || batch.getStatus() == null || Set.of(15,40,50,60).contains(batch.getStatus())) return "批次已冻结、关闭或不在可办理阶段";
        var order = workOrders.selectById(batch.getWorkOrderId());
        if (!isTransferableOrder(order, batch)
                || !Objects.equals(order.getId(), task.getWorkOrderId())) return "生产工单已关闭或来源不一致";
        var source = origins.selectListByBatchExecutionId(batch.getId());
        if (source.isEmpty() || source.stream().anyMatch(o -> o.getActiveOrderId() == null
                || !Objects.equals(o.getTenantId(), batch.getTenantId())
                || !Objects.equals(o.getActiveOrderId(), source.get(0).getActiveOrderId())
                || !Objects.equals(o.getWorkOrderId(), task.getWorkOrderId()))) return "缺少一致的正式活跃订单来源";
        var active = lifecycleActiveOrders.selectById(source.get(0).getActiveOrderId());
        if (!isTransferableCycle(active, batch)) return "活跃订单已关闭或来源变化";
        if ("RELEASE_APPROVE".equals(task.getTaskType())) {
            var transaction = releaseTransactions.selectCurrentByBatchExecutionId(batch.getId());
            return transaction!=null && "PENDING_APPROVAL".equals(transaction.getReleaseStatus())
                    && "RELEASE_TRANSACTION".equals(task.getBusinessScopeType())
                    && Objects.equals(transaction.getId(),task.getBusinessScopeId()) ? null : "不是当前待审批上市放行事务";
        }
        if ("PQC_PRODUCTION_RELEASE".equals(task.getTaskType())) {
            var application = releaseApplications.selectById(task.getBusinessScopeId());
            return application!=null && "PQC_RELEASE_PENDING".equals(application.getApplicationStatus())
                    && "RELEASE_APPLICATION".equals(task.getBusinessScopeType())
                    && Objects.equals(application.getPqcReleaseWorkTaskId(),task.getId())
                    && Objects.equals(application.getBatchExecutionId(),batch.getId()) ? null : "不是当前待办理PQC生产放行申请";
        }
        if (!Set.of(0,10,20,25).contains(batch.getStatus())) return "批次不在表单办理阶段";
        if (task.getExecutionId() == null) return "缺少活动表单来源";
        var execution = executions.selectById(task.getExecutionId());
        if (execution == null || execution.getSupersededByExecutionId() != null
                || !Objects.equals(execution.getBatchExecutionId(), batch.getId())) return "不是当前活动表单";
        Set<Integer> states = Set.of("FILL", "REWORK").contains(task.getTaskType()) ? Set.of(0, 5) : Set.of(1);
        if (execution.getStatus() == null || !states.contains(execution.getStatus())) return "表单当前状态不允许此任务交接";
        if (Set.of("FILL", "REWORK").contains(task.getTaskType())
                && (!"EDHR_PROCESS_FORM_FILLER".equals(task.getResponsibilitySourceType())
                || task.getResponsibilityScopeJson() == null || task.getResponsibilitySourceKey() == null)) return "缺少正式填写责任快照";
        return null;
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Request request) {
        lifecycleLedger.acquireLedgerLock();
        lifecycleAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        records.validateAndLock(request.previousAssigneeUserId, request.assigneeUserId,
                request.lifecycleDocumentType, request.lifecycleDocumentNo);
        var observed = tasks.selectById(request.id);
        require(observed != null, "任务不存在");
        if ("PQC_PRODUCTION_RELEASE".equals(observed.getTaskType())) {
            require(blocker(observed)==null,"PQC生产放行任务不允许交接");
            pqcHandovers.lifecycleHandover(request.id,request.previousAssigneeUserId,request.assigneeUserId,request.reason);
            recordTransfer(request,observed);
            return;
        }
        require(observed.getBatchExecutionId()!=null,"缺少正式批次");
        if ("RELEASE_APPROVE".equals(observed.getTaskType())) {
            require(blocker(observed)==null,"上市放行任务不允许交接");
            marketHandovers.lifecycleHandover(observed.getBatchExecutionId(), request.id, request.previousAssigneeUserId,
                    request.assigneeUserId, request.reason);
            recordTransfer(request, observed);
            return;
        }
        var batch = batches.selectByIdForUpdate(observed.getBatchExecutionId());
        if (batch != null) {
            var source = origins.selectListByBatchExecutionId(batch.getId());
            if (!source.isEmpty()) {
                var active = lifecycleActiveOrders.selectByIdForUpdate(source.get(0).getActiveOrderId());
                require(isTransferableCycle(active, batch), "活跃订单已关闭或来源变化");
            }
        }
        if (batch != null) {
            var lockedOrder = workOrders.selectByIdForUpdate(batch.getWorkOrderId());
            require(isTransferableOrder(lockedOrder, batch), "生产工单已冻结、关闭或来源变化");
        }
        var task = tasks.selectByIdAndTenantForUpdate(request.id, TenantContextHolder.getRequiredTenantId());
        require(task != null, "任务不存在");
        require(batch != null && Objects.equals(task.getBatchExecutionId(), batch.getId()), "任务批次归属已变化，请刷新");
        if (task.getExecutionId() != null) executions.selectByIdForUpdate(task.getExecutionId());
        String failure = blocker(task);
        require(failure == null, failure);
        lifecycleFreezeGuard.ensureWorkOrderNotFrozen(batch.getWorkOrderId(),"人员责任交接");
        lifecycleFreezeGuard.ensureBatchNotFrozen(batch.getId(),"人员责任交接");
        Set<Long> owners = replaceCandidate(task, request.previousAssigneeUserId, request.assigneeUserId);
        require(taskService.lifecycleRecipients(task).contains(request.assigneeUserId), "接收人不符合当前正式表单或签名节点候选资格");
        var update = new MesProEdhrWorkTaskDO().setId(task.getId())
                .setCandidateUserSnapshot(owners.stream().map(String::valueOf).collect(Collectors.joining(",")))
                .setSourceUserId(request.previousAssigneeUserId).setReason(request.reason)
                .setOwnershipLastTransferredAt(LocalDateTime.now())
                .setOwnershipLastTransferredBy(SecurityFrameworkUtils.getLoginUserId());
        if (Objects.equals(task.getAssigneeUserId(), request.previousAssigneeUserId)) update.setAssigneeUserId(request.assigneeUserId);
        require(tasks.updateById(update) == 1, "任务归属更新失败");
        taskService.syncRuntimeTaskEntitlement(tasks.selectById(task.getId()));
        recordTransfer(request, task);
    }

    static boolean isTransferableOrder(
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO order,
            MesProEdhrBatchExecutionDO batch) {
        return order != null && Objects.equals(order.getId(), batch.getWorkOrderId())
                && Objects.equals(order.getTenantId(), batch.getTenantId())
                && order.getReleasedAt() == null && order.getReleaseDecisionId() == null
                && !Boolean.TRUE.equals(order.getTemporaryFrozen())
                && MesProEdhrWorkTaskServiceImpl.isRecordWorkOrderStatus(order.getStatus());
    }

    static boolean isTransferableCycle(
            cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO active,
            MesProEdhrBatchExecutionDO batch) {
        return active != null && "ACTIVE".equals(active.getActiveStatus())
                && ("ACTIVE".equals(active.getBusinessStatus()) || "COMPLETED".equals(active.getBusinessStatus()))
                && active.getReleasedAt() == null && active.getReleaseDecisionId() == null
                && Objects.equals(active.getTenantId(), batch.getTenantId())
                && Objects.equals(active.getWorkOrderId(), batch.getWorkOrderId());
    }

    private void recordTransfer(Request request, MesProEdhrWorkTaskDO task) {
        records.record(new BpmLifecycleHandoverRecordReqDTO().setSourceType("EDHR_TASK")
                .setTaskId(task.getId().toString()).setTaskName(task.getTaskType() + " / " + task.getTaskCode())
                .setPreviousUserId(request.previousAssigneeUserId).setRecipientId(request.assigneeUserId)
                .setDocumentType(request.lifecycleDocumentType).setDocumentNo(request.lifecycleDocumentNo)
                .setReason(request.reason).setActorId(SecurityFrameworkUtils.getLoginUserId()));
    }

    static Set<Long> replaceCandidate(MesProEdhrWorkTaskDO task, Long previous, Long recipient) {
        require(!Objects.equals(previous, recipient), "不能交接给原处理人");
        Set<Long> ids = new LinkedHashSet<>(MesProEdhrWorkTaskAuthorization.parseCandidateSnapshotUserIds(task.getCandidateUserSnapshot()));
        require(ids.contains(previous) || Objects.equals(task.getAssigneeUserId(), previous), "任务归属已变化，请刷新");
        if (task.getAssigneeUserId() != null) ids.add(task.getAssigneeUserId());
        ids.remove(previous);
        ids.add(recipient);
        return ids;
    }
    static boolean isFormalMarketReleaseTask(MesProEdhrWorkTaskDO task) {
        return "RELEASE_APPROVE".equals(task.getTaskType()) && "ROLE".equals(task.getResponsibilitySourceType())
                && cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE.equals(task.getResponsibilitySourceKey());
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new ServiceException(1_009_999_901, message);
    }
}
