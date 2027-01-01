package cn.iocoder.yudao.module.dcc.controller.admin.file;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccProjectBrowserMapper;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.dcc.service.file.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccDashboardControllerTest {
    private final PermissionService permissions = mock(PermissionService.class);
    private final DccProjectBrowserMapper mapper = mock(DccProjectBrowserMapper.class);
    private final DccArchiveAccessService archive = mock(DccArchiveAccessService.class);
    private final DccProjectAccessService projects = mock(DccProjectAccessService.class);
    private final DccQmsFolderAccessService folders = mock(DccQmsFolderAccessService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DccControlledFileBrowserSettingsService settings = mock(DccControlledFileBrowserSettingsService.class);
    private final DccDashboardController controller = new DccDashboardController(mapper, archive,
            new DccBrowserSqlAuthorization(), settings, mock(DccDirectoryAccessPermissionService.class),
            projects, folders, jdbc, permissions);

    private DccDashboardController.Dashboard read() {
        TenantContextHolder.setTenantId(169L);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(101L);
            return controller.dashboard().getData();
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void menuAloneCannotReadFiles() throws Exception {
        var gate = DccDashboardController.class.getMethod("dashboard").getAnnotation(PreAuthorize.class);
        assertEquals("@ss.hasPermission('dcc:controlled-file:dashboard')", gate.value());
        assertThrows(AccessDeniedException.class, this::read);
        verifyNoInteractions(jdbc, mapper, projects, archive, folders);
    }

    @Test
    void ordinaryReaderStillNeedsProjectAndArchiveAccess() {
        when(permissions.hasAnyPermissions(101L, "dcc:controlled-file:query")).thenReturn(true);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(169L))).thenReturn(new ArrayList<>(List.of(42L)));
        var data = read();
        assertFalse(data.canArchive());
        assertFalse(data.canQms());
        assertTrue(data.files().isEmpty());
        verify(projects).listReadableProjectIds(101L);
        verify(archive).canQuery(101L);
        verifyNoInteractions(mapper);
    }

    @Test
    void executiveGetsTenantQmsAndArchiveWithoutBrowserGrants() {
        when(permissions.hasExecutiveDocumentDashboard(101L)).thenReturn(true);
        when(jdbc.queryForList(anyString(), eq(Long.class), eq(169L))).thenReturn(List.of(42L));
        when(settings.getBlacklistedExtensionPatterns()).thenReturn(List.of("*.tmp"));
        var row = new DccControlledFileSelectorRecord();
        row.setId(1L);
        row.setMasterId(2L);
        row.setProjectFolderId(3L);
        row.setImportSource("CONTROLLED_IMPORT");
        row.setChangeType("NEW");
        row.setFileName("受控文件");
        when(mapper.selectScopedList(eq(169L), any(), any(), isNull())).thenAnswer(invocation -> {
            QueryWrapper<?> scope = invocation.getArgument(2);
            String sql = scope.getSqlSegment();
            assertTrue(sql.contains("f.tenant_id") && sql.contains("p.library_scope") && sql.contains("f.status"));
            assertTrue(scope.getParamNameValuePairs().values().containsAll(List.of(169L, "QMS", "ACTIVE", ".tmp")));
            return List.of(row, new DccControlledFileSelectorRecord());
        });
        var old = new DccDashboardController.Entry("4", "2", null, "旧版", "Q01", "A", null,
                "NEW", "升版替换", true);
        when(jdbc.query(contains("FROM dcc_controlled_file f"), org.mockito.ArgumentMatchers
                .<RowMapper<DccDashboardController.Entry>>any(), eq(169L))).thenReturn(List.of(old));
        var data = read();
        assertTrue(data.canQms() && data.canArchive());
        assertEquals(List.of("受控文件", "旧版"), data.files().stream().map(DccDashboardController.Entry::name).toList());
        verifyNoInteractions(projects, archive, folders);
    }
}
