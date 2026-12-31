package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleMenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.UserRoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMenuMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.UserRoleMapper;
import cn.iocoder.yudao.module.system.enums.permission.DataScopeEnum;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.dal.dataobject.logger.OperateLogDO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.hutool.core.collection.ListUtil.toList;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@Import({PermissionServiceImpl.class, PermissionCommandProtocol.class})
public class PermissionServiceTest extends BaseDbUnitTest {

    @Resource
    private PermissionServiceImpl permissionService;

    @Resource
    private RoleMenuMapper roleMenuMapper;
    @Resource
    private UserRoleMapper userRoleMapper;

    @MockitoBean
    private RoleService roleService;
    @MockitoBean
    private MenuService menuService;
    @MockitoBean
    private DeptService deptService;
    @MockitoBean
    private AdminUserService userService;
    @MockitoBean
    private SystemEntitlementService systemEntitlementService;
    @MockitoBean
    private TenantCommonMenuService commonMenuService;
    @MockitoBean
    private TemporaryRoleGrantService temporaryRoleGrantService;
    @MockitoBean
    private GxpAuditService gxpAuditService;
    @MockitoBean
    private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;
    @MockitoBean private cn.iocoder.yudao.module.system.dal.mysql.permission.PermissionCommandReceiptMapper commandReceipts;
    @MockitoBean private cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper auditEvents;
    @MockitoBean private cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyActivationMapper auditActivations;
    @MockitoBean private cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditPolicyOperationMapper auditOperations;
    @MockitoBean private cn.iocoder.yudao.module.system.dal.mysql.logger.OperateLogMapper operateLogs;
    @Resource private javax.sql.DataSource commandDataSource;

