package cn.iocoder.yudao.module.system.controller.admin.permission;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuSimpleRespVO;
import cn.iocoder.yudao.module.system.service.permission.TenantCommonMenuService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.FORBIDDEN;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

@RestController
@RequestMapping("/system/permission/tenant-common-menus")
@PreAuthorize("@ss.hasAnyRoles('tenant_admin','super_admin') and @ss.hasPermission('system:permission:assign-role-menu')")
public class TenantCommonMenuController {
    @Resource private TenantCommonMenuService service;

    public record Configuration(Long tenantId, Set<Long> menuIds, List<MenuSimpleRespVO> choices) {}
    public record Change(@NotNull Long tenantId, @NotNull Set<@NotNull @Positive Long> menuIds,
                         @NotBlank @Size(max=500) String reason, @NotBlank String idempotencyKey) {}

    private Long ownTenant() {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var actor = SecurityFrameworkUtils.getLoginUser();
        if (actor == null || !tenant.equals(actor.getTenantId())) throw exception(FORBIDDEN);
        return tenant;
    }

    @GetMapping
    public CommonResult<Configuration> get() {
        return CommonResult.success(new Configuration(ownTenant(), service.configured(),
                BeanUtils.toBean(service.choices(), MenuSimpleRespVO.class)));
    }

    @PostMapping
    public CommonResult<Boolean> save(@Valid @RequestBody Change change) {
        if (!ownTenant().equals(change.tenantId())) throw exception(FORBIDDEN);
        service.assign(change.menuIds(), change.reason(), change.idempotencyKey());
        return CommonResult.success(true);
    }
}
