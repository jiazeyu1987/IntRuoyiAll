package cn.iocoder.yudao.module.infra.service.file.access;

import java.util.Optional;

public interface BusinessFileAccessProvider {

    String providerId();

    Optional<BusinessFileAccessReference> resolve(Long fileId);

    default Optional<BusinessFileAccessReference> resolve(BusinessFileAccessRequest request) {
        if (request.reviewId() != null) return Optional.empty();
        return resolve(request.fileId());
    }

    boolean supports(BusinessFileAccessOperation operation);

    void assertAllowed(BusinessFileAccessRequest request, BusinessFileAccessReference reference);
}
