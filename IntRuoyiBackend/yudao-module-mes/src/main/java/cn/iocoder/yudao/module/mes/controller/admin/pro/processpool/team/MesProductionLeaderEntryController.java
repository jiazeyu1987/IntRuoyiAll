package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureAuthenticationFacade;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mes/pro/process-pool/team-leader")
public class MesProductionLeaderEntryController {
    private final ElectronicSignatureAuthenticationFacade authentication;

    public record EntryRequest(@NotBlank(message = "请输入电子签名凭据") String signaturePassword) {
        @Override
        public String toString() {
            return "EntryRequest[signaturePassword=<redacted>]";
        }
    }

    @PostMapping("/production-entry/verify")
    @Operation(summary = "验证进入生产组长页签的本人电子签名凭据")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    @ApiAccessLog(requestEnable = false, sanitizeKeys = "signaturePassword")
    public CommonResult<Boolean> verify(@Valid @RequestBody EntryRequest request) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        authentication.authenticate(new SignatureAuthenticationRequest(
                TenantContextHolder.getRequiredTenantId(), "SYSTEM_USER", userId, userId,
                "production-entry:" + UUID.randomUUID(), request.signaturePassword()));
        return CommonResult.success(true);
    }
}
