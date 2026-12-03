package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import cn.iocoder.yudao.module.system.controller.admin.auth.AuthController;
import cn.iocoder.yudao.module.system.controller.admin.permission.vo.menu.MenuListReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.*;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.*;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TenantCommonMenuServiceTest {
    final TenantCommonMenuService common = new TenantCommonMenuService();
    final TenantCommonMenuMapper mapper = mock(TenantCommonMenuMapper.class);
    final MenuService menus = mock(MenuService.class);
    final PermissionCommandProtocol protocol = mock(PermissionCommandProtocol.class);
    final ApprovalAuthorityApi authority = mock(ApprovalAuthorityApi.class);
    final PermissionServiceImpl permissions = new PermissionServiceImpl();
    final UserRoleMapper userRoles = mock(UserRoleMapper.class);
    final RoleService roles = mock(RoleService.class);
    final AuthController auth = new AuthController();
    MockedStatic<SpringUtil> spring;
    final MenuDO root = menu(1200L, 0L, "/approval-center", "", 1);
    final MenuDO todo = menu(1207L, 1200L, "todo", "", 2);
    final MenuDO query = menu(1221L, 1200L, "", "bpm:task:query", 3);

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(176L);
        var actor = new LoginUser(); actor.setId(10L); actor.setTenantId(176L); actor.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null));
        field(common, "mapper", mapper); field(common, "menuService", menus);
        field(common, "protocol", protocol); field(common, "authority", authority);
        field(permissions, "commonMenuService", common); field(permissions, "userRoleMapper", userRoles);
        field(permissions, "roleService", roles); field(permissions, "menuService", menus);
        field(permissions, "systemEntitlementService", mock(SystemEntitlementService.class));
        field(permissions, "temporaryRoleGrantService", mock(TemporaryRoleGrantService.class));
        field(auth, "permissionService", permissions); field(auth, "roleService", roles); field(auth, "menuService", menus);
        var users = mock(AdminUserService.class);
        field(auth, "userService", users);
        when(users.getUser(10L)).thenReturn(new AdminUserDO().setId(10L).setUsername("existing"));
        when(users.getUser(11L)).thenReturn(new AdminUserDO().setId(11L).setUsername("new"));
        when(menus.getMenuList(anyCollection())).thenAnswer(call -> {
            Collection<Long> ids = call.getArgument(0);
            return List.of(root, todo, query).stream().filter(m -> ids.contains(m.getId())).toList();
        });
        when(menus.getMenu(1200L)).thenReturn(root);
        when(menus.filterDisableMenus(anyList())).thenAnswer(call -> call.getArgument(0));
        when(mapper.effective(eq(176L), anyLong())).thenReturn(List.of(root,todo,query));
        spring = mockStatic(SpringUtil.class);
        spring.when(() -> SpringUtil.getBean(PermissionServiceImpl.class)).thenReturn(permissions);
    }
    @AfterEach void cleanup() { spring.close(); TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void existingAndNewUsersNeedNoRoleAssignmentForMenuAndBackendAccess() {
        for (long user : List.of(10L,11L)) {
            SecurityFrameworkUtils.getLoginUser().setId(user);
            assertTrue(permissions.hasAnyPermissions(user,"bpm:task:query"));
            var info = auth.getPermissionInfo().getData();
            assertTrue(info.getRoles().isEmpty());
            assertTrue(info.getPermissions().contains("bpm:task:query"));
            assertTrue(info.getMenus().stream().anyMatch(m -> "/approval-center".equals(m.getPath())));
        }
        verify(userRoles, never()).insert(any(UserRoleDO.class));
    }

    @Test void revocationIsImmediateAndKeepsExplicitJobPermission() {
        assertTrue(permissions.hasAnyPermissions(10L,"bpm:task:query"));
        when(mapper.effective(176L,10L)).thenReturn(List.of());
        assertFalse(permissions.hasAnyPermissions(10L,"bpm:task:query"));
        assertTrue(auth.getPermissionInfo().getData().getMenus().isEmpty());
        var job = new RoleDO().setId(55L).setCode("job").setStatus(0);
        when(userRoles.selectListByUserId(10L)).thenReturn(List.of(new UserRoleDO().setRoleId(55L)));
        when(roles.getRoleListFromCache(Set.of(55L))).thenReturn(List.of(job));
        when(menus.getMenuIdListByPermissionFromCache("bpm:task:query")).thenReturn(List.of(1221L));
        var roleMenus = mock(RoleMenuMapper.class);
        field(permissions,"roleMenuMapper",roleMenus);
        when(roleMenus.selectListByMenuId(1221L)).thenReturn(List.of(new RoleMenuDO().setRoleId(55L)));
        assertTrue(permissions.hasAnyPermissions(10L,"bpm:task:query"));
    }

    @Test void tenantAndPrincipalBoundariesDoNotInheritAnotherTenant() {
        TenantContextHolder.setTenantId(177L);
        assertTrue(common.effective(10L).isEmpty());
        verifyNoInteractions(mapper);
        TenantContextHolder.setTenantId(176L);
        SecurityFrameworkUtils.getLoginUser().setUserType(1);
        assertTrue(common.effective(10L).isEmpty());
        SecurityContextHolder.clearContext();
        assertTrue(common.effective(10L).isEmpty());
        verifyNoInteractions(mapper);
    }

    @Test void saveRejectsOutOfPackageMenuWithoutWritingOrFinishingReceipt() {
        var cmd = new PermissionCommandProtocol.Command(null, "key", "reason", false, 176L, false);
        when(protocol.begin(anyString(), eq(176L), anyString(), anyString(), anyMap())).thenReturn(cmd);
        when(authority.lockTenantApprovalAuthority(176L)).thenReturn(new ApprovalAuthorityRevisionDTO(176L,1L));
        when(menus.getMenuListByTenant(any(MenuListReqVO.class))).thenReturn(List.of(root,todo,query));
        assertThrows(IllegalArgumentException.class, () -> common.assign(Set.of(999L),"reason","key"));
        verify(mapper,never()).clear(anyLong());
        verify(protocol,never()).finish(any(),anyMap(),anyMap());
    }

    @Test void validSaveAndClearUseAuditAndRevisionWithoutChangingUserRoles() {
        var cmd = new PermissionCommandProtocol.Command(null, "key", "reason", false, 176L, false);
        when(protocol.begin(anyString(),eq(176L),anyString(),anyString(),anyMap())).thenReturn(cmd);
        when(authority.lockTenantApprovalAuthority(176L)).thenReturn(new ApprovalAuthorityRevisionDTO(176L,1L));
        when(menus.getMenuListByTenant(any(MenuListReqVO.class))).thenReturn(List.of(root,todo,query));
        when(mapper.insertMenus(176L,Set.of(1200L,1207L,1221L))).thenReturn(3);
        common.assign(Set.of(1200L,1207L,1221L),"reason","key");
        verify(protocol).finish(eq(cmd),eq(Map.of("tenantId","176","menuIds",List.of())),
                eq(Map.of("tenantId","176","menuIds",List.of("1200","1207","1221"))));
        when(mapper.configured(176L)).thenReturn(Set.of(1200L,1207L,1221L));
        when(mapper.clear(176L)).thenReturn(3);
        common.assign(Set.of(),"reason","clear-key");
        verify(authority,times(2)).incrementLockedAuthorityRevision(176L,1L);
        verifyNoInteractions(userRoles);
    }

    private static void field(Object o,String name,Object value) { ReflectionTestUtils.setField(o,name,value); }
    private static MenuDO menu(long id,long parent,String path,String permission,int type) {
        return new MenuDO().setId(id).setParentId(parent).setPath(path).setName("menu")
                .setPermission(permission).setType(type).setStatus(0).setVisible(true).setSort(1);
    }
}
