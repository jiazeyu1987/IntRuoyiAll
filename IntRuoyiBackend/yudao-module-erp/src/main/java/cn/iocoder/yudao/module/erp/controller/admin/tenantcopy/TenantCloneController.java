package cn.iocoder.yudao.module.erp.controller.admin.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.service.tenantcopy.TenantCloneService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.TENANT_CLONE_REJECTED;

@Tag(name = "管理后台 - 租户选择性克隆")
@RestController
@RequestMapping("/erp/tenant-copy/clone")
@RequiredArgsConstructor
@Validated
@PreAuthorize("@ss.hasRole('super_admin') and @ss.hasPermission('system:tenant:update') and @ss.hasPermission('system:tenant:create')")
public class TenantCloneController {
    private final TenantCloneService service;

    @GetMapping("/catalog")
    @Operation(summary = "查看克隆模块、依赖和个人模板")
    public CommonResult<TenantCloneService.Catalog> catalog() {
        return success(service.catalog());
    }

    @PostMapping("/template")
    @Operation(summary = "保存个人克隆范围")
    public CommonResult<Boolean> save(@Valid @RequestBody TenantCloneService.SaveTemplate template) {
        service.saveTemplate(template);
        return success(true);
    }

    @DeleteMapping("/template")
    @Operation(summary = "删除个人克隆范围")
    public CommonResult<Boolean> delete(@RequestParam @Positive long id) {
        service.deleteTemplate(id);
        return success(true);
    }

    @PostMapping("/preview")
    @Operation(summary = "租户克隆预检查")
    @ApiAccessLog(requestEnable = false)
    public CommonResult<TenantCloneService.Result> preview(@Valid @RequestBody TenantCloneService.Request request) {
        return success(service.preview(request));
    }

    @PostMapping("/execute")
    @Operation(summary = "确认克隆已检查的租户数据")
    @ApiAccessLog(requestEnable = false, responseEnable = true)
    public CommonResult<TenantCloneService.Result> execute(@Valid @RequestBody TenantCloneService.Request request) {
        return success(service.execute(request));
    }

    @ExceptionHandler(ErpOperationRejectedException.class)
    public CommonResult<Void> rejected(ErpOperationRejectedException error) {
        return CommonResult.error(TENANT_CLONE_REJECTED.getCode(), "租户克隆未完成：" + error.getMessage());
    }
}
