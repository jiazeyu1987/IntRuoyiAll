package cn.iocoder.yudao.module.dcc.controller.admin.projectcode;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderDownloadGrantService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dcc/qms-folder-download-grants")
public class DccQmsFolderDownloadGrantController {
    @Resource private DccQmsFolderDownloadGrantService service;

    @PostMapping("/{folderId}/options")
    public CommonResult<Options> options(@PathVariable Long folderId, @RequestBody Filter filter) {
        return success(service.options(folderId, filter));
    }

    @GetMapping("/{folderId}/history")
    public CommonResult<Page<History>> history(@PathVariable Long folderId,
            @RequestParam(defaultValue = "") String actor, @RequestParam(defaultValue = "") String target,
            @RequestParam int page, @RequestParam int size) {
        return success(service.history(folderId, actor, target, page, size));
    }

    @GetMapping("/{folderId}")
    public CommonResult<View> get(@PathVariable Long folderId) {
        return success(service.get(folderId));
    }

    @PutMapping("/{folderId}")
    public CommonResult<Boolean> save(@PathVariable Long folderId, @RequestBody Save req) {
        service.save(folderId, req);
        return success(true);
    }
}
