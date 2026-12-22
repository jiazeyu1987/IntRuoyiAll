package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import cn.iocoder.yudao.module.dcc.registrationcertificate.enums.DccRegistrationCertificateFileKind;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessAuditDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateGrantDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessAuditMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateDetail;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials.Selection;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials.Part;
import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DOWNLOAD_PROJECT_CODE_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_DELIVERY_AUDIT_CONFLICT;

@lombok.extern.slf4j.Slf4j
@Service
public class DccRegistrationCertificateFileDeliveryServiceImpl implements DccRegistrationCertificateFileDeliveryService {

    private static final String RESULT_SUCCESS = "SUCCESS";
    private static final String RESULT_FAILURE = "FAILURE";
    private static final String EVENT_TYPE_DOWNLOAD = "DOWNLOAD";
    private static final String GRANT_SOURCE_REGISTRATION_MANAGER_ROLE = "REGISTRATION_MANAGER_ROLE";
    private static final DateTimeFormatter APPROVAL_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private record DeliveryFileName(String value, boolean originalNameFallback, Long mergedSnapshotId, Long sourceSnapshotId) {
        DeliveryFileName(String value, boolean originalNameFallback) { this(value, originalNameFallback, null, null); }
    }

    private record LockedDownloadGrant(String status, LocalDateTime expiresAt) { }

    private final DccRegistrationCertificateAccessPolicyService accessPolicyService;
    private final DccRegistrationCertificateMapper certificateMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateSnapshotMapper snapshotMapper;
    private final DccRegistrationCertificateFileMapper registrationFileMapper;
    private final DccRegistrationCertificateAccessAuditMapper accessAuditMapper;
    private final DccProjectCodeService projectCodeService;
    private final FileService fileService;
    private final JdbcTemplate jdbcTemplate;
    private final DccRegistrationCertificateBusinessClock businessClock;
    private final TransactionTemplate transactionTemplate;

    public DccRegistrationCertificateFileDeliveryServiceImpl(
            DccRegistrationCertificateAccessPolicyService accessPolicyService,
            DccRegistrationCertificateMapper certificateMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateSnapshotMapper snapshotMapper,
            DccRegistrationCertificateFileMapper registrationFileMapper,
            DccRegistrationCertificateAccessAuditMapper accessAuditMapper,
            DccProjectCodeService projectCodeService,
            FileService fileService,
            DccRegistrationCertificateBusinessClock businessClock,
            PlatformTransactionManager transactionManager,
            JdbcTemplate jdbcTemplate) {
        this.accessPolicyService = require(accessPolicyService, "accessPolicyService");
        this.certificateMapper = require(certificateMapper, "certificateMapper");
        this.versionMapper = require(versionMapper, "versionMapper");
        this.snapshotMapper = require(snapshotMapper, "snapshotMapper");
        this.registrationFileMapper = require(registrationFileMapper, "registrationFileMapper");
        this.accessAuditMapper = require(accessAuditMapper, "accessAuditMapper");
        this.projectCodeService = require(projectCodeService, "projectCodeService");
        this.fileService = require(fileService, "fileService");
        this.businessClock = require(businessClock, "businessClock");
        this.jdbcTemplate = require(jdbcTemplate, "jdbcTemplate");
        this.transactionTemplate = new TransactionTemplate(require(transactionManager, "transactionManager"));
    }


    @Override
    public DccRegistrationCertificateFileDownloadResult download(Long tenantId, Long userId, Long businessFileId,
                                                                 String attemptKey,
                                                                 DccRequestAuditContext auditContext) {
        return deliver(tenantId, userId, businessFileId, null, null, attemptKey, auditContext);
    }

    @Override
    public DccRegistrationCertificateFileDownloadResult downloadAtSource(Long tenantId, Long userId, Long businessFileId,
            DccRegistrationCertificateDetail detail, Long sourceSnapshotId, String attemptKey,
            DccRequestAuditContext auditContext) {
        return deliver(tenantId, userId, businessFileId, require(detail, "detail"),
                require(sourceSnapshotId, "sourceSnapshotId"), attemptKey, auditContext);
    }

