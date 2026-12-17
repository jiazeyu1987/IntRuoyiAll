package cn.iocoder.yudao.module.dcc.registrationcertificate.service.reference;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ACCESS_DENIED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_NOT_EXISTS;

@Service
public class DccRegistrationCertificateFileReferenceServiceImpl
        implements DccRegistrationCertificateFileReferenceService {

    private static final String OWNER_TYPE_VERSION = "VERSION";
    private static final String OWNER_TYPE_CHANGE = "CHANGE";
    private static final String FILE_KIND_REGISTRATION_CERTIFICATE = "REGISTRATION_CERTIFICATE";
    private static final String FILE_KIND_CHANGE_APPROVAL = "CHANGE_APPROVAL";
    private static final String FILE_STATUS_BOUND = "BOUND";
    private static final String MASTER_STATUS_ACTIVE = "ACTIVE";
    private static final String VERSION_STATUS_CURRENT = "CURRENT";

    private final DccRegistrationCertificateFileMapper fileMapper;
    private final DccRegistrationCertificateVersionMapper versionMapper;
    private final DccRegistrationCertificateMapper certificateMapper;
    private final JdbcTemplate jdbcTemplate;

    public DccRegistrationCertificateFileReferenceServiceImpl(
            DccRegistrationCertificateFileMapper fileMapper,
            DccRegistrationCertificateVersionMapper versionMapper,
            DccRegistrationCertificateMapper certificateMapper,
            JdbcTemplate jdbcTemplate) {
        this.fileMapper = require(fileMapper, "fileMapper");
        this.versionMapper = require(versionMapper, "versionMapper");
        this.certificateMapper = require(certificateMapper, "certificateMapper");
        this.jdbcTemplate = require(jdbcTemplate, "jdbcTemplate");
    }

    @Override
    public Optional<DccRegistrationCertificateFileReference> resolveByInfraFileId(Long infraFileId) {
        if (infraFileId == null || infraFileId <= 0) {
            return Optional.empty();
        }
        return executeTenantNeutral(() -> {
            List<DccRegistrationCertificateFileDO> files = fileMapper.selectList(
                    new LambdaQueryWrapperX<DccRegistrationCertificateFileDO>()
                            .eq(DccRegistrationCertificateFileDO::getInfraFileId, infraFileId)).stream()
                    .filter(this::isSupportedFile)
                    .toList();
            if (files.isEmpty()) {
                return Optional.empty();
            }
            if (files.size() != 1) {
                throw new IllegalStateException("注册证文件引用不唯一：文件 ID="
                        + infraFileId + ", count=" + files.size());
            }
            return Optional.of(toReference(files.get(0), infraFileId));
        });
    }

    @Override
    public Optional<DccRegistrationCertificateFileReference> resolveByBusinessFileId(Long tenantId,
                                                                                    Long businessFileId) {
        if (tenantId == null || businessFileId == null || businessFileId <= 0) {
            return Optional.empty();
        }
        return executeTenantNeutral(() -> {
            DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
            if (file == null || !Objects.equals(file.getTenantId(), tenantId)) {
                return Optional.empty();
            }
            return Optional.of(toReference(file, file.getInfraFileId()));
        });
    }

    @Override
    public DccRegistrationCertificateFileReference requireBoundByBusinessFileId(
            Long tenantId, Long businessFileId) {
        DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
        if (file == null || !Objects.equals(file.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        DccRegistrationCertificateFileReference reference = toReference(file, file.getInfraFileId());
        if (!FILE_STATUS_BOUND.equals(file.getStatus())) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        return reference;
    }

    @Override
    public DccRegistrationCertificateFileReference requireCurrentByBusinessFileId(Long tenantId, Long businessFileId) {
        DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
        if (file == null || !Objects.equals(file.getTenantId(), tenantId)) {
            throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
        }
        return toCurrentReference(file, file.getInfraFileId());
    }

    @Override
    public DccRegistrationCertificateFileReference requireCurrentByReference(Long tenantId, Long businessFileId,
                                                                             Long expectedInfraFileId) {
        DccRegistrationCertificateFileReference reference = executeTenantNeutral(() -> {
            DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
            if (file == null) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
            }
            return toCurrentReference(file, expectedInfraFileId);
        });
        if (!Objects.equals(reference.tenantId(), tenantId)) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        return reference;
    }

    @Override
    public DccRegistrationCertificateFileReference requireBoundByReference(
            Long tenantId, Long businessFileId, Long expectedInfraFileId) {
        DccRegistrationCertificateFileReference reference = executeTenantNeutral(() -> {
            DccRegistrationCertificateFileDO file = fileMapper.selectById(businessFileId);
            if (file == null) {
                throw new ServiceException(REGISTRATION_CERTIFICATE_NOT_EXISTS);
            }
            DccRegistrationCertificateFileReference resolved = toReference(file, expectedInfraFileId);
            if (!FILE_STATUS_BOUND.equals(file.getStatus())) {
                throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
            }
            return resolved;
        });
        if (!Objects.equals(reference.tenantId(), tenantId)) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        return reference;
    }

    private DccRegistrationCertificateFileReference toCurrentReference(DccRegistrationCertificateFileDO file,
                                                                       Long expectedInfraFileId) {
        DccRegistrationCertificateFileReference reference = toReference(file, expectedInfraFileId);
        if (!FILE_STATUS_BOUND.equals(file.getStatus())) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        DccRegistrationCertificateVersionDO version = versionMapper.selectById(reference.versionId());
        DccRegistrationCertificateDO certificate = certificateMapper.selectById(version.getCertificateId());
        if (!VERSION_STATUS_CURRENT.equals(version.getStatus())
                || !Objects.equals(certificate.getCurrentVersionId(), version.getId())
                || !MASTER_STATUS_ACTIVE.equals(certificate.getStatus())) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        return reference;
    }

    private DccRegistrationCertificateFileReference toReference(DccRegistrationCertificateFileDO file,
                                                               Long expectedInfraFileId) {
        if (file.getId() == null || file.getTenantId() == null || file.getOwnerId() == null
                || file.getInfraFileId() == null || !Objects.equals(file.getInfraFileId(), expectedInfraFileId)
                || !isSupportedFile(file)) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        Long versionId = resolveVersionId(file);
        DccRegistrationCertificateVersionDO version = versionId == null ? null : versionMapper.selectById(versionId);
        if (version == null || !Objects.equals(version.getTenantId(), file.getTenantId())) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        DccRegistrationCertificateDO certificate = certificateMapper.selectById(version.getCertificateId());
        if (certificate == null || !Objects.equals(certificate.getTenantId(), file.getTenantId())
                || certificate.getOwnerCompanyId() == null) {
            throw new ServiceException(CONTROLLED_FILE_ACCESS_DENIED);
        }
        return new DccRegistrationCertificateFileReference(file.getTenantId(), certificate.getOwnerCompanyId(),
                certificate.getId(), version.getId(), version.getVersionNo(), file.getId(), file.getInfraFileId(),
                version.getStatus(), file.getOriginalName(), file.getMimeType());
    }

    private boolean isSupportedFile(DccRegistrationCertificateFileDO file) {
        return OWNER_TYPE_VERSION.equals(file.getOwnerType())
                && java.util.Set.of(FILE_KIND_REGISTRATION_CERTIFICATE, "CERTIFICATE_ATTACHMENT", "FDA_PRODUCT_DESCRIPTION", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION", "CE_PRODUCT_PROOF_LETTER", "CE_DOC", "CE_IFU", "CE_OTHER_FILE").contains(file.getFileKind())
                || OWNER_TYPE_CHANGE.equals(file.getOwnerType())
                && java.util.Set.of(FILE_KIND_CHANGE_APPROVAL,"CERTIFICATE_ATTACHMENT","CHANGE_MODEL_SPECIFICATION","CHANGE_TECHNICAL_REQUIREMENTS","CHANGE_OTHER_FILE","FDA_PRODUCT_DESCRIPTION", "FDA_PRODUCT_DESCRIPTION_SUMMARY", "FDA_PRODUCT_DESCRIPTION_LABELING", "FDA_PRODUCT_DESCRIPTION_OTHER", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION", "CE_PRODUCT_PROOF_LETTER", "CE_DOC", "CE_IFU", "CE_OTHER_FILE").contains(file.getFileKind())
                || "SUPPORTING_DOCUMENT".equals(file.getOwnerType()) && java.util.Set.of("RENEWAL_ACCEPTANCE_RECEIPT", "RENEWAL_SUPPLEMENT_NOTICE", "CE_RENEWAL_CONTRACT", "CE_RENEWAL_QUOTATION").contains(file.getFileKind());
    }

    private Long resolveVersionId(DccRegistrationCertificateFileDO file) {
        if (OWNER_TYPE_VERSION.equals(file.getOwnerType())) {
            return file.getOwnerId();
        }
        if ("SUPPORTING_DOCUMENT".equals(file.getOwnerType())) {
            return jdbcTemplate.query("""
                    SELECT sd.version_id FROM dcc_registration_certificate_supporting_document sd
                    JOIN dcc_registration_certificate_version v ON v.id=sd.version_id AND v.tenant_id=sd.tenant_id AND v.certificate_id=sd.certificate_id AND v.deleted=0
                    WHERE sd.tenant_id=? AND sd.id=? AND sd.business_file_id=? AND sd.document_type=? AND sd.status='EFFECTIVE' AND sd.deleted=0
                    """, rs -> rs.next() ? rs.getLong(1) : null, file.getTenantId(), file.getOwnerId(), file.getId(), file.getFileKind());
        }
        return jdbcTemplate.query("""
                SELECT source_version_id FROM dcc_registration_certificate_change
                 WHERE tenant_id = ? AND id = ? AND status = 'APPLIED' AND deleted = 0
                """, rs -> rs.next() ? rs.getLong(1) : null, file.getTenantId(), file.getOwnerId());
    }

    private <T> T executeTenantNeutral(Supplier<T> action) {
        boolean oldIgnore = TenantContextHolder.isIgnore();
        try {
            TenantContextHolder.setIgnore(true);
            return action.get();
        } finally {
            TenantContextHolder.setIgnore(oldIgnore);
        }
    }

    private static <T> T require(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "不能为空");
        }
        return value;
    }
}
