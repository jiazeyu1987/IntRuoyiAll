package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.*;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrLifecycleHandoverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mes/pro/edhr-lifecycle-handover")
@RequiredArgsConstructor
@Validated
public class MesEdhrLifecycleHandoverController {
    private final MesEdhrLifecycleHandoverService service;

    @ExceptionHandler(cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException.class)
    public CommonResult<cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO> handleReleaseBlocker(
            cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException exception) {
        return cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowExceptionAdvice.toResult(exception);
    }
    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('system:user:query')")
    public CommonResult<PageResult<MesEdhrLifecycleHandoverService.Row>> page(@Valid PageParam page,
            @RequestParam Long assigneeUserId) {
        return CommonResult.success(service.page(page, assigneeUserId));
    }
    @PutMapping
    @PreAuthorize("@ss.hasPermission('system:user:update')")
    public CommonResult<Boolean> transfer(@Valid @RequestBody MesEdhrLifecycleHandoverService.Request request) {
        service.transfer(request);
        return CommonResult.success(true);
    }
}
