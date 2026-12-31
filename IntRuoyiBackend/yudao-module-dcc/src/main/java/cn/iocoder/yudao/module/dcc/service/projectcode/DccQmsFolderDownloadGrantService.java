package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccQmsFolderDownloadGrantVO.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.*;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.service.file.DccControlledFileMetadataUpdateService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.service.dept.DeptSupervisorService;
import org.springframework.transaction.annotation.Isolation;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import static cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsGrantScope.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DccQmsFolderDownloadGrantService {
    @Resource private DccQmsFolderDownloadGrantMapper mapper;
    @Resource private PermissionApi permissionApi;
    @Resource private cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderSignature signer;
    @Resource private cn.iocoder.yudao.module.signature.api.ElectronicSignatureService signatures;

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

    @Resource private DccProjectAccessService projectAccess;
    @Resource private DeptSupervisorService supervisors;

    public boolean canManage(Long userId) {
        return userId != null && mapper.users(tenant(), userId).stream()
                .anyMatch(u -> u.id().equals(userId) && u.unavailable(LocalDateTime.now()).isEmpty())
                && permissionApi.hasAnyRoles(userId, DccControlledFileMetadataUpdateService.DOC_CONTROL_ROLE_CODE);
    }

    public Set<Long> getGrantedRootIds(Kind kind, Long userId, Long projectId) {
        Long tenantId = tenant();
        if (userId == null || projectId == null) return Set.of();
        var users = mapper.users(tenantId, userId);
        if (users.size() != 1 || !userId.equals(users.get(0).id())) return Set.of();
        // A reader need not have system department-list access. Only the internal hierarchy
        // lookup ignores that list filter. The tenant, current user and grants remain scoped.
        var hierarchy = DataPermissionUtils.executeIgnore(() -> mapper.departments(tenantId));
        var org = new DccQmsGrantScope(hierarchy, users);
        var keys = new HashSet<>(org.keys(users.get(0)));
        if (keys.isEmpty()) return Set.of();
        return mapper.grants(kind, tenantId, projectId).stream().filter(g -> keys.contains(subject(g)))
                .map(Grant::folderId).collect(Collectors.toSet());
    }

    private record Snapshot(Actor actor, Folder folder, List<Folder> chain, List<Folder> descendants,
                            DccQmsGrantScope org, Map<Long, List<Grant>> grants, String revision) {
        List<Grant> direct() { return grants.getOrDefault(folder.id(), List.of()); }
        String path(Folder node) {
            return chain.subList(0, chain.indexOf(node) + 1).stream().map(Folder::name)
                    .collect(Collectors.joining(" / "));
        }
        List<Target> targets(Collection<Subject> subjects) {
            return subjects.stream().map(org::target).toList();
        }
    }

    private Folder managedFolder(Actor actor, Long folderId) {
        Folder folder = requireFolder(actor.tenant(), folderId);
        if (!projectAccess.hasProjectEditorOrOwner(actor.user(), folder.projectId())) {
            throw new ServiceException(403, "无权管理该QMS目录");
        }
        return folder;
    }

    private Snapshot snapshot(Kind kind, Long folderId) {
        Actor actor = manager();
        Folder folder = managedFolder(actor, folderId);
        var all = mapper.folders(actor.tenant(), folder.projectId());
        var index = all.stream().collect(Collectors.toMap(Folder::id, f -> f));
        List<Folder> chain = ancestors(folder, index);
        Collections.reverse(chain);
        chain.add(folder);
        var ids = DccQmsFolderAccessService.expand(actor.tenant(), folder.projectId(), Set.of(folderId), all).downloadIds();
        if (!ids.contains(folderId)) throw new ServiceException(400, "文件夹层级无效");
        var descendants = all.stream().filter(f -> ids.contains(f.id()) && !folderId.equals(f.id())).toList();
        var grants = mapper.grants(kind, actor.tenant(), folder.projectId()).stream()
                .filter(g -> chain.contains(index.get(g.folderId()))).toList();
        var org = new DccQmsGrantScope(mapper.departments(actor.tenant()), mapper.users(actor.tenant(), null));
        String revision = DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(kind, actor, chain, grants, descendants,
                org.departments.values(), org.users.values(), new TreeMap<>(org.unavailable))));
        return new Snapshot(actor, folder, chain, descendants, org,
                grants.stream().collect(Collectors.groupingBy(Grant::folderId)), revision);
    }

    @Transactional(rollbackFor = Exception.class)
    public View get(Kind kind, Long folderId) {
        Snapshot s = snapshot(kind, folderId);
        List<Inherited> inherited = new ArrayList<>();
        for (Folder parent : s.chain()) {
            if (parent.id().equals(folderId)) continue;
            List<Grant> rows = s.grants().getOrDefault(parent.id(), List.of());
            if (!rows.isEmpty()) inherited.add(new Inherited(parent.id().toString(), s.path(parent),
                    subjectIds(rows, false), subjectIds(rows, true)));
        }
        List<Audit> audit = s.direct().stream().map(g -> new Audit(g.subjectType(), g.subjectId().toString(),
                g.grantedBy().toString(), g.grantedAt())).toList();
        return new View(folderId.toString(), subjectIds(s.direct(), false), subjectIds(s.direct(), true),
                inherited, audit, s.path(s.folder()), s.revision(), s.targets(directKeys(s)));
    }

    private List<String> subjectIds(List<Grant> grants, boolean user) {
        return grants.stream().filter(g -> USER.equals(g.subjectType()) == user)
                .map(g -> g.subjectId().toString()).toList();
    }

    private Set<Subject> directKeys(Snapshot s) {
        return s.direct().stream().map(DccQmsGrantScope::subject).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<Subject> proposed(Snapshot s, Save draft, Set<Subject> before) {
        if (draft == null) return before;
        if (!s.revision().equals(draft.revision())) throw conflict();
        Set<Subject> result = new LinkedHashSet<>();
        for (Long id : validateIds(draft.deptIds())) {
            Subject old = new Subject(LEGACY, id);
            result.add(before.contains(old) ? old : new Subject(TREE, id));
        }
        for (Long id : validateIds(draft.userIds())) result.add(new Subject(USER, id));
        for (Subject key : result) if (!before.contains(key)) s.org().validateNew(key);
        return result;
    }

    private ServiceException conflict() {
        return new ServiceException(400, "授权、组织或目录已变化，请重新核对后再保存");
    }

    private record Preview(Set<Subject> direct, List<Subject> added, List<Subject> removed,
                           Map<Subject, List<String>> sources, Change change, int gained, int lost,
                           List<String> retained, String token) {
        List<String> sourcesOf(List<Subject> keys) {
            return keys.stream().flatMap(k -> sources.getOrDefault(k, List.of()).stream()).toList();
        }
    }

    private Preview preview(Snapshot s, Save draft) {
        var before = directKeys(s);
        var after = proposed(s, draft, before);
        var added = after.stream().filter(k -> !before.contains(k)).toList();
        var removed = before.stream().filter(k -> !after.contains(k)).toList();
        var sources = new HashMap<Subject, List<String>>();
        Set<Subject> original = new HashSet<>(before);
        for (Folder f : s.chain()) {
            boolean current = f.equals(s.folder());
            Collection<Subject> keys = current ? after : s.grants().getOrDefault(f.id(), List.of())
                    .stream().map(DccQmsGrantScope::subject).toList();
            if (!current) original.addAll(keys);
            String prefix = current ? "当前文件夹 · " : "上级文件夹 " + s.path(f) + " · ";
            for (Subject key : keys) {
                String label = USER.equals(key.type()) ? "个人" : "部门 " + s.org().target(key).name();
                sources.computeIfAbsent(key, ignored -> new ArrayList<>()).add(prefix + label);
            }
        }
        int oldCount = 0, gained = 0, lost = 0;
        var retained = new ArrayList<String>();
        Set<Subject> revoked = new HashSet<>(removed);
        for (Member user : s.org().users.values()) {
            var keys = s.org().keys(user);
            boolean was = keys.stream().anyMatch(original::contains);
            boolean now = keys.stream().anyMatch(sources::containsKey);
            if (was) oldCount++;
            if (was && !now) lost++;
            if (!was && now) gained++;
            if (now && keys.stream().anyMatch(revoked::contains)) retained.add(user.label());
        }
        String actor = s.org().users.get(s.actor().user()).label();
        var change = new Change(actor, s.path(s.folder()), s.targets(added), s.targets(removed),
                oldCount, oldCount + gained - lost);
        String token = DigestUtil.sha256Hex(s.revision() + JsonUtils.toJsonString(change));
        return new Preview(after, added, removed, sources, change, gained, lost, retained, token);
    }

    @Transactional(rollbackFor = Exception.class)
    public Options options(Kind kind, Long folderId, Filter filter) {
        Snapshot s = snapshot(kind, folderId);
        Preview p = preview(s, filter.draft());
        var org = s.org();
        var eligible = new ArrayList<String>();
        var matching = new ArrayList<Member>();
        for (Member u : org.users.values()) {
            if (filter.department() != null && !org.pathOf(u.deptId()).contains(filter.department())) continue;
            if (!contains(u.label(), filter.keyword())) continue;
            boolean granted = org.keys(u).stream().anyMatch(p.sources()::containsKey);
            if (filter.granted() != null && granted != filter.granted()) continue;
            matching.add(u);
            if (!granted && org.unavailable.get(u.id()).isEmpty()) eligible.add(u.id().toString());
        }
        var page = page(matching, filter.page(), filter.size());
        var positions = page.list().isEmpty() ? Map.<Long,String>of()
                : mapper.positions(s.actor().tenant(), page.list().stream().map(Member::id).toList()).stream()
                .collect(Collectors.groupingBy(Position::userId, Collectors.mapping(Position::name, Collectors.joining("、"))));
        List<User> users = page.list().stream().map(u -> new User(u.id().toString(), u.nickname(), u.username(),
                org.departmentName(u.deptId()), positions.getOrDefault(u.id(), ""), org.unavailable.get(u.id()),
                p.sourcesOf(org.keys(u)), eligible.contains(u.id().toString()))).toList();
        var leaders = supervisors.describe(org.departments.values().stream().map(d -> new DeptDO().setId(d.id())).toList());
        List<Department> departments = org.departments.values().stream().map(d -> {
            var leader = leaders.get(d.id());
            boolean covered = org.pathOf(d.id()).stream().anyMatch(id -> p.sources().containsKey(new Subject(TREE, id)));
            return new Department(d.id().toString(), String.valueOf(d.parentId()), d.name(),
                    leader == null ? null : leader.getUserName(), org.counts.getOrDefault(d.id(), 0),
                    !org.pathOf(d.id()).isEmpty(), covered);
        }).toList();
        return new Options(departments, new Page<>(users, page.total()), eligible.size(),
                filter.allResults() ? eligible : List.of(), s.targets(p.direct()), p.change(),
                p.gained(), p.lost(), p.retained(), s.descendants().size(), p.token());
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.SERIALIZABLE)
    public void save(Kind kind, Long folderId, Save req) {
        Snapshot s = snapshot(kind, folderId);
        Preview p = preview(s, req);
        if (req == null || !p.token().equals(req.preview())) throw conflict();
        if (p.added().isEmpty() && p.removed().isEmpty()) throw new ServiceException(400, "授权没有变化");
        Long tenant = s.actor().tenant(), actor = s.actor().user();
        String version = UUID.randomUUID().toString();
        Long signatureId = signer.sign(signatures, actor, "GRANT_" + kind.name(), folderId.toString(), version,
                JsonUtils.toJsonString(Map.of("kind", kind, "change", p.change(), "revision", s.revision())),
                kind.label, req.signaturePassword());
        if (!p.removed().isEmpty() && mapper.remove(kind, tenant, folderId, p.removed()) != p.removed().size()) throw conflict();
        if (!p.added().isEmpty() && mapper.addAll(kind, tenant, folderId, actor, p.added()) != p.added().size()) throw conflict();
        String action = "新增 " + p.added().size() + " 项，移除 " + p.removed().size() + " 项，覆盖人数 "
                + p.change().before() + " → " + p.change().after();
        if (mapper.log(kind, tenant, folderId, actor, UserTypeEnum.ADMIN.getValue(), action + "，签名编号 " + signatureId,
                JsonUtils.toJsonString(p.change())) != 1) throw new IllegalStateException(kind.label + "日志写入失败");
    }

    @Transactional(rollbackFor = Exception.class)
    public Page<History> history(Kind kind, Long folderId, String actor, String target, int page, int size) {
        Actor manager = manager();
        Folder folder = managedFolder(manager, folderId);
        ancestors(folder, folderIndex(manager.tenant(), folder.projectId()));
        var rows = mapper.history(kind, manager.tenant(), folderId).stream()
                .map(row -> new History(row.id().toString(), row.time(), JsonUtils.parseObject(row.extra(), Change.class)))
                .filter(row -> contains(row.change().actor(), actor))
                .filter(row -> Stream.concat(row.change().added().stream(), row.change().removed().stream())
                        .anyMatch(t -> contains(t.name(), target))).toList();
        return page(rows, page, size);
    }

    private static boolean contains(String text, String keyword) {
        return keyword == null || text.toLowerCase(Locale.ROOT).contains(keyword.trim().toLowerCase(Locale.ROOT));
    }

    private static <T> Page<T> page(List<T> rows, int page, int size) {
        if (page < 1 || size < 1 || size > 100) throw new ServiceException(400, "分页参数无效");
        int from = (int) Math.min(rows.size(), (long) (page - 1) * size);
        return new Page<>(rows.subList(from, Math.min(rows.size(), from + size)), rows.size());
    }

    private Set<Long> validateIds(List<Long> ids) {
        if (ids == null || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new ServiceException(400, "必须提交有效的部门和人员编号列表");
        }
        return new LinkedHashSet<>(ids);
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