    @BeforeEach
    public void setUpTemporaryRoleGrantMock() {
        when(temporaryRoleGrantService.getActiveRoleIdsByUserId(any(), any())).thenReturn(Set.of());
        when(approvalAuthority.lockTenantApprovalAuthority(1L)).thenReturn(
                new cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO(1L, 1L));
        // Real command protocol; SQL/audit ports are explicit boundaries in this existing service test.
        // PermissionReceiptPersistenceTest separately exercises actual receipt SQL and audit transactions.
        var actor = new cn.iocoder.yudao.framework.security.core.LoginUser();
        actor.setId(1001L); actor.setTenantId(1L);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(actor,null));
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(commandDataSource);
        jdbc.update("INSERT INTO system_role(id,name,code,sort,status,type,tenant_id) VALUES(1,'fixture','fixture',1,0,2,1)");
        jdbc.update("INSERT INTO system_users(id,username,canonical_username,nickname,tenant_id) VALUES(1,'fixture','fixture','fixture',1)");
        var activation = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyActivationDO();
        activation.setPolicyVersion("permission-service-test-only");
        when(auditActivations.selectLatestForUpdate(1L)).thenReturn(activation);
        var policy = new cn.iocoder.yudao.module.system.dal.dataobject.gxpaudit.GxpAuditPolicyOperationDO();
        policy.setActive(true); policy.setApplicability("GXP");
        when(auditOperations.selectByPolicyVersionForUpdate(eq(1L),eq("permission-service-test-only"),anyString())).thenReturn(policy);
        when(commandReceipts.lockTenant(1L)).thenReturn(1L);
        when(commandReceipts.insert(any())).thenReturn(1);
        when(operateLogs.insert(any(OperateLogDO.class))).thenAnswer(call -> {
            ((OperateLogDO) call.getArgument(0)).setId(301L);
            return 1;
        });
        when(gxpAuditService.append(any())).thenReturn(
                new cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult(301L,1L,"ab".repeat(32),false));
    }

    @org.junit.jupiter.api.AfterEach
    void clearCommandActor() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    public void departmentGrantFollowsMovesAndKeepsDirectAssignments() {
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(commandDataSource);
        jdbc.update("INSERT INTO system_dept(id,parent_id,status,tenant_id) VALUES (10,0,0,1),(11,10,0,1),(12,11,0,1),(13,10,0,2)");
        jdbc.update("UPDATE system_users SET dept_id=12 WHERE id=1");
        jdbc.update("INSERT INTO system_users(id,username,canonical_username,nickname,dept_id,status,tenant_id) VALUES "
                + "(2,'second','second','second',10,0,1),(3,'third','third','third',13,0,2),(4,'inactive','inactive','inactive',11,1,1)");
        permissionService.assignRoleDepartments(1L, Set.of(), Set.of(10L, 11L), Set.of(), Set.of(), "部门测试", "grant-departments");
        assertEquals(Set.of(10L, 11L), permissionService.getRoleTargets(1L).deptIds());
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByUserIdFromCache(1L));
        assertEquals(Set.of(1L, 2L), permissionService.getUserRoleIdListByRoleId(Set.of(1L)));
        assertTrue(permissionService.getDirectRoleIds(1L).isEmpty());
        assertThrows(ServiceException.class, () -> permissionService.assignRoleDepartments(
                1L, Set.of(), Set.of(10L), Set.of(), Set.of(), "冲突", "conflicting-grant"));
        permissionService.assignRoleDepartments(1L, Set.of(10L, 11L), Set.of(11L), Set.of(), Set.of(), "取消父级", "remove-parent");
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByRoleId(Set.of(1L)));
        jdbc.update("UPDATE system_users SET dept_id=10 WHERE id=1");
        assertTrue(permissionService.getUserRoleIdListByUserIdFromCache(1L).isEmpty());
        jdbc.update("UPDATE system_users SET dept_id=12 WHERE id=1");
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByUserIdFromCache(1L));
        userRoleMapper.insert(new UserRoleDO().setTenantId(1L).setRoleId(1L).setUserId(1L));
        assertEquals(Set.of(1L), permissionService.getRoleTargets(1L).userIds());
        permissionService.assignRoleDepartments(1L, Set.of(11L), Set.of(), Set.of(), Set.of(), "取消部门", "remove-department");
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByUserId(1L));
        var logs = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(operateLogs, times(3)).insert(logs.capture());
        assertTrue(logs.getValue().getExtra().contains("system.permission.role-department.assign"));
    }

    @Test
    public void redCheckExcludesAllDepartmentSourcesButNotDirectRoles() {
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(commandDataSource);
        jdbc.update("INSERT INTO system_dept(id,parent_id,status,tenant_id) VALUES (10,0,0,1),(11,10,0,1)");
        jdbc.update("UPDATE system_users SET dept_id=11 WHERE id=1");
        Set<Long> roots = Set.of(10L, 11L);
        permissionService.assignRoleDepartments(1L, Set.of(), roots, Set.of(), Set.of(1L), "排除", "exclude");
        assertEquals(Set.of(1L), permissionService.getRoleTargets(1L).excludedUserIds());
        assertTrue(permissionService.getUserRoleIdListByUserId(1L).isEmpty());
        assertTrue(permissionService.getUserRoleIdListByRoleId(Set.of(1L)).isEmpty());
        jdbc.update("UPDATE system_users SET dept_id=10 WHERE id=1");
        assertTrue(permissionService.getUserRoleIdListByUserIdFromCache(1L).isEmpty());
        assertThrows(ServiceException.class, () -> permissionService.assignRoleDepartments(
                1L, roots, roots, Set.of(), Set.of(), "过期名单", "stale"));
        assertThrows(ServiceException.class, () -> permissionService.assignRoleDepartments(
                1L, roots, roots, Set.of(1L), Set.of(999L), "无效人员", "invalid"));
        userRoleMapper.insert(new UserRoleDO().setTenantId(1L).setRoleId(1L).setUserId(1L));
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByUserId(1L));
        userRoleMapper.deleteListByUserId(1L);
        permissionService.assignRoleDepartments(1L, roots, roots, Set.of(1L), Set.of(), "恢复", "restore");
        assertEquals(Set.of(1L), permissionService.getUserRoleIdListByUserId(1L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"tenant_admin", "super_admin", "dcc_registration_certificate_approver", "dcc_executive_viewer"})
    public void restrictedRolesCannotBeGrantedByDepartment(String code) {
        new org.springframework.jdbc.core.JdbcTemplate(commandDataSource)
                .update("UPDATE system_role SET code=? WHERE id=1", code);
        assertFalse(permissionService.getRoleTargets(1L).allowDepartments());
        assertThrows(ServiceException.class, () -> permissionService.assignRoleDepartments(
                1L, Set.of(), Set.of(10L), Set.of(), Set.of(), "禁止批量授权", "restricted-grant"));
        assertTrue(userRoleMapper.departmentIds(1L, 1L).isEmpty());
    }

    @Test
    public void testHasAnyPermissions_superAdmin() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            String[] roles = new String[]{"system:user:query", "system:user:create"};
            // mock 用户登录的角色
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L));
            RoleDO role = randomPojo(RoleDO.class, o -> o.setId(100L)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(100L)))).thenReturn(toList(role));
            // mock 其它方法
            when(roleService.hasAnySuperAdmin(eq(asSet(100L)))).thenReturn(true);

            // 调用，并断言
            assertTrue(permissionService.hasAnyPermissions(userId, roles));
        }
    }

    @Test
    public void testHasAnyPermissions_normal() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            String[] roles = new String[]{"system:user:query", "system:user:create"};
            // mock 用户登录的角色
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L));
            RoleDO role = randomPojo(RoleDO.class, o -> o.setId(100L)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(100L)))).thenReturn(toList(role));
            // mock 菜单
            Long menuId = 1000L;
            when(menuService.getMenuIdListByPermissionFromCache(
                    eq("system:user:create"))).thenReturn(singletonList(menuId));
            roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(1000L));

            // 调用，并断言
            assertTrue(permissionService.hasAnyPermissions(userId, roles));
            verify(temporaryRoleGrantService, never()).recordPermissionUse(any(), any());
        }
    }

    @Test
    public void testHasAnyPermissions_temporaryRoleRecordsUse() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            Long userId = 1L;
            Long temporaryRoleId = 300L;
            String permission = "system:user:create";
            RoleDO temporaryRole = randomPojo(RoleDO.class, o -> o.setId(temporaryRoleId)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(Set.of()))).thenReturn(new java.util.ArrayList<>());
            when(roleService.getRoleListFromCache(eq(Set.of(temporaryRoleId)))).thenReturn(toList(temporaryRole));
            when(temporaryRoleGrantService.getActiveRoleIdsByUserId(eq(userId), any())).thenReturn(Set.of(temporaryRoleId));
            Long menuId = 1000L;
            when(menuService.getMenuIdListByPermissionFromCache(eq(permission))).thenReturn(singletonList(menuId));
            roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(temporaryRoleId).setMenuId(menuId));

            assertTrue(permissionService.hasAnyPermissions(userId, permission));
            verify(temporaryRoleGrantService).recordPermissionUse(eq(userId), eq(permission));
        }
    }

    @Test
    public void testHasAnyPermissions_permanentRoleDoesNotRecordTemporaryUse() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            Long userId = 1L;
            Long permanentRoleId = 100L;
            Long temporaryRoleId = 300L;
            String permission = "system:user:create";
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(permanentRoleId));
            RoleDO permanentRole = randomPojo(RoleDO.class, o -> o.setId(permanentRoleId)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(Set.of(permanentRoleId)))).thenReturn(toList(permanentRole));
            when(temporaryRoleGrantService.getActiveRoleIdsByUserId(eq(userId), any())).thenReturn(Set.of(temporaryRoleId));
            Long menuId = 1000L;
            when(menuService.getMenuIdListByPermissionFromCache(eq(permission))).thenReturn(singletonList(menuId));
            roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(permanentRoleId).setMenuId(menuId));
            roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(temporaryRoleId).setMenuId(menuId));

            assertTrue(permissionService.hasAnyPermissions(userId, permission));
            verify(temporaryRoleGrantService, never()).recordPermissionUse(any(), any());
        }
    }

    @Test
    public void testHasAnyPermissions_dynamicEntitlementWithoutStaticRole() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            Long userId = 200L;
            String allowedPermission = "mes:pro-edhr-batch-execution:update";
            String forbiddenPermission = "mes:pro-edhr-batch-execution:create";
            when(roleService.getRoleListFromCache(eq(Set.of()))).thenReturn(new java.util.ArrayList<>());
            when(systemEntitlementService.hasAnyPermission(eq(userId), eq(allowedPermission))).thenReturn(true);
            when(systemEntitlementService.hasAnyPermission(eq(userId), eq(forbiddenPermission))).thenReturn(false);

            assertTrue(permissionService.hasAnyPermissions(userId, allowedPermission));
            assertFalse(permissionService.hasAnyPermissions(userId, forbiddenPermission));
        }
    }

    @Test
    public void testHasAnyPermissionsInRoles_requiresExplicitRoleMenuOnly() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            Long roleId = 100L;
            String permission = "mes:pro-batch-record-execution:golden-finger";
            RoleDO role = randomPojo(RoleDO.class, o -> o.setId(roleId)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(Set.of(roleId)))).thenReturn(toList(role));
            Long menuId = 3000L;
            when(menuService.getMenuIdListByPermissionFromCache(eq(permission))).thenReturn(singletonList(menuId));
            roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(roleId).setMenuId(menuId));

            assertTrue(permissionService.hasAnyPermissionsInRoles(Set.of(roleId), permission));
            verifyNoInteractions(systemEntitlementService);
            verify(roleService, never()).hasAnySuperAdmin(any());
        }
    }

    @Test
    public void testHasAnyRoles() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            String[] roles = new String[]{"yunai", "tudou"};
            // mock 用户与角色的缓存
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L));
            RoleDO role = randomPojo(RoleDO.class, o -> o.setId(100L).setCode("tudou")
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(100L)))).thenReturn(toList(role));

            // 调用，并断言
            assertTrue(permissionService.hasAnyRoles(userId, roles));
        }
    }

    @Test
    public void testHasAnyRolesOrSuperAdmin() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            Long userId = 1L;
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L));
            RoleDO role = randomPojo(RoleDO.class, o -> o.setId(100L).setCode("super_admin")
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(100L)))).thenReturn(toList(role));
            when(roleService.hasAnySuperAdmin(eq(asSet(100L)))).thenReturn(true);

            assertTrue(permissionService.hasAnyRolesOrSuperAdmin(userId, "approval_admin"));
        }
    }

    // ========== 角色-菜单的相关方法  ==========

    @Test
    public void testAssignRoleMenu() {
        // 准备参数
        Long roleId = 1L;
        Set<Long> menuIds = asSet(200L, 300L);
        // mock 数据
        RoleMenuDO roleMenu01 = randomPojo(RoleMenuDO.class).setRoleId(1L).setMenuId(100L);
        roleMenu01.setTenantId(1L);
        roleMenuMapper.insert(roleMenu01);
        RoleMenuDO roleMenu02 = randomPojo(RoleMenuDO.class).setRoleId(1L).setMenuId(200L);
        roleMenu02.setTenantId(1L);
        roleMenuMapper.insert(roleMenu02);

        // 调用
        permissionService.assignRoleMenu(roleId, menuIds, "测试分配角色菜单权限", "TEST-ROLE-MENU-SUCCESS");
        // 断言
        List<RoleMenuDO> roleMenuList = roleMenuMapper.selectList();
        assertEquals(2, roleMenuList.size());
        assertEquals(1L, roleMenuList.get(0).getRoleId());
        assertEquals(200L, roleMenuList.get(0).getMenuId());
        assertEquals(1L, roleMenuList.get(1).getRoleId());
        assertEquals(300L, roleMenuList.get(1).getMenuId());
    }

    @Test
    public void assignRoleMenuShouldWriteOperateLogAndRollbackOnLogFailure() {
        Long roleId = 1L;
        RoleMenuDO existing = randomPojo(RoleMenuDO.class).setRoleId(roleId).setMenuId(100L);
        existing.setTenantId(1L);
        roleMenuMapper.insert(existing);
        when(operateLogs.insert(any(OperateLogDO.class))).thenThrow(new IllegalStateException("log insert failed"));

        assertThrows(IllegalStateException.class, () -> permissionService.assignRoleMenu(roleId, asSet(200L),
                "测试分配角色菜单权限失败回滚", "TEST-ROLE-MENU-ROLLBACK"));

        assertEquals(asSet(100L), roleMenuMapper.selectListByRoleId(roleId).stream()
                .map(RoleMenuDO::getMenuId).collect(Collectors.toSet()));
        ArgumentCaptor<OperateLogDO> auditCaptor = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(operateLogs).insert(auditCaptor.capture());
        verifyNoInteractions(gxpAuditService);
        assertTrue(auditCaptor.getValue().getExtra().contains("system.permission.role-menu.assign"));
        assertEquals(roleId, auditCaptor.getValue().getBizId());
        assertTrue(auditCaptor.getValue().getExtra().contains("before"));
        assertTrue(auditCaptor.getValue().getExtra().contains("after"));
    }

    @Test
    public void testProcessRoleDeleted() {
        // 准备参数
        Long roleId = randomLongId();
        // mock 数据 UserRole
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setRoleId(roleId)); // 被删除
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO userRoleDO02 = randomPojo(UserRoleDO.class); // 不被删除
        userRoleMapper.insert(userRoleDO02);
        // mock 数据 RoleMenu
        RoleMenuDO roleMenuDO01 = randomPojo(RoleMenuDO.class, o -> o.setRoleId(roleId)); // 被删除
        roleMenuMapper.insert(roleMenuDO01);
        RoleMenuDO roleMenuDO02 = randomPojo(RoleMenuDO.class); // 不被删除
        roleMenuMapper.insert(roleMenuDO02);

        // 调用
        permissionService.processRoleDeleted(roleId);
        // 断言数据 RoleMenuDO
        List<RoleMenuDO> dbRoleMenus = roleMenuMapper.selectList();
        assertEquals(1, dbRoleMenus.size());
        assertPojoEquals(dbRoleMenus.get(0), roleMenuDO02);
        // 断言数据 UserRoleDO
        List<UserRoleDO> dbUserRoles = userRoleMapper.selectList();
        assertEquals(1, dbUserRoles.size());
        assertPojoEquals(dbUserRoles.get(0), userRoleDO02);
    }

    @Test
    public void testProcessMenuDeleted() {
        // 准备参数
        Long menuId = randomLongId();
        // mock 数据
        RoleMenuDO roleMenuDO01 = randomPojo(RoleMenuDO.class, o -> o.setMenuId(menuId)); // 被删除
        roleMenuMapper.insert(roleMenuDO01);
        RoleMenuDO roleMenuDO02 = randomPojo(RoleMenuDO.class); // 不被删除
        roleMenuMapper.insert(roleMenuDO02);

        // 调用
        permissionService.processMenuDeleted(menuId);
        // 断言数据
        List<RoleMenuDO> dbRoleMenus = roleMenuMapper.selectList();
        assertEquals(1, dbRoleMenus.size());
        assertPojoEquals(dbRoleMenus.get(0), roleMenuDO02);
    }

    @Test
    public void testGetRoleMenuIds_superAdmin() {
        // 准备参数
        Long roleId = 100L;
        // mock 方法
        when(roleService.hasAnySuperAdmin(eq(singleton(100L)))).thenReturn(true);
        when(roleService.getRoleListFromCache(singleton(roleId))).thenReturn(
                List.of(new RoleDO().setId(roleId).setCode(RoleCodeEnum.SUPER_ADMIN.getCode()).setStatus(0)));
        List<MenuDO> menuList = singletonList(randomPojo(MenuDO.class).setId(1L));
        when(menuService.getMenuList()).thenReturn(menuList);

        // 调用
        Set<Long> menuIds = permissionService.getRoleMenuListByRoleId(roleId);
        // 断言
        assertEquals(singleton(1L), menuIds);
    }

    @Test
    public void testGetRoleMenuIds_normal() {
        // 准备参数
        Long roleId = 100L;
        when(roleService.getRoleListFromCache(eq(singleton(roleId))))
                .thenReturn(singletonList(randomPojo(RoleDO.class).setId(roleId).setCode("test_role").setStatus(0)));
        // mock 数据
        RoleMenuDO roleMenu01 = randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(1L);
        roleMenuMapper.insert(roleMenu01);
        RoleMenuDO roleMenu02 = randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(2L);
        roleMenuMapper.insert(roleMenu02);

        // 调用
        Set<Long> menuIds = permissionService.getRoleMenuListByRoleId(roleId);
        // 断言
        assertEquals(asSet(1L, 2L), menuIds);
    }

    @Test
    public void testGetMenuRoleIdListByMenuIdFromCache() {
        // 准备参数
        Long menuId = 1L;
        // mock 数据
        RoleMenuDO roleMenu01 = randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(1L);
        roleMenuMapper.insert(roleMenu01);
        RoleMenuDO roleMenu02 = randomPojo(RoleMenuDO.class).setRoleId(200L).setMenuId(1L);
        roleMenuMapper.insert(roleMenu02);

        // 调用
        Set<Long> roleIds = permissionService.getMenuRoleIdListByMenuIdFromCache(menuId);
        // 断言
        assertEquals(asSet(100L, 200L), roleIds);
    }

    // ========== 用户-角色的相关方法  ==========

    @Test
    public void registrationManagerRequiresValidTypesAndSupportsScopeOnlyChanges() {
        when(roleService.getRoleByCode("dcc_registration_certificate_approver")).thenReturn(new RoleDO().setId(300L));
        var roles = Set.of(300L);
        org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> permissionService.assignUserRole(1L, roles, "未指定", "scope-missing"));
        org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> permissionService.assignUserRole(1L, roles, Set.of("OTHER"), "错误类型", "scope-invalid"));
        permissionService.assignUserRole(1L, roles, Set.of("CE", "FDA"), "新增", "scope-add");
        assertEquals(Set.of("CE", "FDA"), permissionService.getRegistrationScopes().get(1L));
        permissionService.assignUserRole(1L, roles, Set.of("DOMESTIC"), "修改", "scope-edit");
        assertEquals(Set.of("DOMESTIC"), permissionService.getRegistrationScopes().get(1L));
        permissionService.assignUserRole(1L, Set.of(300L, 301L), "添加普通角色", "scope-preserve");
        assertEquals(Set.of("DOMESTIC"), permissionService.getRegistrationScopes().get(1L));
        permissionService.assignUserRole(1L, Set.of(), "移除", "scope-remove");
        assertTrue(permissionService.getRegistrationScopes().isEmpty());
    }

    @Test
    public void testAssignUserRole() {
        // 准备参数
        Long userId = 1L;
        Set<Long> roleIds = asSet(200L, 300L);
        // mock 数据
        UserRoleDO userRole01 = randomPojo(UserRoleDO.class).setUserId(1L).setRoleId(100L).setTenantId(1L);
        userRoleMapper.insert(userRole01);
        UserRoleDO userRole02 = randomPojo(UserRoleDO.class).setUserId(1L).setRoleId(200L).setTenantId(1L);
        userRoleMapper.insert(userRole02);

        // 调用
        permissionService.assignUserRole(userId, roleIds, "测试分配用户角色", "TEST-USER-ROLE-SUCCESS");
        // 断言
        List<UserRoleDO> userRoleDOList = userRoleMapper.selectList();
        assertEquals(2, userRoleDOList.size());
        assertEquals(1L, userRoleDOList.get(0).getUserId());
        assertEquals(200L, userRoleDOList.get(0).getRoleId());
        assertEquals(1L, userRoleDOList.get(1).getUserId());
        assertEquals(300L, userRoleDOList.get(1).getRoleId());
    }

    @Test
    public void assignUserRoleShouldWriteOperateLogAndRollbackOnLogFailure() {
        Long userId = 1L;
        UserRoleDO existing = randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L).setTenantId(1L);
        userRoleMapper.insert(existing);
        when(operateLogs.insert(any(OperateLogDO.class))).thenThrow(new IllegalStateException("log insert failed"));

        assertThrows(IllegalStateException.class, () -> permissionService.assignUserRole(userId, asSet(200L),
                "测试分配用户角色失败回滚", "TEST-USER-ROLE-ROLLBACK"));

        assertEquals(asSet(100L), userRoleMapper.selectListByUserId(userId).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
        ArgumentCaptor<OperateLogDO> auditCaptor = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(operateLogs).insert(auditCaptor.capture());
        verifyNoInteractions(gxpAuditService);
        assertTrue(auditCaptor.getValue().getExtra().contains("system.permission.user-role.assign"));
        assertEquals(userId, auditCaptor.getValue().getBizId());
        assertTrue(auditCaptor.getValue().getExtra().contains("before"));
        assertTrue(auditCaptor.getValue().getExtra().contains("after"));
    }

    @Test
    public void testAssignUserRole_adminRoleForbiddenForNormalUser() {
        Long userId = 1L;
        Long currentRoleId = 100L;
        Long targetRoleId = 200L;
        userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(currentRoleId));

        RoleDO currentRole = randomPojo(RoleDO.class, o -> o.setId(currentRoleId)
                .setCode("normal_role").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        RoleDO targetRole = randomPojo(RoleDO.class, o -> o.setId(targetRoleId)
                .setCode(RoleCodeEnum.BPM_ADMIN.getCode()).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(roleService.getRoleListFromCache(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            List<RoleDO> roles = new java.util.ArrayList<>();
            if (ids != null && ids.contains(currentRoleId)) {
                roles.add(currentRole);
            }
            if (ids != null && ids.contains(targetRoleId)) {
                roles.add(targetRole);
            }
            return roles;
        });

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(userId, Set.of(targetRoleId),
                "测试普通用户禁止分配管理员角色", "TEST-USER-ROLE-ADMIN-FORBIDDEN"));
    }

    @Test
    public void testAssignUserRole_logPermissionForbiddenForNormalUser() {
        Long userId = 1L;
        Long currentRoleId = 100L;
        Long targetRoleId = 200L;
        Long logMenuId = 3000L;
        userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(currentRoleId));
        roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(targetRoleId).setMenuId(logMenuId));

        RoleDO currentRole = randomPojo(RoleDO.class, o -> o.setId(currentRoleId)
                .setCode("normal_role").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        RoleDO targetRole = randomPojo(RoleDO.class, o -> o.setId(targetRoleId)
                .setCode("report_role").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        when(roleService.getRoleListFromCache(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            List<RoleDO> roles = new java.util.ArrayList<>();
            if (ids != null && ids.contains(currentRoleId)) {
                roles.add(currentRole);
            }
            if (ids != null && ids.contains(targetRoleId)) {
                roles.add(targetRole);
            }
            return roles;
        });
        when(menuService.getMenuList(eq(Set.of(logMenuId)))).thenReturn(List.of(
                randomPojo(MenuDO.class, o -> o.setId(logMenuId).setPermission("system:login-log:query"))
        ));

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(userId, Set.of(targetRoleId),
                "测试普通用户禁止分配日志权限", "TEST-USER-ROLE-LOG-FORBIDDEN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"system:login-log:query", "system:operate-log:query", "mes:pro-edhr-form-fill-log:query"})
    public void testAssignUserRole_edhrAuditorLogQueryAllowed(String permission) {
        prepareAuditorAssignment(permission);

        permissionService.assignUserRole(1L, Set.of(200L), "分配审核员日志查询权限", "TEST-AUDITOR-QUERY");

        assertEquals(Set.of(200L), userRoleMapper.selectListByUserId(1L).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
        verify(operateLogs).insert(any(OperateLogDO.class));
        verifyNoInteractions(gxpAuditService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"system:login-log:export", "system:operate-log:delete", "mes:pro-edhr-form-fill-log:create"})
    public void testAssignUserRole_edhrAuditorRestrictedLogActionForbidden(String permission) {
        prepareAuditorAssignment(permission);

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(200L),
                "禁止审核员日志非查询权限", "TEST-AUDITOR-WRITE-FORBIDDEN"));
        assertEquals(Set.of(100L), userRoleMapper.selectListByUserId(1L).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    public void testAssignUserRole_auditorCannotMaskAnotherLogRole() {
        prepareAuditorAssignment("system:login-log:query");
        roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(3000L));

        // Start with no restricted role; both target roles grant the same log menu.
        userRoleMapper.deleteListByUserId(1L);
        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(100L, 200L),
                "禁止混合角色绕过日志限制", "TEST-AUDITOR-MIXED-FORBIDDEN"));
    }

    @Test
    public void testAssignUserRole_existingAuditorCannotEscalateToAdmin() {
        prepareAuditorAssignment("system:login-log:query");
        userRoleMapper.deleteListByUserId(1L);
        userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(1L).setRoleId(200L).setTenantId(1L));
        doReturn(List.of(new RoleDO().setId(300L).setCode(RoleCodeEnum.BPM_ADMIN.getCode()).setStatus(0)))
                .when(roleService).getRoleListFromCache(eq(Set.of(300L)));

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(300L),
                "禁止审核员升级管理员", "TEST-AUDITOR-ADMIN-FORBIDDEN"));
    }

    private void prepareAuditorAssignment(String permission) {
        prepareLogRoleAssignment("edhr_auditor", permission);
    }

    @Test
    public void testAssignUserRole_projectCodeAdminBusinessLogQueryAllowed() {
        prepareLogRoleAssignment("dcc_project_code_admin", "dcc:controlled-file:log:query");

        permissionService.assignUserRole(1L, Set.of(100L, 200L), "授予项目代码管理员", "TEST-PROJECT-ADMIN-QUERY");

        assertEquals(Set.of(100L, 200L), userRoleMapper.selectListByUserId(1L).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
        verify(operateLogs).insert(any(OperateLogDO.class));
        verifyNoInteractions(gxpAuditService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"dcc:controlled-file:log:export", "dcc:controlled-file:log:delete",
            "system:login-log:query", "system:operate-log:query"})
    public void testAssignUserRole_projectCodeAdminOtherLogPermissionsForbidden(String permission) {
        prepareLogRoleAssignment("dcc_project_code_admin", permission);

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(100L, 200L),
                "不得扩展其他日志权限", "TEST-PROJECT-ADMIN-LOG-FORBIDDEN"));
        assertEquals(Set.of(100L), userRoleMapper.selectListByUserId(1L).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    public void testAssignUserRole_projectCodeAdminCannotMaskAnotherLogRole() {
        prepareLogRoleAssignment("dcc_project_code_admin", "dcc:controlled-file:log:query");
        roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(100L).setMenuId(3000L));
        userRoleMapper.deleteListByUserId(1L);

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(100L, 200L),
                "不得借混合角色扩展授权", "TEST-PROJECT-ADMIN-MIXED-FORBIDDEN"));
        assertTrue(userRoleMapper.selectListByUserId(1L).isEmpty());
        verify(gxpAuditService, never()).append(any());
    }

    @Test
    public void testAssignUserRole_existingProjectCodeAdminCannotEscalateToAdmin() {
        prepareLogRoleAssignment("dcc_project_code_admin", "dcc:controlled-file:log:query");
        userRoleMapper.deleteListByUserId(1L);
        userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(1L).setRoleId(200L).setTenantId(1L));
        doReturn(List.of(new RoleDO().setId(300L).setCode(RoleCodeEnum.BPM_ADMIN.getCode()).setStatus(0)))
                .when(roleService).getRoleListFromCache(eq(Set.of(300L)));

        assertThrows(ServiceException.class, () -> permissionService.assignUserRole(1L, Set.of(300L),
                "项目代码管理员不得升级系统管理员", "TEST-PROJECT-ADMIN-ESCALATION-FORBIDDEN"));
        assertEquals(Set.of(200L), userRoleMapper.selectListByUserId(1L).stream()
                .map(UserRoleDO::getRoleId).collect(Collectors.toSet()));
    }

    private void prepareLogRoleAssignment(String roleCode, String permission) {
        userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(1L).setRoleId(100L).setTenantId(1L));
        roleMenuMapper.insert(randomPojo(RoleMenuDO.class).setRoleId(200L).setMenuId(3000L));
        List<RoleDO> roles = List.of(new RoleDO().setId(100L).setCode("normal_role").setStatus(0),
                new RoleDO().setId(200L).setCode(roleCode).setStatus(0));
        when(roleService.getRoleListFromCache(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return roles.stream().filter(role -> ids.contains(role.getId())).collect(Collectors.toList());
        });
        when(menuService.getMenuList(eq(Set.of(3000L)))).thenReturn(List.of(
                new MenuDO().setId(3000L).setPermission(permission)));
    }

    @Test
    public void testProcessUserDeleted() {
        // 准备参数
        Long userId = randomLongId();
        // mock 数据
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setUserId(userId)); // 被删除
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO userRoleDO02 = randomPojo(UserRoleDO.class); // 不被删除
        userRoleMapper.insert(userRoleDO02);

        // 调用
        permissionService.processUserDeleted(userId);
        // 断言数据
        List<UserRoleDO> dbUserRoles = userRoleMapper.selectList();
        assertEquals(1, dbUserRoles.size());
        assertPojoEquals(dbUserRoles.get(0), userRoleDO02);
    }

    @Test
    public void testGetUserRoleIdListByUserId() {
        // 准备参数
        Long userId = 1L;
        // mock 数据
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(10L));
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO roleMenuDO02 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(20L));
        userRoleMapper.insert(roleMenuDO02);

        // 调用
        Set<Long> result = permissionService.getUserRoleIdListByUserId(userId);
        // 断言
        assertEquals(asSet(10L, 20L), result);
    }

    @Test
    public void testGetUserRoleIdListByUserIdFromCache() {
        // 准备参数
        Long userId = 1L;
        // mock 数据
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(10L));
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO roleMenuDO02 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(20L));
        userRoleMapper.insert(roleMenuDO02);

        // 调用
        Set<Long> result = permissionService.getUserRoleIdListByUserIdFromCache(userId);
        // 断言
        assertEquals(asSet(10L, 20L), result);
    }

    @Test
    public void testGetUserRoleIdsFromCache() {
        // 准备参数
        Long userId = 1L;
        // mock 数据
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(10L));
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO roleMenuDO02 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(20L));
        userRoleMapper.insert(roleMenuDO02);

        // 调用
        Set<Long> result = permissionService.getUserRoleIdListByUserIdFromCache(userId);
        // 断言
        assertEquals(asSet(10L, 20L), result);
    }

    @Test
    public void testGetUserRoleIdListByRoleId() {
        // 准备参数
        Collection<Long> roleIds = asSet(10L, 20L);
        // mock 数据
        UserRoleDO userRoleDO01 = randomPojo(UserRoleDO.class, o -> o.setUserId(1L).setRoleId(10L));
        userRoleMapper.insert(userRoleDO01);
        UserRoleDO roleMenuDO02 = randomPojo(UserRoleDO.class, o -> o.setUserId(2L).setRoleId(20L));
        userRoleMapper.insert(roleMenuDO02);

        // 调用
        Set<Long> result = permissionService.getUserRoleIdListByRoleId(roleIds);
        // 断言
        assertEquals(asSet(1L, 2L), result);
    }

    @Test
    public void testGetEnableUserRoleListByUserIdFromCache() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户登录的角色
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(100L));
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(200L));
            RoleDO role01 = randomPojo(RoleDO.class, o -> o.setId(100L)
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            RoleDO role02 = randomPojo(RoleDO.class, o -> o.setId(200L)
                    .setStatus(CommonStatusEnum.DISABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(asSet(100L, 200L))))
                    .thenReturn(toList(role01, role02));

            // 调用
            List<RoleDO> result = permissionService.getEnableUserRoleListByUserIdFromCache(userId);
            // 断言
            assertEquals(1, result.size());
            assertPojoEquals(role01, result.get(0));
        }
    }

    // ========== 用户-部门的相关方法  ==========

    @Test
    public void testAssignRoleDataScope() {
        // 准备参数
        Long roleId = 1L;
        Integer dataScope = 2;
        Set<Long> dataScopeDeptIds = asSet(10L, 20L);

        // 调用
        permissionService.assignRoleDataScope(roleId, dataScope, dataScopeDeptIds,
                "测试分配角色数据权限", "TEST-ROLE-DATA-SCOPE-SUCCESS");
        // 断言
        verify(roleService).updateRoleDataScope(eq(roleId), eq(dataScope), eq(dataScopeDeptIds));
    }

    @Test
    public void assignRoleDataScopeShouldWriteOperateLog() {
        Long roleId = 1L;
        Integer dataScope = DataScopeEnum.DEPT_CUSTOM.getScope();
        Set<Long> dataScopeDeptIds = asSet(10L, 20L);

        permissionService.assignRoleDataScope(roleId, dataScope, dataScopeDeptIds,
                "测试分配角色数据权限审计", "TEST-ROLE-DATA-SCOPE-AUDIT");

        ArgumentCaptor<OperateLogDO> auditCaptor = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(operateLogs).insert(auditCaptor.capture());
        verifyNoInteractions(gxpAuditService);
        assertTrue(auditCaptor.getValue().getExtra().contains("system.permission.role-data-scope.assign"));
        assertEquals(roleId, auditCaptor.getValue().getBizId());
        assertTrue(auditCaptor.getValue().getExtra().contains("before"));
        assertTrue(auditCaptor.getValue().getExtra().contains("after"));
    }

    @Test
    public void testGetDeptDataPermission_All() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.ALL.getScope())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言
            assertTrue(result.getAll());
            assertFalse(result.getSelf());
            assertTrue(CollUtil.isEmpty(result.getDeptIds()));
        }
    }

    @Test
    public void testGetDeptDataPermission_DeptCustom() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.DEPT_CUSTOM.getScope()).setDataScopeDeptIds(Set.of(10L, 20L))
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));
            // mock 部门的返回
            when(userService.getUser(eq(1L))).thenReturn(new AdminUserDO().setDeptId(3L),
                    null, null); // 最后返回 null 的目的，看看会不会重复调用

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言
            assertFalse(result.getAll());
            assertFalse(result.getSelf());
            assertEquals(Set.of(10L, 20L), result.getDeptIds());
            assertFalse(result.getDeptIds().contains(3L), "自定义范围不自动加入本人部门");
            verify(userService, never()).getUser(any());
        }
    }

    @Test
    public void testGetDeptDataPermission_DeptCustom_userDeptIdNull() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.DEPT_CUSTOM.getScope()).setDataScopeDeptIds(Set.of(10L, 20L))
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));
            // mock 部门的返回：用户未设置部门
            when(userService.getUser(eq(1L))).thenReturn(new AdminUserDO()); // deptId 为 null

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言：角色配置的可见部门仍正常加入，但 null 不进集合
            assertFalse(result.getAll());
            assertFalse(result.getSelf());
            assertEquals(roleDO.getDataScopeDeptIds().size(), result.getDeptIds().size());
            assertTrue(CollUtil.containsAll(result.getDeptIds(), roleDO.getDataScopeDeptIds()));
            assertFalse(result.getDeptIds().contains(null));
        }
    }

    @Test
    public void testGetDeptDataPermission_DeptOnly() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.DEPT_ONLY.getScope())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));
            // mock 部门的返回
            when(userService.getUser(eq(1L))).thenReturn(new AdminUserDO().setDeptId(3L),
                    null, null); // 最后返回 null 的目的，看看会不会重复调用

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言
            assertFalse(result.getAll());
            assertFalse(result.getSelf());
            assertEquals(1, result.getDeptIds().size());
            assertTrue(CollUtil.contains(result.getDeptIds(), 3L));
        }
    }

    @Test
    public void testGetDeptDataPermission_DeptAndChild() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.DEPT_AND_CHILD.getScope())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));
            // mock 部门的返回
            when(userService.getUser(eq(1L))).thenReturn(new AdminUserDO().setDeptId(3L),
                    null, null); // 最后返回 null 的目的，看看会不会重复调用
            // mock 方法（部门)
            DeptDO deptDO = randomPojo(DeptDO.class);
            when(deptService.getChildDeptIdListFromCache(eq(3L))).thenReturn(singleton(deptDO.getId()));

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言
            assertFalse(result.getAll());
            assertFalse(result.getSelf());
            assertEquals(2, result.getDeptIds().size());
            assertTrue(CollUtil.contains(result.getDeptIds(), deptDO.getId()));
            assertTrue(CollUtil.contains(result.getDeptIds(), 3L));
        }
    }

    @Test
    public void testGetDeptDataPermission_DeptAndChild_userDeptIdNull() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.DEPT_AND_CHILD.getScope())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));
            // mock 部门的返回：用户未设置部门
            when(userService.getUser(eq(1L))).thenReturn(new AdminUserDO()); // deptId 为 null

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言：deptId 为 null，整段跳过；deptIds 为空，子部门查询不被触发
            assertFalse(result.getAll());
            assertFalse(result.getSelf());
            assertTrue(CollUtil.isEmpty(result.getDeptIds()));
            verify(deptService, never()).getChildDeptIdListFromCache(any());
        }
    }

    @Test
    public void testGetDeptDataPermission_Self() {
        try (MockedStatic<SpringUtil> springUtilMockedStatic = mockStatic(SpringUtil.class)) {
            springUtilMockedStatic.when(() -> SpringUtil.getBean(eq(PermissionServiceImpl.class)))
                    .thenReturn(permissionService);

            // 准备参数
            Long userId = 1L;
            // mock 用户的角色编号
            userRoleMapper.insert(randomPojo(UserRoleDO.class).setUserId(userId).setRoleId(2L));
            // mock 获得用户的角色
            RoleDO roleDO = randomPojo(RoleDO.class, o -> o.setDataScope(DataScopeEnum.SELF.getScope())
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
            when(roleService.getRoleListFromCache(eq(singleton(2L)))).thenReturn(toList(roleDO));

            // 调用
            DeptDataPermissionRespDTO result = permissionService.getDeptDataPermission(userId);
            // 断言
            assertFalse(result.getAll());
            assertTrue(result.getSelf());
            assertTrue(CollUtil.isEmpty(result.getDeptIds()));
        }
    }

}
