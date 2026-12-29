package cn.iocoder.yudao.module.system.controller.admin.datasync;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@Validated
@RequiredArgsConstructor
@RequestMapping("/system/data-sync-edit-history")
public class DataSyncEditHistoryController {

    private final DataSyncEditHistoryService historyService;

    @GetMapping("/page")
    @Operation(summary = "查看数据同步列表中指定记录的修改历史")
    @PreAuthorize("@ss.hasPermission(@dataSyncEditHistoryService.permissionFor(#p0))")
    public CommonResult<PageResult<DataSyncEditHistoryService.Entry>> getPage(
            @RequestParam @NotBlank String resource, @RequestParam @NotBlank @Size(max = 384) String recordId,
            @Valid PageParam page) {
        return success(historyService.getPage(resource, recordId, page));
    }
}
