package cn.iocoder.yudao.module.dcc.service.projectcode.folder;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectFolderDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFolderMapper;
import cn.iocoder.yudao.module.dcc.service.file.DccArchiveAccessService;
import cn.iocoder.yudao.module.dcc.service.file.DccLibraryMoveAccess;
import cn.iocoder.yudao.module.dcc.service.file.DccProjectFolderStorageService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class DccLibraryTreeService {
    private final JdbcTemplate jdbc;
    private final DccProjectFolderMapper folders;
    private final DccProjectFolderMaintenanceService maintenance;
    private final DccProjectConfigurationAuditService reasons;
    private final DccProjectAccessService access;
    private final DccArchiveAccessService archive;
    private final ElectronicSignatureService signatures;
    private final DccFolderSignature signer;
    private final GxpAuditService audit;
    private final DccLibraryMoveAccess moveAccess;
    private final DccProjectFolderStorageService storage;

    public record Node(Long id, Long parentId, String name, String scope, Long projectId, boolean root, int files) {}
    public record Change(String action, Long id, String scope, Long parentId, String name, String reason,
                         String expectedPath, String targetPath, Integer folders, Integer files,
                         @JsonProperty(access=JsonProperty.Access.WRITE_ONLY) String signaturePassword) {}
    private static final String ARCHIVE = "ARCHIVE";

    public List<Node> tree(Long actor) {
        if (!archive.canQuery(actor)) throw new ServiceException(403,"无权查看文件库目录");
        Map<Long,Boolean> editable=new HashMap<>();
        return nodes(TenantContextHolder.getRequiredTenantId(),false).stream()
                .filter(n -> ARCHIVE.equals(n.scope()) || editable.computeIfAbsent(n.projectId(),
                        id -> access.hasProjectEditorOrOwner(actor,id))).toList();
    }

    public List<Node> moveTree(Long actor) {
        var scopes = moveAccess.scopes(actor);
        if (scopes.isEmpty()) throw new ServiceException(403,"无文件库移动权限");
        var result = new ArrayList<Node>();
        if (scopes.contains(ARCHIVE)) result.add(new Node(0L,0L,"作废文件夹",ARCHIVE,null,true,0));
        for (var node : nodes(TenantContextHolder.getRequiredTenantId(), false))
            if (scopes.contains(node.scope())) result.add(node);
        return result;
    }

    public List<Long> lockLibraries(Long tenant) {
        var projects=jdbc.queryForList("""
            SELECT id FROM dcc_project_code WHERE tenant_id=? AND deleted=0 AND status='ENABLE'
              AND library_scope IN ('QMS','GENERAL') ORDER BY id FOR UPDATE
            """,Long.class,tenant);
        if (projects.size()!=2) throw invalid();
        return projects;
    }

    public Map<Long,Node> lockNodes(Long tenant) {
        var result = new LinkedHashMap<Long,Node>();
        for (var n:nodes(tenant,true)) result.put(n.id(),n);
        return result;
    }

    private void requireManager(Long actor) {
        if (!archive.canManageLibrary(actor)) throw new ServiceException(403,"仅文控或管理员可管理文件库目录");
    }

    private List<Node> nodes(Long tenant, boolean lock) {
        return jdbc.query("""
            SELECT d.id,d.parent_id,d.name,d.project_code_id,d.in_archive,p.library_scope,p.project_name,
              (SELECT COUNT(*) FROM dcc_project_file_placement l JOIN dcc_controlled_file f
                ON f.tenant_id=l.tenant_id AND f.id=l.controlled_file_id AND f.deleted=0
                WHERE l.tenant_id=d.tenant_id AND l.project_folder_id=d.id AND l.deleted=0) files
            FROM dcc_project_folder d JOIN dcc_project_code p ON d.project_code_id=p.id AND p.tenant_id=d.tenant_id
            WHERE d.tenant_id=? AND d.deleted=0 AND d.active=1 AND p.deleted=0 AND p.status='ENABLE'
              AND p.library_scope IN ('QMS','GENERAL') ORDER BY d.sort_order,d.id
            """ + (lock ? " FOR UPDATE" : ""), (r,i) -> new Node(r.getLong("id"),r.getLong("parent_id"),
                r.getString("name"),r.getBoolean("in_archive") ? ARCHIVE : r.getString("library_scope"),
                r.getLong("project_code_id"),!r.getBoolean("in_archive") && r.getLong("parent_id")==0
                && r.getString("project_name").equals(r.getString("name")),r.getInt("files")),tenant);
    }

    public static String path(Map<Long,Node> nodes, Node node) {
        var names = new ArrayDeque<String>();
        var seen = new HashSet<Long>();
        String scope = node.scope();
        while (true) {
            if (node==null || !scope.equals(node.scope()) || !seen.add(node.id())) throw invalid();
            names.addFirst(node.name());
            if (node.parentId()==0) break;
            node=nodes.get(node.parentId());
        }
        if (ARCHIVE.equals(scope)) names.addFirst("作废文件夹");
        return String.join(" / ",names);
    }

    static Set<Long> subtree(Collection<Node> nodes, Long id) {
        Map<Long,List<Long>> children = new HashMap<>();
        for (var n:nodes) children.computeIfAbsent(n.parentId(), k -> new ArrayList<>()).add(n.id());
        var ids = new LinkedHashSet<Long>();
        var queue = new ArrayDeque<Long>();
        queue.add(id);
        while (!queue.isEmpty()) {
            Long next = queue.remove();
            if (!ids.add(next)) throw invalid();
            queue.addAll(children.getOrDefault(next,List.of()));
        }
        return ids;
    }

    static void validateMove(Node source, Node target, String scope, Set<Long> ids) {
        if (source.root()
                || (target==null ? !ARCHIVE.equals(scope) : !target.scope().equals(scope) || ids.contains(target.id()))
                || source.scope().equals(scope) && source.parentId().equals(target==null ? 0L : target.id())) throw invalid();
    }

    private static ServiceException invalid() {
        return new ServiceException(400,"目录已变化或目标位置无效，请刷新后重新选择");
    }

    @Transactional(rollbackFor=Exception.class, isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void change(Long actor, Change c) {
        if (!"MOVE".equals(c.action())) requireManager(actor);
        reasons.validateReason(c.reason());
        Long tenant=TenantContextHolder.getRequiredTenantId();
        var projects=lockLibraries(tenant);
        var nodes=lockNodes(tenant);
        Node source=nodes.get(c.id());
        boolean create="CREATE".equals(c.action()), edit="RENAME".equals(c.action());
        boolean delete="DELETE".equals(c.action()), move="MOVE".equals(c.action());
        if (!create && !edit && !delete && !move || create && c.id()!=null || !create && (source==null || source.root())) throw invalid();
        if (!create && !ARCHIVE.equals(source.scope())) access.assertProjectEditorOrOwner(actor,source.projectId());
        if (edit && !ARCHIVE.equals(source.scope()) || create && !ARCHIVE.equals(c.scope())) throw invalid();
        Long parent=delete || edit ? source.parentId() : c.parentId();
        Node target=nodes.get(parent);
        if (parent==null || parent!=0 && target==null || create && target!=null && !ARCHIVE.equals(target.scope())) throw invalid();
        Set<Long> ids=create ? Set.of() : subtree(nodes.values(),source.id());
        if (move) {
            validateMove(source,target,c.scope(),ids);
            if (ids.stream().anyMatch(key -> !nodes.get(key).scope().equals(source.scope())))
                throw invalid();
            moveAccess.require(actor, source.scope(), target == null ? ARCHIVE : target.scope());
        }
        if (move && ARCHIVE.equals(source.scope()) && !ARCHIVE.equals(c.scope())
                && !new NamedParameterJdbcTemplate(jdbc).queryForList("""
                    SELECT f.id FROM dcc_project_file_placement l JOIN dcc_controlled_file f
                      ON f.tenant_id=l.tenant_id AND f.id=l.controlled_file_id AND f.deleted=0
                    WHERE l.tenant_id=:tenant AND l.deleted=0 AND l.project_folder_id IN (:ids)
                      AND f.status IN ('OBSOLETE','SUPERSEDED') FOR UPDATE
                    """, Map.of("tenant",tenant,"ids",ids),Long.class).isEmpty())
            throw new ServiceException(400,"目录含已作废或已替换的文件，不能移回普通文件夹");
        String scope=delete || edit ? source.scope() : c.scope();
        if (move && !ARCHIVE.equals(scope)) access.assertProjectEditorOrOwner(actor,target.projectId());
        String name=create || edit ? Objects.toString(c.name(),"").trim() : source.name();
        if (name.isBlank() || name.length()>128 || name.contains("/") || name.contains("\\")) throw invalid();
        if (!delete && nodes.values().stream().anyMatch(n -> !n.id().equals(c.id()) && n.scope().equals(scope)
                && n.parentId().equals(parent) && n.name().trim().equalsIgnoreCase(name)))
            throw new ServiceException(400,"目标位置已有同名文件夹");
        String before=create ? "" : path(nodes,source);
        String destination=delete ? "" : target==null ? "作废文件夹" : path(nodes,target);
        int files=ids.stream().mapToInt(id -> nodes.get(id).files()).sum();
        if (delete && (ids.size()!=1 || files!=0 || maintenance.hasFileOccupancy(tenant,source.projectId(),source.id())
                || !jdbc.queryForList("SELECT id FROM dcc_project_file_reference WHERE tenant_id=? AND folder_id=? FOR UPDATE",
                Long.class,tenant,c.id()).isEmpty() || !jdbc.queryForList("SELECT id FROM dcc_project_folder WHERE tenant_id=? AND parent_id=? AND deleted=0 FOR UPDATE",
                Long.class,tenant,c.id()).isEmpty())) throw new ServiceException(400,"仅允许删除没有子目录、文件或引用的空文件夹");
        String version=UUID.randomUUID().toString();
        var facts=new LinkedHashMap<String,Object>();
        facts.put("actor",actor);
        facts.put("roles",jdbc.queryForList("""
                SELECT r.code FROM system_user_role u JOIN system_role r ON r.id=u.role_id AND r.tenant_id=u.tenant_id
                WHERE u.user_id=? AND u.tenant_id=? AND u.deleted=0 AND r.deleted=0 AND r.status=0 ORDER BY r.code
                """,String.class,actor,tenant));
        facts.put("action",c.action());
        facts.put("from",before);
        facts.put("to",delete ? "" : destination+" / "+name);
        facts.put("parentId",parent);
        facts.put("scope",scope);
        facts.put("folderIds",ids);
        facts.put("files",files);
        if (move || delete) {
            if (!before.equals(c.expectedPath()) || !destination.equals(c.targetPath())
                    || !Objects.equals(c.folders(),ids.size()-1) || !Objects.equals(c.files(),files)) throw invalid();
            facts.put("signatureId",signer.sign(signatures,actor,c.action(),c.id().toString(),version,
                    JsonUtils.toJsonString(facts),c.reason().trim(),c.signaturePassword()));
        }
        Long id=c.id();
        if (create) {
            // 作废根是虚拟节点。新目录只借用本租户文件库的外键，不改变文件状态。
            var row=new DccProjectFolderDO();
            row.setTenantId(tenant);
            row.setProjectCodeId(target==null ? projects.get(0) : target.projectId());
            row.setName(name);
            row.setActive(true);
            row.setSortOrder(0);
            row.setInArchive(true);
            row.setParentId(parent);
            if (folders.insert(row)!=1 || row.getId()==null) throw invalid();
            id=row.getId();
        } else if (delete) {
            if (jdbc.update("UPDATE dcc_project_folder SET deleted=1,active=0 WHERE tenant_id=? AND id=? AND deleted=0",tenant,id)!=1) throw invalid();
        } else if (edit) {
            if (jdbc.update("UPDATE dcc_project_folder SET name=? WHERE tenant_id=? AND id=?",name,tenant,id)!=1) throw invalid();
        } else {
            boolean restoring = ARCHIVE.equals(source.scope()) && !ARCHIVE.equals(scope);
            if (!ARCHIVE.equals(scope) && (ids.stream().anyMatch(key -> !target.projectId().equals(nodes.get(key).projectId()))
                    || restoring && !new NamedParameterJdbcTemplate(jdbc).queryForList("""
                        SELECT controlled_file_id FROM dcc_project_file_placement
                        WHERE tenant_id=:tenant AND project_folder_id IN (:ids) AND deleted=0 AND project_code_id<>:project
                        FOR UPDATE
                        """,Map.of("tenant",tenant,"ids",ids,"project",target.projectId()),Long.class).isEmpty()))
                reassign(tenant,ids,target.projectId());
            var params=Map.of("tenant",tenant,"ids",ids,"archive",ARCHIVE.equals(scope),"id",id,"parent",parent);
            new NamedParameterJdbcTemplate(jdbc).update("""
                UPDATE dcc_project_folder SET in_archive=:archive,parent_id=CASE WHEN id=:id THEN :parent ELSE parent_id END
                WHERE tenant_id=:tenant AND id IN (:ids)
                """,params);
            if (restoring && files > 0) storage.restoreArchivePlacements(actor, target.projectId(), ids);
        }
        audit.append(GxpAuditCommand.builder().operationId("dcc.project-folder."+(create?"create":delete?"delete":"update"))
                .subjectId("DCC_PROJECT_FOLDER:"+id).subjectVersion(version).reason(c.reason().trim())
                .source("DccLibraryTreeService.change").idempotencyKey("DCC:FOLDER:"+version)
                .beforeState(GxpAuditStateEnvelope.builder().state(create?"ABSENT":"PRESENT").objectVersion(version)
                        .canonicalJson(create?"{}":JsonUtils.toJsonString(source)).build())
                .afterState(GxpAuditStateEnvelope.builder().state(delete?"VOIDED":"PRESENT").objectVersion(version)
                        .canonicalJson(JsonUtils.toJsonString(facts)).build()).build());
    }

    // 跨库移回需同步正式位置和文件身份。禁止把同一版本链拆给两个文件库。
    private void reassign(Long tenant, Set<Long> ids, Long project) {
        var db=new NamedParameterJdbcTemplate(jdbc);
        var params=new HashMap<String,Object>();
        params.put("tenant",tenant);
        params.put("ids",ids);
        params.put("project",project);
        var masters=db.queryForList("""
            SELECT f.master_id FROM dcc_controlled_file f JOIN dcc_project_file_placement l
              ON l.tenant_id=f.tenant_id AND l.controlled_file_id=f.id AND l.deleted=0
            WHERE f.tenant_id=:tenant AND f.deleted=0 AND l.project_folder_id IN (:ids) FOR UPDATE
            """,params,Long.class);
        if (!masters.isEmpty()) {
            if (masters.contains(null)) throw invalid();
            params.put("masters",new HashSet<>(masters));
            if (!db.queryForList("""
                SELECT f.id FROM dcc_controlled_file f LEFT JOIN dcc_project_file_placement l
                  ON l.tenant_id=f.tenant_id AND l.controlled_file_id=f.id AND l.deleted=0
                WHERE f.tenant_id=:tenant AND f.master_id IN (:masters) AND f.deleted=0
                  AND (l.id IS NULL OR l.project_folder_id NOT IN (:ids)) FOR UPDATE
                """,params,Long.class).isEmpty()) throw new ServiceException(400,"同一文件的版本分布在其他位置，不能拆分移入另一文件库");
            db.update("UPDATE dcc_controlled_file SET dcc_project_code_id=:project WHERE tenant_id=:tenant AND master_id IN (:masters) AND deleted=0",params);
            db.update("UPDATE dcc_controlled_file_master SET dcc_project_code_id=:project WHERE tenant_id=:tenant AND id IN (:masters)",params);
            db.update("UPDATE dcc_controlled_file_name_claim SET dcc_project_code_id=:project WHERE tenant_id=:tenant AND master_id IN (:masters) AND deleted=0",params);
        }
        db.update("UPDATE dcc_project_file_placement SET project_code_id=:project WHERE tenant_id=:tenant AND project_folder_id IN (:ids) AND deleted=0",params);
        db.update("UPDATE dcc_project_folder_storage_mapping SET project_code_id=:project WHERE tenant_id=:tenant AND project_folder_id IN (:ids) AND deleted=0",params);
        db.update("UPDATE dcc_project_folder SET project_code_id=:project WHERE tenant_id=:tenant AND id IN (:ids)",params);
    }
}
