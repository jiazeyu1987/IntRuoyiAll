package cn.iocoder.yudao.module.dcc.registrationcertificate.service.activation;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotEntrustedDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotEntrustedMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.renewal.DccRegistrationCertificateRenewalChange;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentKey;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentProjectionSnapshot;
import cn.iocoder.yudao.module.system.service.controlledcontent.ControlledContentRegistrationProjectionService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE;
import static cn.iocoder.yudao.module.system.enums.controlledcontent.ControlledContentType.DCC_REGISTRATION_CERTIFICATE;

@Service
public class DccRegistrationCertificateActivationService {

    private static final String MASTER_STATUS_ACTIVE = "ACTIVE";
    private static final String VERSION_STATUS_CURRENT = "CURRENT";
    private static final String VERSION_STATUS_PENDING = "PENDING_EFFECTIVE";
    private static final String VERSION_STATUS_OLD = "OLD";
    private static final String EVENT_TYPE_RENEWAL_UPLOADED = "RENEWAL_UPLOADED";
    private static final String EVENT_TYPE_CHANGE_APPLIED = "CHANGE_APPLIED";
    private static final String EVENT_TYPE_ACTIVATION_APPLIED = "ACTIVATION_APPLIED";

    private final DccRegistrationCertificateMapper certificateMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateSnapshotMapper snapshotMapper;
    private final DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper;
    private final JdbcTemplate jdbcTemplate;
    private final ControlledContentRegistrationProjectionService projectionService;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;
    private final DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService;

    public DccRegistrationCertificateActivationService(
            DccRegistrationCertificateMapper certificateMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateSnapshotMapper snapshotMapper,
            DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper,
            JdbcTemplate jdbcTemplate,
            ControlledContentRegistrationProjectionService projectionService,
            DccRegistrationCertificateBusinessClock businessClock,
            DccRegistrationCertificateBusinessEventNotifier businessEventNotifier,
            DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService) {
        this.certificateMapper = require(certificateMapper, "certificateMapper");
        this.versionMapper = require(versionMapper, "versionMapper");
        this.snapshotMapper = require(snapshotMapper, "snapshotMapper");
        this.entrustedMapper = require(entrustedMapper, "entrustedMapper");
        this.jdbcTemplate = require(jdbcTemplate, "jdbcTemplate");
        this.projectionService = require(projectionService, "projectionService");
        this.businessClock = require(businessClock, "businessClock");
        this.businessEventNotifier = require(businessEventNotifier, "businessEventNotifier");
        this.productCatalogRegistrationSyncService = require(
                productCatalogRegistrationSyncService, "productCatalogRegistrationSyncService");
    }

    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateActivationResult activateDueCandidate(
            DccRegistrationCertificateActivationCommand command) {
        validateCommand(command);
        DccRegistrationCertificateDO certificate = certificateMapper.selectByIdForUpdate(command.certificateId());
        ExistingActivation existing = findActivation(command.tenantId(), command.idempotencyKey());
        if (existing != null) {
            if (!Objects.equals(existing.certificateId(), command.certificateId())
                    || !Objects.equals(existing.oldVersionId(), command.currentVersionId())
                    || !Objects.equals(existing.currentVersionId(), command.pendingVersionId()))
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
            return existing.toResult();
        }
        if (command.currentVersionId() == null) return activateFirstPublication(command, certificate);
        if (alreadyActivated(command, certificate)) {
            return activatedResult(command, certificate.getCurrentSnapshotId(), false);
        }
        requirePendingState(command, certificate);
        DccRegistrationCertificateVersionDO current = requireVersion(
                command.tenantId(), command.certificateId(), command.currentVersionId(), VERSION_STATUS_CURRENT);
        DccRegistrationCertificateVersionDO pending = requireVersion(
                command.tenantId(), command.certificateId(), command.pendingVersionId(), VERSION_STATUS_PENDING);
        boolean ceRenewal = "RENEWAL_CERTIFICATE".equals(pending.getVersionType())
                && "CE".equals(cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                    requireSnapshot(command.pendingVersionId(), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT).getFactsJson()).getCertificateType());
        if (!ceRenewal && (pending.getEffectiveDate() == null || pending.getEffectiveDate().isAfter(businessClock.businessDate()))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        }
        var source = snapshotMapper.selectById(certificate.getCurrentSnapshotId());
        if (source == null || !Objects.equals(source.getVersionId(), current.getId())
                || DccRegistrationCertificateFacts.parse(source.getFactsJson()).isFiling()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        }
        RenewalVoidSelection voidSelection = renewalVoidSelection(command);
        var changes = DccRegistrationCertificateRenewalChange.listForRenewal(
                jdbcTemplate, command.tenantId(), command.certificateId());
        List<ReplayChange> replay = planReplay(command, changes, voidSelection);
        DccRegistrationCertificateSnapshotDO activationSnapshot = buildActivationSnapshot(
                command, changes, replay, voidSelection);

