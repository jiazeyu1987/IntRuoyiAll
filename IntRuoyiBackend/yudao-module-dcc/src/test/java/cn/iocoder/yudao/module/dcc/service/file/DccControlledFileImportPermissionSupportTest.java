package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryPermissionRuleDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.category.DccFileCategoryPermissionRuleMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.dcc.service.file.DccLibraryUploadPermissionFixture.wire;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccControlledFileImportPermissionSupportTest {
    private DccControlledFileImportPermissionSupport imports;
    private DccControlledFileCategoryPermissionSupport categories;
    private PermissionApi permissions;
    private AdminUserApi users;
    private DccProjectAccessService access;
    private DccProjectCodeDO project;
    private DccFileCategoryPermissionRuleDO rule;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        imports=new DccControlledFileImportPermissionSupport();
        categories=new DccControlledFileCategoryPermissionSupport();
        permissions=mock(PermissionApi.class);users=mock(AdminUserApi.class);
        access=mock(DccProjectAccessService.class);
        var projects=mock(DccProjectCodeMapper.class);
        project=DccProjectCodeDO.builder().id(10L).status("ENABLE").build();
        project.setTenantId(1L);
        when(projects.selectById(10L)).thenReturn(project);
        when(users.getUser(88L)).thenReturn(new AdminUserRespDTO().setId(88L).setTenantId(1L).setStatus(0));
        when(permissions.hasAnyPermissions(88L,"dcc:controlled-file:import")).thenReturn(true);
        when(access.hasProjectEditorOrOwner(88L,10L)).thenReturn(true);
        when(access.listReadableProjectIds(88L)).thenReturn(List.of(10L));
        var rules=mock(DccFileCategoryPermissionRuleMapper.class);
        rule=DccFileCategoryPermissionRuleDO.builder().categoryId(20L).actionType("EDIT")
                .subjectType("USER").subjectId(88L).active(true).build();
        when(rules.selectList()).thenAnswer(call->List.of(rule));
        when(rules.selectList(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class),eq(20L)))
                .thenAnswer(call->List.of(rule));
        wire(categories,"permissionApi",permissions,"adminUserApi",users,"projectAccessService",access,
                "projectMapper",projects,"permissionRuleMapper",rules);
        wire(imports,"permissions",permissions,"users",users,"projectAccess",access,
                "projects",projects,"categoryAccess",categories);
    }
    @AfterEach void clear() {TenantContextHolder.clear();}

    @Test void importerNeedsNeitherFixedRoleNorIndependentEditAndCannotPerformOtherWrites() {
        assertDoesNotThrow(()->imports.assertProjectCategory(88L,10L,20L));
        assertTrue(categories.editableCategoryIds(88L).isEmpty());
        var file=DccControlledFileDO.builder().id(1L).tenantId(1L).dccProjectCodeId(10L)
                .categoryId(20L).status("ACTIVE").build();
        assertTrue(categories.hasFilePermission(file,88L,DccFileCategoryPermissionActionEnum.VIEW));
        for(var action:List.of(DccFileCategoryPermissionActionEnum.EDIT,DccFileCategoryPermissionActionEnum.UPLOAD,
                DccFileCategoryPermissionActionEnum.DISTRIBUTE,DccFileCategoryPermissionActionEnum.PRINT,
                DccFileCategoryPermissionActionEnum.OBSOLETE,DccFileCategoryPermissionActionEnum.DOWNLOAD))
            assertFalse(categories.hasFilePermission(file,88L,action),action.name());
        file.setStatus("WORKING");
        assertFalse(categories.hasFilePermission(file,88L,DccFileCategoryPermissionActionEnum.VIEW));
        verify(permissions,never()).hasAnyRoles(anyLong(),any(String[].class));
    }

    @Test void missingFunctionPermissionIsRejectedEvenWithBothScopeGrants() {
        when(permissions.hasAnyPermissions(88L,"dcc:controlled-file:import")).thenReturn(false);
        assertEquals(CONTROLLED_IMPORT_PERMISSION_REQUIRED.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
    }
    @Test void projectViewerCannotImportOrUseImportScopeToRead() {
        when(access.hasProjectEditorOrOwner(88L,10L)).thenReturn(false);
        assertEquals(CONTROLLED_IMPORT_PROJECT_EDIT_REQUIRED.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
        var file=DccControlledFileDO.builder().tenantId(1L).dccProjectCodeId(10L).categoryId(20L).status("ACTIVE").build();
        assertFalse(categories.hasFilePermission(file,88L,DccFileCategoryPermissionActionEnum.VIEW));
    }
    @Test void categoryViewInactiveAndOtherCategoryGrantsCannotImport() {
        rule.setActionType("VIEW");
        assertCategoryDenied();
        rule.setActionType("EDIT");rule.setActive(false);
        assertCategoryDenied();
        rule.setActive(true);rule.setCategoryId(21L);
        assertCategoryDenied();
    }
    private void assertCategoryDenied() {
        assertEquals(CONTROLLED_IMPORT_CATEGORY_EDIT_REQUIRED.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
    }
    @Test void disabledForeignAndMissingAccountsFailBeforeScopeChecks() {
        for(var user:List.of(new AdminUserRespDTO().setId(88L).setTenantId(1L).setStatus(1),
                new AdminUserRespDTO().setId(88L).setTenantId(2L).setStatus(0))) {
            when(users.getUser(88L)).thenReturn(user);
            assertEquals(CONTROLLED_IMPORT_PERMISSION_REQUIRED.getCode(),
                    assertThrows(ServiceException.class,()->imports.requireImporter(88L)).getCode());
        }
        assertThrows(ServiceException.class,()->imports.requireImporter(null));
        verifyNoInteractions(access);
    }
    @Test void disabledAndForeignProjectsAreRejected() {
        project.setStatus("DISABLE");
        assertEquals(CONTROLLED_IMPORT_PROJECT_UNAVAILABLE.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
        project.setStatus("ENABLE");project.setTenantId(2L);
        assertEquals(CONTROLLED_IMPORT_PROJECT_UNAVAILABLE.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
    }
    @ParameterizedTest @ValueSource(strings={"QMS","GENERAL"})
    void librariesUseTheirOwnEditAuthorizationInsteadOfProjectCategoryGrants(String scope) {
        project.setLibraryScope(scope);rule.setActive(false);
        assertDoesNotThrow(()->imports.assertProjectCategory(88L,10L,20L));
        when(access.hasProjectEditorOrOwner(88L,10L)).thenReturn(false);
        assertEquals(CONTROLLED_IMPORT_PROJECT_EDIT_REQUIRED.getCode(),
                assertThrows(ServiceException.class,()->imports.assertProjectCategory(88L,10L,20L)).getCode());
    }
}
