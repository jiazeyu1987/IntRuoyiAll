package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileHistoricalImportReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectFilePlacementDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectFilePlacementMapper;
import cn.iocoder.yudao.module.dcc.service.file.relations.DccRelationStore;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.DccFolderTemplateService;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum.*;

@Service
public class DccOfflineRevisionService {
    @Resource private DccControlledFileMapper files;
    @Resource private DccControlledFileMasterMapper masters;
    @Resource private DccControlledFileImportPermissionSupport permissions;
    @Resource private DccControlledFileCategoryPermissionSupport categories;
    @Resource private DccControlledFileAssignmentScopeService scope;
    @Resource private DccProjectFilePlacementMapper placements;
    @Resource private DccFolderTemplateService folders;
    @Resource private DccControlledFileNameClaimMapper claims;
    @Resource private DccObsoleteRetentionService retention;
    @Resource private DccControlledContentAdapter adapter;
    @Resource private DccControlledFileObsoleteAuditMapper obsoleteAudit;
    @Resource private DccRelationStore relations;
    @Resource private DccOfflineRevisionSignature signer;
    @Resource private ElectronicSignatureService signatures;
    @Resource private GxpAuditService audit;

    @Resource private cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService projectAccess;

    public record Match(Source source, Long projectId, String libraryScope, String projectName,
                        String projectCode, Long folderId, String folderName) {}

    public List<Match> search(Long actor, String keyword) {
        permissions.requireImporter(actor);
        if (keyword == null || keyword.isBlank() || keyword.length() > 256) throw invalid("请输入文件编号或名称（最多256字）");
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var editable = new HashMap<Long, Boolean>();
        var matches = new ArrayList<Match>();
        long after = 0;
        // Limit the visible results after checking permissions, so inaccessible rows cannot hide a match.
        while (true) {
            var batch = files.searchRevisionCandidates(tenant, keyword.strip(), after);
            for (var file : batch) {
                Long project = file.getDccProjectCodeId();
                if (!editable.computeIfAbsent(project, id -> projectAccess.hasProjectEditorOrOwner(actor, id))
                        || !eligible(actor, project, file)) continue;
                var source = new Source(file.getId(), file.getCategoryId(), file.getFileName(),
                        file.getFileNumber(), file.getVersionNo());
                matches.add(new Match(source, project, file.getLibraryScope(), file.getProjectName(),
                        file.getProjectCode(), file.getFolderId(), file.getFolderName()));
                if (matches.size() == 51) return matches;
            }
            if (batch.size() < 100) return matches;
            after = batch.get(batch.size() - 1).getId();
        }
    }

    public record Source(Long id, Long categoryId, String fileName, String fileNumber, String versionNo) {}
    record Locked(DccControlledFileDO old, DccControlledFileMasterDO master,
                  DccProjectFilePlacementDO location, Long archiveFolderId) {}

    static ServiceException invalid(String reason) {
        return new ServiceException(BAD_REQUEST.getCode(), reason);
    }

    static boolean validate(DccControlledFileHistoricalImportReqVO req) {
        if (req.getPredecessorId() == null) {
            if (req.getSignaturePassword() != null || req.getChangeFormIncluded() != null || req.getChangeForm() != null || req.getFileName() != null
                    || req.getObsoleteFolderId() != null || req.getOriginalFolderId() != null)
                throw invalid("线下升版提交必须选择原受控文件");
            return false;
        }
        if (req.getOriginalFolderId() == null || req.getObsoleteFolderId() == null)
            throw invalid("请选择原目录和作废文件存放目录");
        if (req.getOriginalFolderId().equals(req.getObsoleteFolderId()))
            throw invalid("作废文件存放目录应与原目录不同");
        if (req.getFileName() == null || req.getFileName().isBlank() || req.getFileName().length() > 256)
            throw invalid("请填写新版文件名称");
        if (req.getSignaturePassword() == null || req.getSignaturePassword().isBlank())
            throw invalid("请完成线下升版电子签名");
        if (req.getChangeFormIncluded() == null) throw invalid("请确认正文是否包含文件变更单");
        if (req.getChangeFormIncluded() && req.getChangeForm() != null)
            throw invalid("已确认正文包含文件变更单，请勿重复上传");
        if (!req.getChangeFormIncluded() && (req.getChangeForm() == null || req.getChangeForm().isEmpty()))
            throw invalid("请单独上传文件变更单");
        return true;
    }