        LambdaUpdateWrapper<DccRegistrationCertificateVersionDO> oldVersionUpdate = new LambdaUpdateWrapper<DccRegistrationCertificateVersionDO>()
                        .eq(DccRegistrationCertificateVersionDO::getId, current.getId())
                        .eq(DccRegistrationCertificateVersionDO::getTenantId, command.tenantId())
                        .eq(DccRegistrationCertificateVersionDO::getCertificateId, command.certificateId())
                        .eq(DccRegistrationCertificateVersionDO::getStatus, VERSION_STATUS_CURRENT)
                        .set(DccRegistrationCertificateVersionDO::getStatus, voidSelection.voidOriginalCertificate() ? "VOIDED" : VERSION_STATUS_OLD);
        if (voidSelection.voidOriginalCertificate()) oldVersionUpdate
                .set(DccRegistrationCertificateVersionDO::getVoidedAt, businessClock.now())
                .set(DccRegistrationCertificateVersionDO::getVoidedBy, command.actorId())
                .set(DccRegistrationCertificateVersionDO::getVoidReason, "续证生效时按续证申请选择作废");
        requireSingle(versionMapper.update(null, oldVersionUpdate),
                REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        requireSingle(versionMapper.update(null,
                new LambdaUpdateWrapper<DccRegistrationCertificateVersionDO>()
                        .eq(DccRegistrationCertificateVersionDO::getId, pending.getId())
                        .eq(DccRegistrationCertificateVersionDO::getTenantId, command.tenantId())
                        .eq(DccRegistrationCertificateVersionDO::getCertificateId, command.certificateId())
                        .eq(DccRegistrationCertificateVersionDO::getStatus, VERSION_STATUS_PENDING)
                        .set(DccRegistrationCertificateVersionDO::getStatus, VERSION_STATUS_CURRENT)),
                REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        if (!voidSelection.voidChangeIds().isEmpty()) {
            int voided = jdbcTemplate.update("""
                    UPDATE dcc_registration_certificate_change
                       SET status='VOIDED', voided_at=?, voided_by=?, void_reason='续证生效：批件获批日期早于延续获批日期', row_version=row_version+1
                     WHERE tenant_id=? AND certificate_id=? AND id IN (%s) AND status='APPLIED' AND deleted=0
                    """.formatted(String.join(",", java.util.Collections.nCopies(voidSelection.voidChangeIds().size(), "?"))),
                    concatArgs(businessClock.now(), command.actorId(), command.tenantId(), command.certificateId(), voidSelection.voidChangeIds()));
            Integer remaining = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_change WHERE tenant_id=? AND certificate_id=? AND id IN (%s) AND status<>'VOIDED' AND deleted=0"
                    .formatted(String.join(",", java.util.Collections.nCopies(voidSelection.voidChangeIds().size(), "?"))), Integer.class,
                    java.util.stream.Stream.concat(java.util.stream.Stream.of(command.tenantId(), command.certificateId()), voidSelection.voidChangeIds().stream()).toArray());
            if (remaining == null || remaining != 0) throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
        requireSingle(certificateMapper.update(null,
                activationMaster(command, certificate, activationSnapshot)
                        .eq(DccRegistrationCertificateDO::getId, command.certificateId())
                        .eq(DccRegistrationCertificateDO::getTenantId, command.tenantId())
                        .eq(DccRegistrationCertificateDO::getStatus, MASTER_STATUS_ACTIVE)
                        .eq(DccRegistrationCertificateDO::getCurrentVersionId, command.currentVersionId())
                        .eq(DccRegistrationCertificateDO::getPendingVersionId, command.pendingVersionId())
                        .eq(DccRegistrationCertificateDO::getRowVersion, command.expectedRowVersion())
                        .set(DccRegistrationCertificateDO::getCurrentVersionId, command.pendingVersionId())
                        .set(DccRegistrationCertificateDO::getPendingVersionId, null)
                        .set(DccRegistrationCertificateDO::getCurrentSnapshotId, activationSnapshot.getId())
                        .setSql("row_version = row_version + 1")),
                REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);

        publishProjection(command);
        Long activationEventId = insertActivationEvent(command, certificate, activationSnapshot, voidSelection, pending.getApprovalDate());
        insertReplayRows(command, activationEventId, replay);
        businessEventNotifier.notifyRenewalCandidateActivated(
                command.tenantId(), certificate.getOwnerCompanyId(), command.certificateId(), pending.getId(),
                command.actorId(), command.idempotencyKey(), DccRegistrationCertificateFacts.parse(activationSnapshot.getFactsJson()).displayName(activationSnapshot.getProductName()),
                DccRegistrationCertificateBusinessEventNotifier.notificationNumber(activationSnapshot.getFactsJson()), pending.getEffectiveDate(), pending.getExpiryDate(),
                cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                        activationSnapshot.getFactsJson()).getCertificateType());
        productCatalogRegistrationSyncService.syncByRegistrationCertificateId(command.certificateId());
        return new DccRegistrationCertificateActivationResult(command.certificateId(), command.currentVersionId(),
                command.pendingVersionId(), activationSnapshot.getId(), true);
    }

