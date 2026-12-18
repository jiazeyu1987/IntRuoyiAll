package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesLeaderEntrySettingMapper.Setting;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesLeaderEntrySettingService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesLeaderEntrySettingService.EntryPolicy;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mes/pro/process-pool/team-leader/production-entry")
public class MesLeaderEntrySettingController {
    private final MesLeaderEntrySettingService service;

    public record UpdateRequest(@NotNull Boolean productionRequired, @NotNull Boolean packagingRequired) {}

    @GetMapping("/setting")
    @Operation(summary = "读取当前租户工作台身份验证配置")
    @PreAuthorize("@ss.hasPermission('infra:config:query')")
    public CommonResult<Setting> get() {
        return success(service.get());
    }

    @PutMapping("/setting")
    @Operation(summary = "修改当前租户工作台身份验证配置")
    @PreAuthorize("@ss.hasPermission('infra:config:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody UpdateRequest request) {
        service.update(request.productionRequired(), request.packagingRequired());
        return success(true);
    }

    @GetMapping("/policy")
    @Operation(summary = "查询当前登录人进入生产班长或包装组长工作台的验证要求")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:query')")
    public CommonResult<EntryPolicy> currentPolicy() {
        return success(service.currentPolicy());
    }
}