    private boolean eligible(Long actor, Long project, DccControlledFileDO file) {
        return file != null && "ACTIVE".equals(file.getStatus()) && file.getCheckedOutBy() == null
                && project.equals(file.getDccProjectCodeId()) && file.getControlledTime() != null
                && TenantContextHolder.getRequiredTenantId().equals(file.getTenantId())
                // Project assignments apply only to project files. Library access is checked by VIEW, EDIT and OBSOLETE below.
                && (categories.isLibrary(project) || scope.isWithinAssignedFileScope(actor, file.getId()))
                && categories.hasFilePermission(file, actor, VIEW)
                && categories.hasFilePermission(file, actor, EDIT)
                && categories.hasFilePermission(file, actor, OBSOLETE);
    }

    public record ArchiveFolder(Long id, Long parentId, String name) {}

    // 仅提供升版所需的目录名称，不授予归档文件查询权限。
    public List<ArchiveFolder> archiveFolders(Long actor, Long predecessorId) {
        permissions.requireImporter(actor);
        var file = files.selectById(predecessorId);
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (file == null || !tenant.equals(file.getTenantId()) || file.getDccProjectCodeId() == null)
            throw invalid("原文件不存在或无权升版");
        Long project = file.getDccProjectCodeId();
        permissions.assertProjectCategory(actor, project, file.getCategoryId());
        if (!eligible(actor, project, file)) throw invalid("原文件已失效、已检出或无权升版");
        var master = masters.selectById(file.getMasterId());
        var location = placements.findFile(predecessorId);
        if (master == null || !tenant.equals(master.getTenantId()) || !project.equals(master.getDccProjectCodeId())
                || !predecessorId.equals(master.getCurrentActiveControlledFileId())
                || !predecessorId.equals(master.getLatestControlledFileId())
                || location == null || !project.equals(location.getProjectCodeId()))
            throw invalid("原文件已变化，请重新选择");
        folders.requireProjectFolder(project, location.getProjectFolderId());
        return loadArchiveFolders(tenant, null);
    }

    private List<ArchiveFolder> loadArchiveFolders(Long tenant, Long lockId) {
        String sql = """
                SELECT d.id,d.parent_id,d.name FROM dcc_project_folder d
                JOIN dcc_project_code p ON p.id=d.project_code_id AND p.tenant_id=d.tenant_id
                WHERE d.tenant_id=? AND d.in_archive=1 AND d.active=1 AND d.deleted=0
                  AND p.deleted=0 AND p.status='ENABLE' AND p.library_scope IN ('QMS','GENERAL')
                """;
        return relations.jdbc().query(sql + (lockId == null ? " ORDER BY d.sort_order,d.id" : " AND d.id=? FOR UPDATE"),
                (rs, i) -> new ArchiveFolder(rs.getLong("id"), rs.getLong("parent_id"), rs.getString("name")),
                lockId == null ? new Object[]{tenant} : new Object[]{tenant, lockId});
    }

