package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.audit;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessAuditDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessAuditMapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dcc/registration-certificate-download-audits")
@Validated
public class DccRegistrationCertificateDownloadAuditController {
    @Resource
    private DccRegistrationCertificateAccessAuditMapper mapper;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasAnyRoles('super_admin', 'tenant_admin', 'audit_admin', 'edhr_auditor') && @ss.hasPermission('system:operate-log:query')")
    public CommonResult<PageResult<DccRegistrationCertificateAccessAuditDO>> page(@Valid Query query) {
        return success(mapper.selectPage(query, new LambdaQueryWrapperX<DccRegistrationCertificateAccessAuditDO>()
                .eq(DccRegistrationCertificateAccessAuditDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .eq(DccRegistrationCertificateAccessAuditDO::getEventType, "DOWNLOAD")
                .eqIfPresent(DccRegistrationCertificateAccessAuditDO::getRequestId, query.getRequestId())
                .eqIfPresent(DccRegistrationCertificateAccessAuditDO::getBusinessFileId, query.getBusinessFileId())
                .eqIfPresent(DccRegistrationCertificateAccessAuditDO::getActorUserId, query.getActorUserId())
                .orderByDesc(DccRegistrationCertificateAccessAuditDO::getOccurredAt)
                .orderByDesc(DccRegistrationCertificateAccessAuditDO::getId)));
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class Query extends PageParam {
        @Positive private Long requestId;
        @Positive private Long businessFileId;
        @Positive private Long actorUserId;
    }
}
