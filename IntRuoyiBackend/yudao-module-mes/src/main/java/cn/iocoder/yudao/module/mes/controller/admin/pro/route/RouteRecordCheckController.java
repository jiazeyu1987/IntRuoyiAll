package cn.iocoder.yudao.module.mes.controller.admin.pro.route;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.routecheck.RouteRecordCheckService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - MES 工艺文件一致性检查")
@RestController
@RequestMapping("/mes/pro/route-record-check")
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermission('mes:pro-route:version-query') and @ss.hasPermission('mes:qc-template:query') "
        + "and @ss.hasPermission('mes:pro-route:batch-record-config:query')")
public class RouteRecordCheckController {
    private final RouteRecordCheckService service;
    private final ObjectMapper mapper;

    @GetMapping("/choices")
    public CommonResult<RouteRecordCheckService.Choices> choices(@RequestParam("routeId") Long routeId) {
        return success(service.choices(routeId));
    }

    @PostMapping("/preview")
    public CommonResult<RouteRecordCheckService.Report> preview(
            @RequestParam("routeVersion") Long routeVersion, @RequestParam("qaVersion") Long qaVersion,
            @RequestParam("production") MultipartFile production, @RequestParam("inspection") MultipartFile inspection) throws IOException {
        return success(service.check(routeVersion, qaVersion, production, inspection));
    }

    @PostMapping("/draft")
    public CommonResult<RouteRecordCheckService.Receipt> draft(
            @RequestParam("routeVersion") Long routeVersion, @RequestParam("qaVersion") Long qaVersion,
            @RequestParam("production") MultipartFile production, @RequestParam("inspection") MultipartFile inspection,
            @RequestParam("selection") String selection) throws IOException {
        return success(service.apply(routeVersion, qaVersion, production, inspection,
                mapper.readValue(selection, RouteRecordCheckService.SelectionRequest.class)));
    }
}
