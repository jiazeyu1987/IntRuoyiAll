package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.*;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.*;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import java.util.stream.LongStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PermissionCandidateBatchTest {
    private static final String QUERY = "mes:pro-edhr-work-task:query";
    private static final String VERIFY = "mes:pro-edhr-deviation:verify";
    private final PermissionServiceImpl service = spy(new PermissionServiceImpl());
    private final AdminUserMapper users = mock(AdminUserMapper.class);
    private final UserRoleMapper userRoles = mock(UserRoleMapper.class);
    private final SystemEntitlementGrantMapper grants = mock(SystemEntitlementGrantMapper.class);
    private final TemporaryRoleGrantMapper temporaryGrants = mock(TemporaryRoleGrantMapper.class);
    private final RoleService roles = mock(RoleService.class);
    private final MenuService menus = mock(MenuService.class);
    private final TenantCommonMenuService common = mock(TenantCommonMenuService.class);
    private final TemporaryRoleGrantService temporary = mock(TemporaryRoleGrantService.class);
    private MockedStatic<SpringUtil> spring;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(71L);
        ReflectionTestUtils.setField(service, "adminUserMapper", users);
        ReflectionTestUtils.setField(service, "userRoleMapper", userRoles);
        ReflectionTestUtils.setField(service, "entitlementGrantMapper", grants);
        ReflectionTestUtils.setField(service, "temporaryRoleGrantMapper", temporaryGrants);
        ReflectionTestUtils.setField(service, "roleService", roles);
        ReflectionTestUtils.setField(service, "menuService", menus);
        ReflectionTestUtils.setField(service, "commonMenuService", common);
        ReflectionTestUtils.setField(service, "temporaryRoleGrantService", temporary);
        spring = mockStatic(SpringUtil.class);
        spring.when(() -> SpringUtil.getBean(PermissionServiceImpl.class)).thenReturn(service);
        when(menus.getMenuIdListByPermissionFromCache(QUERY)).thenReturn(List.of(101L));
        when(menus.getMenuIdListByPermissionFromCache(VERIFY)).thenReturn(List.of(102L));
        doReturn(Set.of(10L)).when(service).getMenuRoleIdListByMenuIdFromCache(101L);
        doReturn(Set.of(10L)).when(service).getMenuRoleIdListByMenuIdFromCache(102L);
    }

    @AfterEach void cleanup() { spring.close(); TenantContextHolder.clear(); }

    @Test void combinesDynamicPermanentAndTemporaryPermissionsAndRequiresEveryPermission() {
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(1L, 2L, 3L, 4L, 5L));
        when(grants.selectList(any(Wrapper.class))).thenReturn(List.of(
                grant(1L, QUERY), grant(1L, VERIFY), grant(2L, QUERY), grant(5L, QUERY)));
        when(userRoles.selectList(any(Wrapper.class))).thenReturn(List.of(userRole(3L, 10L)));
        when(temporaryGrants.selectList(any(Wrapper.class))).thenReturn(List.of(temporaryRole(4L, 10L)));
        when(roles.getRoleListFromCache(Set.of(10L))).thenReturn(List.of(role(10L, 0)));
        assertEquals(Set.of(1L, 3L, 4L), service.getUserIdsWithAllPermissions(List.of(1L, 2L, 3L, 4L, 5L), QUERY, VERIFY));
        verify(temporary).recordPermissionUse(4L, QUERY);
        verify(temporary).recordPermissionUse(4L, VERIFY);
        verifyNoMoreInteractions(temporary);
        verify(common, times(1)).effective(anyLong());
    }

    @Test void commonMenuChecksAndDatabaseReadsStayConstantForFiveHundredCandidates() {
        List<Long> ids = LongStream.rangeClosed(1, 500).boxed().toList();
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(ids.toArray(Long[]::new)));
        when(common.effective(anyLong())).thenReturn(List.of(new MenuDO().setId(101L).setPermission(QUERY),
                new MenuDO().setId(102L).setPermission(VERIFY)));
        assertEquals(new HashSet<>(ids), service.getUserIdsWithAllPermissions(ids, QUERY, VERIFY));
        verify(users, times(1)).selectList(any(Wrapper.class));
        verify(grants, times(1)).selectList(any(Wrapper.class));
        verify(userRoles, times(1)).selectList(any(Wrapper.class));
        verify(temporaryGrants, times(1)).selectList(any(Wrapper.class));
        verify(common, times(1)).effective(anyLong());
        verifyNoInteractions(roles, temporary);
    }

    @Test void sharedRoleDecisionsAreReusedWithinOneRequest() {
        List<Long> ids = LongStream.rangeClosed(1, 500).boxed().toList();
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(ids.toArray(Long[]::new)));
        when(userRoles.selectList(any(Wrapper.class))).thenReturn(ids.stream().map(id -> userRole(id, 20L)).toList());
        when(roles.getRoleListFromCache(Set.of(20L))).thenReturn(List.of(role(20L, 0)));
        assertTrue(service.getUserIdsWithAllPermissions(ids, VERIFY).isEmpty());
        verify(roles, times(1)).getRoleListFromCache(Set.of(20L));
        verify(roles, times(1)).hasAnySuperAdmin(Set.of(20L));
        verify(menus, times(1)).getMenuIdListByPermissionFromCache(VERIFY);
        verify(common, times(1)).effective(anyLong());
    }

    @Test void disabledRolesCannotProvideCandidatePermissions() {
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(1L));
        when(userRoles.selectList(any(Wrapper.class))).thenReturn(List.of(userRole(1L, 10L)));
        when(roles.getRoleListFromCache(Set.of(10L))).thenReturn(List.of(role(10L, 1)));
        assertTrue(service.getUserIdsWithAllPermissions(List.of(1L), VERIFY).isEmpty());
    }

    @Test void permanentSuperAdminStillQualifiesWithoutTemporaryUse() {
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(1L));
        when(userRoles.selectList(any(Wrapper.class))).thenReturn(List.of(userRole(1L, 20L)));
        when(roles.getRoleListFromCache(Set.of(20L))).thenReturn(List.of(role(20L, 0)));
        when(roles.hasAnySuperAdmin(Set.of(20L))).thenReturn(true);
        assertEquals(Set.of(1L), service.getUserIdsWithAllPermissions(List.of(1L), VERIFY));
        verifyNoInteractions(common, temporary);
    }

    @Test void emptyInputDoesNotQueryAndMissingTenantFails() {
        assertTrue(service.getUserIdsWithAllPermissions(List.of(), VERIFY).isEmpty());
        verifyNoInteractions(users, grants, userRoles, temporaryGrants);
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class, () -> service.getUserIdsWithAllPermissions(List.of(1L), VERIFY));
    }

    @Test void permissionQueryFailureIsPropagated() {
        when(users.selectList(any(Wrapper.class))).thenReturn(userList(1L));
        when(grants.selectList(any(Wrapper.class))).thenThrow(new IllegalStateException("database unavailable"));
        assertThrows(IllegalStateException.class, () -> service.getUserIdsWithAllPermissions(List.of(1L), VERIFY));
    }

    private List<AdminUserDO> userList(Long... ids) {
        return Arrays.stream(ids).map(id -> { var user = new AdminUserDO().setId(id).setStatus(0);
            user.setTenantId(71L); return user; }).toList();
    }
    private SystemEntitlementGrantDO grant(Long id, String permission) {
        return new SystemEntitlementGrantDO().setResolvedUserId(id).setPermissionCode(permission).setStatus("ACTIVE");
    }
    private UserRoleDO userRole(Long user, Long role) { return new UserRoleDO().setUserId(user).setRoleId(role); }
    private TemporaryRoleGrantDO temporaryRole(Long user, Long role) {
        return new TemporaryRoleGrantDO().setUserId(user).setRoleId(role);
    }
    private RoleDO role(Long id, int status) { return new RoleDO().setId(id).setCode("reviewer").setStatus(status); }
}
