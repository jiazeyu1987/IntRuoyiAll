package cn.iocoder.yudao.module.dcc.controller.admin.file;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileHistoricalImportReqVO;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileHistoricalImportService;
import cn.iocoder.yudao.module.dcc.service.file.DccOfflineRevisionService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/dcc/controlled-file-imports")
public class DccControlledFileHistoricalImportController {
    @Resource private DccControlledFileHistoricalImportService imports;

    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileHistoricalImportService.Options> options(
            @RequestParam(required=false) Long dccProjectCodeId) {
        return success(imports.options(getLoginUserId(),dccProjectCodeId));
    }

    @GetMapping("/archive-folders")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<java.util.List<DccOfflineRevisionService.ArchiveFolder>> archiveFolders(
            @RequestParam Long predecessorId) {
        return success(revisions.archiveFolders(getLoginUserId(), predecessorId));
    }

    @GetMapping("/revision-sources/search")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<java.util.List<DccOfflineRevisionService.Match>> search(@RequestParam String keyword) {
        return success(revisions.search(getLoginUserId(), keyword));
    }

    @GetMapping("/revision-sources")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<java.util.List<DccOfflineRevisionService.Source>> sources(
            @RequestParam Long dccProjectCodeId, @RequestParam Long folderId) {
        return success(revisions.sources(getLoginUserId(), dccProjectCodeId, folderId));
    }

    @Resource private DccOfflineRevisionService revisions;

    @PostMapping(consumes="multipart/form-data")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileHistoricalImportService.Result> create(
            @Valid @ModelAttribute DccControlledFileHistoricalImportReqVO request) throws java.io.IOException {
        if (request.getPredecessorId() != null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "请使用线下升版提交");
        return success(imports.create(getLoginUserId(),request));
    }

    @PostMapping(value="/offline-revision", consumes="multipart/form-data")
    @PreAuthorize("isAuthenticated()")
    public CommonResult<DccControlledFileHistoricalImportService.Result> submitOfflineRevision(
            @Valid @ModelAttribute DccControlledFileHistoricalImportReqVO request) throws java.io.IOException {
        if (request.getPredecessorId() == null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "请选择原受控文件");
        return success(imports.create(getLoginUserId(),request));
    }
}
