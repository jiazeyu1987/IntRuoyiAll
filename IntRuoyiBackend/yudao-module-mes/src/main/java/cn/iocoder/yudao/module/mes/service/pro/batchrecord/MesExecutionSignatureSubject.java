package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionArchiveDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrRecordChangeEventDO;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_ARCHIVE_SEAL;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_RECORD_CHANGE_REQUEST;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService.ACTION_SUBMIT;

/** 仅使用服务端锁定的业务记录构造签署对象。重试同一版本时不产生新的随机标识。 */
public record MesExecutionSignatureSubject(String action, Long executionId, String subjectId) {

    static MesExecutionSignatureSubject submission(MesProBatchRecordExecutionDO execution, Long workTaskId) {
        requireFields(execution.getId(), execution.getFieldAuditRevision(), execution.getFieldAuditHeadHash(),
                execution.getCellValuesHash());
        String id = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(execution.getId(), ACTION_SUBMIT,
                null, null, null, null, null, null, null, workTaskId == null ? null : "FILL_TASK",
                workTaskId, null, null, execution.getFieldAuditRevision(), execution.getFieldAuditHeadHash(),
                execution.getCellValuesHash(), null);
        return new MesExecutionSignatureSubject(ACTION_SUBMIT, execution.getId(), id);
    }

    static MesExecutionSignatureSubject archive(MesProBatchRecordExecutionArchiveDO archive, String fileSha256) {
        requireFields(archive.getExecutionId(), archive.getFieldAuditRevision(), archive.getFieldAuditHeadHash(),
                archive.getCellValuesHash());
        if (archive.getId() == null || archive.getId() <= 0 || archive.getArchiveVersion() == null
                || archive.getArchiveVersion() <= 0 || StrUtil.hasBlank(archive.getArtifactType(), fileSha256)) {
            throw new IllegalArgumentException("归档封存缺少归档编号、版本、文件类型或文件摘要");
        }
        String id = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(archive.getExecutionId(), ACTION_ARCHIVE_SEAL,
                null, null, null, null, null, null, null, "EXECUTION_ARCHIVE", archive.getId(),
                archive.getArtifactType(), null, archive.getFieldAuditRevision(), archive.getFieldAuditHeadHash(),
                archive.getCellValuesHash(), null);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("archiveVersion", archive.getArchiveVersion());
        context.put("fileSha256", fileSha256);
        return new MesExecutionSignatureSubject(ACTION_ARCHIVE_SEAL, archive.getExecutionId(),
                MesBatchRecordSignatureSubjectAdapter.withBusinessContext(id, context));
    }

    static MesExecutionSignatureSubject change(MesProEdhrRecordChangeEventDO event, Long approverId) {
        boolean batch = "BATCH".equals(event.getTargetScope());
        if (event.getId() == null || event.getId() <= 0 || approverId == null || approverId <= 0
                || (batch && (event.getBatchExecutionId() == null || event.getBatchExecutionId() <= 0))
                || StrUtil.hasBlank(event.getChangeType(), event.getChangeCode(), event.getReasonCategory(),
                        event.getReasonText()) || (!batch && (!"EXECUTION".equals(event.getTargetScope())
                        || event.getExecutionId() == null || event.getExecutionId() <= 0))) {
            throw new IllegalArgumentException("记录变更签名缺少申请轮次、对象、审批人或原因");
        }
        Long executionId = batch ? 0L : event.getExecutionId();
        String id = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(executionId, ACTION_RECORD_CHANGE_REQUEST,
                null, null, null, null, null, null, null, "RECORD_CHANGE", event.getId(),
                event.getChangeCode(), null, null, null, null, null);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("batchExecutionId", event.getBatchExecutionId());
        context.put("targetScope", event.getTargetScope());
        context.put("changeType", event.getChangeType());
        context.put("approverUserId", approverId);
        // 原因说明可达 500 个汉字，签署其完整内容摘要，避免截断签署对象。
        context.put("requestHash", DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(
                event.getReasonCategory(), event.getReasonText(), event.getSourceArchiveId(),
                event.getPreviousHeadHash(), event.getPreviousArchiveHash()))));
        return new MesExecutionSignatureSubject(ACTION_RECORD_CHANGE_REQUEST, executionId,
                MesBatchRecordSignatureSubjectAdapter.withBusinessContext(id, context));
    }

    private static void requireFields(Long executionId, Long revision, String head, String cells) {
        if (executionId == null || executionId <= 0 || revision == null || revision < 0 || StrUtil.hasBlank(head, cells)) {
            throw new IllegalArgumentException("批记录签署缺少执行编号或字段版本证据");
        }
    }
}
