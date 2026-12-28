package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileIdentityUpdateReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileNameClaimMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccSourceNameReservationMapper;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileStatusEnum;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignment.DccProjectCodeAssignmentAuthorization;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.assignmentaudit.DccProjectCodeMetadataChangeCommand;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.*;

/** Corrects the effective version's labels while retaining storage and evidence identities. */
@Service
public class DccControlledFileIdentityService {
    @Resource private PermissionApi permissionApi;
    @Resource(name = "dccControlledFileMapper") private DccControlledFileMapper files;
    @Resource private DccControlledFileQueryService queryService;
    @Resource private DccControlledFileMasterMapper masters;
    @Resource private DccControlledFileNameClaimMapper claims;
    @Resource private DccSourceNameReservationMapper reservations;
    @Resource private DccControlledFileVersionPolicy versionPolicy;
    @Resource private DccControlledFilePendingActionGuard pendingActionGuard;
    @Resource private DccProjectCodeMetadataChangeAuditService audit;

    @Transactional(rollbackFor = Exception.class)
    public void updateIdentity(Long actor, Long id, DccControlledFileIdentityUpdateReqVO request) {
        if (actor == null || !permissionApi.hasAnyRoles(actor, DccControlledFileMetadataUpdateService.DOC_CONTROL_ROLE_CODE)) {
            throw exception(CONTROLLED_FILE_METADATA_UPDATE_NOT_ALLOWED);
        }
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var selected = files.selectById(id);
        if (selected == null || selected.getMasterId() == null || !tenant.equals(selected.getTenantId())) {
            throw exception(CONTROLLED_FILE_NOT_EXISTS);
        }
        var master = masters.selectByIdAndTenantForUpdate(tenant, selected.getMasterId());
        if (master == null || !tenant.equals(master.getTenantId()) || !selected.getMasterId().equals(master.getId())) {
            throw exception(CONTROLLED_FILE_NOT_EXISTS);
        }
        var chain = files.selectListByMasterIdForUpdate(master.getId());
        var before = chain.stream().filter(file -> id.equals(file.getId()) && tenant.equals(file.getTenantId())
                        && master.getId().equals(file.getMasterId()))
                .findFirst().orElseThrow(() -> exception(CONTROLLED_FILE_NOT_EXISTS));
        if (!queryService.canViewSourceFileName(actor, before)) {
            throw exception(CONTROLLED_FILE_ACCESS_DENIED);
        }
        if (!DccControlledFileStatusEnum.ACTIVE.getStatus().equals(before.getStatus())
                || !Objects.equals(id, master.getCurrentActiveControlledFileId())) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "仅可修改当前生效的受控文件");
        }
        if (request == null || !Objects.equals(before.getFileName(), request.getExpectedFileName())
                || !Objects.equals(before.getFileNumber(), request.getExpectedFileNumber())
                || !Objects.equals(before.getVersionNo(), request.getExpectedVersionNo())) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "文件信息已变化，请刷新列表后重新修改");
        }
        var changes = buildChanges(before, request, chain);
        pendingActionGuard.assertNoPendingBusinessAction(before);
        boolean numberChanged = changes.getFileNumber() != null;
        if ((numberChanged || changes.getVersionNo() != null)
                && reservations.countAffectedLegacyEvidence(tenant, master.getId(), id, numberChanged) > 0) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "该编号或版本号已用于历史原件核验，不能直接修改");
        }
        boolean scopedImport = StrUtil.isNotBlank(master.getImportVariant())
                && DccControlledFileHistoricalImportService.SOURCE.equals(before.getImportSource());
        String variant = null;
        if (scopedImport && (numberChanged || changes.getVersionNo() != null)) {
            String name = before.getSourceOriginalFileName();
            String number = numberChanged ? changes.getFileNumber() : before.getFileNumber();
            String version = changes.getVersionNo() == null ? before.getVersionNo() : changes.getVersionNo();
            if (files.lockUploadCandidates(tenant, master.getDccProjectCodeId(), master.getFileTypeTaxonomyLeafId(), name)
                    .stream().anyMatch(row -> !id.equals(row.getId())
                            && DccControlledImportIdentity.matches(row, number, version, name)))
                throw exception(CONTROLLED_IMPORT_DUPLICATE);
            variant = DccControlledImportIdentity.variant(version, name);
        }
        if (changes.getFileName() != null) {
            validateName(tenant, master, changes.getFileName());
        }
        if (numberChanged) {
            validateNumber(tenant, master, changes.getFileNumber());
        }
        try {
            if (numberChanged) {
                updateNumberClaim(tenant, actor, master, changes.getFileNumber());
            }
            if (changes.getFileName() != null || numberChanged || variant != null) {
                var masterChanges = DccControlledFileMasterDO.builder().id(master.getId())
                        .fileName(changes.getFileName()).fileNumber(changes.getFileNumber())
                        .normalizedFileNumber(changes.getFileNumber()).importVariant(variant).build();
                if (masters.updateById(masterChanges) != 1) {
                    throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "文件主记录保存失败");
                }
            }
            if (files.updateById(changes) != 1) {
                throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "文件信息保存失败");
            }
        } catch (DuplicateKeyException conflict) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "文件编号或版本号已被占用，请刷新后重试");
        }
        var after = BeanUtil.copyProperties(before, DccControlledFileDO.class);
        BeanUtil.copyProperties(changes, after, CopyOptions.create().ignoreNullValue());
        audit.recordMetadataChange(new DccProjectCodeMetadataChangeCommand(actor,
                DccProjectCodeAssignmentAuthorization.docControlDirect(before.getDccProjectCodeId()),
                before, after, "文控修改文件信息"));
    }

    private DccControlledFileDO buildChanges(DccControlledFileDO before, DccControlledFileIdentityUpdateReqVO request,
                                             List<DccControlledFileDO> chain) {
        var changes = DccControlledFileDO.builder().id(before.getId()).build();
        if (!Objects.equals(before.getFileName(), request.getFileName())) {
            String name = StrUtil.trimToNull(request.getFileName());
            if (name == null || name.length() > 256 || name.chars().anyMatch(Character::isISOControl)) {
                throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "请填写有效的文件名");
            }
            if (!name.equals(before.getFileName())) {
                changes.setFileName(name);
                changes.setTitle(name);
            }
        }
        if (!Objects.equals(before.getFileNumber(), request.getFileNumber())) {
            String input = StrUtil.trim(request.getFileNumber());
            // Historical imports may have mixed-case numbers. Normalize only a new number.
            String number = Objects.equals(input, before.getFileNumber()) ? input : DccControlledImportIdentity.normalize(input);
            if (StrUtil.isBlank(number) || number.length() > 64 || number.chars().anyMatch(Character::isISOControl)) {
                throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "请填写有效的文件编号");
            }
            if (!number.equals(before.getFileNumber())) {
                changes.setFileNumber(number);
            }
        }
        if (!Objects.equals(before.getVersionNo(), request.getVersionNo())) {
            var version = versionPolicy.parse(DccControlledImportIdentity.normalize(request.getVersionNo()));
            if (version == null || version.isWorkingIteration() || version.display().length() > 64
                    || version.majorIdentity().length() > 8) {
                throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "请填写正式版本号，例如 A/1，主版本最多 8 个字符");
            }
            if (!version.display().equals(before.getVersionNo())) {
                if (chain.stream().anyMatch(file -> !before.getId().equals(file.getId())
                        && version.display().equalsIgnoreCase(file.getVersionNo()))) {
                    throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "该文件已存在此版本号，请使用其他版本号");
                }
                changes.setVersionNo(version.display());
                changes.setRevisionCode(version.majorIdentity());
                changes.setIterationNo(version.iterationNo());
            }
        }
        if (changes.getFileName() == null && changes.getFileNumber() == null && changes.getVersionNo() == null) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "请先修改文件名、文件编号或版本号");
        }
        return changes;
    }

    private void validateName(Long tenant, DccControlledFileMasterDO master, String name) {
        var named = masters.selectByCategoryIdAndDirectoryIdAndFileName(master.getCategoryId(), master.getDirectoryId(), name);
        if (named != null && !master.getId().equals(named.getId())) {
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        }
        var nameClaim = claims.selectActiveByName(tenant, name);
        if (nameClaim != null && !master.getId().equals(nameClaim.getMasterId())) {
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        }
        byte[] key = name.getBytes(StandardCharsets.UTF_8);
        var reserved = reservations.lockName(tenant, key);
        if (reserved == null || !Integer.valueOf(1).equals(reserved.getActive())) return;
        boolean ownName = "MODERN".equals(reserved.getReservationKind())
                && master.getId().equals(reserved.getModernMasterId());
        boolean ownLegacyName = "LEGACY_GROUP".equals(reserved.getReservationKind())
                && reservations.verifiedOwnerName(tenant, master.getId(), key) > 0;
        if (!ownName && !ownLegacyName) {
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        }
    }

    private void validateNumber(Long tenant, DccControlledFileMasterDO master, String number) {
        Long project = master.getDccProjectCodeId();
        Long leaf = master.getFileTypeTaxonomyLeafId();
        var numbered = masters.selectByNewLogicalIdentity(tenant, project, leaf, number);
        if (numbered != null && !master.getId().equals(numbered.getId())) {
            throw exception(CONTROLLED_FILE_FILE_NUMBER_CONFLICT);
        }
        byte[] key = number.getBytes(StandardCharsets.UTF_8);
        String hex = HexFormat.of().withUpperCase().formatHex(key);
        var claimed = claims.selectActiveByNumber(tenant, project, leaf, key);
        if ((claimed != null && !master.getId().equals(claimed.getMasterId()))
                || reservations.activeLegacyNumberOwners(tenant, project, leaf, hex, master.getId()) > 0) {
            throw exception(CONTROLLED_FILE_FILE_NUMBER_CONFLICT);
        }
        if (!claims.lockRetainedNumberOwners(tenant, key, master.getId()).isEmpty()
                || !reservations.lockRetainedLegacyNumberOwners(tenant, hex, master.getId()).isEmpty()) {
            throw exception(CONTROLLED_FILE_RETAINED_NUMBER_EXISTS);
        }
    }

    private void updateNumberClaim(Long tenant, Long actor, DccControlledFileMasterDO master, String number) {
        // Keep the original source name and its reservation. Only its current number changes.
        if (StrUtil.isBlank(master.getNormalizedFileNumber())
                || claims.updateActiveNumber(tenant, master.getId(), master.getDccProjectCodeId(),
                        master.getFileTypeTaxonomyLeafId(), master.getNormalizedFileNumber().getBytes(StandardCharsets.UTF_8),
                        number, actor.toString()) != 1) {
            throw exception(CONTROLLED_FILE_IDENTITY_UPDATE_INVALID, "原文件编号的保留记录缺失或不匹配");
        }
    }
}
