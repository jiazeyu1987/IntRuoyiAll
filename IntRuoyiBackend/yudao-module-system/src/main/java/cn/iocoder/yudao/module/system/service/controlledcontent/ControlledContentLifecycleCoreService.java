package cn.iocoder.yudao.module.system.service.controlledcontent;

import cn.iocoder.yudao.module.system.dal.dataobject.controlledcontent.ControlledContentTransitionAuditDO;
import cn.iocoder.yudao.module.system.dal.dataobject.controlledcontent.ControlledContentVersionRefDO;
import cn.iocoder.yudao.module.system.dal.mysql.controlledcontent.ControlledContentTransitionAuditMapper;
import cn.iocoder.yudao.module.system.dal.mysql.controlledcontent.ControlledContentVersionRefMapper;
import cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentCanonicalStatus;
import cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentTransitionAction;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentCanonicalStatus.ACTIVE;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentCanonicalStatus.DRAFT;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentCanonicalStatus.SUPERSEDED;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentTransitionAction.CREATE_CANDIDATE;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentTransitionAction.PUBLISH;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentTransitionAction.REGISTER_ACTIVE;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentTransitionAction.SUPERSEDE_ACTIVE;

/**
 * Minimal lifecycle core for platform controlled content refs and transition audit.
 */
@Service
public class ControlledContentLifecycleCoreService {

    private final ControlledContentVersionRefMapper versionRefMapper;
    private final ControlledContentTransitionAuditMapper transitionAuditMapper;
    private final ControlledContentStateMachine stateMachine;

    public ControlledContentLifecycleCoreService(ControlledContentVersionRefMapper versionRefMapper,
                                                 ControlledContentTransitionAuditMapper transitionAuditMapper,
                                                 ControlledContentStateMachine stateMachine) {
        if (versionRefMapper == null) {
            throw new IllegalArgumentException("versionRefMapper must not be null");
        }
        if (transitionAuditMapper == null) {
            throw new IllegalArgumentException("transitionAuditMapper must not be null");
        }
        if (stateMachine == null) {
            throw new IllegalArgumentException("stateMachine must not be null");
        }
        this.versionRefMapper = versionRefMapper;
        this.transitionAuditMapper = transitionAuditMapper;
        this.stateMachine = stateMachine;
    }

