package cn.iocoder.yudao.module.mes.controller.admin.pro.tenantclone;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.LocalEdhrCloneService;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.LocalEdhrCloneService.Request;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.LocalEdhrCloneService.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.TENANT_CLONE_REJECTED;

@RestController
@RequestMapping("/mes/pro/local-edhr-clone")
@RequiredArgsConstructor
@Profile("local")
@ConditionalOnProperty(name="intruoyi.local-edhr-clone.enabled",havingValue="true")
@PreAuthorize("@ss.hasRole('super_admin') and @ss.hasPermission('system:tenant:create') and @ss.hasPermission('system:tenant:update')")
public class LocalEdhrCloneController {
    private final LocalEdhrCloneService service;

    @PostMapping("/preview")
    @ApiAccessLog(requestEnable=false,responseEnable=false)
    public CommonResult<Result> preview(@RequestBody @Valid Request request) {
        return CommonResult.success(service.run(request,false));
    }
    @PostMapping("/execute")
    @ApiAccessLog(requestEnable=false,responseEnable=false)
    public CommonResult<Result> execute(@RequestBody @Valid Request request) {
        return CommonResult.success(service.run(request,true));
    }
    @ExceptionHandler(ErpOperationRejectedException.class)
    public CommonResult<Void> rejected(ErpOperationRejectedException error) {
        return CommonResult.error(TENANT_CLONE_REJECTED.getCode(),error.getMessage());
    }
}
