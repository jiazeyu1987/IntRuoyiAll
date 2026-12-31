package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.Objects;
import java.util.Set;

@Service
public class DccArchiveAccessService {
    @Resource private PermissionApi permissionApi;
    @Resource private AdminUserApi adminUserApi;
    @Resource private org.springframework.jdbc.core.JdbcTemplate jdbc;

    static final String ARCHIVE_FILES = """
            SELECT l.controlled_file_id FROM dcc_project_file_placement l
            LEFT JOIN dcc_project_folder d ON d.tenant_id=l.tenant_id AND d.id=l.project_folder_id
              AND d.deleted=0 AND d.active=1 AND d.in_archive=1
            JOIN dcc_controlled_file af ON af.id=l.controlled_file_id AND af.tenant_id=l.tenant_id
              AND af.deleted=0 AND af.dcc_project_code_id=l.project_code_id
              AND ((af.status='ACTIVE' AND (l.project_folder_id=0 OR d.id IS NOT NULL))
                OR (d.id IS NOT NULL AND (d.project_code_id=l.project_code_id
                    OR (af.status='OBSOLETE' AND af.superseded_by_file_id IS NOT NULL))))
            WHERE l.deleted=0 AND l.tenant_id=
            """;

    public boolean includes(DccControlledFileDO file) {
        if (isArchived(file)) return true;
        if (file==null || file.getDccProjectCodeId()==null || file.getId()==null) return false;
        return DccReadRequestSnapshot.read("archive.location."+file.getId(), () ->
                !jdbc.queryForList(ARCHIVE_FILES+"? AND l.controlled_file_id=?",Long.class,
                        TenantContextHolder.getRequiredTenantId(),file.getId()).isEmpty());
    }

    public static boolean isArchived(DccControlledFileDO file) {
        return file != null && file.getStatus()!=null && Set.of("SUPERSEDED", "OBSOLETE").contains(file.getStatus());
    }
    public boolean canQuery(Long actor) {
        return DccReadRequestSnapshot.read("archiveQuery." + actor, () -> loadCanQuery(actor));
    }
    private boolean loadCanQuery(Long actor) {
        return actor != null && DccAccessUserIdentity.isEnabledTenantUser(actor, adminUserApi.getUser(actor))
                && (permissionApi.hasAnyRoles(actor, "super_admin", "tenant_admin")
                || permissionApi.hasAnyPermissions(actor, "dcc:controlled-file:archive:query"));
    }
    public boolean canManageLibrary(Long actor) {
        return canQuery(actor) && (permissionApi.hasAnyRoles(actor, "super_admin", "tenant_admin")
                || permissionApi.hasAnyRoles(actor, "doc_control"));
    }

    public boolean canDownload(Long actor, DccControlledFileDO file, Long attachmentId) {
        return canRead(actor, file);
    }
    public boolean canRead(Long actor, DccControlledFileDO file) {
        return includes(file) && !Boolean.TRUE.equals(file.getDeleted())
                && Objects.equals(file.getTenantId(), TenantContextHolder.getRequiredTenantId()) && canQuery(actor);
    }
}
