package cn.iocoder.yudao.module.dcc.controller.admin.projectcode;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderDownloadGrantService;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Kind;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/dcc/qms-folder-{grantType:browse|download}-grants")
public class DccQmsFolderDownloadGrantController {
    @Resource private DccQmsFolderDownloadGrantService service;

    private Kind kind(String grantType) {
        return Kind.valueOf(grantType.toUpperCase(java.util.Locale.ROOT));
    }

    @PostMapping("/{folderId}/options")
    public CommonResult<Options> options(@PathVariable String grantType, @PathVariable Long folderId, @RequestBody Filter filter) {
        return success(service.options(kind(grantType), folderId, filter));
    }

    @GetMapping("/{folderId}/history")
    public CommonResult<Page<History>> history(@PathVariable String grantType, @PathVariable Long folderId,
            @RequestParam(defaultValue = "") String actor, @RequestParam(defaultValue = "") String target,
            @RequestParam int page, @RequestParam int size) {
        return success(service.history(kind(grantType), folderId, actor, target, page, size));
    }

    @GetMapping("/{folderId}")
    public CommonResult<View> get(@PathVariable String grantType, @PathVariable Long folderId) {
        return success(service.get(kind(grantType), folderId));
    }

    @PutMapping("/{folderId}")
    public CommonResult<Boolean> save(@PathVariable String grantType, @PathVariable Long folderId, @RequestBody Save req) {
        service.save(kind(grantType), folderId, req);
        return success(true);
    }
}