    private DccRegistrationCertificateFileDownloadResult deliver(Long tenantId, Long userId, Long businessFileId,
            DccRegistrationCertificateDetail detail, Long sourceSnapshotId, String attemptKey,
            DccRequestAuditContext auditContext) {
        String normalizedAttemptKey = requireText(attemptKey, "下载尝试标识");
        DccRequestAuditContext checkedAuditContext = require(auditContext, "auditContext");
        checkedAuditContext.requireRequestId("注册证文件下载");
        LocalDateTime now = businessClock.now();
        DccRegistrationCertificateGrantDO grant = null;
        DccRegistrationCertificateFileDO businessFile = null;
        try {
            accessPolicyService.assertDownloadAllowed(tenantId, userId, businessFileId, now);
            if (!accessPolicyService.canUseManagerDownload(userId)) {
                grant = accessPolicyService.requireDownloadGrant(tenantId, userId, businessFileId, now);
            }
            businessFile = requireBusinessFile(tenantId, businessFileId);
            DccRegistrationCertificateVersionDO version = requireVersion(tenantId, businessFile);
            DccRegistrationCertificateDO certificate = requireCertificate(tenantId, version.getCertificateId());
            boolean pinned = detail != null;
            if (pinned) {
                if (!certificate.getId().equals(detail.getCertificateId()) || !version.getId().equals(detail.getVersionId())
                        || "SUPPORTING_DOCUMENT".equals(businessFile.getOwnerType())) {
                    throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
                }
                accessPolicyService.assertFilePreviewAllowed(tenantId, userId, certificate.getId(), version.getId(), now);
            }
            var snapshot = requireFileSnapshot(tenantId, version, businessFile, pinned);
            if (pinned && !sourceSnapshotId.equals(snapshot.getId())) {
                throw invalidParamException("文件不属于所选来源快照，请刷新详情");
            }
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                    .parse(snapshot.getFactsJson());
            // Only domestic filenames contain a project code. CE/FDA delivery uses its own formal facts.
            DccProjectCodeDO projectCode = "DOMESTIC".equals(facts.getCertificateType())
                    ? resolveLiveProjectCode(certificate.getProjectCodeId(), certificate.getProductMasterId())
                    : null;
            var name = buildFileName(pinned ? null : projectCode, certificate, version, snapshot, businessFile, pinned);
            var fileName = pinned ? new DeliveryFileName(name.value(), name.originalNameFallback(), null, sourceSnapshotId) : name;
            FileDO infraFile = requireInfraFile(businessFile);
            log.debug("[dcc-cert-delivery-mapping] tenantId={} userId={} requestId={} grantId={} certificateId={} versionId={} snapshotId={} businessFileId={} infraFileId={} ownerType={} ownerId={} fileKind={} status={}",
                    tenantId, userId, grant == null ? null : grant.getRequestId(), grant == null ? null : grant.getId(),
                    certificate.getId(), version.getId(), snapshot.getId(), businessFileId, infraFile.getId(),
                    businessFile.getOwnerType(), businessFile.getOwnerId(), businessFile.getFileKind(), businessFile.getStatus());
            byte[] content;
            try {
                content = fileService.getFileContent(infraFile.getConfigId(), infraFile.getPath());
            } catch (Exception ex) {
                throw propagate(ex);
            }
            if (grant == null) {
                recordSuccessfulRegistrationManagerDelivery(tenantId, userId, businessFileId,
                        normalizedAttemptKey, checkedAuditContext, fileName);
            } else {
                recordSuccessfulGrantDelivery(tenantId, userId, businessFileId, grant,
                        normalizedAttemptKey, checkedAuditContext, fileName);
            }
            log.debug("[dcc-cert-delivery-complete] tenantId={} userId={} businessFileId={} grantId={} managerBranch={}",
                    tenantId, userId, businessFileId, grant == null ? null : grant.getId(), grant == null);
            return new DccRegistrationCertificateFileDownloadResult(fileName.value(),
                    firstNotBlank(businessFile.getMimeType(), infraFile.getType()), content, grant == null ? null : grant.getId(), businessFileId);
        } catch (ServiceException ex) {
            log.warn("[dcc-cert-delivery-denied] tenantId={} userId={} businessFileId={} grantId={} reasonCode={}",
                    tenantId, userId, businessFileId, grant == null ? null : grant.getId(), ex.getCode());
            recordFailureAuditIfPossible(tenantId, userId, grant, businessFileId, normalizedAttemptKey,
                    checkedAuditContext, ex.getMessage());
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("[dcc-cert-delivery-failed] tenantId={} userId={} businessFileId={} reasonCode=DELIVERY_RUNTIME_FAILURE exceptionType={}",
                    tenantId, userId, businessFileId, ex.getClass().getSimpleName());
            recordFailureAuditIfPossible(tenantId, userId, grant, businessFileId, normalizedAttemptKey,
                    checkedAuditContext, failureMessage(ex));
            throw ex;
        }
    }

