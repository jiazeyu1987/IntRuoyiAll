package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.renewal;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.renewal.vo.DccRegistrationCertificateRenewalUploadReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.renewal.vo.DccRegistrationCertificateRenewalVoidReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalSubmitCommand;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 国内注册证延续")
@RestController
@RequestMapping("/dcc/registration-certificates/{certificateId}/renewals")
@Validated
public class DccRegistrationCertificateRenewalController {

    private final DccRegistrationCertificateRenewalService renewalService;
    private final DccRegistrationCertificateApprovalService approvalService;

    public DccRegistrationCertificateRenewalController(
            DccRegistrationCertificateRenewalService renewalService,
            DccRegistrationCertificateApprovalService approvalService) {
        this.renewalService = renewalService;
        this.approvalService = approvalService;
    }

    @PostMapping
    @Operation(summary = "提交延续注册证审批")
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:renewal:upload')")
    @Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> submitForApproval(
            @PathVariable("certificateId") @Positive Long certificateId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @ModelAttribute DccRegistrationCertificateRenewalUploadReqVO reqVO,
            HttpServletRequest request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actorId = getLoginUserId();
        String requestTraceId = DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId();
        Long requestId = renewalService.submitRenewalForApproval(new DccRegistrationCertificateRenewalSubmitCommand(
                tenantId, actorId, idempotencyKey, requestTraceId, certificateId,
                reqVO.getExpectedRowVersion(), reqVO.getCurrentVersionId(),
                reqVO.getApprovalDate(), reqVO.getEffectiveDate(), reqVO.getExpiryDate(),
                reqVO.getCategoryChanged(), reqVO.getCertificateNo(), reqVO.getClassification(), reqVO.getFile(),
                reqVO.getAttachments(), reqVO.getCeProductProofFiles(), reqVO.getCeDocFiles(), reqVO.getCeIfuFiles(), reqVO.getCeOtherFiles(),
                reqVO.getVoidOriginalCertificate(), reqVO.getVoidChangeIds(), reqVO.getDomesticModelFiles(), reqVO.getDomesticTechnicalFiles(), reqVO.getDomesticOtherFiles(), reqVO.getDomesticInstructionFiles(),
                reqVO.getSourceRequestId(), reqVO.getCeCertificatesJson()))
                .requestId();
        approvalService.startNativeApproval(
                tenantId, actorId, new DccRegistrationCertificateApprovalStartCommand(requestId));
        return success(requestId);
    }

    @PostMapping("/{pendingVersionId}/void")
    @Operation(summary = "作废待生效延续候选")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:renewal:void')")
    public CommonResult<DccRegistrationCertificateRenewalResult> voidPendingCandidate(
            @PathVariable("certificateId") @Positive Long certificateId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @PathVariable("pendingVersionId") @Positive Long pendingVersionId,
            @Valid @RequestBody DccRegistrationCertificateRenewalVoidReqVO reqVO,
            HttpServletRequest request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        String requestTraceId = DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId();
        return success(renewalService.voidPendingCandidate(
                tenantId, getLoginUserId(), idempotencyKey, requestTraceId, certificateId,
                reqVO.getExpectedRowVersion(), pendingVersionId, reqVO.getVoidReason()));
    }
}
