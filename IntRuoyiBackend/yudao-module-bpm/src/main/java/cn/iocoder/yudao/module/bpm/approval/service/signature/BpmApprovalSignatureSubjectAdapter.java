package cn.iocoder.yudao.module.bpm.approval.service.signature;

import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewContext;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.SignatureActionDefinition;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectSnapshot;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;

@Component
public class BpmApprovalSignatureSubjectAdapter implements ElectronicSignatureSubjectAdapter {

    private static final String SUBJECT_TYPE = ApprovalSignatureRecordServiceImpl.SUBJECT_TYPE;
    private static final String POLICY_VERSION = "bpm-approval-signature-v1";

    @Override
    public String moduleCode() {
        return ApprovalSignatureRecordServiceImpl.MODULE_CODE;
    }

    @Override
    public Set<SignatureActionDefinition> supportedActions() {
        return Set.of(
                new SignatureActionDefinition(moduleCode(), "APPROVE", SUBJECT_TYPE,
                        "APPROVE", "审批通过", POLICY_VERSION),
                new SignatureActionDefinition(moduleCode(), "REJECT", SUBJECT_TYPE,
                        "REJECT", "审批驳回", POLICY_VERSION)
        );
    }

    @Override
    public Set<SignatureActionDefinition> authenticatedActions() {
        return Set.of(centerAction("APPROVE"), centerAction("REJECT"));
    }

    public static SignatureActionDefinition centerAction(String action) {
        return new SignatureActionDefinition(ApprovalSignatureRecordServiceImpl.MODULE_CODE, action,
                SUBJECT_TYPE, action, "审批确认", "approval-content-v1");
    }

    @Override
    public boolean isReasonRequired(String actionCode, String subjectType) {
        return !("APPROVE".equals(actionCode) && SUBJECT_TYPE.equals(subjectType));
    }

    @Override
    public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand command) {
        DecodedSubject decoded = decodeSubjectId(command.subjectId());
        var content = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        content.put("adapter", "BPM_APPROVAL");
        content.put("moduleCode", value(decoded.moduleCode()));
        content.put("sourceTaskType", value(decoded.sourceTaskType()));
        content.put("sourceTaskId", value(decoded.sourceTaskId()));
        content.put("businessKey", value(decoded.businessKey()));
        content.put("processInstanceId", value(decoded.processInstanceId()));
        content.put("reviewResult", value(command.actionCode()));
        content.put("reason", value(command.reason()));
        content.put("signatureImagePayloadHash", decoded.signatureImagePayloadHash());
        if (decoded.delegationRound() != null) {
            content.put("delegationRound", decoded.delegationRound());
        }
        if (decoded.handwriting() != null) {
            content.set("handwriting", JsonUtils.parseTree(JsonUtils.toJsonString(decoded.handwriting())));
        }
        String canonicalJson = JsonUtils.toJsonString(content);
        return new SignatureSubjectSnapshot(SUBJECT_TYPE, command.subjectId(), subjectVersion(command.subjectId()),
                canonicalJson, null, null, null, decoded.processInstanceId(), decoded.sourceTaskId(),
                decoded.sourceTaskType(), null);
    }

    static String encodeSubjectId(ApprovalTaskReviewContext context, ApprovalSignatureImageSnapshot imageSnapshot) {
        return encode(new DecodedSubject(context.getModuleCode().name(), context.getSourceTaskType(),
                context.getSourceTaskId(), context.getBusinessKey(), context.getProcessInstanceId(),
                ApprovalSignatureRecordServiceImpl.sha256(ApprovalSignatureRecordServiceImpl.signatureImagePayload(imageSnapshot)),
                context.getDelegationRound(), context.getHandwriting()));
    }

    /** 非流程待办不携带流程实例、委派轮次或流程手写图，验证与签署共用同一编码。 */
    public static boolean matchesStandaloneTask(String subjectId, String module, String taskType, String taskId,
                                                String businessKey, String imageHash) {
        return imageHash != null && imageHash.matches("[0-9a-f]{64}")
                && encode(new DecodedSubject(module, taskType, taskId, businessKey, null, imageHash, null, null))
                        .equals(subjectId);
    }

    private static String encode(DecodedSubject subject) {
        String payload = String.join("\n", value(subject.moduleCode()), value(subject.sourceTaskType()),
                value(subject.sourceTaskId()), value(subject.businessKey()), value(subject.processInstanceId()),
                subject.signatureImagePayloadHash(), value(subject.delegationRound()),
                subject.handwriting() == null ? "" : JsonUtils.toJsonString(subject.handwriting()));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    static String subjectVersion(String subjectId) {
        return ApprovalSignatureRecordServiceImpl.sha256(subjectId);
    }

    private static DecodedSubject decodeSubjectId(String subjectId) {
        String payload = new String(Base64.getUrlDecoder().decode(subjectId), StandardCharsets.UTF_8);
        String[] values = payload.split("\n", -1);
        if (values.length != 8) {
            throw new IllegalArgumentException("BPM_APPROVAL_SIGNATURE_SUBJECT_INVALID");
        }
        return new DecodedSubject(values[0], values[1], emptyToNull(values[2]), emptyToNull(values[3]),
                emptyToNull(values[4]), values[5], emptyToNull(values[6]),
                values[7].isEmpty() ? null : JsonUtils.parseObject(values[7], ApprovalTaskReviewContext.Handwriting.class));
    }

    private static String value(String value) {
        return value == null ? "" : value.trim();
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record DecodedSubject(String moduleCode, String sourceTaskType, String sourceTaskId, String businessKey,
                                  String processInstanceId, String signatureImagePayloadHash, String delegationRound,
                                  ApprovalTaskReviewContext.Handwriting handwriting) {
    }

}
