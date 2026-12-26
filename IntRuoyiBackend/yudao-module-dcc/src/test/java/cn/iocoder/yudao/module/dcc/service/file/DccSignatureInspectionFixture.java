package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureEvidenceDTO;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureVerificationDTO;

import java.time.LocalDateTime;
import java.util.List;

/** Explicit unified query boundary for tests of DCC-specific HMAC, lifecycle and PDF behavior. */
final class DccSignatureInspectionFixture {
    private DccSignatureInspectionFixture() {}

    static ElectronicSignatureEvidenceDTO readback(ElectronicSignatureCommand command, ElectronicSignatureResult result,
                                                    DccControlledFileSignatureEvidenceCreateReq request,
                                                    DccControlledFileSignatureEvidence evidence) {
        var body = JsonUtils.parseTree("{}").deepCopy();
        var content = (com.fasterxml.jackson.databind.node.ObjectNode) body;
        content.put("serverSignedAt", result.signedAt().toString());
        content.put("controlledFileId", request.getControlledFileId().toString());
        content.putObject("signatureImage").putObject("snapshot")
                .put("imageId", request.getSignatureImageId()).put("sha256", request.getSignatureImageSha256());
        content.set("derivedSignatureEvidence", JsonUtils.parseTree(JsonUtils.toJsonString(evidence)));
        if (request.getAssignment() != null) {
            content.set("assignment", JsonUtils.parseTree(JsonUtils.toJsonString(request.getAssignment())));
        }
        return new ElectronicSignatureEvidenceDTO(result.signatureId(), command.moduleCode(), command.actionCode(),
                command.subjectType(), command.subjectId(), command.expectedSubjectVersion(), request.getSignerUserId(),
                request.getMeaningCode(), "文件审核", command.reason(), result.signedAt(), result.timeEvidenceId(),
                "SESSION_PLUS_" + request.getAuthenticationMethod(), result.contentHash(), result.evidenceHash(),
                result.algorithm(), result.keyVersion(), "P1", result.verificationStatus(), request.getProcessInstanceId(),
                request.getTaskId(), null, null, content.toString(), null, null, null, request.getSignerNickname(),
                "Asia/Shanghai", null, "V2");
    }

    static ElectronicSignatureQueryService.Inspection inspection(DccControlledFileSignatureDO row, String status) {
        return inspection(row, status, row.getProcessInstanceId());
    }

    static ElectronicSignatureQueryService.Inspection inspection(DccControlledFileSignatureDO row, String status,
                                                                  String signedProcessId) {
        Long id = row.getId();
        var body = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.parseTree("{}");
        body.put("controlledFileId", String.valueOf(row.getControlledFileId()));
        body.putObject("signatureImage").put("state", row.getSignatureImageId() == null ? "NOT_REQUIRED" : "CAPTURED");
        body.putObject("derivedSignatureEvidence").put("fileNumberSnapshot", row.getFileNumberSnapshot())
                .put("processInstanceId", signedProcessId);
        String content = body.toString();
        var evidence = new ElectronicSignatureEvidenceDTO(id, "DCC", row.getActionType(), "DCC_CONTROLLED_FILE",
                "fixture-" + id, "version", row.getActorId(), row.getMeaningCode(), "文件审核", row.getComment(),
                row.getSignedAt(), "SERVER_CLOCK", "SESSION_PLUS_PASSWORD", "body", "hash", "SHA-256",
                "digest-format-v2", "P1", "VALID", row.getProcessInstanceId(), row.getTaskId(), null, null,
                content, null, null, null, row.getActorNicknameSnapshot(), "Asia/Shanghai", row.getBusinessOccurredAt(), "V2");
        var verification = new ElectronicSignatureVerificationDTO(id, status, "body", "body", "hash", "hash",
                "SHA-256", "digest-format-v2", "LOCAL_DIGEST_TIME_AND_CREATION_AUDIT", "CONSISTENT",
                "CONSISTENT", "SERVER_CLOCK", "NOT_BOUND", "CONSISTENT", List.of(), LocalDateTime.now(), "V2");
        return new ElectronicSignatureQueryService.Inspection(evidence, verification);
    }
}
