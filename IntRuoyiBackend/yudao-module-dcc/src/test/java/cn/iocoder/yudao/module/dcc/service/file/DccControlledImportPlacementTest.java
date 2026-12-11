package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSubmitReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.category.DccFileCategoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.directory.DccFileDirectoryDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.directory.DccFileDirectoryMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.service.category.DccFileTypeTaxonomyAdminService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccProjectFilePlacementService;
import org.junit.jupiter.api.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_IMPORT_CATEGORY_EDIT_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED;
import static cn.iocoder.yudao.module.dcc.service.file.DccLibraryUploadPermissionFixture.wire;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real placement + storage selection; persistence ports remain isolated from the application database. */
class DccControlledImportPlacementTest {
    DccPublicUploadPlacementService placement;
    DccControlledFileImportPermissionSupport importPermission;
    DccControlledFileEditPermissionSupport editPermission;
    DccProjectFilePlacementService bindings;
    DccControlledFileMapper files;
    DccControlledFileSubmitReqVO request;
    AtomicBoolean created;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        placement=new DccPublicUploadPlacementService();
        var storage=new DccProjectFolderStorageService();
        importPermission=mock(DccControlledFileImportPermissionSupport.class);
        editPermission=mock(DccControlledFileEditPermissionSupport.class);
        doThrow(exception(CONTROLLED_FILE_ACCESS_DENIED)).when(editPermission).assertUploadProjectCategory(88L,10L,20L,30L);
        var projects=mock(DccProjectCodeMapper.class);var folders=mock(DccProjectFolderMapper.class);
        var project=DccProjectCodeDO.builder().id(10L).status("ENABLE").build();project.setTenantId(1L);
        var folder=new DccProjectFolderDO();folder.setId(11L);folder.setTenantId(1L);
        folder.setProjectCodeId(10L);folder.setActive(true);
        when(projects.selectByIdForUpdate(10L)).thenReturn(project);
        when(folders.selectOne(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(folder);
        var mappings=mock(DccProjectFolderStorageMappingMapper.class);var directories=mock(DccFileDirectoryMapper.class);
        var taxonomy=mock(DccFileTypeTaxonomyAdminService.class);
        when(taxonomy.resolveActiveCategoryId(30L)).thenReturn(20L);
        when(mappings.lockCurrentCategory(1L,20L)).thenReturn(DccFileCategoryDO.builder().id(20L).active(true).fileTypeTaxonomyId(30L).build());
        when(mappings.lockConfiguredBases(1L,20L)).thenReturn(List.of(2L));
        var mapping=new DccProjectFolderStorageMappingDO();mapping.setId(1L);mapping.setTenantId(1L);
        mapping.setProjectCodeId(10L);mapping.setProjectFolderId(11L);mapping.setCategoryId(20L);
        mapping.setBaseDirectoryId(2L);mapping.setStorageDirectoryId(3L);
        when(mappings.lockMapping(1L,11L,20L)).thenReturn(mapping);
        when(directories.selectTenantForUpdate(1L,2L)).thenReturn(DccFileDirectoryDO.builder().id(2L).active(true).build());
        when(directories.selectTenantForUpdate(1L,3L)).thenReturn(DccFileDirectoryDO.builder().id(3L).parentId(2L).active(true).build());
        wire(storage,"mappings",mappings,"directories",directories,"taxonomy",taxonomy,
                "editPermission",editPermission,"importPermission",importPermission);
        bindings=mock(DccProjectFilePlacementService.class);files=mock(DccControlledFileMapper.class);
        wire(placement,"storage",storage,"projects",projects,"folders",folders,"files",files,
                "access",mock(DccProjectAccessService.class),"placements",bindings);
        when(files.selectById(101L)).thenReturn(DccControlledFileDO.builder().id(101L).tenantId(1L)
                .dccProjectCodeId(10L).categoryId(20L).directoryId(3L).build());
        request=new DccControlledFileSubmitReqVO();request.setDccProjectCodeId(10L);request.setProjectFolderId(11L);
        request.setCategoryId(20L);request.setFileTypeTaxonomyId(30L);request.setChangeType("NEW");request.setProcessType("CONTROLLED_FILE");
        created=new AtomicBoolean();
    }
    @AfterEach void clear() {TenantContextHolder.clear();}

    @Test void controlledImportUsesItsOwnAuthorizationThroughStorageAndExactFolderBinding() {
        long id=placement.createControlledImport(88L,request,context->{
            assertEquals(3L,context.storageDirectoryId);created.set(true);return 101L;
        });
        assertEquals(101L,id);assertTrue(created.get());
        verify(importPermission).assertProjectCategory(88L,10L,20L);
        verifyNoInteractions(editPermission);
        verify(bindings).bindDerived(eq(88L),eq(10L),eq(11L),eq(101L),eq(3L),eq(""),any());
    }
    @Test void ordinaryFileCreationStillRequiresIndependentEditBeforeCreatingAnything() {
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                ()->placement.create(88L,request,context->{created.set(true);return 101L;}));
        assertFalse(created.get());verifyNoInteractions(importPermission,files,bindings);
    }
    @Test void revokedImportScopeIsRecheckedByStorageBeforeFileCreation() {
        doThrow(exception(CONTROLLED_IMPORT_CATEGORY_EDIT_REQUIRED)).when(importPermission).assertProjectCategory(88L,10L,20L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                ()->placement.createControlledImport(88L,request,context->{created.set(true);return 101L;}));
        assertFalse(created.get());verifyNoInteractions(files,bindings,editPermission);
    }
}
