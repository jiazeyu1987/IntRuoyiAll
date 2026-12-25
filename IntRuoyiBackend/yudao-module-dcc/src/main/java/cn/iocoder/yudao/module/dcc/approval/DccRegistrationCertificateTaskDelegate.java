package cn.iocoder.yudao.module.dcc.approval;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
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
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineEntry;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskTimelineQueryContext;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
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
                .map(row -> summary(row, context))
                .filter(task -> context.getKeyword() == null || context.getKeyword().isBlank()
                        || (task.getBusinessTitle() + " " + String.join(" ", task.getBusinessContextTags()))
                        .toLowerCase(Locale.ROOT).contains(context.getKeyword().trim().toLowerCase(Locale.ROOT))).collect(Collectors.toList());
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
                Object actor = binding == null ? null : snapshot(binding.getDetailJson()).get("reviewerUserId");
                yield actor != null && context.getLoginUserId().toString().equals(String.valueOf(actor));
            }
            default -> false;
        };
    }

    private ApprovalTaskSummary summary(DccRegistrationCertificateAccessRequestDO row, ApprovalTaskQueryContext context) {
        boolean actionable = context.getViewType() == ApprovalTaskViewType.TODO;
        Map<?, ?> snapshot = snapshot(row.getDetailJson());
        DccRegistrationCertificateBpmBindingDO binding = bindings.selectByRequestId(row.getTenantId(), row.getId());
        Map<?, ?> detail = binding == null ? Map.of() : snapshot(binding.getDetailJson());
        String sourceId = row.getId().toString();
        Map<?, ?> facts = snapshot.get("factsJson") instanceof String json && !json.isBlank() ? snapshot(json) : Map.of();
        String type = text(facts.get("certificateType"));
        boolean filing = DccRegistrationCertificateClassification.isFiling(type, text(facts.get("classification")));
        String label = requestTypeName(row, snapshot, filing);
        List<String> tags = new ArrayList<>();
        tags.add("申请类型：" + label.replace("审批", ""));
        if ("FDA".equals(type)) {
            boolean exempt = "EXEMPT".equals(facts.get("submissionType"));
            addTag(tags, exempt ? "列名编号" : "K/P号", facts.get(exempt ? "listingNumber" : "kpNumber"));
        } else {
            addTag(tags, filing ? "备案编号" : "注册证编号", snapshot.get("certificateNo"));
        }
        addTag(tags, "分类", snapshot.get("classification"));
        // Only join the frozen names for display and search. A later edit must not change this task.
        String product = text(snapshot.get("productName"));
        if ("CE".equals(type) || "FDA".equals(type)) {
            product = java.util.stream.Stream.of(text(facts.get("productNameEn")), product)
                    .filter(name -> name != null && !name.isBlank()).distinct().collect(Collectors.joining(" / "));
        }
        addTag(tags, "产品", product);
        addTag(tags, "注册证名称", snapshot.get("certificateName"));
        addTag(tags, "所属公司名称", snapshot.get("ownerCompanyName"));
        addTag(tags, "申请说明", row.getPurpose());
        tags.add("申请编号：" + sourceId);
        boolean withdrawable = context.getViewType() == ApprovalTaskViewType.MY_INITIATED
                && "BPM_BOUND".equals(row.getStatus())
                && DccRegistrationCertificateApprovalService.isWithdrawableApplication(row, snapshot);
        boolean reviewed = Set.of("APPROVED", "REJECTED").contains(row.getStatus());
        String node = switch (row.getStatus()) {
            case "BPM_BOUND" -> "注册部经理审批";
            case "APPROVED" -> "审批通过";
            case "REJECTED" -> "审批驳回";
            case "WITHDRAWN" -> "申请已撤回";
            default -> throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_STATUS_INVALID");
        };
        return ApprovalTaskSummary.builder().id("DCC:" + SOURCE_TYPE + ":" + sourceId).moduleCode(ApprovalModuleCode.DCC)
                .sourceTaskType(SOURCE_TYPE).sourceTaskId(sourceId).businessKey(sourceId)
                .businessTitle(label).businessIdentifierHidden(true).businessContextTags(tags).businessStatus(row.getStatus())
                .businessDeleted(false).currentNodeCode("BPM_BOUND".equals(row.getStatus()) ? "REGISTRATION_CERTIFICATE_REVIEW" : row.getStatus())
                .currentNodeName(node).initiatorUserId(row.getRequesterUserId())
                .assigneeUserId(reviewed ? number(detail.get("reviewerUserId")) : null)
                .assigneeRoleName("BPM_BOUND".equals(row.getStatus()) ? "注册部经理" : null)
                .initiatedAt(row.getRequestedAt()).taskCreatedAt(row.getRequestedAt()).taskCompletedAt(row.getCompletedAt())
                .approvalResult(reviewed ? "REJECTED".equals(row.getStatus()) ? ApprovalTaskReviewResult.REJECT : ApprovalTaskReviewResult.APPROVE : null)
                .approvalRemark(reviewed ? text(detail.get("reviewComment")) : null).processInstanceId(row.getBpmProcessInstanceId())
                .requiresSignature(true).detailRoute("/mdm/registration-certificate/detail/" + row.getCertificateId())
                .detailQuery(Map.of("requestId", sourceId, "processInstanceId", row.getBpmProcessInstanceId(), "from", "approval-center"))
                .availableActions(actionable ? Set.of("APPROVE", "REJECT") : withdrawable ? Set.of("WITHDRAW") : Set.of())
                .capabilities(Set.of(ApprovalTaskCapability.TIMELINE, ApprovalTaskCapability.AUDIT, ApprovalTaskCapability.NOTIFICATION))
                .build();
    }

    public List<ApprovalTaskTimelineEntry> timeline(ApprovalTaskTimelineQueryContext context) {
        if (context.getModuleCode() != ApprovalModuleCode.DCC || !SOURCE_TYPE.equals(context.getSourceTaskType())
                || context.getBusinessKey() == null || !context.getBusinessKey().matches("[1-9][0-9]*")
                || !context.getBusinessKey().equals(context.getSourceTaskId())
                || context.getProcessInstanceId() == null || !context.getProcessInstanceId().startsWith("DCC-LOCAL:"))
            throw new IllegalArgumentException("DCC_REGISTRATION_CERTIFICATE_TASK_INVALID");
        var row = approvals.requireApprovalDetailRequest(TenantContextHolder.getRequiredTenantId(), context.getLoginUserId(),
                Long.valueOf(context.getBusinessKey()), context.getProcessInstanceId());
        var binding = bindings.selectByRequestId(row.getTenantId(), row.getId());
        if (binding == null) throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_BINDING_MISSING");
        Map<?, ?> detail = snapshot(binding.getDetailJson());
        List<ApprovalTaskTimelineEntry> entries = new ArrayList<>();
        entries.add(entry(row, "SUBMIT", "提交申请").setAction("SUBMITTED").setActionLabel("提交申请")
                .setStatus("DONE").setActorUserId(row.getRequesterUserId()).setActedAt(row.getRequestedAt()).setComment(row.getPurpose()));
        if ("WITHDRAWN".equals(row.getStatus())) {
            entries.add(entry(row, "WITHDRAW", "撤回申请").setAction("WITHDRAWN").setActionLabel("已撤回")
                    .setStatus("CANCELED").setActorUserId(row.getRequesterUserId()).setActedAt(row.getWithdrawnAt())
                    .setComment(row.getWithdrawReason()));
        } else {
            boolean pending = "BPM_BOUND".equals(row.getStatus());
            if (!pending && !Set.of("APPROVED", "REJECTED").contains(row.getStatus()))
                throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_STATUS_INVALID");
            Long reviewer = number(detail.get("reviewerUserId"));
            Object reviewedAt = detail.get("reviewedAt");
            if (!pending && (reviewer == null || reviewedAt == null))
                throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_REVIEW_EVIDENCE_MISSING");
            entries.add(entry(row, "REVIEW", "注册部经理审批")
                    .setAction(pending ? "PENDING" : row.getStatus())
                    .setActionLabel(pending ? "待审批" : "APPROVED".equals(row.getStatus()) ? "审批通过" : "审批驳回")
                    .setStatus(pending ? "PENDING" : row.getStatus()).setActorUserId(reviewer)
                    .setActedAt(pending ? null : java.time.LocalDateTime.parse(reviewedAt.toString()))
                    .setComment(text(detail.get("reviewComment"))));
        }
        return entries;
    }

    private static ApprovalTaskTimelineEntry entry(DccRegistrationCertificateAccessRequestDO row, String node, String name) {
        return ApprovalTaskTimelineEntry.builder().id(SOURCE_TYPE + ":" + row.getId() + ":" + node)
                .moduleCode(ApprovalModuleCode.DCC).sourceTaskType(SOURCE_TYPE).sourceTaskId(row.getId().toString())
                .businessKey(row.getId().toString()).nodeCode(node).nodeName(name).businessStatus(row.getStatus())
                .domainReferenceId(row.getId().toString()).build();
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
    private static Map<?, ?> snapshot(String json) {
        Map<?, ?> value = json == null || json.isBlank() ? null : JsonUtils.parseObject(json, Map.class);
        if (value == null) throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_SNAPSHOT_MISSING");
        return value;
    }

    private static String text(Object value) { return value == null ? null : value.toString().trim(); }
    private static void addTag(List<String> tags, String label, Object value) {
        String content = text(value);
        if (content != null && !content.isBlank()) tags.add(label + "：" + content);
    }

    private static String requestTypeName(DccRegistrationCertificateAccessRequestDO row, Map<?, ?> snapshot, boolean filing) {
        if (Boolean.TRUE.equals(snapshot.get("historicalApprovalDateSupplement"))) return "注册证批准日期补录审批";
        String type = "UPLOAD_CERTIFICATE".equals(row.getRequestType()) ? text(snapshot.get("operation")) : row.getRequestType();
        if (type == null) throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_OPERATION_MISSING");
        return switch (type) {
            case "UPLOAD_CERTIFICATE" -> filing ? "备案凭证新建审批" : "注册证上传审批";
            case "DOWNLOAD_FILE" -> "注册证下载审批";
            case "CHANGE_CERTIFICATE" -> filing ? "备案凭证变更审批" : "注册证变更审批";
            case "RENEWAL_CERTIFICATE" -> "注册证延续审批";
            case "MODIFY_CERTIFICATE_ATTRIBUTES" -> filing ? "备案凭证属性修改审批" : "注册证属性修改审批";
            case "VIEW_OLD_CERTIFICATE" -> "旧注册证查看审批";
            default -> throw new IllegalStateException("DCC_REGISTRATION_CERTIFICATE_OPERATION_INVALID: " + type);
        };
    }
}
