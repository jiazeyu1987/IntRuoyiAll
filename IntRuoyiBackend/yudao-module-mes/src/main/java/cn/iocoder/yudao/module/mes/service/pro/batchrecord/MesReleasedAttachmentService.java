package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDossierFileMapper;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesDossierUploadStagingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;

@Service @RequiredArgsConstructor
public class MesReleasedAttachmentService {
    private final MesReleasedRecordCorrectionService corrections;
    private final MesDossierUploadStagingService staging;
    private final MesReleasedAttachmentFileMapper files;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private final MesProcessPoolActiveOrderDossierFileMapper originals;
    private final PlatformTransactionManager transactions;

    public List<MesReleasedAttachmentFileDO> versions(Long batchId) {
        corrections.list(batchId);
        return files.selectList(new LambdaQueryWrapperX<MesReleasedAttachmentFileDO>()
                .eq(MesReleasedAttachmentFileDO::getBatchId, batchId).orderByAsc(MesReleasedAttachmentFileDO::getId));
    }
    public void upload(Long batchId, Long activeOrderId, String category, Long source, Integer revision,
                       String reason, String password, String name, String type, byte[] content) {
        if (batchId == null || batchId <= 0 || activeOrderId == null || activeOrderId <= 0
                || revision == null || revision < 0 || reason == null || reason.isBlank() || reason.length() > 512
                || password == null || password.isBlank() || category == null
                || !MesReleasedAttachmentFieldProvider.CATEGORIES.contains(category) || source == null || source < 0
                || name == null || name.isBlank() || type == null || type.isBlank() || content == null || content.length == 0)
            throw ServiceExceptionUtil.invalidParamException("文件类别、替换对象、文件名、文件类型及内容必须完整。");
        var tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> requireContext(batchId, activeOrderId, category, source));
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        var staged = staging.upload(actor, activeOrderId, category, name, type, content);
        tx.executeWithoutResult(status -> {
            requireContext(batchId, activeOrderId, category, source);
            var stored = staged.file();
            if (stored == null || stored.getId() == null || stored.getConfigId() == null
                    || stored.getPath() == null || stored.getPath().isBlank()
                    || stored.getUrl() == null || stored.getUrl().isBlank()
                    || !Objects.equals(stored.getSize(), (long) content.length)
                    || !Objects.equals(stored.getName(), name) || !Objects.equals(stored.getType(), type))
                throw new IllegalStateException("文件存储返回的更正文件元数据不完整或不一致。");
            var row = new MesReleasedAttachmentFileDO();
            row.setBatchId(batchId); row.setActiveOrderId(activeOrderId); row.setCategoryKey(category);
            row.setSourceAttachmentId(source); row.setActorId(actor); row.setFileId(staged.file().getId());
            row.setFileName(staged.file().getName()); row.setContentType(staged.file().getType());
            row.setSha256(cn.hutool.crypto.digest.DigestUtil.sha256Hex(content));
            if (files.insert(row) != 1) throw new IllegalStateException("文件更正版本登记失败。");
            corrections.change(new MesReleasedRecordCorrectionService.Change(batchId,
                    MesReleasedRecordCorrectionService.key(MesReleasedAttachmentFieldProvider.identity(category, source)), revision,
                    Map.of("attachmentVersionId", row.getId()), reason, password));
            staging.bind(staged, actor, activeOrderId);
        });
    }
    private void requireContext(Long batchId, Long order, String category, Long source) {
        corrections.requireWritableBatch(batchId);
        var bindings = applications.selectList(new LambdaQueryWrapperX<MesProcessPoolActiveOrderReleaseApplicationDO>()
                .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getBatchExecutionId, batchId)
                .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getActiveOrderId, order));
        if (bindings.size() != 1) throw ServiceExceptionUtil.invalidParamException("批次与活跃订单没有唯一正式绑定。");
        if (source > 0) {
            var original = originals.selectById(source);
            if (original == null || !Objects.equals(original.getActiveOrderId(), order) || !Objects.equals(original.getCategoryKey(), category))
                throw ServiceExceptionUtil.invalidParamException("被替换文件不属于当前订单或文件类别。");
        }
    }
}
