package cn.iocoder.yudao.module.system.controller.admin.auth;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthFenbeitongAssistantStatusRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthFenbeitongAssistantTicketValidateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthFenbeitongAssistantTicketValidateRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthInvoiceVoucherPrintTicketValidateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthInvoiceVoucherPrintTicketValidateRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthInvoiceVoucherPrintAssistantStatusRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthPermissionInfoRespVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthPreLoginPasswordChangeReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.enums.permission.MenuTypeEnum;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.system.service.auth.AdminAuthService;
import cn.iocoder.yudao.module.system.service.fenbeitongassistant.FenbeitongAssistantService;
import cn.iocoder.yudao.module.system.service.invoicevoucherprintassistant.InvoiceVoucherPrintAssistantService;
import cn.iocoder.yudao.module.system.service.invoicevoucherprintassistant.InvoiceVoucherPrintKingdeeConfigProvider;
import cn.iocoder.yudao.module.system.service.invoicevoucherprintassistant.InvoiceVoucherPrintKingdeeConfigProvider.KingdeeConfigSnapshot;
import cn.iocoder.yudao.module.system.service.permission.MenuService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.social.SocialClientService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.NullSource;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import jakarta.annotation.security.PermitAll;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static cn.hutool.core.collection.ListUtil.toList;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.AUTH_LOGIN_BAD_CREDENTIALS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest extends BaseMockitoUnitTest {

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @InjectMocks
    private AuthController authController;

    @Mock
    private AdminAuthService authService;
    @Mock
    private AdminUserService userService;
    @Mock
    private RoleService roleService;
    @Mock
    private MenuService menuService;
    @Mock
    private PermissionService permissionService;
    @Mock
    private SocialClientService socialClientService;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private InvoiceVoucherPrintAssistantService invoiceVoucherPrintAssistantService;
    @Mock
    private FenbeitongAssistantService fenbeitongAssistantService;
    @Mock
    private InvoiceVoucherPrintKingdeeConfigProvider kingdeeConfigProvider;
    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    void changePasswordBeforeLoginDelegatesWithoutReturningAuthenticationToken() throws NoSuchMethodException {
        AuthPreLoginPasswordChangeReqVO reqVO = new AuthPreLoginPasswordChangeReqVO();
        reqVO.setUsername("testuser");
        reqVO.setOldPassword("current-password");
        reqVO.setNewPassword("Strong@2026");

        var result = authController.changePasswordBeforeLogin(reqVO);

        assertTrue(result.getData());
        verify(authService).changePasswordBeforeLogin(eq(reqVO));
        verify(userService, never()).getUser(any());
        assertTrue(AuthController.class.getMethod("changePasswordBeforeLogin",
                AuthPreLoginPasswordChangeReqVO.class).isAnnotationPresent(PermitAll.class));
    }

    @Test
    void changePasswordBeforeLoginPropagatesGenericAuthenticationFailure() {
        AuthPreLoginPasswordChangeReqVO reqVO = new AuthPreLoginPasswordChangeReqVO();
        reqVO.setUsername("testuser");
        reqVO.setOldPassword("current-password");
        reqVO.setNewPassword("Strong@2026");
        ServiceException genericFailure = new ServiceException(AUTH_LOGIN_BAD_CREDENTIALS);
        org.mockito.Mockito.doThrow(genericFailure).when(authService).changePasswordBeforeLogin(eq(reqVO));

        ServiceException externalFailure = assertThrows(ServiceException.class,
                () -> authController.changePasswordBeforeLogin(reqVO));

        assertEquals(AUTH_LOGIN_BAD_CREDENTIALS.getCode(), externalFailure.getCode());
        assertEquals(AUTH_LOGIN_BAD_CREDENTIALS.getMsg(), externalFailure.getMessage());
    }

    @Test
    void getPermissionInfoHidesRetiredSrmMenusAndPermissions() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("admin");
        RoleDO superAdminRole = randomPojo(RoleDO.class)
                .setId(1L)
                .setCode(RoleCodeEnum.SUPER_ADMIN.getCode())
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO systemMenu = menu(900L, 0L, "系统管理", "/system", null, MenuTypeEnum.DIR.getType());
        MenuDO systemPermission = menu(901L, 900L, "用户查询", "user", "system:user:query", MenuTypeEnum.MENU.getType());
        MenuDO srmRoot = menu(991000L, 0L, "SRM", "/srm", null, MenuTypeEnum.DIR.getType());
        MenuDO srmPage = menu(991001L, 991000L, "供应商门户审核", "supplier-portal-review",
                "srm:supplier-portal:review", MenuTypeEnum.MENU.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(1L));
        when(roleService.getRoleList(eq(Set.of(1L)))).thenReturn(toList(superAdminRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(1L)))).thenReturn(asSet(900L, 901L, 991000L, 991001L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(systemMenu, systemPermission, srmRoot, srmPage));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(systemMenu, systemPermission, srmRoot, srmPage));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertEquals(Set.of(RoleCodeEnum.SUPER_ADMIN.getCode()), respVO.getRoles());
            assertTrue(respVO.getPermissions().contains("system:user:query"));
            assertFalse(respVO.getPermissions().contains("srm:supplier-portal:review"));
            assertEquals(1, respVO.getMenus().size());
            assertEquals("/system", respVO.getMenus().get(0).getPath());
        }
    }

    @Test
    void getPermissionInfoHidesRetiredSrmEvenWithLegacyAdminRole() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("admin");
        RoleDO superAdminRole = randomPojo(RoleDO.class)
                .setId(1L)
                .setCode(RoleCodeEnum.SUPER_ADMIN.getCode())
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        RoleDO srmAdminRole = randomPojo(RoleDO.class)
                .setId(2L)
                .setCode("srm_admin")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO systemMenu = menu(900L, 0L, "系统管理", "/system", null, MenuTypeEnum.DIR.getType());
        MenuDO systemPage = menu(901L, 900L, "用户查询", "user", "system:user:query", MenuTypeEnum.MENU.getType());
        MenuDO srmRoot = menu(991000L, 0L, "SRM", "/srm", null, MenuTypeEnum.DIR.getType());
        MenuDO srmPage = menu(991001L, 991000L, "供应商门户审核", "supplier-portal-review",
                "srm:supplier-portal:review", MenuTypeEnum.MENU.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(asSet(1L, 2L));
        when(roleService.getRoleList(eq(asSet(1L, 2L)))).thenReturn(toList(superAdminRole, srmAdminRole));
        when(permissionService.getRoleMenuListByRoleId(eq(asSet(1L, 2L)))).thenReturn(asSet(900L, 901L, 991000L, 991001L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(systemMenu, systemPage, srmRoot, srmPage));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(systemMenu, systemPage, srmRoot, srmPage));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertFalse(respVO.getPermissions().contains("srm:supplier-portal:review"));
            assertEquals(1, respVO.getMenus().size());
            assertFalse(respVO.getMenus().stream().anyMatch(item -> "/srm".equals(item.getPath())));
        }
    }

    @Test
    void getPermissionInfoKeepsPermissionWhenOnlyApprovalCenterMinimalMenusAreAssigned() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("zhaojie");
        RoleDO approvalEntryRole = randomPojo(RoleDO.class)
                .setId(910295L)
                .setCode("approval_center_entry")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO approvalCenterMenu = menu(1200L, 1185L, "审批中心", "task", null, MenuTypeEnum.MENU.getType());
        MenuDO taskQueryPermission = menu(1221L, 1207L, "流程任务的查询", "", "bpm:task:query", MenuTypeEnum.BUTTON.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(910295L));
        when(roleService.getRoleList(eq(Set.of(910295L)))).thenReturn(toList(approvalEntryRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(910295L)))).thenReturn(asSet(1200L, 1221L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(approvalCenterMenu, taskQueryPermission));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList());

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(respVO.getPermissions().contains("bpm:task:query"));
            assertTrue(respVO.getMenus().isEmpty());
        }
    }

    @Test
    void getPermissionInfoHidesDccAdminMenuWhenUserIsNotAdmin() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("aoteman");
        RoleDO dccRole = randomPojo(RoleDO.class)
                .setId(3L)
                .setCode("doc_control")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO dccRoot = menu(6800L, 0L, "文控中心", "/dcc", null, MenuTypeEnum.DIR.getType());
        MenuDO dccCategories = menu(6803L, 6800L, "文控权限", "controlled-file/categories",
                "dcc:controlled-file:category:manage", MenuTypeEnum.MENU.getType());
        MenuDO dccAdmin = menu(6819L, 6800L, "文控管理员", "controlled-file/admin",
                "dcc:controlled-file:category:manage", MenuTypeEnum.MENU.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(3L));
        when(roleService.getRoleList(eq(Set.of(3L)))).thenReturn(toList(dccRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(3L)))).thenReturn(asSet(6800L, 6803L, 6819L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(dccRoot, dccCategories, dccAdmin));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(dccRoot, dccCategories, dccAdmin));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(respVO.getPermissions().contains("dcc:controlled-file:category:manage"));
            assertFalse(containsMenuPath(respVO.getMenus(), "controlled-file/admin"));
            assertTrue(containsMenuPath(respVO.getMenus(), "controlled-file/categories"));
        }
    }

    @Test
    void getPermissionInfoKeepsDccAdminMenuWhenUserIsAdmin() {
        Long loginUserId = 1L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("admin");
        RoleDO superAdminRole = randomPojo(RoleDO.class)
                .setId(1L)
                .setCode(RoleCodeEnum.SUPER_ADMIN.getCode())
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO dccRoot = menu(6800L, 0L, "文控中心", "/dcc", null, MenuTypeEnum.DIR.getType());
        MenuDO dccAdmin = menu(6819L, 6800L, "文控管理员", "controlled-file/admin",
                "dcc:controlled-file:category:manage", MenuTypeEnum.MENU.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(1L));
        when(roleService.getRoleList(eq(Set.of(1L)))).thenReturn(toList(superAdminRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(1L)))).thenReturn(asSet(6800L, 6819L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(dccRoot, dccAdmin));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(dccRoot, dccAdmin));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(containsMenuPath(respVO.getMenus(), "controlled-file/admin"));
        }
    }

    @Test
    void getPermissionInfoExcludesRetiredPuhuiScheduleForScheduler() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("aoteman");
        RoleDO schedulerRole = randomPojo(RoleDO.class)
                .setId(3L)
                .setCode("mes_scheduler")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO mesRoot = menu(5100L, 0L, "MES 系统", "/mes", null, MenuTypeEnum.DIR.getType());
        MenuDO smartScheduling = menu(900120L, 5100L, "智能排产", "smart-scheduling",
                "mes:pro-smart-scheduling:query", MenuTypeEnum.DIR.getType());
        MenuDO puhuiSchedule = menu(900104L, 900120L, "璞慧排产", "/mes/pro/puhui-schedule",
                "mes:pro-puhui-schedule:query", MenuTypeEnum.MENU.getType())
                .setComponentName("MesProPuhuiSchedule");

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(3L));
        when(roleService.getRoleList(eq(Set.of(3L)))).thenReturn(toList(schedulerRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(3L)))).thenReturn(asSet(5100L, 900120L, 900104L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(mesRoot, smartScheduling, puhuiSchedule));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(mesRoot, smartScheduling, puhuiSchedule));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertFalse(respVO.getPermissions().contains("mes:pro-puhui-schedule:query"));
            assertFalse(containsMenuPath(respVO.getMenus(), "/mes/pro/puhui-schedule"));
            assertTrue(respVO.getPermissions().contains("mes:pro-smart-scheduling:query"));
        }
    }

    @Test
    void getPermissionInfoExcludesRetiredPuhuiScheduleEvenForItsFormerAdmin() {
        Long loginUserId = 100L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("admin");
        RoleDO puhuiAdminRole = randomPojo(RoleDO.class)
                .setId(910300L)
                .setCode("mes_puhui_schedule_admin")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO mesRoot = menu(5100L, 0L, "MES 系统", "/mes", null, MenuTypeEnum.DIR.getType());
        MenuDO smartScheduling = menu(900120L, 5100L, "智能排产", "smart-scheduling",
                "mes:pro-smart-scheduling:query", MenuTypeEnum.DIR.getType());
        MenuDO puhuiSchedule = menu(900104L, 900120L, "璞慧排产", "/mes/pro/puhui-schedule",
                "mes:pro-puhui-schedule:query", MenuTypeEnum.MENU.getType())
                .setComponentName("MesProPuhuiSchedule");

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(910300L));
        when(roleService.getRoleList(eq(Set.of(910300L)))).thenReturn(toList(puhuiAdminRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(910300L)))).thenReturn(asSet(5100L, 900120L, 900104L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(mesRoot, smartScheduling, puhuiSchedule));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(mesRoot, smartScheduling, puhuiSchedule));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertFalse(respVO.getPermissions().contains("mes:pro-puhui-schedule:query"));
            assertFalse(containsMenuPath(respVO.getMenus(), "/mes/pro/puhui-schedule"));
        }
    }

    @Test
    void getPermissionInfoIncludesDynamicEntitlementMenusWhenUserHasNoStaticRole() {
        Long loginUserId = 200L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("limin");
        MenuDO batchExecutionMenu = menu(7100L, 0L, "批次执行", "edhr-batch-execution",
                "mes:pro-edhr-batch-execution:query", MenuTypeEnum.MENU.getType());
        MenuDO batchExecutionUpdate = menu(7101L, 7100L, "批次执行填写", "",
                "mes:pro-edhr-batch-execution:update", MenuTypeEnum.BUTTON.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of());
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of()))).thenReturn(Set.of());
        when(permissionService.getDynamicMenuListByUserId(eq(loginUserId))).thenReturn(asSet(7100L, 7101L));
        when(menuService.getMenuList(anyCollection()))
                .thenReturn(toList(batchExecutionMenu, batchExecutionUpdate));
        when(menuService.filterDisableMenus(anyList()))
                .thenReturn(toList(batchExecutionMenu));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(respVO.getRoles().isEmpty());
            assertTrue(respVO.getPermissions().contains("mes:pro-edhr-batch-execution:query"));
            assertTrue(respVO.getPermissions().contains("mes:pro-edhr-batch-execution:update"));
            assertTrue(containsMenuPath(respVO.getMenus(), "edhr-batch-execution"));
        }
    }

    @Test
    void getPermissionInfoIncludesDynamicEntitlementMenuAncestorsWithoutExpandingPermissions() {
        Long loginUserId = 201L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("wangxin");
        MenuDO mesFeedbackRoot = menu(5700L, 0L, "生产反馈", "/mes/pro/feedback",
                "mes:pro-feedback:manage", MenuTypeEnum.DIR.getType());
        MenuDO batchExecutionMenu = menu(900033L, 5700L, "eDHR批次执行",
                "feedback/edhr-batch-execution", "mes:pro-edhr-batch-execution:query",
                MenuTypeEnum.MENU.getType());
        MenuDO batchExecutionUpdate = menu(900036L, 900033L, "eDHR批次执行更新", "",
                "mes:pro-edhr-batch-execution:update", MenuTypeEnum.BUTTON.getType());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of());
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of()))).thenReturn(Set.of());
        when(permissionService.getDynamicMenuListByUserId(eq(loginUserId))).thenReturn(asSet(900033L, 900036L));
        when(menuService.getMenu(eq(5700L))).thenReturn(mesFeedbackRoot);
        when(menuService.getMenuList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return toList(mesFeedbackRoot, batchExecutionMenu, batchExecutionUpdate).stream()
                    .filter(menu -> ids.contains(menu.getId()))
                    .toList();
        });
        when(menuService.filterDisableMenus(anyList())).thenAnswer(invocation ->
                keepMenusWithPresentParents(invocation.getArgument(0)));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(respVO.getRoles().isEmpty());
            assertTrue(containsMenuPath(respVO.getMenus(), "feedback/edhr-batch-execution"));
            assertTrue(respVO.getPermissions().contains("mes:pro-edhr-batch-execution:query"));
            assertTrue(respVO.getPermissions().contains("mes:pro-edhr-batch-execution:update"));
            assertFalse(respVO.getPermissions().contains("mes:pro-feedback:manage"));
        }
    }

    @Test
    void getPermissionInfoHidesInvoiceVoucherPrintMenuWhenSuperAdminLacksFinancePrintRole() {
        Long loginUserId = 202L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("tenantAdmin");
        RoleDO superAdminRole = randomPojo(RoleDO.class)
                .setId(1L)
                .setCode(RoleCodeEnum.SUPER_ADMIN.getCode())
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO erpRoot = menu(2563L, 0L, "ERP 系统", "/erp", null, MenuTypeEnum.DIR.getType());
        MenuDO financeRoot = menu(2645L, 2563L, "财务管理", "finance", null, MenuTypeEnum.DIR.getType());
        MenuDO invoicePrint = menu(6034L, 2645L, "发票凭证打印", "invoice-voucher-print",
                "erp:invoice-voucher-print:query", MenuTypeEnum.MENU.getType())
                .setComponent("erp/finance/invoice-voucher-print/index")
                .setComponentName("ErpInvoiceVoucherPrint");

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(1L));
        when(roleService.getRoleList(eq(Set.of(1L)))).thenReturn(toList(superAdminRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(1L)))).thenReturn(asSet(2563L, 2645L, 6034L));
        when(menuService.getMenuList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return toList(erpRoot, financeRoot, invoicePrint).stream()
                    .filter(menu -> ids.contains(menu.getId()))
                    .toList();
        });
        when(menuService.getMenu(eq(2563L))).thenReturn(erpRoot);
        when(menuService.getMenu(eq(2645L))).thenReturn(financeRoot);
        when(menuService.filterDisableMenus(anyList())).thenAnswer(invocation ->
                keepMenusWithPresentParents(invocation.getArgument(0)));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertFalse(respVO.getPermissions().contains("erp:invoice-voucher-print:query"));
            assertFalse(containsMenuPath(respVO.getMenus(), "invoice-voucher-print"));
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"finance_invoice_voucher_print", "tenant_admin"})
    void getPermissionInfoKeepsInvoiceVoucherPrintMenuWhenUserHasFinancePrintRole(String roleCode) {
        Long loginUserId = 203L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("financePrinter");
        RoleDO financePrintRole = randomPojo(RoleDO.class)
                .setId(6034L)
                .setCode(roleCode)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        MenuDO erpRoot = menu(2563L, 0L, "ERP 系统", "/erp", null, MenuTypeEnum.DIR.getType());
        MenuDO financeRoot = menu(2645L, 2563L, "财务管理", "finance", null, MenuTypeEnum.DIR.getType());
        MenuDO invoicePrint = menu(6034L, 2645L, "发票凭证打印", "invoice-voucher-print",
                "erp:invoice-voucher-print:query", MenuTypeEnum.MENU.getType())
                .setComponent("erp/finance/invoice-voucher-print/index")
                .setComponentName("ErpInvoiceVoucherPrint");

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(6034L));
        when(roleService.getRoleList(eq(Set.of(6034L)))).thenReturn(toList(financePrintRole));
        when(permissionService.getRoleMenuListByRoleId(eq(Set.of(6034L)))).thenReturn(asSet(2563L, 2645L, 6034L));
        when(menuService.getMenuList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return toList(erpRoot, financeRoot, invoicePrint).stream()
                    .filter(menu -> ids.contains(menu.getId()))
                    .toList();
        });
        when(menuService.getMenu(eq(2563L))).thenReturn(erpRoot);
        when(menuService.getMenu(eq(2645L))).thenReturn(financeRoot);
        when(menuService.filterDisableMenus(anyList())).thenAnswer(invocation ->
                keepMenusWithPresentParents(invocation.getArgument(0)));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            AuthPermissionInfoRespVO respVO = authController.getPermissionInfo().getData();

            assertTrue(respVO.getPermissions().contains("erp:invoice-voucher-print:query"));
            assertTrue(containsMenuPath(respVO.getMenus(), "invoice-voucher-print"));
        }
    }

    @Test
    void createInvoiceVoucherPrintTicketStoresShortLivedTicketWhenUserHasFinancePrintRole() {
        TenantContextHolder.setTenantId(169L);
        Long loginUserId = 203L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("financePrinter");
        RoleDO financePrintRole = randomPojo(RoleDO.class)
                .setId(6034L)
                .setCode("finance_invoice_voucher_print")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(6034L));
        when(roleService.getRoleList(eq(Set.of(6034L)))).thenReturn(toList(financePrintRole));
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            var respVO = authController.createInvoiceVoucherPrintTicket().getData();

            assertNotNull(respVO.getTicket());
            assertTrue(respVO.getExpiresTime().isAfter(LocalDateTime.now()));
            ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
            verify(valueOperations).set(keyCaptor.capture(), valueCaptor.capture(), eq(120L), eq(TimeUnit.SECONDS));
            assertTrue(keyCaptor.getValue().startsWith("invoice_voucher_print_ticket:"));
            assertTrue(valueCaptor.getValue().startsWith("203|169|erp:invoice-voucher-print:query|"));
        }
    }

    @Test
    void createInvoiceVoucherPrintTicketRejectsUserWithoutFinancePrintRole() {
        Long loginUserId = 204L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("aoteman");
        RoleDO normalRole = randomPojo(RoleDO.class)
                .setId(2L)
                .setCode("normal_user")
                .setStatus(CommonStatusEnum.ENABLE.getStatus());

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.getUserRoleIdListByUserId(eq(loginUserId))).thenReturn(Set.of(2L));
        when(roleService.getRoleList(eq(Set.of(2L)))).thenReturn(toList(normalRole));

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            ServiceException exception = assertThrows(ServiceException.class,
                    () -> authController.createInvoiceVoucherPrintTicket());

            assertEquals(403, exception.getCode());
            verify(stringRedisTemplate, never()).opsForValue();
        }
    }

    @Test
    void validateInvoiceVoucherPrintTicketConsumesValidTicket() {
        String ticket = "valid-ticket";
        String redisKey = "invoice_voucher_print_ticket:" + ticket;
        LocalDateTime expiresTime = LocalDateTime.now().plusMinutes(1);
        AuthInvoiceVoucherPrintTicketValidateReqVO reqVO = new AuthInvoiceVoucherPrintTicketValidateReqVO();
        reqVO.setTicket(ticket);

        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete(eq(redisKey))).thenReturn("203|169|erp:invoice-voucher-print:query|" + expiresTime);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot())
                .thenReturn(KingdeeConfigSnapshot.builder()
                        .baseUrl("http://kingdee/K3Cloud")
                        .acctId("acct-001")
                        .username("kingdee-user")
                        .password("kingdee-password")
                        .appId("invoice-print-app")
                        .signedData("invoice-print-signed-data")
                        .timestamp("1700000000")
                        .lcid(2052)
                        .build());

        AuthInvoiceVoucherPrintTicketValidateRespVO respVO = authController.validateInvoiceVoucherPrintTicket(reqVO).getData();

        assertEquals(null, TenantContextHolder.getTenantId());
        assertTrue(respVO.getValid());
        assertEquals(203L, respVO.getUserId());
        assertEquals("erp:invoice-voucher-print:query", respVO.getPermission());
        assertNotNull(respVO.getKingdeeConfig());
        assertEquals("http://kingdee/K3Cloud", respVO.getKingdeeConfig().getBaseUrl());
        assertEquals("acct-001", respVO.getKingdeeConfig().getAcctId());
        assertEquals("kingdee-user", respVO.getKingdeeConfig().getUsername());
        assertEquals("invoice-print-app", respVO.getKingdeeConfig().getAppId());
        assertEquals("invoice-print-signed-data", respVO.getKingdeeConfig().getSignedData());
        assertEquals("1700000000", respVO.getKingdeeConfig().getTimestamp());
        assertEquals(2052, respVO.getKingdeeConfig().getLcid());
        verify(valueOperations).getAndDelete(eq(redisKey));
        verify(stringRedisTemplate, never()).delete(anyString());
        verify(kingdeeConfigProvider).getCurrentConfigSnapshot();
    }

    @Test
    void validateInvoiceVoucherPrintTicketFailsWhenKingdeeConfigMissing() {
        TenantContextHolder.setTenantId(999L);
        TenantContextHolder.setIgnore(true);
        String ticket = "valid-ticket";
        String redisKey = "invoice_voucher_print_ticket:" + ticket;
        LocalDateTime expiresTime = LocalDateTime.now().plusMinutes(1);
        AuthInvoiceVoucherPrintTicketValidateReqVO reqVO = new AuthInvoiceVoucherPrintTicketValidateReqVO();
        reqVO.setTicket(ticket);

        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete(eq(redisKey))).thenReturn("203|169|erp:invoice-voucher-print:query|" + expiresTime);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot())
                .thenAnswer(invocation -> {
                    assertEquals(169L, TenantContextHolder.getRequiredTenantId());
                    assertFalse(TenantContextHolder.isIgnore());
                    throw new ServiceException(400, "发票凭证打印助手 ERP 配置缺失：appId");
                });

        ServiceException exception = assertThrows(ServiceException.class,
                () -> authController.validateInvoiceVoucherPrintTicket(reqVO));

        assertEquals(999L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        assertEquals(400, exception.getCode());
        assertTrue(exception.getMessage().contains("ERP 配置缺失"));
        verify(valueOperations).getAndDelete(eq(redisKey));
        verify(stringRedisTemplate, never()).delete(anyString());
        verify(kingdeeConfigProvider).getCurrentConfigSnapshot();
    }

    @Test
    void validateInvoiceVoucherPrintTicketRejectsMissingTicket() {
        AuthInvoiceVoucherPrintTicketValidateReqVO reqVO = new AuthInvoiceVoucherPrintTicketValidateReqVO();
        reqVO.setTicket("missing-ticket");

        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete(eq("invoice_voucher_print_ticket:missing-ticket"))).thenReturn(null);

        var respVO = authController.validateInvoiceVoucherPrintTicket(reqVO).getData();

        assertFalse(respVO.getValid());
        verify(stringRedisTemplate, never()).delete(anyString());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 999L})
    void validateInvoiceVoucherPrintTicketUsesTrustedTenantAndRestoresIncomingContext(long incomingTenant) {
        TenantContextHolder.setTenantId(incomingTenant);
        TenantContextHolder.setIgnore(true);
        var request = new AuthInvoiceVoucherPrintTicketValidateReqVO();
        request.setTicket("tenant-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("invoice_voucher_print_ticket:tenant-ticket"))
                .thenReturn("203|169|erp:invoice-voucher-print:query|" + LocalDateTime.now().plusMinutes(1))
                .thenReturn(null);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot()).thenAnswer(invocation -> {
            assertEquals(169L, TenantContextHolder.getRequiredTenantId());
            assertFalse(TenantContextHolder.isIgnore());
            return KingdeeConfigSnapshot.builder().acctId("tenant-169-only").build();
        });
        var response = authController.validateInvoiceVoucherPrintTicket(request).getData();
        assertTrue(response.getValid());
        assertEquals("tenant-169-only", response.getKingdeeConfig().getAcctId());
        assertEquals(incomingTenant, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        assertFalse(authController.validateInvoiceVoucherPrintTicket(request).getData().getValid());
        verify(kingdeeConfigProvider).getCurrentConfigSnapshot();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "203|erp:invoice-voucher-print:query|2099-01-01T00:00:00",
            "203||erp:invoice-voucher-print:query|2099-01-01T00:00:00",
            "203|-1|erp:invoice-voucher-print:query|2099-01-01T00:00:00",
            "203|169|wrong-permission|2099-01-01T00:00:00",
            "203|169|erp:invoice-voucher-print:query|2000-01-01T00:00:00",
            "203|169|erp:invoice-voucher-print:query|not-a-date"
    })
    void validateInvoiceVoucherPrintTicketRejectsUntrustedOrExpiredPayloadWithoutReadingConfig(String payload) {
        var request = new AuthInvoiceVoucherPrintTicketValidateReqVO();
        request.setTicket("invalid-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.getAndDelete("invoice_voucher_print_ticket:invalid-ticket")).thenReturn(payload);
        var response = authController.validateInvoiceVoucherPrintTicket(request).getData();
        assertFalse(response.getValid());
        assertEquals(null, TenantContextHolder.getTenantId());
        verify(kingdeeConfigProvider, never()).getCurrentConfigSnapshot();
    }

    @Test
    void getInvoiceVoucherPrintAssistantStatusReturnsServiceStatus() {
        AuthInvoiceVoucherPrintAssistantStatusRespVO status = AuthInvoiceVoucherPrintAssistantStatusRespVO.builder()
                .running(false)
                .launchable(true)
                .message("发票凭证打印助手尚未启动，请点击启动助手。")
                .build();
        when(invoiceVoucherPrintAssistantService.getStatus()).thenReturn(status);

        AuthInvoiceVoucherPrintAssistantStatusRespVO respVO = authController.getInvoiceVoucherPrintAssistantStatus().getData();

        assertEquals(status, respVO);
        verify(invoiceVoucherPrintAssistantService).getStatus();
    }

    @Test
    void startInvoiceVoucherPrintAssistantReturnsServiceStatus() {
        AuthInvoiceVoucherPrintAssistantStatusRespVO status = AuthInvoiceVoucherPrintAssistantStatusRespVO.builder()
                .running(true)
                .launchable(true)
                .message("发票凭证打印助手已启动")
                .build();
        when(invoiceVoucherPrintAssistantService.start()).thenReturn(status);

        AuthInvoiceVoucherPrintAssistantStatusRespVO respVO = authController.startInvoiceVoucherPrintAssistant().getData();

        assertEquals(status, respVO);
        verify(invoiceVoucherPrintAssistantService).start();
    }

    @Test
    void createFenbeitongAssistantTicketStoresPermissionsWhenUserCanQuery() {
        TenantContextHolder.setTenantId(169L);
        Long loginUserId = 303L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("financeUser");

        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.hasAnyPermissions(eq(loginUserId), eq("erp:fenbeitong-voucher:query")))
                .thenReturn(true);
        when(permissionService.hasAnyPermissions(eq(loginUserId), eq("erp:fenbeitong-voucher:config")))
                .thenReturn(true);
        when(permissionService.hasAnyPermissions(eq(loginUserId), eq("erp:fenbeitong-voucher:save")))
                .thenReturn(true);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            var respVO = authController.createFenbeitongAssistantTicket().getData();

            assertNotNull(respVO.getTicket());
            assertTrue(respVO.getExpiresTime().isAfter(LocalDateTime.now()));
            ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
            verify(valueOperations).set(keyCaptor.capture(), valueCaptor.capture(), eq(120L), eq(TimeUnit.SECONDS));
            assertTrue(keyCaptor.getValue().startsWith("fenbeitong_assistant_ticket:"));
            assertTrue(valueCaptor.getValue().contains("\"tenantId\":169"));
            assertTrue(valueCaptor.getValue().contains("erp:fenbeitong-voucher:query"));
            assertTrue(valueCaptor.getValue().contains("erp:fenbeitong-voucher:config"));
            assertTrue(valueCaptor.getValue().contains("erp:fenbeitong-voucher:save"));
        }
    }

    @Test
    void createFenbeitongAssistantTicketRejectsUserWithoutQueryPermission() {
        Long loginUserId = 304L;
        AdminUserDO user = randomPojo(AdminUserDO.class).setId(loginUserId).setUsername("normalUser");
        when(userService.getUser(eq(loginUserId))).thenReturn(user);
        when(permissionService.hasAnyPermissions(eq(loginUserId), eq("erp:fenbeitong-voucher:query")))
                .thenReturn(false);

        try (MockedStatic<SecurityFrameworkUtils> mockedSecurity = mockStatic(SecurityFrameworkUtils.class)) {
            mockedSecurity.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            ServiceException exception = assertThrows(ServiceException.class,
                    () -> authController.createFenbeitongAssistantTicket());

            assertEquals(403, exception.getCode());
            verify(stringRedisTemplate, never()).opsForValue();
        }
    }

    @Test
    void validateFenbeitongAssistantTicketReturnsPermissionsAndKingdeeConfig() {
        String ticket = "fenbeitong-valid-ticket";
        String redisKey = "fenbeitong_assistant_ticket:" + ticket;
        long expiresAt = System.currentTimeMillis() + 60_000L;
        String payload = "{\"userId\":303,\"tenantId\":169,\"permissions\":[\"erp:fenbeitong-voucher:query\","
                + "\"erp:fenbeitong-voucher:save\"],\"expiresAtEpochMilli\":" + expiresAt + "}";
        AuthFenbeitongAssistantTicketValidateReqVO reqVO = new AuthFenbeitongAssistantTicketValidateReqVO();
        reqVO.setTicket(ticket);

        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(eq(redisKey))).thenReturn(payload);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot())
                .thenReturn(KingdeeConfigSnapshot.builder()
                        .baseUrl("http://kingdee/K3Cloud")
                        .acctId("acct-001")
                        .username("kingdee-user")
                        .password("kingdee-password")
                        .appId("fenbeitong-app")
                        .signedData("fenbeitong-signed-data")
                        .timestamp("1700000000")
                        .lcid(2052)
                        .build());

        AuthFenbeitongAssistantTicketValidateRespVO respVO =
                authController.validateFenbeitongAssistantTicket(reqVO).getData();

        assertTrue(respVO.getValid());
        assertEquals(303L, respVO.getUserId());
        assertTrue(respVO.getPermissions().contains("erp:fenbeitong-voucher:query"));
        assertTrue(respVO.getPermissions().contains("erp:fenbeitong-voucher:save"));
        assertNotNull(respVO.getKingdeeConfig());
        assertEquals("acct-001", respVO.getKingdeeConfig().getAcctId());
        assertEquals("kingdee-user", respVO.getKingdeeConfig().getUsername());
        verify(stringRedisTemplate).delete(eq(redisKey));
        verify(kingdeeConfigProvider).getCurrentConfigSnapshot();
    }

    @Test
    void validateFenbeitongAssistantTicketRejectsMissingTicket() {
        AuthFenbeitongAssistantTicketValidateReqVO reqVO = new AuthFenbeitongAssistantTicketValidateReqVO();
        reqVO.setTicket("missing-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(eq("fenbeitong_assistant_ticket:missing-ticket"))).thenReturn(null);

        AuthFenbeitongAssistantTicketValidateRespVO respVO =
                authController.validateFenbeitongAssistantTicket(reqVO).getData();

        assertFalse(respVO.getValid());
        verify(stringRedisTemplate, never()).delete(anyString());
    }

    @Test
    void validateFenbeitongAssistantTicketRejectsExpiredTicket() {
        String ticket = "expired-ticket";
        String redisKey = "fenbeitong_assistant_ticket:" + ticket;
        String payload = "{\"userId\":303,\"tenantId\":169,\"permissions\":[\"erp:fenbeitong-voucher:query\"],"
                + "\"expiresAtEpochMilli\":" + (System.currentTimeMillis() - 1_000L) + "}";
        AuthFenbeitongAssistantTicketValidateReqVO reqVO = new AuthFenbeitongAssistantTicketValidateReqVO();
        reqVO.setTicket(ticket);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(eq(redisKey))).thenReturn(payload);

        AuthFenbeitongAssistantTicketValidateRespVO respVO =
                authController.validateFenbeitongAssistantTicket(reqVO).getData();

        assertFalse(respVO.getValid());
        assertEquals("expired", respVO.getReason());
        verify(stringRedisTemplate).delete(eq(redisKey));
        verify(kingdeeConfigProvider, never()).getCurrentConfigSnapshot();
    }

    @Test
    void validateFenbeitongAssistantTicketRejectsPermissionMismatch() {
        String ticket = "permission-mismatch-ticket";
        String redisKey = "fenbeitong_assistant_ticket:" + ticket;
        String payload = "{\"userId\":303,\"tenantId\":169,\"permissions\":[\"erp:fenbeitong-voucher:config\"],"
                + "\"expiresAtEpochMilli\":" + (System.currentTimeMillis() + 60_000L) + "}";
        AuthFenbeitongAssistantTicketValidateReqVO reqVO = new AuthFenbeitongAssistantTicketValidateReqVO();
        reqVO.setTicket(ticket);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(eq(redisKey))).thenReturn(payload);

        AuthFenbeitongAssistantTicketValidateRespVO respVO =
                authController.validateFenbeitongAssistantTicket(reqVO).getData();

        assertFalse(respVO.getValid());
        assertEquals("permission_mismatch", respVO.getReason());
        verify(stringRedisTemplate).delete(eq(redisKey));
        verify(kingdeeConfigProvider, never()).getCurrentConfigSnapshot();
    }

    @Test
    void validateFenbeitongAssistantTicketFailsWhenKingdeeConfigMissing() {
        String ticket = "missing-config-ticket";
        String redisKey = "fenbeitong_assistant_ticket:" + ticket;
        String payload = "{\"userId\":303,\"tenantId\":169,\"permissions\":[\"erp:fenbeitong-voucher:query\"],"
                + "\"expiresAtEpochMilli\":" + (System.currentTimeMillis() + 60_000L) + "}";
        AuthFenbeitongAssistantTicketValidateReqVO reqVO = new AuthFenbeitongAssistantTicketValidateReqVO();
        reqVO.setTicket(ticket);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(eq(redisKey))).thenReturn(payload);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot())
                .thenThrow(new ServiceException(400, "分贝通费用报销助手 ERP 配置缺失：appId"));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> authController.validateFenbeitongAssistantTicket(reqVO));

        assertEquals(400, exception.getCode());
        assertTrue(exception.getMessage().contains("ERP 配置缺失"));
        verify(stringRedisTemplate).delete(eq(redisKey));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0L, 999L})
    void validateFenbeitongAssistantTicketUsesIssuingTenantAndRestoresContext(Long incomingTenant) {
        TenantContextHolder.setTenantId(incomingTenant);
        TenantContextHolder.setIgnore(true);
        var request = new AuthFenbeitongAssistantTicketValidateReqVO();
        request.setTicket("tenant-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("fenbeitong_assistant_ticket:tenant-ticket"))
                .thenReturn(fenbeitongTenantPayload("169")).thenReturn(null);
        when(kingdeeConfigProvider.getCurrentConfigSnapshot()).thenAnswer(invocation -> {
            assertEquals(169L, TenantContextHolder.getRequiredTenantId());
            assertFalse(TenantContextHolder.isIgnore());
            return KingdeeConfigSnapshot.builder().acctId("tenant-169-only").build();
        });

        var response = authController.validateFenbeitongAssistantTicket(request).getData();

        assertTrue(response.getValid());
        assertEquals("tenant-169-only", response.getKingdeeConfig().getAcctId());
        assertEquals(incomingTenant, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        assertFalse(authController.validateFenbeitongAssistantTicket(request).getData().getValid());
        verify(kingdeeConfigProvider).getCurrentConfigSnapshot();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "-1"})
    void validateFenbeitongAssistantTicketRejectsUntrustedTenantWithoutReadingConfig(String tenant) {
        var request = new AuthFenbeitongAssistantTicketValidateReqVO();
        request.setTicket("invalid-tenant-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("fenbeitong_assistant_ticket:invalid-tenant-ticket"))
                .thenReturn(fenbeitongTenantPayload(tenant));

        var response = authController.validateFenbeitongAssistantTicket(request).getData();

        assertFalse(response.getValid());
        assertEquals("malformed", response.getReason());
        assertEquals(null, TenantContextHolder.getTenantId());
        verify(kingdeeConfigProvider, never()).getCurrentConfigSnapshot();
    }

    @Test
    void validateFenbeitongAssistantTicketRestoresContextWhenConfigFails() {
        TenantContextHolder.setTenantId(999L);
        TenantContextHolder.setIgnore(true);
        var request = new AuthFenbeitongAssistantTicketValidateReqVO();
        request.setTicket("config-failure-ticket");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("fenbeitong_assistant_ticket:config-failure-ticket"))
                .thenReturn(fenbeitongTenantPayload("169"));
        when(kingdeeConfigProvider.getCurrentConfigSnapshot()).thenAnswer(invocation -> {
            assertEquals(169L, TenantContextHolder.getRequiredTenantId());
            assertFalse(TenantContextHolder.isIgnore());
            throw new ServiceException(400, "分贝通费用报销助手 ERP 配置缺失：appId");
        });

        var error = assertThrows(ServiceException.class,
                () -> authController.validateFenbeitongAssistantTicket(request));

        assertEquals(400, error.getCode());
        assertEquals(999L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
    }

    private static String fenbeitongTenantPayload(String tenant) {
        return "{\"userId\":303,\"tenantId\":" + tenant
                + ",\"permissions\":[\"erp:fenbeitong-voucher:query\"],\"expiresAtEpochMilli\":"
                + (System.currentTimeMillis() + 60_000L) + "}";
    }

    @Test
    void getAndStartFenbeitongAssistantReturnServiceStatus() {
        AuthFenbeitongAssistantStatusRespVO stopped = AuthFenbeitongAssistantStatusRespVO.builder()
                .running(false)
                .launchable(true)
                .message("分贝通费用报销助手尚未启动，请点击启动助手。")
                .build();
        AuthFenbeitongAssistantStatusRespVO started = AuthFenbeitongAssistantStatusRespVO.builder()
                .running(true)
                .launchable(true)
                .message("分贝通费用报销助手已启动")
                .build();
        when(fenbeitongAssistantService.getStatus()).thenReturn(stopped);
        when(fenbeitongAssistantService.start()).thenReturn(started);

        assertEquals(stopped, authController.getFenbeitongAssistantStatus().getData());
        assertEquals(started, authController.startFenbeitongAssistant().getData());
        verify(fenbeitongAssistantService).getStatus();
        verify(fenbeitongAssistantService).start();
    }

    private static boolean containsMenuPath(List<AuthPermissionInfoRespVO.MenuVO> menus, String path) {
        if (menus == null) {
            return false;
        }
        for (AuthPermissionInfoRespVO.MenuVO menu : menus) {
            if (path.equals(menu.getPath()) || containsMenuPath(menu.getChildren(), path)) {
                return true;
            }
        }
        return false;
    }

    private static List<MenuDO> keepMenusWithPresentParents(List<MenuDO> menus) {
        Set<Long> ids = menus.stream().map(MenuDO::getId).collect(java.util.stream.Collectors.toSet());
        return menus.stream()
                .filter(menu -> Long.valueOf(0L).equals(menu.getParentId()) || ids.contains(menu.getParentId()))
                .toList();
    }

    private static MenuDO menu(Long id, Long parentId, String name, String path, String permission, Integer type) {
        return new MenuDO()
                .setId(id)
                .setParentId(parentId)
                .setName(name)
                .setPath(path)
                .setPermission(permission)
                .setType(type)
                .setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSort(id.intValue())
                .setVisible(true)
                .setKeepAlive(true)
                .setAlwaysShow(false);
    }

}
