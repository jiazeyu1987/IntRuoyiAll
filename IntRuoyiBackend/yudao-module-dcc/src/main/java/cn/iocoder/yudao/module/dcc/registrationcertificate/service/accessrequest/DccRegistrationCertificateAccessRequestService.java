package cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_KEY_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_REQUEST_TYPE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_NOT_STAGED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FORMALIZATION_CONFLICT;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_STATUS_INVALID;

@Service
public class DccRegistrationCertificateAccessRequestService {
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;

    private static final String TYPE_VIEW_OLD_CERTIFICATE = "VIEW_OLD_CERTIFICATE";
    private static final String TYPE_DOWNLOAD_FILE = "DOWNLOAD_FILE";
    private static final String STATUS_SUBMITTED = "SUBMITTED";
    private static final String FILE_STATUS_REQUESTED = "REQUESTED";
    private static final String FILE_KIND_REGISTRATION_CERTIFICATE = "REGISTRATION_CERTIFICATE";
    private static final String FILE_KIND_CHANGE_APPROVAL = "CHANGE_APPROVAL";
    private static final String FILE_OWNER_TYPE_VERSION = "VERSION";
    private static final String FILE_OWNER_TYPE_CHANGE = "CHANGE";
    private static final String FILE_STATUS_BOUND = "BOUND";
    private static final String CHANGE_STATUS_APPLIED = "APPLIED";

    private final DccRegistrationCertificateAccessRequestMapper requestMapper;
    private final DccRegistrationCertificateAccessRequestFileMapper requestFileMapper;
    private final DccRegistrationCertificateMapper certificateMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateFileMapper fileMapper;
    private final DccProjectCodeService projectCodeService;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final JdbcTemplate jdbcTemplate;

    public DccRegistrationCertificateAccessRequestService(
            DccRegistrationCertificateAccessRequestMapper requestMapper,
            DccRegistrationCertificateAccessRequestFileMapper requestFileMapper,
            DccRegistrationCertificateMapper certificateMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateFileMapper fileMapper,
            DccProjectCodeService projectCodeService,
            DccRegistrationCertificateBusinessClock businessClock,
            JdbcTemplate jdbcTemplate) {
        this.requestMapper = require(requestMapper, "requestMapper");
        this.requestFileMapper = require(requestFileMapper, "requestFileMapper");
        this.certificateMapper = require(certificateMapper, "certificateMapper");
        this.versionMapper = require(versionMapper, "versionMapper");
        this.fileMapper = require(fileMapper, "fileMapper");
        this.projectCodeService = require(projectCodeService, "projectCodeService");
        this.businessClock = require(businessClock, "businessClock");
        this.jdbcTemplate = require(jdbcTemplate, "jdbcTemplate");
    }