    public List<Source> sources(Long actor, Long project, Long folder) {
        permissions.requireEditableProject(actor, project);
        folders.requireProjectFolder(project, folder);
        var ids = placements.listFolder(project, folder).stream()
                .map(DccProjectFilePlacementDO::getControlledFileId).toList();
        if (ids.isEmpty()) return List.of();
        var candidates = files.selectBatchIds(ids).stream().filter(file -> eligible(actor, project, file)).toList();
        if (candidates.isEmpty()) return List.of();
        var current = new HashSet<Long>();
        for (var master : masters.selectBatchIds(candidates.stream().map(DccControlledFileDO::getMasterId).distinct().toList())) {
            if (project.equals(master.getDccProjectCodeId()) && master.getCurrentActiveControlledFileId() != null
                    && master.getCurrentActiveControlledFileId().equals(master.getLatestControlledFileId()))
                current.add(master.getCurrentActiveControlledFileId());
        }
        return candidates.stream().filter(file -> current.contains(file.getId()))
                .map(file -> new Source(file.getId(), file.getCategoryId(), file.getFileName(),
                        file.getFileNumber(), file.getVersionNo())).toList();
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public Locked lock(Long actor, DccControlledFileHistoricalImportReqVO req, String version) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var project = permissions.requireEditableProject(actor, req.getDccProjectCodeId());
        folders.requireProjectFolderForUpdate(project.getId(), req.getOriginalFolderId());
        Long target = req.getObsoleteFolderId();
        if (target == null || target < 0 || (target > 0 && loadArchiveFolders(tenant, target).isEmpty()))
            throw invalid("请选择作废文件夹或其启用的子目录");
        var selected = files.selectById(req.getPredecessorId());
        if (!eligible(actor, project.getId(), selected)) throw invalid("原文件已失效、已检出或无权升版");
        permissions.assertProjectCategory(actor, project.getId(), selected.getCategoryId());
        var master = masters.selectByIdForUpdate(selected.getMasterId());
        var old = files.selectByIdAndTenantForUpdate(tenant, selected.getId());
        if (master == null || !tenant.equals(master.getTenantId()) || !eligible(actor, project.getId(), old) || !master.getId().equals(old.getMasterId())
                || !project.getId().equals(master.getDccProjectCodeId()) || !Objects.equals(selected.getCategoryId(), old.getCategoryId())
                || !old.getId().equals(master.getCurrentActiveControlledFileId())
                || !old.getId().equals(master.getLatestControlledFileId()))
            throw invalid("原文件已有其他版本或正在变更，请刷新后重新选择");
        var location = placements.findFile(old.getId());
        if (location == null || !project.getId().equals(location.getProjectCodeId())
                || !old.getDirectoryId().equals(location.getStorageDirectoryId())
                || !req.getOriginalFolderId().equals(location.getProjectFolderId()))
            throw invalid("原文件存放位置已变化，请重新选择");
        if (!files.selectProjectReferenceIdsForUpdate(tenant, master.getId()).isEmpty())
            throw invalid("原文件仍有项目引用，请按文控规则先解除引用");
        if (files.selectListByMasterIdForUpdate(master.getId()).stream().anyMatch(row ->
                version.equals(row.getVersionNo()) || "CONTROLLED_PENDING_EFFECTIVE".equals(row.getStatus())))
            throw invalid("版本号已使用或存在待生效的版本");
        return new Locked(old, master, location, target);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public ElectronicSignatureResult sign(Locked locked, Long actor, DccControlledFileHistoricalImportReqVO req,
            String number, String version, String payloadHash, String sourceHash, List<String> attachmentHashes) {
        var facts = new LinkedHashMap<String,Object>();
        facts.put("original", snapshot(locked.old()));
        facts.put("originalFolder", locked.location().getProjectFolderId());
        facts.put("obsoleteFolder", locked.archiveFolderId());
        facts.put("newFolder", req.getProjectFolderId());
        facts.put("newName", req.getFileName().trim());
        facts.put("newNumber", number);
        facts.put("newVersion", version);
        facts.put("category", req.getCategoryId());
        facts.put("sourceName", req.getFile().getOriginalFilename());
        facts.put("sourceSha256", sourceHash);
        facts.put("changeFormIncluded", req.getChangeFormIncluded());
        facts.put("materialHashes", attachmentHashes);
        if (req.getChangeForm() != null) {
            facts.put("changeFormName", req.getChangeForm().getOriginalFilename());
            facts.put("changeFormSha256", attachmentHashes.get(attachmentHashes.size()-1));
        }
        return signer.sign(signatures, actor, locked.old().getId(), payloadHash, facts, req.getSignaturePassword());
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void prepareIdentity(Locked locked, LocalDateTime now) {
        var old = locked.old();
        retention.retain(old.getTenantId(), old.getMasterId(), now);
        if (locked.master().getImportVariant() != null && !locked.master().getImportVariant().isBlank()
                && claims.archiveImportClaim(old.getTenantId(), old.getMasterId(), old.getId()) != 1)
            throw invalid("原版名称和编号登记不完整，无法作废");
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void retire(Locked locked, DccControlledFileDO next, Long newFolder, Long actor, LocalDateTime now,
                       ElectronicSignatureResult signature) {
        var old = locked.old();
        var location = locked.location();
        String reason = "线下升版提交，新版 " + next.getVersionNo();
        if (files.updateById(DccControlledFileDO.builder().id(old.getId()).status("OBSOLETE")
                .obsoletedBy(actor).obsoletedTime(now)
                .obsoleteReason(reason).supersededByFileId(next.getId()).build()) != 1
                || obsoleteAudit.insert(DccControlledFileObsoleteAuditDO.builder().controlledFileId(old.getId())
                .operatorId(actor).statusBefore("ACTIVE").statusAfter("OBSOLETE").obsoleteReason(reason).build()) != 1)
            throw invalid("原受控文件作废失败");
        var moved = new DccProjectFilePlacementDO();
        moved.setId(location.getId());
        // 作废目录是逻辑归档位置。保留原项目、存储目录和签名对应的原始文件。
        moved.setProjectFolderId(locked.archiveFolderId());
        if (placements.updateById(moved) != 1)
            throw invalid("作废文件目录移动失败");
        adapter.recordObsoleted(old, actor, reason, "dcc-offline-obsolete:" + old.getId());
        var jdbc = relations.jdbc();
        if (jdbc.update("""
                UPDATE dcc_current_file_relation_set SET controlled_file_id=?, row_version=row_version+1
                WHERE tenant_id=? AND source_master_id=? AND controlled_file_id=?
                """, next.getId(), old.getTenantId(), old.getMasterId(), old.getId()) != 1)
            throw invalid("原文件的当前关联记录不一致，无法升版");
        audit.append(GxpAuditCommand.builder().operationId("dcc.file.offline-revision")
                .subjectId("DCC_FILE:" + next.getId()).subjectVersion(next.getVersionNo()).reason(reason)
                .signatureRecordId(signature.signatureId().toString()).signatureContentHash(signature.contentHash())
                .source("DccOfflineRevisionService.retire").idempotencyKey("DCC:OFFLINE:" + next.getId())
                .beforeState(state(old, Map.of("file", snapshot(old), "folder", location.getProjectFolderId())))
                .afterState(state(next, Map.of("file", snapshot(next), "folder", newFolder, "obsoleteFolder", locked.archiveFolderId(),
                        "changeForm", next.getChangeDescription(), "actor", actor, "signedAt", signature.signedAt(),
                        "signatureId", signature.signatureId(), "payloadHash", signature.subjectVersion()))).build());
    }

    private GxpAuditStateEnvelope state(DccControlledFileDO file, Map<String,Object> facts) {
        return GxpAuditStateEnvelope.builder().state("PRESENT").objectVersion(file.getVersionNo())
                .canonicalJson(JsonUtils.toJsonString(facts)).build();
    }

    private Map<String,Object> snapshot(DccControlledFileDO file) {
        return Map.of("id", file.getId(), "name", file.getFileName(), "number", file.getFileNumber(),
                "version", file.getVersionNo(), "master", file.getMasterId());
    }
}
