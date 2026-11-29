package cn.iocoder.yudao.module.erp.controller.admin.tenantcopy;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyService;
import cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

@Tag(name = "管理后台 - 租户ERP数据复制")
@RestController
@RequestMapping("/erp/tenant-copy")
@Validated
@RequiredArgsConstructor
@PreAuthorize("@ss.hasPermission('system:tenant:update') and @ss.hasRole('super_admin')")
public class ErpTenantCopyController {
    private final ErpTenantCopyService service;

    public record Request(@NotNull @Positive Long sourceTenantId, @NotNull @Positive Long targetTenantId) { }

    @PostMapping("/preview")
    @Operation(summary = "核验空目标租户、同ERP账套并预览可复制数据")
    public CommonResult<ErpTenantCopyService.Result> preview(@Valid @RequestBody Request request) {
        try { return success(service.preview(request.sourceTenantId(), request.targetTenantId())); }
        catch (IllegalStateException failure) { throw exception(ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED, failure.getMessage()); }
    }

    @PostMapping("/execute")
    @cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog(responseEnable = true)
    @Operation(summary = "将ERP数据及来源关联原子复制到空租户，保留目标独立同步能力")
    public CommonResult<ErpTenantCopyService.Result> execute(@Valid @RequestBody Request request) {
        try { return success(service.copy(request.sourceTenantId(), request.targetTenantId())); }
        catch (IllegalStateException failure) { throw exception(ErrorCodeConstants.KINGDEE_TABLE_AUTO_SYNC_EXECUTE_FAILED, failure.getMessage()); }
    }
}