    @Transactional(rollbackFor = Exception.class)
    public DccRegistrationCertificateAccessRequestResult submit(
            Long tenantId, Long actorId, String requestKey,
            DccRegistrationCertificateAccessRequestCommand command) {
        String normalizedKey = requireText(requestKey, "requestKey", REGISTRATION_CERTIFICATE_ACCESS_REQUEST_KEY_REQUIRED);
        NormalizedCommand requested = normalize(command);
        DccRegistrationCertificateDO certificate = requireCertificate(tenantId, requested.certificateId());
        requireOwnerCompany(certificate.getOwnerCompanyId());
        NormalizedCommand normalized = resolveFormalReferences(tenantId, certificate, requested);
        String payloadHash = payloadHash(normalized);
        DccRegistrationCertificateAccessRequestDO existing =
                requestMapper.selectByTenantAndRequestKey(tenantId, normalizedKey);
        if (existing != null) {
            return replay(existing, payloadHash, actorId);
        }
        if (TYPE_DOWNLOAD_FILE.equals(normalized.requestType())) {
            validateProjectCodeIfPresent(tenantId, normalized.projectCodeId(), null);
        }
        List<DccRegistrationCertificateFileDO> files = validateFiles(
                tenantId, certificate, normalized.requestType(), normalized.businessFileIds());
        LocalDateTime now = businessClock.now();
        String certificateNo = TYPE_DOWNLOAD_FILE.equals(normalized.requestType())
                ? requireCurrentCertificateNo(tenantId, certificate) : null;
        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .ownerCompanyId(certificate.getOwnerCompanyId())
                .certificateId(certificate.getId())
                .requesterUserId(actorId)
                .requestType(normalized.requestType())
                .requestKey(normalizedKey)
                .purpose(normalized.purpose())
                .projectCodeId(normalized.projectCodeId())
                .status(STATUS_SUBMITTED)
                .requestedAt(now)
                .detailJson(detailJson(payloadHash, normalized, certificateNo, resolveOwnerCompanyName(tenantId, certificate.getOwnerCompanyId()), resolveCertificateName(tenantId, certificate, files)))
                .build();
        request.setTenantId(tenantId);
        try {
            requestMapper.insert(request);
        } catch (DuplicateKeyException ex) {
            DccRegistrationCertificateAccessRequestDO duplicate =
                    requestMapper.selectByTenantAndRequestKey(tenantId, normalizedKey);
            if (duplicate != null) {
                return replay(duplicate, payloadHash, actorId);
            }
            throw ex;
        }
        for (DccRegistrationCertificateFileDO file : files) {
            DccRegistrationCertificateAccessRequestFileDO requestFile =
                    DccRegistrationCertificateAccessRequestFileDO.builder()
                            .requestId(request.getId())
                            .businessFileId(file.getId())
                            .fileKind(file.getFileKind())
                            .downloadRequested(TYPE_DOWNLOAD_FILE.equals(normalized.requestType()))
                            .status(FILE_STATUS_REQUESTED)
                            .detailJson(JsonUtils.toJsonString(Map.of("payloadHash", payloadHash)))
                            .build();
            requestFile.setTenantId(tenantId);
            requestFileMapper.insert(requestFile);
        }
        return new DccRegistrationCertificateAccessRequestResult(request.getId(), request.getCertificateId(),
                request.getOwnerCompanyId(), request.getStatus(), files.stream()
                .map(DccRegistrationCertificateFileDO::getId).toList());
    }

    private DccRegistrationCertificateAccessRequestResult replay(
            DccRegistrationCertificateAccessRequestDO existing, String payloadHash, Long actorId) {
        if (!Objects.equals(existing.getRequesterUserId(), actorId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        Map<?, ?> detail = JsonUtils.parseObject(existing.getDetailJson(), Map.class);
        if (detail == null || !Objects.equals(payloadHash, detail.get("payloadHash"))) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_CONFLICT);
        }
        List<Long> fileIds = requestFileMapper.selectByRequestId(existing.getTenantId(), existing.getId()).stream()
                .map(DccRegistrationCertificateAccessRequestFileDO::getBusinessFileId)
                .toList();
        return new DccRegistrationCertificateAccessRequestResult(existing.getId(), existing.getCertificateId(),
                existing.getOwnerCompanyId(), existing.getStatus(), fileIds);
    }

