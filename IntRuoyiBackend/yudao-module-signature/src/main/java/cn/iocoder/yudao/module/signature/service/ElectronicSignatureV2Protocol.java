package cn.iocoder.yudao.module.signature.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ElectronicSignatureV2Protocol {
    private ElectronicSignatureV2Protocol() { }
    public static String canonical(Object value) { return ElectronicSignatureJsonCanonicalizer.canonicalize(JsonUtils.toJsonString(value)); }
    public static String hash(Object value) { return DigestUtil.sha256Hex(canonical(value)); }
    public static String requestHash(AuthenticatedSignatureRequest request, AuthenticatedSigner signer) {
        return requestHash(request.command(), request.stableSubjectKey(), signer.tenantId(), signer.operatorId(),
                signer.domain(), signer.actorId());
    }

    static String requestHash(cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand command,
            JsonNode subjectKey, Long tenant, Long operator, String domain, Long actor) {
        var envelope = new LinkedHashMap<String, Object>();
        envelope.put("commandHashVersion", "V2");
        envelope.put("tenantId", tenant.toString());
        envelope.put("operatorId", operator.toString());
        envelope.put("identityDomain", domain);
        envelope.put("actorId", actor.toString());
        envelope.put("moduleCode", command.moduleCode());
        envelope.put("actionCode", command.actionCode());
        envelope.put("subjectType", command.subjectType());
        envelope.put("stableSubjectKey", subjectKey);
        envelope.put("expectedSubjectVersion", command.expectedSubjectVersion());
        envelope.put("reason", command.reason());
        envelope.put("idempotencyKey", command.idempotencyKey());
        envelope.put("businessOccurredAt", command.businessOccurredAt());
        envelope.put("businessTimeZone", command.businessTimeZone());
        return hash(envelope);
    }
    public static Map<String, Object> evidence(ElectronicSignatureRecordDO r, JsonNode content) {
        var values = new LinkedHashMap<String, Object>();
        values.put("evidenceFormatVersion", "V2");
        values.put("tenantId", r.getTenantId().toString());
        values.put("actorIdentity", content.get("signatureIdentity"));
        values.put("moduleCode", r.getModuleCode());
        values.put("actionCode", r.getActionCode());
        values.put("subjectType", r.getSubjectType());
        values.put("subjectId", r.getSubjectId());
        values.put("subjectVersion", r.getSubjectVersion());
        values.put("meaningCode", r.getMeaningCode());
        values.put("meaningLabel", r.getMeaningLabel());
        values.put("reason", r.getReason());
        values.put("signatureTime", content.get("signatureTime"));
        values.put("timeEvidenceId", r.getTimeEvidenceId());
        values.put("authenticationMethod", r.getAuthenticationMethod());
        values.put("contentHash", r.getContentHash());
        values.put("beforeContentHash", r.getBeforeContentHash());
        values.put("afterContentHash", r.getAfterContentHash());
        values.put("beforeContentJson", tree(r.getBeforeContentJson()));
        values.put("afterContentJson", tree(r.getAfterContentJson()));
        values.put("fieldDiffJson", tree(r.getFieldDiffJson()));
        values.put("processInstanceId", r.getProcessInstanceId());
        values.put("taskId", r.getTaskId());
        values.put("nodeCode", r.getNodeCode());
        values.put("nodeOrder", r.getNodeOrder());
        values.put("algorithm", "SHA-256");
        values.put("keyVersion", "digest-format-v2");
        values.put("policyVersion", r.getPolicyVersion());
        values.put("captureStatus", "RECORDED");
        SignatureBusinessTime.addTo(values, r.getBusinessOccurredAt());
        return values;
    }
    private static JsonNode tree(String value) { return value == null ? null : JsonUtils.parseTree(value); }
}
