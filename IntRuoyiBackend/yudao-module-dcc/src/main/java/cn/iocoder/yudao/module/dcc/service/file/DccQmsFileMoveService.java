package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderDownloadGrantService;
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
    private final DccQmsFolderDownloadGrantService grants;
    private final DccFolderTemplateService folders;
    private final DccQmsFolderDownloadGrantMapper tree;
    private final DccProjectFolderStorageService storage;
    private final DccProjectConfigurationAuditService reasons;
    private final JdbcTemplate jdbc;
    private final DccFolderSignature signer;
    private final ElectronicSignatureService signatures;

    public record Move(Long sourceId, Long targetId, List<Long> fileIds, String reason,
                       @JsonProperty(access=JsonProperty.Access.WRITE_ONLY) String signaturePassword) {}
    record Item(long id, long master, long directory, long category, long type, String number, String name, String version) {}

    private ServiceException stale() {
        return new ServiceException(400, "目录或文件已变化，请刷新后选择同一文件夹内的当前生效文件");
    }

    private String path(Map<Long,DccQmsFolderDownloadGrantMapper.Folder> nodes, Long id) {
        var seen = new HashSet<Long>();
        var names = new ArrayDeque<String>();
        while (id != null && id > 0) {
            var node = nodes.get(id);
            if (node == null || !seen.add(id)) throw stale();
            names.addFirst(node.name());
            id = node.parentId();
        }
        if (!Long.valueOf(0).equals(id) || names.isEmpty()) throw stale();
        return String.join(" / ", names);
    }

    @Transactional(rollbackFor = Exception.class)
    public void move(Long actor, Long projectId, Move input) {
        if (!grants.canManage(actor)) throw new ServiceException(403, "仅有效文控可批量移动文件");
        access.assertProjectEditorOrOwner(actor, projectId);
        if (input == null || input.sourceId() == null || input.targetId() == null || input.sourceId().equals(input.targetId())
                || input.fileIds() == null || input.fileIds().isEmpty() || input.fileIds().size() > 200
                || input.fileIds().stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(input.fileIds()).size() != input.fileIds().size()) throw stale();
        reasons.validateReason(input.reason());
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var project = projects.selectByIdForUpdate(projectId);
        if (!DccQmsFolderAccessService.isEnabledQms(project)) throw stale();
        folders.requireProjectFolderForUpdate(projectId, input.sourceId());
        var target = folders.requireProjectFolderForUpdate(projectId, input.targetId());
        var nodes = new HashMap<Long,DccQmsFolderDownloadGrantMapper.Folder>();
        tree.folders(tenant, projectId).forEach(n -> nodes.put(n.id(), n));
        var facts = new LinkedHashMap<String,Object>();
        facts.put("from", path(nodes,input.sourceId()));
        facts.put("to", path(nodes,input.targetId()));
        facts.put("sourceId",input.sourceId());
        facts.put("targetId",input.targetId());
        facts.put("reason", input.reason().trim());
        var items = new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT f.id,f.master_id,f.directory_id,f.category_id,f.file_type_taxonomy_id,
                       f.file_number,f.file_name,f.version_no
                FROM dcc_controlled_file f
                JOIN dcc_controlled_file_master m ON m.tenant_id=f.tenant_id AND m.id=f.master_id AND m.deleted=0
                  AND m.dcc_project_code_id=f.dcc_project_code_id AND m.current_active_controlled_file_id=f.id
                  AND m.directory_id=f.directory_id AND m.category_id=f.category_id
                  AND m.file_type_taxonomy_leaf_id=f.file_type_taxonomy_id
                JOIN dcc_project_file_placement l ON l.tenant_id=f.tenant_id AND l.controlled_file_id=f.id
                  AND l.project_code_id=f.dcc_project_code_id AND l.storage_directory_id=f.directory_id AND l.deleted=0
                WHERE f.tenant_id=:tenant AND f.dcc_project_code_id=:project AND l.project_folder_id=:source
                  AND f.id IN (:ids) AND f.deleted=0 AND f.status='ACTIVE'
                  AND f.controlled_time IS NOT NULL AND f.activated_time IS NOT NULL
                ORDER BY f.id FOR UPDATE
                """, Map.of("tenant",tenant,"project",projectId,"source",input.sourceId(),"ids",input.fileIds()),
                (r,i) -> new Item(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4),r.getLong(5),
                        r.getString(6),r.getString(7),r.getString(8)));
        if (items.size() != input.fileIds().size() || items.stream().map(Item::id).distinct().count() != items.size()) throw stale();
        facts.put("files", items);
        String version = UUID.randomUUID().toString();
        facts.put("signatureId", signer.sign(signatures,actor,"MOVE_FILES",input.sourceId().toString(),version,
                JsonUtils.toJsonString(facts),input.reason().trim(),input.signaturePassword()));
        var destinations = new HashMap<Long,Long>();
        for (var item : items) {
            Long directory = destinations.computeIfAbsent(item.category(), category ->
                    storage.resolveQmsMove(actor,project,target,category,item.type()).storageDirectoryId);
            if (jdbc.update("""
                    UPDATE dcc_project_file_placement SET project_folder_id=?,storage_directory_id=?
                    WHERE tenant_id=? AND project_code_id=? AND controlled_file_id=? AND project_folder_id=?
                      AND storage_directory_id=? AND deleted=0
                    """,input.targetId(),directory,tenant,projectId,item.id(),input.sourceId(),item.directory()) != 1
                || jdbc.update("""
                    UPDATE dcc_controlled_file SET directory_id=? WHERE tenant_id=? AND id=? AND directory_id=? AND deleted=0
                    """,directory,tenant,item.id(),item.directory()) != 1
                || jdbc.update("""
                    UPDATE dcc_controlled_file_master SET directory_id=? WHERE tenant_id=? AND id=?
                      AND directory_id=? AND current_active_controlled_file_id=? AND deleted=0
                    """,directory,tenant,item.master(),item.directory(),item.id()) != 1) throw stale();
        }
        if (jdbc.update("""
                INSERT INTO system_operate_log (tenant_id,user_id,user_type,type,sub_type,biz_id,action,success,extra)
                VALUES (?,?,?,'QMS文件夹','批量移动文件',?,?,1,?)
                """,tenant,actor,UserTypeEnum.ADMIN.getValue(),input.sourceId(),
                "移动 " + items.size() + " 个文件至文件夹 " + input.targetId(),JsonUtils.toJsonString(facts)) != 1)
            throw new IllegalStateException("文件移动日志写入失败");
    }
}
