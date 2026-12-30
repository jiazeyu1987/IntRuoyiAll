package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileNameClaimDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileNameClaimMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMasterMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NAME_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SUBMIT_REQUIRED_METADATA_MISSING;

/**
 * Owns the minimum tenant-wide name reservation used by DCC uploads.
 */
@Service
@Validated
public class DccControlledFileNameClaimService {

    @Resource
    private DccControlledFileNameClaimMapper claimMapper;
    @Resource private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccSourceNameReservationMapper reservationMapper;
    @Resource private DccControlledFileMasterMapper masterMapper;
    @Resource(name = "dccControlledFileMapper") private DccControlledFileMapper fileMapper;
    @Resource private cn.iocoder.yudao.module.dcc.dal.mysql.protection.DccControlledFileTemporaryFileMapper temporaryFileMapper;

    /** Informational new-chain preflight; final reservation still uses transactional locked reads. */
    @Transactional(readOnly=true)
    public void requireNumberAvailableForNewFile(String number) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (StrUtil.isBlank(number) || number.length()>128) throw new IllegalArgumentException("formal file number is required");
        byte[] key = number.getBytes(StandardCharsets.UTF_8);
        if (claimMapper.countRetainedNumberOwners(tenant,key)>0
                || reservationMapper.countRetainedLegacyNumberOwners(tenant,java.util.HexFormat.of().withUpperCase().formatHex(key))>0)
            throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_RETAINED_NUMBER_EXISTS);
    }

    /** Also releases reservations left by rejected, never-controlled uploads before this rule existed. */
    @Transactional(rollbackFor=Exception.class)
    public cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketCreated preflightNewSourceName(Long userId,Long categoryId,
            Long projectId,Long leafId,String originalName,String scopedSessionId,String bodySha256) {
        Long tenant=TenantContextHolder.getRequiredTenantId();
        if(userId==null || categoryId==null || projectId==null || leafId==null || StrUtil.isBlank(originalName)
                || StrUtil.isBlank(scopedSessionId) || StrUtil.isBlank(bodySha256))
            throw exception(CONTROLLED_FILE_SUBMIT_REQUIRED_METADATA_MISSING);
        if(originalName.codePointCount(0,originalName.length())>256 || originalName.indexOf('/')>=0 || originalName.indexOf('\\')>=0)
            throw new IllegalArgumentException("full source filename must be a basename of at most 256 characters");
        requireHistoricalSourcesVerified(tenant);
        var reservation=reservationMapper.readName(tenant,originalName.getBytes(StandardCharsets.UTF_8));
        if(reservation!=null && Integer.valueOf(1).equals(reservation.getActive()) && "LEGACY_GROUP".equals(reservation.getReservationKind()))
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        var occupied=claimMapper.selectActiveByName(tenant,originalName);
        if (occupied != null && releasePreviousOwner(tenant, occupied.getMasterId())) {
            reservation=reservationMapper.readName(tenant,originalName.getBytes(StandardCharsets.UTF_8));
            occupied=claimMapper.selectActiveByName(tenant,originalName);
        }
        if(occupied==null) {
            requireNoImportedName(tenant, originalName);
            if(reservation!=null && Integer.valueOf(1).equals(reservation.getActive()))throw new IllegalStateException("active name reservation has no modern claim");
            return null;
        }
        var candidates=temporaryFileMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO>()
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getTenantId,tenant)
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getUploaderId,userId)
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getCategoryId,categoryId)
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getSessionId,scopedSessionId)
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getPurpose,"SOURCE")
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getStatus,"BOUND")
                .eq(cn.iocoder.yudao.module.dcc.dal.dataobject.protection.DccControlledFileTemporaryFileDO::getCleanupStatus,"BOUND"));
        var exact=candidates.stream().filter(row->originalName.equals(row.getOriginalFileName()) && bodySha256.equals(row.getFileSha256())).toList();
        if(exact.size()!=1)throw exception(CONTROLLED_FILE_NAME_EXISTS);
        var ticket=exact.get(0);var draft=ticket.getBoundControlledFileId()==null?null:fileMapper.selectById(ticket.getBoundControlledFileId());
        var master=occupied.getMasterId()==null?null:masterMapper.selectById(occupied.getMasterId());
        if(draft==null || master==null || !Objects.equals(tenant,occupied.getTenantId()) || !Objects.equals(tenant,master.getTenantId())
                || !Objects.equals(tenant,draft.getTenantId()) || !Objects.equals(draft.getMasterId(),master.getId())
                || !Objects.equals(userId,draft.getRequesterId()) || !"NEW".equals(draft.getChangeType()) || !"WORKING".equals(draft.getStatus())
                || StrUtil.isNotBlank(draft.getProcessInstanceId()) || draft.getControlledTime()!=null
                || master.getLatestControlledFileId()!=null || master.getCurrentActiveControlledFileId()!=null
                || !Objects.equals(projectId,draft.getDccProjectCodeId()) || !Objects.equals(projectId,master.getDccProjectCodeId())
                || !Objects.equals(projectId,occupied.getDccProjectCodeId()) || !Objects.equals(leafId,draft.getFileTypeTaxonomyId())
                || !Objects.equals(leafId,master.getFileTypeTaxonomyLeafId()) || !Objects.equals(leafId,occupied.getFileTypeTaxonomyLeafId())
                || !Objects.equals(categoryId,draft.getCategoryId()) || !Objects.equals(draft.getFileNumber(),master.getNormalizedFileNumber())
                || !Objects.equals(draft.getFileNumber(),occupied.getNormalizedFileNumber()) || !originalName.equals(draft.getSourceOriginalFileName())
                || !bodySha256.equals(draft.getSourceSha256()) || StrUtil.isBlank(draft.getCreationIdempotencyKey())
                || StrUtil.isBlank(draft.getCreationPayloadHash()) || ticket.getStorageFileId()==null || StrUtil.isBlank(ticket.getUploadTicket()))
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        return new cn.iocoder.yudao.module.dcc.service.upload.DccUploadTicketCreated(ticket.getUploadTicket(),ticket.getSessionId(),ticket.getPurpose(),ticket.getStatus(),
                ticket.getExpireTime(),ticket.getStorageFileId(),ticket.getOriginalFileName(),ticket.getContentType(),ticket.getFileSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void claim(Long tenantId, String fileName, Long masterId) {
        throw new IllegalStateException("name-only reservation is retired; original source name and complete number identity require claimIdentity");
    }

    private void requireNoImportedName(Long tenant, String name) {
        if (!claimMapper.lockImportedName(tenant, name.getBytes(StandardCharsets.UTF_8)).isEmpty())
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
    }

    public boolean hasArchivedImportNumber(Long tenant, Long master, String number) {
        assertTenant(tenant);
        return claimMapper.countArchivedImportNumber(tenant, master, number.getBytes(StandardCharsets.UTF_8)) > 0;
    }

    /** Imports have no tenant-wide basename reservation. Their full identity is enforced by the master index. */
    @Transactional(rollbackFor = Exception.class)
    public void claimControlledImport(Long tenant, Long masterId, String name, String number, String version) {
        var master = lockMaster(tenant, masterId);
        requireHistoricalSourcesVerified(tenant);
        if (!name.equals(master.getFileName()) || !number.equals(master.getNormalizedFileNumber())
                || !DccControlledImportIdentity.variant(version, name).equals(master.getImportVariant()))
            throw new IllegalStateException("受控上传主记录与原始文件不一致");
        byte[] key = number.getBytes(StandardCharsets.UTF_8);
        String hex = java.util.HexFormat.of().withUpperCase().formatHex(key);
        if (!claimMapper.lockRetainedNumberOwners(tenant, key, masterId).isEmpty()
                || !reservationMapper.lockRetainedLegacyNumberOwners(tenant, hex, masterId).isEmpty())
            throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_RETAINED_NUMBER_EXISTS);
        var reserved = reservationMapper.lockName(tenant, name.getBytes(StandardCharsets.UTF_8));
        if (reserved != null && Integer.valueOf(1).equals(reserved.getActive()) && "LEGACY_GROUP".equals(reserved.getReservationKind()))
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        if (reservationMapper.activeLegacyNumberOwners(tenant, master.getDccProjectCodeId(),
                master.getFileTypeTaxonomyLeafId(), hex, masterId) > 0)
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        var claim = DccControlledFileNameClaimDO.builder()
                .tenantId(tenant).masterId(masterId).importMasterId(masterId)
                .dccProjectCodeId(master.getDccProjectCodeId()).fileTypeTaxonomyLeafId(master.getFileTypeTaxonomyLeafId())
                .normalizedName(name).sourceOriginalFileName(name).normalizedFileNumber(number).build();
        if (claimMapper.insert(claim) != 1) throw new IllegalStateException("受控上传文件登记失败");
    }

    /** Number scope remains the formal project + leaf + normalized-number identity. */
    @Transactional(rollbackFor = Exception.class)
    public void claimIdentity(Long tenantId, String fileName, Long projectId, Long leafId, String number, Long masterId) {
        claimIdentity(tenantId,fileName,projectId,leafId,number,masterId,DccNameReservationContext.newLogicalFile());
    }

    @Transactional(rollbackFor=Exception.class)
    public void claimExistingVersion(Long tenantId,String name,Long projectId,Long leafId,String number,Long masterId,Long selectedId) {
        claimIdentity(tenantId,name,projectId,leafId,number,masterId,DccNameReservationContext.existingVersion(selectedId));
    }

    /** Caller already proved the NEW rejected action and holds Project -> Master -> File locks. */
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY,rollbackFor=Exception.class)
    public void rebindNewWorkingType(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO file,Long targetLeaf){
        if(!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()
                ||file==null||!"NEW".equals(file.getChangeType())||!"WORKING".equals(file.getStatus())||file.getProcessInstanceId()!=null)
            throw new IllegalArgumentException("WORKING_TYPE_CHANGE_IDENTITY_INVALID");
        Long tenant=TenantContextHolder.getRequiredTenantId();var master=lockMaster(tenant,file.getMasterId());
        if(master.getLatestControlledFileId()!=null||master.getCurrentActiveControlledFileId()!=null
                ||!Objects.equals(master.getFileTypeTaxonomyLeafId(),file.getFileTypeTaxonomyId()))throw new IllegalArgumentException("WORKING_TYPE_CHANGE_IDENTITY_INVALID");
        String name=requireSourceName(file);var claim=claimMapper.selectActiveByName(tenant,name);
        var reservation=reservationMapper.lockName(tenant,name.getBytes(StandardCharsets.UTF_8));
        if(claim==null||!Objects.equals(claim.getMasterId(),master.getId())||!Objects.equals(claim.getDccProjectCodeId(),file.getDccProjectCodeId())
                ||!Objects.equals(claim.getFileTypeTaxonomyLeafId(),file.getFileTypeTaxonomyId())||!Objects.equals(claim.getNormalizedFileNumber(),file.getFileNumber())
                ||reservation==null||!Integer.valueOf(1).equals(reservation.getActive())||!"MODERN".equals(reservation.getReservationKind())
                ||!Objects.equals(reservation.getModernMasterId(),master.getId())||!Objects.equals(reservation.getModernClaimId(),claim.getId()))
            throw new IllegalArgumentException("WORKING_TYPE_CHANGE_IDENTITY_INVALID");
        var occupied=claimMapper.selectActiveByNumber(tenant,file.getDccProjectCodeId(),targetLeaf,file.getFileNumber().getBytes(StandardCharsets.UTF_8));
        if(occupied!=null&&!Objects.equals(occupied.getMasterId(),master.getId())
                ||!claimMapper.lockRetainedNumberOwners(tenant,file.getFileNumber().getBytes(StandardCharsets.UTF_8),master.getId()).isEmpty()
                ||!reservationMapper.lockRetainedLegacyNumberOwners(tenant,java.util.HexFormat.of().withUpperCase().formatHex(file.getFileNumber().getBytes(StandardCharsets.UTF_8)),master.getId()).isEmpty()
                ||reservationMapper.activeLegacyNumberOwners(tenant,file.getDccProjectCodeId(),targetLeaf,java.util.HexFormat.of().withUpperCase().formatHex(file.getFileNumber().getBytes(StandardCharsets.UTF_8)),master.getId())>0)
            throw new IllegalArgumentException("WORKING_TYPE_CHANGE_IDENTITY_CONFLICT");
        if(claimMapper.rebindNewWorkingType(tenant,claim.getId(),master.getId(),file.getDccProjectCodeId(),file.getFileTypeTaxonomyId(),targetLeaf,file.getFileNumber())!=1)
            throw new IllegalStateException("WORKING_TYPE_CHANGE_CLAIM_CAS_CONFLICT");
        // The active MODERN reservation retains these exact claim/master IDs; its resolved current type changes atomically with the claim.
    }

    /** Actual persisted unsent NEW identity is required for replay. */
    @Transactional(rollbackFor=Exception.class)
    public void claimNewSubmission(Long tenantId,String name,Long projectId,Long leafId,String number,Long masterId,Long actorId,Long sourceFileId) {
        assertTenant(tenantId);
        lockMaster(tenantId,masterId);
        var existing=claimMapper.selectActiveByName(tenantId,name);
        if(existing!=null && Objects.equals(masterId,existing.getMasterId())) {
            var chain=Objects.requireNonNull(fileMapper.selectListByMasterIdForUpdate(masterId));
            var own=chain.stream().filter(f->Objects.equals(tenantId,f.getTenantId()) && Objects.equals(masterId,f.getMasterId())
                && Objects.equals(actorId,f.getRequesterId()) && Objects.equals(sourceFileId,f.getSourceFileId())
                && Objects.equals(name,f.getSourceOriginalFileName()) && "NEW".equals(f.getChangeType()) && "WORKING".equals(f.getStatus())
                && StrUtil.isBlank(f.getProcessInstanceId()) && f.getControlledTime()==null
                && StrUtil.isNotBlank(f.getCreationIdempotencyKey()) && StrUtil.isNotBlank(f.getCreationPayloadHash())).toList();
            if(own.size()!=1)throw exception(CONTROLLED_FILE_NAME_EXISTS);
            claimExistingVersion(tenantId,name,projectId,leafId,number,masterId,own.get(0).getId());
            return;
        }
        claimIdentity(tenantId,name,projectId,leafId,number,masterId);
    }

    private void claimIdentity(Long tenantId,String fileName,Long projectId,Long leafId,String number,Long masterId,DccNameReservationContext context) {
        if (tenantId == null || masterId == null || StrUtil.isBlank(fileName)) {
            throw exception(CONTROLLED_FILE_SUBMIT_REQUIRED_METADATA_MISSING);
        }
        var master = lockMaster(tenantId, masterId);
        if (fileName.codePointCount(0, fileName.length()) > 256 || fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("full source filename must be a basename of at most 256 characters");
        }
        requireHistoricalSourcesVerified(tenantId);
        if (projectId == null || leafId == null || StrUtil.isBlank(number) || number.length() > 128) {
            throw new IllegalArgumentException("complete formal number identity is required");
        }
        if (!Objects.equals(projectId, master.getDccProjectCodeId())
                || !Objects.equals(leafId, master.getFileTypeTaxonomyLeafId())
                || !Objects.equals(number, master.getNormalizedFileNumber())) {
            throw new IllegalArgumentException("reservation identity must match the locked formal master");
        }
        if (StrUtil.isNotBlank(master.getImportVariant())) {
            if (context.intent() != DccNameReservationContext.Intent.EXISTING_MASTER_VERSION)
                throw exception(CONTROLLED_FILE_NAME_EXISTS);
            var selected = fileMapper.selectById(context.selectedControlledFileId());
            var claim = claimMapper.lockImportClaim(tenantId, masterId);
            if (selected == null || !masterId.equals(selected.getMasterId()) || !tenantId.equals(selected.getTenantId())
                    || !projectId.equals(selected.getDccProjectCodeId()) || !leafId.equals(selected.getFileTypeTaxonomyId())
                    || !number.equals(selected.getFileNumber()) || !fileName.equals(requireSourceName(selected))
                    || claim == null || !number.equals(claim.getNormalizedFileNumber())
                    || !fileName.equals(claim.getSourceOriginalFileName()) || !projectId.equals(claim.getDccProjectCodeId())
                    || !leafId.equals(claim.getFileTypeTaxonomyLeafId()))
                throw exception(CONTROLLED_FILE_NAME_EXISTS);
            return;
        }
        var previousOwner = claimMapper.selectActiveByName(tenantId, fileName);
        if (previousOwner != null && !masterId.equals(previousOwner.getMasterId()))
            releasePreviousOwner(tenantId, previousOwner.getMasterId());
        var numbered = claimMapper.selectActiveByNumber(tenantId, projectId, leafId, number.getBytes(StandardCharsets.UTF_8));
        if (context.intent()==DccNameReservationContext.Intent.NEW_LOGICAL_FILE
                && (!claimMapper.lockRetainedNumberOwners(tenantId,number.getBytes(StandardCharsets.UTF_8),masterId).isEmpty()
                || !reservationMapper.lockRetainedLegacyNumberOwners(tenantId,java.util.HexFormat.of().withUpperCase().formatHex(number.getBytes(StandardCharsets.UTF_8)),masterId).isEmpty()))
            throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_RETAINED_NUMBER_EXISTS);
        if (numbered != null && !masterId.equals(numbered.getMasterId())) throw exception(CONTROLLED_FILE_NAME_EXISTS);
        if(reservationMapper.activeLegacyNumberOwners(tenantId,projectId,leafId,java.util.HexFormat.of().withUpperCase().formatHex(number.getBytes(StandardCharsets.UTF_8)),masterId)>0)
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        if(context.intent()==DccNameReservationContext.Intent.EXISTING_MASTER_VERSION) {
            var selected=fileMapper.selectById(context.selectedControlledFileId());
            if(selected==null || !Objects.equals(tenantId,selected.getTenantId()) || !Objects.equals(masterId,selected.getMasterId())
                || !Objects.equals(projectId,selected.getDccProjectCodeId()) || !Objects.equals(leafId,selected.getFileTypeTaxonomyId())
                || !Objects.equals(number,selected.getFileNumber()) || !fileName.equals(requireSourceName(selected)))
                throw new IllegalArgumentException("reservation requires the actual own selected source identity");
        }
        var reservation=reservationMapper.lockName(tenantId,fileName.getBytes(StandardCharsets.UTF_8));
        if (context.intent() == DccNameReservationContext.Intent.NEW_LOGICAL_FILE)
            requireNoImportedName(tenantId, fileName);
        if(reservation!=null && Integer.valueOf(1).equals(reservation.getActive()) && "LEGACY_GROUP".equals(reservation.getReservationKind())) {
            boolean exactLegacy=context.intent()==DccNameReservationContext.Intent.EXISTING_MASTER_VERSION
                && reservationMapper.verifiedNames(tenantId,masterId,context.selectedControlledFileId()).contains(fileName);
            boolean ownedNewVersion=context.intent()==DccNameReservationContext.Intent.EXISTING_MASTER_VERSION
                && reservationMapper.verifiedOwnerName(tenantId,masterId,fileName.getBytes(StandardCharsets.UTF_8))>0
                && reservationMapper.currentVersionOwnsSource(tenantId,context.selectedControlledFileId())==1;
            if(!exactLegacy && !ownedNewVersion)
                throw exception(CONTROLLED_FILE_NAME_EXISTS);
            return;
        }
        if (numbered != null && !masterId.equals(numbered.getMasterId())) throw exception(CONTROLLED_FILE_NAME_EXISTS);
        String normalizedName = normalize(fileName);
        DccControlledFileNameClaimDO existing = claimMapper.selectActiveByName(tenantId, normalizedName);
        if (existing != null) {
            if (masterId.equals(existing.getMasterId()) && context.intent()==DccNameReservationContext.Intent.EXISTING_MASTER_VERSION) {
                if (!Objects.equals(projectId, existing.getDccProjectCodeId())
                        || !Objects.equals(leafId, existing.getFileTypeTaxonomyLeafId())
                        || !Objects.equals(number, existing.getNormalizedFileNumber())) {
                    throw new IllegalStateException("name claim has a different formal number identity");
                }
                reserveModern(tenantId,fileName,masterId,existing.getId(),reservation);
                return;
            }
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        }
        DccControlledFileNameClaimDO claim = DccControlledFileNameClaimDO.builder()
                .tenantId(tenantId)
                .normalizedName(normalizedName)
                .sourceOriginalFileName(fileName)
                .dccProjectCodeId(projectId).fileTypeTaxonomyLeafId(leafId).normalizedFileNumber(number)
                .masterId(masterId)
                .build();
        try {
            if (claimMapper.insert(claim) != 1) {
                throw exception(CONTROLLED_FILE_NAME_EXISTS);
            }
            reserveModern(tenantId,fileName,masterId,Objects.requireNonNull(claim.getId(),"persisted claim id"),reservation);
        } catch (DuplicateKeyException ex) {
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
        }
    }

    public String requireSourceName(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO selected) {
        Long tenant=TenantContextHolder.getRequiredTenantId();
        if(selected==null || !Objects.equals(tenant,selected.getTenantId()) || selected.getMasterId()==null || selected.getId()==null)
            throw new IllegalArgumentException("selected source is not in current tenant");
        var actual=fileMapper.selectById(selected.getId());
        if(actual==null || !Objects.equals(actual.getTenantId(),tenant) || !Objects.equals(actual.getMasterId(),selected.getMasterId())
            || !Objects.equals(actual.getSourceFileId(),selected.getSourceFileId()) || !Objects.equals(actual.getSourceSha256(),selected.getSourceSha256())
            || !Objects.equals(actual.getVersionNo(),selected.getVersionNo()) || !Objects.equals(actual.getSourceOriginalFileName(),selected.getSourceOriginalFileName()))
            throw new IllegalArgumentException("selected source projection is not the actual persisted identity");
        var verified=reservationMapper.verifiedNames(tenant,selected.getMasterId(),selected.getId());
        if(StrUtil.isNotBlank(selected.getSourceOriginalFileName())) {
            if(!verified.isEmpty() && (verified.size()!=1 || !verified.get(0).equals(selected.getSourceOriginalFileName())))
                throw new IllegalStateException("modern source identity contradicts sealed legacy evidence");
            return selected.getSourceOriginalFileName();
        }
        if(verified.size()!=1)throw new IllegalStateException("selected historical source has no complete verified identity");
        return verified.get(0);
    }

    private void reserveModern(Long tenant,String name,Long master,Long claim,cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccSourceNameReservationDO row) {
        if(row==null) {
            if(reservationMapper.insertModern(tenant,name,claim,master)!=1)throw new IllegalStateException("name registry insert failed");
        } else if(Integer.valueOf(1).equals(row.getActive())) {
            if(!"MODERN".equals(row.getReservationKind()) || !Objects.equals(master,row.getModernMasterId()) || !Objects.equals(claim,row.getModernClaimId()))
                throw exception(CONTROLLED_FILE_NAME_EXISTS);
        } else if(!"NONE".equals(row.getReservationKind()) || reservationMapper.acquireReleased(tenant,row.getId(),row.getGeneration(),claim,master)!=1)
            throw exception(CONTROLLED_FILE_NAME_EXISTS);
    }

    public void release(Long tenantId, Long masterId) {
        throw new IllegalStateException("immediate name release is forbidden; use retainObsoleteIdentity/releaseExpiredIdentity");
    }

    private boolean releasePreviousOwner(Long tenantId, Long masterId) {
        var deleted = masterMapper.lockDeletedMaster(tenantId, masterId);
        if (deleted == null) return releaseRejectedNewUpload(tenantId, masterId);
        if (!releaseLockedDeletedIdentity(tenantId, deleted)) throw exception(CONTROLLED_FILE_NAME_EXISTS);
        return true;
    }

    /** Called after browser deletion or on an exact hit left by a previous deletion. */
    @Transactional(rollbackFor = Exception.class)
    public boolean releaseDeletedIdentity(Long tenantId, Long masterId) {
        assertTenant(tenantId);
        var deleted = masterMapper.lockDeletedMaster(tenantId, masterId);
        return deleted != null && releaseLockedDeletedIdentity(tenantId, deleted);
    }

    private boolean releaseLockedDeletedIdentity(Long tenantId, DccControlledFileMasterDO deleted) {
        Long masterId = deleted.getId();
        if (!fileMapper.selectListByMasterIdForUpdate(masterId).isEmpty())
            throw new IllegalStateException("Deleted file master still has live versions");
        // Legacy evidence and obsolete retention have separate, explicit release policies.
        if (!releaseUnretainedNames(tenantId, masterId, true)) return false;
        // A retained number still belongs to this chain. Keep its exact import key for re-upload.
        if (deleted.getNormalizedFileNumber() != null && hasArchivedImportNumber(
                tenantId, masterId, deleted.getNormalizedFileNumber()))
            return false;
        if (deleted.getNormalizedFileNumber() != null && masterMapper.releaseDeletedNumber(tenantId, masterId) != 1)
            throw new IllegalStateException("Deleted file number release failed");
        return true;
    }

    /** Rejection releases only a NEW chain that has never reached document control. History stays intact. */
    @Transactional(rollbackFor = Exception.class)
    public boolean releaseRejectedNewUpload(Long tenantId, Long masterId) {
        var master = lockMaster(tenantId, masterId);
        if (master.getLatestControlledFileId() != null || master.getCurrentActiveControlledFileId() != null)
            return false;
        var chain = Objects.requireNonNull(fileMapper.selectListByMasterIdForUpdate(masterId));
        if (chain.isEmpty() || chain.stream().noneMatch(f -> "REJECTED".equals(f.getStatus()))
                || chain.stream().anyMatch(f -> !Objects.equals(tenantId, f.getTenantId())
                    || !Objects.equals(masterId, f.getMasterId()) || !"NEW".equals(f.getChangeType())
                    || f.getControlledTime() != null || f.getActivatedTime() != null
                    || !Set.of("REJECTED", "WITHDRAWN", "WORKING").contains(f.getStatus())
                    || "WORKING".equals(f.getStatus()) && StrUtil.isNotBlank(f.getProcessInstanceId())))
            return false;
        return releaseUnretainedNames(tenantId, masterId, false);
    }

    private boolean releaseUnretainedNames(Long tenantId, Long masterId, boolean deletedMaster) {
        if (reservationMapper.rawLegacyClaimCount(tenantId, masterId) != 0) return false;
        var imported = claimMapper.lockImportClaim(tenantId, masterId);
        if (imported != null) {
            if (!deletedMaster || imported.getObsoleteTime() != null || imported.getRetainUntil() != null) return false;
            if (claimMapper.releaseCurrentImport(tenantId, masterId, imported.getId()) != 1)
                throw new IllegalStateException("受控上传文件释放失败");
            return true;
        }
        var reservations = reservationMapper.lockModernNames(tenantId, masterId);
        if (reservations.isEmpty() && !deletedMaster) return false;
        for (var row : reservations) {
            var claim = claimMapper.selectActiveByName(tenantId, row.getSourceOriginalFileName());
            if (claim == null || !Objects.equals(masterId, claim.getMasterId())
                    || !Objects.equals(row.getModernClaimId(), claim.getId()))
                throw new IllegalStateException("File name reservation identity changed");
            if (claim.getObsoleteTime() != null || claim.getRetainUntil() != null) {
                if (deletedMaster) return false;
                throw new IllegalStateException("Rejected upload has a retained name");
            }
        }
        if (claimMapper.releaseByMasterId(tenantId, masterId) != reservations.size()
                || reservationMapper.releaseModern(tenantId, masterId, LocalDateTime.now()) != reservations.size())
            throw new IllegalStateException("File name release failed");
        return true;
    }

    /** A calls in the obsolete transaction with an explicitly approved retention deadline. */
    @Transactional(rollbackFor = Exception.class)
    public void retainObsoleteIdentity(Long tenantId, Long masterId, LocalDateTime obsoleteTime, LocalDateTime retainUntil) {
        lockMaster(tenantId, masterId);
        if (obsoleteTime == null || retainUntil == null || !retainUntil.isAfter(obsoleteTime)) {
            throw new IllegalArgumentException("explicit obsolete time and positive retention deadline are required");
        }
        var legacy=reservationMapper.lockLegacyNames(tenantId,masterId);
        if(!legacy.isEmpty()) {
            if(!obsoleteTime.plusYears(20).equals(retainUntil))throw new IllegalArgumentException("legacy retention requires twenty calendar years from actual obsolescence");
            for(var scope:legacy.stream().map(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccSourceNameReservationDO::getVerificationScopeId).collect(java.util.stream.Collectors.toSet())) {
                long expected=reservationMapper.activeLegacyEvidenceCount(tenantId,scope,masterId);
                if(expected<1 || reservationMapper.retainLegacy(tenantId,scope,masterId,obsoleteTime,retainUntil)!=expected)throw new IllegalStateException("legacy retention identity changed");
            }
            claimMapper.retainByMasterId(tenantId,masterId,obsoleteTime,retainUntil);
            return;
        }
        if(reservationMapper.rawLegacyClaimCount(tenantId,masterId)>0)throw new IllegalStateException("legacy retention requires complete verified scope");
        if (claimMapper.retainByMasterId(tenantId, masterId, obsoleteTime, retainUntil) < 1) {
            throw new IllegalStateException("no reserved source name/number identity for obsolete master");
        }
    }

    /** A must authorize the release operation; this service never deletes a history row. */
    @Transactional(rollbackFor = Exception.class)
    public boolean releaseExpiredIdentity(Long tenantId, Long masterId, LocalDateTime now) {
        var master = lockMaster(tenantId, masterId);
        Objects.requireNonNull(now, "explicit release time");
        if (master.getCurrentActiveControlledFileId() != null) return false;
        var legacy=reservationMapper.lockLegacyNames(tenantId,masterId);
        if(!legacy.isEmpty()) {
            var scopes=legacy.stream().map(cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccSourceNameReservationDO::getVerificationScopeId).collect(java.util.stream.Collectors.toSet());
            for(var scope:scopes)if(reservationMapper.unexpiredLegacy(tenantId,scope,masterId,now)!=0)return false;
            var versions=Objects.requireNonNull(fileMapper.selectListByMasterIdForUpdate(masterId));
            if(versions.stream().anyMatch(v->!Objects.equals(tenantId,v.getTenantId()) || !Set.of("OBSOLETE","SUPERSEDED","WITHDRAWN","REJECTED").contains(v.getStatus())))return false;
            if(claimMapper.countUnexpiredByMasterId(tenantId,masterId,now)!=0)return false;
            for(var scope:scopes) {
                long expected=reservationMapper.activeLegacyEvidenceCount(tenantId,scope,masterId);
                if(expected<1 || reservationMapper.releaseLegacyOwner(tenantId,scope,masterId,now)!=expected)throw new IllegalStateException("legacy release identity changed");
            }
            for(var row:legacy)reservationMapper.releaseEmptyGroup(tenantId,row.getId(),now);
            claimMapper.releaseByMasterId(tenantId,masterId);
            reservationMapper.releaseModern(tenantId,masterId,now);
            return true;
        }
        if(reservationMapper.rawLegacyClaimCount(tenantId,masterId)>0)throw new IllegalStateException("legacy release requires complete verified scope");
        if (claimMapper.countUnexpiredByMasterId(tenantId, masterId, now) != 0) return false;
        var versions = Objects.requireNonNull(fileMapper.selectListByMasterIdForUpdate(masterId), "version chain");
        if (versions.stream().anyMatch(v -> !Objects.equals(tenantId, v.getTenantId())
                || !Set.of("OBSOLETE", "SUPERSEDED", "WITHDRAWN", "REJECTED").contains(v.getStatus()))) return false;
        boolean released=claimMapper.releaseByMasterId(tenantId, masterId) > 0;
        if(released)reservationMapper.releaseModern(tenantId,masterId,now);
        return released;
    }

    private cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO lockMaster(Long tenantId, Long masterId) {
        assertTenant(tenantId);
        var master = masterId == null ? null : masterMapper.selectByIdForUpdate(masterId);
        if (master == null || !Objects.equals(tenantId, master.getTenantId())) throw new IllegalArgumentException("master not in current tenant");
        return master;
    }

    private void requireHistoricalSourcesVerified(Long tenantId) {
        if (claimMapper.countUnresolvedNames(tenantId) != 0) {
            throw exception(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_HISTORICAL_SOURCE_VERIFICATION_REQUIRED);
        }
    }

    private void assertTenant(Long tenantId) {
        if (!Objects.equals(tenantId, TenantContextHolder.getRequiredTenantId())) throw new IllegalArgumentException("wrong tenant identity");
    }

    static String normalize(String fileName) {
        return fileName;
    }
}
