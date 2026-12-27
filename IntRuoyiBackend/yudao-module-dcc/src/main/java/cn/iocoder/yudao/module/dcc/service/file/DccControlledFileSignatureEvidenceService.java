package cn.iocoder.yudao.module.dcc.service.file;

public interface DccControlledFileSignatureEvidenceService {

    DccControlledFileSignatureEvidence createEvidence(DccControlledFileSignatureEvidenceCreateReq req);
    DccControlledFileSignatureEvidence prepareSigningIntent(DccControlledFileSignatureEvidenceCreateReq req);
    DccControlledFileSignatureEvidence createDelayedSigningIntent(DccControlledFileSignatureEvidenceCreateReq req);
}
