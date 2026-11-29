package cn.iocoder.yudao.module.erp.controller.admin.sync;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.service.sync.admin.ErpFailureRetryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
@RequiredArgsConstructor
@RequestMapping("/erp/kingdee-sync/failure/retry")
@PreAuthorize("@ss.hasPermission('erp:kingdee-sync:query')")
public class ErpFailureRetryController {
    private final ErpFailureRetryService service;
    @PostMapping public CommonResult<ErpFailureRetryService.Outcome> retry(@RequestParam long runId,@RequestParam long failureId) {
        return CommonResult.success(service.retry(runId,failureId));
    }
    @GetMapping public CommonResult<List<Map<String,Object>>> history(@RequestParam long runId,@RequestParam long failureId) {
        return CommonResult.success(service.history(runId,failureId));
    }
}
