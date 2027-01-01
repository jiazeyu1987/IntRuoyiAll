package cn.iocoder.yudao.module.dcc.service.projectcode.folder;

import cn.iocoder.yudao.module.signature.api.*;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class DccFolderSignature implements ElectronicSignatureSubjectAdapter {
    private static final String TYPE = "DCC_PROJECT_FOLDER";
    private record Intent(SignatureSubjectCommand command, SignatureSubjectSnapshot snapshot) {}
    private final ThreadLocal<Intent> locked = new ThreadLocal<>();

    public String moduleCode() { return "DCC_FOLDER"; }
    public Set<SignatureActionDefinition> supportedActions() {
        return Set.of(new SignatureActionDefinition(moduleCode(),"GRANT_BROWSE",TYPE,"GRANT_BROWSE","文件夹浏览授权","1"),
                new SignatureActionDefinition(moduleCode(),"GRANT_DOWNLOAD",TYPE,"GRANT_DOWNLOAD","文件夹下载授权","1"),
                new SignatureActionDefinition(moduleCode(),"MOVE_FILES",TYPE,"MOVE_FILES","批量移动文件","1"),
                new SignatureActionDefinition(moduleCode(),"CREATE",TYPE,"CREATE","新增文件夹","1"),
                new SignatureActionDefinition(moduleCode(),"RENAME",TYPE,"RENAME","编辑文件夹","1"),
                new SignatureActionDefinition(moduleCode(),"MOVE",TYPE,"MOVE","移动文件夹","1"),
                new SignatureActionDefinition(moduleCode(),"DELETE",TYPE,"DELETE","删除空文件夹","1"));
    }

    public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand command) {
        Intent intent = locked.get();
        if (intent == null || !intent.command().equals(command)) throw new IllegalStateException("文件夹签名上下文不匹配");
        return intent.snapshot();
    }

    public Long sign(ElectronicSignatureService signatures, Long actor, String action, String id, String version,
              String snapshot, String reason, String pin) {
        if (pin == null || pin.isBlank()) throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,"请输入本人电子签名 PIN 码");
        var command = new SignatureSubjectCommand(actor,moduleCode(),action,TYPE,id,version,reason);
        locked.set(new Intent(command,new SignatureSubjectSnapshot(TYPE,id,version,snapshot,null,null,null,null,null,null,null)));
        try {
            var result = signatures.sign(new ElectronicSignatureCommand(moduleCode(),action,TYPE,id,version,
                    pin,reason,"DCC:FOLDER:"+version,null,null));
            if (result==null || result.signatureId()==null || result.signatureId()<=0
                    || !"VALID".equals(result.verificationStatus()) || result.signedAt()==null
                    || !version.equals(result.subjectVersion()) || cn.hutool.core.util.StrUtil.hasBlank(
                    result.contentHash(),result.evidenceHash(),result.algorithm(),result.keyVersion(),result.timeEvidenceId())) throw new IllegalStateException("未生成文件夹签名");
            return result.signatureId();
        } finally {
            locked.remove();
        }
    }
}