    private record PdfSource(DccRegistrationCertificateFileDO file, DccRegistrationCertificateGrantDO grant,
                             String attempt) {}

    @Override
    public DccRegistrationCertificateFileDownloadResult downloadFdaPdf(Long tenantId, Long userId,
            DccRegistrationCertificateDetail detail, Selection selection, boolean historical,
            String attemptKey, DccRequestAuditContext context) {
        selection.requireComplete();
        String attempt = requireText(attemptKey, "下载尝试标识");
        require(context, "auditContext").requireRequestId("注册证合并下载");
        if (attempt.length() > 190) throw invalidParamException("下载尝试标识过长");
        var name = new DeliveryFileName(safeSegment(selection.kpNumber()) + "_510k.pdf", false, selection.snapshotId(), null);
        Map<Long, PdfSource> sources = new LinkedHashMap<>();
        Part checking = null;
        try {
            // Check every grant before fetching any file content.
            for (var part : selection.parts()) {
                checking = part;
                var now = businessClock.now();
                accessPolicyService.assertDownloadAllowed(tenantId, userId, part.fileId(), now);
                var grant = accessPolicyService.canUseManagerDownload(userId) ? null
                        : accessPolicyService.requireDownloadGrant(tenantId, userId, part.fileId(), now);
                if (grant != null && !accessPolicyService.canDownloadFile(tenantId, userId, part.fileId(), now)) {
                    throw new ServiceException(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DOWNLOAD_ALREADY_CONSUMED);
                }
                var file = requireBusinessFile(tenantId, part.fileId());
                var version = requireVersion(tenantId, file);
                if (!version.getCertificateId().equals(detail.getCertificateId())
                        || !version.getId().equals(detail.getVersionId()) || !part.ownerId().equals(file.getOwnerId())
                        || !part.ownerType().equals(file.getOwnerType()) || !part.fileKind().equals(file.getFileKind())) {
                    throw invalidParamException("{} 的文件归属已变动，请刷新后重试", part.category());
                }
                if (!".pdf".equals(extensionOf(file.getOriginalName()))) {
                    throw invalidParamException("{} 不是 PDF，请单独下载原文件", part.category());
                }
                sources.put(part.fileId(), new PdfSource(file, grant, attempt + ":PDF:" + part.fileId()));
            }
            checking = null;
            byte[] bytes = DccRegistrationCertificatePdfMerger.merge(selection,
                    part -> readPdfSource(part, sources.get(part.fileId()).file()));
            // Commit all per-file consumptions and audits together, after PDFBox has completed.
            transactionTemplate.executeWithoutResult(status -> {
                var certificate = certificateMapper.selectByIdForUpdate(detail.getCertificateId());
                if (certificate == null || !tenantId.equals(certificate.getTenantId())
                        || (!historical && (!detail.getVersionId().equals(certificate.getCurrentVersionId())
                        || !selection.snapshotId().equals(certificate.getCurrentSnapshotId())))) {
                    throw invalidParamException("合并过程中注册证已更新，请刷新后重试");
                }
                accessPolicyService.assertFilePreviewAllowed(tenantId, userId, detail.getCertificateId(),
                        detail.getVersionId(), businessClock.now());
                for (var source : sources.values()) {
                    var id = source.file().getId();
                    if (source.grant() == null) {
                        accessPolicyService.assertRegistrationManagerDownloadRole(userId);
                        accessPolicyService.assertDownloadAllowed(tenantId, userId, id, businessClock.now());
                        recordSuccessfulRegistrationManagerDelivery(tenantId, userId, id, source.attempt(), context, name);
                    } else {
                        recordSuccessfulGrantDelivery(tenantId, userId, id, source.grant(), source.attempt(), context, name);
                    }
                }
            });
            return new DccRegistrationCertificateFileDownloadResult(name.value(), "application/pdf", bytes, null, null);
        } catch (RuntimeException ex) {
            if (checking != null) {
                recordFailureAuditIfPossible(tenantId, userId, null, checking.fileId(),
                        attempt + ":PDF:" + checking.fileId(), context, failureMessage(ex));
            } else {
                sources.forEach((id, source) -> recordFailureAuditIfPossible(tenantId, userId, source.grant(),
                        id, source.attempt(), context, failureMessage(ex)));
            }
            if (checking != null && ex instanceof ServiceException denied) {
                throw new ServiceException(denied.getCode(), checking.category() + " 无法下载，" + denied.getMessage());
            }
            throw ex;
        }
    }