    @jakarta.annotation.Resource private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** Only the already-persisted, guarded DCC import may establish a controlled projection without BPM. */
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor=Exception.class)
    public ControlledContentVersionRefDO projectDccControlledImport(ControlledContentKey key, Long masterId,
            Long versionId, Long actorId, LocalDateTime businessTime) {
        return projectDccControlledImport(key, masterId, versionId, actorId, businessTime, null);
    }

    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor=Exception.class)
    public ControlledContentVersionRefDO projectDccControlledImport(ControlledContentKey key, Long masterId,
            Long versionId, Long actorId, LocalDateTime businessTime, Long deletedHead) {
        requireDccKey(key);
        if (!Objects.equals(key.getTenantId(), cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                || masterId==null || !masterId.toString().equals(key.getContentKey()) || versionId==null
                || actorId==null || businessTime==null)
            throw new IllegalArgumentException("DCC import projection identity is required");
        var rows=jdbcTemplate.query("""
                SELECT f.version_no,f.status,f.imported_by,f.imported_time,f.controlled_time,f.effective_time,
                       f.activated_time,m.current_active_controlled_file_id
                FROM dcc_controlled_file f JOIN dcc_controlled_file_master m ON m.id=f.master_id AND m.tenant_id=f.tenant_id
                WHERE f.tenant_id=? AND f.id=? AND f.master_id=? AND f.deleted=0 AND m.deleted=0
                  AND f.import_source='CONTROLLED_IMPORT' AND f.effective_mode='CONTROLLED_IMPORT'
                  AND f.dcc_project_code_id=m.dcc_project_code_id AND f.category_id=m.category_id
                  AND f.file_type_taxonomy_id=m.file_type_taxonomy_leaf_id
                  AND f.published_file_id IS NOT NULL AND f.read_only_file_id IS NOT NULL
                  AND f.process_instance_id IS NULL AND f.effective_signature_id IS NULL
                  AND f.imported_by>0 AND f.imported_time IS NOT NULL
                """, (rs,n)->new Object[]{rs.getString(1),rs.getString(2),rs.getLong(3),rs.getTimestamp(4).toLocalDateTime(),
                    rs.getTimestamp(5)==null?null:rs.getTimestamp(5).toLocalDateTime(),
                    rs.getTimestamp(6)==null?null:rs.getTimestamp(6).toLocalDateTime(),
                    rs.getTimestamp(7)==null?null:rs.getTimestamp(7).toLocalDateTime(),rs.getObject(8)},
                    key.getTenantId(),versionId,masterId);
        if(rows.size()!=1) throw new IllegalStateException("DCC import projection requires its actual persisted provenance and artifact");
        var row=rows.get(0); String version=(String)row[0], domain=(String)row[1];
        var controlled=(LocalDateTime)row[4];var effective=(LocalDateTime)row[5];
        if(controlled==null || effective==null || controlled.isAfter(effective) || controlled.isAfter((LocalDateTime)row[3])
                || !("ACTIVE".equals(domain)||"CONTROLLED_PENDING_EFFECTIVE".equals(domain)))
            throw new IllegalStateException("DCC import original controlled/effect facts are invalid");
        var target=ControlledContentCanonicalStatus.valueOf(domain);
        if(target==ACTIVE && (effective.isAfter(businessTime) || row[6]==null || row[7]==null || !Objects.equals(((Number)row[7]).longValue(),versionId))
                || target!=ACTIVE && (row[6]!=null || row[7]!=null))
            throw new IllegalStateException("DCC import execution pointer does not match its saved state");
        var chain=versionRefMapper.selectChainForUpdate(key.getTenantId(),key.getContentType().name(),key.getContentKey());
        if (deletedHead != null) {
            if (target != ACTIVE || !Objects.equals(actorId,row[2]) || chain.stream().noneMatch(ref ->
                    deletedHead.equals(ref.getNativeVersionId()) && masterId.equals(ref.getNativeMasterId())
                    && version.equals(ref.getVersionNo()) && ACTIVE.name().equals(ref.getCanonicalStatus())))
                throw new IllegalStateException("重传文件与删除前的生效版本不一致");
            int cleared = jdbcTemplate.update("""
                    UPDATE controlled_content_version_ref SET active_unique_flag=NULL, deleted=1, updater=?
                    WHERE tenant_id=? AND content_type=? AND content_key=? AND native_master_id=?
                      AND native_version_id=? AND canonical_status='ACTIVE' AND active_unique_flag=1 AND deleted=0
                      AND EXISTS (SELECT 1 FROM dcc_controlled_file prev JOIN dcc_controlled_file f
                        ON f.master_id=prev.master_id AND f.tenant_id=prev.tenant_id
                        AND f.version_no=prev.version_no AND f.file_number=prev.file_number
                        AND f.source_original_file_name=prev.source_original_file_name
                        AND f.category_id=prev.category_id AND f.dcc_project_code_id=prev.dcc_project_code_id
                        AND f.file_type_taxonomy_id=prev.file_type_taxonomy_id
                        WHERE prev.tenant_id=? AND prev.master_id=? AND prev.id=? AND prev.deleted=1
                          AND prev.status='ACTIVE' AND prev.import_source='CONTROLLED_IMPORT'
                          AND f.id=? AND f.deleted=0 AND f.change_type='NEW' AND f.revision_change_type='INITIAL'
                          AND f.revision_attempt_no=COALESCE(prev.revision_attempt_no,1)+1)
                    """, actorId.toString(),key.getTenantId(),key.getContentType().name(),key.getContentKey(),masterId,
                    deletedHead,key.getTenantId(),masterId,deletedHead,versionId);
            if (cleared != 1) throw new IllegalStateException("重传文件的原受控版本记录不一致");
        }
        boolean offline = deletedHead == null && !chain.isEmpty() && chain.stream().noneMatch(r -> versionId.equals(r.getNativeVersionId()));
        if (offline) {
            Long predecessor = jdbcTemplate.queryForObject("""
                    SELECT prev.id FROM dcc_controlled_file f JOIN dcc_controlled_file prev
                      ON prev.id=f.predecessor_controlled_file_id AND prev.master_id=f.master_id AND prev.tenant_id=f.tenant_id
                    WHERE f.tenant_id=? AND f.master_id=? AND f.id=? AND f.change_type='REVISION'
                      AND f.revision_change_type='OFFLINE' AND f.revision_source_controlled_file_id=prev.id
                      AND prev.status='OBSOLETE' AND prev.superseded_by_file_id=f.id AND prev.deleted=0
                    """, Long.class, key.getTenantId(), masterId, versionId);
            if (target != ACTIVE || chain.stream().anyMatch(r -> ACTIVE.name().equals(r.getCanonicalStatus()))
                    || chain.stream().noneMatch(r -> Objects.equals(predecessor,r.getNativeVersionId())
                    && "OBSOLETE".equals(r.getCanonicalStatus())))
                throw new IllegalStateException("线下升版缺少已作废的原受控版本");
        }
        if(chain.isEmpty() || offline || deletedHead != null) {
            if(!Objects.equals(actorId,row[2])) throw new IllegalArgumentException("DCC import actor differs from its uploader");
            var action=ControlledContentTransitionAction.REGISTER_CONTROLLED_IMPORT;
            validateSupportedAction(key,action);stateMachine.validateTransition(null,target,action);
            var ref=ControlledContentVersionRefDO.builder().tenantId(key.getTenantId()).contentType(key.getContentType().name())
                    .contentKey(key.getContentKey()).nativeMasterId(masterId).nativeVersionId(versionId).versionNo(version)
                    .canonicalStatus(domain).domainStatus(domain).activeUniqueFlag(target==ACTIVE?1:null)
                    .lastTransitionTime(businessTime).build();
            versionRefMapper.insert(ref);
            insertAudit(key,ref.getId(),null,target,null,domain,action,actorId,
                    deletedHead != null ? "受控文件删除后重新上传，原记录 #" + deletedHead
                            : offline?"线下升版提交":"已受控文件导入；保留原受控及生效时间",null,businessTime);
            return ref;
        }
        var ref=chain.stream().filter(r->Objects.equals(versionId,r.getNativeVersionId())).findFirst()
                .orElseThrow(()->new IllegalStateException("DCC imported version projection is missing"));
        if(!Objects.equals(masterId,ref.getNativeMasterId()) || !Objects.equals(version,ref.getVersionNo())
                || ref.getApprovalProcessInstanceId()!=null) throw new IllegalStateException("DCC imported projection identity drift");
        if(Objects.equals(domain,ref.getCanonicalStatus())) return ref;
        if(target!=ACTIVE || !"CONTROLLED_PENDING_EFFECTIVE".equals(ref.getCanonicalStatus()) || actorId!=-1L)
            throw new IllegalStateException("Only the activation job may activate an imported pending version");
        return transitionVersionRef(key,ref,ACTIVE,domain,ControlledContentTransitionAction.ACTIVATE_CONTROLLED,
                actorId,"导入文件原生效时间已到；系统启用",null,"dcc-import-activate:"+versionId);
    }

    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO registerActiveRef(ControlledContentKey key, Long nativeMasterId,
                                                           Long nativeVersionId, String versionNo,
                                                           String domainStatus, Long actorId, String reason) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        validateSupportedAction(key, REGISTER_ACTIVE);
        ControlledContentVersionRefDO existingActiveRef = versionRefMapper.selectActive(key.getTenantId(),
                key.getContentType().name(), key.getContentKey());
        if (existingActiveRef != null) {
            throw new IllegalStateException("controlled content already has an active ref: "
                    + existingActiveRef.getVersionNo() + "/" + existingActiveRef.getCanonicalStatus());
        }
        stateMachine.validateTransition(null, ACTIVE, REGISTER_ACTIVE);

        LocalDateTime transitionTime = LocalDateTime.now();
        ControlledContentVersionRefDO ref = ControlledContentVersionRefDO.builder()
                .tenantId(key.getTenantId())
                .contentType(key.getContentType().name())
                .contentKey(key.getContentKey())
                .nativeMasterId(nativeMasterId)
                .nativeVersionId(nativeVersionId)
                .versionNo(versionNo)
                .canonicalStatus(ACTIVE.name())
                .domainStatus(domainStatus)
                .sourceVersionRefId(null)
                .sourceNativeVersionId(null)
                .openCandidateUniqueFlag(null)
                .activeUniqueFlag(1)
                .lastTransitionTime(transitionTime)
                .build();
        versionRefMapper.insert(ref);

        insertAudit(key, ref.getId(), null, ACTIVE, null, domainStatus, REGISTER_ACTIVE,
                actorId, reason, null, transitionTime);
        return ref;
    }

    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO createCandidateRef(ControlledContentKey key, Long nativeMasterId,
                                                           Long nativeVersionId, String versionNo,
                                                           String domainStatus, Long sourceVersionRefId,
                                                           Long sourceNativeVersionId, Long actorId, String reason) {
        return createCandidateRef(key,nativeMasterId,nativeVersionId,versionNo,domainStatus,sourceVersionRefId,
                sourceNativeVersionId,actorId,reason,false);
    }

    /** DCC revisions may originate from the exact latest controlled version before its execution date. */
    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO createDccCandidateRef(ControlledContentKey key, Long nativeMasterId,
            Long nativeVersionId,String versionNo,String domainStatus,Long sourceNativeVersionId,Long actorId,String reason) {
        requireDccKey(key);
        versionRefMapper.selectChainForUpdate(key.getTenantId(),key.getContentType().name(),key.getContentKey());
        if(nativeMasterId==null || nativeMasterId<=0 || !nativeMasterId.toString().equals(key.getContentKey()))
            throw new IllegalArgumentException("DCC candidate Master key must be exact");
        var source=sourceNativeVersionId==null?null:requireRefByNativeVersion(key,sourceNativeVersionId);
        if(source!=null)requireDccControlledTuple(source,nativeMasterId);
        return createCandidateRef(key,nativeMasterId,nativeVersionId,versionNo,domainStatus,
                source==null?null:source.getId(),sourceNativeVersionId,actorId,reason,true);
    }

    private ControlledContentVersionRefDO createCandidateRef(ControlledContentKey key,Long nativeMasterId,
            Long nativeVersionId,String versionNo,String domainStatus,Long sourceVersionRefId,
            Long sourceNativeVersionId,Long actorId,String reason,boolean controlledDccSource) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        validateSupportedAction(key, CREATE_CANDIDATE);
        ControlledContentVersionRefDO existingOpenCandidate = versionRefMapper.selectOpenCandidate(key.getTenantId(),
                key.getContentType().name(), key.getContentKey());
        if (existingOpenCandidate != null) {
            throw new IllegalStateException("controlled content already has an open candidate: "
                    + existingOpenCandidate.getVersionNo() + "/" + existingOpenCandidate.getCanonicalStatus());
        }
        if(!controlledDccSource) validateSourceActiveRef(key, sourceVersionRefId, sourceNativeVersionId);

        LocalDateTime transitionTime = LocalDateTime.now();
        ControlledContentVersionRefDO ref = ControlledContentVersionRefDO.builder()
                .tenantId(key.getTenantId())
                .contentType(key.getContentType().name())
                .contentKey(key.getContentKey())
                .nativeMasterId(nativeMasterId)
                .nativeVersionId(nativeVersionId)
                .versionNo(versionNo)
                .canonicalStatus(DRAFT.name())
                .domainStatus(domainStatus)
                .sourceVersionRefId(sourceVersionRefId)
                .sourceNativeVersionId(sourceNativeVersionId)
                .openCandidateUniqueFlag(stateMachine.isOpenCandidate(DRAFT) ? 1 : null)
                .activeUniqueFlag(null)
                .lastTransitionTime(transitionTime)
                .build();
        try {
            versionRefMapper.insert(ref);
        } catch (DuplicateKeyException exception) {
            throw new IllegalStateException(
                    "controlled content already has an open candidate: concurrent create candidate", exception);
        }

        ControlledContentTransitionAuditDO audit = ControlledContentTransitionAuditDO.builder()
                .tenantId(key.getTenantId())
                .versionRefId(ref.getId())
                .contentType(key.getContentType().name())
                .contentKey(key.getContentKey())
                .fromStatus(null)
                .toStatus(DRAFT.name())
                .domainFromStatus(null)
                .domainToStatus(domainStatus)
                .action(CREATE_CANDIDATE.name())
                .actorId(actorId)
                .reason(reason)
                .createTime(transitionTime)
                .build();
        transitionAuditMapper.insert(audit);
        return ref;
    }

    /** Explicit DCC projection command with row locks, exact event replay and state CAS. */
    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO transitionDccControlledRef(ControlledContentKey key,Long nativeVersion,
            String version,String process,ControlledContentCanonicalStatus from,ControlledContentCanonicalStatus to,
            ControlledContentTransitionAction action,Long actor,String reason,String eventKey,Long successor) {
        requireDccKey(key);validateSupportedAction(key,action);stateMachine.validateTransition(from,to,action);
        String event=requireEventKey(eventKey);
        if(actor==null || reason==null || reason.isBlank() || process==null || process.isBlank())
            throw new IllegalArgumentException("DCC controlled transition actor, reason and approval process are required");
        var chain=versionRefMapper.selectChainForUpdate(key.getTenantId(),key.getContentType().name(),key.getContentKey());
        var ref=chain.stream().filter(row->Objects.equals(row.getNativeVersionId(),nativeVersion)).reduce((a,b)->{
            throw new IllegalStateException("duplicate DCC platform version identity");
        }).orElseThrow(()->new IllegalStateException("DCC platform version ref missing"));
        if(ref.getNativeMasterId()==null || !Objects.equals(ref.getNativeMasterId().toString(),key.getContentKey()) || !Objects.equals(version,ref.getVersionNo())
                || !Objects.equals(process,ref.getApprovalProcessInstanceId()))
            throw new IllegalStateException("DCC platform version identity drift");
        var targetSuccessor=successor==null?null:chain.stream().filter(row->Objects.equals(row.getNativeVersionId(),successor))
                .findFirst().orElseThrow(()->new IllegalStateException("DCC successor platform ref missing"));
        if(targetSuccessor!=null && Objects.equals(targetSuccessor.getId(),ref.getId()))
            throw new IllegalArgumentException("DCC successor cannot be itself");
        if(targetSuccessor!=null)requireDccControlledTuple(targetSuccessor,ref.getNativeMasterId());
        var audit=transitionAuditMapper.selectByVersionRefIdAndActionAndEventKey(ref.getId(),action.name(),event);
        String domain=to.name();
        if(audit!=null) {
            if(!Objects.equals(audit.getTenantId(),key.getTenantId()) || !Objects.equals(audit.getContentType(),key.getContentType().name())
                    || !Objects.equals(audit.getContentKey(),key.getContentKey()) || !Objects.equals(audit.getFromStatus(),from.name())
                    || !Objects.equals(audit.getToStatus(),to.name()) || !Objects.equals(audit.getDomainToStatus(),domain)
                    || !Objects.equals(audit.getActorId(),actor) || !Objects.equals(audit.getReason(),reason)
                    || !Objects.equals(ref.getCanonicalStatus(),to.name()) || !Objects.equals(ref.getDomainStatus(),domain)
                    || !Objects.equals(ref.getActiveUniqueFlag(),stateMachine.isActive(to)?1:null)
                    || ref.getOpenCandidateUniqueFlag()!=null
                    || !Objects.equals(ref.getSuccessorNativeVersionId(),successor)
                    || !Objects.equals(ref.getSuccessorVersionRefId(),targetSuccessor==null?null:targetSuccessor.getId()))
                throw new IllegalStateException("DCC controlled event replay conflicts with its saved facts");
            return ref;
        }
        if(!from.name().equals(ref.getCanonicalStatus()) || !from.name().equals(ref.getDomainStatus()))
            throw new IllegalStateException("DCC platform from state drift");
        if(!Objects.equals(ref.getOpenCandidateUniqueFlag(),stateMachine.isOpenCandidate(from)?1:null)
                || !Objects.equals(ref.getActiveUniqueFlag(),stateMachine.isActive(from)?1:null))
            throw new IllegalStateException("DCC platform from state flags drift");
        if(to==ControlledContentCanonicalStatus.ACTIVE && chain.stream().anyMatch(row->!Objects.equals(row.getId(),ref.getId())
                && Objects.equals(row.getActiveUniqueFlag(),1)))throw new IllegalStateException("DCC active predecessor must be retired first");
        LocalDateTime now=LocalDateTime.now();
        var update=new UpdateWrapper<ControlledContentVersionRefDO>().eq("id",ref.getId()).eq("tenant_id",key.getTenantId())
                .eq("content_type",key.getContentType().name()).eq("content_key",key.getContentKey())
                .eq("canonical_status",from.name()).eq("approval_process_instance_id",process)
                .eq("domain_status",from.name())
                .set("canonical_status",to.name()).set("domain_status",domain)
                .set("open_candidate_unique_flag",null).set("active_unique_flag",stateMachine.isActive(to)?1:null)
                .set("last_transition_time",now);
        if(ref.getOpenCandidateUniqueFlag()==null)update.isNull("open_candidate_unique_flag");else update.eq("open_candidate_unique_flag",ref.getOpenCandidateUniqueFlag());
        if(ref.getActiveUniqueFlag()==null)update.isNull("active_unique_flag");else update.eq("active_unique_flag",ref.getActiveUniqueFlag());
        if(successor!=null)update.set("successor_native_version_id",successor).set("successor_version_ref_id",targetSuccessor.getId());
        if(versionRefMapper.update(null,update)!=1)throw new IllegalStateException("DCC platform projection CAS failed");
        insertAudit(key,ref.getId(),from,to,ref.getDomainStatus(),domain,action,actor,reason,event,now);
        return requireRefByNativeVersion(key,nativeVersion);
    }

    private void requireDccKey(ControlledContentKey key) {
        requireKey(key);
        if(key.getContentType()!=cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentType.DCC_CONTROLLED_FILE)
            throw new IllegalArgumentException("native controlled projection is DCC-only");
    }

    private void requireDccControlledTuple(ControlledContentVersionRefDO ref,Long master) {
        if(!Objects.equals(ref.getNativeMasterId(),master) || ref.getVersionNo()==null || ref.getVersionNo().isBlank()
                || !java.util.Set.of("ACTIVE","CONTROLLED_PENDING_EFFECTIVE").contains(ref.getCanonicalStatus())
                || !Objects.equals(ref.getDomainStatus(),ref.getCanonicalStatus()) || ref.getOpenCandidateUniqueFlag()!=null
                || !Objects.equals(ref.getActiveUniqueFlag(),"ACTIVE".equals(ref.getCanonicalStatus())?1:null))
            throw new IllegalStateException("DCC controlled source/successor tuple is inconsistent");
    }

    private void validateSourceActiveRef(ControlledContentKey key, Long sourceVersionRefId,
                                         Long sourceNativeVersionId) {
        if (sourceVersionRefId == null && sourceNativeVersionId == null) {
            return;
        }
        if (sourceVersionRefId == null || sourceNativeVersionId == null) {
            throw new IllegalArgumentException("controlled content source ref and source native version must be provided together");
        }
        ControlledContentVersionRefDO sourceRef = versionRefMapper.selectById(sourceVersionRefId);
        if (sourceRef == null) {
            throw new IllegalStateException("controlled content source ref does not exist");
        }
        if (!Objects.equals(sourceRef.getTenantId(), key.getTenantId())
                || !Objects.equals(sourceRef.getContentType(), key.getContentType().name())
                || !Objects.equals(sourceRef.getContentKey(), key.getContentKey())) {
            throw new IllegalStateException("controlled content source ref belongs to another content");
        }
        if (!Objects.equals(sourceRef.getNativeVersionId(), sourceNativeVersionId)) {
            throw new IllegalStateException("controlled content source ref native version drifted");
        }
        if (parseStatus(sourceRef.getCanonicalStatus()) != ACTIVE) {
            throw new IllegalStateException("controlled content source ref is not active");
        }
    }

    @Transactional(readOnly = true)
    public ControlledContentVersionRefDO getActiveRef(ControlledContentKey key) {
        requireKey(key);
        return versionRefMapper.selectActive(key.getTenantId(), key.getContentType().name(), key.getContentKey());
    }

    @Transactional(readOnly = true)
    public ControlledContentVersionRefDO getVersionRef(ControlledContentKey key, Long nativeVersionId) {
        requireKey(key);
        if (nativeVersionId == null) {
            throw new IllegalArgumentException("nativeVersionId must not be null");
        }
        return versionRefMapper.selectByNativeVersion(key.getTenantId(), key.getContentType().name(),
                key.getContentKey(), nativeVersionId);
    }

    @Transactional(readOnly = true)
    public long countVersionRefTransitions(ControlledContentKey key, Long nativeVersionId,
                                           ControlledContentTransitionAction action) {
        requireKey(key);
        if (nativeVersionId == null) {
            throw new IllegalArgumentException("nativeVersionId must not be null");
        }
        if (action == null) {
            throw new IllegalArgumentException("action must not be null");
        }
        ControlledContentVersionRefDO ref = requireRefByNativeVersion(key, nativeVersionId);
        Long count = transitionAuditMapper.countByVersionRefIdAndAction(ref.getId(), action.name());
        if (count == null) {
            throw new IllegalStateException("controlled content transition count is missing");
        }
        return count;
    }

    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO transitionVersionRef(ControlledContentKey key, Long nativeVersionId,
                                                             ControlledContentCanonicalStatus toStatus,
                                                             String domainToStatus,
                                                             ControlledContentTransitionAction action,
                                                              Long actorId, String reason,
                                                              String approvalProcessInstanceId) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        ControlledContentVersionRefDO ref = requireRefByNativeVersion(key, nativeVersionId);
        return transitionVersionRef(key, ref, toStatus, domainToStatus, action, actorId, reason,
                approvalProcessInstanceId, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public ControlledContentVersionRefDO transitionVersionRefByDomainEvent(ControlledContentKey key,
                                                                           Long nativeVersionId,
                                                                           ControlledContentCanonicalStatus expectedFromStatus,
                                                                           ControlledContentCanonicalStatus toStatus,
                                                                            String domainToStatus,
                                                                            ControlledContentTransitionAction action,
                                                                            Long actorId, String reason,
                                                                            String approvalProcessInstanceId,
                                                                            String eventKey) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        String normalizedEventKey = requireEventKey(eventKey);
        validateSupportedAction(key, action);
        ControlledContentVersionRefDO ref = requireRefByNativeVersion(key, nativeVersionId);
        ControlledContentTransitionAuditDO existingAudit =
                transitionAuditMapper.selectByVersionRefIdAndActionAndEventKey(ref.getId(), action.name(),
                        normalizedEventKey);
        if (existingAudit != null) {
            return ref;
        }
        if (approvalProcessInstanceId != null
                && !Objects.equals(approvalProcessInstanceId, ref.getApprovalProcessInstanceId())) {
            throw new IllegalStateException("stale controlled content domain event: approval process drifted");
        }
        ControlledContentCanonicalStatus actualFromStatus = parseStatus(ref.getCanonicalStatus());
        if (expectedFromStatus != null && actualFromStatus != expectedFromStatus) {
            throw new IllegalStateException("stale controlled content domain event: expected "
                    + expectedFromStatus + " but was " + actualFromStatus);
        }
        return transitionVersionRef(key, ref, toStatus, domainToStatus, action, actorId, reason,
                approvalProcessInstanceId, normalizedEventKey);
    }

    private ControlledContentVersionRefDO transitionVersionRef(ControlledContentKey key, ControlledContentVersionRefDO ref,
                                                             ControlledContentCanonicalStatus toStatus,
                                                             String domainToStatus,
                                                             ControlledContentTransitionAction action,
                                                             Long actorId, String reason,
                                                             String approvalProcessInstanceId,
                                                             String eventKey) {
        validateSupportedAction(key, action);
        ControlledContentCanonicalStatus fromStatus = parseStatus(ref.getCanonicalStatus());
        stateMachine.validateTransition(fromStatus, toStatus, action);

        LocalDateTime transitionTime = LocalDateTime.now();
        Integer openCandidateUniqueFlag = stateMachine.isOpenCandidate(toStatus) ? 1 : null;
        Integer activeUniqueFlag = stateMachine.isActive(toStatus) ? 1 : null;
        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", ref.getId())
                .set("canonical_status", toStatus.name())
                .set("domain_status", domainToStatus)
                .set("approval_process_instance_id", approvalProcessInstanceId)
                .set("open_candidate_unique_flag", openCandidateUniqueFlag)
                .set("active_unique_flag", activeUniqueFlag)
                .set("last_transition_time", transitionTime)));

        insertAudit(key, ref.getId(), fromStatus, toStatus, ref.getDomainStatus(), domainToStatus, action,
                actorId, reason, eventKey, transitionTime);

        ref.setCanonicalStatus(toStatus.name());
        ref.setDomainStatus(domainToStatus);
        ref.setApprovalProcessInstanceId(approvalProcessInstanceId);
        ref.setOpenCandidateUniqueFlag(openCandidateUniqueFlag);
        ref.setActiveUniqueFlag(activeUniqueFlag);
        ref.setLastTransitionTime(transitionTime);
        return ref;
    }

    @Transactional(rollbackFor = Exception.class)
    public void publishVersionRefs(ControlledContentKey key, Long activeNativeVersionId, Long candidateNativeVersionId,
                                   String activeDomainToStatus, String candidateDomainToStatus, Long actorId,
                                   String reason) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        validateSupportedAction(key, SUPERSEDE_ACTIVE);
        validateSupportedAction(key, PUBLISH);
        ControlledContentVersionRefDO activeRef = requireRefByNativeVersion(key, activeNativeVersionId);
        ControlledContentVersionRefDO candidateRef = requireRefByNativeVersion(key, candidateNativeVersionId);
        ControlledContentCanonicalStatus activeFromStatus = parseStatus(activeRef.getCanonicalStatus());
        ControlledContentCanonicalStatus candidateFromStatus = parseStatus(candidateRef.getCanonicalStatus());
        stateMachine.validateTransition(activeFromStatus, SUPERSEDED, SUPERSEDE_ACTIVE);
        stateMachine.validateTransition(candidateFromStatus, ACTIVE, PUBLISH);

        LocalDateTime transitionTime = LocalDateTime.now();
        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", activeRef.getId())
                .set("canonical_status", SUPERSEDED.name())
                .set("domain_status", activeDomainToStatus)
                .set("successor_version_ref_id", candidateRef.getId())
                .set("successor_native_version_id", candidateNativeVersionId)
                .set("active_unique_flag", null)
                .set("open_candidate_unique_flag", null)
                .set("last_transition_time", transitionTime)));
        insertAudit(key, activeRef.getId(), activeFromStatus, SUPERSEDED, activeRef.getDomainStatus(),
                activeDomainToStatus, SUPERSEDE_ACTIVE, actorId, reason, null, transitionTime);

        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", candidateRef.getId())
                .set("canonical_status", ACTIVE.name())
                .set("domain_status", candidateDomainToStatus)
                .set("active_unique_flag", 1)
                .set("open_candidate_unique_flag", null)
                .set("last_transition_time", transitionTime)));
        insertAudit(key, candidateRef.getId(), candidateFromStatus, ACTIVE, candidateRef.getDomainStatus(),
                candidateDomainToStatus, PUBLISH, actorId, reason, null, transitionTime);
    }

    @Transactional(rollbackFor = Exception.class)
    public void finalizeVersionRefs(ControlledContentKey key, Long activeNativeVersionId, Long candidateNativeVersionId,
                                    String activeDomainToStatus, String candidateDomainToStatus, Long actorId,
                                    String reason, String eventKey) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        validateSupportedAction(key, SUPERSEDE_ACTIVE);
        validateSupportedAction(key, ControlledContentTransitionAction.FINALIZE_SUCCESS);
        String normalizedEventKey = requireEventKey(eventKey);
        ControlledContentVersionRefDO activeRef = requireRefByNativeVersion(key, activeNativeVersionId);
        ControlledContentVersionRefDO candidateRef = requireRefByNativeVersion(key, candidateNativeVersionId);
        ControlledContentTransitionAuditDO existingAudit =
                transitionAuditMapper.selectByVersionRefIdAndActionAndEventKey(candidateRef.getId(),
                        ControlledContentTransitionAction.FINALIZE_SUCCESS.name(),
                        normalizedEventKey + ":candidate");
        if (existingAudit != null) {
            return;
        }
        ControlledContentCanonicalStatus activeFromStatus = parseStatus(activeRef.getCanonicalStatus());
        ControlledContentCanonicalStatus candidateFromStatus = parseStatus(candidateRef.getCanonicalStatus());
        stateMachine.validateTransition(activeFromStatus, SUPERSEDED, SUPERSEDE_ACTIVE);
        stateMachine.validateTransition(candidateFromStatus, ACTIVE, ControlledContentTransitionAction.FINALIZE_SUCCESS);

        LocalDateTime transitionTime = LocalDateTime.now();
        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", activeRef.getId())
                .set("canonical_status", SUPERSEDED.name())
                .set("domain_status", activeDomainToStatus)
                .set("successor_version_ref_id", candidateRef.getId())
                .set("successor_native_version_id", candidateNativeVersionId)
                .set("active_unique_flag", null)
                .set("open_candidate_unique_flag", null)
                .set("last_transition_time", transitionTime)));
        insertAudit(key, activeRef.getId(), activeFromStatus, SUPERSEDED, activeRef.getDomainStatus(),
                activeDomainToStatus, SUPERSEDE_ACTIVE, actorId, reason, normalizedEventKey + ":active",
                transitionTime);

        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", candidateRef.getId())
                .set("canonical_status", ACTIVE.name())
                .set("domain_status", candidateDomainToStatus)
                .set("active_unique_flag", 1)
                .set("open_candidate_unique_flag", null)
                .set("last_transition_time", transitionTime)));
        insertAudit(key, candidateRef.getId(), candidateFromStatus, ACTIVE, candidateRef.getDomainStatus(),
                candidateDomainToStatus, ControlledContentTransitionAction.FINALIZE_SUCCESS, actorId, reason,
                normalizedEventKey + ":candidate", transitionTime);
    }

    @Transactional(rollbackFor = Exception.class)
    public void linkSuccessorRef(ControlledContentKey key, Long nativeVersionId, Long successorNativeVersionId) {
        requireKey(key);
        rejectRegistrationMutationWithoutProjection(key);
        ControlledContentVersionRefDO ref = requireRefByNativeVersion(key, nativeVersionId);
        ControlledContentVersionRefDO successorRef = requireRefByNativeVersion(key, successorNativeVersionId);
        requireSingleUpdate(versionRefMapper.update(null, new UpdateWrapper<ControlledContentVersionRefDO>()
                .eq("id", ref.getId())
                .set("successor_version_ref_id", successorRef.getId())
                .set("successor_native_version_id", successorNativeVersionId)));
    }

    private static void requireSingleUpdate(int affected) {
        if (affected != 1) {
            throw new IllegalStateException("受控版本登记已变化，更新行数应为 1，实际为 " + affected);
        }
    }

    private ControlledContentVersionRefDO requireRefByNativeVersion(ControlledContentKey key, Long nativeVersionId) {
        if (nativeVersionId == null) {
            throw new IllegalArgumentException("nativeVersionId must not be null");
        }
        ControlledContentVersionRefDO ref = versionRefMapper.selectByNativeVersion(key.getTenantId(),
                key.getContentType().name(), key.getContentKey(), nativeVersionId);
        if (ref == null) {
            throw new IllegalStateException("controlled content ref does not exist: "
                    + key.getContentType() + "/" + key.getContentKey() + "/" + nativeVersionId);
        }
        return ref;
    }

    private ControlledContentCanonicalStatus parseStatus(String status) {
        if (status == null) {
            throw new IllegalStateException("controlled content canonical status is required");
        }
        return ControlledContentCanonicalStatus.valueOf(status);
    }

    private void requireKey(ControlledContentKey key) {
        if (key == null) {
            throw new IllegalArgumentException("key must not be null");
        }
    }

    private void rejectRegistrationMutationWithoutProjection(ControlledContentKey key) {
        if (key.getContentType()
                == cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentType.DCC_REGISTRATION_CERTIFICATE) {
            throw new IllegalStateException("registration controlled content mutations require projection snapshots");
        }
    }

    private String requireEventKey(String eventKey) {
        if (eventKey == null || eventKey.trim().isEmpty()) {
            throw new IllegalArgumentException("eventKey must not be blank");
        }
        return eventKey.trim();
    }

    private void validateSupportedAction(ControlledContentKey key, ControlledContentTransitionAction action) {
        ControlledContentTransitionProfile profile = ControlledContentTransitionProfile.requiredFor(key.getContentType());
        if (!profile.supports(action)) {
            throw new IllegalStateException("unsupported controlled content action for "
                    + key.getContentType() + ": " + action);
        }
    }

    private void insertAudit(ControlledContentKey key, Long versionRefId, ControlledContentCanonicalStatus fromStatus,
                             ControlledContentCanonicalStatus toStatus, String domainFromStatus,
                             String domainToStatus, ControlledContentTransitionAction action, Long actorId,
                             String reason, String eventKey, LocalDateTime transitionTime) {
        ControlledContentTransitionAuditDO audit = ControlledContentTransitionAuditDO.builder()
                .tenantId(key.getTenantId())
                .versionRefId(versionRefId)
                .contentType(key.getContentType().name())
                .contentKey(key.getContentKey())
                .fromStatus(fromStatus == null ? null : fromStatus.name())
                .toStatus(toStatus.name())
                .domainFromStatus(domainFromStatus)
                .domainToStatus(domainToStatus)
                .action(action.name())
                .eventKey(eventKey)
                .actorId(actorId)
                .reason(reason)
                .createTime(transitionTime)
                .build();
        transitionAuditMapper.insert(audit);
    }

}