    private DccRegistrationCertificateActivationResult activateFirstPublication(
            DccRegistrationCertificateActivationCommand command, DccRegistrationCertificateDO certificate) {
        if (certificate == null || !Objects.equals(certificate.getTenantId(), command.tenantId())
                || !"PENDING_FIRST_EFFECTIVE".equals(certificate.getStatus())
                || certificate.getCurrentVersionId() != null
                || !Objects.equals(certificate.getPendingVersionId(), command.pendingVersionId())
                || !Objects.equals(certificate.getRowVersion(), command.expectedRowVersion()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        var pending = requireVersion(command.tenantId(), command.certificateId(), command.pendingVersionId(), VERSION_STATUS_PENDING);
        if (pending.getEffectiveDate() == null || pending.getEffectiveDate().isAfter(businessClock.businessDate()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        var snapshot = requireSnapshot(pending.getId(), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        requireSingle(versionMapper.update(null, new LambdaUpdateWrapper<DccRegistrationCertificateVersionDO>()
                .eq(DccRegistrationCertificateVersionDO::getId, pending.getId())
                .eq(DccRegistrationCertificateVersionDO::getTenantId, command.tenantId())
                .eq(DccRegistrationCertificateVersionDO::getStatus, VERSION_STATUS_PENDING)
                .set(DccRegistrationCertificateVersionDO::getStatus, VERSION_STATUS_CURRENT)), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        requireSingle(certificateMapper.update(null, activationMaster(command, certificate, snapshot)
                .eq(DccRegistrationCertificateDO::getId, command.certificateId())
                .eq(DccRegistrationCertificateDO::getTenantId, command.tenantId())
                .eq(DccRegistrationCertificateDO::getStatus, "PENDING_FIRST_EFFECTIVE")
                .eq(DccRegistrationCertificateDO::getPendingVersionId, pending.getId())
                .eq(DccRegistrationCertificateDO::getRowVersion, command.expectedRowVersion())
                .set(DccRegistrationCertificateDO::getStatus, MASTER_STATUS_ACTIVE)
                .set(DccRegistrationCertificateDO::getCurrentVersionId, pending.getId())
                .set(DccRegistrationCertificateDO::getPendingVersionId, null)
                .set(DccRegistrationCertificateDO::getCurrentSnapshotId, snapshot.getId())
                .setSql("row_version=row_version+1")), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        publishProjection(command);
        insertActivationEvent(command, certificate, snapshot, new RenewalVoidSelection(false, List.of()), null);
        productCatalogRegistrationSyncService.syncByRegistrationCertificateId(command.certificateId());
        return new DccRegistrationCertificateActivationResult(command.certificateId(), null, pending.getId(), snapshot.getId(), true);
    }

    // The new company and project apply only when the corrected pending version actually becomes current.
    private LambdaUpdateWrapper<DccRegistrationCertificateDO> activationMaster(
            DccRegistrationCertificateActivationCommand command, DccRegistrationCertificateDO certificate,
            DccRegistrationCertificateSnapshotDO snapshot) {
        var update = new LambdaUpdateWrapper<DccRegistrationCertificateDO>();
        var owners = jdbcTemplate.queryForList("""
                SELECT owner_company_id FROM dcc_registration_certificate_audit
                 WHERE tenant_id=? AND certificate_id=? AND version_id=? AND result='SUCCESS'
                   AND event_type='MODIFY_CERTIFICATE_ATTRIBUTES' AND event_key LIKE 'DIRECT_CORRECTION:%'
                 ORDER BY id DESC LIMIT 1
                """, Long.class, command.tenantId(), command.certificateId(), command.pendingVersionId());
        if (!owners.isEmpty()) {
            var facts = DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
            var projects = facts.boundProjectCodeIds();
            if (owners.get(0) == null)
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
            update.set(DccRegistrationCertificateDO::getOwnerCompanyId, owners.get(0))
                    .set(DccRegistrationCertificateDO::getFirstObtainedDate, facts.getFirstObtainedDate())
                    .set(DccRegistrationCertificateDO::getProjectCodeId, projects.isEmpty() ? null : projects.get(0));
            certificate.setOwnerCompanyId(owners.get(0));
        }
        return update;
    }

    private DccRegistrationCertificateSnapshotDO buildActivationSnapshot(
            DccRegistrationCertificateActivationCommand command, List<DccRegistrationCertificateRenewalChange> changes,
            List<ReplayChange> changeRows, RenewalVoidSelection voidSelection) {
        DccRegistrationCertificateSnapshotDO pendingSnapshot = requireSnapshot(
                command.pendingVersionId(), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        var pendingFacts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                .parse(pendingSnapshot.getFactsJson());
        if (pendingFacts.isFiling()) throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        boolean domestic = "DOMESTIC".equals(pendingFacts.getCertificateType());
        List<Long> retainedChanges = domestic ? changes.stream().filter(DccRegistrationCertificateRenewalChange::isApplied)
                .map(DccRegistrationCertificateRenewalChange::id)
                .filter(id -> !voidSelection.voidChangeIds().contains(id)).toList() : List.of();
        String activationStatus = pendingFacts.statusOn(businessClock.businessDate());
        if (changeRows.isEmpty() && Objects.equals(activationStatus, pendingFacts.getCertificateStatus()) && (!domestic || (retainedChanges.isEmpty()
                && (pendingFacts.getDomesticChangeIds() == null || pendingFacts.getDomesticChangeIds().isEmpty())))) {
            return pendingSnapshot;
        }
        ReplayResult replay = replayChangesOnRenewal(command, changeRows, pendingSnapshot);
        DccRegistrationCertificateSnapshotDO source = replay.snapshot();
        if (source == null || !Objects.equals(source.getTenantId(), command.tenantId())
                || !Objects.equals(source.getVersionId(), command.pendingVersionId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
        DccRegistrationCertificateSnapshotDO copy = copySnapshot(source, command.pendingVersionId());
        // The renewal candidate already owns its initial snapshot revision. Replay creates a
        // new immutable snapshot for that same candidate version and must not reuse its revision.
        copy.setRevisionNo(pendingSnapshot.getRevisionNo() + 1);
        var replayFacts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(source.getFactsJson());
        if(!Objects.equals(pendingFacts.getCertificateType(),replayFacts.getCertificateType()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        replayFacts.setCertificateNo(pendingFacts.getCertificateNo());replayFacts.setClassification(pendingFacts.getClassification());
        replayFacts.setFirstObtainedDate(pendingFacts.getFirstObtainedDate());replayFacts.setApprovalDate(pendingFacts.getApprovalDate());
        replayFacts.setEffectiveDate(pendingFacts.getEffectiveDate());replayFacts.setExpiryDate(pendingFacts.getExpiryDate());
        replayFacts.setCertificateStatus(activationStatus);
        if ("CE".equals(replayFacts.getCertificateType()) && replayFacts.getCeCertificates() != null
                && !replayFacts.getCeCertificates().isEmpty())
            replayFacts.getCeCertificates().get(replayFacts.getCeCertificates().size()-1).setCertificateNo(pendingFacts.getCertificateNo());
        if ("DOMESTIC".equals(replayFacts.getCertificateType()))
            replayFacts.setDomesticChangeIds(retainedChanges);
        copy.setFactsJson(replayFacts.toJson());
        copy.setSourceChangeId(replay.sourceChangeId());
        copy.setEffectiveAt(businessClock.now());
        requireSingle(snapshotMapper.insert(copy), REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        for (DccRegistrationCertificateSnapshotEntrustedDO row : entrustedMapper.selectListBySnapshotId(replay.entrustedSourceSnapshotId())) {
            DccRegistrationCertificateSnapshotEntrustedDO entrusted =
                    DccRegistrationCertificateSnapshotEntrustedDO.builder()
                            .snapshotId(copy.getId())
                            .enterpriseId(row.getEnterpriseId())
                            .enterpriseNameSnapshot(row.getEnterpriseNameSnapshot())
                            .sortOrder(row.getSortOrder())
                            .build();
            entrusted.setTenantId(command.tenantId());
            requireSingle(entrustedMapper.insert(entrusted), REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
        return copy;
    }

    private ReplayResult replayChangesOnRenewal(
            DccRegistrationCertificateActivationCommand command, List<ReplayChange> changeRows,
            DccRegistrationCertificateSnapshotDO pendingSnapshot) {
        DccRegistrationCertificateSnapshotDO result = copySnapshot(pendingSnapshot, command.pendingVersionId());
        Long entrustedSourceSnapshotId = pendingSnapshot.getId();
        Long sourceChangeId = null;
        for (ReplayChange row : changeRows) {
            // The candidate was copied from the approved source. Keep pre-existing approval
            // links in the audit trail without overwriting later corrections to the candidate.
            if (row.inBaseline()) continue;
            Long changeId = row.change().id();
            DccRegistrationCertificateSnapshotDO changeSnapshot = snapshotMapper.selectById(row.change().resultingSnapshotId());
            if (changeSnapshot == null || !Objects.equals(changeSnapshot.getTenantId(), command.tenantId())
                    || !Objects.equals(changeSnapshot.getVersionId(), command.currentVersionId())
                    || !Objects.equals(changeSnapshot.getRevisionNo(), row.change().resultingRevision())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
            }
            List<ChangeItem> items = jdbcTemplate.query("""
                    SELECT item_type, after_value_json FROM dcc_registration_certificate_change_item
                     WHERE tenant_id=? AND change_id=? ORDER BY sort_order, id
                    """, (rs, index) -> new ChangeItem(rs.getString("item_type"), rs.getString("after_value_json")),
                    command.tenantId(), changeId);
            if (items.isEmpty()) throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
            for (ChangeItem item : items) {
                applyChangeItem(result, changeSnapshot, item);
                if ("PRODUCTION_ADDRESS".equals(item.itemType()) || "PRODUCTION_RELATION".equals(item.itemType()))
                    entrustedSourceSnapshotId = changeSnapshot.getId();
            }
            sourceChangeId = changeId;
        }
        return new ReplayResult(result, entrustedSourceSnapshotId, sourceChangeId);
    }

    private static void applyChangeItem(DccRegistrationCertificateSnapshotDO target,
                                        DccRegistrationCertificateSnapshotDO changeSnapshot, ChangeItem item) {
        switch (item.itemType()) {
            case "CERTIFICATE_INFORMATION" -> target.setFactsJson(readJsonString(item.afterValueJson()));
            case "PRODUCT_NAME" -> target.setProductName(readJsonString(item.afterValueJson()));
            case "REGISTRANT_NAME" -> target.setRegistrantName(readJsonString(item.afterValueJson()));
            case "MODEL_SPECIFICATION" -> target.setModelSpecification(readJsonString(item.afterValueJson()));
            case "STRUCTURE_COMPOSITION" -> target.setStructureComposition(readJsonString(item.afterValueJson()));
            case "INTENDED_USE" -> target.setIntendedUse(readJsonString(item.afterValueJson()));
            case "TECHNICAL_REQUIREMENTS" -> target.setTechnicalRequirements(readJsonString(item.afterValueJson()));
            case "RESIDENCE_ADDRESS" -> target.setResidenceAddress(readJsonString(item.afterValueJson()));
            case "PRODUCTION_ADDRESS" -> {
                Map<?, ?> relation = JsonUtils.parseObject(item.afterValueJson(), Map.class);
                target.setProductionAddress(readJsonString(JsonUtils.toJsonString(relation == null ? null : relation.get("value"))));
                target.setEntrustedProduction(Boolean.TRUE.equals(relation == null ? null : relation.get("entrustedProduction")));
                target.setSelfProduction(Boolean.TRUE.equals(relation == null ? null : relation.get("selfProduction")));
                target.setEntrustedEnterprisesJson(String.valueOf(relation == null ? "[]" : relation.get("entrustedEnterprisesJson")));
            }
            case "PRODUCTION_RELATION" -> {
                Map<?, ?> relation = JsonUtils.parseObject(item.afterValueJson(), Map.class);
                target.setEntrustedProduction(Boolean.TRUE.equals(relation == null ? null : relation.get("entrustedProduction")));
                target.setSelfProduction(Boolean.TRUE.equals(relation == null ? null : relation.get("selfProduction")));
                target.setEntrustedEnterprisesJson(String.valueOf(relation == null ? "[]" : relation.get("entrustedEnterprisesJson")));
            }
            case "OTHER_CONTENT" -> { /* audit-only item; certificate facts are unchanged */ }
            default -> throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
    }

    private static String readJsonString(String json) {
        Object parsed = JsonUtils.parseObject(json, Object.class);
        // 变更表单写入 {"value": "..."}，早期记录直接写入 JSON 字符串。
        Object value = parsed instanceof Map<?, ?> map ? map.get("value") : parsed;
        if (value instanceof String text) return text;
        throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
    }

    private RenewalVoidSelection renewalVoidSelection(DccRegistrationCertificateActivationCommand command) {
        var pending = versionMapper.selectById(command.pendingVersionId());
        var facts = DccRegistrationCertificateFacts.parse(requireSnapshot(
                command.pendingVersionId(), REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT).getFactsJson());
        if (!"DOMESTIC".equals(facts.getCertificateType())) return new RenewalVoidSelection(false, List.of());
        if (pending.getApprovalDate() == null)
            throw new ServiceException(400, "延续获批日期缺失，不能自动切换");
        List<Long> ids = jdbcTemplate.query("""
                SELECT id, approval_date FROM dcc_registration_certificate_change
                 WHERE tenant_id=? AND certificate_id=? AND status='APPLIED' AND deleted=0
                 ORDER BY id
                """, (rs, index) -> {
            var date = rs.getObject("approval_date", java.time.LocalDate.class);
            if (date == null) throw new ServiceException(400,
                    "历史批件获批日期缺失，需复核记录：" + rs.getLong("id"));
            return date.isBefore(pending.getApprovalDate()) ? rs.getLong("id") : null;
        }, command.tenantId(), command.certificateId());
        return new RenewalVoidSelection(false, ids.stream().filter(Objects::nonNull).toList());
    }

    private static Object[] concatArgs(Object first, Object second, Object third, Object fourth, List<Long> ids) {
        Object[] values = new Object[4 + ids.size()];
        values[0] = first; values[1] = second; values[2] = third; values[3] = fourth;
        for (int i = 0; i < ids.size(); i++) values[4 + i] = ids.get(i);
        return values;
    }

    private List<ReplayChange> planReplay(DccRegistrationCertificateActivationCommand command,
            List<DccRegistrationCertificateRenewalChange> changes, RenewalVoidSelection selection) {
        List<LifecycleRow> rows = lifecycleRows(command.tenantId(), command.certificateId());
        var byEvent = changes.stream().collect(java.util.stream.Collectors.toMap(
                DccRegistrationCertificateRenewalChange::eventId, java.util.function.Function.identity()));
        if (!changes.stream().map(DccRegistrationCertificateRenewalChange::id).toList()
                .containsAll(selection.voidChangeIds())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
        if (rows.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
        }
        LifecycleRow renewal = rows.stream()
                .filter(row -> EVENT_TYPE_RENEWAL_UPLOADED.equals(row.eventType()))
                .filter(row -> Objects.equals(row.sourceVersionId(), command.currentVersionId()))
                .filter(row -> Objects.equals(row.targetVersionId(), command.pendingVersionId()))
                .findFirst()
                .orElseThrow(() -> new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE));
        List<ReplayChange> replay = new java.util.ArrayList<>();
        // Changes already approved when the renewal was submitted also remain applicable
        // when their actual approval date is on or after the renewal approval date.
        for (LifecycleRow row : rows) {
            if (row.eventSequence() >= renewal.eventSequence()) break;
            var change = byEvent.get(row.id());
            if (change != null && change.isApplied() && !selection.voidChangeIds().contains(change.id())
                    && Objects.equals(row.sourceVersionId(), command.currentVersionId())) {
                if (change.resultingSnapshotId() == null || change.resultingRevision() == null)
                    throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
                replay.add(new ReplayChange(row.eventSequence(), change, true));
            }
        }
        int expectedSequence = renewal.eventSequence();
        for (LifecycleRow row : rows.stream()
                .filter(item -> item.eventSequence() >= renewal.eventSequence())
                .toList()) {
            if (row.eventSequence() != expectedSequence) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
            }
            if (expectedSequence == renewal.eventSequence() && !Objects.equals(row.id(), renewal.id())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
            }
            var change = byEvent.get(row.id());
            boolean direct = EVENT_TYPE_CHANGE_APPLIED.equals(row.eventType());
            if (direct && change == null) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
            }
            if (change != null && change.isApplied() && !selection.voidChangeIds().contains(change.id())) {
                if (!Objects.equals(row.sourceVersionId(), command.currentVersionId())
                        || !Objects.equals(row.targetVersionId(), command.currentVersionId())
                        || change.resultingSnapshotId() == null || change.resultingRevision() == null
                        || row.baselineSnapshotRevision() == null
                        || (direct && !Objects.equals(row.targetSnapshotId(), change.resultingSnapshotId()))
                        || (change.resultingRevision() != row.baselineSnapshotRevision() + 1
                            && !Objects.equals(change.resultingRevision(), row.baselineSnapshotRevision()))) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_REPLAY_INCOMPLETE);
                }
                replay.add(new ReplayChange(row.eventSequence(), change, false));
            }
            expectedSequence++;
        }
        return replay;
    }

    private List<LifecycleRow> lifecycleRows(Long tenantId, Long certificateId) {
        return jdbcTemplate.query("""
                SELECT id, source_version_id, target_version_id, source_snapshot_id, target_snapshot_id,
                       event_type, event_sequence, baseline_row_version, baseline_snapshot_revision
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND certificate_id = ?
                 ORDER BY event_sequence ASC, id ASC
                """, (rs, rowNum) -> new LifecycleRow(
                rs.getLong("id"),
                rs.getObject("source_version_id", Long.class),
                rs.getObject("target_version_id", Long.class),
                rs.getObject("source_snapshot_id", Long.class),
                rs.getObject("target_snapshot_id", Long.class),
                rs.getString("event_type"),
                rs.getInt("event_sequence"),
                rs.getObject("baseline_row_version", Integer.class),
                rs.getObject("baseline_snapshot_revision", Integer.class)), tenantId, certificateId);
    }

    private void publishProjection(DccRegistrationCertificateActivationCommand command) {
        ControlledContentKey key = ControlledContentKey.of(command.tenantId(), DCC_REGISTRATION_CERTIFICATE,
                String.valueOf(command.certificateId()));
        try {
            projectionService.publish(key,
                    ControlledContentProjectionSnapshot.of(key, command.currentVersionId(), command.pendingVersionId()),
                    ControlledContentProjectionSnapshot.of(key, command.pendingVersionId(), null),
                    VERSION_STATUS_OLD, VERSION_STATUS_CURRENT, command.actorId(),
                    "注册证候选版本已到达生效日期");
        } catch (RuntimeException exception) {
            ServiceException mapped = new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
            mapped.initCause(exception);
            throw mapped;
        }
    }

    private Long insertActivationEvent(DccRegistrationCertificateActivationCommand command,
                                       DccRegistrationCertificateDO certificate,
                                       DccRegistrationCertificateSnapshotDO activationSnapshot,
                                       RenewalVoidSelection selection, java.time.LocalDate approvalDate) {
        Integer nextSequence = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(event_sequence), 0) + 1
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND certificate_id = ?
                """, Integer.class, command.tenantId(), command.certificateId());
        try {
            int affected = jdbcTemplate.update("""
                    INSERT INTO dcc_registration_certificate_lifecycle_event
                      (tenant_id, owner_company_id, certificate_id, source_version_id, target_version_id,
                       source_snapshot_id, target_snapshot_id, event_key, event_type, event_sequence,
                       baseline_row_version, baseline_snapshot_revision, actor_id, detail_json, occurred_at, creator)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, command.tenantId(), certificate.getOwnerCompanyId(), command.certificateId(),
                    command.currentVersionId(), command.pendingVersionId(), certificate.getCurrentSnapshotId(),
                    activationSnapshot.getId(), command.idempotencyKey(), EVENT_TYPE_ACTIVATION_APPLIED,
                    nextSequence, command.expectedRowVersion(), activationSnapshot.getRevisionNo(),
                    command.actorId(), JsonUtils.toJsonString(new ActivationDetail(command.certificateId(),
                            command.currentVersionId(), command.pendingVersionId(), activationSnapshot.getId(),
                            approvalDate, selection.voidOriginalCertificate(), selection.voidChangeIds())),
                    businessClock.now(), String.valueOf(command.actorId()));
            requireSingle(affected, REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
        } catch (DuplicateKeyException exception) {
            ExistingActivation existing = findActivation(command.tenantId(), command.idempotencyKey());
            if (existing != null) {
                return existing.activationEventId();
            }
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
        }
        Long id = jdbcTemplate.queryForObject("""
                SELECT id
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND event_key = ? AND event_type = ?
                """, Long.class, command.tenantId(), command.idempotencyKey(), EVENT_TYPE_ACTIVATION_APPLIED);
        if (id == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
        }
        return id;
    }

    private void insertReplayRows(DccRegistrationCertificateActivationCommand command, Long activationEventId,
                                  List<ReplayChange> sourceRows) {
        int appliedSequence = 1;
        for (ReplayChange row : sourceRows) {
            try {
                requireSingle(jdbcTemplate.update("""
                        INSERT INTO dcc_registration_certificate_activation_replay
                          (tenant_id, activation_event_id, source_event_id, certificate_id, source_sequence,
                           applied_sequence, replay_result, detail_json, creator)
                        VALUES (?, ?, ?, ?, ?, ?, 'APPLIED', ?, ?)
                        """, command.tenantId(), activationEventId, row.change().eventId(), command.certificateId(),
                        row.eventSequence(), appliedSequence++,
                        JsonUtils.toJsonString(new ReplayDetail(row.change().eventId(), row.change().resultingSnapshotId())),
                        String.valueOf(command.actorId())),
                        REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
            } catch (DuplicateKeyException exception) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_EVENT_CONFLICT);
            }
        }
    }

    private ExistingActivation findActivation(Long tenantId, String eventKey) {
        if (isBlank(eventKey)) {
            return null;
        }
        List<ExistingActivation> rows = jdbcTemplate.query("""
                SELECT id, certificate_id, source_version_id, target_version_id, target_snapshot_id
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND event_key = ? AND event_type = ?
                """, (rs, rowNum) -> new ExistingActivation(
                rs.getLong("id"),
                rs.getLong("certificate_id"),
                rs.getObject("source_version_id", Long.class),
                rs.getLong("target_version_id"),
                rs.getLong("target_snapshot_id")), tenantId, eventKey, EVENT_TYPE_ACTIVATION_APPLIED);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private boolean alreadyActivated(DccRegistrationCertificateActivationCommand command,
                                     DccRegistrationCertificateDO certificate) {
        if (certificate == null || !Objects.equals(certificate.getTenantId(), command.tenantId())) {
            return false;
        }
        DccRegistrationCertificateVersionDO old = versionMapper.selectById(command.currentVersionId());
        DccRegistrationCertificateVersionDO current = versionMapper.selectById(command.pendingVersionId());
        return MASTER_STATUS_ACTIVE.equals(certificate.getStatus())
                && Objects.equals(certificate.getCurrentVersionId(), command.pendingVersionId())
                && certificate.getPendingVersionId() == null
                && old != null && Objects.equals(old.getTenantId(), command.tenantId())
                && VERSION_STATUS_OLD.equals(old.getStatus())
                && current != null && Objects.equals(current.getTenantId(), command.tenantId())
                && VERSION_STATUS_CURRENT.equals(current.getStatus());
    }

    private DccRegistrationCertificateActivationResult activatedResult(
            DccRegistrationCertificateActivationCommand command, Long snapshotId, boolean activated) {
        return new DccRegistrationCertificateActivationResult(command.certificateId(), command.currentVersionId(),
                command.pendingVersionId(), snapshotId, activated);
    }

    private void requirePendingState(DccRegistrationCertificateActivationCommand command,
                                     DccRegistrationCertificateDO certificate) {
        if (certificate == null || !Objects.equals(certificate.getTenantId(), command.tenantId())
                || !Objects.equals(certificate.getId(), command.certificateId())
                || !MASTER_STATUS_ACTIVE.equals(certificate.getStatus())
                || !Objects.equals(certificate.getCurrentVersionId(), command.currentVersionId())
                || !Objects.equals(certificate.getPendingVersionId(), command.pendingVersionId())
                || !Objects.equals(certificate.getRowVersion(), command.expectedRowVersion())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        }
    }

    private DccRegistrationCertificateVersionDO requireVersion(
            Long tenantId, Long certificateId, Long versionId, String status) {
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(versionId);
        if (version == null || !Objects.equals(version.getTenantId(), tenantId)
                || !Objects.equals(version.getCertificateId(), certificateId)
                || !status.equals(version.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        }
        return version;
    }

    private DccRegistrationCertificateSnapshotDO requireSnapshot(Long versionId, ErrorCode errorCode) {
        List<DccRegistrationCertificateSnapshotDO> snapshots = snapshotMapper.selectListByVersionId(versionId);
        if (snapshots == null || snapshots.isEmpty()) {
            throw new ServiceException(errorCode);
        }
        return snapshots.get(snapshots.size() - 1);
    }

    private DccRegistrationCertificateSnapshotDO copySnapshot(DccRegistrationCertificateSnapshotDO source,
                                                              Long pendingVersionId) {
        DccRegistrationCertificateSnapshotDO copy = DccRegistrationCertificateSnapshotDO.builder()
                .versionId(pendingVersionId)
                .revisionNo(source.getRevisionNo())
                .sourceChangeId(source.getSourceChangeId())
                .factsJson(source.getFactsJson())
                .productName(source.getProductName())
                .registrantName(source.getRegistrantName())
                .modelSpecification(source.getModelSpecification())
                .structureComposition(source.getStructureComposition())
                .intendedUse(source.getIntendedUse())
                .technicalRequirements(source.getTechnicalRequirements())
                .residenceAddress(source.getResidenceAddress())
                .productionAddress(source.getProductionAddress())
                .entrustedProduction(source.getEntrustedProduction())
                .selfProduction(source.getSelfProduction())
                .entrustedEnterprisesJson(source.getEntrustedEnterprisesJson())
                .effectiveAt(source.getEffectiveAt())
                .build();
        copy.setTenantId(source.getTenantId());
        return copy;
    }

    private void validateCommand(DccRegistrationCertificateActivationCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId() <= 0
                || command.actorId() == null || command.actorId() <= 0
                || command.certificateId() == null || command.certificateId() <= 0
                || command.expectedRowVersion() == null || command.expectedRowVersion() <= 0
                || command.currentVersionId() != null && command.currentVersionId() <= 0
                || command.pendingVersionId() == null || command.pendingVersionId() <= 0
                || isBlank(command.idempotencyKey()) || isBlank(command.requestTraceId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACTIVATION_BASE_CONFLICT);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static void requireSingle(int affected, ErrorCode errorCode) {
        if (affected != 1) {
            throw new ServiceException(errorCode);
        }
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        return value;
    }

    private record LifecycleRow(Long id, Long sourceVersionId, Long targetVersionId,
                                Long sourceSnapshotId, Long targetSnapshotId, String eventType,
                                int eventSequence, Integer baselineRowVersion,
                                Integer baselineSnapshotRevision) {
    }

    private record ChangeItem(String itemType, String afterValueJson) { }
    private record ReplayChange(int eventSequence, DccRegistrationCertificateRenewalChange change, boolean inBaseline) { }
    private record ReplayResult(DccRegistrationCertificateSnapshotDO snapshot, Long entrustedSourceSnapshotId,
                                Long sourceChangeId) { }

    private record ExistingActivation(Long activationEventId, Long certificateId, Long oldVersionId,
                                      Long currentVersionId, Long currentSnapshotId) {
        DccRegistrationCertificateActivationResult toResult() {
            return new DccRegistrationCertificateActivationResult(certificateId, oldVersionId, currentVersionId,
                    currentSnapshotId, false);
        }
    }

    private record ActivationDetail(Long certificateId, Long oldVersionId, Long currentVersionId,
                                    Long currentSnapshotId, java.time.LocalDate renewalApprovalDate,
                                    boolean voidOriginalCertificate, List<Long> voidChangeIds) {
    }

    private record ReplayDetail(Long sourceEventId, Long targetSnapshotId) {
    }

    private record RenewalVoidSelection(boolean voidOriginalCertificate, List<Long> voidChangeIds) { }
}
