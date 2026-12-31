package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Folder;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSelectorRecord;
import cn.iocoder.yudao.module.dcc.service.file.DccReadRequestSnapshot;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Kind;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.DCC_PROJECT_ACCESS_DENIED;

/** A folder grant never changes project membership or any file modification permission. */
@Service
public class DccQmsFolderAccessService {
    @Resource private DccQmsFolderDownloadGrantService grants;
    @Resource private DccQmsFolderDownloadGrantMapper mapper;
    @Resource private DccProjectAccessService projectAccess;

    public Scope requireBrowse(Long userId, DccProjectCodeDO project) {
        if (!isEnabledQms(project) || userId == null
                || !projectAccess.listReadableProjectIds(userId).contains(project.getId())) {
            throw exception(DCC_PROJECT_ACCESS_DENIED);
        }
        return scope(userId, project.getId());
    }

    public record Scope(Long tenantId, Long projectId, Set<Long> downloadIds) {
        public static final Scope EMPTY = new Scope(null, null, Set.of());

        /** The browser query joins the actual folder, placement and master for each row. */
        public boolean includes(DccControlledFileSelectorRecord row) {
            return row.getReferenceId() == null && row.getProjectFolderId() != null
                    && downloadIds.contains(row.getProjectFolderId()) && Objects.equals(tenantId, row.getTenantId())
                    && Objects.equals(projectId, row.getDccProjectCodeId()) && current(row)
                    && row.getId().equals(row.getCurrentActiveControlledFileId());
        }
    }

    public static boolean isEnabledQms(DccProjectCodeDO project) {
        return project != null && project.getId() != null && !Boolean.TRUE.equals(project.getDeleted())
                && "QMS".equals(project.getLibraryScope()) && "ENABLE".equals(project.getStatus())
                && !TenantContextHolder.isIgnore()
                && TenantContextHolder.getRequiredTenantId().equals(project.getTenantId());
    }

    public Scope scope(Long userId, Long projectId) {
        if (userId == null || projectId == null || TenantContextHolder.isIgnore()) return Scope.EMPTY;
        Long tenant = TenantContextHolder.getRequiredTenantId();
        return DccReadRequestSnapshot.read("qmsFolderScope." + userId + "." + projectId, () -> {
            Set<Long> roots = grants.getGrantedRootIds(Kind.DOWNLOAD, userId, projectId);
            if (roots.isEmpty()) return Scope.EMPTY;
            return expand(tenant, projectId, roots, mapper.folders(tenant, projectId));
        });
    }

    /** Only content folders are returned. Ancestors are added separately for navigation. */
    public Set<Long> browseIds(Long actor, Long project) {
        if (actor == null || project == null || TenantContextHolder.isIgnore()) return Set.of();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        return DccReadRequestSnapshot.read("qmsBrowse." + tenant + "." + actor + "." + project, () -> {
            if (!projectAccess.listReadableProjectIds(actor).contains(project)) return Set.of();
            var roots = new HashSet<>(grants.getGrantedRootIds(Kind.BROWSE, actor, project));
            roots.addAll(grants.getGrantedRootIds(Kind.DOWNLOAD, actor, project));
            if (roots.isEmpty()) return Set.of();
            return expand(tenant, project, roots, mapper.folders(tenant, project)).downloadIds();
        });
    }

    public Set<Long> navigationIds(Long actor, Long project, Map<Long, Long> parents) {
        var visible = new HashSet<Long>();
        for (Long id : browseIds(actor, project)) {
            while (id != null && id > 0 && visible.add(id)) id = parents.get(id);
        }
        return visible;
    }

    public boolean canBrowse(Long actor, DccControlledFileDO file) {
        if (actor == null || file == null || file.getId() == null || file.getDccProjectCodeId() == null
                || TenantContextHolder.isIgnore() || !Objects.equals(TenantContextHolder.getRequiredTenantId(), file.getTenantId()))
            return false;
        Long project = file.getDccProjectCodeId();
        if (projectAccess.hasProjectEditorOrOwner(actor, project)) return true;
        Set<Long> ids = browseIds(actor, project);
        if (ids.isEmpty() || !current(file)) return false;
        Long folder = DccReadRequestSnapshot.read("qmsFileFolder." + project + "." + file.getId(),
                () -> mapper.currentFolder(file.getTenantId(), project, file.getId()));
        return folder != null && ids.contains(folder);
    }

    // Start at the real tree root. Cycles, orphans and descendants of disabled parents are unreachable.
    static Scope expand(Long tenant, Long projectId, Set<Long> roots, List<Folder> folders) {
        Map<Long, List<Long>> children = new HashMap<>();
        for (Folder folder : folders) {
            if (!projectId.equals(folder.projectId()) || folder.id() == null || folder.id() <= 0) continue;
            children.computeIfAbsent(folder.parentId(), key -> new ArrayList<>()).add(folder.id());
        }
        Set<Long> downloadable = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(0L);
        while (!queue.isEmpty()) {
            Long parent = queue.removeFirst();
            for (Long id : children.getOrDefault(parent, List.of())) {
                queue.addLast(id);
                if (downloadable.contains(parent) || roots.contains(id)) {
                    downloadable.add(id);
                }
            }
        }
        return new Scope(tenant, projectId, Set.copyOf(downloadable));
    }

    private static boolean current(DccControlledFileDO file) {
        return file != null && file.getId() != null && !Boolean.TRUE.equals(file.getDeleted())
                && "ACTIVE".equals(file.getStatus()) && file.getControlledTime() != null && file.getActivatedTime() != null;
    }

    /** Recheck the persisted version and its current placement on each original download request. */
    public boolean canRead(Long userId, DccControlledFileDO file) {
        if (userId == null || !current(file) || file.getDccProjectCodeId() == null || TenantContextHolder.isIgnore()
                || !TenantContextHolder.getRequiredTenantId().equals(file.getTenantId())) return false;
        Long projectId = file.getDccProjectCodeId();
        Scope scope = scope(userId, projectId);
        if (scope.downloadIds().isEmpty() || !projectAccess.listReadableProjectIds(userId).contains(projectId)) return false;
        Long folderId = DccReadRequestSnapshot.read("qmsFileFolder." + projectId + "." + file.getId(),
                () -> mapper.currentFolder(file.getTenantId(), projectId, file.getId()));
        return folderId != null && scope.downloadIds().contains(folderId);
    }
}
