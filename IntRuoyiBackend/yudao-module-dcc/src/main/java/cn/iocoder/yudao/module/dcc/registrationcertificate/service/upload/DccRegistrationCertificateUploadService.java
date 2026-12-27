package cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftData;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandMutex;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.enums.MdmEnterpriseTypeEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_KEY_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_TENANT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_STATUS_INVALID;

@Service
public class DccRegistrationCertificateUploadService {
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator prerequisiteValidator;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper handlingProjectMapper;



    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;

    private static final String REQUEST_TYPE_UPLOAD_CERTIFICATE = "UPLOAD_CERTIFICATE";
    private static final String REQUEST_OPERATION_UPLOAD_CERTIFICATE = "UPLOAD_CERTIFICATE";
    private static final String STATUS_SUBMITTED = "SUBMITTED";
    private static final String STATUS_APPROVED = "APPROVED";
    private static final String STATUS_REJECTED = "REJECTED";
    private static final String FILE_OWNER_VERSION = "VERSION";
    private static final String FILE_KIND_REGISTRATION_CERTIFICATE = "REGISTRATION_CERTIFICATE";
    private static final String LISTING_SCREENSHOT = "FDA_LISTING_SCREENSHOT";
    private static final String FILE_STATUS_STAGED = "STAGED";
    private static final String FILE_STATUS_BOUND = "BOUND";
    private static final String REQUEST_FILE_STATUS_REQUESTED = "REQUESTED";
    private static final String REQUEST_FILE_STATUS_APPROVED = "APPROVED";
    private static final String REQUEST_FILE_STATUS_REJECTED = "REJECTED";
    private static final String UPLOAD_REQUEST_PURPOSE = "上传注册证，待注册部经理审批";
    private static final Set<String> OWNED_COMPANY = Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType());
    private static final Set<String> ENTRUSTED_TYPES = Set.of(
            MdmEnterpriseTypeEnum.OWNED_COMPANY.getType(), MdmEnterpriseTypeEnum.ENTRUSTED_PARTY.getType());
    private static final int OWNER_COMPANY_CANDIDATE_LIMIT = 20;
    private static final int ENTRUSTED_ENTERPRISE_CANDIDATE_LIMIT = 20;

    @jakarta.annotation.Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    private final DccRegistrationCertificateCommandMutex commandMutex;
    private final DccRegistrationCertificateCommandService commandService;
    private final DccRegistrationCertificateAccessRequestMapper requestMapper;
    private final DccRegistrationCertificateAccessRequestFileMapper requestFileMapper;
    private final DccRegistrationCertificateFileMapper fileMapper;
    private final DccRegistrationCertificateSnapshotMapper snapshotMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService;
    private final FileService fileService;
    private final DccProjectCodeService projectCodeService;
    private final MdmEnterpriseApi enterpriseApi;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;

    public DccRegistrationCertificateUploadService(
            DccRegistrationCertificateCommandMutex commandMutex,
            DccRegistrationCertificateCommandService commandService,
            DccRegistrationCertificateAccessRequestMapper requestMapper,
            DccRegistrationCertificateAccessRequestFileMapper requestFileMapper,
            DccRegistrationCertificateFileMapper fileMapper,
            DccRegistrationCertificateSnapshotMapper snapshotMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService,
            FileService fileService,
            DccProjectCodeService projectCodeService,
            MdmEnterpriseApi enterpriseApi,
            DccRegistrationCertificateBusinessClock businessClock,
            DccRegistrationCertificateBusinessEventNotifier businessEventNotifier) {
        this.commandMutex = require(commandMutex, "commandMutex");
        this.commandService = require(commandService, "commandService");
        this.requestMapper = require(requestMapper, "requestMapper");
        this.requestFileMapper = require(requestFileMapper, "requestFileMapper");
        this.fileMapper = require(fileMapper, "fileMapper");
        this.snapshotMapper = require(snapshotMapper, "snapshotMapper");
        this.versionMapper = require(versionMapper, "versionMapper");
        this.projectCodeFileAssociationService = require(projectCodeFileAssociationService, "projectCodeFileAssociationService");
        this.fileService = require(fileService, "fileService");
        this.projectCodeService = require(projectCodeService, "projectCodeService");
        this.enterpriseApi = require(enterpriseApi, "enterpriseApi");
        this.businessClock = require(businessClock, "businessClock");
        this.businessEventNotifier = require(businessEventNotifier, "businessEventNotifier");
    }

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService entrustedNames;
    public List<MdmEnterpriseRespDTO> listEntrustedEnterprises(Long tenantId, String keyword) {
        if (tenantId == null || tenantId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        List<MdmEnterpriseRespDTO> enterprises = enterpriseApi.listEnabledEnterprises(
                ENTRUSTED_TYPES, normalizeText(keyword), ENTRUSTED_ENTERPRISE_CANDIDATE_LIMIT);
        if (enterprises == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        for (MdmEnterpriseRespDTO enterprise : enterprises) {
            if (enterprise == null || enterprise.getId() == null || enterprise.getId() <= 0
                    || !Objects.equals(tenantId, enterprise.getTenantId())
                    || isBlank(enterprise.getName())
                    || !ENTRUSTED_TYPES.contains(enterprise.getType())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
            }
        }
        return List.copyOf(enterprises);
    }

    public List<MdmEnterpriseRespDTO> listOwnerCompanies(Long tenantId, Long actorId, String keyword) {
        if (tenantId == null || tenantId <= 0 || actorId == null || actorId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        List<MdmEnterpriseRespDTO> enterprises = enterpriseApi.listEnabledEnterprises(
                OWNED_COMPANY, normalizeText(keyword), OWNER_COMPANY_CANDIDATE_LIMIT);
        if (enterprises == null || enterprises.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        for (MdmEnterpriseRespDTO enterprise : enterprises) {
            if (enterprise == null || enterprise.getId() == null || enterprise.getId() <= 0
                    || !Objects.equals(tenantId, enterprise.getTenantId())
                    || isBlank(enterprise.getName())
                    || !OWNED_COMPANY.contains(enterprise.getType())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
            }
        }
        return enterprises.stream()
                .sorted(Comparator.comparing(MdmEnterpriseRespDTO::getId))
                .toList();
    }

    public DccRegistrationCertificateProjectProduct
            getProjectProduct(Long tenantId, Long actorId, Long projectCodeId) {
        return prerequisiteValidator.resolveProjectProduct(requireProjectCode(tenantId, actorId, projectCodeId, true));
    }

    public DccRegistrationCertificateProjectProduct getProjectProductIfBound(Long tenantId, Long actorId, Long projectCodeId) {
        return prerequisiteValidator.resolveProjectProductIfBound(requireProjectCode(tenantId, actorId, projectCodeId, true));
    }

    public List<java.util.Map<String,Object>> selectedProjectCandidates(
            Long tenantId, Long actorId, List<Long> ids) {
        if (ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(java.util.Objects::isNull)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请选择1至100个有效项目");
        }
        return ids.stream().distinct().map(id -> {
            var project = requireProjectCode(tenantId, actorId, id, false);
            java.util.Map<String,Object> row = new java.util.LinkedHashMap<>();
            row.put("id", project.getId());
            row.put("projectCode", project.getProjectCode());
            row.put("projectName", project.getProjectName());
            return row;
        }).toList();
    }
    /** Only committed requests belonging to this tenant and applicant are receipts. */
    public String findUploadReceipt(Long tenantId, Long actorId, String key) {
        var request = requestMapper.selectByTenantAndRequestKey(tenantId, key);
        if (request == null || actorId == null || !actorId.equals(request.getRequesterUserId())
                || !REQUEST_TYPE_UPLOAD_CERTIFICATE.equals(request.getRequestType())) {
            return null;
        }
        return request.getId().toString();
    }

    public Long rejectedCertificateId(Long tenantId, Long actorId, Long sourceRequestId) {
        return sourceRequestId == null ? null : requireRejectedSource(tenantId,actorId,sourceRequestId).getCertificateId();
    }


    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateUploadSubmitResult submitUploadForApproval(
            Long tenantId, Long actorId, String idempotencyKey, String requestTraceId,
            DccRegistrationCertificateUploadCommand command) {
        validateEventInput(tenantId, actorId, idempotencyKey, requestTraceId);
        String normalizedKey = normalizeText(idempotencyKey);
        return commandMutex.execute(tenantId + ":" + normalizedKey, () -> submitInternal(
                tenantId, actorId, normalizedKey, requestTraceId, command));
    }

    @Transactional(rollbackFor = Exception.class)
    public void approveUploadRequest(
            Long tenantId, Long approverId, Long requestId, String approvalKey) {
        DccRegistrationCertificateAccessRequestDO request = requireUploadRequest(tenantId, requestId);
        UploadRequestDetail detail = parseUploadRequestDetail(request);
        DccRegistrationCertificateAccessRequestFileDO requestFile = primaryRequestFile(request, detail);
        Long fileId = requestFile == null ? null : requestFile.getBusinessFileId();
        commandService.formalizeApprovedUpload(tenantId, approverId, requireRequesterUserId(request),
                approvalKey, approvalKey, request.getCertificateId(), detail.draftRowVersion(),
                detail.draftSnapshotRevision(), fileId);
        DccRegistrationCertificateVersionDO version;
        if (requestFile == null) {
            version = requireVersion(tenantId, request.getCertificateId(), "CURRENT", "PENDING_EFFECTIVE");
            if (!DccRegistrationCertificateFacts.parse(detail.factsJson()).isFiling()) {
                bindAdditionalFiles(tenantId, approverId, version.getId(), requestId, null);
                projectCodeFileAssociationService.bindAdditionalVersionMaterials(tenantId, version.getId(), approverId);
            }
        } else {
            requestFile.setStatus(REQUEST_FILE_STATUS_APPROVED);
            requireUpdated(requestFileMapper.updateById(requestFile));
            version = requireFormalizedVersion(tenantId, request.getCertificateId(), fileId);
            bindAdditionalFiles(tenantId, approverId, version.getId(), requestId, requestFile.getId());
            projectCodeFileAssociationService.bindAdditionalVersionMaterials(tenantId, version.getId(), approverId);
            projectCodeFileAssociationService.bindVersionRegistrationFile(tenantId, version.getId(), fileId, approverId);
        }
        DccRegistrationCertificateSnapshotDO snapshot = requireVersionSnapshot(tenantId, version);
        entrustedNames.publishSnapshot(tenantId,snapshot.getId());
        var approvedFacts = DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        if (fileId == null && !approvedFacts.isFiling() && !approvedFacts.isFdaExempt()
                && !approvedFacts.allowsOptionalDomesticFiles(detail.ownerCompanyName()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        businessEventNotifier.notifyNewCertificateFormalized(
                tenantId, request.getOwnerCompanyId(), request.getCertificateId(), version.getId(),
                approverId, approvalKey, approvedFacts.displayName(snapshot.getProductName()), DccRegistrationCertificateBusinessEventNotifier.notificationNumber(snapshot.getFactsJson()),
                version.getEffectiveDate(), version.getExpiryDate(),
                cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(
                        snapshot.getFactsJson()).getCertificateType(),
                "CURRENT".equals(version.getStatus()));
        registrationHandlingTasks.recordDecision(tenantId, approverId, requestId, true, "上传审批通过，正式注册证已入库");
    }

    @Transactional(rollbackFor = Exception.class)
    public void rejectUploadRequest(
            Long tenantId, Long actorId, Long requestId, String approvalKey, String reason) {
        DccRegistrationCertificateAccessRequestDO request = requireUploadRequest(tenantId, requestId);
        for (var requestFile : requestFileMapper.selectByRequestId(tenantId, requestId)) {
            requestFile.setStatus(REQUEST_FILE_STATUS_REJECTED);
            requireUpdated(requestFileMapper.updateById(requestFile));
        }
        productBindings.releasePending(tenantId, request.getCertificateId());
        registrationHandlingTasks.recordDecision(tenantId, actorId, requestId, false, reason);
    }

    private DccRegistrationCertificateUploadSubmitResult submitInternal(
            Long tenantId, Long actorId, String idempotencyKey, String requestTraceId,
            DccRegistrationCertificateUploadCommand command) {
        List<Long> entrustedEnterpriseIds = requireUploadProductionRelation(command);
        var source = command.sourceRequestId() == null ? null : requireRejectedSource(tenantId, actorId, command.sourceRequestId());
        Long handlingTaskId = registrationHandlingTasks.resolveUploadTaskId(command.sourceRequestId(), command.handlingTaskId());
        var facts = DccRegistrationCertificateFacts.parse(command.factsJson());
        // New submissions never infer catalog bindings from selected projects.
        if (facts.getCatalogDetailIds() != null)
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("本表单不支持手动关联产品，请移除关联字段后重新提交");
        if (facts.isFiling()) {
            DccRegistrationCertificateFacts.validateFilingInput(command.factsJson());
            if (command.firstObtainedDate() != null || command.effectiveDate() != null || command.expiryDate() != null
                    || command.remark() != null || command.certificateNo() != null
                    && !Objects.equals(trim(command.certificateNo()), trim(facts.getCertificateNo())))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("备案凭证字段与证载信息不一致");
            if (command.file() != null || !command.additionalPrimaryFiles().isEmpty()
                    || command.retainedFileIds() != null && !command.retainedFileIds().isEmpty()
                    || command.attachments() != null && !command.attachments().isEmpty()
                    || command.productDescriptionFiles() != null && !command.productDescriptionFiles().isEmpty())
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        var retained = retainedFiles(tenantId, source, command.retainedFileIds());
        if (facts.isFdaExempt()) {
            if (command.file() != null || !command.additionalPrimaryFiles().isEmpty()
                    || !command.fdaSummaryFiles().isEmpty() || !command.fdaLabelingFiles().isEmpty()
                    || !command.fdaOtherFiles().isEmpty() || command.productDescriptionFiles() != null && !command.productDescriptionFiles().isEmpty()
                    || retained.stream().anyMatch(file -> !LISTING_SCREENSHOT.equals(file.getFileKind())))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("FDA豁免仅可上传列名截图");
        } else if (!command.fdaListingFiles().isEmpty() || retained.stream().anyMatch(file -> LISTING_SCREENSHOT.equals(file.getFileKind()))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        var retainedPrimary = retained.stream().filter(f -> FILE_KIND_REGISTRATION_CERTIFICATE.equals(f.getFileKind())).findFirst().orElse(null);
        UploadFile uploadFile = command.file() != null ? requireUploadFile(command.file()) : retainedPrimary == null ? null
                : new UploadFile(retainedPrimary.getOriginalName(), retainedPrimary.getMimeType(), retainedPrimary.getFileSize(), null, retainedPrimary.getSha256());
        facts.validateCreation();
        MdmEnterpriseRespDTO ownerCompany = resolveOwnerCompany(tenantId, actorId, command.companyId());
        Long ownerCompanyId = ownerCompany.getId();
        boolean optionalFiles = facts.allowsOptionalDomesticFiles(ownerCompany.getName());
        if (!facts.isFiling() && !facts.isFdaExempt() && !optionalFiles && uploadFile == null)
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        DccProjectCodeDO projectCode = requireProjectCode(tenantId, actorId, command.projectCodeId(), handlingTaskId != null);
        Long projectCodeId = projectCode == null ? null : projectCode.getId();
        String productName = "DOMESTIC".equals(facts.getCertificateType()) ? requireProductName(command.productName())
                : Objects.toString(command.productName(), "").strip();
        if (!Objects.equals(facts.getClassification(), command.classification())) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("提交的产品分类与注册证信息不一致");
        }
        if (!facts.isFda() && !facts.isFiling() && (facts.getCertificateStatus() == null
                || java.util.Set.of("VALID", "EXPIRED").contains(facts.getCertificateStatus()))) {
            facts.setCertificateStatus(facts.isExpired(businessClock.businessDate()) ? "EXPIRED" : "VALID");
        }
        if ("CE".equals(facts.getCertificateType())) {
            var records = facts.getCeCertificates();
            facts.setCertificateNo(records == null || records.isEmpty() ? null : records.get(records.size() - 1).getCertificateNo());
        }
        Long productMasterId = null;
        var selected = facts.getProjectCodeIds() == null ? List.<Long>of() : facts.getProjectCodeIds();
        if (selected.isEmpty() || command.projectCodeId() == null)
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请选择系统项目代码");
        if (selected.size() > 100 || selected.size() != new java.util.HashSet<>(selected).size())
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请选择不重复的系统项目代码，最多100个");
        List<String> projectCodes = new java.util.ArrayList<>();
        for (Long id : selected) {
            if (id == null) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("系统项目代码不能为空");
            projectCodes.add(requireProjectCode(tenantId, actorId, id, handlingTaskId != null).getProjectCode());
        }
        if (!Objects.equals(selected.isEmpty() ? null : selected.get(0), projectCodeId))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("系统项目代码与所选项目不一致");
        facts.setProjectProduct(null);
        facts.setProjectProducts(List.of());
        boolean hasCeClassifiedFiles = !command.ceProductListProofFiles().isEmpty() || !command.ceProductProofFiles().isEmpty() || !command.ceDocFiles().isEmpty()
                || !command.ceIfuFiles().isEmpty() || !command.ceOtherFiles().isEmpty();
        if (!"CE".equals(facts.getCertificateType()) && hasCeClassifiedFiles) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        if ("CE".equals(facts.getCertificateType()) && command.attachments() != null && !command.attachments().isEmpty())
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        if (facts.isFda() && command.attachments() != null && !command.attachments().isEmpty())
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        List<UploadFile> attachments = command.attachments() == null ? List.of() : command.attachments().stream().map(DccRegistrationCertificateUploadService::requireUploadFile).toList();
        List<UploadFile> descriptions = command.productDescriptionFiles() == null ? List.of() : command.productDescriptionFiles().stream().map(DccRegistrationCertificateUploadService::requireUploadFile).toList();
        List<UploadFile> fdaSummary = command.fdaSummaryFiles().stream().map(DccRegistrationCertificateUploadService::requireUploadFile).toList();
        List<UploadFile> fdaLabeling = command.fdaLabelingFiles().stream().map(DccRegistrationCertificateUploadService::requireUploadFile).toList();
        List<UploadFile> fdaOther = command.fdaOtherFiles().stream().map(DccRegistrationCertificateUploadService::requireUploadFile).toList();
        if ("DOMESTIC".equals(facts.getCertificateType()) && !facts.isFiling()) {
            if (!optionalFiles) {
                requireDomesticCategory(command.domesticModelFiles(), retained, "DOMESTIC_MODEL_SPECIFICATION", "型号规格表");
                requireDomesticCategory(command.domesticTechnicalFiles(), retained, "DOMESTIC_TECHNICAL_REQUIREMENTS", "技术要求");
                requireDomesticCategory(command.domesticInstructionFiles(), retained, "DOMESTIC_INSTRUCTIONS", "说明书");
                requireDomesticCategory(command.domesticOtherFiles(), retained, "DOMESTIC_OTHER_FILE", "其他");
            }
        } else if (!command.domesticModelFiles().isEmpty() || !command.domesticTechnicalFiles().isEmpty()
                || !command.domesticInstructionFiles().isEmpty() || !command.domesticOtherFiles().isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        if (!facts.is510k() && !command.fdaIndicationsFiles().isEmpty())
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        if (facts.is510k() && !command.fdaLabelingFiles().isEmpty())
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "510(k)的Labeling不能替代Indications for Use，请使用指定材料分类");
        if (facts.is510k() && command.fdaIndicationsFiles().isEmpty()
                && retained.stream().noneMatch(f -> "FDA_INDICATIONS_FOR_USE".equals(f.getFileKind())))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请上传Indications for Use");
        if (facts.isFda() && !facts.isFdaExempt()) {
            if (fdaSummary.isEmpty() && retained.stream().noneMatch(f -> "FDA_PRODUCT_DESCRIPTION_SUMMARY".equals(f.getFileKind())))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(facts.is510k() ? "请上传510(k) Summary" : "FDA产品描述文件缺少Summary");
            if (!facts.is510k() && fdaLabeling.isEmpty() && retained.stream().noneMatch(f -> "FDA_PRODUCT_DESCRIPTION_LABELING".equals(f.getFileKind())))
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("FDA产品描述文件缺少Labeling");
            if (!descriptions.isEmpty()) throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请按Summary、Labeling或其他文件分类上传FDA产品描述文件");
        } else if (!fdaSummary.isEmpty() || !fdaLabeling.isEmpty() || !fdaOther.isEmpty() || !descriptions.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        }
        String payloadHash = submitPayloadHash(
                command, ownerCompany, productMasterId, projectCodeId, entrustedEnterpriseIds, uploadFile);

        DccRegistrationCertificateAccessRequestDO existing =
                requestMapper.selectByTenantAndRequestKey(tenantId, idempotencyKey);
        if (existing != null) {
            return replaySubmit(existing, payloadHash, actorId);
        }

        DccRegistrationCertificateDraftData draft = new DccRegistrationCertificateDraftData(
                ownerCompanyId, productMasterId, productName, projectCodeId,
                facts.getFirstObtainedDate(), trim(facts.getCertificateNo()),
                facts.getApprovalDate(), facts.getEffectiveDate(), facts.getExpiryDate(), trim(facts.getClassification()),
                null, null, null, null, null, null, null,
                command.entrustedProduction(), command.selfProduction(), entrustedEnterpriseIds, trim(facts.getRemark()), facts.toJson(), command.entrustedEnterpriseNames());
        Long certificateId;
        int rowVersion = 1, snapshotRevision = 1;
        if (source == null) {
            certificateId = commandService.createDraft(tenantId, actorId, idempotencyKey, requestTraceId, draft);
        } else {
            var oldDetail = parseUploadRequestDetail(source);
            if (!retained.isEmpty()) {
                // 主文件分类相同不能证明材料通用，重提时按原申请记录的证件和 FDA 路径校验。
                if (isBlank(oldDetail.factsJson())) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
                var original = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                        .parse(oldDetail.factsJson());
                if (!Objects.equals(original.getCertificateType(), facts.getCertificateType())
                        || (facts.isFda() && !(original.is510k() && facts.is510k())
                        && !Objects.equals(original.getSubmissionType(), facts.getSubmissionType()))) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
                }
            }
            certificateId = source.getCertificateId();
            commandService.updateDraft(tenantId, actorId, idempotencyKey, requestTraceId, certificateId,
                    oldDetail.draftRowVersion(), oldDetail.draftSnapshotRevision(), draft);
            rowVersion = oldDetail.draftRowVersion() + 1;
            snapshotRevision = oldDetail.draftSnapshotRevision() + 1;
        }
        DccRegistrationCertificateVersionDO draftVersion = requireVersion(tenantId, certificateId, "DRAFT");

        DccRegistrationCertificateFileDO businessFile;
        if (command.file() == null) {
            businessFile = retainedPrimary;
        } else {
        Long infraFileId = fileService.createFileAndReturnId(uploadFile.content(), uploadFile.originalName(),
                "dcc/registration-certificate/upload/" + certificateId, uploadFile.mimeType());
        businessFile = DccRegistrationCertificateFileDO.builder()
                .ownerType(FILE_OWNER_VERSION)
                .ownerId(draftVersion.getId())
                .fileKind(FILE_KIND_REGISTRATION_CERTIFICATE)
                .infraFileId(infraFileId)
                .originalName(uploadFile.originalName())
                .mimeType(uploadFile.mimeType())
                .fileSize(uploadFile.fileSize())
                .sha256(uploadFile.sha256())
                .status(FILE_STATUS_STAGED)
                .build();
        businessFile.setTenantId(tenantId);
        requireUpdated(fileMapper.insert(businessFile));

        }
        Map<String,Object> frozenDetail = submitDetail(payloadHash, ownerCompanyId, ownerCompany.getName(), productName,
                productMasterId, projectCodeId, facts.getCertificateNo(), facts.getClassification());
        frozenDetail.put("projectCodes", projectCodes);
        frozenDetail.put("draftRowVersion", rowVersion);
        frozenDetail.put("draftSnapshotRevision", snapshotRevision);
        if (facts.isFiling() || Boolean.TRUE.equals(command.entrustedProduction())) {
            // Freeze the names as submitted, including rejected applications whose draft may later change.
            var snapshot = requireVersionSnapshot(tenantId, draftVersion);
            Map<String, Object> frozenDraft = new LinkedHashMap<>(JsonUtils.parseObject(JsonUtils.toJsonString(draft), Map.class));
            frozenDraft.put("entrustedEnterprisesJson", snapshot.getEntrustedEnterprisesJson());
            frozenDetail.put("draft", frozenDraft);
        } else {
            frozenDetail.put("draft", draft);
        }
        frozenDetail.put("factsJson", facts.toJson());
        frozenDetail.put("sourceRequestId", command.sourceRequestId());
        frozenDetail.put("handlingTaskId", handlingTaskId);

        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .ownerCompanyId(ownerCompanyId)
                .certificateId(certificateId)
                .requesterUserId(actorId)
                .requestType(REQUEST_TYPE_UPLOAD_CERTIFICATE)
                .requestKey(idempotencyKey)
                .purpose(facts.isFiling() ? "新建备案凭证，待注册部经理审批" : UPLOAD_REQUEST_PURPOSE)
                .projectCodeId(projectCodeId)
                .status(STATUS_SUBMITTED)
                .requestedAt(businessClock.now())
                .detailJson(JsonUtils.toJsonString(frozenDetail))
                .build();
        request.setTenantId(tenantId);
        requireUpdated(requestMapper.insert(request));

        if (businessFile != null) {
            DccRegistrationCertificateAccessRequestFileDO requestFile = DccRegistrationCertificateAccessRequestFileDO.builder()
                    .requestId(request.getId())
                    .businessFileId(businessFile.getId())
                    .fileKind(FILE_KIND_REGISTRATION_CERTIFICATE)
                    .downloadRequested(false)
                    .status(REQUEST_FILE_STATUS_REQUESTED)
                    .detailJson(JsonUtils.toJsonString(Map.of("payloadHash", payloadHash)))
                    .build();
            requestFile.setTenantId(tenantId);
            requireUpdated(requestFileMapper.insert(requestFile));
        }
        for (var retainedFile : retained) {
            if (businessFile != null && Objects.equals(retainedFile.getId(), businessFile.getId())) continue;
            var linked = DccRegistrationCertificateAccessRequestFileDO.builder().requestId(request.getId())
                    .businessFileId(retainedFile.getId()).fileKind(retainedFile.getFileKind()).downloadRequested(false)
                    .status(REQUEST_FILE_STATUS_REQUESTED).detailJson(JsonUtils.toJsonString(Map.of("payloadHash", payloadHash, "additional", true))).build();
            linked.setTenantId(tenantId); requireUpdated(requestFileMapper.insert(linked));
        }
        for (MultipartFile additional : command.additionalPrimaryFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(additional), FILE_KIND_REGISTRATION_CERTIFICATE, payloadHash);
        for (UploadFile attachment : attachments) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), attachment, "CERTIFICATE_ATTACHMENT", payloadHash);
        for (UploadFile description : descriptions) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), description, "FDA_PRODUCT_DESCRIPTION", payloadHash);
        for (UploadFile description : fdaSummary) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), description, "FDA_PRODUCT_DESCRIPTION_SUMMARY", payloadHash);
        for (UploadFile description : fdaLabeling) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), description, "FDA_PRODUCT_DESCRIPTION_LABELING", payloadHash);
        for (UploadFile description : fdaOther) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), description, "FDA_PRODUCT_DESCRIPTION_OTHER", payloadHash);
        for (MultipartFile material : command.domesticModelFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "DOMESTIC_MODEL_SPECIFICATION", payloadHash);
        for (MultipartFile material : command.domesticTechnicalFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "DOMESTIC_TECHNICAL_REQUIREMENTS", payloadHash);
        for (MultipartFile material : command.domesticInstructionFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "DOMESTIC_INSTRUCTIONS", payloadHash);
        for (MultipartFile material : command.domesticOtherFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "DOMESTIC_OTHER_FILE", payloadHash);
        for (MultipartFile material : command.fdaListingFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), LISTING_SCREENSHOT, payloadHash);
        for (MultipartFile material : command.fdaIndicationsFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "FDA_INDICATIONS_FOR_USE", payloadHash);
        for (MultipartFile material : command.ceProductProofFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "CE_PRODUCT_PROOF_LETTER", payloadHash);
        for (MultipartFile material : command.ceProductListProofFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "CE_PRODUCT_LIST_PROOF", payloadHash);
        for (MultipartFile material : command.ceDocFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "CE_DOC", payloadHash);
        for (MultipartFile material : command.ceIfuFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "CE_IFU", payloadHash);
        for (MultipartFile material : command.ceOtherFiles()) insertAdditionalFile(tenantId, draftVersion.getId(), request.getId(), requireUploadFile(material), "CE_OTHER_FILE", payloadHash);
        registrationHandlingTasks.bindRequest(tenantId, actorId, projectCodeId, certificateId, request.getId(), "UPLOAD", handlingTaskId);
        return new DccRegistrationCertificateUploadSubmitResult(request.getId(), certificateId, businessFile == null ? null : businessFile.getId());
    }

    public List<Map<String,Object>> listMyRequests(Long tenantId, Long actorId) {
        return jdbcTemplate.queryForList("""
                SELECT id, certificate_id AS certificateId, status, requested_at AS requestedAt,
                       completed_at AS completedAt, reject_reason AS rejectReason, detail_json AS detailJson
                  FROM dcc_registration_certificate_access_request
                 WHERE tenant_id=? AND requester_user_id=? AND request_type='UPLOAD_CERTIFICATE' AND deleted=0
                 ORDER BY requested_at DESC,id DESC
                """, tenantId, actorId);
    }

    public Map<String,Object> getMyRequest(Long tenantId, Long actorId, Long requestId) {
        var request = requestMapper.selectById(requestId);
        if (request == null || !Objects.equals(request.getTenantId(),tenantId)
                || !Objects.equals(request.getRequesterUserId(),actorId) || !REQUEST_TYPE_UPLOAD_CERTIFICATE.equals(request.getRequestType()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        var files = requestFileMapper.selectByRequestId(tenantId,requestId).stream().map(link -> {
            var f=fileMapper.selectById(link.getBusinessFileId());
            if(f==null || !Objects.equals(f.getTenantId(),tenantId)) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            Map<String,Object> info=new LinkedHashMap<>(); info.put("id",f.getId());info.put("fileKind",f.getFileKind());info.put("originalName",f.getOriginalName());info.put("status",link.getStatus());
            return info;
        }).toList();
        Map<String,Object> result=new LinkedHashMap<>();result.put("request",request);result.put("files",files);return result;
    }

    private DccRegistrationCertificateAccessRequestDO requireRejectedSource(Long tenantId,Long actorId,Long requestId) {
        var source=requireUploadRequest(tenantId,requestId);
        if(!STATUS_REJECTED.equals(source.getStatus()) || !Objects.equals(source.getRequesterUserId(),actorId))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        Integer later = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM dcc_registration_certificate_access_request
                 WHERE tenant_id=? AND certificate_id=? AND request_type='UPLOAD_CERTIFICATE' AND id>? AND deleted=0
                """,Integer.class,tenantId,source.getCertificateId(),requestId);
        if(later==null || later>0) throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        return source;
    }

    private List<DccRegistrationCertificateFileDO> retainedFiles(Long tenantId,DccRegistrationCertificateAccessRequestDO source,List<Long> ids) {
        if(ids==null || ids.isEmpty()) return List.of();
        if(source==null || new LinkedHashSet<>(ids).size()!=ids.size()) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
        var links=requestFileMapper.selectByRequestId(tenantId,source.getId());
        return ids.stream().map(id -> {
            if(links.stream().noneMatch(link -> Objects.equals(link.getBusinessFileId(),id))) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            var file=fileMapper.selectById(id);
            if(file==null || !Objects.equals(file.getTenantId(),tenantId) || !FILE_STATUS_STAGED.equals(file.getStatus())) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            var infra = fileService.getFile(file.getInfraFileId());
            if (infra == null) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            byte[] content;
            try {
                content = fileService.getFileContent(infra.getConfigId(), infra.getPath());
            } catch (Exception exception) {
                throw new IllegalStateException("读取原驳回申请文件失败: " + id, exception);
            }
            if (content == null || content.length != file.getFileSize() || !sha256(content).equals(file.getSha256())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            }
            cn.iocoder.yudao.module.dcc.registrationcertificate.service.file.DccRegistrationCertificateMaterialValidator.validate(file.getOriginalName(), content);
            return file;
        }).toList();
    }

    private static List<String> attachmentHashes(List<MultipartFile> files) {
        return files == null ? List.of() : files.stream().map(file -> { UploadFile checked = requireUploadFile(file); return checked.originalName() + ":" + checked.sha256(); }).toList();
    }

    private void insertAdditionalFile(Long tenantId, Long versionId, Long requestId, UploadFile upload,
                                      String kind, String payloadHash) {
        DccRegistrationCertificateMaterialValidator.validateCategory(kind, upload.originalName());
        Long infraId = fileService.createFileAndReturnId(upload.content(), upload.originalName(),
                "dcc/registration-certificate/upload/" + versionId, upload.mimeType());
        var file = DccRegistrationCertificateFileDO.builder().ownerType(FILE_OWNER_VERSION).ownerId(versionId)
                .fileKind(kind).infraFileId(infraId).originalName(upload.originalName()).mimeType(upload.mimeType())
                .fileSize(upload.fileSize()).sha256(upload.sha256()).status(FILE_STATUS_STAGED).build();
        file.setTenantId(tenantId); requireUpdated(fileMapper.insert(file));
        var requestFile = DccRegistrationCertificateAccessRequestFileDO.builder().requestId(requestId)
                .businessFileId(file.getId()).fileKind(kind).downloadRequested(false).status(REQUEST_FILE_STATUS_REQUESTED)
                .detailJson(JsonUtils.toJsonString(Map.of("payloadHash", payloadHash, "additional", true))).build();
        requestFile.setTenantId(tenantId); requireUpdated(requestFileMapper.insert(requestFile));
    }

    private void bindAdditionalFiles(Long tenantId, Long actorId, Long versionId, Long requestId, Long primaryRequestFileId) {
        for (var requestFile : requestFileMapper.selectByRequestId(tenantId, requestId)) {
            if (Objects.equals(requestFile.getId(), primaryRequestFileId)) continue;
            var file = fileMapper.selectById(requestFile.getBusinessFileId());
            if (file == null || !Objects.equals(file.getFileKind(), requestFile.getFileKind())
                    || !Objects.equals(tenantId, file.getTenantId()) || !Objects.equals(versionId, file.getOwnerId())
                    || !FILE_OWNER_VERSION.equals(file.getOwnerType()) || !FILE_STATUS_STAGED.equals(file.getStatus()))
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            file.setStatus(FILE_STATUS_BOUND); file.setBoundAt(businessClock.now()); file.setBoundBy(actorId);
            requireUpdated(fileMapper.updateById(file));
            requestFile.setStatus(REQUEST_FILE_STATUS_APPROVED); requireUpdated(requestFileMapper.updateById(requestFile));
        }
    }

    private DccRegistrationCertificateUploadSubmitResult replaySubmit(
            DccRegistrationCertificateAccessRequestDO request, String payloadHash, Long actorId) {
        if (!Objects.equals(actorId, request.getRequesterUserId())
                || !REQUEST_TYPE_UPLOAD_CERTIFICATE.equals(request.getRequestType())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        UploadRequestDetail detail = parseUploadRequestDetail(request);
        if (!Objects.equals(payloadHash, detail.payloadHash())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        DccRegistrationCertificateAccessRequestFileDO requestFile = primaryRequestFile(request, detail);
        return new DccRegistrationCertificateUploadSubmitResult(
                request.getId(), request.getCertificateId(), requestFile == null ? null : requestFile.getBusinessFileId());
    }

    private DccRegistrationCertificateAccessRequestDO requireUploadRequest(Long tenantId, Long requestId) {
        if (tenantId == null || tenantId <= 0 || requestId == null || requestId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        DccRegistrationCertificateAccessRequestDO request = requestMapper.selectById(requestId);
        if (request == null || !Objects.equals(tenantId, request.getTenantId())
                || !REQUEST_TYPE_UPLOAD_CERTIFICATE.equals(request.getRequestType())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        if (!STATUS_APPROVED.equals(request.getStatus()) && !STATUS_REJECTED.equals(request.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        return request;
    }

    private Long requireRequesterUserId(DccRegistrationCertificateAccessRequestDO request) {
        if (request.getRequesterUserId() == null || request.getRequesterUserId() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        return request.getRequesterUserId();
    }

    private DccRegistrationCertificateAccessRequestFileDO primaryRequestFile(
            DccRegistrationCertificateAccessRequestDO request, UploadRequestDetail detail) {
        if (!isBlank(detail.factsJson())) {
            var facts = DccRegistrationCertificateFacts.parse(detail.factsJson());
            if (facts.isFiling() || facts.isFdaExempt()) {
                var rows = requestFileMapper.selectByRequestId(request.getTenantId(), request.getId());
                if (rows.isEmpty()) return null;
                if (facts.isFiling()) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
                if (rows.stream().allMatch(row -> LISTING_SCREENSHOT.equals(row.getFileKind()))) return null;
                // Pre-existing applications with an approval letter retain the original primary-file path.
                if (rows.stream().anyMatch(row -> LISTING_SCREENSHOT.equals(row.getFileKind())))
                    throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_CONFLICT);
            }
        }
        List<DccRegistrationCertificateAccessRequestFileDO> requestFiles =
                requestFileMapper.selectByRequestId(request.getTenantId(), request.getId());
        requestFiles = requestFiles == null ? List.of() : requestFiles.stream()
                .filter(file -> FILE_KIND_REGISTRATION_CERTIFICATE.equals(file.getFileKind())
                        && (isBlank(file.getDetailJson()) || !Boolean.TRUE.equals(JsonUtils.parseObject(file.getDetailJson(), Map.class).get("additional")))).toList();
        if (requestFiles.isEmpty() && !isBlank(detail.factsJson())
                && DccRegistrationCertificateFacts.parse(detail.factsJson()).allowsOptionalDomesticFiles(detail.ownerCompanyName())) {
            return null;
        }
        if (requestFiles.size() != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        return requestFiles.get(0);
    }

    private UploadRequestDetail parseUploadRequestDetail(DccRegistrationCertificateAccessRequestDO request) {
        Map<?, ?> parsed = isBlank(request.getDetailJson())
                ? Map.of() : JsonUtils.parseObject(request.getDetailJson(), Map.class);
        if (parsed == null || !REQUEST_OPERATION_UPLOAD_CERTIFICATE.equals(String.valueOf(parsed.get("operation")))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        Integer draftRowVersion = asInteger(parsed.get("draftRowVersion"));
        Integer draftSnapshotRevision = asInteger(parsed.get("draftSnapshotRevision"));
        if (draftRowVersion == null || draftRowVersion <= 0
                || draftSnapshotRevision == null || draftSnapshotRevision <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        String payloadHash = String.valueOf(parsed.get("payloadHash"));
        if (isBlank(payloadHash)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        return new UploadRequestDetail(payloadHash, draftRowVersion, draftSnapshotRevision,
                parsed.get("factsJson") instanceof String factsJson ? factsJson : null,
                parsed.get("ownerCompanyName") instanceof String name ? name : null);
    }

    public void validateDraftScope(Long tenantId, Long actorId, Long companyId, List<Long> projectIds, Long taskId) {
        if (companyId != null) {
            prerequisiteValidator.validateCompanyScope(actorId, companyId);
            resolveOwnerCompany(tenantId, actorId, companyId);
        }
        if (projectIds == null || projectIds.size() > 100 || projectIds.stream().anyMatch(Objects::isNull)
                || new LinkedHashSet<>(projectIds).size() != projectIds.size())
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("草稿关联项目无效");
        for (Long projectId : projectIds) requireProjectCode(tenantId, actorId, projectId, taskId != null);
        if (taskId != null && (projectIds.isEmpty() || !registrationHandlingTasks.authorizesProjectUpload(actorId, projectIds.get(0))
                || !Integer.valueOf(1).equals(jdbcTemplate.queryForObject("""
                     SELECT COUNT(*) FROM dcc_registration_handling_task WHERE tenant_id=? AND id=?
                       AND project_code_id=? AND assigned_user_id=? AND task_kind='UPLOAD' AND status='OPEN'
                     """, Integer.class, tenantId, taskId, projectIds.get(0), actorId))))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("办理任务与草稿项目或办理人不一致");
    }

    private MdmEnterpriseRespDTO resolveOwnerCompany(Long tenantId, Long actorId, Long companyId) {
        if (companyId == null || companyId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        List<MdmEnterpriseRespDTO> enterprises;
        try {
            enterprises = enterpriseApi.getEnabledEnterprises(List.of(companyId), OWNED_COMPANY);
        } catch (ServiceException exception) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        if (enterprises == null || enterprises.size() != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        MdmEnterpriseRespDTO enterprise = enterprises.get(0);
        if (enterprise == null || !Objects.equals(tenantId, enterprise.getTenantId())
                || !Objects.equals(companyId, enterprise.getId())
                || isBlank(enterprise.getName())
                || !OWNED_COMPANY.contains(enterprise.getType())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        return enterprise;
    }

    private DccProjectCodeDO requireProjectCode(Long tenantId, Long actorId, Long projectCodeId, boolean allowTaskAccess) {
        if (projectCodeId == null) {
            return null;
        }
        if (projectCodeId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        DccProjectCodeDO projectCode = allowTaskAccess && registrationHandlingTasks.authorizesProjectUpload(actorId, projectCodeId)
                ? handlingProjectMapper.selectById(projectCodeId) : projectCodeService.getProjectCode(actorId, projectCodeId);
        if (projectCode == null || projectCode.isLibrary() || !Objects.equals(projectCode.getId(), projectCodeId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        if (!Objects.equals(tenantId, projectCode.getTenantId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH);
        }
        if (!DccProjectCodeStatusConstants.ENABLE.equals(projectCode.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED);
        }
        if (projectCode.getProjectCode() == null || projectCode.getProjectCode().isBlank()) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请选择系统项目代码");
        }
        return projectCode;
    }

    private String requireProductName(String productName) {
        String normalizedProductName = trim(productName);
        if (isBlank(normalizedProductName)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCT_REQUIRED);
        }
        return normalizedProductName;
    }

    private DccRegistrationCertificateVersionDO requireVersion(Long tenantId, Long certificateId, String... statuses) {
        List<DccRegistrationCertificateVersionDO> versions = versionMapper.selectList(
                new LambdaQueryWrapperX<DccRegistrationCertificateVersionDO>()
                        .eq(DccRegistrationCertificateVersionDO::getTenantId, tenantId)
                        .eq(DccRegistrationCertificateVersionDO::getCertificateId, certificateId)
                        .in(DccRegistrationCertificateVersionDO::getStatus, List.of(statuses)));
        if (versions == null || versions.size() != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        return versions.get(0);
    }

    private DccRegistrationCertificateVersionDO requireFormalizedVersion(
            Long tenantId, Long certificateId, Long businessFileId) {
        DccRegistrationCertificateFileDO businessFile = fileMapper.selectById(businessFileId);
        if (businessFile == null || !Objects.equals(tenantId, businessFile.getTenantId())
                || !FILE_OWNER_VERSION.equals(businessFile.getOwnerType())
                || businessFile.getOwnerId() == null || businessFile.getOwnerId() <= 0
                || !FILE_KIND_REGISTRATION_CERTIFICATE.equals(businessFile.getFileKind())
                || !FILE_STATUS_BOUND.equals(businessFile.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(businessFile.getOwnerId());
        if (version == null || !Objects.equals(tenantId, version.getTenantId())
                || !Objects.equals(certificateId, version.getCertificateId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        return version;
    }

    private DccRegistrationCertificateSnapshotDO requireVersionSnapshot(
            Long tenantId, DccRegistrationCertificateVersionDO version) {
        List<DccRegistrationCertificateSnapshotDO> snapshots = snapshotMapper.selectListByVersionId(version.getId());
        if (snapshots == null || snapshots.size() != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        DccRegistrationCertificateSnapshotDO snapshot = snapshots.get(0);
        if (!Objects.equals(tenantId, snapshot.getTenantId())
                || !Objects.equals(version.getId(), snapshot.getVersionId())
                || isBlank(snapshot.getProductName()) && isBlank(DccRegistrationCertificateFacts.parse(snapshot.getFactsJson()).displayName(snapshot.getProductName()))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        return snapshot;
    }

    private static Map<String, Object> submitDetail(
            String payloadHash, Long ownerCompanyId, String ownerCompanyName, String productName,
            Long productMasterId, Long projectCodeId, String certificateNo, String classification) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("operation", REQUEST_OPERATION_UPLOAD_CERTIFICATE);
        detail.put("payloadHash", payloadHash);
        detail.put("draftRowVersion", 1);
        detail.put("draftSnapshotRevision", 1);
        detail.put("ownerCompanyId", ownerCompanyId);
        detail.put("ownerCompanyName", trim(ownerCompanyName));
        detail.put("productName", trim(productName));
        detail.put("certificateNo", trim(certificateNo));
        detail.put("classification", trim(classification));
        detail.put("productMasterId", productMasterId);
        detail.put("projectCodeId", projectCodeId);
        return detail;
    }

    private static void requireDomesticCategory(List<MultipartFile> files, List<DccRegistrationCertificateFileDO> retained, String kind, String label) {
        if (files.isEmpty() && retained.stream().noneMatch(f -> kind.equals(f.getFileKind())))
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("请上传" + label);
        files.forEach(DccRegistrationCertificateUploadService::requireUploadFile);
    }

    private String submitPayloadHash(
            DccRegistrationCertificateUploadCommand command, MdmEnterpriseRespDTO ownerCompany,
            Long productMasterId, Long projectCodeId, List<Long> entrustedEnterpriseIds, UploadFile uploadFile) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sourceRequestId", command.sourceRequestId());
        payload.put("handlingTaskId", command.handlingTaskId());
        payload.put("retainedFileIds", command.retainedFileIds());
        payload.put("factsJson", command.factsJson());
        payload.put("additionalPrimaryFiles", attachmentHashes(command.additionalPrimaryFiles()));
        payload.put("domesticModelFiles", attachmentHashes(command.domesticModelFiles()));
        payload.put("domesticTechnicalFiles", attachmentHashes(command.domesticTechnicalFiles()));
        payload.put("domesticInstructionFiles", attachmentHashes(command.domesticInstructionFiles()));
        payload.put("domesticOtherFiles", attachmentHashes(command.domesticOtherFiles()));
        payload.put("fdaIndicationsFiles", attachmentHashes(command.fdaIndicationsFiles()));
        if (!command.fdaListingFiles().isEmpty()) payload.put("fdaListingFiles", attachmentHashes(command.fdaListingFiles()));
        payload.put("attachments", attachmentHashes(command.attachments()));
        payload.put("productDescriptionFiles", attachmentHashes(command.productDescriptionFiles()));
        payload.put("fdaSummaryFiles", attachmentHashes(command.fdaSummaryFiles()));
        payload.put("fdaLabelingFiles", attachmentHashes(command.fdaLabelingFiles()));
        payload.put("fdaOtherFiles", attachmentHashes(command.fdaOtherFiles()));
        payload.put("ceProductProofFiles", attachmentHashes(command.ceProductProofFiles()));
        payload.put("ceProductListProofFiles", attachmentHashes(command.ceProductListProofFiles()));
        payload.put("ceDocFiles", attachmentHashes(command.ceDocFiles()));
        payload.put("ceIfuFiles", attachmentHashes(command.ceIfuFiles()));
        payload.put("ceOtherFiles", attachmentHashes(command.ceOtherFiles()));
        payload.put("ownerCompanyId", ownerCompany.getId());
        payload.put("ownerCompanyName", trim(ownerCompany.getName()));
        payload.put("productName", trim(command.productName()));
        payload.put("projectCodeId", projectCodeId);
        payload.put("productMasterId", productMasterId);
        payload.put("certificateNo", trim(command.certificateNo()));
        payload.put("firstObtainedDate", command.firstObtainedDate());
        payload.put("effectiveDate", command.effectiveDate());
        payload.put("expiryDate", command.expiryDate());
        payload.put("classification", trim(command.classification()));
        payload.put("entrustedProduction", command.entrustedProduction());
        payload.put("selfProduction", command.selfProduction());
        payload.put("entrustedEnterpriseIds", entrustedEnterpriseIds);
        payload.put("entrustedEnterpriseNames", command.entrustedEnterpriseNames());
        payload.put("remark", trim(command.remark()));
        if (uploadFile != null) {
            payload.put("fileName", uploadFile.originalName());
            payload.put("mimeType", uploadFile.mimeType());
            payload.put("fileSize", uploadFile.fileSize());
            payload.put("fileSha256", uploadFile.sha256());
        }
        return sha256Hex(JsonUtils.toJsonString(payload));
    }

    private static List<Long> requireUploadProductionRelation(DccRegistrationCertificateUploadCommand command) {
        if (command != null && cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(command.factsJson()).isFda()) return List.of();
        if (command == null || command.entrustedProduction() == null || command.selfProduction() == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        boolean entrustedProduction = Boolean.TRUE.equals(command.entrustedProduction());
        List<Long> entrustedEnterpriseIds = command.entrustedEnterpriseIds() == null
                ? List.of() : command.entrustedEnterpriseIds();
        if (entrustedEnterpriseIds.stream().anyMatch(id -> id == null || id <= 0)
                || new LinkedHashSet<>(entrustedEnterpriseIds).size() != entrustedEnterpriseIds.size()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        if (entrustedProduction && entrustedEnterpriseIds.isEmpty() && (command.entrustedEnterpriseNames() == null || command.entrustedEnterpriseNames().isEmpty())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        if (!entrustedProduction && (!entrustedEnterpriseIds.isEmpty() || command.entrustedEnterpriseNames() != null && !command.entrustedEnterpriseNames().isEmpty())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID);
        }
        return List.copyOf(entrustedEnterpriseIds);
    }

    private static UploadFile requireUploadFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_REQUIRED);
        }
        String originalName = file.getOriginalFilename();
        String mimeType = trim(file.getContentType());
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
        return new UploadFile(originalName, mimeType, file.getSize(), content, sha256(content));
    }

    private static void validateEventInput(Long tenantId, Long actorId, String idempotencyKey, String requestTraceId) {
        if (tenantId == null || tenantId <= 0 || actorId == null || actorId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
        if (isBlank(idempotencyKey) || idempotencyKey.trim().length() > 256) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_KEY_REQUIRED);
        }
        if (isBlank(requestTraceId) || requestTraceId.trim().length() > 128) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("注册证上传必须启用 SHA-256 算法", exception);
        }
    }

    private static String sha256Hex(String value) {
        return sha256(value.getBytes(StandardCharsets.UTF_8));
    }

    private static Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static void requireUpdated(int updated) {
        if (updated != 1) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
    }

    private static String normalizeText(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean matchesOwnerCompanyKeyword(MdmEnterpriseRespDTO enterprise, String keyword) {
        if (isBlank(keyword)) {
            return true;
        }
        return trim(enterprise.getName()).contains(keyword)
                || (!isBlank(enterprise.getEnterpriseCode()) && trim(enterprise.getEnterpriseCode()).contains(keyword));
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }

    private record UploadFile(String originalName, String mimeType, Long fileSize, byte[] content, String sha256) {
    }

    private record UploadRequestDetail(String payloadHash, Integer draftRowVersion, Integer draftSnapshotRevision,
                                       String factsJson, String ownerCompanyName) {
    }
}
