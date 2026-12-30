package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodeRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadCompanyRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadEntrustedEnterpriseRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadSubmitReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.RegistrationUploadAttempts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadSubmitResult;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.accessrequest.vo.DccRegistrationCertificateAccessReasonReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 国内注册证上传")
@RestController
@RequestMapping("/dcc/registration-certificates/uploads")
@Validated
public class DccRegistrationCertificateUploadController {

    private final DccRegistrationCertificateUploadService uploadService;
    private final DccRegistrationCertificateApprovalService approvalService;
    private final DccProjectCodeService projectCodeService;

    public DccRegistrationCertificateUploadController(
            DccRegistrationCertificateUploadService uploadService,
            DccRegistrationCertificateApprovalService approvalService,
            DccProjectCodeService projectCodeService) {
        this.uploadService = uploadService;
        this.approvalService = approvalService;
        this.projectCodeService = projectCodeService;
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService entrustedNames;
    @GetMapping("/entrusted-enterprises")
    @Operation(summary = "获得注册证上传受托企业候选")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create') or @ss.hasPermission('dcc:registration-certificate:change:submit') or @ss.hasAnyRoles('super_admin', 'tenant_admin')")
    public CommonResult<List<java.util.Map<String,Object>>> listEntrustedEnterprises(
            @RequestParam("certificateType") String certificateType,
            @RequestParam(value="keyword", required=false) String keyword) {
        return success(entrustedNames.candidates(TenantContextHolder.getRequiredTenantId(),certificateType,keyword));
    }

    @GetMapping("/certificate-holders")
    @Operation(summary = "获得注册证上传持证主体候选")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create') or @ss.hasPermission('dcc:registration-certificate:change:submit') or @ss.hasAnyRoles('super_admin', 'tenant_admin')")
    public CommonResult<List<java.util.Map<String,Object>>> listCertificateHolders(
            @RequestParam("certificateType") String certificateType,
            @RequestParam(value="keyword", required=false) String keyword) {
        return success(entrustedNames.holderCandidates(TenantContextHolder.getRequiredTenantId(),certificateType,keyword));
    }

    @GetMapping("/owner-companies")
    @Operation(summary = "获得注册证上传公司候选")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create')")
    public CommonResult<List<DccRegistrationCertificateUploadCompanyRespVO>> listOwnerCompanies(
            @RequestParam(value = "keyword", required = false) String keyword) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actorId = getLoginUserId();
        return success(uploadService.listOwnerCompanies(tenantId, actorId, keyword).stream()
                .map(DccRegistrationCertificateUploadCompanyRespVO::from)
                .toList());
    }