    private byte[] readPdfSource(Part part, DccRegistrationCertificateFileDO file) {
        var infra = requireInfraFile(file);
        byte[] bytes;
        try {
            bytes = fileService.getFileContent(infra.getConfigId(), infra.getPath());
        } catch (Exception ex) {
            var failure = invalidParamException("{} 内容读取失败，无法合并", part.category());
            failure.initCause(ex);
            throw failure;
        }
        if (bytes == null || bytes.length == 0 || file.getFileSize() == null || bytes.length != file.getFileSize()
                || !cn.hutool.crypto.digest.DigestUtil.sha256Hex(bytes).equalsIgnoreCase(file.getSha256())) {
            throw invalidParamException("{} 原件缺失或与上传记录不一致，无法合并", part.category());
        }
        return bytes;
    }

    private DccRegistrationCertificateFileDO requireBusinessFile(Long tenantId, Long businessFileId) {
        DccRegistrationCertificateFileDO file = registrationFileMapper.selectById(businessFileId);
        if (file == null || !Objects.equals(file.getTenantId(), tenantId)
                || !"BOUND".equals(file.getStatus())
                || !DccRegistrationCertificateFileKind.supports(file.getOwnerType(), file.getFileKind())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        }
        return file;
    }

    private DccRegistrationCertificateVersionDO requireVersion(Long tenantId, DccRegistrationCertificateFileDO file) {
        if ("SUPPORTING_DOCUMENT".equals(file.getOwnerType())) {
            Long versionId = jdbcTemplate.query("""
                    SELECT sd.version_id FROM dcc_registration_certificate_supporting_document sd
                    JOIN dcc_registration_certificate_version v ON v.id=sd.version_id AND v.tenant_id=sd.tenant_id AND v.certificate_id=sd.certificate_id AND v.deleted=0
                    WHERE sd.tenant_id=? AND sd.id=? AND sd.business_file_id=? AND sd.document_type=? AND sd.status='EFFECTIVE' AND sd.deleted=0
                    """, rs -> rs.next() ? rs.getLong(1) : null, tenantId, file.getOwnerId(), file.getId(), file.getFileKind());
            DccRegistrationCertificateVersionDO version = versionId == null ? null : versionMapper.selectById(versionId);
            if (version == null || !Objects.equals(version.getTenantId(), tenantId))
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
            return version;
        }
        Long versionId = "VERSION".equals(file.getOwnerType()) ? file.getOwnerId() : jdbcTemplate.query("""
                SELECT source_version_id FROM dcc_registration_certificate_change
                 WHERE tenant_id = ? AND id = ? AND status = 'APPLIED' AND deleted = 0
                """, rs -> rs.next() ? rs.getLong(1) : null, tenantId, file.getOwnerId());
        if (versionId == null) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        }
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(versionId);
        if (version == null || !Objects.equals(version.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        }
        return version;
    }

