package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.controller.admin.auth.AuthController;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuListReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.*;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.*;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.*;
import cn.iocoder.yudao.module.system.dal.mysql.tenant.TenantMapper;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantServiceImpl;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Exercises real package/menu filtering, authorization and login projection without a running server. */
class TenantAdminPackageBoundaryTest {
    @ParameterizedTest
    @ValueSource(strings = {"erp", "crm", "ai"})
    void packageControlsAdministratorMenusAndApiEvenWithStaleRoleGrants(String module) {
        checkPackage(module, module + ":example:query", "tenant_admin", 169L, 0, true, true);
    }

    @ParameterizedTest
    @CsvSource({
            "dcc_registration_certificate_approver,169,0,true,true",
            "dcc_registration_certificate_approver,169,0,false,false",
            "dcc_registration_certificate_approver,169,1,true,false",
            "dcc_registration_certificate_approver,170,0,true,false",
            "dcc_executive_viewer,169,0,true,true",
            "dcc_executive_viewer,169,0,false,false",
            "dcc_executive_viewer,169,1,true,false",
            "dcc_executive_viewer,170,0,true,false",
            "tenant_admin,169,0,false,true",
            "super_admin,169,0,false,true",
            "registration_reader,169,0,true,false",
            "bpm_admin,169,0,true,false"
    })
    void dashboardChecksRoleAndPackageForBothNavigationAndData(String code, long tenantId, int status,
                                                               boolean granted, boolean allowed) {
        checkPackage("mdm", PermissionService.REGISTRATION_DASHBOARD, code, tenantId, status, granted, allowed);
    }

    @ParameterizedTest
    @CsvSource({"169,0,true,true", "169,0,false,false", "169,1,true,false", "170,0,true,false"})
    void executiveDocumentDashboardRequiresRoleGrantAndTenantPackage(long tenantId, int status,
                                                                     boolean granted, boolean allowed) {
        checkPackage("dcc", PermissionService.DOCUMENT_DASHBOARD, "dcc_executive_viewer", tenantId,
                status, granted, allowed);
    }

