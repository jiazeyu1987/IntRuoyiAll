package cn.iocoder.yudao.module.dcc.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskCapability;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskReviewResult;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalTaskViewType;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalQueryWindow;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskSummary;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateBpmBindingDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateBpmBindingMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/** Native registration certificate requests exposed through the shared approval center. */
@Component
public class DccRegistrationCertificateTaskDelegate {
    public static final String SOURCE_TYPE = "DCC_REGISTRATION_CERTIFICATE_REQUEST";
    private final DccRegistrationCertificateAccessRequestMapper requests;
    private final DccRegistrationCertificateBpmBindingMapper bindings;
    private final DccRegistrationCertificateApprovalService approvals;

    public DccRegistrationCertificateTaskDelegate(DccRegistrationCertificateAccessRequestMapper requests,
            DccRegistrationCertificateBpmBindingMapper bindings, DccRegistrationCertificateApprovalService approvals) {
        this.requests = requests;
        this.bindings = bindings;
        this.approvals = approvals;
    }

    public PageResult<ApprovalTaskSummary> page(ApprovalTaskQueryContext context) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Set<Long> pendingIds = context.getViewType() == ApprovalTaskViewType.TODO
                ? approvals.listPendingApprovals(tenant, context.getLoginUserId()).stream()
                        .map(DccRegistrationCertificateAccessRequestDO::getId).collect(Collectors.toSet())
                : Set.of();
        List<DccRegistrationCertificateAccessRequestDO> rows = requests.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DccRegistrationCertificateAccessRequestDO>()
                        .eq(DccRegistrationCertificateAccessRequestDO::getTenantId, tenant)
                        .in(DccRegistrationCertificateAccessRequestDO::getStatus, "BPM_BOUND", "APPROVED", "REJECTED", "WITHDRAWN")
                        .orderByDesc(DccRegistrationCertificateAccessRequestDO::getRequestedAt)
                        .orderByDesc(DccRegistrationCertificateAccessRequestDO::getId));
        List<ApprovalTaskSummary> matching = rows.stream()
                .filter(row -> row.getBpmProcessInstanceId() != null && row.getBpmProcessInstanceId().startsWith("DCC-LOCAL:"))
                .filter(row -> visible(row, context, pendingIds))
                .filter(row -> context.getKeyword() == null || context.getKeyword().isBlank()
                        || (row.getRequestType() + " " + row.getId() + " " + row.getPurpose()).toLowerCase(Locale.ROOT)
                        .contains(context.getKeyword().trim().toLowerCase(Locale.ROOT)))
                .map(row -> summary(row, context)).collect(Collectors.toList());
        ApprovalQueryWindow window = ApprovalQueryWindow.from(context);
        int from = (int) Math.min(window.offset(), matching.size());
        int to = (int) Math.min(Math.addExact(window.offset(), window.limit()), matching.size());
        return new PageResult<>(matching.subList(from, to), (long) matching.size());
    }

    private boolean visible(DccRegistrationCertificateAccessRequestDO row, ApprovalTaskQueryContext context, Set<Long> pendingIds) {
        return switch (context.getViewType()) {
            case MY_INITIATED -> Objects.equals(row.getRequesterUserId(), context.getLoginUserId());
            case TODO -> "BPM_BOUND".equals(row.getStatus()) && pendingIds.contains(row.getId());
            case DONE -> {
                DccRegistrationCertificateBpmBindingDO binding = bindings.selectByRequestId(row.getTenantId(), row.getId());
                Object actor = binding == null ? null : cn.iocoder.yudao.framework.common.util.json.JsonUtils
                        .parseObject(binding.getDetailJson(), Map.class).get("reviewerUserId");
                yield actor != null && context.getLoginUserId().toString().equals(String.valueOf(actor));
            }
            default -> false;
        };
    }

    private ApprovalTaskSummary summary(DccRegistrationCertificateAccessRequestDO row, ApprovalTaskQueryContext context) {
        boolean initiated = context.getViewType() == ApprovalTaskViewType.MY_INITIATED;
        boolean done = context.getViewType() == ApprovalTaskViewType.DONE;
        DccRegistrationCertificateBpmBindingDO binding = bindings.selectByRequestId(row.getTenantId(), row.getId());
        Map detail = binding == null ? Map.of() : cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(binding.getDetailJson(), Map.class);
        String sourceId = row.getId().toString();
        return ApprovalTaskSummary.builder().id("DCC:" + SOURCE_TYPE + ":" + sourceId).moduleCode(ApprovalModuleCode.DCC)
                .sourceTaskType(SOURCE_TYPE).sourceTaskId(sourceId).businessKey(sourceId)
                .businessTitle(requestTypeName(row.getRequestType())).businessCode(sourceId).businessStatus(row.getStatus())
                .businessDeleted(false).currentNodeCode(initiated ? "MY_INITIATED" : done ? "DONE" : "REGISTRATION_CERTIFICATE_REVIEW")
                .currentNodeName(initiated ? "我发起的" : done ? "注册部经理已审批" : "注册部经理审批")
                .initiatorUserId(row.getRequesterUserId()).assigneeUserId(done ? number(detail.get("reviewerUserId")) : null)
                .initiatedAt(row.getRequestedAt()).taskCreatedAt(row.getRequestedAt())
                .taskCompletedAt(done ? row.getCompletedAt() : null)
                .approvalResult(done ? "REJECTED".equals(row.getStatus()) ? ApprovalTaskReviewResult.REJECT : ApprovalTaskReviewResult.APPROVE : null)
                .approvalRemark(done ? row.getRejectReason() : null).processInstanceId(row.getBpmProcessInstanceId())
                .requiresSignature(true).detailRoute("/mdm/registration-certificate")
                .detailQuery(Map.of("requestId", sourceId, "processInstanceId", row.getBpmProcessInstanceId(), "from", "approval-center"))
                .availableActions(!initiated && !done ? Set.of("APPROVE", "REJECT") : Set.of())
                .capabilities(Set.of(ApprovalTaskCapability.AUDIT, ApprovalTaskCapability.NOTIFICATION))
                .build();
    }

    public void review(ApprovalTaskReviewContext context) {
        if (context.getModuleCode() != ApprovalModuleCode.DCC || !SOURCE_TYPE.equals(context.getSourceTaskType())
                || context.getProcessInstanceId() == null || context.getBusinessKey() == null
                || !context.getBusinessKey().matches("[1-9][0-9]*")
                || !context.getBusinessKey().equals(context.getSourceTaskId())) throw new IllegalArgumentException("DCC_REGISTRATION_CERTIFICATE_TASK_INVALID");
        if (context.getResult() != ApprovalTaskReviewResult.APPROVE && context.getResult() != ApprovalTaskReviewResult.REJECT)
            throw new IllegalArgumentException("DCC_REGISTRATION_CERTIFICATE_RESULT_INVALID");
        Long id = Long.valueOf(context.getBusinessKey());
        var request = requests.selectById(id);
        if (request == null || !Objects.equals(request.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(request.getBpmProcessInstanceId(), context.getProcessInstanceId()))
            throw new IllegalArgumentException("DCC_REGISTRATION_CERTIFICATE_SOURCE_MISMATCH");
        approvals.decideLocally(request.getTenantId(), context.getLoginUserId(), id,
                context.getResult() == ApprovalTaskReviewResult.APPROVE, context.getReason());
    }

    private static Long number(Object value) { return value instanceof Number n ? n.longValue() : null; }
    private static String requestTypeName(String value) {
        return switch (value) {
            case "UPLOAD_CERTIFICATE" -> "注册证上传申请";
            case "DOWNLOAD_FILE" -> "注册证下载申请";
            case "CHANGE_CERTIFICATE" -> "注册证变更申请";
            case "RENEWAL_CERTIFICATE" -> "注册证换证申请";
            default -> "注册证申请";
        };
    }
}