    private DccRegistrationCertificateDO requireCertificate(Long tenantId, Long certificateId) {
        DccRegistrationCertificateDO certificate = certificateMapper.selectById(certificateId);
        if (certificate == null || !Objects.equals(certificate.getTenantId(), tenantId)
                || "VOIDED".equals(certificate.getStatus()) || "DRAFT".equals(certificate.getStatus())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        }
        return certificate;
    }

    private DccRegistrationCertificateSnapshotDO requireFileSnapshot(Long tenantId, DccRegistrationCertificateVersionDO version,
            DccRegistrationCertificateFileDO file, boolean pinned) {
        var versionId = version.getId();
        Long snapshotId;
        if ("CHANGE".equals(file.getOwnerType())) {
            snapshotId = jdbcTemplate.query("""
                    SELECT resulting_snapshot_id FROM dcc_registration_certificate_change
                     WHERE tenant_id=? AND certificate_id=? AND source_version_id=? AND id=? AND status='APPLIED' AND deleted=0
                    """, rs -> rs.next() ? rs.getLong(1) : null, tenantId, version.getCertificateId(), versionId, file.getOwnerId());
        } else if (pinned) {
            // VERSION files originate with the formal creation or renewal, never with a later attribute edit.
            snapshotId = "RENEWAL_CERTIFICATE".equals(version.getVersionType())
                    ? jdbcTemplate.queryForObject("""
                        SELECT target_snapshot_id FROM dcc_registration_certificate_lifecycle_event
                         WHERE tenant_id=? AND certificate_id=? AND target_version_id=? AND event_type='RENEWAL_UPLOADED'
                        """, Long.class, tenantId, version.getCertificateId(), versionId)
                    : jdbcTemplate.query("""
                        SELECT id FROM dcc_registration_certificate_snapshot WHERE tenant_id=? AND version_id=? AND deleted=0
                         ORDER BY revision_no,id LIMIT 1
                        """, rs -> rs.next() ? rs.getLong(1) : null, tenantId, versionId);
        } else {
            // The delivered bytes stay original; the name identifies the selected version's latest formal facts.
            var snapshots = snapshotMapper.selectListByVersionId(versionId);
            if (snapshots == null || snapshots.isEmpty()) {
                snapshotId = null;
            } else {
                var latest = snapshots.get(snapshots.size() - 1);
                snapshotId = latest.getId();
            }
        }
        if (snapshotId == null) throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        var snapshot = snapshotMapper.selectById(snapshotId);
        if (snapshot == null || !Objects.equals(tenantId, snapshot.getTenantId()) || !Objects.equals(versionId,snapshot.getVersionId()))
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        return snapshot;
    }

