package cn.iocoder.yudao.module.dcc.registrationcertificate.service.change;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProductionRelation;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateEntrustedEnterprise;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_IDEMPOTENCY_KEY_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_LIFECYCLE_EVENT_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_STATUS_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_TOP_LEVEL_VOID_REASON_REQUIRED;

@Service
public class DccRegistrationCertificateChangeService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator projectPrerequisites;

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_CURRENT = "CURRENT";
    private static final String STATUS_VOIDED = "VOIDED";
    private static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    private static final String STATUS_APPLIED = "APPLIED";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String REQUEST_STATUS_SUBMITTED = "SUBMITTED";
    private static final String REQUEST_STATUS_APPROVED = "APPROVED";
    private static final String REQUEST_TYPE_UPLOAD_CERTIFICATE = "UPLOAD_CERTIFICATE";
    private static final String REQUEST_OPERATION_CHANGE_CERTIFICATE = "CHANGE_CERTIFICATE";
    private static final String REQUEST_FILE_STATUS_REQUESTED = "REQUESTED";
    private static final String EVENT_CHANGE_APPLIED = "CHANGE_APPLIED";
    private static final String EVENT_CHANGE_SUBMITTED = "CHANGE_SUBMITTED";
    private static final String EVENT_CERTIFICATE_VOIDED = "CERTIFICATE_VOIDED";
    private static final String FILE_OWNER_CHANGE = "CHANGE";
    private static final String FILE_KIND_CHANGE_APPROVAL = "CHANGE_APPROVAL";
    private static final String FILE_STATUS_BOUND = "BOUND";

    private static final String FDA_LISTING = "FDA_LISTING_SCREENSHOT";
    private static final Map<String, String> STRUCTURED_COLUMNS = new LinkedHashMap<>();

    static {
        STRUCTURED_COLUMNS.put("CERTIFICATE_INFORMATION", "factsJson");
        STRUCTURED_COLUMNS.put("PRODUCTION_RELATION", "productionRelation");
        STRUCTURED_COLUMNS.put("PRODUCT_NAME", "productName");
        STRUCTURED_COLUMNS.put("REGISTRANT_NAME", "registrantName");
        STRUCTURED_COLUMNS.put("MODEL_SPECIFICATION", "modelSpecification");
        STRUCTURED_COLUMNS.put("STRUCTURE_COMPOSITION", "structureComposition");
        STRUCTURED_COLUMNS.put("INTENDED_USE", "intendedUse");
        STRUCTURED_COLUMNS.put("TECHNICAL_REQUIREMENTS", "technicalRequirements");
        STRUCTURED_COLUMNS.put("RESIDENCE_ADDRESS", "residenceAddress");
        STRUCTURED_COLUMNS.put("PRODUCTION_ADDRESS", "productionAddress");
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService historicalAccessPolicy;

    @jakarta.annotation.Resource
    private DccRegistrationCertificateRevocationGuard revocationGuard;

    private final JdbcTemplate jdbcTemplate;
    private final FileService fileService;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;
    private final DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService;
    private final DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService;

    public DccRegistrationCertificateChangeService(JdbcTemplate jdbcTemplate,
                                                    FileService fileService,
                                                    DccRegistrationCertificateBusinessClock businessClock,
                                                    DccRegistrationCertificateBusinessEventNotifier businessEventNotifier,
                                                    DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService,
                                                    DccProductCatalogRegistrationSyncService productCatalogRegistrationSyncService) {
        this.jdbcTemplate = require(jdbcTemplate, "jdbcTemplate");
        this.fileService = require(fileService, "fileService");
        this.businessClock = require(businessClock, "businessClock");
        this.businessEventNotifier = require(businessEventNotifier, "businessEventNotifier");
        this.projectCodeFileAssociationService = require(
                projectCodeFileAssociationService, "projectCodeFileAssociationService");
        this.productCatalogRegistrationSyncService = require(
                productCatalogRegistrationSyncService, "productCatalogRegistrationSyncService");
    }

    @Transactional(rollbackFor = Exception.class)
    public Long submitHistoricalApprovalDateSupplement(Long tenantId, Long actorId, Long certificateId,
            String key, String traceId, Long targetVersionId, Integer revision, LocalDate date,
            String reason, Long evidenceFileId) {
        if (isBlank(key)) throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_KEY_REQUIRED);
        if (isBlank(reason) || reason.length() > 1000 || targetVersionId == null || revision == null || evidenceFileId == null)
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请填写完整的历史批准日期补录信息");
        historicalAccessPolicy.assertOldViewAllowed(tenantId, actorId, certificateId, businessClock.now());
        String hash = sha256(JsonUtils.toJsonString(java.util.Arrays.asList(tenantId, actorId, certificateId,
                targetVersionId, revision, date, reason.trim(), evidenceFileId)).getBytes(StandardCharsets.UTF_8));
        ExistingEvent existing = findExistingEvent(tenantId, key);
        if (existing != null) return replayChangeSubmission(existing, hash, actorId);
        CertificateState state = requireHistoricalState(tenantId, certificateId, targetVersionId, revision);
        String corrected = supplementFacts(state.snapshot().factsJson(), date, businessClock.businessDate());
        var evidence = requireHistoricalEvidence(tenantId, targetVersionId, evidenceFileId);
        ensureNoOpenChangeApproval(tenantId, certificateId);
        var command = new DccRegistrationCertificateChangeCommand(tenantId, actorId, key, traceId, certificateId,
                state.rowVersion(), date, Map.of("CERTIFICATE_INFORMATION", corrected), reason.trim(),
                null, null, null, null);
        validateBaseCommand(command);
        var selection = new ChangeSelection(command.structuredValues(), reason.trim(), List.of("CERTIFICATE_INFORMATION", "OTHER_CONTENT"));
        Long eventId = insertLifecycleEvent(command, state, state.snapshotId(), EVENT_CHANGE_SUBMITTED, hash, selection.itemTypes());
        Long changeId = insertPendingChange(command, state, eventId, selection.itemTypes());
        // Each bound business file owns a distinct infra record; preserve the original version evidence.
        Long approvalEvidenceId = fileService.createFileAndReturnId(evidence.file().content(),
                evidence.file().originalName(), "dcc/registration-certificate/historical-date/" + changeId,
                evidence.file().mimeType());
        if (Objects.equals(approvalEvidenceId, evidence.infraFileId()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        Long businessFileId = insertChangeFile(command, changeId, approvalEvidenceId, evidence.file());
        insertChangeItems(command, tenantId, changeId, state.snapshot(), state.snapshot().withSupplementFacts(corrected), selection);
        Long requestId = insertApprovalRequest(command, state, changeId, hash);
        var detail = JsonUtils.parseObject(jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE tenant_id=? AND id=?", String.class, tenantId, requestId), Map.class);
        detail.put("historicalApprovalDateSupplement", true);
        detail.put("targetVersionId", targetVersionId);
        detail.put("targetVersionNo", jdbcTemplate.queryForObject("SELECT version_no FROM dcc_registration_certificate_version WHERE tenant_id=? AND id=? AND certificate_id=? AND deleted=0", Integer.class, tenantId, targetVersionId, certificateId));
        detail.put("expectedSnapshotRevision", revision);
        detail.put("evidenceFileId", evidenceFileId);
        detail.put("evidenceSha256", evidence.file().sha256());
        detail.put("reason", reason.trim());
        detail.put("originalApprovalDate", null);
        requireSingle(jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET purpose=?, detail_json=? WHERE tenant_id=? AND id=?",
                "旧版本批准日期补录：未填写 → " + date + "；依据：" + evidence.file().originalName(), JsonUtils.toJsonString(detail), tenantId, requestId), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        requireSingle(jdbcTemplate.update("UPDATE dcc_registration_certificate_change SET approval_request_id=? WHERE tenant_id=? AND id=? AND approval_request_id IS NULL", requestId, tenantId, changeId), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        insertApprovalRequestFile(tenantId, requestId, businessFileId, hash);
        return requestId;
    }

    /** Preserve every original fact; only the missing date may be supplied. */
    static String supplementFacts(String json, LocalDate date, LocalDate today) {
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(json);
        if (facts.isFiling() || !Set.of("DOMESTIC", "CE").contains(facts.getCertificateType()) || facts.getApprovalDate() != null)
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("仅支持国内或CE旧版本缺失批准日期的补录");
        if (date == null || date.isAfter(today)
                || facts.getFirstObtainedDate() != null && date.isBefore(facts.getFirstObtainedDate())
                || "DOMESTIC".equals(facts.getCertificateType()) && facts.getEffectiveDate() != null && date.isAfter(facts.getEffectiveDate())
                || facts.getExpiryDate() != null && !date.isBefore(facts.getExpiryDate()))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("补录批准日期不符合首次获证、生效或到期日期关系，且不能晚于今天");
        Map<String, Object> original = new LinkedHashMap<>(JsonUtils.parseObject(json, Map.class));
        original.put("approvalDate", date.toString());
        return JsonUtils.toJsonString(original);
    }

    private DccRegistrationCertificateChangeResult approveHistoricalSupplement(Long tenantId, Long approverId,
            Long requestId, ChangeApplication application, Map<?, ?> detail, LocalDateTime reviewedAt) {
        LocalDateTime effectiveReviewedAt = reviewedAt == null ? businessClock.now() : reviewedAt;
        Long requester = jdbcTemplate.queryForObject("SELECT requester_user_id FROM dcc_registration_certificate_access_request WHERE tenant_id=? AND id=?", Long.class, tenantId, requestId);
        if (Objects.equals(requester, approverId))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("申请人不能审批自己的历史日期补录");
        historicalAccessPolicy.assertOldViewAllowed(tenantId, requester, application.certificateId(), businessClock.now());
        var state = requireHistoricalState(tenantId, application.certificateId(), application.sourceVersionId(), ((Number)detail.get("expectedSnapshotRevision")).intValue());
        if (!Objects.equals(state.snapshotId(), application.sourceSnapshotId())) throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        var evidence = requireHistoricalEvidence(tenantId, state.versionId(), ((Number)detail.get("evidenceFileId")).longValue());
        if (!Objects.equals(evidence.file().sha256(), detail.get("evidenceSha256"))) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        String corrected = supplementFacts(state.snapshot().factsJson(), LocalDate.parse((String)detail.get("approvalDate")), businessClock.businessDate());
        var projection = loadApprovedProjection(tenantId, application.changeId());
        if (projection.structuredValues().size() != 1 || !Objects.equals(JsonUtils.parseObject(corrected, Map.class), JsonUtils.parseObject(projection.structuredValues().get("CERTIFICATE_INFORMATION"), Map.class)))
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        Long snapshotId = insertSnapshot(tenantId, state.versionId(), state.snapshot().withSupplementFacts(corrected), state.snapshot().effectiveAt(), application.changeId());
        // Preserve the original effective time and entrusted-enterprise evidence as well as all facts.
        jdbcTemplate.update("INSERT INTO dcc_registration_certificate_snapshot_entrusted (tenant_id,snapshot_id,enterprise_id,enterprise_name_snapshot,sort_order) SELECT tenant_id,?,enterprise_id,enterprise_name_snapshot,sort_order FROM dcc_registration_certificate_snapshot_entrusted WHERE tenant_id=? AND snapshot_id=? AND deleted=0", snapshotId, tenantId, state.snapshotId());
        requireSingle(jdbcTemplate.update("UPDATE dcc_registration_certificate_change SET resulting_snapshot_id=?,status='APPLIED',reviewer_user_id=?,reviewed_at=?,applied_at=? WHERE tenant_id=? AND id=? AND status='PENDING_APPROVAL' AND approval_request_id=?",
                snapshotId, approverId, effectiveReviewedAt, effectiveReviewedAt, tenantId, application.changeId(), requestId), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        updateRequestFileStatuses(tenantId, requestId, "APPROVED");
        return new DccRegistrationCertificateChangeResult(application.certificateId(), application.changeId(), state.snapshotId(), snapshotId, STATUS_APPLIED);
    }

    private HistoricalEvidence requireHistoricalEvidence(Long tenantId, Long versionId, Long fileId) {
        var rows = jdbcTemplate.queryForList("SELECT infra_file_id,original_name,mime_type,sha256 FROM dcc_registration_certificate_file WHERE tenant_id=? AND id=? AND owner_type='VERSION' AND owner_id=? AND status='BOUND' AND file_kind IN ('REGISTRATION_CERTIFICATE','CERTIFICATE_ATTACHMENT') AND deleted=0", tenantId, fileId, versionId);
        if (rows.size() != 1) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        var row = rows.get(0);
        Long infraId = ((Number)row.get("infra_file_id")).longValue();
        var infra = fileService.getFile(infraId);
        if (infra == null) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        byte[] content;
        try { content = fileService.getFileContent(infra.getConfigId(), infra.getPath()); }
        catch (Exception ex) { throw new IllegalStateException("读取历史批准日期补录依据文件失败", ex); }
        if (content == null || content.length == 0 || !Objects.equals(sha256(content), row.get("sha256"))) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        var name = String.valueOf(row.get("original_name"));
        cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator.validate(name, content);
        return new HistoricalEvidence(infraId, new ChangeUploadFile(name, String.valueOf(row.get("mime_type")), content.length, content, sha256(content)));
    }

    private record HistoricalEvidence(Long infraFileId, ChangeUploadFile file) {}

    @Transactional(rollbackFor = Exception.class)
    @org.springframework.security.access.prepost.PreAuthorize("denyAll()")
    public DccRegistrationCertificateChangeResult applyChange(DccRegistrationCertificateChangeCommand command) {
        validateBaseCommand(command);
        var retained = retainedMaterials(command);
        ChangeUploadFile uploadFile = primaryUpload(command,retained);
        if (uploadFile == null) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        String payloadHash = payloadHash("CHANGE", command, uploadFile);
        ExistingEvent existing = findExistingEvent(command.tenantId(), command.idempotencyKey());
        if (existing != null) {
            return replayChange(existing, payloadHash);
        }
        ChangeSelection selection = validateSelection(command);
        CertificateState state = requireCurrentState(command.tenantId(), command.certificateId(),
                command.expectedRowVersion());
        var currentFacts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        if (currentFacts.isFiling()) throw invalidParamException("备案凭证变更须提交审批");
        var targetFacts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                command.structuredValues() == null ? state.snapshot().factsJson() : command.structuredValues().getOrDefault("CERTIFICATE_INFORMATION", state.snapshot().factsJson()));
        validateFdaDescriptions(command, retained, targetFacts, state.versionId());
        if (newKNumber(currentFacts, targetFacts)) throw invalidParamException("更换 K 号请通过变更申请提交审核");
        if (!targetFacts.is510k() && uploadFile == null) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        if (targetFacts.is510k() && (!command.fdaLabelingFiles().isEmpty() || command.productDescriptionFiles() != null && !command.productDescriptionFiles().isEmpty()))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("510(k)请按指定三类材料上传，旧Labeling不能替代Indications for Use");
        if (!targetFacts.is510k() && !command.fdaIndicationsFiles().isEmpty()) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        validateChangeApprovalDate(state, command);
        validateFactsReplacement(state.snapshot(), command.structuredValues(), false);
        Long infraFileId = fileService.createFileAndReturnId(
                uploadFile.content(), uploadFile.originalName(),
                "dcc/registration-certificate/change/" + command.certificateId(), uploadFile.mimeType());

        Long resultingSnapshotId = state.snapshotId();
        SnapshotRow target = state.snapshot();
        if (!selection.structuredValues().isEmpty()) {
            target = state.snapshot().withChanges(selection.structuredValues(), command);
            resultingSnapshotId = insertSnapshot(command.tenantId(), state.versionId(), target);
        }

        requireSingle(jdbcTemplate.update("""
                        UPDATE dcc_registration_certificate
                           SET current_snapshot_id = ?, row_version = row_version + 1
                         WHERE id = ? AND tenant_id = ? AND status = ?
                           AND row_version = ? AND current_version_id = ? AND current_snapshot_id = ?
                        """, resultingSnapshotId, command.certificateId(), command.tenantId(), STATUS_ACTIVE,
                command.expectedRowVersion(), state.versionId(), state.snapshotId()),
                REGISTRATION_CERTIFICATE_REVISION_CONFLICT);

        Long eventId = insertLifecycleEvent(command, state, resultingSnapshotId, EVENT_CHANGE_APPLIED,
                payloadHash, selection.itemTypes());
        Long changeId = insertChange(command, state, resultingSnapshotId, eventId, selection.itemTypes());
        String primaryFileKind = changePrimaryFileKind(targetFacts);
        Long businessFileId = insertChangeFile(command, changeId, infraFileId, uploadFile, primaryFileKind);
        if (businessFileId != null) bindPrimaryChangeFile(command, changeId, businessFileId, primaryFileKind);
        insertChangeItems(command, command.tenantId(), changeId, state.snapshot(), target, selection);
        var notificationFacts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(target.factsJson());
        businessEventNotifier.notifyChangeApprovalRecorded(
                command.tenantId(), state.ownerCompanyId(), command.certificateId(), state.versionId(),
                command.actorId(), command.idempotencyKey(), notificationFacts.displayName(target.productName()), "FDA".equals(notificationFacts.getCertificateType()) ? notificationFacts.getKpNumber() : notificationFacts.getCertificateNo(),
                notificationFacts.getEffectiveDate(), notificationFacts.getExpiryDate(), notificationFacts.getCertificateType());
        return new DccRegistrationCertificateChangeResult(command.certificateId(), changeId,
                state.snapshotId(), resultingSnapshotId, "APPLIED");
    }

    /**
     * 保存变更申请事实并进入现有注册证审批流程；当前证件显示信息必须等审批通过后再更新。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long submitChangeForApproval(DccRegistrationCertificateChangeCommand command) {
        validateBaseCommand(command);
        var retained = retainedMaterials(command);
        ChangeUploadFile uploadFile = primaryUpload(command,retained);
        String payloadHash = payloadHash("CHANGE_SUBMIT", command, uploadFile);
        ExistingEvent existing = findExistingEvent(command.tenantId(), command.idempotencyKey());
        if (existing != null) {
            return replayChangeSubmission(existing, payloadHash, command.actorId());
        }
        ChangeSelection selection = validateSelection(command);
        CertificateState state = requireCurrentState(command.tenantId(), command.certificateId(),
                command.expectedRowVersion());
        var current = DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        // Merge the raw request first. Serializing a DTO here can turn absent protected keys
        // into explicit nulls, incorrectly treating a materials-only change as an unlink.
        String submitted = selection.structuredValues().get("CERTIFICATE_INFORMATION");
        var targetFacts = DccRegistrationCertificateFacts.parse(submitted == null
                ? state.snapshot().factsJson() : normalizedChangeFacts(state.snapshot().factsJson(), submitted));
        boolean instructionsOnly = instructionsOnly(command);
        validateInstructionFiles(command, targetFacts, retained);
        // 变更沿用原证的项目关联，未关联项目的注册证也可提交。
        for (Long projectId : current.boundProjectCodeIds()) {
            projectPrerequisites.validateSelectedProjectCode(command.tenantId(), command.actorId(), projectId);
        }
        if (current.isFiling() != targetFacts.isFiling())
            throw invalidParamException("备案凭证与注册证不能通过变更互转");
        if (current.isFiling()) {
            validateFilingChange(command, state.snapshot(), selection, targetFacts);
        }
        validateFdaDescriptions(command, retained, targetFacts, state.versionId());
        validateKMaterials(command, state, targetFacts, retained);
        if (!instructionsOnly && !targetFacts.isFiling() && !targetFacts.isFdaExempt() && !targetFacts.is510k() && uploadFile == null) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        if (targetFacts.is510k() && (!command.fdaLabelingFiles().isEmpty() || command.productDescriptionFiles() != null && !command.productDescriptionFiles().isEmpty()))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("510(k)请按指定三类材料上传，旧Labeling不能替代Indications for Use");
        if (!targetFacts.is510k() && !command.fdaIndicationsFiles().isEmpty()) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        validateChangeApprovalDate(state, command);
        validateFactsReplacement(state.snapshot(), command.structuredValues(), false);
        if (hasNewFdaDescriptionFiles(command, retained)) {
            var before = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
            if (before.isFda()) {
                var after = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(selection.structuredValues().getOrDefault("CERTIFICATE_INFORMATION", state.snapshot().factsJson()));
                if (isBlank(after.getChangeDescription()) || Objects.equals(after.getChangeDescription().trim(), before.getChangeDescription() == null ? null : before.getChangeDescription().trim()))
                    throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("新增FDA产品描述材料必须填写本次变更描述");
            }
        }
        ensureNoOpenChangeApproval(command.tenantId(), command.certificateId());
        businessEventNotifier.validateChangeConfirmationRecipients(command.tenantId(),
                cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                        state.snapshot().factsJson()).getCertificateType());
        Long eventId = insertLifecycleEvent(command, state, state.snapshotId(), EVENT_CHANGE_SUBMITTED,
                payloadHash, selection.itemTypes());
        Long changeId = insertPendingChange(command, state, eventId, selection.itemTypes());
        Long infraFileId = uploadFile == null || targetFacts.is510k() ? null : fileService.createFileAndReturnId(
                uploadFile.content(), uploadFile.originalName(),
                "dcc/registration-certificate/change/" + command.certificateId(), uploadFile.mimeType());
        String primaryFileKind = changePrimaryFileKind(targetFacts);
        Long businessFileId = uploadFile == null || targetFacts.is510k() ? null : insertChangeFile(command, changeId, infraFileId, uploadFile, primaryFileKind);
        if (businessFileId != null) bindPrimaryChangeFile(command, changeId, businessFileId, primaryFileKind);
        SnapshotRow projected = state.snapshot().withChanges(selection.structuredValues(), command);
        insertChangeItems(command, command.tenantId(), changeId, state.snapshot(), projected, selection);
        Long requestId = insertApprovalRequest(command, state, changeId, payloadHash);
        requireSingle(jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_change
                   SET approval_request_id = ?
                 WHERE id = ? AND tenant_id = ? AND status = ? AND approval_request_id IS NULL
                """, requestId, changeId, command.tenantId(), STATUS_PENDING_APPROVAL),
                REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        if (current.isFiling()) return requestId;
        if (businessFileId != null) insertApprovalRequestFile(command.tenantId(), requestId, businessFileId, primaryFileKind, payloadHash);
        if (!targetFacts.is510k()) insertAdditionalChangeFiles(command, changeId, requestId,
                additionalUploads(command.additionalPrimaryFiles(), retained.stream().filter(r -> !Objects.equals(r.file(), uploadFile)).toList(), primaryFileKind), primaryFileKind, payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.attachments(),retained,"CERTIFICATE_ATTACHMENT"), "CERTIFICATE_ATTACHMENT", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.productDescriptionFiles(),retained,"FDA_PRODUCT_DESCRIPTION"), "FDA_PRODUCT_DESCRIPTION", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.fdaListingFiles(), retained, FDA_LISTING), FDA_LISTING, payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.fdaIndicationsFiles(), retained, "FDA_INDICATIONS_FOR_USE"), "FDA_INDICATIONS_FOR_USE", payloadHash);
        var fda = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson()).isFda();
        if (!fda && (!command.fdaSummaryFiles().isEmpty() || !command.fdaLabelingFiles().isEmpty() || !command.fdaOtherFiles().isEmpty()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        boolean ce = "CE".equals(cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson()).getCertificateType());
        if (!ce && (!command.ceProductProofFiles().isEmpty() || !command.ceDocFiles().isEmpty() || !command.ceIfuFiles().isEmpty() || !command.ceOtherFiles().isEmpty()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        if (fda || ce) {
            if (!command.modelSpecificationFiles().isEmpty() || !command.technicalRequirementFiles().isEmpty() || !command.otherChangeFiles().isEmpty())
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.fdaSummaryFiles(), retained, "FDA_PRODUCT_DESCRIPTION_SUMMARY"), "FDA_PRODUCT_DESCRIPTION_SUMMARY", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.fdaLabelingFiles(), retained, "FDA_PRODUCT_DESCRIPTION_LABELING"), "FDA_PRODUCT_DESCRIPTION_LABELING", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.fdaOtherFiles(), retained, "FDA_PRODUCT_DESCRIPTION_OTHER"), "FDA_PRODUCT_DESCRIPTION_OTHER", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.ceProductProofFiles(), retained, "CE_PRODUCT_PROOF_LETTER"), "CE_PRODUCT_PROOF_LETTER", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.ceDocFiles(), retained, "CE_DOC"), "CE_DOC", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.ceIfuFiles(), retained, "CE_IFU"), "CE_IFU", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.ceOtherFiles(), retained, "CE_OTHER_FILE"), "CE_OTHER_FILE", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.modelSpecificationFiles(), retained, "CHANGE_MODEL_SPECIFICATION"), "CHANGE_MODEL_SPECIFICATION", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.technicalRequirementFiles(), retained, "CHANGE_TECHNICAL_REQUIREMENTS"), "CHANGE_TECHNICAL_REQUIREMENTS", payloadHash);
        insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.otherChangeFiles(), retained, "CHANGE_OTHER_FILE"), "CHANGE_OTHER_FILE", payloadHash);
        if (instructionsOnly && !ce) insertAdditionalChangeFiles(command, changeId, requestId,
                additionalUploads(command.domesticInstructionFiles(), retained, "DOMESTIC_INSTRUCTIONS"),
                "DOMESTIC_INSTRUCTIONS", payloadHash);
        if (targetFacts.is510k()) {
            if (uploadFile != null) insertAdditionalChangeFiles(command, changeId, requestId, List.of(uploadFile), "FDA_SE_LETTER", payloadHash);
            insertAdditionalChangeFiles(command, changeId, requestId, additionalUploads(command.additionalPrimaryFiles(), retained.stream().filter(r -> !Objects.equals(r.file(), uploadFile)).toList(), "FDA_SE_LETTER"), "FDA_SE_LETTER", payloadHash);
            freezeFdaReferences(command, state, targetFacts, changeId, requestId);
        }
        projectCodeFileAssociationService.bindAdditionalChangeMaterials(command.tenantId(),changeId,command.actorId());
        return requestId;
    }

    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateChangeResult approveChangeRequest(
            Long tenantId, Long approverId, Long requestId, String approvalKey) {
        return approveChangeRequest(tenantId, approverId, requestId, approvalKey, businessClock.now());
    }

    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateChangeResult approveChangeRequest(
            Long tenantId, Long approverId, Long requestId, String approvalKey, LocalDateTime reviewedAt) {
        ChangeApplication application = requirePendingChangeApplication(tenantId, requestId, REQUEST_STATUS_APPROVED);
        if (isBlank(approvalKey)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_KEY_REQUIRED);
        }
        var supplementDetails = jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE tenant_id=? AND id=? AND deleted=0", String.class, tenantId, requestId);
        var supplement = JsonUtils.parseObject(supplementDetails, Map.class);
        if (Boolean.TRUE.equals(supplement.get("historicalApprovalDateSupplement"))) {
            return approveHistoricalSupplement(tenantId, approverId, requestId, application, supplement, reviewedAt);
        }
        ApprovedProjection projection = loadApprovedProjection(tenantId, application.changeId());
        var currentIds = jdbcTemplate.queryForMap("SELECT current_version_id, row_version FROM dcc_registration_certificate WHERE tenant_id=? AND id=? AND deleted=0 FOR UPDATE",
                tenantId, application.certificateId());
        boolean crossedRenewal = currentIds.get("current_version_id") instanceof Number currentId
                && !Objects.equals(currentId.longValue(), application.sourceVersionId());
        CertificateState state = requireCurrentState(tenantId, application.certificateId(), crossedRenewal
                ? ((Number) currentIds.get("row_version")).intValue() : application.baselineRowVersion());
        if (crossedRenewal) {
            Integer linked = jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM dcc_registration_certificate_version
                     WHERE tenant_id=? AND certificate_id=? AND id=? AND status='CURRENT' AND version_type='RENEWAL_CERTIFICATE' AND deleted=0
                    """, Integer.class, tenantId, application.certificateId(), state.versionId());
            if (linked == null || linked != 1)
                throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
            var cutoff = jdbcTemplate.queryForObject("SELECT approval_date FROM dcc_registration_certificate_version WHERE tenant_id=? AND id=?",
                    LocalDate.class, tenantId, state.versionId());
            var approvedDate = jdbcTemplate.queryForObject("SELECT approval_date FROM dcc_registration_certificate_change WHERE tenant_id=? AND id=?",
                    LocalDate.class, tenantId, application.changeId());
            if (cutoff == null || approvedDate == null) throw new ServiceException(400, "获批日期缺失，跨期变更须复核");
            if (approvedDate.isBefore(cutoff)) {
                requireSingle(jdbcTemplate.update("""
                        UPDATE dcc_registration_certificate_change SET status='VOIDED', reviewer_user_id=?, reviewed_at=?,
                          voided_at=?, voided_by=?, void_reason='迟到审批：获批日期早于现行延续获批日期'
                         WHERE tenant_id=? AND id=? AND status='PENDING_APPROVAL'
                        """, approverId, reviewedAt, businessClock.now(), approverId, tenantId, application.changeId()),
                        REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
                updateRequestFileStatuses(tenantId, requestId, "APPROVED");
                return new DccRegistrationCertificateChangeResult(application.certificateId(), application.changeId(),
                        application.sourceSnapshotId(), application.sourceSnapshotId(), "VOIDED");
            }
            projection = rebaseCrossPeriodProjection(tenantId, application.sourceSnapshotId(), state.snapshotId(), projection);
        }
        if (!crossedRenewal && (!Objects.equals(state.snapshotId(), application.sourceSnapshotId())
                || !Objects.equals(state.versionId(), application.sourceVersionId()))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        validateFactsReplacement(state.snapshot(), projection.structuredValues(), true);
        Long resultingSnapshotId = state.snapshotId();
        String notificationProductName = state.snapshot().productName();
        var notificationFacts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        boolean domesticApproval = "DOMESTIC".equals(notificationFacts.getCertificateType()) && !notificationFacts.isFiling();
        if (!projection.structuredValues().isEmpty() || supplement.containsKey("fdaFileReferences") || domesticApproval) {
            SnapshotRow target = state.snapshot().withApprovedChanges(projection);
            var facts = DccRegistrationCertificateFacts.parse(target.factsJson());
            if (domesticApproval) {
                var retained = new java.util.LinkedHashSet<Long>();
                if (facts.getDomesticChangeIds() != null) retained.addAll(facts.getDomesticChangeIds());
                retained.add(application.changeId());
                facts.setDomesticChangeIds(new java.util.ArrayList<>(retained));
                target = target.withSupplementFacts(facts.toJson());
            }
            if (facts.is510k() && newKNumber(notificationFacts, facts)) {
                var bound = changeMaterialReferences(tenantId, application.changeId());
                requireNewKMaterials(bound.keySet());
                if (!bound.equals(parseReferences(supplement.get("fdaFileReferences")))
                        || !Objects.equals(facts.getKpNumber(), supplement.get("targetKpNumber"))
                        || !Objects.equals(notificationFacts.getKpNumber(), supplement.get("sourceKpNumber"))) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
                }
            }
            if (supplement.containsKey("fdaFileReferences")) {
                if (!facts.is510k()) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
                var references = parseReferences(supplement.get("fdaFileReferences"));
                validateReferenceOwnership(tenantId, application.certificateId(), state.versionId(), application.changeId(), references);
                facts.setFdaFileReferences(references);
                target = target.withSupplementFacts(facts.toJson());
            }
            if (facts.isFiling()) {
                validateFilingSnapshot(state.snapshot(), target);
                resultingSnapshotId = insertSnapshot(tenantId, state.versionId(), target, reviewedAt, application.changeId());
                insertFilingEnterprises(tenantId, resultingSnapshotId, target);
            } else {
                resultingSnapshotId = insertSnapshot(tenantId, state.versionId(), target);
            }
            if (projection.structuredValues().containsKey("CERTIFICATE_INFORMATION")
                    && !Objects.equals(notificationFacts.getCertificateHolder(), facts.getCertificateHolder())) {
                entrustedNames.publishApprovedHolder(tenantId, resultingSnapshotId, facts);
            }
            notificationProductName = target.productName();
            notificationFacts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(target.factsJson());
            requireSingle(jdbcTemplate.update("""
                    UPDATE dcc_registration_certificate
                       SET current_snapshot_id = ?, row_version = row_version + 1
                     WHERE id = ? AND tenant_id = ? AND status = ?
                       AND current_version_id = ? AND current_snapshot_id = ?
                    """, resultingSnapshotId, application.certificateId(), tenantId, STATUS_ACTIVE,
                    state.versionId(), state.snapshotId()), REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        LocalDateTime effectiveReviewedAt = reviewedAt == null ? businessClock.now() : reviewedAt;
        requireSingle(jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_change
                   SET resulting_snapshot_id = ?, status = ?, reviewer_user_id = ?, reviewed_at = ?, applied_at = ?
                 WHERE id = ? AND tenant_id = ? AND status = ? AND approval_request_id = ?
                """, resultingSnapshotId, STATUS_APPLIED, approverId, effectiveReviewedAt, effectiveReviewedAt,
                application.changeId(), tenantId, STATUS_PENDING_APPROVAL, requestId),
                REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        updateRequestFileStatuses(tenantId,requestId,"APPROVED");
        entrustedNames.publishApprovedRelation(tenantId,resultingSnapshotId,notificationFacts.getCertificateType(),
                projection.entrustedProduction(),projection.entrustedEnterprisesJson());
        businessEventNotifier.notifyChangeApprovalRecorded(
                tenantId, state.ownerCompanyId(), application.certificateId(), state.versionId(),
                approverId, approvalKey.trim(), notificationFacts.displayName(notificationProductName), "FDA".equals(notificationFacts.getCertificateType()) ? notificationFacts.getKpNumber() : notificationFacts.getCertificateNo(),
                notificationFacts.getEffectiveDate(), notificationFacts.getExpiryDate(), notificationFacts.getCertificateType());
        productCatalogRegistrationSyncService.syncByRegistrationCertificateId(application.certificateId());
        return new DccRegistrationCertificateChangeResult(application.certificateId(), application.changeId(),
                state.snapshotId(), resultingSnapshotId, STATUS_APPLIED);
    }

    @Transactional(rollbackFor = Exception.class)
    public void withdrawChangeRequest(Long tenantId, Long requestId) {
        ChangeApplication application = requirePendingChangeApplication(tenantId, requestId, "WITHDRAWN");
        requireSingle(jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_change SET status = 'WITHDRAWN'
                 WHERE id = ? AND tenant_id = ? AND status = ? AND approval_request_id = ? AND deleted = 0
                """, application.changeId(), tenantId, STATUS_PENDING_APPROVAL, requestId),
                REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectChangeRequest(Long tenantId, Long approverId, Long requestId) {
        rejectChangeRequest(tenantId, approverId, requestId, businessClock.now());
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectChangeRequest(Long tenantId, Long approverId, Long requestId, LocalDateTime reviewedAt) {
        ChangeApplication application = requirePendingChangeApplication(tenantId, requestId, STATUS_REJECTED);
        LocalDateTime effectiveReviewedAt = reviewedAt == null ? businessClock.now() : reviewedAt;
        requireSingle(jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_change
                   SET status = ?, reviewer_user_id = ?, reviewed_at = ?
                 WHERE id = ? AND tenant_id = ? AND status = ? AND approval_request_id = ?
                """, STATUS_REJECTED, approverId, effectiveReviewedAt, application.changeId(), tenantId,
                STATUS_PENDING_APPROVAL, requestId), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        updateRequestFileStatuses(tenantId,requestId,"REJECTED");
    }

    @Transactional(rollbackFor = Exception.class)
    @org.springframework.security.access.prepost.PreAuthorize("@ss.hasAnyRoles('dcc_project_code_admin', 'dcc_registration_certificate_approver')")
    public DccRegistrationCertificateChangeResult voidCertificate(DccRegistrationCertificateChangeCommand command, String signaturePin) {
        validateBaseCommand(command);
        if (command.approvalDate() == null) throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        if (isBlank(command.voidReason())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_TOP_LEVEL_VOID_REASON_REQUIRED);
        }
        revocationGuard.verify(command.actorId(), signaturePin);
        String payloadHash = payloadHash("VOID", command, null);
        ExistingEvent existing = findExistingEvent(command.tenantId(), command.idempotencyKey());
        if (existing != null) {
            return replayVoid(existing, payloadHash);
        }
        CertificateState state = requireCurrentState(command.tenantId(), command.certificateId(),
                command.expectedRowVersion());

        projectPrerequisites.validateCompanyScope(command.actorId(), state.ownerCompanyId());
        Long pending = jdbcTemplate.queryForObject("""
                SELECT pending_version_id FROM dcc_registration_certificate WHERE tenant_id=? AND id=? AND deleted=0
                """, Long.class, command.tenantId(), command.certificateId());
        if (pending != null) {
            requireSingle(jdbcTemplate.update("""
                    UPDATE dcc_registration_certificate_version
                       SET status='VOIDED',voided_at=?,voided_by=?,void_reason=?
                     WHERE tenant_id=? AND certificate_id=? AND id=? AND status='PENDING_EFFECTIVE' AND deleted=0
                    """, businessClock.now(), command.actorId(), command.voidReason().trim(),
                    command.tenantId(), command.certificateId(), pending), REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        requireSingle(jdbcTemplate.update("""
                        UPDATE dcc_registration_certificate
                           SET status = ?, pending_version_id = NULL, row_version = row_version + 1
                         WHERE id = ? AND tenant_id = ? AND status = ?
                           AND row_version = ? AND current_version_id = ? AND current_snapshot_id = ?
                        """, STATUS_VOIDED, command.certificateId(), command.tenantId(), STATUS_ACTIVE,
                command.expectedRowVersion(), state.versionId(), state.snapshotId()),
                REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        requireSingle(jdbcTemplate.update("""
                        UPDATE dcc_registration_certificate_version
                           SET status = ?, voided_at = ?, voided_by = ?, void_reason = ?
                         WHERE id = ? AND tenant_id = ? AND certificate_id = ? AND status = ?
                        """, STATUS_VOIDED, businessClock.now(), command.actorId(), command.voidReason().trim(),
                state.versionId(), command.tenantId(), command.certificateId(), STATUS_CURRENT),
                REGISTRATION_CERTIFICATE_STATUS_INVALID);
        var voidFacts = DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        voidBoundRegistrationFiles(command.tenantId(), state.versionId(), voidFacts.isFiling() || voidFacts.isFdaExempt()
                || voidFacts.allowsOptionalDomesticFiles());

        jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_change SET status='VOIDED',voided_at=?,voided_by=?,void_reason=?,
                       row_version=row_version+1
                 WHERE tenant_id=? AND certificate_id=? AND status='APPLIED' AND deleted=0
                """, businessClock.now(), command.actorId(), command.voidReason().trim(), command.tenantId(), command.certificateId());
        Long eventId = insertLifecycleEvent(command, state, state.snapshotId(), EVENT_CERTIFICATE_VOIDED,
                payloadHash, List.of("CERTIFICATE_VOIDED"), pending);
        // The catalog resolves active bindings at read time. Publishing a current projection
        // here would require an ACTIVE certificate and roll back the revocation.
        return new DccRegistrationCertificateChangeResult(command.certificateId(), eventId,
                state.snapshotId(), state.snapshotId(), STATUS_VOIDED);
    }

    private void validateBaseCommand(DccRegistrationCertificateChangeCommand command) {
        if (command == null || command.tenantId() == null || command.tenantId() <= 0
                || command.actorId() == null || command.actorId() <= 0
                || command.certificateId() == null || command.certificateId() <= 0
                || command.expectedRowVersion() == null || command.expectedRowVersion() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        }
        if (isBlank(command.idempotencyKey())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_KEY_REQUIRED);
        }
        if (isBlank(command.requestTraceId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_LIFECYCLE_EVENT_CONFLICT);
        }
    }

    private void validateFilingChange(DccRegistrationCertificateChangeCommand command, SnapshotRow before,
                                      ChangeSelection selection, DccRegistrationCertificateFacts target) {
        if (!Set.of("PRODUCT_NAME", "PRODUCTION_RELATION", "CERTIFICATE_INFORMATION").containsAll(selection.itemTypes()))
            throw invalidParamException("备案凭证变更仅允许产品名称、备案编号、生产方式和批准日期");
        if (command.file() != null || java.util.stream.Stream.of(command.additionalPrimaryFiles(), command.attachments(),
                command.productDescriptionFiles(), command.retainedFileIds(), command.modelSpecificationFiles(),
                command.technicalRequirementFiles(), command.otherChangeFiles(), command.fdaIndicationsFiles(),
                command.fdaSummaryFiles(), command.fdaLabelingFiles(), command.fdaOtherFiles(), command.ceProductProofFiles(),
                command.ceDocFiles(), command.ceIfuFiles(), command.ceOtherFiles()).anyMatch(files -> files != null && !files.isEmpty()))
            throw invalidParamException("备案凭证变更不接受文件");
        var changes = selection.structuredValues();
        if (changes.containsKey("CERTIFICATE_INFORMATION")) {
            DccRegistrationCertificateFacts.validateFilingInput(changes.get("CERTIFICATE_INFORMATION"));
            target.validate();
            if (DccRegistrationCertificateFacts.parse(changes.get("CERTIFICATE_INFORMATION")).getProjectCodeIds() != null)
                throw invalidParamException("变更不能修改项目关联");
        }
        if (!changes.containsKey("PRODUCTION_RELATION") && (command.entrustedProduction() != null
                || command.selfProduction() != null || command.entrustedEnterprisesJson() != null))
            throw invalidParamException("生产方式与变更项不一致");
        var after = before.withChanges(changes, command);
        validateFilingSnapshot(before, after);
    }

    private void validateFilingSnapshot(SnapshotRow before, SnapshotRow after) {
        var old = DccRegistrationCertificateFacts.parse(before.factsJson());
        var facts = DccRegistrationCertificateFacts.parse(after.factsJson());
        facts.validate();
        if (!facts.isFiling() || isBlank(after.productName()) || after.productName().trim().length() > 255) throw invalidParamException("请核对备案凭证信息");
        if (facts.getApprovalDate().isAfter(businessClock.businessDate())) throw invalidParamException("批准日期不能晚于当前日期");
        var enterprises = JsonUtils.parseArray(after.entrustedEnterprisesJson(), DccRegistrationCertificateEntrustedEnterprise.class);
        if (after.entrustedProduction() == null || after.selfProduction() == null || enterprises == null)
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
        try {
            new DccRegistrationCertificateProductionRelation(after.entrustedProduction(), after.selfProduction(), enterprises);
        } catch (IllegalArgumentException invalid) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
        }
        if (Objects.equals(before.productName(), after.productName())
                && Objects.equals(old.getCertificateNo(), facts.getCertificateNo())
                && Objects.equals(old.getApprovalDate(), facts.getApprovalDate())
                && Objects.equals(old.getOwnProduct(), facts.getOwnProduct())
                && Objects.equals(before.entrustedProduction(), after.entrustedProduction())
                && Objects.equals(before.selfProduction(), after.selfProduction())
                && Objects.equals(JsonUtils.parseArray(before.entrustedEnterprisesJson(), DccRegistrationCertificateEntrustedEnterprise.class), enterprises))
            throw invalidParamException("请至少修改一项内容");
    }

    private void validateChangeApprovalDate(CertificateState state, DccRegistrationCertificateChangeCommand command) {
        var source = DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        if (source.isFiling()) {
            if (command.approvalDate() != null) throw invalidParamException("备案凭证不填写变更批件日期");
            return;
        }
        boolean fda = source.isFda();
        if (fda && command.approvalDate() != null) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("FDA变更不支持本次批准日期");
        if (!fda && command.approvalDate() == null) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请填写变更批件批准日期");
        if (!fda) {
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
            if (command.approvalDate().isAfter(businessClock.businessDate())
                    || facts.getFirstObtainedDate() != null && command.approvalDate().isBefore(facts.getFirstObtainedDate()))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("本次批准日期不能早于首次获证日期或晚于当前日期");
        }
    }

    private ApprovedProjection rebaseCrossPeriodProjection(Long tenantId, Long sourceSnapshotId,
            Long currentSnapshotId, ApprovedProjection approved) {
        var source = jdbcTemplate.queryForMap("SELECT * FROM dcc_registration_certificate_snapshot WHERE tenant_id=? AND id=? AND deleted=0",
                tenantId, sourceSnapshotId);
        var current = jdbcTemplate.queryForMap("SELECT * FROM dcc_registration_certificate_snapshot WHERE tenant_id=? AND id=? AND deleted=0",
                tenantId, currentSnapshotId);
        Map<String, String> rebased = new java.util.LinkedHashMap<>();
        Map<String, String> columns = Map.ofEntries(
                Map.entry("PRODUCT_NAME", "product_name"), Map.entry("REGISTRANT_NAME", "registrant_name"),
                Map.entry("MODEL_SPECIFICATION", "model_specification"), Map.entry("STRUCTURE_COMPOSITION", "structure_composition"),
                Map.entry("INTENDED_USE", "intended_use"), Map.entry("TECHNICAL_REQUIREMENTS", "technical_requirements"),
                Map.entry("RESIDENCE_ADDRESS", "residence_address"), Map.entry("PRODUCTION_ADDRESS", "production_address"));
        for (var item : approved.structuredValues().entrySet()) {
            if ("CERTIFICATE_INFORMATION".equals(item.getKey())) {
                Map<String, Object> before = JsonUtils.parseObject(String.valueOf(source.get("facts_json")), Map.class);
                Map<String, Object> now = JsonUtils.parseObject(String.valueOf(current.get("facts_json")), Map.class);
                Map<String, Object> after = JsonUtils.parseObject(normalizedChangeFacts(String.valueOf(source.get("facts_json")), item.getValue()), Map.class);
                var fields = new java.util.HashSet<>(before.keySet()); fields.addAll(after.keySet());
                for (String field : fields) {
                    if (Objects.equals(before.get(field), after.get(field))) continue;
                    if (!Objects.equals(before.get(field), now.get(field)) && !Objects.equals(after.get(field), now.get(field)))
                        throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
                    if (after.containsKey(field)) now.put(field, after.get(field)); else now.remove(field);
                }
                rebased.put(item.getKey(), JsonUtils.toJsonString(now));
            } else if (columns.containsKey(item.getKey())) {
                var column = columns.get(item.getKey());
                if (!Objects.equals(source.get(column), current.get(column)) && !Objects.equals(item.getValue(), current.get(column)))
                    throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
                rebased.put(item.getKey(), item.getValue());
            } else if (!"PRODUCTION_RELATION".equals(item.getKey())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
            } else rebased.put(item.getKey(), item.getValue());
        }
        if (rebased.containsKey("PRODUCTION_ADDRESS") || rebased.containsKey("PRODUCTION_RELATION")) {
            for (String column : List.of("entrusted_production", "self_production", "entrusted_enterprises_json"))
                if (!Objects.equals(source.get(column), current.get(column)))
                    throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        return new ApprovedProjection(rebased, approved.entrustedProduction(), approved.selfProduction(), approved.entrustedEnterprisesJson());
    }

    private void validateFactsReplacement(SnapshotRow before, Map<String, String> changes, boolean approvedProjection) {
        var existing = DccRegistrationCertificateFacts.parse(before.factsJson());
        if ("DOMESTIC".equals(existing.getCertificateType()) && changes != null
                && changes.containsKey("PRODUCT_NAME") && isBlank(changes.get("PRODUCT_NAME")))
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
        if (changes == null || !changes.containsKey("CERTIFICATE_INFORMATION")) {
            existing.validateCustomerHolder();
            return;
        }
        var replacement=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(changes.get("CERTIFICATE_INFORMATION"));
        // The client must echo the approved references unchanged. Only an already-normalized
        // approval item can have removed the obsolete 510(k) references.
        if (approvedProjection && replacement.isFda() && !replacement.is510k()
                && replacement.getFdaFileReferences() == null) {
            replacement.setFdaFileReferences(existing.getFdaFileReferences());
        }
        replacement.validateChangeFrom(existing);
        if ("DOMESTIC".equals(existing.getCertificateType()) && !existing.isFiling()
                && (!Objects.equals(existing.getFirstObtainedDate(), replacement.getFirstObtainedDate())
                || !Objects.equals(existing.getEffectiveDate(), replacement.getEffectiveDate())
                || !Objects.equals(existing.getExpiryDate(), replacement.getExpiryDate()))) {
            throw new ServiceException(400, "变更不能修改首次获证日期、生效日期或主证有效期至");
        }

        if (!replacement.isFda() && Set.of("VALID", "EXPIRED").contains(replacement.getCertificateStatus() == null ? "" : replacement.getCertificateStatus())
                && !Objects.equals(existing.getCertificateStatus(), replacement.getCertificateStatus()))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("有效期状态由系统自动判断");
        if ("CE".equals(existing.getCertificateType()) && !Objects.equals(existing.getModelSpecifications(), replacement.getModelSpecifications())) {
            List<String> models = replacement.getModelSpecifications();
            if (models == null || models.isEmpty() || models.stream().anyMatch(DccRegistrationCertificateChangeService::isBlank)
                    || new LinkedHashSet<>(models).size() != models.size())
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
        }

        if(!Objects.equals(existing.getCertificateType(),replacement.getCertificateType())
                || existing.getOwnProduct() != null && !Objects.equals(existing.getOwnProduct(),replacement.getOwnProduct()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
        // Filing replacement is rebuilt from the approved snapshot, never from client associations.
        if (existing.isFiling()) return;
        Map<?,?> oldValues=JsonUtils.parseObject(before.factsJson(),Map.class);
        Map<?,?> newValues=JsonUtils.parseObject(normalizedChangeFacts(before.factsJson(), changes.get("CERTIFICATE_INFORMATION")),Map.class);
        // Missing imported ownership is completed explicitly in the reviewed change.
        // Existing ownership and all product/company associations remain protected.
        Set<String> protectedFields = Set.of("productCompanyId", "productCompanyName", "projectCodeIds", "projectProduct", "projectProducts", "projectCode", "ownerCompanyId", "projectCodeId", "productMasterId", "domesticChangeIds");
        for (String field : protectedFields) if (!Objects.equals(oldValues.get(field), newValues.get(field)))
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
        for (var entry : oldValues.entrySet()) {
            if (entry.getValue() == null || newValues.containsKey(entry.getKey())) continue;
            if (replacement.hiddenFdaFields().contains(entry.getKey())) continue;
            if (replacement.isFda() && !replacement.is510k() && "fdaFileReferences".equals(entry.getKey())) continue;
            if (replacement.isFda() && "tradeName".equals(entry.getKey()) && (replacement.isFdaExempt()
                    || replacement.is510k() && Boolean.TRUE.equals(replacement.getCustomerHeld()))) continue;
            // 详情按业务日期展示有效性，表单不回传系统计算值。特殊状态仍须显式保留。
            if ("certificateStatus".equals(entry.getKey()) && !existing.isFda()
                    && ("VALID".equals(entry.getValue()) || "EXPIRED".equals(entry.getValue()))) continue;
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
        }
    }

    private static void validateNameLength(String label, String value) {
        if (value != null && value.trim().length() > 255) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    label + "长度不能超过255个字符");
        }
    }

    private static void validateStructuredName(String field, String value) {
        if ("PRODUCT_NAME".equals(field)) validateNameLength("产品名称", value);
        if ("REGISTRANT_NAME".equals(field)) validateNameLength("注册人名称", value);
    }

    private static boolean instructionsOnly(DccRegistrationCertificateChangeCommand command) {
        return List.of("INSTRUCTIONS_ONLY").equals(command.changeTypes());
    }

    private static void validateInstructionFiles(DccRegistrationCertificateChangeCommand command,
            DccRegistrationCertificateFacts facts, List<RetainedMaterial> retained) {
        if (!instructionsOnly(command)) {
            if (!command.domesticInstructionFiles().isEmpty() || retained.stream().anyMatch(r -> "DOMESTIC_INSTRUCTIONS".equals(r.kind())))
                throw invalidParamException("单独更新说明书请使用说明书变更");
            return;
        }
        boolean ce = "CE".equals(facts.getCertificateType());
        String kind = ce ? "CE_IFU" : "DOMESTIC_INSTRUCTIONS";
        var instructions = ce ? command.ceIfuFiles() : command.domesticInstructionFiles();
        if (facts.isFiling() || facts.isFda() || command.file() != null || command.entrustedProduction() != null
                || command.selfProduction() != null || !isBlank(command.entrustedEnterprisesJson())
                || (command.structuredValues() != null && !command.structuredValues().isEmpty())
                || !isBlank(command.otherDescription()) || retained.stream().anyMatch(r -> !kind.equals(r.kind()))
                || java.util.stream.Stream.of(command.attachments(), command.additionalPrimaryFiles(), command.productDescriptionFiles(),
                    command.fdaIndicationsFiles(), command.fdaSummaryFiles(), command.fdaLabelingFiles(), command.fdaOtherFiles(),
                    command.fdaListingFiles(), command.ceProductProofFiles(), command.ceDocFiles(), command.ceOtherFiles(), command.modelSpecificationFiles(),
                    command.technicalRequirementFiles(), command.otherChangeFiles(), ce ? command.domesticInstructionFiles() : command.ceIfuFiles())
                    .anyMatch(list -> list != null && !list.isEmpty()))
            throw invalidParamException("单独更新说明书不能携带其他变更内容");
        if (instructions.isEmpty() && retained.isEmpty()) throw invalidParamException("请上传本次说明书");
    }

    private ChangeSelection validateSelection(DccRegistrationCertificateChangeCommand command) {
        if (instructionsOnly(command))
            return new ChangeSelection(Map.of(), "单独更新说明书", List.of("OTHER_CONTENT"));
        Map<String, String> structured = new LinkedHashMap<>();
        if (command.structuredValues() != null) {
            for (Map.Entry<String, String> entry : command.structuredValues().entrySet()) {
                if (!STRUCTURED_COLUMNS.containsKey(entry.getKey())) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
                }
                if (entry.getValue() == null || isBlank(entry.getValue()) && !"PRODUCT_NAME".equals(entry.getKey())) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
                }
                if ("CERTIFICATE_INFORMATION".equals(entry.getKey())) {
                    var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(entry.getValue());
                    facts.validate();
                    DccRegistrationCertificateClassification.requireStandard(facts.getCertificateType(), facts.getClassification());
                }
                validateStructuredName(entry.getKey(), entry.getValue());
                structured.put(entry.getKey(), entry.getValue().trim());
            }
        }
        Set<String> selected = new LinkedHashSet<>();
        if (command.changeTypes() != null) {
            for (String type : command.changeTypes()) {
                String normalized = normalize(type);
                if (isBlank(normalized) || (!STRUCTURED_COLUMNS.containsKey(normalized)
                        && !"OTHER_CONTENT".equals(normalized))) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
                }
                selected.add(normalized);
            }
        }
        if (selected.isEmpty()) {
            selected.addAll(structured.keySet());
            if (!isBlank(command.otherDescription())) {
                selected.add("OTHER_CONTENT");
            }
        }
        if (selected.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
        }
        for (String type : structured.keySet()) {
            if (!selected.contains(type)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
            }
        }
        for (String type : selected) {
            if (STRUCTURED_COLUMNS.containsKey(type) && !structured.containsKey(type)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
            }
        }
        if ((selected.contains("PRODUCTION_ADDRESS") || selected.contains("PRODUCTION_RELATION"))) {
            validateProductionRelation(command);
        }
        boolean hasOther = selected.contains("OTHER_CONTENT");
        if (hasOther && isBlank(command.otherDescription())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
        }
        if (!hasOther && !isBlank(command.otherDescription())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
        }
        return new ChangeSelection(structured, hasOther ? command.otherDescription().trim() : null,
                new ArrayList<>(selected));
    }

    private ChangeSelection validateImmediateSelection(DccRegistrationCertificateChangeCommand command) {
        Map<String, String> structured = new LinkedHashMap<>();
        if (command.structuredValues() != null) {
            for (Map.Entry<String, String> entry : command.structuredValues().entrySet()) {
                if (!STRUCTURED_COLUMNS.containsKey(entry.getKey())) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
                }
                if (isBlank(entry.getValue())) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
                }
                if ("CERTIFICATE_INFORMATION".equals(entry.getKey())) {
                    var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(entry.getValue());
                    facts.validate();
                    DccRegistrationCertificateClassification.requireStandard(facts.getCertificateType(), facts.getClassification());
                }
                validateStructuredName(entry.getKey(), entry.getValue());
                structured.put(entry.getKey(), entry.getValue().trim());
            }
        }
        boolean hasOther = !isBlank(command.otherDescription());
        if (!hasOther && structured.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
        }
        if ((structured.containsKey("PRODUCTION_ADDRESS") || structured.containsKey("PRODUCTION_RELATION"))) {
            validateProductionRelation(command);
        }
        List<String> itemTypes = new ArrayList<>(structured.keySet());
        if (hasOther) {
            itemTypes.add("OTHER_CONTENT");
        }
        return new ChangeSelection(structured, hasOther ? command.otherDescription().trim() : null, itemTypes);
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService entrustedNames;
    private void validateProductionRelation(DccRegistrationCertificateChangeCommand command) {
        if (command.entrustedProduction() == null || command.selfProduction() == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
        }
        if (Boolean.TRUE.equals(command.entrustedProduction())) {
            if (isBlank(command.entrustedEnterprisesJson()) || "[]".equals(command.entrustedEnterprisesJson().trim())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
            }
            try {
                DccRegistrationCertificateEntrustedNameService.validateJson(true, Boolean.TRUE.equals(command.selfProduction()),
                        command.entrustedEnterprisesJson());
                DccRegistrationCertificateEntrustedNameService.validateEnterpriseIds(jdbcTemplate, command.tenantId(),
                        command.entrustedEnterprisesJson());
            } catch (IllegalArgumentException invalid) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
            }
        } else if (!isBlank(command.entrustedEnterprisesJson())
                && !"[]".equals(command.entrustedEnterprisesJson().trim())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
        }
    }

    private CertificateState requireCurrentState(Long tenantId, Long certificateId, Integer expectedRowVersion) {
        List<CertificateState> rows = jdbcTemplate.query("""
                        SELECT c.owner_company_id, c.current_version_id, c.current_snapshot_id, c.status, c.row_version,
                               v.status AS version_status, NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateNo')), 'null') AS certificate_no, NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.classification')), 'null') AS classification,
                               CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.effectiveDate')), 'null') AS DATE) AS effective_date, CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')), 'null') AS DATE) AS expiry_date,
                               s.id AS snapshot_id, s.version_id, s.revision_no, s.product_name, s.registrant_name,
                               s.model_specification, s.structure_composition, s.intended_use,
                               s.technical_requirements, s.residence_address, s.production_address,
                               s.entrusted_production, s.self_production, s.entrusted_enterprises_json, s.facts_json, s.effective_at
                          FROM dcc_registration_certificate c
                          JOIN dcc_registration_certificate_version v
                            ON v.id = c.current_version_id AND v.tenant_id = c.tenant_id
                          JOIN dcc_registration_certificate_snapshot s
                            ON s.id = c.current_snapshot_id AND s.tenant_id = c.tenant_id
                         WHERE c.tenant_id = ? AND c.id = ? AND c.deleted = 0
                         FOR UPDATE
                        """, (rs, rowNum) -> new CertificateState(
                        rs.getLong("owner_company_id"),
                        rs.getLong("current_version_id"),
                        rs.getLong("current_snapshot_id"),
                        rs.getString("status"),
                        rs.getInt("row_version"),
                        rs.getString("version_status"),
                        rs.getString("certificate_no"),
                        rs.getString("classification"),
                        rs.getObject("effective_date", LocalDate.class),
                        rs.getObject("expiry_date", LocalDate.class),
                        new SnapshotRow(
                                rs.getLong("snapshot_id"),
                                rs.getLong("version_id"),
                                rs.getInt("revision_no"),
                                rs.getString("product_name"),
                                rs.getString("registrant_name"),
                                rs.getString("model_specification"),
                                rs.getString("structure_composition"),
                                rs.getString("intended_use"),
                                rs.getString("technical_requirements"),
                                rs.getString("residence_address"),
                                rs.getString("production_address"),
                                rs.getObject("entrusted_production", Boolean.class),
                                rs.getObject("self_production", Boolean.class),
                                rs.getString("entrusted_enterprises_json"),
                                rs.getString("facts_json"),
                                rs.getObject("effective_at", LocalDateTime.class))),
                tenantId, certificateId);
        if (rows.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        CertificateState state = rows.get(0);
        if (!STATUS_ACTIVE.equals(state.status()) || !STATUS_CURRENT.equals(state.versionStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        }
        if (!Objects.equals(state.rowVersion(), expectedRowVersion)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        Integer pendingAttributes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_access_request
                WHERE tenant_id=? AND certificate_id=? AND deleted=0 AND status IN ('SUBMITTED','BPM_BOUND')
                  AND JSON_UNQUOTE(JSON_EXTRACT(detail_json,'$.operation'))='MODIFY_CERTIFICATE_ATTRIBUTES'
                """, Integer.class, tenantId, certificateId);
        if (pendingAttributes != null && pendingAttributes > 0)
            throw new ServiceException(400, "注册证属性修改正在审批，不能同时变更或作废");
        return state;
    }

    private CertificateState requireHistoricalState(Long tenantId, Long certificateId, Long targetVersionId, Integer expectedSnapshotRevision) {
        List<CertificateState> rows = jdbcTemplate.query("""
                        SELECT c.owner_company_id, v.id AS current_version_id, s.id AS current_snapshot_id, c.status, c.row_version,
                               v.status AS version_status, NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateNo')), 'null') AS certificate_no, NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.classification')), 'null') AS classification,
                               CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.effectiveDate')), 'null') AS DATE) AS effective_date, CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.expiryDate')), 'null') AS DATE) AS expiry_date,
                               s.id AS snapshot_id, s.version_id, s.revision_no, s.product_name, s.registrant_name,
                               s.model_specification, s.structure_composition, s.intended_use,
                               s.technical_requirements, s.residence_address, s.production_address,
                               s.entrusted_production, s.self_production, s.entrusted_enterprises_json, s.facts_json, s.effective_at
                          FROM dcc_registration_certificate c
                          JOIN dcc_registration_certificate_version v
                            ON v.certificate_id = c.id AND v.tenant_id = c.tenant_id AND v.deleted=0
                          JOIN dcc_registration_certificate_snapshot s
                            ON s.version_id = v.id AND s.tenant_id = c.tenant_id AND s.deleted=0
                         WHERE c.tenant_id = ? AND c.id = ? AND c.deleted = 0 AND v.id=?
                         ORDER BY s.revision_no DESC LIMIT 1
                         FOR UPDATE
                        """, (rs, rowNum) -> new CertificateState(
                        rs.getLong("owner_company_id"),
                        rs.getLong("current_version_id"),
                        rs.getLong("current_snapshot_id"),
                        rs.getString("status"),
                        rs.getInt("row_version"),
                        rs.getString("version_status"),
                        rs.getString("certificate_no"),
                        rs.getString("classification"),
                        rs.getObject("effective_date", LocalDate.class),
                        rs.getObject("expiry_date", LocalDate.class),
                        new SnapshotRow(
                                rs.getLong("snapshot_id"),
                                rs.getLong("version_id"),
                                rs.getInt("revision_no"),
                                rs.getString("product_name"),
                                rs.getString("registrant_name"),
                                rs.getString("model_specification"),
                                rs.getString("structure_composition"),
                                rs.getString("intended_use"),
                                rs.getString("technical_requirements"),
                                rs.getString("residence_address"),
                                rs.getString("production_address"),
                                rs.getObject("entrusted_production", Boolean.class),
                                rs.getObject("self_production", Boolean.class),
                                rs.getString("entrusted_enterprises_json"),
                                rs.getString("facts_json"),
                                rs.getObject("effective_at", LocalDateTime.class))),
                tenantId, certificateId, targetVersionId);
        if (rows.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        CertificateState state = rows.get(0);
        if (!"OLD".equals(state.versionStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        }
        if (!Objects.equals(state.snapshot().revisionNo(), expectedSnapshotRevision)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        return state;
    }

    private void ensureNoOpenChangeApproval(Long tenantId, Long certificateId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_change
                 WHERE tenant_id = ?
                   AND certificate_id = ?
                   AND status = ?
                   AND deleted = 0
                """, Integer.class, tenantId, certificateId, STATUS_PENDING_APPROVAL);
        if (count != null && count > 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT);
        }
    }

    private void voidBoundRegistrationFiles(Long tenantId, Long versionId, boolean primaryOptional) {
        Integer boundCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_file
                 WHERE tenant_id = ? AND owner_type = 'VERSION' AND owner_id = ?
                   AND file_kind = 'REGISTRATION_CERTIFICATE' AND status = 'BOUND'
                """, Integer.class, tenantId, versionId);
        if (primaryOptional && Integer.valueOf(0).equals(boundCount)) return;
        if (boundCount == null || boundCount <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        }
        int affected = jdbcTemplate.update("""
                UPDATE dcc_registration_certificate_file
                   SET status = 'VOIDED'
                 WHERE tenant_id = ? AND owner_type = 'VERSION' AND owner_id = ?
                   AND file_kind = 'REGISTRATION_CERTIFICATE' AND status = 'BOUND'
                """, tenantId, versionId);
        if (affected != boundCount) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
    }

    private void updateRequestFileStatuses(Long tenantId,Long requestId,String status) {
        jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request_file SET status=? WHERE tenant_id=? AND request_id=? AND deleted=0",status,tenantId,requestId);
    }

    private void insertAdditionalChangeFiles(DccRegistrationCertificateChangeCommand command,Long changeId,Long requestId,
            List<ChangeUploadFile> files,String kind,String payloadHash) {
        if(files==null)return;
        for(var checked:files) {
            DccRegistrationCertificateMaterialValidator.validateCategory(kind, checked.originalName());
            Long infra=fileService.createFileAndReturnId(checked.content(),checked.originalName(),"dcc/registration-certificate/change/"+command.certificateId(),checked.mimeType());
            Long fileId=insertAndReturnId("""
                INSERT INTO dcc_registration_certificate_file
                 (tenant_id,owner_type,owner_id,file_kind,infra_file_id,original_name,mime_type,file_size,sha256,status,bound_at,bound_by,creator)
                VALUES (?,'CHANGE',?,?,?,?,?,?,?,'BOUND',?,?,?)
                """,ps->{ps.setLong(1,command.tenantId());ps.setLong(2,changeId);ps.setString(3,kind);ps.setLong(4,infra);
                    ps.setString(5,checked.originalName());ps.setString(6,checked.mimeType());ps.setLong(7,checked.fileSize());ps.setString(8,checked.sha256());
                    ps.setObject(9,businessClock.now());ps.setLong(10,command.actorId());ps.setString(11,String.valueOf(command.actorId()));});
            requireSingle(jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_access_request_file
                  (tenant_id,request_id,business_file_id,file_kind,download_requested,status,detail_json)
                VALUES (?,?,?,?,FALSE,'REQUESTED',?)
                """,command.tenantId(),requestId,fileId,kind,JsonUtils.toJsonString(Map.of("payloadHash",payloadHash))),REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
    }

    private Long insertChangeFile(DccRegistrationCertificateChangeCommand command, Long changeId,
                                   Long infraFileId, ChangeUploadFile uploadFile) {
        return insertChangeFile(command, changeId, infraFileId, uploadFile, FILE_KIND_CHANGE_APPROVAL);
    }

    private Long insertChangeFile(DccRegistrationCertificateChangeCommand command, Long changeId,
                                   Long infraFileId, ChangeUploadFile uploadFile, String fileKind) {
        if (infraFileId == null || infraFileId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        try {
            return insertAndReturnId("""
                    INSERT INTO dcc_registration_certificate_file
                      (tenant_id, owner_type, owner_id, file_kind, infra_file_id, original_name, mime_type,
                       file_size, sha256, status, bound_at, bound_by, creator)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ps -> {
                ps.setLong(1, command.tenantId());
                ps.setString(2, FILE_OWNER_CHANGE);
                ps.setLong(3, changeId);
                ps.setString(4, fileKind);
                ps.setLong(5, infraFileId);
                ps.setString(6, uploadFile.originalName());
                ps.setString(7, uploadFile.mimeType());
                ps.setLong(8, uploadFile.fileSize());
                ps.setString(9, uploadFile.sha256());
                ps.setString(10, FILE_STATUS_BOUND);
                ps.setObject(11, businessClock.now());
                ps.setLong(12, command.actorId());
                ps.setString(13, String.valueOf(command.actorId()));
            });
        } catch (DuplicateKeyException exception) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
    }

    // A change to another field can carry a historical classification into the new snapshot.
    // Preserve every other property, including imported data outside the editable form.
    private static String withStandardClassification(String json) {
        var facts = DccRegistrationCertificateFacts.parse(json);
        String label = DccRegistrationCertificateClassification.label(facts.getCertificateType(), facts.getClassification());
        if (Objects.equals(label, facts.getClassification())) return json;
        Map<String, Object> values = new LinkedHashMap<>(JsonUtils.parseObject(json, Map.class));
        values.put("classification", label);
        return JsonUtils.toJsonString(values);
    }

    private static String normalizedChangeFacts(String original, String json) {
        var source = DccRegistrationCertificateFacts.parse(original);
        Map<String, Object> submitted = new LinkedHashMap<>(JsonUtils.parseObject(json, Map.class));
        Map<String, Object> existing = JsonUtils.parseObject(original, Map.class);
        for (String field : List.of("catalogDetailIds", "projectProducts", "projectProduct")) {
            if (submitted.containsKey(field) && !Objects.equals(submitted.get(field), existing.get(field)))
                throw invalidParamException("本表单不支持调整产品关联");
            if (existing.containsKey(field)) submitted.put(field, existing.get(field));
            else submitted.remove(field);
        }
        json = JsonUtils.toJsonString(submitted);
        if (source.isFiling()) {
            var update = DccRegistrationCertificateFacts.parse(json);
            Map<String, Object> merged = new LinkedHashMap<>(JsonUtils.parseObject(original, Map.class));
            merged.put("certificateNo", update.getCertificateNo().trim());
            merged.put("approvalDate", update.getApprovalDate().toString());
            merged.put("classification", "第一类");
            merged.put("ownProduct", update.getOwnProduct());
            return JsonUtils.toJsonString(merged);
        }
        var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(json);
        if (facts.isFda()) {
            facts.hiddenFdaFields().forEach(submitted::remove);
            if (!facts.is510k()) submitted.remove("fdaFileReferences");
            return JsonUtils.toJsonString(submitted);
        }
        if("CE".equals(facts.getCertificateType()) && facts.getCeCertificates()!=null && !facts.getCeCertificates().isEmpty()) {
            facts.setCertificateNo(facts.getCeCertificates().get(facts.getCeCertificates().size()-1).getCertificateNo());
            return facts.toJson();
        }
        return json;
    }

    private void insertFilingEnterprises(Long tenantId, Long snapshotId, SnapshotRow snapshot) {
        if (!Boolean.TRUE.equals(snapshot.entrustedProduction())) return;
        int sort = 0;
        for (var enterprise : JsonUtils.parseArray(snapshot.entrustedEnterprisesJson(), DccRegistrationCertificateEntrustedEnterprise.class)) {
            requireSingle(jdbcTemplate.update("""
                    INSERT INTO dcc_registration_certificate_snapshot_entrusted
                      (tenant_id,snapshot_id,enterprise_id,enterprise_name_snapshot,sort_order) VALUES (?,?,?,?,?)
                    """, tenantId, snapshotId, enterprise.enterpriseId(), enterprise.enterpriseName(), ++sort), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
    }

    private Long insertSnapshot(Long tenantId, Long versionId, SnapshotRow snapshot) {
        return insertSnapshot(tenantId, versionId, snapshot, businessClock.now(), null);
    }

    private Long insertSnapshot(Long tenantId, Long versionId, SnapshotRow snapshot, LocalDateTime effectiveAt, Long sourceChangeId) {
        // 历史待审申请也必须在入库前返回明确的字段错误。
        validateNameLength("产品名称", snapshot.productName());
        validateNameLength("注册人名称", snapshot.registrantName());
        return insertAndReturnId("""
                INSERT INTO dcc_registration_certificate_snapshot
                  (tenant_id, version_id, revision_no, product_name, registrant_name,
                   model_specification, structure_composition, intended_use, technical_requirements,
                   residence_address, production_address, entrusted_production, self_production,
                   entrusted_enterprises_json, facts_json, effective_at, source_change_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ps -> {
            ps.setLong(1, tenantId);
            ps.setLong(2, versionId);
            ps.setInt(3, snapshot.revisionNo() + 1);
            ps.setString(4, snapshot.productName());
            ps.setString(5, snapshot.registrantName());
            ps.setString(6, snapshot.modelSpecification());
            ps.setString(7, snapshot.structureComposition());
            ps.setString(8, snapshot.intendedUse());
            ps.setString(9, snapshot.technicalRequirements());
            ps.setString(10, snapshot.residenceAddress());
            ps.setString(11, snapshot.productionAddress());
            ps.setBoolean(12, Boolean.TRUE.equals(snapshot.entrustedProduction()));
            ps.setBoolean(13, Boolean.TRUE.equals(snapshot.selfProduction()));
            ps.setString(14, snapshot.entrustedEnterprisesJson());
            ps.setString(15, DccRegistrationCertificateFacts.withStatusOn(snapshot.factsJson(), businessClock.businessDate()));
            ps.setObject(16, effectiveAt);
            ps.setObject(17, sourceChangeId);
        });
    }

    private Long insertLifecycleEvent(DccRegistrationCertificateChangeCommand command, CertificateState state,
                                      Long targetSnapshotId, String eventType, String payloadHash,
                                      List<String> itemTypes) {
        return insertLifecycleEvent(command, state, targetSnapshotId, eventType, payloadHash, itemTypes, null);
    }

    private Long insertLifecycleEvent(DccRegistrationCertificateChangeCommand command, CertificateState state,
                                      Long targetSnapshotId, String eventType, String payloadHash,
                                      List<String> itemTypes, Long pendingVersionId) {
        Integer nextSequence = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(event_sequence), 0) + 1
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND certificate_id = ?
                """, Integer.class, command.tenantId(), command.certificateId());
        try {
            return insertAndReturnId("""
                    INSERT INTO dcc_registration_certificate_lifecycle_event
                      (tenant_id, owner_company_id, certificate_id, source_version_id, target_version_id,
                       source_snapshot_id, target_snapshot_id, event_key, event_type, event_sequence,
                       baseline_row_version, baseline_snapshot_revision, actor_id, detail_json, occurred_at, creator)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ps -> {
                ps.setLong(1, command.tenantId());
                ps.setLong(2, state.ownerCompanyId());
                ps.setLong(3, command.certificateId());
                ps.setLong(4, state.versionId());
                ps.setLong(5, state.versionId());
                ps.setLong(6, state.snapshotId());
                ps.setLong(7, targetSnapshotId);
                ps.setString(8, command.idempotencyKey());
                ps.setString(9, eventType);
                ps.setInt(10, nextSequence == null ? 1 : nextSequence);
                ps.setInt(11, command.expectedRowVersion());
                ps.setInt(12, state.snapshot().revisionNo());
                ps.setLong(13, command.actorId());
                ps.setString(14, JsonUtils.toJsonString(new ChangeEventDetail(payloadHash,
                        itemTypes, command.voidReason(), pendingVersionId, command.approvalDate())));
                ps.setObject(15, businessClock.now());
                ps.setString(16, String.valueOf(command.actorId()));
            });
        } catch (DuplicateKeyException exception) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_LIFECYCLE_EVENT_CONFLICT);
        }
    }

    private Long insertChange(DccRegistrationCertificateChangeCommand command, CertificateState state,
                              Long resultingSnapshotId, Long eventId, List<String> itemTypes) {
        return insertAndReturnId("""
                INSERT INTO dcc_registration_certificate_change
                  (tenant_id, owner_company_id, certificate_id, source_version_id, source_snapshot_id,
                   resulting_snapshot_id, event_id, approval_date, selected_change_types_json,
                   status, actor_id, applied_at, creator)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'APPLIED', ?, ?, ?)
                """, ps -> {
            ps.setLong(1, command.tenantId());
            ps.setLong(2, state.ownerCompanyId());
            ps.setLong(3, command.certificateId());
            ps.setLong(4, state.versionId());
            ps.setLong(5, state.snapshotId());
            ps.setLong(6, resultingSnapshotId);
            ps.setLong(7, eventId);
            ps.setObject(8, command.approvalDate());
            ps.setString(9, JsonUtils.toJsonString(itemTypes));
            ps.setLong(10, command.actorId());
            ps.setObject(11, businessClock.now());
            ps.setString(12, String.valueOf(command.actorId()));
        });
    }

    private Long insertPendingChange(DccRegistrationCertificateChangeCommand command, CertificateState state,
                                     Long eventId, List<String> itemTypes) {
        return insertAndReturnId("""
                INSERT INTO dcc_registration_certificate_change
                  (tenant_id, owner_company_id, certificate_id, source_version_id, source_snapshot_id,
                   resulting_snapshot_id, event_id, approval_date, selected_change_types_json,
                   status, actor_id, applied_at, creator)
                VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?)
                """, ps -> {
            ps.setLong(1, command.tenantId());
            ps.setLong(2, state.ownerCompanyId());
            ps.setLong(3, command.certificateId());
            ps.setLong(4, state.versionId());
            ps.setLong(5, state.snapshotId());
            ps.setLong(6, eventId);
            ps.setObject(7, command.approvalDate());
            ps.setString(8, JsonUtils.toJsonString(itemTypes));
            ps.setString(9, STATUS_PENDING_APPROVAL);
            ps.setLong(10, command.actorId());
            ps.setNull(11, java.sql.Types.TIMESTAMP);
            ps.setString(12, String.valueOf(command.actorId()));
        });
    }

    private Long insertApprovalRequest(DccRegistrationCertificateChangeCommand command, CertificateState state,
                                       Long changeId, String payloadHash) {
        String ownerCompanyName = resolveOwnerCompanyName(command.tenantId(), state.ownerCompanyId());
        return insertAndReturnId("""
                INSERT INTO dcc_registration_certificate_access_request
                  (tenant_id, owner_company_id, certificate_id, requester_user_id, request_type, request_key,
                   purpose, status, requested_at, detail_json, creator)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ps -> {
            ps.setLong(1, command.tenantId());
            ps.setLong(2, state.ownerCompanyId());
            ps.setLong(3, command.certificateId());
            ps.setLong(4, command.actorId());
            ps.setString(5, REQUEST_TYPE_UPLOAD_CERTIFICATE);
            ps.setString(6, command.idempotencyKey().trim());
            ps.setString(7, instructionsOnly(command) ? "单独更新说明书，待审批"
                    : DccRegistrationCertificateFacts.parse(state.snapshot().factsJson()).isFiling()
                    ? "变更备案凭证，待审批" : "上传注册证变更批件，待审批");
            ps.setString(8, REQUEST_STATUS_SUBMITTED);
            ps.setObject(9, businessClock.now());
            Map<String,Object> detail=new LinkedHashMap<>();
            detail.put("operation",REQUEST_OPERATION_CHANGE_CERTIFICATE);detail.put("productName",state.snapshot().productName());
            if (instructionsOnly(command)) detail.put("instructionsOnly", true);
            var draft = state.snapshot().withChanges(command.structuredValues() == null ? Map.of() : command.structuredValues(), command);
            String submittedFacts = command.structuredValues() == null ? draft.factsJson()
                    : command.structuredValues().getOrDefault("CERTIFICATE_INFORMATION", draft.factsJson());
            var draftFacts = DccRegistrationCertificateFacts.parse(draft.factsJson());
            Map<String, String> submittedValues = command.structuredValues();
            if (draftFacts.isFda() && submittedValues != null
                    && submittedValues.containsKey("CERTIFICATE_INFORMATION")) {
                submittedFacts = draft.factsJson();
                submittedValues = new LinkedHashMap<>(submittedValues);
                submittedValues.put("CERTIFICATE_INFORMATION", submittedFacts);
            }
            if (draftFacts.isFiling()) {
                submittedFacts = draft.factsJson();
                detail.put("productName", draft.productName());
                List<String> projectCodes = new java.util.ArrayList<>();
                for (Long id : DccRegistrationCertificateFacts.parse(submittedFacts).boundProjectCodeIds()) {
                    var codes = jdbcTemplate.queryForList(
                            "SELECT project_code FROM dcc_project_code WHERE tenant_id=? AND id=? AND deleted=0",
                            String.class, command.tenantId(), id);
                    if (codes.size() != 1 || isBlank(codes.get(0))) throw invalidParamException("原系统项目代码不存在，请核对备案凭证的项目关联");
                    projectCodes.add(codes.get(0));
                }
                detail.put("projectCodes", projectCodes);
            }
            var projectedFacts = DccRegistrationCertificateFacts.parse(submittedFacts);
            detail.put("certificateNo",projectedFacts.getCertificateNo());
            detail.put("classification",projectedFacts.getClassification());
            detail.put("ownerCompanyName",ownerCompanyName);detail.put("changeId",changeId);detail.put("payloadHash",payloadHash);
            detail.put("factsJson", submittedFacts);
            detail.put("draft", draft);
            detail.put("sourceRequestId",command.sourceRequestId());
            detail.put("structuredValues", submittedValues);
            if (command.approvalDate() != null) detail.put("approvalDate",command.approvalDate().toString());
            detail.put("otherDescription",command.otherDescription());detail.put("entrustedProduction",command.entrustedProduction());
            detail.put("selfProduction",command.selfProduction());detail.put("entrustedEnterprisesJson",command.entrustedEnterprisesJson());
            ps.setString(10,JsonUtils.toJsonString(detail));
            ps.setString(11, String.valueOf(command.actorId()));
        });
    }

    private String resolveOwnerCompanyName(Long tenantId, Long ownerCompanyId) {
        if (ownerCompanyId == null || ownerCompanyId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        List<String> names = jdbcTemplate.queryForList("""
                SELECT name
                  FROM mdm_enterprise
                 WHERE tenant_id = ? AND id = ? AND type = 'OWNED_COMPANY'
                   AND status = 'ENABLE' AND deleted = 0
                """, String.class, tenantId, ownerCompanyId);
        if (names.size() != 1 || isBlank(names.get(0))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        return names.get(0).trim();
    }

    private static String requireSummaryText(String value) {
        if (isBlank(value)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        return value.trim();
    }

    private void insertApprovalRequestFile(Long tenantId, Long requestId, Long businessFileId, String payloadHash) {
        insertApprovalRequestFile(tenantId, requestId, businessFileId, FILE_KIND_CHANGE_APPROVAL, payloadHash);
    }

    private void insertApprovalRequestFile(Long tenantId, Long requestId, Long businessFileId,
                                           String fileKind, String payloadHash) {
        requireSingle(jdbcTemplate.update("""
                INSERT INTO dcc_registration_certificate_access_request_file
                  (tenant_id, request_id, business_file_id, file_kind, download_requested, status, detail_json)
                VALUES (?, ?, ?, ?, FALSE, ?, ?)
                """, tenantId, requestId, businessFileId, fileKind,
                REQUEST_FILE_STATUS_REQUESTED, JsonUtils.toJsonString(Map.of("payloadHash", payloadHash))),
                REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
    }

    private ChangeApplication requirePendingChangeApplication(
            Long tenantId, Long requestId, String expectedRequestStatus) {
        if (tenantId == null || tenantId <= 0 || requestId == null || requestId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
        List<ChangeApplication> applications = jdbcTemplate.query("""
                SELECT c.id AS change_id, c.certificate_id, c.source_version_id, c.source_snapshot_id,
                       c.status AS change_status, r.status AS request_status, e.baseline_row_version
                  FROM dcc_registration_certificate_change c
                  JOIN dcc_registration_certificate_access_request r
                    ON r.id = c.approval_request_id AND r.tenant_id = c.tenant_id AND r.deleted = 0
                  JOIN dcc_registration_certificate_lifecycle_event e
                    ON e.id = c.event_id AND e.tenant_id = c.tenant_id
                 WHERE c.tenant_id = ? AND c.approval_request_id = ? AND c.deleted = 0
                """, (rs, rowNum) -> new ChangeApplication(
                rs.getLong("change_id"), rs.getLong("certificate_id"), rs.getLong("source_version_id"),
                rs.getLong("source_snapshot_id"), rs.getString("change_status"),
                rs.getString("request_status"), rs.getObject("baseline_row_version", Integer.class)), tenantId, requestId);
        if (applications.size() != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
        ChangeApplication application = applications.get(0);
        if (!STATUS_PENDING_APPROVAL.equals(application.changeStatus())
                || !expectedRequestStatus.equals(application.requestStatus())
                || application.baselineRowVersion() == null || application.baselineRowVersion() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
        return application;
    }

    private ApprovedProjection loadApprovedProjection(Long tenantId, Long changeId) {
        List<Map.Entry<String, String>> rows = jdbcTemplate.query("""
                SELECT item_type, after_value_json
                  FROM dcc_registration_certificate_change_item
                 WHERE tenant_id = ? AND change_id = ?
                   AND item_type <> 'OTHER_CONTENT'
                 ORDER BY sort_order ASC, id ASC
                """, (rs, rowNum) -> Map.entry(rs.getString("item_type"), rs.getString("after_value_json")),
                tenantId, changeId);
        Map<String, String> values = new LinkedHashMap<>();
        Boolean entrustedProduction = null;
        Boolean selfProduction = null;
        String entrustedEnterprisesJson = null;
        for (Map.Entry<String, String> row : rows) {
            if (!STRUCTURED_COLUMNS.containsKey(row.getKey())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
            }
            Map<?, ?> parsed = JsonUtils.parseObject(row.getValue(), Map.class);
            String value = parsed == null || parsed.get("value") == null
                    ? null : String.valueOf(parsed.get("value")).trim();
            if (value == null || isBlank(value) && !"PRODUCT_NAME".equals(row.getKey())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_VALUE_REQUIRED);
            }
            values.put(row.getKey(), value);
            if (("PRODUCTION_ADDRESS".equals(row.getKey()) || "PRODUCTION_RELATION".equals(row.getKey()))) {
                entrustedProduction = parsed.get("entrustedProduction") instanceof Boolean valueFlag
                        ? valueFlag : null;
                selfProduction = parsed.get("selfProduction") instanceof Boolean valueFlag
                        ? valueFlag : null;
                entrustedEnterprisesJson = parsed.get("entrustedEnterprisesJson") == null
                        ? null : String.valueOf(parsed.get("entrustedEnterprisesJson")).trim();
                if (entrustedProduction == null || selfProduction == null
                        || isBlank(entrustedEnterprisesJson)) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PRODUCTION_RELATION_REQUIRED);
                }
            }
        }
        return new ApprovedProjection(values, entrustedProduction, selfProduction, entrustedEnterprisesJson);
    }

    private void insertChangeItems(DccRegistrationCertificateChangeCommand command, Long tenantId, Long changeId,
                                   SnapshotRow before,
                                   SnapshotRow after, ChangeSelection selection) {
        int sort = 1;
        for (String itemType : selection.itemTypes()) {
            String beforeJson = valueJson(before.valueOf(itemType));
            String afterJson = afterValueJson(command, itemType, after, selection);
            try {
                requireSingle(jdbcTemplate.update("""
                                INSERT INTO dcc_registration_certificate_change_item
                                  (tenant_id, change_id, item_type, before_value_json, after_value_json, sort_order)
                                VALUES (?, ?, ?, ?, ?, ?)
                                """, tenantId, changeId, itemType, beforeJson, afterJson, sort++),
                        REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
            } catch (DuplicateKeyException exception) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
            }
        }
    }

    private static String afterValueJson(DccRegistrationCertificateChangeCommand command, String itemType,
                                         SnapshotRow after, ChangeSelection selection) {
        if ("OTHER_CONTENT".equals(itemType)) {
            return valueJson(selection.otherDescription());
        }
        if (("PRODUCTION_ADDRESS".equals(itemType) || "PRODUCTION_RELATION".equals(itemType))) {
            Map<String, Object> relation = new LinkedHashMap<>();
            relation.put("value", after.valueOf(itemType));
            relation.put("entrustedProduction", command.entrustedProduction());
            relation.put("selfProduction", command.selfProduction());
            relation.put("entrustedEnterprisesJson", normalize(command.entrustedEnterprisesJson()));
            return JsonUtils.toJsonString(relation);
        }
        return valueJson(selection.structuredValues().containsKey(itemType) ? after.valueOf(itemType) : "");
    }

    private DccRegistrationCertificateChangeResult replayChange(ExistingEvent event, String payloadHash) {
        ChangeEventDetail detail = JsonUtils.parseObject(event.detailJson(), ChangeEventDetail.class);
        if (!EVENT_CHANGE_APPLIED.equals(event.eventType()) || detail == null
                || !Objects.equals(payloadHash, detail.payloadHash())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT);
        }
        Long changeId = jdbcTemplate.queryForObject("""
                SELECT id FROM dcc_registration_certificate_change
                 WHERE tenant_id = ? AND event_id = ?
                """, Long.class, event.tenantId(), event.eventId());
        return new DccRegistrationCertificateChangeResult(event.certificateId(), changeId,
                event.sourceSnapshotId(), event.targetSnapshotId(), "APPLIED");
    }

    private Long replayChangeSubmission(ExistingEvent event, String payloadHash, Long actorId) {
        ChangeEventDetail detail = JsonUtils.parseObject(event.detailJson(), ChangeEventDetail.class);
        if (!EVENT_CHANGE_SUBMITTED.equals(event.eventType()) || detail == null
                || !Objects.equals(payloadHash, detail.payloadHash())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT);
        }
        Long requestId = jdbcTemplate.queryForObject("""
                SELECT c.approval_request_id
                  FROM dcc_registration_certificate_change c
                  JOIN dcc_registration_certificate_access_request r
                    ON r.tenant_id = c.tenant_id AND r.id = c.approval_request_id
                 WHERE c.tenant_id = ? AND c.event_id = ? AND r.requester_user_id = ?
                """, Long.class, event.tenantId(), event.eventId(), actorId);
        if (requestId == null || requestId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
        return requestId;
    }

    private DccRegistrationCertificateChangeResult replayVoid(ExistingEvent event, String payloadHash) {
        ChangeEventDetail detail = JsonUtils.parseObject(event.detailJson(), ChangeEventDetail.class);
        if (!EVENT_CERTIFICATE_VOIDED.equals(event.eventType()) || detail == null
                || !Objects.equals(payloadHash, detail.payloadHash())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_IDEMPOTENCY_CONFLICT);
        }
        return new DccRegistrationCertificateChangeResult(event.certificateId(), event.eventId(),
                event.sourceSnapshotId(), event.targetSnapshotId(), STATUS_VOIDED);
    }

    private ExistingEvent findExistingEvent(Long tenantId, String eventKey) {
        if (isBlank(eventKey)) {
            return null;
        }
        List<ExistingEvent> events = jdbcTemplate.query("""
                SELECT id, tenant_id, certificate_id, source_snapshot_id, target_snapshot_id, event_type, detail_json
                  FROM dcc_registration_certificate_lifecycle_event
                 WHERE tenant_id = ? AND event_key = ?
                """, (rs, rowNum) -> new ExistingEvent(
                rs.getLong("id"),
                rs.getLong("tenant_id"),
                rs.getLong("certificate_id"),
                rs.getObject("source_snapshot_id", Long.class),
                rs.getObject("target_snapshot_id", Long.class),
                rs.getString("event_type"),
                rs.getString("detail_json")), tenantId, eventKey);
        return events.isEmpty() ? null : events.get(0);
    }

    private Long insertAndReturnId(String sql, SqlBinder binder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int affected = jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(statement);
            return statement;
        }, keyHolder);
        requireSingle(affected, REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        Long key = extractGeneratedId(keyHolder);
        return key;
    }

    private static Long extractGeneratedId(KeyHolder keyHolder) {
        List<Map<String, Object>> keyList = keyHolder.getKeyList();
        Map<String, Object> keys = keyList.isEmpty() ? Map.of() : keyList.get(0);
        Object id = keys.get("id");
        Number key = id instanceof Number number ? number : null;
        if (key == null && keys.size() == 1) {
            Object singleValue = keys.values().iterator().next();
            key = singleValue instanceof Number number ? number : null;
        }
        if (key == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        }
        return key.longValue();
    }

    private static String valueJson(String value) {
        return JsonUtils.toJsonString(Map.of("value", value == null ? "" : value));
    }

    private record RetainedMaterial(String kind, ChangeUploadFile file, String targetKpNumber) {}

    private List<RetainedMaterial> retainedMaterials(DccRegistrationCertificateChangeCommand command) {
        var ids=command.retainedFileIds()==null?List.<Long>of():command.retainedFileIds();
        if(command.sourceRequestId()==null) {
            if(!ids.isEmpty())throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            return List.of();
        }
        var sources=jdbcTemplate.queryForList("""
            SELECT detail_json FROM dcc_registration_certificate_access_request
             WHERE tenant_id=? AND id=? AND certificate_id=? AND requester_user_id=?
               AND request_type='UPLOAD_CERTIFICATE' AND status='REJECTED' AND deleted=0
            """,String.class,command.tenantId(),command.sourceRequestId(),command.certificateId(),command.actorId());
        if (sources.size() != 1) throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        var source = JsonUtils.parseObject(sources.get(0), Map.class);
        if (!REQUEST_OPERATION_CHANGE_CERTIFICATE.equals(source.get("operation"))
                || Boolean.TRUE.equals(source.get("historicalApprovalDateSupplement")))
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        Integer retried=jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM dcc_registration_certificate_access_request
             WHERE tenant_id=? AND certificate_id=? AND id>? AND request_type='UPLOAD_CERTIFICATE'
               AND deleted=0 AND request_key<>? AND JSON_UNQUOTE(JSON_EXTRACT(detail_json,'$.sourceRequestId'))=?
            """,Integer.class,command.tenantId(),command.certificateId(),command.sourceRequestId(),command.idempotencyKey().trim(),String.valueOf(command.sourceRequestId()));
        if(retried==null || retried>0 || new java.util.HashSet<>(ids).size()!=ids.size())
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
        List<RetainedMaterial> result=new ArrayList<>();
        for(Long id:ids) {
            var rows=jdbcTemplate.queryForList("""
                SELECT f.infra_file_id AS infraId,f.file_kind AS kind,f.original_name AS name,f.mime_type AS mime,f.sha256
                 FROM dcc_registration_certificate_access_request_file rf
                 JOIN dcc_registration_certificate_file f ON f.id=rf.business_file_id AND f.tenant_id=rf.tenant_id
                   AND f.file_kind=rf.file_kind AND f.deleted=0
                 JOIN dcc_registration_certificate_change ch ON ch.tenant_id=f.tenant_id AND ch.id=f.owner_id
                   AND ch.approval_request_id=rf.request_id AND ch.certificate_id=? AND ch.status='REJECTED' AND ch.deleted=0
                 WHERE rf.tenant_id=? AND rf.request_id=? AND rf.business_file_id=? AND rf.deleted=0
                   AND rf.status='REJECTED' AND f.owner_type='CHANGE' AND f.status='BOUND'
                """,command.certificateId(),command.tenantId(),command.sourceRequestId(),id);
            if(rows.size()!=1)throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            var row=rows.get(0);String kind=String.valueOf(row.get("kind"));
            if(!Set.of("REGISTRATION_CERTIFICATE","CHANGE_APPROVAL","CERTIFICATE_ATTACHMENT","FDA_PRODUCT_DESCRIPTION","FDA_PRODUCT_DESCRIPTION_SUMMARY","FDA_PRODUCT_DESCRIPTION_LABELING","FDA_PRODUCT_DESCRIPTION_OTHER","FDA_INDICATIONS_FOR_USE",FDA_LISTING,"FDA_SE_LETTER","CE_PRODUCT_PROOF_LETTER","CE_PRODUCT_LIST_PROOF","CE_DOC","CE_IFU","CE_OTHER_FILE","CHANGE_MODEL_SPECIFICATION","CHANGE_TECHNICAL_REQUIREMENTS","CHANGE_OTHER_FILE","DOMESTIC_INSTRUCTIONS").contains(kind))
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            var infra=fileService.getFile(((Number)row.get("infraId")).longValue());
            if(infra==null)throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            byte[] content;
            try {content=fileService.getFileContent(infra.getConfigId(),infra.getPath());}
            catch(Exception ex){throw new IllegalStateException("读取原驳回申请文件失败: "+id,ex);}
            if(content==null || content.length==0 || !sha256(content).equals(row.get("sha256")))
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator.validate(String.valueOf(row.get("name")), content);
            result.add(new RetainedMaterial(kind,new ChangeUploadFile(String.valueOf(row.get("name")),String.valueOf(row.get("mime")),content.length,content,sha256(content)), (String) source.get("targetKpNumber")));
        }
        return result;
    }

    private static ChangeUploadFile primaryUpload(DccRegistrationCertificateChangeCommand command,List<RetainedMaterial> retained) {
        if(command.file()!=null && !command.file().isEmpty())return requireUploadFile(command.file());
        var mains=retained.stream().filter(r->Set.of("REGISTRATION_CERTIFICATE", "CHANGE_APPROVAL", "FDA_SE_LETTER").contains(r.kind())).toList();
        if(mains.isEmpty())return null;
        return mains.get(0).file();
    }

    private static String changePrimaryFileKind(
            cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts facts) {
        if (facts.is510k()) return "FDA_SE_LETTER";
        if ("CE".equals(facts.getCertificateType())) return "REGISTRATION_CERTIFICATE";
        return FILE_KIND_CHANGE_APPROVAL;
    }

    private void bindPrimaryChangeFile(DccRegistrationCertificateChangeCommand command, Long changeId,
                                       Long businessFileId, String fileKind) {
        if (FILE_KIND_CHANGE_APPROVAL.equals(fileKind)) {
            projectCodeFileAssociationService.bindChangeApprovalFile(
                    command.tenantId(), null, changeId, businessFileId, command.actorId());
            return;
        }
        projectCodeFileAssociationService.bindChangeApprovalFile(
                command.tenantId(), null, changeId, businessFileId, fileKind, command.actorId());
    }

    private static List<ChangeUploadFile> additionalUploads(List<MultipartFile> uploaded,List<RetainedMaterial> retained,String kind) {
        List<ChangeUploadFile> result=new ArrayList<>();
        if(uploaded!=null)uploaded.forEach(f->result.add(requireUploadFile(f)));
        // 旧版 CE 变更的每份证书都曾记作批件。只在新申请的证书槽位沿用，保留原记录。
        retained.stream().filter(r -> kind.equals(r.kind())
                        || ("REGISTRATION_CERTIFICATE".equals(kind) && FILE_KIND_CHANGE_APPROVAL.equals(r.kind())))
                .forEach(r -> result.add(r.file()));
        return result;
    }

    private void validateFdaDescriptions(DccRegistrationCertificateChangeCommand command, List<RetainedMaterial> retained,
                                         DccRegistrationCertificateFacts target, Long versionId) {
        if (target.isFdaExempt()) {
            if (command.file() != null || !command.additionalPrimaryFiles().isEmpty()
                    || command.attachments() != null && !command.attachments().isEmpty()
                    || hasNewFdaDescriptionFiles(command, retained)
                    || retained.stream().anyMatch(material -> !FDA_LISTING.equals(material.kind())))
                throw invalidParamException("FDA豁免仅可上传列名截图");
            return;
        }
        if (!command.fdaListingFiles().isEmpty() || retained.stream().anyMatch(material -> FDA_LISTING.equals(material.kind())))
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        if (!target.isFda() || target.is510k()) return;
        // PMA requires this submission's materials, including files explicitly retained from its rejected request.
        Long reusableVersion = "PMA".equals(target.getSubmissionType()) ? null : versionId;
        requireFdaDescriptionCategory(command, retained, reusableVersion, "FDA_PRODUCT_DESCRIPTION_SUMMARY", command.fdaSummaryFiles(), "Summary");
        requireFdaDescriptionCategory(command, retained, reusableVersion, "FDA_PRODUCT_DESCRIPTION_LABELING", command.fdaLabelingFiles(), "Labeling");
    }

    private void requireFdaDescriptionCategory(DccRegistrationCertificateChangeCommand command, List<RetainedMaterial> retained,
                                               Long versionId, String kind, List<MultipartFile> uploaded, String label) {
        boolean hasCurrent = versionId != null && jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_file WHERE tenant_id=? AND owner_type='VERSION' AND owner_id=? AND file_kind=? AND status='BOUND' AND deleted=0",
                Long.class, command.tenantId(), versionId, kind) > 0;
        boolean hasRetained = retained.stream().anyMatch(material -> kind.equals(material.kind()));
        boolean hasNew = uploaded != null && uploaded.stream().anyMatch(file -> file != null && !file.isEmpty());
        if (!hasCurrent && !hasRetained && !hasNew)
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("FDA产品描述文件缺少" + label);
    }

    private static boolean newKNumber(DccRegistrationCertificateFacts before, DccRegistrationCertificateFacts target) {
        return target.is510k() && (!before.is510k() || !Objects.equals(before.getKpNumber(), target.getKpNumber()));
    }

    private static void validateKMaterials(DccRegistrationCertificateChangeCommand command,
                                           CertificateState state, DccRegistrationCertificateFacts target,
                                           List<RetainedMaterial> retained) {
        if (!target.is510k()) return;
        Set<String> supplied = new LinkedHashSet<>();
        for (var material : retained) {
            if (!Objects.equals(target.getKpNumber(), material.targetKpNumber())
                    || !(DccRegistrationCertificateFdaMaterials.ORDER.contains(material.kind())
                    || "FDA_PRODUCT_DESCRIPTION_OTHER".equals(material.kind()))) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            }
            supplied.add(material.kind());
        }
        if (!newKNumber(DccRegistrationCertificateFacts.parse(state.snapshot().factsJson()), target)) return;
        if ((command.file() != null && !command.file().isEmpty())
                || command.additionalPrimaryFiles().stream().anyMatch(file -> !file.isEmpty())) {
            supplied.add("FDA_SE_LETTER");
        }
        if (command.fdaSummaryFiles().stream().anyMatch(file -> !file.isEmpty())) supplied.add("FDA_PRODUCT_DESCRIPTION_SUMMARY");
        if (command.fdaIndicationsFiles().stream().anyMatch(file -> !file.isEmpty())) supplied.add("FDA_INDICATIONS_FOR_USE");
        requireNewKMaterials(supplied);
    }

    private static void requireNewKMaterials(Set<String> supplied) {
        var missing = DccRegistrationCertificateFdaMaterials.ORDER.stream()
                .filter(kind -> !supplied.contains(kind))
                .map(kind -> switch (kind) {
                    case "FDA_SE_LETTER" -> "SE Letter";
                    case "FDA_PRODUCT_DESCRIPTION_SUMMARY" -> "510(k) Summary";
                    default -> "Indications for Use";
                }).toList();
        if (!missing.isEmpty()) throw invalidParamException("更换 K 号需重新上传：" + String.join("、", missing));
    }

    // Freeze the actual bound file identities. On approval, compare the frozen
    // set with the same business relations before creating a new snapshot.
    private Map<String, List<Long>> changeMaterialReferences(Long tenantId, Long changeId) {
        var files = jdbcTemplate.queryForList("""
                SELECT id,file_kind FROM dcc_registration_certificate_file
                 WHERE tenant_id=? AND owner_type='CHANGE' AND owner_id=? AND status='BOUND' AND deleted=0 ORDER BY id
                """, tenantId, changeId);
        Map<String, List<Long>> result = new LinkedHashMap<>();
        for (var file : files) {
            String kind = String.valueOf(file.get("file_kind"));
            if (DccRegistrationCertificateFdaMaterials.ORDER.contains(kind) || "FDA_PRODUCT_DESCRIPTION_OTHER".equals(kind)) {
                result.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(((Number) file.get("id")).longValue());
            }
        }
        return result;
    }

    private void freezeFdaReferences(DccRegistrationCertificateChangeCommand command, CertificateState state,
            cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts targetFacts,
            Long changeId, Long requestId) {
        var before = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(state.snapshot().factsJson());
        boolean newK = newKNumber(before, targetFacts);
        Map<String, List<Long>> references = newK ? new LinkedHashMap<>() :
                currentFdaReferences(command.tenantId(), command.certificateId(), state, before);
        references.putAll(changeMaterialReferences(command.tenantId(), changeId));
        if (newK) requireNewKMaterials(references.keySet());
        validateReferenceOwnership(command.tenantId(), command.certificateId(), state.versionId(), changeId, references);
        var detail = JsonUtils.parseObject(jdbcTemplate.queryForObject("SELECT detail_json FROM dcc_registration_certificate_access_request WHERE tenant_id=? AND id=?", String.class, command.tenantId(), requestId), Map.class);
        detail.put("fdaFileReferences", references);
        detail.put("sourceKpNumber", before.getKpNumber());
        detail.put("targetKpNumber", targetFacts.getKpNumber());
        // The application snapshot describes this request. The approved snapshot remains unchanged until approval.
        targetFacts.setClassification(DccRegistrationCertificateClassification.label(
                targetFacts.getCertificateType(), targetFacts.getClassification()));
        targetFacts.setFdaFileReferences(references);
        String frozen = targetFacts.toJson();
        detail.put("factsJson", frozen);
        if (detail.get("draft") instanceof Map draft) draft.put("factsJson", frozen);
        if (detail.get("structuredValues") instanceof Map fields && fields.containsKey("CERTIFICATE_INFORMATION")) {
            fields.put("CERTIFICATE_INFORMATION", frozen);
        }
        requireSingle(jdbcTemplate.update("UPDATE dcc_registration_certificate_access_request SET detail_json=? WHERE tenant_id=? AND id=?", JsonUtils.toJsonString(detail), command.tenantId(), requestId), REGISTRATION_CERTIFICATE_CHANGE_HISTORY_CONFLICT);
    }

    private Map<String, List<Long>> currentFdaReferences(Long tenantId, Long certificateId,
                                                         CertificateState state, DccRegistrationCertificateFacts before) {
        // A legacy change may have carried over files from a different K number.
        // Stop at the most recent K-number boundary, including A -> B -> A.
        Long versionId = state.versionId();
        var history = jdbcTemplate.queryForList("""
                SELECT id,facts_json FROM dcc_registration_certificate_snapshot
                 WHERE tenant_id=? AND version_id=? AND deleted=0 ORDER BY revision_no DESC,id DESC
                """, tenantId, versionId);
        if (history.isEmpty() || !state.snapshotId().equals(((Number) history.get(0).get("id")).longValue())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        Set<Long> activeSnapshots = new LinkedHashSet<>();
        for (var snapshot : history) {
            var facts = DccRegistrationCertificateFacts.parse(String.valueOf(snapshot.get("facts_json")));
            if (newKNumber(facts, before)) break;
            activeSnapshots.add(((Number) snapshot.get("id")).longValue());
        }
        var rows = jdbcTemplate.queryForList("""
                SELECT f.id,f.file_kind,f.owner_type,f.owner_id,c.resulting_snapshot_id
                  FROM dcc_registration_certificate_file f
                  LEFT JOIN dcc_registration_certificate_change c ON f.owner_type='CHANGE' AND c.tenant_id=f.tenant_id
                   AND c.id=f.owner_id AND c.certificate_id=? AND c.source_version_id=? AND c.status='APPLIED' AND c.deleted=0
                 WHERE f.tenant_id=? AND f.status='BOUND' AND f.deleted=0
                   AND ((f.owner_type='VERSION' AND f.owner_id=?) OR c.id IS NOT NULL)
                 ORDER BY CASE WHEN f.owner_type='VERSION' THEN 0 ELSE 1 END,f.owner_id,f.id
                """, certificateId, versionId, tenantId, versionId);
        var recorded = before.getFdaFileReferences();
        Map<String, List<Long>> result = new LinkedHashMap<>();
        Map<String, Object> sources = new LinkedHashMap<>();
        for (var row : rows) {
            String kind = referenceKind(String.valueOf(row.get("file_kind")));
            if (kind == null) continue;
            Long id = ((Number) row.get("id")).longValue();
            if (recorded != null && !recorded.getOrDefault(kind, List.of()).contains(id)) continue;
            if ("VERSION".equals(row.get("owner_type"))) {
                if (activeSnapshots.size() != history.size()) continue;
            } else if (!(row.get("resulting_snapshot_id") instanceof Number origin)
                    || !activeSnapshots.contains(origin.longValue())) continue;
            String source = row.get("owner_type") + ":" + row.get("owner_id");
            if (!Objects.equals(sources.put(kind, source), source)) result.put(kind, new ArrayList<>());
            result.get(kind).add(id);
        }
        return result;
    }

    private static String referenceKind(String kind) {
        return switch (kind) {
            case "REGISTRATION_CERTIFICATE", "FDA_SE_LETTER" -> "FDA_SE_LETTER";
            case "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_INDICATIONS_FOR_USE", "FDA_PRODUCT_DESCRIPTION_OTHER" -> kind;
            default -> null; // Historical Labeling is intentionally not an IFU reference.
        };
    }

    private static Map<String, List<Long>> parseReferences(Object value) {
        if (!(value instanceof Map<?, ?> map)) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        Map<String, List<Long>> result = new LinkedHashMap<>();
        for (var entry : map.entrySet()) {
            if (!(entry.getValue() instanceof List<?> ids)) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            result.put(String.valueOf(entry.getKey()), ids.stream().map(id -> Long.valueOf(String.valueOf(id))).toList());
        }
        return result;
    }

    private void validateReferenceOwnership(Long tenantId, Long certificateId, Long versionId, Long changeId, Map<String, List<Long>> references) {
        for (var entry : references.entrySet()) for (Long id : entry.getValue()) {
            var rows = jdbcTemplate.queryForList("""
                    SELECT f.file_kind FROM dcc_registration_certificate_file f WHERE f.tenant_id=? AND f.id=?
                     AND f.status='BOUND' AND f.deleted=0 AND ((f.owner_type='VERSION' AND f.owner_id=?) OR
                     (f.owner_type='CHANGE' AND EXISTS(SELECT 1 FROM dcc_registration_certificate_change c
                      WHERE c.tenant_id=f.tenant_id AND c.id=f.owner_id AND c.certificate_id=? AND c.source_version_id=?
                        AND (c.status='APPLIED' OR c.id=?) AND c.deleted=0)))
                    """, tenantId, id, versionId, certificateId, versionId, changeId);
            if (rows.size()!=1 || !Objects.equals(referenceKind(String.valueOf(rows.get(0).get("file_kind"))), entry.getKey()))
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
    }

    private static boolean hasNewFdaDescriptionFiles(DccRegistrationCertificateChangeCommand command, List<RetainedMaterial> retained) {
        return (command.productDescriptionFiles() != null && !command.productDescriptionFiles().isEmpty())
                || (command.fdaSummaryFiles() != null && !command.fdaSummaryFiles().isEmpty())
                || (command.fdaLabelingFiles() != null && !command.fdaLabelingFiles().isEmpty())
                || !command.fdaIndicationsFiles().isEmpty()
                || (command.fdaOtherFiles() != null && !command.fdaOtherFiles().isEmpty())
                || retained.stream().anyMatch(material -> Set.of("FDA_PRODUCT_DESCRIPTION", "FDA_PRODUCT_DESCRIPTION_SUMMARY",
                    "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER", "FDA_INDICATIONS_FOR_USE").contains(material.kind()));
    }

    private static ChangeUploadFile requireUploadFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        }
        String originalName = file.getOriginalFilename();
        String mimeType = normalize(file.getContentType());
        if (isBlank(originalName) || isBlank(mimeType) || file.getSize() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            ServiceException mapped = new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            mapped.initCause(exception);
            throw mapped;
        }
        if (content.length == 0 || content.length != file.getSize()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator.validate(originalName, content);
        return new ChangeUploadFile(originalName, mimeType, file.getSize(), content, sha256(content));
    }

    private static String payloadHash(String prefix, DccRegistrationCertificateChangeCommand command,
                                      ChangeUploadFile uploadFile) {
        return sha256(prefix + "|" + command.certificateId() + "|" + command.expectedRowVersion()
                + "|" + command.approvalDate() + "|" + normalize(command.changeTypes())
                + "|" + normalize(command.structuredValues())
                + "|source=" + command.sourceRequestId() + "|retained=" + command.retainedFileIds()
                + "|" + normalize(command.otherDescription()) + "|" + command.entrustedProduction()
                + "|" + command.selfProduction() + "|" + normalize(command.entrustedEnterprisesJson())
                + "|" + normalize(command.voidReason()) + "|" + uploadFilePart(uploadFile)
                + "|" + additionalFileParts(command.additionalPrimaryFiles()) + "|" + additionalFileParts(command.attachments()) + "|" + additionalFileParts(command.productDescriptionFiles())
                + "|" + additionalFileParts(command.fdaIndicationsFiles())
                + "|" + additionalFileParts(command.fdaSummaryFiles()) + "|" + additionalFileParts(command.fdaLabelingFiles()) + "|" + additionalFileParts(command.fdaOtherFiles())
                + "|" + additionalFileParts(command.ceProductProofFiles()) + "|" + additionalFileParts(command.ceDocFiles()) + "|" + additionalFileParts(command.ceIfuFiles()) + "|" + additionalFileParts(command.ceOtherFiles())
                + "|" + additionalFileParts(command.modelSpecificationFiles()) + "|" + additionalFileParts(command.technicalRequirementFiles()) + "|" + additionalFileParts(command.otherChangeFiles())
                + (command.fdaListingFiles().isEmpty() ? "" : "|listing=" + additionalFileParts(command.fdaListingFiles()))
                + (command.domesticInstructionFiles().isEmpty() ? "" : "|instructions=" + additionalFileParts(command.domesticInstructionFiles())));
    }

    private static String additionalFileParts(List<MultipartFile> files) {
        return files==null?"":files.stream().map(DccRegistrationCertificateChangeService::requireUploadFile)
                .map(DccRegistrationCertificateChangeService::uploadFilePart).toList().toString();
    }

    private static String uploadFilePart(ChangeUploadFile uploadFile) {
        if (uploadFile == null) {
            return "";
        }
        return uploadFile.originalName() + "|" + uploadFile.mimeType() + "|"
                + uploadFile.fileSize() + "|" + uploadFile.sha256();
    }

    private static String normalize(Map<String, String> values) {
        return values == null ? "" : new java.util.TreeMap<>(values).toString();
    }

    private static String normalize(List<String> values) {
        return values == null ? "" : values.stream().map(DccRegistrationCertificateChangeService::normalize)
                .sorted().toList().toString();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 算法不可用", exception);
        }
    }

    private static String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 算法不可用", exception);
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

    @FunctionalInterface
    private interface SqlBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    private record ChangeSelection(Map<String, String> structuredValues, String otherDescription,
                                   List<String> itemTypes) {
    }

    private record ApprovedProjection(Map<String, String> structuredValues,
                                      Boolean entrustedProduction,
                                      Boolean selfProduction,
                                      String entrustedEnterprisesJson) {
    }

    private record ChangeApplication(Long changeId, Long certificateId, Long sourceVersionId,
                                     Long sourceSnapshotId, String changeStatus, String requestStatus,
                                     Integer baselineRowVersion) {
    }

    private record CertificateState(Long ownerCompanyId, Long versionId, Long snapshotId, String status,
                                    Integer rowVersion, String versionStatus, String certificateNo,
                                    String classification,
                                    LocalDate effectiveDate, LocalDate expiryDate,
                                    SnapshotRow snapshot) {
    }

    private record ExistingEvent(Long eventId, Long tenantId, Long certificateId, Long sourceSnapshotId,
                                 Long targetSnapshotId, String eventType, String detailJson) {
    }

    private record ChangeEventDetail(String payloadHash, List<String> itemTypes, String voidReason,
                                     Long pendingVersionId, LocalDate approvalDate) {
    }

    private record ChangeUploadFile(
            String originalName,
            String mimeType,
            long fileSize,
            byte[] content,
            String sha256) {
    }

    private record SnapshotRow(Long id, Long versionId, Integer revisionNo, String productName,
                               String registrantName, String modelSpecification, String structureComposition,
                               String intendedUse, String technicalRequirements, String residenceAddress,
                               String productionAddress, Boolean entrustedProduction, Boolean selfProduction,
                               String entrustedEnterprisesJson, String factsJson, LocalDateTime effectiveAt) {

        SnapshotRow withSupplementFacts(String json) {
            return new SnapshotRow(id, versionId, revisionNo, productName, registrantName, modelSpecification,
                    structureComposition, intendedUse, technicalRequirements, residenceAddress, productionAddress,
                    entrustedProduction, selfProduction, entrustedEnterprisesJson, json, effectiveAt);
        }

        SnapshotRow withChanges(Map<String, String> changes, DccRegistrationCertificateChangeCommand command) {
            return new SnapshotRow(id, versionId, revisionNo,
                    changes.getOrDefault("PRODUCT_NAME", productName),
                    changes.getOrDefault("REGISTRANT_NAME", registrantName),
                    projectModelSpecification(changes, modelSpecification),
                    changes.getOrDefault("STRUCTURE_COMPOSITION", structureComposition),
                    changes.getOrDefault("INTENDED_USE", intendedUse),
                    changes.getOrDefault("TECHNICAL_REQUIREMENTS", technicalRequirements),
                    changes.getOrDefault("RESIDENCE_ADDRESS", residenceAddress),
                    changes.getOrDefault("PRODUCTION_ADDRESS", productionAddress),
                    (changes.containsKey("PRODUCTION_ADDRESS") || changes.containsKey("PRODUCTION_RELATION")) ? command.entrustedProduction() : entrustedProduction,
                    (changes.containsKey("PRODUCTION_ADDRESS") || changes.containsKey("PRODUCTION_RELATION")) ? command.selfProduction() : selfProduction,
                    (changes.containsKey("PRODUCTION_ADDRESS") || changes.containsKey("PRODUCTION_RELATION")) ? normalizeEntrustedJson(command) : entrustedEnterprisesJson,
                    changes.containsKey("CERTIFICATE_INFORMATION") ? normalizedChangeFacts(factsJson, changes.get("CERTIFICATE_INFORMATION")) : withStandardClassification(factsJson), effectiveAt);
        }

        SnapshotRow withApprovedChanges(ApprovedProjection projection) {
            Map<String, String> changes = projection.structuredValues();
            boolean productionAddressChanged = (changes.containsKey("PRODUCTION_ADDRESS") || changes.containsKey("PRODUCTION_RELATION"));
            return new SnapshotRow(id, versionId, revisionNo,
                    changes.getOrDefault("PRODUCT_NAME", productName),
                    changes.getOrDefault("REGISTRANT_NAME", registrantName),
                    projectModelSpecification(changes, modelSpecification),
                    changes.getOrDefault("STRUCTURE_COMPOSITION", structureComposition),
                    changes.getOrDefault("INTENDED_USE", intendedUse),
                    changes.getOrDefault("TECHNICAL_REQUIREMENTS", technicalRequirements),
                    changes.getOrDefault("RESIDENCE_ADDRESS", residenceAddress),
                    changes.getOrDefault("PRODUCTION_ADDRESS", productionAddress),
                    productionAddressChanged ? projection.entrustedProduction() : entrustedProduction,
                    productionAddressChanged ? projection.selfProduction() : selfProduction,
                    productionAddressChanged ? projection.entrustedEnterprisesJson() : entrustedEnterprisesJson,
                    changes.containsKey("CERTIFICATE_INFORMATION") ? normalizedChangeFacts(factsJson, changes.get("CERTIFICATE_INFORMATION")) : withStandardClassification(factsJson), effectiveAt);
        }

        private static String projectModelSpecification(Map<String,String> changes, String existing) {
            if (changes.containsKey("CERTIFICATE_INFORMATION")) {
                var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(changes.get("CERTIFICATE_INFORMATION"));
                if ("CE".equals(facts.getCertificateType()) && facts.getModelSpecifications() != null)
                    return String.join("\n", facts.getModelSpecifications());
            }
            return changes.getOrDefault("MODEL_SPECIFICATION",existing);
        }

        String valueOf(String itemType) {
            return switch (itemType) {
                case "CERTIFICATE_INFORMATION" -> factsJson;
                case "PRODUCTION_RELATION" -> JsonUtils.toJsonString(java.util.Arrays.asList(entrustedProduction,selfProduction,entrustedEnterprisesJson));
                case "PRODUCT_NAME" -> productName;
                case "REGISTRANT_NAME" -> registrantName;
                case "MODEL_SPECIFICATION" -> modelSpecification;
                case "STRUCTURE_COMPOSITION" -> structureComposition;
                case "INTENDED_USE" -> intendedUse;
                case "TECHNICAL_REQUIREMENTS" -> technicalRequirements;
                case "RESIDENCE_ADDRESS" -> residenceAddress;
                case "PRODUCTION_ADDRESS" -> productionAddress;
                case "OTHER_CONTENT" -> "";
                default -> throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_TYPE_INVALID);
            };
        }

        private static String normalizeEntrustedJson(DccRegistrationCertificateChangeCommand command) {
            return isBlank(command.entrustedEnterprisesJson()) ? "[]" : command.entrustedEnterprisesJson().trim();
        }
    }
}
