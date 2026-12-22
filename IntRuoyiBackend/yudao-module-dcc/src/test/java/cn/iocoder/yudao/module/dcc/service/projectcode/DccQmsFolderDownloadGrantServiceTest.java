package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.service.dept.DeptSupervisorService;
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
    @Mock private DccProjectAccessService projectAccess;
    @Mock private DeptSupervisorService supervisors;
    @InjectMocks private DccQmsFolderDownloadGrantService service;

    @AfterEach
    void clear() {
        TenantContextHolder.clear();
    }

    private Member user(long id, long dept) {
        return new Member(id, "user"+id, "同名", dept, 0, 0, null, null);
    }

    private MockedStatic<SecurityFrameworkUtils> manager() {
        TenantContextHolder.setTenantId(42L);
        MockedStatic<SecurityFrameworkUtils> login = mockStatic(SecurityFrameworkUtils.class);
        login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(7L);
        when(mapper.users(42L, 7L)).thenReturn(List.of(user(7, 1)));
        when(permissionApi.hasAnyRoles(7L, "doc_control")).thenReturn(true);
        return login;
    }

    private Folder selected(Long parent) {
        Folder folder = new Folder(9L, 3L, parent, "选中文件夹");
        when(mapper.lockFolder(42L, 9L)).thenReturn(folder);
        when(projectAccess.hasProjectEditorOrOwner(7L, 3L)).thenReturn(true);
        return folder;
    }

    @Test
    void scopesRootsToCurrentTenant() {
        TenantContextHolder.setTenantId(42L);
        when(mapper.users(42L, 7L)).thenReturn(List.of(user(7, 1)));
        when(mapper.grants(42L, 3L)).thenReturn(List.of(new Grant(9L, "USER", 7L, 1L, LocalDateTime.now())));
        assertEquals(Set.of(9L), service.getGrantedRootIds(7L, 3L));
        verify(mapper).grants(42L, 3L);
    }

    @Test
    void viewerDoesNotNeedDepartmentListPermissionForInternalAncestry() {
        TenantContextHolder.setTenantId(42L);
        when(mapper.users(42L, 7L)).thenReturn(List.of(user(7, 2)));
        when(mapper.departments(42L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertFalse(TenantContextHolder.isIgnore());
            return List.of(new Dept(1L, 0L, "根", 0), new Dept(2L, 1L, "下级", 0));
        });
        when(mapper.grants(42L, 3L)).thenAnswer(call -> {
            assertNull(DataPermissionContextHolder.get());
            return List.of(new Grant(9L, "TREE", 1L, 1L, LocalDateTime.now()));
        });
        assertEquals(Set.of(9L), service.getGrantedRootIds(7L, 3L));
        verify(mapper, never()).users(42L, null);
    }

    @Test
    void anonymousNeverGetsRoots() {
        TenantContextHolder.setTenantId(42L);
        assertTrue(service.getGrantedRootIds(null, 3L).isEmpty());
        verifyNoInteractions(mapper);
    }

    @Test
    void ignoredTenantCannotReadGrants() {
        TenantContextHolder.setTenantId(42L);
        TenantContextHolder.setIgnore(true);
        assertThrows(ServiceException.class, () -> service.getGrantedRootIds(7L, 3L));
        verifyNoInteractions(mapper);
    }

    @Test
    void missingTenantCannotReadGrants() {
        assertThrows(RuntimeException.class, () -> service.getGrantedRootIds(7L, 3L));
        verifyNoInteractions(mapper);
    }

    @Test
    void rejectsNonDocControlBeforeReadingFolder() {
        TenantContextHolder.setTenantId(42L);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(7L);
            when(mapper.users(42L, 7L)).thenReturn(List.of(user(7, 1)));
            when(permissionApi.hasAnyRoles(7L, "doc_control")).thenReturn(false);
            assertThrows(ServiceException.class, () -> service.get(9L));
            verify(mapper, never()).lockFolder(any(), any());
        }
    }

    private void organization() {
        var folder = selected(0L);
        when(mapper.folders(42L, 3L)).thenReturn(List.of(folder));
        when(mapper.departments(42L)).thenReturn(List.of(new Dept(1L, 0L, "根", 0), new Dept(2L, 1L, "小组", 0)));
        when(mapper.users(42L, null)).thenReturn(List.of(user(7, 1), user(8, 2), user(9, 2), user(10, 2), user(11, 1)));
    }

    private Options options(List<Long> departments, List<Long> persons, String revision) {
        return service.options(9L, new Filter(new Save(departments, persons, revision, null), null, "", null, 1, 2, true));
    }

    @Test void rejectsForeignDepartmentWithoutDeletingExistingGrants() {
        try (var login = manager()) {
            organization();
            var revision = service.get(9L).revision();
            assertThrows(ServiceException.class, () -> options(List.of(88L), List.of(), revision));
            verify(mapper, never()).remove(any(), any(), any());
        }
    }

    @Test void departmentKeepsTwoIndividualsAndCountsOnlyThreeNewMembers() {
        try (var login = manager()) {
            organization();
            var now = LocalDateTime.now();
            when(mapper.grants(42L, 3L)).thenReturn(List.of(new Grant(9L, "USER", 7L, 7L, now),
                    new Grant(9L, "USER", 8L, 7L, now)));
            var revision = service.get(9L).revision();
            var result = options(List.of(1L), List.of(7L, 8L), revision);
            assertEquals(5, result.change().after());
            assertEquals(3, result.gained());
            assertEquals(2, result.users().list().get(1).sources().size());
            assertEquals(0, result.eligible());
            var restored = options(List.of(), List.of(7L, 8L), revision);
            assertEquals(2, restored.change().after());
            assertEquals(List.of("9","10","11"), restored.eligibleIds());
            assertEquals(2, restored.users().list().size());
        }
    }

    @Test void legacyDepartmentStaysDirectAndCannotGainDescendantsOnUnrelatedEdit() {
        try (var login = manager()) {
            organization();
            when(mapper.grants(42L, 3L)).thenReturn(List.of(new Grant(9L, "DEPT", 1L, 7L, LocalDateTime.now())));
            var revision = service.get(9L).revision();
            var result = options(List.of(1L), List.of(9L), revision);
            assertEquals(2, result.change().before());
            assertEquals(3, result.change().after());
            assertTrue(result.change().removed().isEmpty());
            assertEquals("USER", result.change().added().get(0).type());
        }
    }

    @Test void onlyRemovesSelectedSourceAndPreservesOverlappingPersonalGrants() {
        try (var login = manager()) {
            organization();
            var now = LocalDateTime.now();
            when(mapper.grants(42L, 3L)).thenReturn(List.of(new Grant(9L, "TREE", 1L, 7L, now),
                    new Grant(9L, "USER", 7L, 7L, now), new Grant(9L, "USER", 8L, 7L, now)));
            var revision = service.get(9L).revision();
            var result = options(List.of(), List.of(7L, 8L), revision);
            assertEquals(3, result.lost());
            assertEquals(2, result.retained().size());
            when(mapper.remove(42L, 9L, List.of(new Subject("TREE", 1L)))).thenReturn(1);
            when(mapper.log(eq(42L), eq(9L), eq(7L), anyInt(), anyString(), anyString())).thenReturn(1);
            service.save(9L, new Save(List.of(), List.of(7L, 8L), revision, result.preview()));
            verify(mapper, never()).addAll(any(), any(), any(), any());
        }
    }

    @Test void rejectsStaleOrganizationAndChangedPreview() {
        try (var login = manager()) {
            organization();
            var revision = service.get(9L).revision();
            var result = options(List.of(1L), List.of(), revision);
            assertThrows(ServiceException.class, () -> service.save(9L, new Save(List.of(2L), List.of(), revision, result.preview())));
            when(mapper.users(42L, null)).thenReturn(List.of(user(7,1), user(8,1)));
            assertThrows(ServiceException.class, () -> service.save(9L, new Save(List.of(1L), List.of(), revision, result.preview())));
            verify(mapper, never()).log(any(), any(), any(), any(), any(), any());
        }
    }

    @Test void lockExpiryAndLifecycleUseFreshAccountStateEvenForPersonalGrants() {
        TenantContextHolder.setTenantId(42L);
        when(mapper.grants(42L, 3L)).thenReturn(List.of(new Grant(9L, "USER", 7L, 7L, LocalDateTime.now())));
        LocalDateTime now = LocalDateTime.now();
        when(mapper.users(42L, 7L))
                .thenReturn(List.of(new Member(7L, "u", "同名", 1L, 0, 1, now, null)))
                .thenReturn(List.of(new Member(7L, "u", "同名", 1L, 0, 1, now.minusHours(2), null)))
                .thenReturn(List.of(new Member(7L, "u", "同名", 1L, 0, 0, null, now)))
                .thenReturn(List.of(new Member(7L, "u", "同名", 1L, 1, 0, null, null)));
        assertTrue(service.getGrantedRootIds(7L, 3L).isEmpty());
        assertEquals(Set.of(9L), service.getGrantedRootIds(7L, 3L));
        assertTrue(service.getGrantedRootIds(7L, 3L).isEmpty());
        assertTrue(service.getGrantedRootIds(7L, 3L).isEmpty());
    }

    @Test void parentDepartmentAndChildPersonStayIndependentAcrossMovesAndRevocation() {
        try (var login = manager()) {
            var folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder, new Folder(11L, 3L, 0L, "父")));
            when(mapper.departments(42L)).thenReturn(List.of(new Dept(1L, 0L, "父部门", 0),
                    new Dept(2L, 1L, "组", 0), new Dept(3L, 0L, "其他", 0)));
            when(mapper.users(42L, null)).thenReturn(List.of(user(7, 3), user(8, 2)));
            var direct = new Grant(9L, "USER", 8L, 7L, LocalDateTime.now());
            var parent = new Grant(11L, "TREE", 1L, 7L, LocalDateTime.now());
            when(mapper.grants(42L, 3L)).thenReturn(List.of(direct, parent));
            Filter saved = new Filter(null, null, "同名", true, 1, 10, false);
            var result = service.options(9L, saved);
            assertEquals(1, result.change().after());
            assertEquals(2, result.users().list().get(0).sources().size());
            assertEquals(1, result.selected().size());
            when(mapper.users(42L, null)).thenReturn(List.of(user(7, 3), user(8, 3), user(9, 2)));
            assertEquals(2, service.options(9L, saved).change().after());
            when(mapper.grants(42L, 3L)).thenReturn(List.of(direct));
            var revoked = service.options(9L, saved);
            assertEquals(1, revoked.change().after());
            assertEquals("8", revoked.users().list().get(0).id());
        }
    }

    @Test void rejectsNonEditorEvenWithManagementRole() {
        try (var login = manager()) {
            when(mapper.lockFolder(42L, 9L)).thenReturn(new Folder(9L, 3L, 0L, "无权编辑"));
            assertThrows(ServiceException.class, () -> service.get(9L));
            assertThrows(ServiceException.class, () -> service.history(9L, "", "", 1, 10));
            assertThrows(ServiceException.class, () -> service.save(9L, null));
        }
    }

    @Test
    void rejectsCrossProjectAncestryBeforeAnyWrite() {
        try (var login = manager()) {
            Folder folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder,
                    new Folder(11L, 4L, 0L, "其他项目")));
            assertThrows(ServiceException.class, () -> service.save(9L, null));
            verify(mapper, never()).remove(any(), any(), any());
        }
    }

    @Test
    void rejectsDirectoryCycleBeforeAnyWrite() {
        try (var login = manager()) {
            Folder folder = selected(11L);
            when(mapper.folders(42L, 3L)).thenReturn(List.of(folder,
                    new Folder(11L, 3L, 9L, "循环父级")));
            assertThrows(ServiceException.class, () -> service.save(9L, null));
            verify(mapper, never()).remove(any(), any(), any());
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
