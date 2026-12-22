package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Folder;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileSelectorRecord;
import cn.iocoder.yudao.module.dcc.service.file.DccReadRequestSnapshot;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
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

    public record Browse(boolean fullProject, boolean allFolders, Scope scope) {
        public boolean canSeeFolder(Long folderId) {
            return allFolders || folderId != null && scope.visibleIds().contains(folderId);
        }
    }

    public Browse requireBrowse(Long userId, DccProjectCodeDO project) {
        if (!isEnabledQms(project) || userId == null) throw exception(DCC_PROJECT_ACCESS_DENIED);
        boolean full = projectAccess.listReadableProjectIds(userId).contains(project.getId());
        boolean allFolders = full || grants.canManage(userId);
        Scope allowed = scope(userId, project.getId());
        if (!allFolders && allowed.downloadIds().isEmpty()) throw exception(DCC_PROJECT_ACCESS_DENIED);
        return new Browse(full, allFolders, allowed);
    }

    public record Scope(Long tenantId, Long projectId, Set<Long> visibleIds, Set<Long> downloadIds) {
        public static final Scope EMPTY = new Scope(null, null, Set.of(), Set.of());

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
            Set<Long> roots = grants.getGrantedRootIds(userId);
            if (roots.isEmpty()) return Scope.EMPTY;
            return expand(tenant, projectId, roots, mapper.folders(tenant, projectId));
        });
    }

    // Start at the real tree root. Cycles, orphans and descendants of disabled parents are unreachable.
    static Scope expand(Long tenant, Long projectId, Set<Long> roots, List<Folder> folders) {
        Map<Long, List<Long>> children = new HashMap<>();
        Map<Long, Long> parents = new HashMap<>();
        for (Folder folder : folders) {
            if (!projectId.equals(folder.projectId()) || folder.id() == null || folder.id() <= 0) continue;
            children.computeIfAbsent(folder.parentId(), key -> new ArrayList<>()).add(folder.id());
            parents.put(folder.id(), folder.parentId());
        }
        Set<Long> visible = new LinkedHashSet<>();
        Set<Long> downloadable = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(0L);
        while (!queue.isEmpty()) {
            Long parent = queue.removeFirst();
            for (Long id : children.getOrDefault(parent, List.of())) {
                queue.addLast(id);
                if (downloadable.contains(parent) || roots.contains(id)) {
                    downloadable.add(id);
                    // Ancestors are only navigation nodes. Never expand a grant through a sibling.
                    Long cursor = id;
                    while (cursor != 0 && visible.add(cursor)) cursor = parents.get(cursor);
                }
            }
        }
        return new Scope(tenant, projectId, Set.copyOf(visible), Set.copyOf(downloadable));
    }

    private static boolean current(DccControlledFileDO file) {
        return file != null && file.getId() != null && !Boolean.TRUE.equals(file.getDeleted())
                && "ACTIVE".equals(file.getStatus()) && file.getControlledTime() != null && file.getActivatedTime() != null;
    }

    /** Recheck the persisted version and its current placement on each preview/download request. */
    public boolean canRead(Long userId, DccControlledFileDO file) {
        if (userId == null || !current(file) || file.getDccProjectCodeId() == null || TenantContextHolder.isIgnore()
                || !TenantContextHolder.getRequiredTenantId().equals(file.getTenantId())) return false;
        Long projectId = file.getDccProjectCodeId();
        Scope scope = scope(userId, projectId);
        if (scope.downloadIds().isEmpty()) return false;
        Long folderId = DccReadRequestSnapshot.read("qmsFileFolder." + projectId + "." + file.getId(),
                () -> mapper.currentFolder(file.getTenantId(), projectId, file.getId()));
        return folderId != null && scope.downloadIds().contains(folderId);
    }
}
