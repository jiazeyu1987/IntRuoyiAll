package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DccQmsFolderDownloadGrantServiceTest {
    @Mock private DccQmsFolderDownloadGrantMapper mapper;
    @Mock private PermissionApi permissionApi;
    @InjectMocks private DccQmsFolderDownloadGrantService service;

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
    }

    private MockedStatic<SecurityFrameworkUtils> manager() {
        TenantContextHolder.setTenantId(42L);
        MockedStatic<SecurityFrameworkUtils> login = mockStatic(SecurityFrameworkUtils.class);
        login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(7L);
        when(mapper.validUser(42L, 7L)).thenReturn(7L);
        when(permissionApi.hasAnyRoles(7L, "doc_control")).thenReturn(true);
        return login;
    }

    private Folder selected(Long parent) {
        Folder folder = new Folder(9L, 3L, parent, "选中文件夹");
        when(mapper.lockFolder(42L, 9L)).thenReturn(folder);
        return folder;
    }

    @Test
    void scopesRootsToCurrentTenant() {
        TenantContextHolder.setTenantId(42L);
        when(mapper.roots(42L, 7L)).thenReturn(Set.of(9L));
        assertEquals(Set.of(9L), service.getGrantedRootIds(7L));
        verify(mapper).roots(42L, 7L);
    }

    @Test
    void anonymousNeverGetsRoots() {
        TenantContextHolder.setTenantId(42L);
        assertTrue(service.getGrantedRootIds(null).isEmpty());
        verifyNoInteractions(mapper);
    }

    @Test
    void ignoredTenantCannotReadGrants() {
        TenantContextHolder.setTenantId(42L);
        TenantContextHolder.setIgnore(true);
        assertThrows(ServiceException.class, () -> service.getGrantedRootIds(7L));
        verifyNoInteractions(mapper);
    }

    @Test
    void missingTenantCannotReadGrants() {
        assertThrows(RuntimeException.class, () -> service.getGrantedRootIds(7L));
        verifyNoInteractions(mapper);
    }

    @Test
    void rejectsNonDocControlBeforeReadingFolder() {
        TenantContextHolder.setTenantId(42L);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(7L);
            when(mapper.validUser(42L, 7L)).thenReturn(7L);
            when(permissionApi.hasAnyRoles(7L, "doc_control")).thenReturn(false);
            assertThrows(ServiceException.class, () -> service.get(9L));
            verify(mapper, never()).lockFolder(any(), any());
        }
    }

    @Test
    void rejectsForeignDepartmentWithoutDeletingExistingGrants() {
        try (var login = manager()) {
            Folder folder = selected(0L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder));
            when(mapper.validDepartments(42L, Set.of(88L))).thenReturn(Set.of());
            assertThrows(ServiceException.class, () -> service.save(9L, List.of(88L), List.of()));
            verify(mapper, never()).clear(any(), any());
        }
    }

    @Test
    void emptyListsRevokeOnlySelectedFolder() {
        try (var login = manager()) {
            Folder folder = selected(0L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder));
            service.save(9L, List.of(), List.of());
            verify(mapper).clear(42L, 9L);
            verify(mapper, never()).addAll(any(), any(), any(), any());
        }
    }

    @Test
    void batchWritesValidatedUniqueSubjectsWithActor() {
        try (var login = manager()) {
            Folder folder = selected(0L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder));
            when(mapper.validDepartments(42L, Set.of(8L))).thenReturn(Set.of(8L));
            when(mapper.validUsers(42L, Set.of(10L))).thenReturn(Set.of(10L));
            service.save(9L, List.of(8L, 8L), List.of(10L));
            verify(mapper).addAll(42L, 9L, 7L,
                    List.of(new Subject("DEPT", 8L), new Subject("USER", 10L)));
        }
    }

    @Test
    void rejectsCrossProjectAncestryBeforeAnyWrite() {
        try (var login = manager()) {
            Folder folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder,
                    new Folder(11L, 4L, 0L, "其他项目")));
            assertThrows(ServiceException.class, () -> service.save(9L, List.of(), List.of()));
            verify(mapper, never()).clear(any(), any());
        }
    }

    @Test
    void rejectsDirectoryCycleBeforeAnyWrite() {
        try (var login = manager()) {
            Folder folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder,
                    new Folder(11L, 3L, 9L, "循环父级")));
            assertThrows(ServiceException.class, () -> service.save(9L, List.of(), List.of()));
            verify(mapper, never()).clear(any(), any());
        }
    }

    @Test
    void separatesDirectAndInheritedGrantsWithSingleBatchRead() {
        try (var login = manager()) {
            Folder folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder,
                    new Folder(11L, 3L, 0L, "父级")));
            LocalDateTime time = LocalDateTime.of(2026, 12, 21, 12, 0);
            when(mapper.grants(42L, 3L)).thenReturn(List.of(
                    new Grant(9L, "USER", 12L, 7L, time),
                    new Grant(11L, "DEPT", 8L, 7L, time)));
            var view = service.get(9L);
            assertEquals(List.of("12"), view.userIds());
            assertEquals(List.of(), view.deptIds());
            assertEquals("11", view.inheritedFrom().get(0).folderId());
            assertEquals(List.of("8"), view.inheritedFrom().get(0).deptIds());
            assertEquals("7", view.grantAudit().get(0).grantedBy());
            verify(mapper, times(1)).folders(42L, 3L);
            verify(mapper, times(1)).grants(42L, 3L);
        }
    }
}
