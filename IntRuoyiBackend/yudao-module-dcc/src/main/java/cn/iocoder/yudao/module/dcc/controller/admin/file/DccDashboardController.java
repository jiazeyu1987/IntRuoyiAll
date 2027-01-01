package cn.iocoder.yudao.module.dcc.controller.admin.file;

import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFilePageReqVO;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccProjectBrowserMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSelectorRecord;
import java.time.format.DateTimeFormatter;
import cn.iocoder.yudao.module.dcc.service.directory.DccDirectoryAccessPermissionService;
import cn.iocoder.yudao.module.dcc.service.file.DccArchiveAccessService;
import cn.iocoder.yudao.module.dcc.service.file.DccBrowserSqlAuthorization;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileBrowserSettingsService;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import org.springframework.security.access.AccessDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequiredArgsConstructor
public class DccDashboardController {
    private final DccProjectBrowserMapper browserMapper;
    private final DccArchiveAccessService archive;
    private final DccBrowserSqlAuthorization browser;
    private final DccControlledFileBrowserSettingsService settings;
    private final DccDirectoryAccessPermissionService directories;
    private final DccProjectAccessService access;
    private final DccQmsFolderAccessService grants;
    private final JdbcTemplate jdbc;
    private final PermissionService permissions;

    public record Entry(String id, String master, String folder, String name, String number, String version,
                        String uploaded, String changeKind, String archiveKind, boolean qms) {}
    public record Folder(String id, String parent, String name, boolean archive) {}
    public record Dashboard(String month, boolean canArchive, boolean canQms, List<Folder> folders, List<Entry> files) {}

    @GetMapping("/dcc/controlled-file/dashboard")
    @PreAuthorize("@ss.hasPermission('dcc:controlled-file:dashboard')")
    @Transactional(readOnly = true)
    public CommonResult<Dashboard> dashboard() {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Long actor = getLoginUserId();
        boolean executive = permissions.hasExecutiveDocumentDashboard(actor);
        if (!executive && !permissions.hasAnyPermissions(actor, "dcc:controlled-file:query")) {
            throw new AccessDeniedException("缺少文控看板所需的受控文件浏览权限");
        }
        boolean canArchive = executive || archive.canQuery(actor);
        var projects = jdbc.queryForList("""
                SELECT id FROM dcc_project_code WHERE tenant_id=? AND deleted=0
                  AND status='ENABLE' AND library_scope='QMS'
                """, Long.class, tenant);
        if (!executive) projects.retainAll(access.listReadableProjectIds(actor));
        var folders = new ArrayList<Folder>();
        var visibleProjects = new ArrayList<Long>();
        for (Long project : projects) {
            var tree = folders(tenant, project);
            if (!executive && !access.hasProjectEditorOrOwner(actor, project)) {
                var parents = new HashMap<Long, Long>();
                tree.forEach(f -> parents.put(Long.valueOf(f.id()), Long.valueOf(f.parent())));
                var visible = grants.navigationIds(actor, project, parents);
                tree.removeIf(f -> !visible.contains(Long.valueOf(f.id())));
                if (tree.isEmpty()) continue;
            }
            visibleProjects.add(project);
            folders.addAll(tree);
        }
        var files = new ArrayList<Entry>();
        boolean canQms = !visibleProjects.isEmpty();
        if (canQms) {
            var blacklist = settings.getBlacklistedExtensionPatterns();
            var permission = executive ? browser.executiveDashboardScope(blacklist)
                    : browser.scope(actor, directories.hasDirectoryManagementPermission(actor),
                            null, true, true, blacklist);
            for (Long project : visibleProjects) {
                var query = new DccControlledFilePageReqVO();
                query.setBrowserScope("GLOBAL");
                query.setLatestVersionOnly(true);
                query.setDccProjectCodeId(project);
                browserMapper.selectScopedList(tenant, query, permission, null).stream()
                        .filter(DccDashboardController::isImported)
                        .filter(row -> row.getProjectFolderId() != null)
                        .map(DccDashboardController::current).forEach(files::add);
            }
        }
        if (canArchive) {
            folders.addAll(folders(tenant, null));
            files.addAll(archived(tenant));
        }
        return CommonResult.success(new Dashboard(YearMonth.now(ZoneId.of("Asia/Shanghai")).toString(),
                canArchive, canQms, folders, files));
    }

