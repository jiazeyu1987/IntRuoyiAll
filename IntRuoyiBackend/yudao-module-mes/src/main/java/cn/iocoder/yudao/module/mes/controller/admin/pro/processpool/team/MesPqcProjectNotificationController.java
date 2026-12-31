package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPqcProjectNotificationService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mes/pro/process-pool/team-leader/pqc-project-notifications")
@PreAuthorize("@ss.hasAnyRoles('pqc_leader_permission','pqc_packaging_leader_permission')"
        + " and @ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
public class MesPqcProjectNotificationController {
    private final MesPqcProjectNotificationService service;

    public record SaveRequest(@NotNull @Positive Long projectId,
                              @NotNull List<@NotNull @Positive Long> userIds) {}

    @GetMapping
    @Operation(summary = "查看本组各项目的 PQC 通知接收人")
    public CommonResult<MesPqcProjectNotificationService.Settings> getSettings() {
        return CommonResult.success(service.settings(SecurityFrameworkUtils.getLoginUserId()));
    }

    @PutMapping
    @Operation(summary = "替换本组指定项目的通知接收人，空列表清除本组配置")
    public CommonResult<Boolean> save(@Valid @RequestBody SaveRequest request) {
        service.replace(SecurityFrameworkUtils.getLoginUserId(), request.projectId(), request.userIds());
        return CommonResult.success(true);
    }
}
