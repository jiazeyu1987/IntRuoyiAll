package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderConfigRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderConfigUpdateReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.config.vo.DccRegistrationCertificateReminderScheduleUpdateReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.config.DccRegistrationCertificateConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 国内注册证提醒配置")
@RestController
@RequestMapping("/dcc/registration-certificates/reminder-config")
@Validated
public class DccRegistrationCertificateReminderConfigController {

    private final DccRegistrationCertificateConfigService configService;

    public DccRegistrationCertificateReminderConfigController(DccRegistrationCertificateConfigService configService) {
        this.configService = configService;
    }

    @GetMapping
    @Operation(summary = "获取国内注册证提醒配置")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:config:query')")
    public CommonResult<DccRegistrationCertificateReminderConfigRespVO> getConfig() {
        return success(DccRegistrationCertificateReminderConfigRespVO.of(
                configService.getOrCreate(TenantContextHolder.getRequiredTenantId())));
    }

    @GetMapping("/companies")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:config:query')")
    public CommonResult<java.util.List<java.util.Map<String, Object>>> listCompanies() {
        return success(configService.listCompanies(TenantContextHolder.getRequiredTenantId()));
    }

    @GetMapping("/company")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:config:query')")
    public CommonResult<DccRegistrationCertificateReminderConfigRespVO> getCompanyConfig(
            @RequestParam("ownerCompanyId") Long ownerCompanyId) {
        var config = configService.getOrCreate(TenantContextHolder.getRequiredTenantId());
        var response = DccRegistrationCertificateReminderConfigRespVO.of(config);
        response.setThresholdRecipientUserIds(configService.companyRecipients(config, ownerCompanyId));
        return success(response);
    }

    @PutMapping
    @Operation(summary = "更新国内注册证提醒配置")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:config:update')")
    public CommonResult<DccRegistrationCertificateReminderConfigRespVO> updateConfig(
            @Valid @RequestBody DccRegistrationCertificateReminderConfigUpdateReqVO reqVO) {
        var config = configService.updateForCompany(TenantContextHolder.getRequiredTenantId(), getLoginUserId(),
                reqVO.getOwnerCompanyId(), reqVO.toCommand());
        var response = DccRegistrationCertificateReminderConfigRespVO.of(config);
        response.setThresholdRecipientUserIds(configService.companyRecipients(config, reqVO.getOwnerCompanyId()));
        return success(response);
    }

    @PutMapping("/schedule")
    @Operation(summary = "更新注册证提醒启停及运行时间")
    @PreAuthorize("@ss.hasPermission('dcc:registration-certificate:config:update')")
    public CommonResult<DccRegistrationCertificateReminderConfigRespVO> updateSchedule(
            @Valid @RequestBody DccRegistrationCertificateReminderScheduleUpdateReqVO reqVO) {
        return success(DccRegistrationCertificateReminderConfigRespVO.of(configService.updateSchedule(
                TenantContextHolder.getRequiredTenantId(), getLoginUserId(), reqVO.enabled(),
                reqVO.dailyRunTime(), reqVO.expectedRowVersion())));
    }
}