    static boolean isImported(DccControlledFileSelectorRecord row) {
        return "CONTROLLED_IMPORT".equals(row.getImportSource()) && ("NEW".equals(row.getChangeType())
                || ("REVISION".equals(row.getChangeType()) && "OFFLINE".equals(row.getRevisionChangeType())));
    }

    private static Entry current(DccControlledFileSelectorRecord row) {
        return new Entry(row.getId().toString(), row.getMasterId().toString(), row.getProjectFolderId().toString(),
                row.getFileName(), row.getFileNumber(), row.getVersionNo(), row.getImportedTime() == null ? null
                : row.getImportedTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                row.getChangeType(), null, true);
    }

    static String archiveKind(String status, boolean replaced) {
        if ("SUPERSEDED".equals(status) || replaced) return "升版替换";
        return "OBSOLETE".equals(status) ? "正式作废" : "目录迁入";
    }

    // Archive browsing also includes formally retired versions without an assigned subfolder.
    private List<Entry> archived(Long tenant) {
        return jdbc.query("""
                SELECT f.id,f.master_id,d.id,f.file_name,f.file_number,f.version_no,
                       DATE_FORMAT(f.imported_time,'%Y-%m-%d %H:%i:%s'),f.change_type,
                       f.status,f.superseded_by_file_id,p.library_scope
                FROM dcc_controlled_file f
                LEFT JOIN dcc_project_code p ON p.id=f.dcc_project_code_id AND p.tenant_id=f.tenant_id AND p.deleted=0
                LEFT JOIN dcc_project_file_placement l ON l.tenant_id=f.tenant_id
                  AND l.controlled_file_id=f.id AND l.project_code_id=f.dcc_project_code_id AND l.deleted=0
                LEFT JOIN dcc_project_folder d ON d.tenant_id=f.tenant_id AND d.id=l.project_folder_id
                  AND d.active=1 AND d.deleted=0 AND d.in_archive=1
                WHERE f.tenant_id=? AND f.deleted=0 AND f.import_source='CONTROLLED_IMPORT'
                  AND (f.change_type='NEW' OR (f.change_type='REVISION' AND f.revision_change_type='OFFLINE'))
                  AND (f.status IN ('OBSOLETE','SUPERSEDED') OR
                      (f.status='ACTIVE' AND (l.project_folder_id=0 OR d.id IS NOT NULL)))
                """, (r,i) -> new Entry(r.getString(1), r.getString(2), r.getString(3), r.getString(4),
                r.getString(5), r.getString(6), r.getString(7), r.getString(8),
                archiveKind(r.getString(9), r.getObject(10) != null), "QMS".equals(r.getString(11))), tenant);
    }

    private List<Folder> folders(Long tenant, Long project) {
        return jdbc.query("""
                SELECT d.id,d.parent_id,d.name,d.in_archive FROM dcc_project_folder d
                JOIN dcc_project_code p ON p.id=d.project_code_id AND p.tenant_id=d.tenant_id
                WHERE d.tenant_id=? AND d.active=1 AND d.deleted=0 AND p.deleted=0 AND p.status='ENABLE'
                  AND ((? IS NULL AND d.in_archive=1 AND p.library_scope IN ('QMS','GENERAL'))
                    OR (d.project_code_id=? AND d.in_archive=0))
                ORDER BY d.sort_order,d.id
                """, (rs,i) -> new Folder(rs.getString(1),rs.getString(2),rs.getString(3),rs.getBoolean(4)),
                tenant, project, project);
    }
}
