package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.system.service.logger.OperateLogService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotEntrustedDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotEntrustedMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateEntrustedEnterprise;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.formalization.DccRegistrationCertificateFormalizationResult;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.formalization.DccRegistrationCertificateFormalizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_REVISION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT;

@Service
public class DccRegistrationCertificateCommandTransactionService {
    @jakarta.annotation.Resource
    private DccRegistrationCertificateProductBindingService productBindings;
    @jakarta.annotation.Resource
    private OperateLogService operateLogService;

    private final DccRegistrationCertificateMapper certificateMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateSnapshotMapper snapshotMapper;
    private final DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper;
    private final DccRegistrationCertificateDraftRepository draftRepository;
    private final DccRegistrationCertificatePrerequisiteValidator prerequisiteValidator;
    private final DccRegistrationCertificateFormalizationService formalizationService;
    private final DccRegistrationCertificateTerminalAuditService auditService;

    public DccRegistrationCertificateCommandTransactionService(
            DccRegistrationCertificateMapper certificateMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateSnapshotMapper snapshotMapper,
            DccRegistrationCertificateSnapshotEntrustedMapper entrustedMapper,
            DccRegistrationCertificateDraftRepository draftRepository,
            DccRegistrationCertificatePrerequisiteValidator prerequisiteValidator,
            DccRegistrationCertificateFormalizationService formalizationService,
            DccRegistrationCertificateTerminalAuditService auditService) {
        this.certificateMapper = certificateMapper;
        this.versionMapper = versionMapper;
        this.snapshotMapper = snapshotMapper;
        this.entrustedMapper = entrustedMapper;
        this.draftRepository = draftRepository;
        this.prerequisiteValidator = prerequisiteValidator;
        this.formalizationService = formalizationService;
        this.auditService = auditService;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createDraft(DccRegistrationCertificateCommandMetadata metadata,
                            DccRegistrationCertificateCommandContext context,
                            DccRegistrationCertificateDraftData draft) {
        DccRegistrationCertificateResolvedDraft resolved = prerequisiteValidator.validate(
                metadata.tenantId(), metadata.actorId(), draft);
        DccRegistrationCertificateDO certificate = DccRegistrationCertificateDO.builder()
                .ownerCompanyId(draft.ownerCompanyId())
                .productMasterId(draft.productMasterId())
                .projectCodeId(draft.projectCodeId())
                .firstObtainedDate(draft.firstObtainedDate())
                .status("DRAFT")
                .rowVersion(1)
                .build();
        certificate.setTenantId(metadata.tenantId());
        requireSingle(certificateMapper.insert(certificate));
        if (certificate.getId() == null || certificate.getId() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        var products = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.factsJson()).getProjectProducts();
        productBindings.reserve(metadata.tenantId(), certificate.getId(), products == null ? java.util.List.of() : products, metadata.actorId());
        context.resolveTrustedIdentity(draft.ownerCompanyId(), certificate.getId());

        DccRegistrationCertificateVersionDO version = DccRegistrationCertificateVersionDO.builder()
                .certificateId(certificate.getId())
                .versionNo(1)
                .versionType("INITIAL_CERTIFICATE")
                .certificateNo(draft.certificateNo() == null ? null : draft.certificateNo().trim())
                .approvalDate(draft.approvalDate())
                .effectiveDate(draft.effectiveDate())
                .expiryDate(draft.expiryDate())
                .classification(draft.classification().trim())
                .categoryChanged(false)
                .remark(draft.remark() == null ? null : draft.remark().trim())
                .status("DRAFT")
                .build();
        version.setTenantId(metadata.tenantId());
        requireSingle(versionMapper.insert(version));

        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateDraftRepository.snapshotFor(
                null, version.getId(), metadata.tenantId(), draft, resolved);
        requireSingle(snapshotMapper.insert(snapshot));
        int sort = 1;
        for (DccRegistrationCertificateEntrustedEnterprise enterprise
                : resolved.productionRelation().entrustedEnterprises()) {
            DccRegistrationCertificateSnapshotEntrustedDO row =
                    DccRegistrationCertificateSnapshotEntrustedDO.builder()
                            .snapshotId(snapshot.getId())
                            .enterpriseId(enterprise.enterpriseId())
                            .enterpriseNameSnapshot(enterprise.enterpriseName())
                            .sortOrder(sort++)
                            .build();
            row.setTenantId(metadata.tenantId());
            requireSingle(entrustedMapper.insert(row));
        }
        auditService.recordSuccess(metadata, context, version.getId(), snapshot.getId(), null);
        return certificate.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long updateDraft(DccRegistrationCertificateCommandMetadata metadata,
                            DccRegistrationCertificateCommandContext context,
                            Long certificateId, Integer expectedRowVersion, Integer expectedSnapshotRevision,
                            DccRegistrationCertificateDraftData draft) {
        DccRegistrationCertificateDraftState state = draftRepository.load(
                metadata.tenantId(), certificateId, expectedRowVersion, expectedSnapshotRevision, context);
        prerequisiteValidator.validateCompanyScope(
                metadata.actorId(), state.certificate().getOwnerCompanyId());
        DccRegistrationCertificateResolvedDraft resolved = prerequisiteValidator.validate(
                metadata.tenantId(), metadata.actorId(), draft);
        productBindings.releasePending(metadata.tenantId(), certificateId);
        var products = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.factsJson()).getProjectProducts();
        productBindings.reserve(metadata.tenantId(), certificateId, products == null ? java.util.List.of() : products, metadata.actorId());
        draftRepository.replaceDraft(state, draft, resolved, metadata.tenantId(),
                expectedRowVersion, expectedSnapshotRevision);
        context.resolveTrustedIdentity(draft.ownerCompanyId(), certificateId);
        auditService.recordSuccess(metadata, context, state.version().getId(), state.snapshot().getId(), null);
        return certificateId;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long deleteDraft(DccRegistrationCertificateCommandMetadata metadata,
                            DccRegistrationCertificateCommandContext context,
                            Long certificateId, Integer expectedRowVersion, Integer expectedSnapshotRevision) {
        DccRegistrationCertificateDraftState state = draftRepository.load(
                metadata.tenantId(), certificateId, expectedRowVersion, expectedSnapshotRevision, context);
        prerequisiteValidator.validateCompanyScope(
                metadata.actorId(), state.certificate().getOwnerCompanyId());
        draftRepository.deleteDraft(state, metadata.tenantId(), expectedRowVersion, expectedSnapshotRevision);
        productBindings.releasePending(metadata.tenantId(), certificateId);
        auditService.recordSuccess(metadata, context, state.version().getId(), state.snapshot().getId(), null);
        return certificateId;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long deleteCertificate(DccRegistrationCertificateCommandMetadata metadata,
                                  DccRegistrationCertificateCommandContext context,
                                  Long certificateId, Integer expectedRowVersion) {
        DccRegistrationCertificateDO certificate = certificateMapper.selectByIdForUpdate(certificateId);
        if (certificate == null || !java.util.Objects.equals(certificate.getTenantId(), metadata.tenantId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        context.resolveTrustedIdentity(certificate.getOwnerCompanyId(), certificateId);
        prerequisiteValidator.validateCompanyScope(metadata.actorId(), certificate.getOwnerCompanyId());
        if (expectedRowVersion == null || expectedRowVersion <= 0
                || !java.util.Objects.equals(certificate.getRowVersion(), expectedRowVersion)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_REVISION_CONFLICT);
        }
        if (certificateMapper.countPendingChanges(metadata.tenantId(), certificateId) > 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_CHANGE_PENDING_CONFLICT);
        }
        if (certificateMapper.countPendingUploads(metadata.tenantId(), certificateId) > 0
                || (certificate.getCurrentVersionId() != null && certificate.getPendingVersionId() != null)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_RENEWAL_PENDING_CONFLICT);
        }
        // Only the certificate is soft deleted. Versions, snapshots, files and audit evidence stay intact.
        // The MySQL guard requires the matching audit in this transaction; both roll back on failure.
        auditService.recordSuccess(metadata, context, certificate.getCurrentVersionId(),
                certificate.getCurrentSnapshotId(), null, expectedRowVersion);
        requireSingle(certificateMapper.deletePreservingEvidence(
                metadata.tenantId(), certificateId, expectedRowVersion, metadata.actorId()));
        recordDeletionLog(metadata, certificate);
        return certificateId;
    }

    private void recordDeletionLog(DccRegistrationCertificateCommandMetadata metadata,
                                   DccRegistrationCertificateDO certificate) {
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(certificate.getCurrentVersionId());
        DccRegistrationCertificateSnapshotDO snapshot = snapshotMapper.selectById(certificate.getCurrentSnapshotId());
        if (version == null || snapshot == null
                || !java.util.Objects.equals(version.getCertificateId(), certificate.getId())
                || !java.util.Objects.equals(snapshot.getVersionId(), version.getId())) {
            throw new IllegalStateException("注册证删除日志缺少正式版本或快照");
        }
        String number = version.getCertificateNo();
        OperateLogCreateReqDTO log = new OperateLogCreateReqDTO();
        log.setUserId(metadata.actorId());
        log.setUserType(UserTypeEnum.ADMIN.getValue());
        log.setType("注册证");
        log.setSubType("删除注册证");
        log.setBizId(certificate.getId());
        log.setAction("删除注册证【ID：" + certificate.getId() + "；编号："
                + (number == null || number.isBlank() ? "未填写" : number)
                + "；产品：" + snapshot.getProductName() + "】；历史版本、附件和审计证据已保留");
        log.setExtra(JsonUtils.toJsonString(java.util.Map.of(
                "certificateId", certificate.getId(), "versionId", version.getId(),
                "snapshotId", snapshot.getId(), "eventKey", metadata.idempotencyKey())));
        log.setTraceId(metadata.requestTraceId());
        var request = ServletUtils.getRequest();
        if (request != null) {
            log.setRequestMethod(request.getMethod());
            log.setRequestUrl(request.getRequestURI());
            log.setUserIp(ServletUtils.getClientIP(request));
            log.setUserAgent(ServletUtils.getUserAgent(request));
        }
        // Synchronous write in the deletion transaction: a log failure rolls back deletion.
        operateLogService.createOperateLog(log);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long formalize(DccRegistrationCertificateCommandMetadata metadata,
                          DccRegistrationCertificateCommandContext context,
                          Long certificateId, Integer expectedRowVersion, Integer expectedSnapshotRevision,
                          Long businessFileId) {
        return formalize(metadata, context, certificateId, expectedRowVersion, expectedSnapshotRevision,
                businessFileId, metadata.actorId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long formalize(DccRegistrationCertificateCommandMetadata metadata,
                          DccRegistrationCertificateCommandContext context,
                          Long certificateId, Integer expectedRowVersion, Integer expectedSnapshotRevision,
                          Long businessFileId, Long validationActorId) {
        if (validationActorId == null || validationActorId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        DccRegistrationCertificateDraftState state = draftRepository.load(
                metadata.tenantId(), certificateId, expectedRowVersion, expectedSnapshotRevision, context);
        DccRegistrationCertificateDraftData stored = storedDraft(state);
        boolean approvedUpload = "FORMALIZE_APPROVED_UPLOAD".equals(metadata.commandKind());
        DccRegistrationCertificateResolvedDraft resolved = approvedUpload
                ? prerequisiteValidator.validateSubmittedUpload(metadata.tenantId(), validationActorId, stored)
                : prerequisiteValidator.validate(metadata.tenantId(), validationActorId, stored);
        var products = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(stored.factsJson()).getProjectProducts();
        if (approvedUpload && (products == null || products.isEmpty())) {
            // 新建申请没有选品，不能把之前预留的关系转成正式绑定。
            productBindings.releasePending(metadata.tenantId(), certificateId);
        } else {
            productBindings.confirm(metadata.tenantId(), certificateId, products == null ? java.util.List.of() : products, metadata.actorId());
        }
        DccRegistrationCertificateFormalizationResult result = formalizationService.formalize(
                state, resolved, metadata.tenantId(), metadata.actorId(), expectedRowVersion, businessFileId);
        auditService.recordSuccess(metadata, context, result.versionId(), result.snapshotId(), result.businessFileId());
        return result.certificateId();
    }

    private static DccRegistrationCertificateDraftData storedDraft(DccRegistrationCertificateDraftState state) {
        return new DccRegistrationCertificateDraftData(
                state.certificate().getOwnerCompanyId(), state.certificate().getProductMasterId(),
                state.snapshot().getProductName(), state.certificate().getProjectCodeId(),
                state.certificate().getFirstObtainedDate(),
                state.version().getCertificateNo(), state.version().getApprovalDate(),
                state.version().getEffectiveDate(), state.version().getExpiryDate(),
                state.version().getClassification(), state.snapshot().getRegistrantName(),
                state.snapshot().getModelSpecification(), state.snapshot().getStructureComposition(),
                state.snapshot().getIntendedUse(), state.snapshot().getTechnicalRequirements(),
                state.snapshot().getResidenceAddress(), state.snapshot().getProductionAddress(),
                state.snapshot().getEntrustedProduction(), state.snapshot().getSelfProduction(),
                state.entrustedProjection().stream().anyMatch(row -> row.getEnterpriseId() == null) ? java.util.List.of() : state.entrustedProjection().stream()
                        .map(DccRegistrationCertificateSnapshotEntrustedDO::getEnterpriseId).toList(),
                state.version().getRemark(), state.snapshot().getFactsJson(),
                state.entrustedProjection().stream().anyMatch(row -> row.getEnterpriseId() == null)
                    ? state.entrustedProjection().stream().map(DccRegistrationCertificateSnapshotEntrustedDO::getEnterpriseNameSnapshot).toList() : null);
    }

    private static void requireSingle(int affected) {
        if (affected != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
    }
}
