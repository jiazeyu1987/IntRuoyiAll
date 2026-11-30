package cn.iocoder.yudao.module.mes.service.pro.batchrecord;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.infra.service.file.access.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Lazy;
import java.util.*;
@Service
public class MesReleasedAttachmentBusinessFileAccessProvider implements BusinessFileAccessProvider {
    private final MesReleasedAttachmentFileMapper files;
    private final MesReleasedRecordCorrectionService corrections;
    public MesReleasedAttachmentBusinessFileAccessProvider(MesReleasedAttachmentFileMapper files, @Lazy MesReleasedRecordCorrectionService corrections) {
        this.files=files; this.corrections=corrections;
    }
    @Override public String providerId() { return "mes-released-attachment"; }
    @Override public Optional<BusinessFileAccessReference> resolve(Long fileId) {
        var rows=files.selectList(new LambdaQueryWrapperX<MesReleasedAttachmentFileDO>().eq(MesReleasedAttachmentFileDO::getFileId,fileId));
        if(rows.isEmpty()) return Optional.empty();
        if(rows.size()!=1) throw new IllegalStateException("更正附件归属不唯一。");
        var row=rows.get(0);
        return Optional.of(new BusinessFileAccessReference(providerId(),"MES_RELEASED_ATTACHMENT",row.getId(),
                "RELEASED-"+row.getFileId()+"-"+row.getSha256(),row.getTenantId(),null));
    }
    @Override public boolean supports(BusinessFileAccessOperation operation) {
        return operation==BusinessFileAccessOperation.PREVIEW || operation==BusinessFileAccessOperation.ONLYOFFICE_PREVIEW;
    }
    @Override public void assertAllowed(BusinessFileAccessRequest request, BusinessFileAccessReference reference) {
        if(request==null || !supports(request.operation()) || request.userId()==null || request.serviceIdentity()!=null
                || !Objects.equals(request.userId(),SecurityFrameworkUtils.getLoginUserId())
                || !Objects.equals(reference.tenantId(),TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(resolve(request.fileId()).orElseThrow(),reference))
            throw new IllegalArgumentException("更正附件预览身份、租户或正式归属不一致。");
        var row=files.selectById(reference.businessId());
        corrections.list(row.getBatchId());
    }
}
