package cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest;

import java.util.List;
import java.util.Map;

public record DccRegistrationCertificateAccessRequestCommand(
        Long certificateId,
        String requestType,
        String purpose,
        Long projectCodeId,
        List<Long> businessFileIds,
        Map<Long, String> fileRevisions) {
    public DccRegistrationCertificateAccessRequestCommand(Long certificateId, String requestType, String purpose,
                                                           Long projectCodeId, List<Long> businessFileIds) {
        this(certificateId, requestType, purpose, projectCodeId, businessFileIds, null);
    }
}
