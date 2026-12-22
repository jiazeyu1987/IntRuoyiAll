package cn.iocoder.yudao.module.dcc.registrationcertificate.service.file;

import cn.iocoder.yudao.module.dcc.service.file.DccRequestAuditContext;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateDetail;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateFdaMaterials.Selection;

import java.util.List;

public interface DccRegistrationCertificateFileDeliveryService {

    DccRegistrationCertificateFileDownloadResult download(Long tenantId, Long userId, Long businessFileId,
                                                          String attemptKey,
                                                          DccRequestAuditContext auditContext);

    DccRegistrationCertificateFileDownloadResult downloadAtSource(Long tenantId, Long userId, Long businessFileId,
            DccRegistrationCertificateDetail detail, Long sourceSnapshotId, String attemptKey,
            DccRequestAuditContext auditContext);

    record ZipItem(Long businessFileId, DccRegistrationCertificateDetail detail, Long sourceSnapshotId) {}

    byte[] downloadZip(Long tenantId, Long userId, List<ZipItem> items, String attemptKey,
                       DccRequestAuditContext auditContext);

    DccRegistrationCertificateFileDownloadResult downloadFdaPdf(Long tenantId, Long userId,
            DccRegistrationCertificateDetail detail, Selection selection, boolean historical,
            String attemptKey, DccRequestAuditContext auditContext);
}
