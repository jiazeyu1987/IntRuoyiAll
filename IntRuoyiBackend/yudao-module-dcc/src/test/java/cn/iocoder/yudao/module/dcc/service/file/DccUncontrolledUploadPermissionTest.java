package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryPermissionRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryPermissionRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Set;
import static cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccUncontrolledUploadPermissionTest {
    DccControlledFileCategoryPermissionSupport permissions;
    DccProjectAccessService projects;
    PermissionApi functions;
    DccFileCategoryPermissionRuleDO rule;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        permissions = new DccControlledFileCategoryPermissionSupport();
        projects = mock(DccProjectAccessService.class);
        functions = mock(PermissionApi.class);
        var users = mock(AdminUserApi.class);
        var rules = mock(DccFileCategoryPermissionRuleMapper.class);
        rule = DccFileCategoryPermissionRuleDO.builder().categoryId(100L).subjectType("USER")
                .subjectId(99L).actionType("EDIT").active(true).build();
        when(users.getUser(99L)).thenReturn(new AdminUserRespDTO().setId(99L).setTenantId(1L).setStatus(0));
        when(rules.selectList(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq(100L)))
                .thenAnswer(call -> List.of(rule));
        when(rules.selectList()).thenAnswer(call -> List.of(rule));
        when(functions.hasAnyPermissions(eq(99L), any(String[].class))).thenAnswer(call ->
                java.util.Arrays.asList((String[]) call.getRawArguments()[1]).contains("dcc:controlled-file:submit"));
        when(projects.hasProjectEditorOrOwner(99L, 7L)).thenReturn(true);
        when(projects.listReadableProjectIds(99L)).thenReturn(List.of(7L));
        ReflectionTestUtils.setField(permissions, "projectMapper", mock(DccProjectCodeMapper.class));
        ReflectionTestUtils.setField(permissions, "permissionRuleMapper", rules);
        ReflectionTestUtils.setField(permissions, "adminUserApi", users);
        ReflectionTestUtils.setField(permissions, "permissionApi", functions);
        ReflectionTestUtils.setField(permissions, "projectAccessService", projects);
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    DccControlledFileDO file() {
        var file = DccControlledFileDO.builder().id(10L).dccProjectCodeId(7L).categoryId(100L)
                .requesterId(99L).changeType("NEW").status("WORKING").build();
        file.setTenantId(1L); return file;
    }

    @Test void uploadRoleCanUploadOwnNewApplicationWithoutOtherEditingPowers() {
        assertTrue(permissions.hasUploadProjectCategory(99L, 7L, 100L));
        assertTrue(permissions.hasFilePermission(file(), 99L, UPLOAD));
        assertEquals(Set.of(100L), permissions.uploadableCategoryIds(99L));
        assertTrue(permissions.editableCategoryIds(99L).isEmpty());
        for (var action : List.of(EDIT, DOWNLOAD, PRINT, DISTRIBUTE, OBSOLETE))
            assertFalse(permissions.hasFilePermission(file(), 99L, action), action.name());
    }

    @Test void projectAndExactTypeAreBothRequired() {
        assertFalse(permissions.hasUploadProjectCategory(99L, 8L, 100L));
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 101L));
        when(projects.hasProjectEditorOrOwner(99L, 7L)).thenReturn(false);
        assertFalse(permissions.hasFilePermission(file(), 99L, UPLOAD));
    }

    @Test void typeViewOrInactiveEditCannotUpload() {
        rule.setActionType("VIEW");
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 100L));
        rule.setActionType("EDIT"); rule.setActive(false);
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 100L));
    }

    @Test void uploadOnlyRoleAlsoNeedsExactTypeForLibraryUploads() {
        permissions = spy(permissions);
        doReturn(true).when(permissions).isLibrary(7L);
        assertTrue(permissions.hasUploadProjectCategory(99L, 7L, 100L));
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 101L));
        var file = file();
        assertTrue(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setCategoryId(101L);
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setCategoryId(100L); file.setRequesterId(98L);
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setRequesterId(99L); file.setStatus("ACTIVE");
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        rule.setActionType("VIEW");
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 100L));
    }

    @Test void functionPermissionIsRequiredEvenWithProjectAndType() {
        reset(functions);
        assertFalse(permissions.hasUploadProjectCategory(99L, 7L, 100L));
        assertTrue(permissions.uploadableCategoryIds(99L).isEmpty());
    }

    @Test void uploadQualificationCannotManageOtherApplicantsOrControlledRevisions() {
        var file = file(); file.setRequesterId(98L);
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setRequesterId(99L); file.setChangeType("REVISION");
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setChangeType("NEW"); file.setStatus("ACTIVE");
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
        file.setStatus("WORKING"); file.setControlledTime(java.time.LocalDateTime.now());
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
    }

    @Test void controlledBrowseUsesTheSameAuthorizedProjectAndType() {
        var file = file(); file.setStatus("ACTIVE");
        assertTrue(permissions.hasFilePermission(file, 99L, VIEW));
        file.setCategoryId(101L);
        assertFalse(permissions.hasFilePermission(file, 99L, VIEW));
        file.setCategoryId(100L); file.setDccProjectCodeId(8L);
        assertFalse(permissions.hasFilePermission(file, 99L, VIEW));
        file.setDccProjectCodeId(7L); file.setTenantId(2L);
        assertFalse(permissions.hasFilePermission(file, 99L, UPLOAD));
    }
}
