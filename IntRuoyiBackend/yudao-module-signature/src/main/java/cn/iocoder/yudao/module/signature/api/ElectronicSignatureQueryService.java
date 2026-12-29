package cn.iocoder.yudao.module.signature.api;

import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;

import java.util.List;

public interface ElectronicSignatureQueryService {

    record Inspection(ElectronicSignatureEvidenceDTO evidence, ElectronicSignatureVerificationDTO verification) {}

    /** Read the exact same tenant-owned snapshot for display, verification and export. */
    Inspection inspect(Long signatureId);

    ElectronicSignatureEvidenceDTO getById(Long signatureId);

    List<ElectronicSignatureEvidenceDTO> listBySubject(String moduleCode, String subjectType, String subjectId);

    ElectronicSignatureVerificationDTO verifyEvidence(Long signatureId);

}
