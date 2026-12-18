package cn.iocoder.yudao.module.mes.controller.admin.dv.machinery;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderRuntimeConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderRuntimeConfigService.ExecutionDeviceLink;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/mes/dv/machinery")
@RequiredArgsConstructor
public class MesMachineryExecutionDeviceController {
    private final MesTeamLeaderRuntimeConfigService runtimeConfig;

    public record LinkRequest(@NotNull Long id, @NotBlank String code, @NotBlank String name) {}

    @PostMapping("/link-execution-device")
    @Operation(summary = "为生产中的台账设备建立唯一执行设备身份")
    @PreAuthorize("@ss.hasPermission('mes:dv-machinery:update')")
    public CommonResult<ExecutionDeviceLink> link(@Valid @RequestBody LinkRequest request) {
        return success(runtimeConfig.linkMachinery(request.id(), request.code(), request.name(),
                SecurityFrameworkUtils.getLoginUserId()));
    }
}
