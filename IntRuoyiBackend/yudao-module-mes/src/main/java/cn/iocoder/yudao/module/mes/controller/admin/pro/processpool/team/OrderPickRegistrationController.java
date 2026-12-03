package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickRegistrationService.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/mes/pro/process-pool/team-leader/active-order/pick-source")
@PreAuthorize("@ss.hasPermission('mes:pro-process-pool-team-leader:maintain')")
public class OrderPickRegistrationController {
    private final OrderPickRegistrationService service;
    @GetMapping public CommonResult<View> view(@RequestParam Long activeOrderId) {
        return success(service.view(getLoginUserId(),activeOrderId));
    }
    @GetMapping("/erp") public CommonResult<List<ErpRow>> preview(@RequestParam Long activeOrderId) {
        return success(service.preview(getLoginUserId(),activeOrderId));
    }
    @GetMapping("/materials") public CommonResult<List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.OrderPickMaterialCatalog.Material>> materials(@RequestParam Long activeOrderId) {
        return success(service.materials(getLoginUserId(), activeOrderId));
    }
    @PutMapping public CommonResult<View> save(@RequestParam Long activeOrderId,@RequestBody Command command) {
        return success(service.save(getLoginUserId(),activeOrderId,command));
    }
}
