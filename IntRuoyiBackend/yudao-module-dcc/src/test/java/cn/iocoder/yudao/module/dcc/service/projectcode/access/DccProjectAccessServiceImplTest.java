package cn.iocoder.yudao.module.dcc.service.projectcode.access;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleSaveReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectAccessRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectAccessRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.isNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_RULE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_SUBJECT_DUPLICATE;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_DENIED;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DccProjectAccessServiceImplTest {

    @Mock private DccProjectAccessRuleMapper accessRuleMapper;
    @Mock private DccProjectCodeMapper projectCodeMapper;
    @Mock private AdminUserApi adminUserApi;
    @Mock private PermissionApi permissionApi;
    @Mock private DeptApi deptApi;
    @Mock private cn.iocoder.yudao.module.system.api.permission.RoleApi roleApi;
    @Mock private cn.iocoder.yudao.module.system.api.dept.PostApi postApi;
    @InjectMocks private DccProjectAccessServiceImpl service;

    @BeforeEach
    void setUpUser() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                DccProjectCodeDO.class);
        TenantContextHolder.setTenantId(1L);
        TenantContextHolder.setIgnore(false);
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(99L);
        user.setTenantId(1L);
        user.setStatus(0);
        user.setNickname("负责人99");
        user.setDeptId(20L);
        user.setPostIds(Set.of(30L));
        lenient().when(adminUserApi.getUser(99L)).thenReturn(user);
        lenient().when(permissionApi.getUserRoleIdListByUserId(99L)).thenReturn(Set.of(40L));
        lenient().when(deptApi.getDept(20L)).thenReturn(null);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); org.springframework.security.core.context.SecurityContextHolder.clearContext(); }

    @Test
    void deniedMessagesIdentifyOnlyVisibleProjectsAndRequiredLevel() {
        var project = DccProjectCodeDO.builder().id(100L).projectCode("P100")
                .projectName("可见项目").status("ENABLE").build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectById(100L)).thenReturn(project);
        when(accessRuleMapper.selectActiveRules(eq(100L), any()))
                .thenReturn(List.of(rule("USER", 99L, "VIEW")));
        ServiceException editDenied = assertThrows(ServiceException.class,
                () -> service.assertProjectEditorOrOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), editDenied.getCode());
        assertEquals("缺少项目【P100 / 可见项目】编辑权限，请联系项目管理员", editDenied.getMessage());
        assertEquals("缺少项目【P100 / 可见项目】所有者权限，请联系项目管理员",
                assertThrows(ServiceException.class, () -> service.assertProjectOwner(99L, 100L)).getMessage());
        project.setTenantId(2L);
        assertEquals("缺少该项目编辑权限，请联系项目管理员",
                assertThrows(ServiceException.class, () -> service.assertProjectEditorOrOwner(99L, 100L)).getMessage());
        project.setTenantId(1L);
        when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of());
        assertEquals("缺少该项目编辑权限，请联系项目管理员",
                assertThrows(ServiceException.class, () -> service.assertProjectEditorOrOwner(99L, 100L)).getMessage());
        assertEquals("缺少该项目查看权限，请联系项目管理员",
                assertThrows(ServiceException.class, () -> service.assertProjectViewerOrAbove(99L, 999L)).getMessage());
    }

    @Test
    void deniedMessagesIdentifyViewableProjectButHideDisabledProject() {
        var project = DccProjectCodeDO.builder().id(100L).projectCode("SECRET100")
                .projectName("范围外项目").status("ENABLE").build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectById(100L)).thenReturn(project);
        when(accessRuleMapper.selectActiveRules(eq(100L), any()))
                .thenReturn(List.of(rule("USER", 99L, "VIEW")));
        ServiceException outsideScope = assertThrows(ServiceException.class,
                () -> service.assertProjectEditorOrOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), outsideScope.getCode());
        assertEquals("缺少项目【SECRET100 / 范围外项目】编辑权限，请联系项目管理员", outsideScope.getMessage());
        project.setStatus("DISABLE");
        ServiceException disabled = assertThrows(ServiceException.class,
                () -> service.assertProjectEditorOrOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), disabled.getCode());
        assertEquals("缺少该项目编辑权限，请联系项目管理员", disabled.getMessage());
    }

    @Test
    void projectCodeAdministratorCanMaintainMetadataWithoutGainingFormalEditOrOwner() {
        var project = DccProjectCodeDO.builder().id(100L).status("ENABLE").build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectById(100L)).thenReturn(project);
        when(permissionApi.hasAnyRoles(eq(99L), any(String[].class)))
                .thenAnswer(invocation -> java.util.Arrays.asList((String[]) invocation.getRawArguments()[1])
                        .contains("dcc_project_code_admin"));
        assertDoesNotThrow(() -> service.assertProjectMetadataEditable(99L, 100L));
        assertThrows(ServiceException.class, () -> service.assertProjectEditorOrOwner(99L, 100L));
        assertThrows(ServiceException.class, () -> service.assertProjectOwner(99L, 100L));

        project.setTenantId(2L);
        assertThrows(ServiceException.class, () -> service.assertProjectMetadataEditable(99L, 100L));
        project.setTenantId(1L);
        project.setStatus("DISABLE");
        assertThrows(ServiceException.class, () -> service.assertProjectMetadataEditable(99L, 100L));
        assertThrows(ServiceException.class, () -> service.assertProjectMetadataEditable(99L, 999L));
        project.setStatus("ENABLE");
        when(adminUserApi.getUser(99L)).thenReturn(new AdminUserRespDTO().setId(99L).setTenantId(1L).setStatus(1));
        assertThrows(ServiceException.class, () -> service.assertProjectMetadataEditable(99L, 100L));
    }

    @Test
    void metadataMaintenanceForOrdinaryUsersStillRequiresFormalEditOrOwner() {
        var project = DccProjectCodeDO.builder().id(100L).status("ENABLE").build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectById(100L)).thenReturn(project);
        for (String level : List.of("VIEW", "EDIT", "OWNER")) {
            when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of(rule("USER", 99L, level)));
            if ("VIEW".equals(level)) {
                assertThrows(ServiceException.class, () -> service.assertProjectMetadataEditable(99L, 100L));
            } else {
                assertDoesNotThrow(() -> service.assertProjectMetadataEditable(99L, 100L));
            }
        }
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings={"   ","\u00A0\uFEFF\u3000"})
    void initialOwnerGrantRequiresItsOwnNonblankChangeReason(String reason) {
        var project=DccProjectCodeDO.builder().id(100L).status("ENABLE").projectLeaderUserId(99L).build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectByIdForUpdate(100L)).thenReturn(project);
        var failure=assertThrows(ServiceException.class,()->service.initializeApprovedProjectLeaderOwner(100L,99L,reason));
        assertEquals(DCC_PROJECT_ACCESS_RULE_INVALID.getCode(),failure.getCode());
        verify(accessRuleMapper,never()).insert(any(DccProjectAccessRuleDO.class));
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullSource
    @org.junit.jupiter.params.provider.ValueSource(ints = {1})
    void disabledOrUnknownAccountStatusCannotUseProjectOwnerOrEditor(Integer status) {
        var user = new AdminUserRespDTO(); user.setId(99L); user.setTenantId(1L); user.setStatus(status);
        when(adminUserApi.getUser(99L)).thenReturn(user);
        lenient().when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class)))
                .thenReturn(List.of(rule("USER", 99L, "OWNER")));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectOwner(99L, 100L));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L, 100L));
        assertThrows(ServiceException.class, () -> service.assertProjectEditorOrOwner(99L, 100L));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"USER", "DEPT", "ROLE", "POSITION"})
    void replaceProjectAccessRules_invalidSubjectCannotReplaceExistingOwner(String subjectType) {
        authorizeAclManager();
        ServiceException invalidSubject = new ServiceException(400017, "授权主体不存在或已停用");
        switch (subjectType) {
            case "USER" -> lenient().doThrow(invalidSubject).when(adminUserApi).validateUserList(List.of(999999L));
            case "DEPT" -> lenient().doThrow(invalidSubject).when(deptApi).validateDeptList(List.of(999999L));
            case "ROLE" -> lenient().doThrow(invalidSubject).when(roleApi).validRoleList(List.of(999999L));
            case "POSITION" -> lenient().doThrow(invalidSubject).when(postApi).validPostList(List.of(999999L));
            default -> throw new AssertionError(subjectType);
        }

        ServiceException result = assertThrows(ServiceException.class,
                () -> service.replaceProjectAccessRules(100L, List.of(saveRule(subjectType, 999999L, "OWNER"))));

        org.junit.jupiter.api.Assertions.assertSame(invalidSubject, result);
        verify(accessRuleMapper, never()).deleteByProjectCodeId(any(Long.class));
        verify(accessRuleMapper, never()).insert(any(DccProjectAccessRuleDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"USER", "DEPT", "ROLE", "POSITION"})
    void replaceProjectAccessRules_validSubjectIsVerifiedBeforePersisting(String subjectType) {
        authorizeAclManager();
        service.replaceProjectAccessRules(100L, "USER".equals(subjectType)
                ? List.of(saveRule("USER", 99L, "OWNER"))
                : List.of(saveRule("USER", 99L, "OWNER"), saveRule(subjectType, 99L, "EDIT")));
        switch (subjectType) {
            case "USER" -> verify(adminUserApi).validateUserList(List.of(99L));
            case "DEPT" -> verify(deptApi).validateDeptList(List.of(99L));
            case "ROLE" -> verify(roleApi).validRoleList(List.of(99L));
            case "POSITION" -> verify(postApi).validPostList(List.of(99L));
            default -> throw new AssertionError(subjectType);
        }
        verify(accessRuleMapper, times("USER".equals(subjectType) ? 1 : 2)).insert(any(DccProjectAccessRuleDO.class));
    }

    @Test
    void getProjectAccessRules_returnsFormalRulesForProject() {
        authorizeAclManager();
        when(accessRuleMapper.selectListByProjectCodeId(100L))
                .thenReturn(List.of(rule("USER", 99L, "OWNER")));

        List<DccProjectAccessRuleDO> rules = service.getProjectAccessRules(100L);

        assertEquals(1, rules.size());
        assertEquals("OWNER", rules.get(0).getAccessLevel());
        verify(accessRuleMapper).selectListByProjectCodeId(100L);
    }

    @Test
    void replaceProjectAccessRules_requiresActiveOwnerAndPersistsFormalRules() {
        authorizeAclManager();
        List<DccProjectAccessRuleSaveReqVO> rules = List.of(
                saveRule("USER", 99L, "OWNER"),
                saveRule("USER", 100L, "EDIT"));

        List<DccProjectAccessRuleDO> result = service.replaceProjectAccessRules(100L, rules);

        ArgumentCaptor<DccProjectAccessRuleDO> captor = ArgumentCaptor.forClass(DccProjectAccessRuleDO.class);
        verify(accessRuleMapper).deleteByProjectCodeId(100L);
        verify(accessRuleMapper, times(2)).insert(captor.capture());
        assertEquals(2, result.size());
        assertEquals("OWNER", captor.getAllValues().get(0).getAccessLevel());
        assertEquals("EDIT", captor.getAllValues().get(1).getAccessLevel());
        assertEquals(100L, captor.getAllValues().get(0).getDccProjectCodeId());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"USER,OWNER,EDIT", "USER,EDIT,VIEW", "USER,VIEW,VIEW",
            "DEPT,OWNER,VIEW", "ROLE,OWNER,EDIT", "POSITION,EDIT,VIEW"})
    void duplicateActiveSubjectIsRejectedBeforeDeletingExistingRules(String type, String first, String second) {
        authorizeAclManager();
        ServiceException error = assertThrows(ServiceException.class, () -> service.replaceProjectAccessRules(100L,
                List.of(saveRule(type, 99L, first), saveRule(" " + type.toLowerCase() + " ", 99L, second))));
        assertEquals(DCC_PROJECT_ACCESS_SUBJECT_DUPLICATE.getCode(), error.getCode());
        verify(accessRuleMapper, never()).deleteByProjectCodeId(any(Long.class));
        verify(accessRuleMapper, never()).insert(any(DccProjectAccessRuleDO.class));
    }

    @Test
    void inactiveRulesAndDifferentSubjectTypesDoNotConflict() {
        authorizeAclManager();
        var inactive = saveRule("USER", 99L, "VIEW");
        inactive.setActive(false);
        var result = service.replaceProjectAccessRules(100L, List.of(
                saveRule("USER", 99L, "OWNER"), inactive, saveRule("ROLE", 99L, "EDIT")));
        assertEquals(3, result.size());
        verify(accessRuleMapper, times(3)).insert(any(DccProjectAccessRuleDO.class));
    }

    @Test
    void replaceProjectAccessRules_rejectsRulesWithoutActiveOwner() {
        authorizeAclManager();

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.replaceProjectAccessRules(100L, List.of(saveRule("USER", 100L, "EDIT"))));

        assertEquals(DCC_PROJECT_ACCESS_RULE_INVALID.getCode(), error.getCode());
        verify(accessRuleMapper, never()).deleteByProjectCodeId(any(Long.class));
        verify(accessRuleMapper, never()).insert(any(DccProjectAccessRuleDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings = {"  ", " 项目授权 "})
    void replaceProjectAccessRules_acceptsOptionalChangeReason(String reason) {
        authorizeAclManager();
        DccProjectAccessRuleSaveReqVO ownerRule = saveRule("USER", 99L, "OWNER");
        ownerRule.setChangeReason(reason);
        DccProjectAccessRuleSaveReqVO viewerRule = saveRule("USER", 100L, "VIEW");
        viewerRule.setChangeReason(reason);

        try (var validatorFactory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertEquals(Set.of(), validatorFactory.getValidator().validate(viewerRule));
        }
        var saved = service.replaceProjectAccessRules(100L, List.of(ownerRule, viewerRule));

        String expected = reason == null ? null : reason.trim();
        assertEquals(expected, saved.get(0).getChangeReason());
        assertEquals(expected, saved.get(1).getChangeReason());
        ArgumentCaptor<DccProjectAccessRuleDO> captor = ArgumentCaptor.forClass(DccProjectAccessRuleDO.class);
        verify(accessRuleMapper).deleteByProjectCodeId(100L);
        verify(accessRuleMapper, times(2)).insert(captor.capture());
        assertEquals(expected, captor.getAllValues().get(1).getChangeReason());
    }

    @Test
    void assertProjectOwner_userOwnerRuleAllowsAccess() {
        when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class)))
                .thenReturn(List.of(rule("USER", 99L, "OWNER")));

        assertDoesNotThrow(() -> service.assertProjectOwner(99L, 100L));
    }

    @Test
    void assertProjectOwner_noAuthoritativeRuleDeniesCorrectionAssignee() {
        when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class))).thenReturn(List.of());

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.assertProjectOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), error.getCode());
    }

    @Test
    void assertProjectOwner_editRuleDoesNotGrantOwnerAccess() {
        when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class)))
                .thenReturn(List.of(rule("USER", 99L, "EDIT")));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.assertProjectOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), error.getCode());
    }

    @Test
    void assertProjectEditorOrOwner_acceptsEditAndOwnerButRejectsView() {
        when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of(rule("USER", 99L, "EDIT")));
        assertDoesNotThrow(() -> service.assertProjectEditorOrOwner(99L, 100L));

        when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of(rule("USER", 99L, "OWNER")));
        assertDoesNotThrow(() -> service.assertProjectEditorOrOwner(99L, 100L));

        when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of(rule("USER", 99L, "VIEW")));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.assertProjectEditorOrOwner(99L, 100L));
        assertEquals(DCC_PROJECT_ACCESS_DENIED.getCode(), ex.getCode());
    }

    @Test
    void assertProjectOwner_roleAndPositionSubjectsAreResolved() {
        when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class)))
                .thenReturn(List.of(rule("ROLE", 40L, "OWNER")));
        assertDoesNotThrow(() -> service.assertProjectOwner(99L, 100L));

        when(accessRuleMapper.selectActiveRules(eq(100L), any(LocalDateTime.class)))
                .thenReturn(List.of(rule("POSITION", 30L, "OWNER")));
        assertDoesNotThrow(() -> service.assertProjectOwner(99L, 100L));
    }

    @Test
    void independentLibraryRoleDoesNotGrantAccessToAnotherProject() {
        var library = DccProjectCodeDO.builder().id(200L).libraryScope("QMS").status("ENABLE").build();
        library.setTenantId(1L);
        when(projectCodeMapper.selectById(200L)).thenReturn(library);
        when(permissionApi.hasAnyPermissions(99L,"dcc:library:qms:edit")).thenReturn(true);
        when(accessRuleMapper.selectActiveRules(eq(100L), any())).thenReturn(List.of());
        org.junit.jupiter.api.Assertions.assertTrue(service.hasProjectEditorOrOwner(99L,200L));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,100L));
    }

    @Test
    void libraryRulesCannotBeReadThroughLegacyProjectEndpointWithoutSuperAdmin() {
        var library = DccProjectCodeDO.builder().id(200L).libraryScope("QMS").status("ENABLE").build();
        library.setTenantId(1L);
        when(projectCodeMapper.selectById(200L)).thenReturn(library);
        try (var login = org.mockito.Mockito.mockStatic(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.class)) {
            login.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            assertThrows(ServiceException.class, () -> service.getProjectAccessRules(200L));
            verify(accessRuleMapper, never()).selectListByProjectCodeId(200L);
            when(permissionApi.hasAnyRoles(99L,"super_admin","tenant_admin")).thenReturn(true);
            when(accessRuleMapper.selectListByProjectCodeId(200L)).thenReturn(List.of(rule("USER",99L,"VIEW")));
            assertEquals(1,service.getProjectAccessRules(200L).size());
        }
    }

    @Test
    void libraryAclWritesAreRetiredEvenForSuperAdministrator() {
        var library = DccProjectCodeDO.builder().id(200L).libraryScope("QMS").status("ENABLE").build();
        library.setTenantId(1L);
        when(projectCodeMapper.selectById(200L)).thenReturn(library);
        assertThrows(ServiceException.class, () -> service.replaceProjectAccessRules(200L,List.of(saveRule("USER",99L,"VIEW"))));
        assertThrows(ServiceException.class, () -> service.replaceProjectAccessRules(200L,List.of()));
        verify(accessRuleMapper,never()).deleteByProjectCodeId(any(Long.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"QMS,dcc:library:qms:view,dcc:library:qms:edit", "GENERAL,dcc:library:general:view,dcc:library:general:edit"})
    void libraryViewEditRevocationAndTenantBoundaries(String scope, String view, String edit) {
        when(permissionApi.hasAnyPermissions(99L,view,edit)).thenReturn(false);
        when(permissionApi.hasAnyPermissions(99L,edit)).thenReturn(false);
        var library = DccProjectCodeDO.builder().id(200L).libraryScope(scope).status("ENABLE").build();
        library.setTenantId(1L);
        when(projectCodeMapper.selectById(200L)).thenReturn(library);
        var staleRule = rule("USER",99L,"EDIT"); staleRule.setDccProjectCodeId(200L);
        when(accessRuleMapper.selectActiveReaderRules(eq(1L),any())).thenReturn(List.of(staleRule));
        when(projectCodeMapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(library));
        assertThrows(ServiceException.class, () -> service.assertProjectViewerOrAbove(99L,200L));
        assertEquals(List.of(),service.listReadableProjectIds(99L));
        when(permissionApi.hasAnyPermissions(99L,view,edit)).thenReturn(true);
        assertDoesNotThrow(() -> service.assertProjectViewerOrAbove(99L,200L));
        assertEquals(List.of(200L),service.listReadableProjectIds(99L));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,200L));
        when(permissionApi.hasAnyPermissions(99L,edit)).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertTrue(service.hasProjectEditorOrOwner(99L,200L));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectOwner(99L,200L));
        when(permissionApi.hasAnyPermissions(99L,view,edit)).thenReturn(false);
        when(permissionApi.hasAnyPermissions(99L,edit)).thenReturn(false);
        assertEquals(List.of(),service.listReadableProjectIds(99L));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,200L));
        when(permissionApi.hasAnyPermissions(99L,edit)).thenReturn(true);
        org.junit.jupiter.api.Assertions.assertTrue(service.hasProjectEditorOrOwner(99L,200L));
        library.setTenantId(2L);
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,200L));
        assertEquals(List.of(),service.listReadableProjectIds(99L));
        library.setTenantId(1L); library.setStatus("DISABLE");
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,200L));
        assertEquals(List.of(),service.listReadableProjectIds(99L));
        library.setStatus("ENABLE");
        when(adminUserApi.getUser(99L)).thenReturn(new AdminUserRespDTO().setId(99L).setTenantId(1L).setStatus(1));
        org.junit.jupiter.api.Assertions.assertFalse(service.hasProjectEditorOrOwner(99L,200L));
        assertThrows(ServiceException.class, () -> service.listReadableProjectIds(99L));
        verify(accessRuleMapper,never()).selectActiveRules(eq(200L),any());
    }

    @Test
    void ownerMustBeOnePermanentEnabledTenantUser() {
        authorizeAclManager();
        var timed = saveRule("USER", 99L, "OWNER"); timed.setExpireTime(LocalDateTime.now().plusDays(1));
        var inactive = saveRule("USER", 99L, "OWNER"); inactive.setActive(false);
        for (var invalid : List.of(List.of(saveRule("DEPT", 99L, "OWNER")),
                List.of(saveRule("USER", 99L, "OWNER"), saveRule("USER", 100L, "OWNER")),
                List.of(timed), List.of(inactive))) {
            assertThrows(ServiceException.class, () -> service.replaceProjectAccessRules(100L, invalid));
        }
        when(adminUserApi.getUser(99L)).thenReturn(new AdminUserRespDTO().setId(99L).setStatus(0).setTenantId(2L));
        assertThrows(ServiceException.class, () -> service.replaceProjectAccessRules(100L, List.of(saveRule("USER", 99L, "OWNER"))));
        verify(accessRuleMapper, never()).deleteByProjectCodeId(any(Long.class));
    }

    @Test
    void configurationReplacesOldOwnerAndPromotesSelectedEditorWhileKeepingOtherGrants() {
        authorizeAclManager();
        when(accessRuleMapper.selectListByProjectCodeId(100L)).thenReturn(List.of(
                rule("USER", 7L, "OWNER"), rule("USER", 99L, "EDIT"), rule("USER", 8L, "VIEW")));
        service.synchronizeProjectLeaderOwner(100L, 99L, "更换负责人");
        var saved = ArgumentCaptor.forClass(DccProjectAccessRuleDO.class);
        verify(accessRuleMapper, times(2)).insert(saved.capture());
        assertEquals(List.of("VIEW", "OWNER"), saved.getAllValues().stream().map(DccProjectAccessRuleDO::getAccessLevel).toList());
        assertEquals(List.of(8L, 99L), saved.getAllValues().stream().map(DccProjectAccessRuleDO::getSubjectId).toList());
        verify(projectCodeMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    private void authorizeAclManager() {
        var project = DccProjectCodeDO.builder().id(100L).status("ENABLE").build();
        project.setTenantId(1L);
        when(projectCodeMapper.selectById(100L)).thenReturn(project);
        lenient().when(projectCodeMapper.selectByIdForUpdate(100L)).thenReturn(project);
        lenient().when(projectCodeMapper.update(isNull(), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        lenient().when(accessRuleMapper.insert(any(DccProjectAccessRuleDO.class))).thenReturn(1);
        when(permissionApi.hasAnyRoles(eq(99L), any(String[].class)))
                .thenAnswer(invocation -> java.util.Arrays.asList((String[]) invocation.getRawArguments()[1])
                        .contains("dcc_project_code_admin"));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        new cn.iocoder.yudao.framework.security.core.LoginUser().setId(99L), null, List.of()));
    }

    private static DccProjectAccessRuleDO rule(String subjectType, Long subjectId, String accessLevel) {
        DccProjectAccessRuleDO rule = new DccProjectAccessRuleDO();
        rule.setTenantId(1L);
        rule.setDccProjectCodeId(100L);
        rule.setSubjectType(subjectType);
        rule.setSubjectId(subjectId);
        rule.setAccessLevel(accessLevel);
        rule.setActive(true);
        return rule;
    }

    private static DccProjectAccessRuleSaveReqVO saveRule(String subjectType, Long subjectId, String accessLevel) {
        DccProjectAccessRuleSaveReqVO rule = new DccProjectAccessRuleSaveReqVO();
        rule.setSubjectType(subjectType);
        rule.setSubjectId(subjectId);
        rule.setAccessLevel(accessLevel);
        rule.setActive(true);
        rule.setChangeReason("DCC-STATIC-001 regression");
        return rule;
    }
}
