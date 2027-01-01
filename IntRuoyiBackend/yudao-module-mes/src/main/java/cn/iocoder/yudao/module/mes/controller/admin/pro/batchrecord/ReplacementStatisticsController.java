package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementStatistics;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.ReplacementStatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/mes/pro/edhr-batch-execution/replacement-statistics")
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermission('mes:pro-edhr-batch-execution:query')")
public class ReplacementStatisticsController {
    private final ReplacementStatisticsService service;

    @GetMapping("/orders")
    public CommonResult<List<ReplacementStatistics.Reference>> orders() {
        return success(service.references(getLoginUserId()));
    }

    @GetMapping
    public CommonResult<ReplacementStatistics.Result> query(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam ReplacementStatistics.Basis basis) {
        return success(service.query(getLoginUserId(), start, basis));
    }
}
