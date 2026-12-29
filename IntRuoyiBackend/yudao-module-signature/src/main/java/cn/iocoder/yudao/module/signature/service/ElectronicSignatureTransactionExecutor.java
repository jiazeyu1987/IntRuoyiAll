package cn.iocoder.yudao.module.signature.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Package-private. Only the signing service may commit a fully authorized, authenticated action. */
record ElectronicSignatureTransactionExecutor(ElectronicSignatureRecordMapper records, GxpAuditService audit) {
    private static final Set<String> RESERVED = Set.of("evidenceFormatVersion", "commandHashVersion",
            "signatureIdentity", "signatureTime", "signatureImage", "nodePosition");
    private static final DateTimeFormatter SECONDS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss");
    private static final DateTimeFormatter MICROS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS");

    record Signer(AuthorizedSignatureIdentity identity, Long operatorId, String method, JsonNode image) {}

    ElectronicSignatureResult executeAuthenticated(ElectronicSignatureCommand command, SignatureSubjectSnapshot subject,
            SignatureActionDefinition action, Signer signer, LocalDateTime signedAt, boolean micros, String requestHash) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        LocalDateTime completedAt = SignatureBusinessTime.validate(command, signedAt);
        if (!(JsonUtils.parseTree(subject.canonicalContentJson()) instanceof ObjectNode content)) {
            throw new IllegalArgumentException("SIGNATURE_CONTENT_INVALID");
        }
        for (String key : RESERVED) {
            if (content.has(key)) throw new IllegalArgumentException("SIGNATURE_RESERVED_CONTENT_KEY: " + key);
        }
        var identity = signer.identity();
        String source = micros ? "SERVER_MICROS_CLOCK" : "SERVER_CLOCK";
        String timeText = signedAt.format(micros ? MICROS : SECONDS);
        content.put("evidenceFormatVersion", "V2").put("commandHashVersion", "V2");
        content.putObject("signatureIdentity")
                .put("domain", identity.domain()).put("signerId", identity.signerId().toString())
                .put("displayName", identity.displayName()).put("operatorId", signer.operatorId().toString())
                .put("tenantId", tenant.toString());
        content.putObject("signatureTime").put("localDateTime", timeText).put("zoneId", "Asia/Shanghai")
                .put("precision", micros ? "MICROSECOND" : "SECOND").put("source", source);
        content.set("signatureImage", signer.image().deepCopy());
        content.putObject("nodePosition").put("applicability", subject.taskId() == null ? "NOT_APPLICABLE" : "TASK_CONTEXT")
                .put("taskId", subject.taskId()).put("nodeCode", subject.nodeCode()).put("processInstanceId", subject.processInstanceId());

