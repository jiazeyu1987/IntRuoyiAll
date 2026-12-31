package cn.iocoder.yudao.module.system.controller.admin.permission;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.permission.PermissionAssignRoleDataScopeReqVO;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.permission.PermissionAssignRoleMenuReqVO;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.permission.PermissionAssignUserRoleReqVO;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 权限 Controller，提供赋予用户、角色的权限的 API 接口
 *
 * @author 瑛泰源码
 */
@Tag(name = "管理后台 - 权限")
@RestController
@lombok.extern.slf4j.Slf4j
@RequestMapping("/system/permission")
public class PermissionController {

    @Resource
    private PermissionService permissionService;
    @Resource
    private TenantService tenantService;

    @Operation(summary = "获得角色拥有的菜单编号")
    @Parameter(name = "roleId", description = "角色编号", required = true)
    @GetMapping("/list-role-menus")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-role-menu')")
    public CommonResult<Set<Long>> getRoleMenuList(Long roleId) {
        return success(permissionService.getRoleMenuListByRoleId(roleId));
    }

    @PostMapping("/assign-role-menu")
    @Operation(summary = "赋予角色菜单")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-role-menu')")
    public CommonResult<Boolean> assignRoleMenu(@Validated @RequestBody PermissionAssignRoleMenuReqVO reqVO) {
        long started = System.nanoTime();
        boolean completed = false;
        try {
            // 开启多租户的情况下，需要过滤掉未开通的菜单
            tenantService.handleTenantMenu(menuIds -> reqVO.getMenuIds().removeIf(menuId -> !CollUtil.contains(menuIds, menuId)));
            log.info("permission.role-menu phase=tenant-menu-filter tenantId={} roleId={} elapsedMs={}",
                    cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId(), reqVO.getRoleId(),
                    java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            permissionService.assignRoleMenu(reqVO.getRoleId(), reqVO.getMenuIds(),
                    reqVO.getReason(), reqVO.getIdempotencyKey());
            completed = true;
            return success(true);
        } finally {
            // Includes the service proxy's transaction completion and both cache evictions.
            log.info("permission.role-menu phase=request-total tenantId={} roleId={} success={} elapsedMs={}",
                    cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId(), reqVO.getRoleId(), completed,
                    java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }
    }

    @PostMapping("/assign-role-data-scope")
    @Operation(summary = "赋予角色数据权限")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-role-data-scope')")
    public CommonResult<Boolean> assignRoleDataScope(@Valid @RequestBody PermissionAssignRoleDataScopeReqVO reqVO) {
        permissionService.assignRoleDataScope(reqVO.getRoleId(), reqVO.getDataScope(), reqVO.getDataScopeDeptIds(),
                reqVO.getReason(), reqVO.getIdempotencyKey());
        return success(true);
    }

    @Operation(summary = "获得管理员拥有的角色编号列表")
    @Parameter(name = "userId", description = "用户编号", required = true)
    @GetMapping("/list-user-roles")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-user-role')")
    public CommonResult<Set<Long>> listAdminRoles(@RequestParam("userId") Long userId) {
        return success(permissionService.getDirectRoleIds(userId));
    }

    @GetMapping("/role-targets")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-user-role')")
    public CommonResult<PermissionService.RoleTargets> roleTargets(@RequestParam("roleId") Long roleId) {
        return success(permissionService.getRoleTargets(roleId));
    }

    public record DepartmentAssignment(@NotNull @Positive Long roleId,
                                       @NotNull Set<@NotNull @Positive Long> expectedDeptIds,
                                       @NotNull Set<@NotNull @Positive Long> deptIds,
                                       @NotNull Set<@NotNull @Positive Long> expectedExcludedUserIds,
                                       @NotNull Set<@NotNull @Positive Long> excludedUserIds,
                                       @NotBlank String reason, @NotBlank String idempotencyKey) {}

    @PostMapping("/assign-role-departments")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-user-role')")
    public CommonResult<Boolean> assignRoleDepartments(@Valid @RequestBody DepartmentAssignment request) {
        permissionService.assignRoleDepartments(request.roleId(), request.expectedDeptIds(), request.deptIds(),
                request.expectedExcludedUserIds(), request.excludedUserIds(), request.reason(), request.idempotencyKey());
        return success(true);
    }

    @GetMapping("/registration-scopes")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-user-role')")
    public CommonResult<java.util.Map<Long, Set<String>>> registrationScopes() {
        return success(permissionService.getRegistrationScopes());
    }

    @Operation(summary = "赋予用户角色")
    @PostMapping("/assign-user-role")
    @PreAuthorize("@ss.hasPermission('system:permission:assign-user-role')")
    public CommonResult<Boolean> assignUserRole(@Validated @RequestBody PermissionAssignUserRoleReqVO reqVO) {
        permissionService.assignUserRole(reqVO.getUserId(), reqVO.getRoleIds(), reqVO.getRegistrationTypes(),
                reqVO.getReason(), reqVO.getIdempotencyKey());
        return success(true);
    }

}
