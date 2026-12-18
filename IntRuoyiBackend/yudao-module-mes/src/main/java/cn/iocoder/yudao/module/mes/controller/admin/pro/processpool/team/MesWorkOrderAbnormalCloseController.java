package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesWorkOrderAbnormalCloseReqVO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesWorkOrderAbnormalCloseService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mes/pro/process-pool/team-leader/work-order/abnormal")
@RequiredArgsConstructor
public class MesWorkOrderAbnormalCloseController {
    private final MesWorkOrderAbnormalCloseService closeService;

    @GetMapping("/disposition")
    @Operation(summary = "读取本人负责的当前工单异常及处置版本")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:abnormal') and "
            + "@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<MesWorkOrderAbnormalCloseService.Disposition> disposition(
            @RequestParam("activeOrderId") Long activeOrderId) {
        return CommonResult.success(closeService.disposition(SecurityFrameworkUtils.getLoginUserId(), activeOrderId));
    }

    @PostMapping("/close")
    @Operation(summary = "所属生产组长签署工单异常处置结论")
    @PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:abnormal') and "
            + "@ss.hasPermission('mes:pro-process-pool-team-leader:review')")
    public CommonResult<Boolean> close(@Valid @RequestBody MesWorkOrderAbnormalCloseReqVO request) {
        closeService.close(SecurityFrameworkUtils.getLoginUserId(), request);
        return CommonResult.success(true);
    }
}
