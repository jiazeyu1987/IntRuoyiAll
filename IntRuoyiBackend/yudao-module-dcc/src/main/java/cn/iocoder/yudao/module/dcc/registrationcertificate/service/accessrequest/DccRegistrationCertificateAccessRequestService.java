package cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateRetainedApproval;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateCorrectionOrigins;
import cn.iocoder.yudao.module.dcc.registrationcertificate.enums.DccRegistrationCertificateFileKind;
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
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest.DccRegistrationCertificateDownloadOptions.Option;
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
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_REVOKED;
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
    private static final String FILE_OWNER_TYPE_VERSION = "VERSION";
    private static final String FILE_STATUS_BOUND = "BOUND";

    @jakarta.annotation.Resource
    private DccRegistrationCertificateAccessPolicyService policy;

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
        boolean download = TYPE_DOWNLOAD_FILE.equals(requested.requestType());
        // 在任何普通查询建立事务快照前锁定主档，串行复核同证的重叠选件（包括不同幂等键）。
        DccRegistrationCertificateDO certificate = requireCertificate(tenantId, requested.certificateId(), download);
        requireOwnerCompany(certificate.getOwnerCompanyId());
        NormalizedCommand normalized = resolveFormalReferences(tenantId, certificate, requested);
        String payloadHash = payloadHash(normalized);
        DccRegistrationCertificateAccessRequestDO existing =
                requestMapper.selectByTenantAndRequestKey(tenantId, normalizedKey);
        if (existing != null) {
            return replay(existing, payloadHash, actorId);
        }
        if (download) {
            // 旧入口可省略唯一主证的版本标识；多件必须来自一次完整的选件确认。
            if (normalized.businessFileIds().size() > 1 && command.fileRevisions() == null) {
                throw new ServiceException(400, "多文件申请缺少选件版本，请刷新材料后重新确认。");
            }
            validateProjectCodeIfPresent(tenantId, normalized.projectCodeId(), null);
        }
        LocalDateTime now = businessClock.now();
        String certificateNo = download ? requireCurrentCertificateNo(tenantId, certificate) : null;
        var files = download ? eligibleFiles(tenantId, actorId, certificate, normalized.businessFileIds(), now, null)
                : Map.<Long, Material>of();
        if (download && (files.size() != normalized.businessFileIds().size()
                || command.fileRevisions() != null && !command.fileRevisions().equals(revisions(files)))) {
            throw new ServiceException(400, "部分材料已变更、无权申请、已授权或正在审批。请刷新材料后重新确认，本次未提交。");
        }
        String certificateName = download ? String.join("；", files.values().stream()
                .map(Material::productName).distinct().toList()) : null;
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
                .detailJson(detailJson(payloadHash, normalized, certificateNo, resolveOwnerCompanyName(tenantId, certificate.getOwnerCompanyId()), certificateName))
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
        for (Material material : files.values()) {
            var file = material.file();
            Map<String, Object> identity = new LinkedHashMap<>();
            identity.put("payloadHash", payloadHash);
            identity.put("versionId", material.versionId());
            identity.put("sourceSnapshotId", material.sourceSnapshotId());
            identity.put("revision", material.revision());
            DccRegistrationCertificateAccessRequestFileDO requestFile =
                    DccRegistrationCertificateAccessRequestFileDO.builder()
                            .requestId(request.getId())
                            .businessFileId(file.getId())
                            .fileKind(file.getFileKind())
                            .downloadRequested(TYPE_DOWNLOAD_FILE.equals(normalized.requestType()))
                            .status(FILE_STATUS_REQUESTED)
                            .detailJson(JsonUtils.toJsonString(identity))
                            .build();
            requestFile.setTenantId(tenantId);
            requestFileMapper.insert(requestFile);
        }
        return new DccRegistrationCertificateAccessRequestResult(request.getId(), request.getCertificateId(),
                request.getOwnerCompanyId(), request.getStatus(), normalized.businessFileIds());
    }

    public Map<String, Object> downloadSubmission(Long tenantId, Long actorId, String key) {
        var request = requestMapper.selectByTenantAndRequestKey(tenantId,
                requireText(key, "requestKey", REGISTRATION_CERTIFICATE_ACCESS_REQUEST_KEY_REQUIRED));
        if (request == null || actorId == null || !actorId.equals(request.getRequesterUserId())
                || !TYPE_DOWNLOAD_FILE.equals(request.getRequestType())) return Map.of();
        return Map.of("requestId", request.getId(), "status", request.getStatus());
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
            purpose = purpose.strip();
            if (purpose.isEmpty() || purpose.length() > 512 || command.fileRevisions() != null && businessFileIds.isEmpty()) {
                throw new ServiceException(400, "请选择申请文件并填写不超过 512 字的用途");
            }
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
            if (rawId == null || rawId <= 0) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_OWNER_CONFLICT);
            }
            ids.add(rawId);
        }
        return new ArrayList<>(ids);
    }

    private DccRegistrationCertificateDO requireCertificate(Long tenantId, Long certificateId, boolean lock) {
        DccRegistrationCertificateDO certificate = lock ? certificateMapper.selectByIdForUpdate(certificateId)
                : certificateMapper.selectById(certificateId);
        if (certificate == null || !Objects.equals(certificate.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        if ("DRAFT".equals(certificate.getStatus()) || "VOIDED".equals(certificate.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_STATUS_INVALID);
        }
        return certificate;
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

    public Map<Long, Option> downloadEligibility(Long tenantId, Long userId, Long certificateId,
                                                 List<Long> businessFileIds) {
        var certificate = requireCertificate(tenantId, certificateId, false);
        Map<Long, Option> options = new LinkedHashMap<>();
        eligibleFiles(tenantId, userId, certificate, normalizeFileIds(businessFileIds), businessClock.now(), options);
        return options;
    }

    private static Map<Long, String> revisions(Map<Long, Material> files) {
        Map<Long, String> result = new LinkedHashMap<>();
        files.forEach((id, material) -> result.put(id, material.revision()));
        return result;
    }

    private record Material(DccRegistrationCertificateFileDO file, Long versionId, Long sourceSnapshotId,
                            String productName, String revision) { }

    private Map<Long, Material> eligibleFiles(Long tenantId, Long userId, DccRegistrationCertificateDO certificate,
                                              List<Long> ids, LocalDateTime now, Map<Long, Option> options) {
        boolean submitting = options == null;
        Map<Long, Material> result = new LinkedHashMap<>();
        if (ids.isEmpty() || userId == null || userId <= 0) return result;
        var query = new LambdaQueryWrapperX<DccRegistrationCertificateFileDO>()
                .eq(DccRegistrationCertificateFileDO::getTenantId, tenantId)
                .in(DccRegistrationCertificateFileDO::getId, ids)
                .eq(DccRegistrationCertificateFileDO::getStatus, FILE_STATUS_BOUND)
                .orderByAsc(DccRegistrationCertificateFileDO::getId);
        if (submitting) query.last("FOR UPDATE");
        var bound = fileMapper.selectList(query).stream().collect(java.util.stream.Collectors.toMap(
                DccRegistrationCertificateFileDO::getId, file -> file));
        if (submitting && bound.size() != ids.size()) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_NOT_STAGED.getCode(),
                    "部分材料已失效或被替换，请刷新材料后重新确认，本次未提交。");
        }
        Map<Long, Boolean> visible = new LinkedHashMap<>();
        for (Long id : ids) {
            var file = bound.get(id);
            if (file == null || !DccRegistrationCertificateFileKind.supports(file.getOwnerType(), file.getFileKind())) continue;
            if (DccRegistrationCertificateAccessPolicyService.internalMaterial(file.getFileKind())
                    && !policy.canViewInternalMaterial(tenantId, userId)) continue;
            var source = source(tenantId, certificate.getId(), file);
            if (source == null || isBlank(source.productName())) continue;
            Long retainedBy = "CHANGE".equals(file.getOwnerType()) && !"CURRENT".equals(source.status())
                    ? DccRegistrationCertificateRetainedApproval.accessVersionId(jdbcTemplate, tenantId, file.getId()) : null;
            if (retainedBy == null && !("CURRENT".equals(source.status()) || "OLD".equals(source.status()))) continue;
            Long accessVersionId = retainedBy == null ? source.versionId() : retainedBy;
            boolean allowed = visible.computeIfAbsent(accessVersionId, versionId -> {
                var version = versionMapper.selectById(versionId);
                if (version == null || !tenantId.equals(version.getTenantId())
                        || !certificate.getId().equals(version.getCertificateId())) return false;
                return policy.canRequestDownloadForVersion(tenantId, userId, version, now);
            });
            if (!allowed) continue;
            try {
                if (policy.canDownloadFile(tenantId, userId, id, now)) {
                    if (!submitting) options.put(id, new Option(id, null, "AUTHORIZED", null));
                    continue;
                }
            } catch (ServiceException denied) {
                if (REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID.getCode().equals(denied.getCode())
                        || REGISTRATION_CERTIFICATE_ACCESS_GRANT_REVOKED.getCode().equals(denied.getCode())) continue;
                throw denied;
            }
            if (policy.findPendingDownloadRequestId(tenantId, userId, id) != null) {
                if (!submitting) options.put(id, new Option(id, null, "PENDING", null));
                continue;
            }
            // 选件后，即使原文件仍能作为历史材料访问，版本切换或后续变更也需用户重新确认。
            String revision = sha256Hex(JsonUtils.toJsonString(java.util.Arrays.asList(
                    tenantId, certificate.getId(), certificate.getCurrentVersionId(), source.versionId(),
                    source.status(), source.sourceSnapshotId(), source.latestSnapshotId(), file.getId(),
                    retainedBy, retainedBy == null ? null : certificate.getCurrentSnapshotId(),
                    file.getOwnerType(), file.getOwnerId(), file.getFileKind(), file.getInfraFileId(),
                    file.getSha256(), file.getOriginalName(), file.getBoundAt())));
            result.put(id, new Material(file, source.versionId(), source.sourceSnapshotId(),
                    source.productName().trim(), revision));
            if (!submitting) options.put(id, new Option(id, revision, "AVAILABLE", null));
        }
        return result;
    }

    private record Source(Long versionId, String status, Long sourceSnapshotId, Long latestSnapshotId,
                          String productName) { }

    // 与按来源下载一致：续证取上传事件的目标快照，base_snapshot_id 属于续证前的旧版。
    private Source source(Long tenantId, Long certificateId, DccRegistrationCertificateFileDO file) {
        var source = jdbcTemplate.query("""
                SELECT v.id,v.status,s.id AS latest_id,s.product_name,s.facts_json,
                       origin.id AS source_id,origin.version_id AS origin_version
                  FROM dcc_registration_certificate_file f
                  LEFT JOIN dcc_registration_certificate_change ch
                    ON f.owner_type='CHANGE' AND ch.tenant_id=f.tenant_id AND ch.id=f.owner_id
                   AND ch.certificate_id=? AND ch.status='APPLIED' AND ch.deleted=0
                  LEFT JOIN dcc_registration_certificate_supporting_document sd
                    ON f.owner_type='SUPPORTING_DOCUMENT' AND sd.tenant_id=f.tenant_id AND sd.id=f.owner_id
                   AND sd.certificate_id=? AND sd.status='EFFECTIVE' AND sd.deleted=0
                   AND sd.business_file_id=f.id AND sd.document_type=f.file_kind
                  JOIN dcc_registration_certificate_version v ON v.tenant_id=f.tenant_id AND v.deleted=0
                   AND v.id=CASE f.owner_type WHEN 'VERSION' THEN f.owner_id
                         WHEN 'CHANGE' THEN ch.source_version_id WHEN 'SUPPORTING_DOCUMENT' THEN sd.version_id END
                  JOIN dcc_registration_certificate_snapshot s ON s.version_id=v.id AND s.tenant_id=v.tenant_id AND s.deleted=0
                  LEFT JOIN dcc_registration_certificate_snapshot origin
                    ON origin.tenant_id=v.tenant_id AND origin.deleted=0
                   AND (origin.version_id=v.id OR (f.owner_type='CHANGE' AND EXISTS(
                        SELECT 1 FROM dcc_registration_certificate_version ev
                         WHERE ev.id=origin.version_id AND ev.tenant_id=v.tenant_id
                           AND ev.certificate_id=v.certificate_id AND ev.deleted=0)))
                   AND origin.id=CASE
                        WHEN f.owner_type='CHANGE' THEN ch.resulting_snapshot_id
                        WHEN f.owner_type='VERSION' AND v.version_type='RENEWAL_CERTIFICATE' THEN
                            (SELECT e.target_snapshot_id FROM dcc_registration_certificate_lifecycle_event e
                              WHERE e.tenant_id=v.tenant_id AND e.certificate_id=v.certificate_id
                                AND e.target_version_id=v.id AND e.event_type='RENEWAL_UPLOADED')
                        WHEN f.owner_type='VERSION' THEN
                            (SELECT initial.id FROM dcc_registration_certificate_snapshot initial
                              WHERE initial.tenant_id=v.tenant_id AND initial.version_id=v.id AND initial.deleted=0
                              ORDER BY initial.revision_no,initial.id LIMIT 1)
                       END
                 WHERE f.tenant_id=? AND f.id=? AND f.deleted=0 AND f.status='BOUND' AND v.certificate_id=?
                   AND (f.owner_type='SUPPORTING_DOCUMENT' OR origin.id IS NOT NULL)
                 ORDER BY s.revision_no DESC,s.id DESC LIMIT 1
                """, rs -> {
                    if (!rs.next()) return null;
                    var name = rs.getString("product_name");
                    if (isBlank(name) && rs.getString("facts_json") != null)
                        name = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                                .parse(rs.getString("facts_json")).displayName(name);
                    if ("CHANGE".equals(file.getOwnerType()) && rs.getLong("origin_version") != rs.getLong("id")
                            && !DccRegistrationCertificateRetainedApproval.matchesResult(jdbcTemplate, tenantId,
                                    file.getId(), certificateId, rs.getLong("source_id"), rs.getLong("origin_version"))) return null;
                    return new Source(rs.getLong("id"), rs.getString("status"),
                            rs.getObject("source_id", Long.class), rs.getLong("latest_id"), name);
                }, certificateId, certificateId, tenantId, file.getId(), certificateId);
        if (source == null || !"VERSION".equals(file.getOwnerType())) return source;
        var replacement = DccRegistrationCertificateCorrectionOrigins.read(jdbcTemplate, tenantId, certificateId,
                source.versionId()).snapshot(file.getId(), file.getFileKind());
        return replacement == null ? source : new Source(source.versionId(), source.status(),
                replacement, source.latestSnapshotId(), source.productName());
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