    @GetMapping("/project-codes")
    @Operation(summary = "获得注册证上传实际项目代码候选")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create') or @ss.hasPermission('dcc:registration-certificate:change:submit') or @ss.hasAnyRoles('super_admin', 'tenant_admin')")
    public CommonResult<List<java.util.Map<String,Object>>> listProjectCodes(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "sourceRequestId", required = false) Long sourceRequestId,
            @RequestParam(value = "ids", required = false) List<Long> ids) {
        DccProjectCodePageReqVO query = new DccProjectCodePageReqVO();
        query.setPageNo(1);
        // This selector has no paging controls; return every matching enabled project.
        query.setPageSize(PageParam.PAGE_SIZE_NONE);
        query.setKeyword(keyword == null || keyword.isBlank() ? null : keyword.trim());
        query.setStatus("ENABLE");
        Long tenantId=TenantContextHolder.getRequiredTenantId();
        uploadService.rejectedCertificateId(tenantId,getLoginUserId(),sourceRequestId);
        if (ids != null) return success(uploadService.selectedProjectCandidates(tenantId, getLoginUserId(), ids));
        return success(projectCodeService.getProjectCodePage(getLoginUserId(), query).getList().stream()
                .filter(item -> !item.isLibrary() && item.getProjectCode() != null && !item.getProjectCode().isBlank())
                .map(item->{
            java.util.Map<String,Object> row=new java.util.LinkedHashMap<>();
            row.put("id",item.getId());row.put("projectCode",item.getProjectCode());row.put("projectName",item.getProjectName());
            return row;
        }).toList());
    }

    @GetMapping("/project-product")
    @Operation(summary = "读取项目唯一正式绑定的DCC产品")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create')")
    public CommonResult<DccRegistrationCertificateProjectProduct>
            projectProduct(@RequestParam("projectCodeId") Long projectCodeId) {
        return success(uploadService.getProjectProduct(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), projectCodeId));
    }

    private static final String MY_APPLICATIONS = "@ss.hasRole('dcc_registration_certificate_upload') or "
            + "@ss.hasAnyPermissions('dcc:registration-certificate:upload:create', "
            + "'dcc:registration-certificate:change:submit', 'dcc:registration-certificate:renewal:upload')";

    @PostMapping("/my-requests/{requestId}/withdraw")
    @Operation(summary = "撤回本人待审批的注册证新建、变更或延续申请")
    @PreAuthorize(MY_APPLICATIONS)
    public CommonResult<DccRegistrationCertificateApprovalResult> withdraw(
            @PathVariable("requestId") Long requestId,
            @Valid @RequestBody DccRegistrationCertificateAccessReasonReqVO input) {
        return success(approvalService.withdrawApplication(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), requestId, input.getReason()));
    }

    @GetMapping("/my-requests")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:registration-certificate:upload:create', 'dcc:registration-certificate:change:submit')")
    public CommonResult<List<java.util.Map<String,Object>>> myRequests() {
        return success(uploadService.listMyRequests(TenantContextHolder.getRequiredTenantId(), getLoginUserId()));
    }

    @GetMapping("/my-request")
    @PreAuthorize("@ss.hasAnyPermissions('dcc:registration-certificate:upload:create', 'dcc:registration-certificate:change:submit')")
    public CommonResult<java.util.Map<String,Object>> myRequest(@RequestParam("id") Long id) {
        return success(uploadService.getMyRequest(TenantContextHolder.getRequiredTenantId(), getLoginUserId(), id));
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadDraftService drafts;

    @jakarta.annotation.Resource
    private RegistrationUploadAttempts attempts;

    @PostMapping("/attempt")
    @Operation(summary = "领取一次性注册证提交编号")
    @PreAuthorize(MY_APPLICATIONS)
    public CommonResult<String> beginAttempt(@RequestParam("key") String key) {
        return success(attempts.begin(TenantContextHolder.getRequiredTenantId(), getLoginUserId(), key));
    }

    @PostMapping("/receipt")
    @Operation(summary = "核实中断的上传并关闭未使用的提交编号")
    @PreAuthorize(MY_APPLICATIONS)
    public CommonResult<RegistrationUploadAttempts.Result> reconcile(
            @RequestParam("key") String key, @RequestParam("attempt") String attempt) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Long actor = getLoginUserId();
        return success(attempts.reconcile(tenant, actor, key, attempt,
                () -> uploadService.findUploadReceipt(tenant, actor, key)));
    }

    @GetMapping("/receipt")
    @Operation(summary = "按提交编号核实本人注册证上传结果")
    @PreAuthorize(MY_APPLICATIONS)
    public CommonResult<String> receipt(@RequestParam("key") String key) {
        return success(uploadService.findUploadReceipt(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), key));
    }

    @PostMapping
    @Operation(summary = "提交注册证上传审批")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:upload:create')")
    @Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> submit(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @ModelAttribute DccRegistrationCertificateUploadSubmitReqVO reqVO,
            HttpServletRequest request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actorId = getLoginUserId();
        String requestTraceId = DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId();
        if (reqVO.getDraftId() != null) {
            Long previousRequest = drafts.prepareSubmission(tenantId, actorId, reqVO, idempotencyKey);
            if (previousRequest != null) return success(previousRequest);
        } else if (reqVO.getDraftFileIds() != null || reqVO.getDraftRevision() != null) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("草稿附件缺少所属草稿");
        }
        DccRegistrationCertificateUploadSubmitResult result = uploadService.submitUploadForApproval(
                tenantId, actorId, idempotencyKey, requestTraceId, reqVO.toCommand());
        approvalService.startNativeApproval(
                tenantId, actorId, new DccRegistrationCertificateApprovalStartCommand(result.requestId()));
        if (reqVO.getDraftId() != null)
            drafts.markSubmitted(tenantId, actorId, reqVO.getDraftId(), reqVO.getDraftRevision(), idempotencyKey, result.requestId());
        return success(result.requestId());
    }
}
