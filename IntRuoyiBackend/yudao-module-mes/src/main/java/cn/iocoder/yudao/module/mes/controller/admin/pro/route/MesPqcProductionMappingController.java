package cn.iocoder.yudao.module.mes.controller.admin.pro.route;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.route.MesPqcProductionMappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/mes/pro/route/pqc-mapping")
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermission('mes:pro-route:update') and @ss.hasPermission('mes:qc-template:query')")
public class MesPqcProductionMappingController {
    private final MesPqcProductionMappingService service;

    @GetMapping
    public CommonResult<MesPqcProductionMappingService.Config> get(@RequestParam("routeId") Long routeId) {
        return success(service.load(routeId));
    }

    @PostMapping
    public CommonResult<Boolean> save(@RequestParam("routeId") Long routeId,
                                      @RequestBody MesPqcProductionMappingService.Edit edit) {
        service.save(routeId, edit);
        return success(true);
    }
}