    private DccProjectCodeDO resolveLiveProjectCode(Long projectCodeId, Long productMasterId) {
        if (projectCodeId == null) {
            return null;
        }
        DccProjectCodeDO projectCode = projectCodeService.getProjectCode(projectCodeId);
        if (projectCode == null || !DccProjectCodeStatusConstants.ENABLE.equals(projectCode.getStatus())
                || hasConflictingProductBinding(productMasterId, projectCode.getProductMasterId())
                || StrUtil.isBlank(projectCode.getProjectCode())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_DOWNLOAD_PROJECT_CODE_INVALID);
        }
        return projectCode;
    }

    private boolean hasConflictingProductBinding(Long certificateProductMasterId, Long projectProductMasterId) {
        return certificateProductMasterId != null && projectProductMasterId != null
                && !Objects.equals(certificateProductMasterId, projectProductMasterId);
    }

    private FileDO requireInfraFile(DccRegistrationCertificateFileDO businessFile) {
        FileDO infraFile = fileService.getFile(businessFile.getInfraFileId());
        if (infraFile == null || infraFile.getConfigId() == null || StrUtil.isBlank(infraFile.getPath())) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
        }
        return infraFile;
    }

    private void recordSuccessfulGrantDelivery(Long tenantId, Long userId, Long businessFileId,
            DccRegistrationCertificateGrantDO grant, String attemptKey,
            DccRequestAuditContext auditContext, DeliveryFileName fileName) {
        transactionTemplate.executeWithoutResult(status -> {
            var locked = jdbcTemplate.queryForObject("SELECT status, expires_at FROM dcc_registration_certificate_grant WHERE tenant_id=? AND id=? AND deleted=0 FOR UPDATE",
                    (rs, rowNum) -> new LockedDownloadGrant(rs.getString("status"),
                            rs.getObject("expires_at", LocalDateTime.class)), tenantId, grant.getId());
            LocalDateTime completedAt = businessClock.now();
            if (locked == null || !"ACTIVE".equals(locked.status()) || locked.expiresAt() == null
                    || !locked.expiresAt().isAfter(completedAt)) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
            }
            accessPolicyService.assertDownloadAllowed(tenantId, userId, businessFileId, completedAt);
            Long used = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dcc_registration_certificate_download_consumption WHERE tenant_id=? AND grant_id=? AND business_file_id=? AND result='SUCCESS' AND deleted=0",
                    Long.class, tenantId, grant.getId(), businessFileId);
            if (used != null && used > 0) throw new ServiceException(
                    cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DOWNLOAD_ALREADY_CONSUMED);
            try {
                jdbcTemplate.update("INSERT INTO dcc_registration_certificate_download_consumption (tenant_id, grant_id, business_file_id, attempt_key, result, detail_json, started_at, completed_at) VALUES (?, ?, ?, ?, 'SUCCESS', '{}', ?, ?)",
                        tenantId, grant.getId(), businessFileId, attemptKey, completedAt, completedAt);
            } catch (DuplicateKeyException ex) {
                throw new ServiceException(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_DOWNLOAD_CONSUMPTION_CONFLICT);
            }
            recordAudit(tenantId, userId, grant, businessFileId, attemptKey, RESULT_SUCCESS,
                    auditContext, null, "DOWNLOAD_GRANT", fileName);
        });
    }

    private void recordSuccessfulRegistrationManagerDelivery(Long tenantId, Long userId, Long businessFileId,
                                                             String attemptKey,
                                                             DccRequestAuditContext auditContext,
                                                             DeliveryFileName fileName) {
        transactionTemplate.executeWithoutResult(status -> recordAudit(tenantId, userId, null, businessFileId,
                attemptKey, RESULT_SUCCESS, auditContext, null, GRANT_SOURCE_REGISTRATION_MANAGER_ROLE, fileName));
    }

    private void recordAudit(Long tenantId, Long userId, DccRegistrationCertificateGrantDO grant, Long businessFileId,
                             String attemptKey, String result, DccRequestAuditContext auditContext, String reason) {
        recordAudit(tenantId, userId, grant, businessFileId, attemptKey, result, auditContext, reason, null, null);
    }

    private void recordAudit(Long tenantId, Long userId, DccRegistrationCertificateGrantDO grant, Long businessFileId,
                             String attemptKey, String result, DccRequestAuditContext auditContext, String reason,
                             String grantSource, DeliveryFileName fileName) {
        DccRegistrationCertificateAccessAuditDO audit = DccRegistrationCertificateAccessAuditDO.builder()
                .requestId(grant == null ? null : grant.getRequestId())
                .grantId(grant == null ? null : grant.getId())
                .businessFileId(businessFileId)
                .actorUserId(userId)
                .eventType(EVENT_TYPE_DOWNLOAD)
                .eventKey(attemptKey + ":" + EVENT_TYPE_DOWNLOAD + ":" + result)
                .result(result)
                .occurredAt(businessClock.now())
                .detailJson(buildAuditDetail(auditContext, reason, grantSource, fileName))
                .build();
        audit.setTenantId(tenantId);
        try {
            accessAuditMapper.insert(audit);
        } catch (DuplicateKeyException ex) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_FILE_DELIVERY_AUDIT_CONFLICT);
        }
    }

    private void recordFailureAuditIfPossible(Long tenantId, Long userId, DccRegistrationCertificateGrantDO grant,
                                              Long businessFileId, String attemptKey,
                                              DccRequestAuditContext auditContext, String reason) {
        if (accessAuditMapper.selectByEventKey(tenantId, attemptKey + ":" + EVENT_TYPE_DOWNLOAD + ":" + RESULT_FAILURE)
                == null) {
            recordAudit(tenantId, userId, grant, businessFileId, attemptKey, RESULT_FAILURE, auditContext, reason);
        }
    }

    private DeliveryFileName buildFileName(DccProjectCodeDO projectCode, DccRegistrationCertificateDO certificate,
                                 DccRegistrationCertificateVersionDO version,
                                 DccRegistrationCertificateSnapshotDO snapshot,
                                 DccRegistrationCertificateFileDO businessFile, boolean pinned) {
        String extension = extensionOf(businessFile.getOriginalName());
        if ("SUPPORTING_DOCUMENT".equals(businessFile.getOwnerType())) {
            String type = switch (businessFile.getFileKind()) {
                case "RENEWAL_ACCEPTANCE_RECEIPT" -> "延续受理单";
                case "RENEWAL_SUPPLEMENT_NOTICE" -> "立卷发补单";
                default -> throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
            };
            String original = businessFile.getOriginalName();
            return new DeliveryFileName(type + "_" + safeSegment(original.substring(0, original.lastIndexOf('.'))) + extension, false);
        }
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        boolean changed = "CHANGE".equals(businessFile.getOwnerType());
        boolean expired = "OLD".equals(version.getStatus()) || facts.isExpired(businessClock.businessDate());
        String productName = snapshot.getProductName();
        // Only current domestic change deliveries use the latest formal product name.
        // Dates and certificate numbers still belong to the selected historical document.
        if (!pinned && changed && "DOMESTIC".equals(facts.getCertificateType())
                && Objects.equals(certificate.getCurrentVersionId(), version.getId())) {
            var currentSnapshot = certificate.getCurrentSnapshotId() == null ? null
                    : snapshotMapper.selectById(certificate.getCurrentSnapshotId());
            if (currentSnapshot == null || !Objects.equals(currentSnapshot.getTenantId(), certificate.getTenantId())
                    || !Objects.equals(currentSnapshot.getVersionId(), version.getId())) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_ACCESS_GRANT_SCOPE_INVALID);
            }
            productName = currentSnapshot.getProductName();
        }
        LocalDate date = facts.getApprovalDate();
        String number = facts.getCertificateNo();
        if (changed) date = jdbcTemplate.query("SELECT approval_date FROM dcc_registration_certificate_change WHERE tenant_id=? AND id=? AND status='APPLIED' AND deleted=0",
                rs -> rs.next() ? rs.getObject(1, LocalDate.class) : null, businessFile.getTenantId(), businessFile.getOwnerId());
        if (date == null && ("DOMESTIC".equals(facts.getCertificateType()) || "CE".equals(facts.getCertificateType()))) {
            // User-authorized fallback: absent approval dates use the original upload name, never an inferred date.
            return new DeliveryFileName(requireOriginalDownloadName(businessFile.getOriginalName()), true);
        }
        if ("CE".equals(facts.getCertificateType())) {
            var records = facts.getCeCertificates();
            if (records != null && !records.isEmpty()) {
                var latest = records.get(records.size()-1); number = latest.getCertificateNo();

            }
            java.util.List<String> parts=new java.util.ArrayList<>();parts.add(safeSegment(requireText(snapshot.getProductName(), "CE下载文件名产品名称")));
            if(date!=null)parts.add(date.format(APPROVAL_DATE_FORMAT));
            parts.add(safeSegment(requireText(number, "CE下载文件名CE号")));
            if(changed)parts.add("变更文件");if(expired)parts.add("已失效");
            return new DeliveryFileName(String.join("_",parts)+extension, false);
        }
        if ("FDA".equals(facts.getCertificateType())) return new DeliveryFileName(safeSegment(snapshot.getProductName()) + "_"
                + safeSegment(businessFile.getOriginalName().substring(0, businessFile.getOriginalName().lastIndexOf('.'))) + extension, false);
        if (date == null) throw invalidParamException("对应国内证件或批件批准日期缺失，无法生成下载文件名");
        String actualProjectCode = projectCode == null ? facts.getProjectCode() : projectCode.getProjectCode();
        String projectPrefix = actualProjectCode == null || actualProjectCode.isBlank() ? "" : safeSegment(actualProjectCode) + "_";
        return new DeliveryFileName(projectPrefix + date.format(APPROVAL_DATE_FORMAT) + "_"
                + safeSegment(productName) + (changed ? "变更文件" : "") + "_"
                + safeSegment(number) + (expired ? "_已失效" : "") + extension, false);
    }

    private static String requireOriginalDownloadName(String originalName) {
        String name = requireText(originalName, "注册证原始文件名");
        if (name.codePoints().anyMatch(value -> Character.isISOControl(value) || "\\/:*?\"<>|".indexOf(value) >= 0)) {
            throw invalidParamException("注册证原始文件名包含非法字符，无法下载");
        }
        return name;
    }

    private static String extensionOf(String originalName) {
        String name = requireText(originalName, "注册证原始文件名");
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            throw invalidParamException("注册证原始文件名必须包含扩展名");
        }
        String extension = name.substring(dot).toLowerCase();
        if (!extension.matches("\\.[a-z0-9]{1,12}")) {
            throw invalidParamException("注册证原始文件扩展名不合法");
        }
        return extension;
    }

    private static String safeSegment(String value) {
        String text = requireText(value, "注册证文件名组成部分");
        String normalized = text.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        normalized = normalized.replaceAll("_+", "_");
        normalized = normalized.replaceAll("^_+|_+$", "");
        if (StrUtil.isBlank(normalized)) {
            throw invalidParamException("注册证文件名组成部分不合法");
        }
        return normalized;
    }

    private static String buildAuditDetail(DccRequestAuditContext auditContext, String reason, String grantSource,
                                          DeliveryFileName fileName) {
        Map<String, String> detail = new LinkedHashMap<>();
        detail.put("requestId", auditContext.requestId());
        detail.put("sourceIp", auditContext.sourceIp());
        detail.put("userAgent", auditContext.userAgent());
        if (reason != null) {
            detail.put("reason", reason);
        }
        if (grantSource != null) {
            detail.put("grantSource", grantSource);
        }
        if (fileName != null) {
            detail.put("fileName", fileName.value());
            if (fileName.mergedSnapshotId() != null) {
                detail.put("mergedSnapshotId", fileName.mergedSnapshotId().toString());
            }
            if (fileName.sourceSnapshotId() != null) {
                detail.put("sourceSnapshotId", fileName.sourceSnapshotId().toString());
            }
            detail.put("fileNameSource", fileName.originalNameFallback()
                    ? "ORIGINAL_NAME_MISSING_APPROVAL_DATE" : "BUSINESS_FILE_NAME_RULE");
        }
        return JsonUtils.toJsonString(detail);
    }

    private static RuntimeException propagate(Exception ex) {
        if (ex instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new IllegalStateException("注册证文件内容不可用", ex);
    }

    private static String failureMessage(Throwable ex) {
        String message = ex.getMessage();
        return StrUtil.isBlank(message) ? ex.getClass().getSimpleName() : message;
    }

    private static String firstNotBlank(String first, String second) {
        return StrUtil.isNotBlank(first) ? first : requireText(second, "注册证文件内容类型");
    }

    private static String requireText(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            throw invalidParamException("{}不能为空", fieldName);
        }
        return StrUtil.trim(value);
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }
}