    private void checkPackage(String module, String permission, String code, long tenantId, int status,
                              boolean granted, boolean allowed) {
        var permissionService = new PermissionServiceImpl();
        var menuService = new MenuServiceImpl();
        var tenantService = new TenantServiceImpl();
        var authController = new AuthController();
        var menuMapper = mock(MenuMapper.class);
        var tenantMapper = mock(TenantMapper.class);
        var packageService = mock(TenantPackageService.class);
        var roles = mock(RoleService.class);
        var roleMenus = mock(RoleMenuMapper.class);
        var userRoles = mock(UserRoleMapper.class);
        var users = mock(AdminUserService.class);
        var properties = new TenantProperties();
        properties.setEnable(true);

        ReflectionTestUtils.setField(tenantService, "tenantProperties", properties);
        ReflectionTestUtils.setField(tenantService, "tenantMapper", tenantMapper);
        ReflectionTestUtils.setField(tenantService, "tenantPackageService", packageService);
        ReflectionTestUtils.setField(menuService, "menuMapper", menuMapper);
        ReflectionTestUtils.setField(menuService, "tenantService", tenantService);
        ReflectionTestUtils.setField(permissionService, "menuService", menuService);
        ReflectionTestUtils.setField(permissionService, "roleService", roles);
        ReflectionTestUtils.setField(permissionService, "roleMenuMapper", roleMenus);
        ReflectionTestUtils.setField(permissionService, "userRoleMapper", userRoles);
        var entitlement = mock(SystemEntitlementService.class);
        var common = mock(TenantCommonMenuService.class);
        ReflectionTestUtils.setField(permissionService, "systemEntitlementService", entitlement);
        ReflectionTestUtils.setField(permissionService, "commonMenuService", common);
        ReflectionTestUtils.setField(permissionService, "temporaryRoleGrantService", mock(TemporaryRoleGrantService.class));
        ReflectionTestUtils.setField(authController, "permissionService", permissionService);
        ReflectionTestUtils.setField(authController, "menuService", menuService);
        ReflectionTestUtils.setField(authController, "roleService", roles);
        ReflectionTestUtils.setField(authController, "userService", users);

        List<MenuDO> menus = List.of(
                menu(1L, 0L, "mes", null, 1), menu(11L, 1L, "work", "mes:pro-feedback:query", 2),
                menu(2L, 0L, module, null, 1), menu(22L, 2L, "example", permission, 2));
        var tenantPackage = new TenantPackageDO().setId(114L).setMenuIds(Set.of(1L, 11L));
        when(tenantMapper.selectById(169L)).thenReturn(new TenantDO().setId(169L).setPackageId(114L));
        when(packageService.getTenantPackage(114L)).thenReturn(tenantPackage);
        when(menuMapper.selectList(any(MenuListReqVO.class))).thenAnswer(invocation -> new ArrayList<>(menus));
        when(menuMapper.selectListByPermission(permission)).thenReturn(List.of(menus.get(3)));
        when(menuMapper.selectByIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return menus.stream().filter(menu -> ids.contains(menu.getId())).toList();
        });
        when(menuMapper.selectById(1L)).thenReturn(menus.get(0));
        when(menuMapper.selectById(2L)).thenReturn(menus.get(2));
        var role = new RoleDO().setId(5L).setCode(code).setStatus(status);
        role.setTenantId(tenantId);
        when(roles.getRoleListFromCache(Set.of(5L))).thenReturn(List.of(role));
        when(roles.getRoleList(Set.of(5L))).thenReturn(List.of(role));
        when(roles.hasAnySuperAdmin(Set.of(5L))).thenReturn("super_admin".equals(code));
        when(menuMapper.selectList()).thenReturn(menus);
        var grant = new RoleMenuDO().setRoleId(5L).setMenuId(22L);
        when(roleMenus.selectListByRoleId(Set.of(5L))).thenReturn(granted ? List.of(grant) : List.of());
        when(roleMenus.selectListByMenuId(22L)).thenReturn(granted ? List.of(grant) : List.of());
        boolean executive = "dcc_executive_viewer".equals(code);
        if (executive) {
            // 单独分配集团管理层即可看板下钻，不能借错误的菜单绑定获得普通查询。
            String query = PermissionService.DOCUMENT_DASHBOARD.equals(permission)
                    ? "dcc:controlled-file:query" : "dcc:registration-certificate:query-current";
            menus.get(1).setPermission(query);
            var stale = new RoleMenuDO().setRoleId(5L).setMenuId(11L);
            when(roleMenus.selectListByRoleId(Set.of(5L))).thenReturn(granted ? List.of(grant, stale) : List.of(stale));
            when(roleMenus.selectListByMenuId(11L)).thenReturn(List.of(stale));
            when(menuMapper.selectListByPermission(query)).thenReturn(List.of(menus.get(1)));
        } else if (PermissionService.REGISTRATION_DASHBOARD.equals(permission)) {
            // 普通查询仍可用。即使历史权益、通用菜单都含看板，也不能取代目标角色。
            String query = "dcc:registration-certificate:query-current";
            menus.get(1).setPermission(query);
            when(entitlement.hasAnyPermission(100L, query)).thenReturn(true);
            when(entitlement.hasAnyPermission(100L, permission)).thenReturn(true);
            when(entitlement.getActiveMenuIdsByUserId(100L)).thenReturn(Set.of(11L, 22L));
            when(common.effective(100L)).thenReturn(List.of(menus.get(3)));
        }
        when(userRoles.selectListByUserId(100L)).thenReturn(List.of(new UserRoleDO().setUserId(100L).setRoleId(5L)));
        when(users.getUser(100L)).thenReturn(new AdminUserDO().setId(100L).setUsername("yingtaigroupadmin"));

