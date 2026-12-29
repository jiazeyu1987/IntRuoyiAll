package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/** Only a revision authorized and locked by the import transaction can be signed. */
@Component
public class DccOfflineRevisionSignature implements ElectronicSignatureSubjectAdapter {
    private static final String TYPE = "DCC_CONTROLLED_FILE";
    private static final String ACTION = "OFFLINE_REVISION";
    private static final String REASON = "已完成线下审批，确认提交新版、作废原文件并移至指定目录";
    private record Intent(SignatureSubjectCommand command, SignatureSubjectSnapshot snapshot) {}
    private final ThreadLocal<Intent> locked = new ThreadLocal<>();

    @Override public String moduleCode() { return "DCC_OFFLINE_REVISION"; }

    @Override public Set<SignatureActionDefinition> supportedActions() {
        return Set.of(new SignatureActionDefinition(moduleCode(), ACTION, TYPE, ACTION, "线下升版提交", "1"));
    }

    @Override public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand command) {
        var intent = locked.get();
        if (intent == null || !intent.command().equals(command))
            throw new IllegalStateException("线下升版签名与当前提交不一致");
        return intent.snapshot();
    }

    ElectronicSignatureResult sign(ElectronicSignatureService signatures, Long actor, Long fileId,
            String payloadHash, Map<String,Object> facts, String credential) {
        String id = fileId.toString();
        var command = new SignatureSubjectCommand(actor, moduleCode(), ACTION, TYPE, id, payloadHash, REASON);
        var snapshot = new SignatureSubjectSnapshot(TYPE, id, payloadHash, JsonUtils.toJsonString(facts),
                null, null, null, null, null, null, null);
        locked.set(new Intent(command, snapshot));
        try {
            var result = signatures.sign(new ElectronicSignatureCommand(moduleCode(), ACTION, TYPE, id,
                    payloadHash, credential, REASON, "DCC:OFFLINE:" + payloadHash, null, null));
            if (result == null || result.signatureId() == null || result.signatureId() <= 0
                    || !"VALID".equals(result.verificationStatus()) || result.signedAt() == null
                    || !payloadHash.equals(result.subjectVersion())
                    || result.contentHash() == null || result.contentHash().isBlank())
                throw new IllegalStateException("线下升版电子签名未成功保存");
            return result;
        } finally {
            locked.remove();
        }
    }
}