        String canonical = ElectronicSignatureV2Protocol.canonical(content);
        String before = ElectronicSignatureJsonCanonicalizer.canonicalize(subject.beforeContentJson());
        String after = ElectronicSignatureJsonCanonicalizer.canonicalize(subject.afterContentJson());
        var row = ElectronicSignatureRecordDO.builder()
                .moduleCode(command.moduleCode()).actionCode(command.actionCode())
                .subjectType(subject.subjectType()).subjectId(subject.subjectId()).subjectVersion(subject.subjectVersion())
                .actorId(identity.signerId()).meaningCode(action.meaningCode()).meaningLabel(action.meaningLabel())
                .reason(command.reason()).signedAt(signedAt).businessOccurredAt(completedAt)
                .timeEvidenceId(source + ":" + timeText).authenticationMethod(signer.method())
                .canonicalContentJson(canonical).contentHash(DigestUtil.sha256Hex(canonical))
                .beforeContentJson(before).beforeContentHash(before == null ? null : DigestUtil.sha256Hex(before))
                .afterContentJson(after).afterContentHash(after == null ? null : DigestUtil.sha256Hex(after))
                .fieldDiffJson(ElectronicSignatureJsonCanonicalizer.canonicalize(subject.fieldDiffJson()))
                .algorithm("SHA-256").keyVersion("digest-format-v2").policyVersion(action.policyVersion())
                .verificationStatus("VALID").idempotencyKey(command.idempotencyKey()).commandHash(requestHash)
                .processInstanceId(subject.processInstanceId()).taskId(subject.taskId())
                .nodeCode(subject.nodeCode()).nodeOrder(subject.nodeOrder())
                .evidenceFormatVersion("V2").commandHashVersion("V2").build();
        row.setTenantId(tenant);
        row.setEvidenceHash(ElectronicSignatureV2Protocol.hash(ElectronicSignatureV2Protocol.evidence(row, content)));
        if (records.insert(row) != 1 || row.getId() == null || row.getId() <= 0) {
            throw new IllegalStateException("SIGNATURE_INSERT_FAILED");
        }
        appendCreation(row);
        return result(row);
    }

    static ElectronicSignatureResult result(ElectronicSignatureRecordDO row) {
        return new ElectronicSignatureResult(row.getId(), row.getVerificationStatus(), row.getSignedAt(), row.getBusinessOccurredAt(),
                row.getTimeEvidenceId(), row.getSubjectVersion(), row.getContentHash(),
                row.getEvidenceHash(), row.getAlgorithm(), row.getKeyVersion());
    }

    private void appendCreation(ElectronicSignatureRecordDO row) {
        boolean receipt = SignatureCreationProtocolRegistry.isFileReceipt(row.getModuleCode(), row.getSubjectType(), row.getActionCode());
        var protocol = SignatureCreationProtocolRegistry.require(row.getEvidenceFormatVersion());
        audit.append(GxpAuditCommand.builder()
                .operationId(receipt ? "signature.dcc.distribution-receipt.create" : protocol.operationId())
                .subjectId(SignatureCreationProtocolRegistry.auditSubject(receipt, row.getSubjectType(), row.getSubjectId()))
                .subjectVersion(row.getSubjectVersion()).reason(row.getReason())
                .beforeState(GxpAuditStateEnvelope.builder().state("NO_SIGNATURE_RECORD")
                        .objectVersion(row.getSubjectVersion()).canonicalJson("{}").build())
                .afterState(GxpAuditStateEnvelope.builder().state("ELECTRONIC_SIGNATURE_RECORDED")
                        .objectVersion(row.getSubjectVersion()).canonicalJson(JsonUtils.toJsonString(afterState(row))).build())
                .idempotencyKey(SignatureCreationProtocolRegistry.auditKey(receipt, row.getIdempotencyKey()))
                .source(protocol.sourceLocator()).sourceType(protocol.sourceType()).sourceLocator(protocol.sourceLocator())
                .signatureRecordId(row.getId().toString()).signatureContentHash(row.getContentHash()).build());
    }

    static Map<String, Object> afterState(ElectronicSignatureRecordDO r) {
        var state = new LinkedHashMap<String, Object>();
        state.put("signatureId", r.getId());
        state.put("moduleCode", r.getModuleCode());
        state.put("actionCode", r.getActionCode());
        state.put("subjectType", r.getSubjectType());
        state.put("subjectId", r.getSubjectId());
        state.put("subjectVersion", r.getSubjectVersion());
        state.put("actorId", r.getActorId());
        state.put("meaningCode", r.getMeaningCode());
        state.put("meaningLabel", r.getMeaningLabel());
        state.put("reason", r.getReason());
        state.put("signedAt", r.getSignedAt());
        state.put("authenticationMethod", r.getAuthenticationMethod());
        state.put("contentHash", r.getContentHash());
        state.put("beforeContentHash", r.getBeforeContentHash());
        state.put("afterContentHash", r.getAfterContentHash());
        state.put("evidenceHash", r.getEvidenceHash());
        state.put("policyVersion", r.getPolicyVersion());
        state.put("verificationStatus", r.getVerificationStatus());
        state.put("processInstanceId", r.getProcessInstanceId());
        state.put("taskId", r.getTaskId());
        state.put("nodeCode", r.getNodeCode());
        state.put("nodeOrder", r.getNodeOrder());
        state.put("evidenceFormatVersion", r.getEvidenceFormatVersion());
        state.put("commandHashVersion", r.getCommandHashVersion());
        SignatureBusinessTime.addTo(state, r.getBusinessOccurredAt());
        return state;
    }
}