        TenantContextHolder.setTenantId(169L);
        try (var security = mockStatic(SecurityFrameworkUtils.class);
             var spring = mockStatic(SpringUtil.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(100L);
            spring.when(() -> SpringUtil.getBean(PermissionServiceImpl.class)).thenReturn(permissionService);
            for (boolean included : List.of(false, true, false)) {
                tenantPackage.setMenuIds(included ? Set.of(1L, 11L, 2L, 22L) : Set.of(1L, 11L));
                boolean expected = included && allowed;
                assertEquals(expected, permissionService.hasAnyPermissions(100L, permission));
                if (PermissionService.DOCUMENT_DASHBOARD.equals(permission)) {
                    assertEquals(expected, permissionService.hasExecutiveDocumentDashboard(100L));
                }
                assertEquals(expected, permissionService.hasAnyPermissionsInRoles(Set.of(5L), permission));
                var info = authController.getPermissionInfo().getData();
                assertEquals(expected, info.getPermissions().contains(permission));
                assertEquals(expected, info.getMenus().stream().anyMatch(menu -> module.equals(menu.getPath())));
                if (executive) {
                    assertEquals(expected ? Set.of(permission) : Set.of(), info.getPermissions());
                    assertFalse(permissionService.hasAnyPermissions(100L, menus.get(1).getPermission()));
                    assertFalse(info.getMenus().stream().anyMatch(menu -> "mes".equals(menu.getPath())));
                } else {
                    assertTrue(info.getMenus().stream().anyMatch(menu -> "mes".equals(menu.getPath())));
                    assertTrue(info.getPermissions().contains(menus.get(1).getPermission()));
                }
                if (!executive && PermissionService.REGISTRATION_DASHBOARD.equals(permission)) {
                    assertTrue(permissionService.hasAnyPermissions(100L, permission, menus.get(1).getPermission()));
                }
            }
        } finally {
            TenantContextHolder.clear();
        }
    }

    @org.junit.jupiter.api.Test
    void executiveRoleDoesNotExpandOtherRoles() {
        var service = new PermissionServiceImpl();
        var roles = mock(RoleService.class);
        var roleMenus = mock(RoleMenuMapper.class);
        var menus = mock(MenuService.class);
        ReflectionTestUtils.setField(service, "roleService", roles);
        ReflectionTestUtils.setField(service, "roleMenuMapper", roleMenus);
        ReflectionTestUtils.setField(service, "menuService", menus);
        var executive = new RoleDO().setId(5L).setCode("dcc_executive_viewer").setStatus(0);
        var reader = new RoleDO().setId(6L).setCode("registration_reader").setStatus(0);
        executive.setTenantId(169L);
        reader.setTenantId(169L);
        var ids = Set.of(5L, 6L);
        when(roles.getRoleListFromCache(ids)).thenReturn(List.of(executive, reader));
        String query = "dcc:registration-certificate:query-current";
        String export = "dcc:registration-certificate:export";
        when(menus.getMenuList()).thenReturn(List.of(menu(1, 0, "query", query, 2),
                menu(2, 0, "export", export, 3), menu(3, 0, "dashboard", PermissionService.REGISTRATION_DASHBOARD, 2)));
        when(menus.getMenuIdListByPermissionFromCache(query)).thenReturn(List.of(1L));
        when(menus.getMenuIdListByPermissionFromCache(export)).thenReturn(List.of(2L));
        var read = new RoleMenuDO().setRoleId(6L).setMenuId(1L);
        var stale = new RoleMenuDO().setRoleId(5L).setMenuId(2L);
        var unrelated = new RoleMenuDO().setRoleId(6L).setMenuId(3L);
        when(roleMenus.selectListByRoleId(ids)).thenReturn(List.of(read, stale, unrelated));
        when(roleMenus.selectListByMenuId(1L)).thenReturn(List.of(read));
        when(roleMenus.selectListByMenuId(2L)).thenReturn(List.of(stale));
        when(roleMenus.selectListByMenuId(3L)).thenReturn(List.of(unrelated));
        when(menus.getMenuListByTenant(any())).thenAnswer(invocation -> menus.getMenuList());
        TenantContextHolder.setTenantId(169L);
        try (var spring = mockStatic(SpringUtil.class)) {
            spring.when(() -> SpringUtil.getBean(PermissionServiceImpl.class)).thenReturn(service);
            assertTrue(service.hasAnyPermissionsInRoles(ids, query));
            assertFalse(service.hasAnyPermissionsInRoles(ids, export));
            assertFalse(service.hasAnyPermissionsInRoles(ids, PermissionService.REGISTRATION_DASHBOARD));
            assertFalse(service.getRoleMenuListByRoleId(ids).contains(2L));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private MenuDO menu(long id, long parentId, String path, String permission, int type) {
        return new MenuDO().setId(id).setParentId(parentId).setPath(path).setName(path)
                .setPermission(permission).setType(type).setStatus(0).setVisible(true).setSort(1);
    }
}
