package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccLibraryTreeService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccLibraryTreeService.Node;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderSignature;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderTemplateService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class DccQmsFileMoveService {
    private final DccProjectCodeMapper projects;
    private final DccProjectAccessService access;
    private final DccLibraryMoveAccess moveAccess;
    private final DccFolderTemplateService folders;
    private final DccLibraryTreeService tree;
    private final DccProjectFolderStorageService storage;
    private final DccProjectConfigurationAuditService reasons;
    private final JdbcTemplate jdbc;
    private final DccFolderSignature signer;
    private final ElectronicSignatureService signatures;

    public record Move(Long sourceId, Long targetId, String sourceScope, String targetScope, List<Long> fileIds, String reason,
                       @JsonProperty(access=JsonProperty.Access.WRITE_ONLY) String signaturePassword) {}
    record Item(long project, long id, long master, long directory, long category, long type, String number, String name, String version) {}

    private ServiceException stale() {
        return new ServiceException(400, "目录或文件已变化，请刷新后选择同一文件夹内的当前生效文件");
    }

    private Node location(Map<Long,Node> nodes, Long id, String expected) {
        var node = id == 0 ? new Node(0L,0L,"作废文件夹","ARCHIVE",null,true,0) : nodes.get(id);
        if (node == null || !node.scope().equals(expected)) throw stale();
        return node;
    }

    private String path(Map<Long,Node> nodes, Node node) {
        return node.id() == 0 ? node.name() : DccLibraryTreeService.path(nodes,node);
    }

    @Transactional(rollbackFor = Exception.class)
    public void move(Long actor, Move input) {
        if (input == null || input.sourceId() == null || input.targetId() == null || input.sourceId().equals(input.targetId())
                || input.fileIds() == null || input.fileIds().isEmpty() || input.fileIds().size() > 200
                || input.fileIds().stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(input.fileIds()).size() != input.fileIds().size()) throw stale();
        reasons.validateReason(input.reason());
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (input.sourceScope() == null || input.targetScope() == null) throw stale();
        moveAccess.require(actor,input.sourceScope(),input.targetScope());
        var libraries = tree.lockLibraries(tenant);
        var nodes = tree.lockNodes(tenant);
        Node source = location(nodes,input.sourceId(),input.sourceScope());
        Node destination = location(nodes,input.targetId(),input.targetScope());
        boolean fromArchive = "ARCHIVE".equals(source.scope());
        boolean toArchive = "ARCHIVE".equals(destination.scope());
        if (!fromArchive) access.assertProjectEditorOrOwner(actor,source.projectId());
        if (!toArchive && (fromArchive || !destination.projectId().equals(source.projectId())))
            access.assertProjectEditorOrOwner(actor,destination.projectId());
        var project = toArchive ? null : projects.selectByIdForUpdate(destination.projectId());
        var target = toArchive ? null : folders.requireProjectFolderForUpdate(destination.projectId(), destination.id());
        var facts = new LinkedHashMap<String,Object>();
        facts.put("from", path(nodes,source));
        facts.put("to", path(nodes,destination));
        facts.put("sourceScope",source.scope());
        facts.put("targetScope",destination.scope());
        facts.put("sourceId",input.sourceId());
        facts.put("targetId",input.targetId());
        facts.put("reason", input.reason().trim());
        var items = new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT f.id,f.master_id,f.directory_id,f.category_id,f.file_type_taxonomy_id,
                       f.file_number,f.file_name,f.version_no,f.dcc_project_code_id
                FROM dcc_controlled_file f
                JOIN dcc_controlled_file_master m ON m.tenant_id=f.tenant_id AND m.id=f.master_id AND m.deleted=0
                  AND m.dcc_project_code_id=f.dcc_project_code_id AND m.current_active_controlled_file_id=f.id
                  AND m.directory_id=f.directory_id AND m.category_id=f.category_id
                  AND m.file_type_taxonomy_leaf_id=f.file_type_taxonomy_id
                JOIN dcc_project_file_placement l ON l.tenant_id=f.tenant_id AND l.controlled_file_id=f.id
                  AND l.project_code_id=f.dcc_project_code_id AND l.storage_directory_id=f.directory_id AND l.deleted=0
                WHERE f.tenant_id=:tenant AND f.dcc_project_code_id IN (:projects) AND l.project_folder_id=:source
                  AND f.id IN (:ids) AND f.deleted=0 AND f.status='ACTIVE'
                  AND f.controlled_time IS NOT NULL AND f.activated_time IS NOT NULL
                ORDER BY f.id FOR UPDATE
                """, Map.of("tenant",tenant,"projects",fromArchive ? libraries : List.of(source.projectId()),"source",input.sourceId(),"ids",input.fileIds()),
                (r,i) -> new Item(r.getLong(9),r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),
                        r.getString(6),r.getString(7),r.getString(8)));
        if (items.size() != input.fileIds().size() || items.stream().map(Item::id).distinct().count() != items.size()) throw stale();
        facts.put("files", items);
        String version = UUID.randomUUID().toString();
        facts.put("signatureId", signer.sign(signatures,actor,"MOVE_FILES",input.sourceId().toString(),version,
                JsonUtils.toJsonString(facts),input.reason().trim(),input.signaturePassword()));
        var destinations = new HashMap<Long,Long>();
        for (var item : items) {
            long next = toArchive ? item.project() : destination.projectId();
            long directory = toArchive ? item.directory() : destinations.computeIfAbsent(item.category(), category ->
                    storage.resolveLibraryMove(actor,project,target,category,item.type()).storageDirectoryId);
            if (item.project() != next) {
                if (!jdbc.queryForList("""
                        SELECT id FROM dcc_controlled_file WHERE tenant_id=? AND master_id=?
                          AND id<>? AND deleted=0 FOR UPDATE
                        """,Long.class,tenant,item.master(),item.id()).isEmpty())
                    throw new ServiceException(400,"同一文件的版本分布在其他位置，不能拆分移入另一文件库");
                jdbc.update("""
                        UPDATE dcc_controlled_file_name_claim SET dcc_project_code_id=?
                        WHERE tenant_id=? AND master_id=? AND dcc_project_code_id=? AND deleted=0
                        """,next,tenant,item.master(),item.project());
            }
            if (jdbc.update("""
                    UPDATE dcc_project_file_placement SET project_folder_id=?,storage_directory_id=?,project_code_id=?
                    WHERE tenant_id=? AND project_code_id=? AND controlled_file_id=? AND project_folder_id=?
                      AND storage_directory_id=? AND deleted=0
                    """,destination.id(),directory,next,tenant,item.project(),item.id(),source.id(),item.directory()) != 1)
                throw stale();
            if (next == item.project() && directory == item.directory()) continue;
            if (jdbc.update("""
                    UPDATE dcc_controlled_file SET directory_id=?,dcc_project_code_id=?
                    WHERE tenant_id=? AND id=? AND directory_id=? AND dcc_project_code_id=? AND deleted=0
                    """,directory,next,tenant,item.id(),item.directory(),item.project()) != 1
                || jdbc.update("""
                    UPDATE dcc_controlled_file_master SET directory_id=?,dcc_project_code_id=? WHERE tenant_id=? AND id=?
                      AND directory_id=? AND dcc_project_code_id=? AND current_active_controlled_file_id=? AND deleted=0
                    """,directory,next,tenant,item.master(),item.directory(),item.project(),item.id()) != 1) throw stale();
        }
        if (jdbc.update("""
                INSERT INTO system_operate_log (tenant_id,user_id,user_type,type,sub_type,biz_id,action,success,extra)
                VALUES (?,?,?,'文件库','批量移动文件',?,?,1,?)
                """,tenant,actor,UserTypeEnum.ADMIN.getValue(),input.sourceId(),
                "移动 " + items.size() + " 个文件至文件夹 " + input.targetId(),JsonUtils.toJsonString(facts)) != 1)
            throw new IllegalStateException("文件移动日志写入失败");
    }
}
