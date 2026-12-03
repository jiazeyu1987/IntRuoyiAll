package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderMaterialRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mes/pro/process-pool/team-leader/active-order/material-registration")
@PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
public class OrderMaterialRegistrationController {
    private final OrderMaterialRegistrationService service;
    @GetMapping public CommonResult<OrderMaterialRegistrationService.View> view(@RequestParam Long activeOrderId) {
        return success(service.view(getLoginUserId(), activeOrderId));
    }
    @PutMapping public CommonResult<OrderMaterialRegistrationService.View> save(@RequestParam Long activeOrderId,
            @RequestBody OrderMaterialRegistrationService.Command command) {
        return success(service.save(getLoginUserId(), activeOrderId, command));
    }
}
