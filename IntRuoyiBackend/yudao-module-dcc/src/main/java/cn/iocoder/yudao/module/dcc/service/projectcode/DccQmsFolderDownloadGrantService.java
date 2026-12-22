package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DccQmsFolderDownloadGrantService {
    @Resource private DccQmsFolderDownloadGrantMapper mapper;
    @Resource private PermissionApi permissionApi;

    private record Actor(Long tenant, Long user) {}

    private Long tenant() {
        if (TenantContextHolder.isIgnore()) {
            throw new ServiceException(403, "必须使用明确租户");
        }
        return TenantContextHolder.getRequiredTenantId();
    }

    private Actor manager() {
        Long tenantId = tenant();
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (!canManage(userId)) {
            throw new ServiceException(403, "仅本租户有效文控可管理授权");
        }
        return new Actor(tenantId, userId);
    }

    public boolean canManage(Long userId) {
        return userId != null && mapper.validUser(tenant(), userId) != null
                && permissionApi.hasAnyRoles(userId, "doc_control");
    }

    /** Roots only: callers expand descendants and enforce exact project/file ownership. */
    public Set<Long> getGrantedRootIds(Long userId) {
        Long tenantId = tenant();
        return userId == null ? Set.of() : mapper.roots(tenantId, userId);
    }

    public Options options() {
        Actor actor = manager();
        return new Options(mapper.departments(actor.tenant()), mapper.users(actor.tenant()));
    }

    @Transactional(rollbackFor = Exception.class)
    public View get(Long folderId) {
        Actor actor = manager();
        Folder folder = requireFolder(actor.tenant(), folderId);
        Map<Long, Folder> folders = folderIndex(actor.tenant(), folder.projectId());
        List<Folder> ancestors = ancestors(folder, folders);
        Map<Long, List<Grant>> grants = mapper.grants(actor.tenant(), folder.projectId()).stream()
                .collect(Collectors.groupingBy(Grant::folderId));
        List<Grant> direct = grants.getOrDefault(folderId, List.of());
        List<Inherited> inherited = new ArrayList<>();
        for (Folder parent : ancestors) {
            List<Grant> parentGrants = grants.getOrDefault(parent.id(), List.of());
            if (!parentGrants.isEmpty()) {
                inherited.add(new Inherited(parent.id().toString(), parent.name(),
                        subjectIds(parentGrants, "DEPT"), subjectIds(parentGrants, "USER")));
            }
        }
        List<Audit> audit = direct.stream().map(grant -> new Audit(grant.subjectType(),
                grant.subjectId().toString(), grant.grantedBy().toString(), grant.grantedAt())).toList();
        return new View(folderId.toString(), subjectIds(direct, "DEPT"),
                subjectIds(direct, "USER"), inherited, audit);
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(Long folderId, List<Long> deptIds, List<Long> userIds) {
        Actor actor = manager();
        Folder folder = requireFolder(actor.tenant(), folderId);
        // Reject broken/cross-project ancestry or cycles before changing any grant.
        ancestors(folder, folderIndex(actor.tenant(), folder.projectId()));
        Set<Long> departments = validateIds(deptIds);
        Set<Long> users = validateIds(userIds);
        if (!departments.isEmpty()
                && !departments.equals(mapper.validDepartments(actor.tenant(), departments))) {
            throw new ServiceException(400, "部门无效或不属于当前租户");
        }
        if (!users.isEmpty() && !users.equals(mapper.validUsers(actor.tenant(), users))) {
            throw new ServiceException(400, "人员无效或不属于当前租户");
        }
        List<Subject> subjects = new ArrayList<>();
        departments.forEach(id -> subjects.add(new Subject("DEPT", id)));
        users.forEach(id -> subjects.add(new Subject("USER", id)));
        mapper.clear(actor.tenant(), folderId);
        if (!subjects.isEmpty()) {
            mapper.addAll(actor.tenant(), folderId, actor.user(), subjects);
        }
    }

    private Set<Long> validateIds(List<Long> ids) {
        if (ids == null || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ServiceException(400, "必须提交有效的部门和人员编号列表");
        }
        return new LinkedHashSet<>(ids);
    }

    private List<String> subjectIds(List<Grant> grants, String type) {
        return grants.stream().filter(grant -> type.equals(grant.subjectType()))
                .map(grant -> grant.subjectId().toString()).toList();
    }

    private Folder requireFolder(Long tenantId, Long folderId) {
        Folder folder = mapper.lockFolder(tenantId, folderId);
        if (folder == null) {
            throw new ServiceException(400, "文件夹无效或不是本租户QMS文件夹");
        }
        return folder;
    }

    private Map<Long, Folder> folderIndex(Long tenantId, Long projectId) {
        return mapper.folders(tenantId, projectId).stream()
                .collect(Collectors.toMap(Folder::id, folder -> folder));
    }

    /** One project-scoped read; traversal itself never accesses the database. */
    private List<Folder> ancestors(Folder selected, Map<Long, Folder> folders) {
        List<Folder> result = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        visited.add(selected.id());
        Folder current = selected;
        while (current.parentId() != null && current.parentId() > 0) {
            if (!visited.add(current.parentId())) {
                throw new ServiceException(400, "QMS文件夹存在循环父级关系");
            }
            Folder parent = folders.get(current.parentId());
            if (parent == null || !Objects.equals(parent.projectId(), selected.projectId())) {
                throw new ServiceException(400, "QMS文件夹父级无效或不属于同一项目");
            }
            result.add(parent);
            current = parent;
        }
        return result;
    }
}
