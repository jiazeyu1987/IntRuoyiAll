package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.vo.DccRegistrationCertificateChangeApplyReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.vo.DccRegistrationCertificateVoidReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 国内注册证变更")
@RestController
@RequestMapping("/dcc/registration-certificates/{certificateId}/changes")
@Validated
public class DccRegistrationCertificateChangeController {

    private final DccRegistrationCertificateChangeService changeService;
    private final DccRegistrationCertificateApprovalService approvalService;

    public DccRegistrationCertificateChangeController(
            DccRegistrationCertificateChangeService changeService,
            DccRegistrationCertificateApprovalService approvalService) {
        this.changeService = changeService;
        this.approvalService = approvalService;
    }

    @PostMapping
    @Operation(summary = "提交注册证变更批件")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:change:submit')")
    @Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> applyChange(
            @PathVariable("certificateId") @Positive Long certificateId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @ModelAttribute DccRegistrationCertificateChangeApplyReqVO reqVO,
            HttpServletRequest request) {
        String requestTraceId = DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId();
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actorId = getLoginUserId();
        Long requestId = changeService.submitChangeForApproval(new DccRegistrationCertificateChangeCommand(
                tenantId, actorId, idempotencyKey,
                requestTraceId, certificateId, reqVO.getExpectedRowVersion(),
                reqVO.getApprovalDate(), reqVO.getStructuredValues(), reqVO.getOtherDescription(),
                reqVO.getEntrustedProduction(), reqVO.getSelfProduction(),
                reqVO.getEntrustedEnterprisesJson(), null, reqVO.getFile(), reqVO.getChangeTypes(), reqVO.getAttachments(), reqVO.getProductDescriptionFiles(), reqVO.getSourceRequestId(), reqVO.getRetainedFileIds(), reqVO.getAdditionalPrimaryFiles(),reqVO.getFdaSummaryFiles(),reqVO.getFdaLabelingFiles(),reqVO.getFdaOtherFiles(),reqVO.getCeProductProofFiles(),reqVO.getCeDocFiles(),reqVO.getCeIfuFiles(),reqVO.getCeOtherFiles(),reqVO.getModelSpecificationFiles(),reqVO.getTechnicalRequirementFiles(),reqVO.getOtherChangeFiles(),reqVO.getFdaIndicationsFiles(), reqVO.getDomesticInstructionFiles(), reqVO.getFdaListingFiles()));
        approvalService.startNativeApproval(
                tenantId, actorId, new DccRegistrationCertificateApprovalStartCommand(requestId));
        return success(requestId);
    }

    @PostMapping("/void")
    @Operation(summary = "撤销整张注册证")
    @cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog(requestEnable = false)
    @PreAuthorize("@ss.hasAnyRoles('dcc_project_code_admin', 'dcc_registration_certificate_approver')")
    public CommonResult<DccRegistrationCertificateChangeResult> voidCertificate(
            @PathVariable("certificateId") @Positive Long certificateId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DccRegistrationCertificateVoidReqVO reqVO,
            HttpServletRequest request) {
        String requestTraceId = DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId();
        return success(changeService.voidCertificate(new DccRegistrationCertificateChangeCommand(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), idempotencyKey,
                requestTraceId, certificateId, reqVO.getExpectedRowVersion(),
                reqVO.getApprovalDate(), null, null, null, null, null, reqVO.getVoidReason()), reqVO.getSignaturePin()));
    }
}