    private NormalizedCommand normalize(DccRegistrationCertificateAccessRequestCommand command) {
        if (command == null || command.certificateId() == null || command.certificateId() <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        String type = requireText(command.requestType(), "requestType",
                REGISTRATION_CERTIFICATE_ACCESS_REQUEST_TYPE_INVALID);
        if (!TYPE_VIEW_OLD_CERTIFICATE.equals(type) && !TYPE_DOWNLOAD_FILE.equals(type)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_TYPE_INVALID);
        }
        String purpose = requireText(command.purpose(), "purpose",
                REGISTRATION_CERTIFICATE_ACCESS_REQUEST_TYPE_INVALID);
        List<Long> businessFileIds = normalizeFileIds(command.businessFileIds());
        if (TYPE_DOWNLOAD_FILE.equals(type)) {
            // Project and file identities are resolved from the formal certificate facts in submit().
        } else if (!businessFileIds.isEmpty()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_REQUEST_TYPE_INVALID);
        }
        return new NormalizedCommand(command.certificateId(), type, purpose, command.projectCodeId(), businessFileIds);
    }

    private NormalizedCommand resolveFormalReferences(
            Long tenantId, DccRegistrationCertificateDO certificate,
            NormalizedCommand requested) {
        if (!TYPE_DOWNLOAD_FILE.equals(requested.requestType())) {
            return requested;
        }
        Long projectCodeId = requested.projectCodeId();
        if (projectCodeId == null) {
            projectCodeId = certificate.getProjectCodeId();
        } else if (!productBindings.containsProject(tenantId, certificate.getId(), projectCodeId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        if (projectCodeId != null && projectCodeId <= 0) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        List<Long> fileIds = requested.businessFileIds();
        if (fileIds.isEmpty()) {
            if (certificate.getCurrentVersionId() == null) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
            }
            List<DccRegistrationCertificateFileDO> candidates = fileMapper.selectList(
                    new LambdaQueryWrapperX<DccRegistrationCertificateFileDO>()
                            .eq(DccRegistrationCertificateFileDO::getTenantId, tenantId)
                            .eq(DccRegistrationCertificateFileDO::getOwnerType, FILE_OWNER_TYPE_VERSION)
                            .eq(DccRegistrationCertificateFileDO::getOwnerId, certificate.getCurrentVersionId())
                            .eq(DccRegistrationCertificateFileDO::getFileKind, FILE_KIND_REGISTRATION_CERTIFICATE)
                            .eq(DccRegistrationCertificateFileDO::getStatus, FILE_STATUS_BOUND));
            if (candidates == null || candidates.isEmpty()) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
            }
            fileIds = candidates.stream().map(DccRegistrationCertificateFileDO::getId).toList();
        }
        return new NormalizedCommand(requested.certificateId(), requested.requestType(), requested.purpose(),
                projectCodeId, fileIds);
    }

    private List<Long> normalizeFileIds(List<Long> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Long rawId : rawIds) {
            if (rawId == null || rawId <= 0 || !ids.add(rawId)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
            }
        }
        return new ArrayList<>(ids);
    }

    private DccRegistrationCertificateDO requireCertificate(Long tenantId, Long certificateId) {
        DccRegistrationCertificateDO certificate = certificateMapper.selectById(certificateId);
        if (certificate == null || !Objects.equals(certificate.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        if ("DRAFT".equals(certificate.getStatus()) || "VOIDED".equals(certificate.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        }
        return certificate;
    }

    private String resolveCertificateName(Long tenantId, DccRegistrationCertificateDO certificate,
                                          List<DccRegistrationCertificateFileDO> files) {
        if (files.isEmpty()) return null; // Old-view applications do not select files.
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        for (var file : files) {
            List<String> values = jdbcTemplate.queryForList("""
                SELECT s.product_name FROM dcc_registration_certificate_file f
                JOIN dcc_registration_certificate_version v ON v.tenant_id=f.tenant_id AND v.deleted=0
                 AND v.id=CASE f.owner_type
                   WHEN 'VERSION' THEN f.owner_id
                   WHEN 'CHANGE' THEN (SELECT c.source_version_id FROM dcc_registration_certificate_change c WHERE c.id=f.owner_id AND c.tenant_id=f.tenant_id AND c.certificate_id=? AND c.deleted=0)
                   WHEN 'SUPPORTING_DOCUMENT' THEN (SELECT sd.version_id FROM dcc_registration_certificate_supporting_document sd WHERE sd.id=f.owner_id AND sd.tenant_id=f.tenant_id AND sd.business_file_id=f.id AND sd.certificate_id=? AND sd.deleted=0)
                 END
                JOIN dcc_registration_certificate_snapshot s ON s.version_id=v.id AND s.tenant_id=v.tenant_id AND s.deleted=0
                 AND s.id=(SELECT s2.id FROM dcc_registration_certificate_snapshot s2 WHERE s2.version_id=v.id AND s2.tenant_id=v.tenant_id AND s2.deleted=0 ORDER BY s2.revision_no DESC,s2.id DESC LIMIT 1)
                WHERE f.tenant_id=? AND f.id=? AND f.deleted=0 AND v.certificate_id=?
                """, String.class, certificate.getId(), certificate.getId(), tenantId, file.getId(), certificate.getId());
            if (values.size()!=1 || isBlank(values.get(0))) throw new ServiceException(400,"申请文件关联的注册证名称缺失");
            names.add(values.get(0).trim());
        }
        return String.join("；", names);
    }

    private String resolveOwnerCompanyName(Long tenantId, Long ownerCompanyId) {
        List<String> names = jdbcTemplate.queryForList("""
                SELECT name FROM mdm_enterprise
                 WHERE tenant_id = ? AND id = ? AND type = 'OWNED_COMPANY' AND deleted = 0
                """, String.class, tenantId, ownerCompanyId);
        if (names.size() != 1 || names.get(0) == null || names.get(0).isBlank()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED);
        }
        return names.get(0);
    }

    private void requireOwnerCompany(Long ownerCompanyId) {
        if (ownerCompanyId == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_OWNER_COMPANY_REQUIRED);
        }
    }

    private String requireCurrentCertificateNo(Long tenantId, DccRegistrationCertificateDO certificate) {
        if (certificate.getCurrentVersionId() == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
        }
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(certificate.getCurrentVersionId());
        if (version == null || !Objects.equals(version.getTenantId(), tenantId)
                || !Objects.equals(version.getCertificateId(), certificate.getId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
        }
        if (isBlank(version.getCertificateNo())) {
            // Foreign certificates may have no domestic number; only their exact formal snapshot authorizes that absence.
            List<String> snapshots = jdbcTemplate.queryForList("""
                    SELECT facts_json FROM dcc_registration_certificate_snapshot
                     WHERE tenant_id = ? AND version_id = ? AND deleted = 0
                     ORDER BY revision_no DESC, id DESC LIMIT 1
                    """, String.class, tenantId, version.getId());
            if (!"CURRENT".equals(version.getStatus()) || snapshots.size() != 1) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
            }
            Map<?, ?> facts = JsonUtils.parseObject(snapshots.get(0), Map.class);
            Object type = facts == null ? null : facts.get("certificateType");
            if (!"FDA".equals(type) && !"CE".equals(type)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
            }
            return null;
        }
        return version.getCertificateNo().trim();
    }

    private void validateProjectCodeIfPresent(Long tenantId, Long projectCodeId, Long productMasterId) {
        if (projectCodeId == null) {
            return;
        }
        DccProjectCodeDO projectCode = projectCodeService.getProjectCode(projectCodeId);
        if (projectCode == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID);
        }
        if (!Objects.equals(projectCode.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH);
        }
        if (!DccProjectCodeStatusConstants.ENABLE.equals(projectCode.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_DISABLED);
        }
        if (hasConflictingProductBinding(productMasterId, projectCode.getProductMasterId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_PROJECT_CODE_PRODUCT_MISMATCH);
        }
    }

    private boolean hasConflictingProductBinding(Long certificateProductMasterId, Long projectProductMasterId) {
        return certificateProductMasterId != null && projectProductMasterId != null
                && !Objects.equals(certificateProductMasterId, projectProductMasterId);
    }

    private List<DccRegistrationCertificateFileDO> validateFiles(
            Long tenantId, DccRegistrationCertificateDO certificate, String requestType, List<Long> businessFileIds) {
        if (!TYPE_DOWNLOAD_FILE.equals(requestType)) {
            return List.of();
        }
        List<DccRegistrationCertificateFileDO> files = new ArrayList<>();
        for (Long businessFileId : businessFileIds) {
            DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
            if (file == null || !Objects.equals(file.getTenantId(), tenantId)
                    || !FILE_STATUS_BOUND.equals(file.getStatus())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED);
            }
            if (isVersionRegistrationFile(file)) {
                validateVersionFile(tenantId, certificate, file);
            } else if (isChangeApprovalFile(file)) {
                validateChangeApprovalFile(tenantId, certificate, file);
            } else if ("SUPPORTING_DOCUMENT".equals(file.getOwnerType())
                    && java.util.Set.of("RENEWAL_ACCEPTANCE_RECEIPT", "RENEWAL_SUPPLEMENT_NOTICE", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION").contains(file.getFileKind())) {
                Integer matches = jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM dcc_registration_certificate_supporting_document sd
                        JOIN dcc_registration_certificate_version v ON v.id=sd.version_id AND v.tenant_id=sd.tenant_id AND v.certificate_id=sd.certificate_id AND v.deleted=0
                        WHERE sd.tenant_id=? AND sd.id=? AND sd.business_file_id=? AND sd.certificate_id=? AND sd.document_type=? AND sd.status='EFFECTIVE' AND sd.deleted=0
                        """, Integer.class, tenantId, file.getOwnerId(), file.getId(), certificate.getId(), file.getFileKind());
                if (!Integer.valueOf(1).equals(matches)) throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
            } else {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
            }
            files.add(file);
        }
        return files;
    }

    private boolean isVersionRegistrationFile(DccRegistrationCertificateFileDO file) {
        return FILE_OWNER_TYPE_VERSION.equals(file.getOwnerType())
                && java.util.Set.of(FILE_KIND_REGISTRATION_CERTIFICATE,"CERTIFICATE_ATTACHMENT","FDA_PRODUCT_DESCRIPTION", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION", "CE_PRODUCT_PROOF_LETTER", "CE_DOC", "CE_IFU", "CE_OTHER_FILE").contains(file.getFileKind());
    }

    private boolean isChangeApprovalFile(DccRegistrationCertificateFileDO file) {
        return FILE_OWNER_TYPE_CHANGE.equals(file.getOwnerType())
                && java.util.Set.of(FILE_KIND_CHANGE_APPROVAL,"CERTIFICATE_ATTACHMENT","CHANGE_MODEL_SPECIFICATION","CHANGE_TECHNICAL_REQUIREMENTS","CHANGE_OTHER_FILE","FDA_PRODUCT_DESCRIPTION", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION", "CE_PRODUCT_PROOF_LETTER", "CE_DOC", "CE_IFU", "CE_OTHER_FILE").contains(file.getFileKind());
    }

    private void validateVersionFile(
            Long tenantId, DccRegistrationCertificateDO certificate, DccRegistrationCertificateFileDO file) {
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(file.getOwnerId());
        if (version == null || !Objects.equals(version.getTenantId(), tenantId)
                || !Objects.equals(version.getCertificateId(), certificate.getId())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
        }
    }

    private void validateChangeApprovalFile(
            Long tenantId, DccRegistrationCertificateDO certificate, DccRegistrationCertificateFileDO file) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                  FROM dcc_registration_certificate_change
                 WHERE tenant_id = ? AND id = ? AND certificate_id = ?
                   AND status = ? AND deleted = 0
                """, Long.class, tenantId, file.getOwnerId(), certificate.getId(), CHANGE_STATUS_APPLIED);
        if (!Objects.equals(count, 1L)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
        }
    }

    private String payloadHash(NormalizedCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("certificateId", command.certificateId());
        payload.put("requestType", command.requestType());
        payload.put("purpose", command.purpose());
        payload.put("projectCodeId", command.projectCodeId());
        payload.put("businessFileIds", command.businessFileIds());
        return sha256Hex(JsonUtils.toJsonString(payload));
    }

    private static String detailJson(String payloadHash, NormalizedCommand command, String certificateNo, String ownerCompanyName, String certificateName) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("ownerCompanyName", ownerCompanyName);
        detail.put("certificateName", certificateName);
        detail.put("payloadHash", payloadHash);
        detail.put("requestType", command.requestType());
        detail.put("businessFileIds", command.businessFileIds());
        if (!isBlank(certificateNo)) {
            detail.put("certificateNo", certificateNo.trim());
        }
        return JsonUtils.toJsonString(detail);
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("注册证访问申请必须启用 SHA-256 算法", ex);
        }
    }

    private static String requireText(String value, String name, cn.iocoder.yudao.framework.common.exception.ErrorCode errorCode) {
        if (value == null || value.trim().isEmpty()) {
            throw new ServiceException(errorCode);
        }
        return value.trim();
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

    private record NormalizedCommand(
            Long certificateId,
            String requestType,
            String purpose,
            Long projectCodeId,
            List<Long> businessFileIds) {
    }
}
