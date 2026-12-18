package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@Validated
@RequestMapping("/dcc/registration-certificates/{certificateId}/historical-approval-date-supplements")
public class DccRegistrationCertificateHistoricalSupplementController {
    private final DccRegistrationCertificateChangeService changes;
    private final DccRegistrationCertificateApprovalService approvals;
    public DccRegistrationCertificateHistoricalSupplementController(DccRegistrationCertificateChangeService changes,
            DccRegistrationCertificateApprovalService approvals) {
        this.changes = changes;
        this.approvals = approvals;
    }
    @PostMapping
    @PreAuthorize("@ss.hasRole('dcc_registration_certificate_upload') or @ss.hasPermission('dcc:registration-certificate:change:submit')")
    @Transactional(rollbackFor = Exception.class)
    public CommonResult<Long> submit(@PathVariable("certificateId") @Positive Long certificateId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody @Valid Request body,
            HttpServletRequest request) {
        Long tenant = TenantContextHolder.getRequiredTenantId(), actor = getLoginUserId();
        Long id = changes.submitHistoricalApprovalDateSupplement(tenant, actor, certificateId, key,
                DccRequestAuditContext.from(request, TracerUtils.getTraceId()).requestId(), body.targetVersionId(),
                body.expectedSnapshotRevision(), body.approvalDate(), body.reason(), body.evidenceFileId());
        approvals.startNativeApproval(tenant, actor, new DccRegistrationCertificateApprovalStartCommand(id));
        return CommonResult.success(id);
    }
    public record Request(@NotNull @Positive Long targetVersionId,
            @NotNull @Positive Integer expectedSnapshotRevision, @NotNull LocalDate approvalDate,
            @NotBlank @Size(max=1000) String reason, @NotNull @Positive Long evidenceFileId) {}
}
