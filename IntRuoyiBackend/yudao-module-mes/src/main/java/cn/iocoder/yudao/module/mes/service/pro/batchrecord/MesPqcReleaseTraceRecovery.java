package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchProvisioningRecordMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只重投已提交、尚未交付的完工事件。不能用同工单的最新回执替换原批次的证据。 */
@Service
@RequiredArgsConstructor
public class MesPqcReleaseTraceRecovery {
    private final MesProEdhrBatchExecutionOriginMapper origins;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrBatchProvisioningRecordMapper provisioning;
    private final MesTeamLeaderActiveOrderCompletionFlow6ReceiptPort receipts;
    private final MesProEdhrBatchTraceTxCApplicationService delivery;

    public boolean resumeIfMissing(MesProcessPoolActiveOrderReleaseApplicationDO application, Long actor) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        Long batchId = application.getBatchExecutionId();
        if (!tenant.equals(application.getTenantId()) || actor == null || batchId == null
                || application.getWorkOrderId() == null || application.getActiveOrderId() == null) {
            throw invalidParamException("放行申请与当前租户或批次不一致");
        }
        var existing = origins.selectListByBatchExecutionId(batchId);
        if (existing.size() == 1) return false; // The normal reader still verifies the full relationship.
        if (!existing.isEmpty()) throw invalidParamException("该批次存在多条完工来源，请核对批次追溯记录");
        var record = provisioning.selectByBatchExecutionId(tenant, batchId);
        var batch = batches.selectById(batchId);
        String pending = MesBatchProvisioningStatus.BATCH_PROVISIONING.name();
        if (record == null || batch == null || !tenant.equals(record.getTenantId()) || !tenant.equals(batch.getTenantId())
                || !batchId.equals(record.getBatchExecutionId()) || !batchId.equals(batch.getId())
                || !pending.equals(record.getStatus()) || !pending.equals(batch.getProvisioningStatus())
                || record.getErrorCode() != null || record.getMappingEventId() != null || record.getMappingIdempotencyKey() != null
                || !"ACTIVE_ORDER_COMPLETION".equals(record.getEntryType())
                || !Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CREATED)
                || batch.getSupersededByBatchExecutionId() != null
                || !application.getWorkOrderId().equals(batch.getWorkOrderId())
                || !Objects.equals(application.getBatchCode(), batch.getBatchCode())
                || !Objects.equals(application.getRouteId(), batch.getRouteId())
                || !Objects.equals(application.getRouteVersionId(), batch.getRouteVersionId())) {
            throw invalidParamException("批次追溯未就绪，请核对原批次和完工来源");
        }
        String credential = record.getSourceCredentialId();
        long receiptId;
        try {
            receiptId = Long.parseLong(credential);
        } catch (NumberFormatException invalidId) {
            throw invalidParamException("原批次完工回执编号无效");
        }
        if (receiptId <= 0 || !Long.toString(receiptId).equals(credential)
                || !("ACTIVE_ORDER_COMPLETION:" + credential).equals(record.getEntryBusinessId())
                || !("ACTIVE_ORDER_COMPLETION:" + application.getActiveOrderId() + ":" + credential)
                    .equals(batch.getActiveContextKey())
                || record.getSourceCredentialHash() == null || record.getSourceCredentialHash().isBlank()
                || record.getSourceVersion() == null || record.getSourceVersion().isBlank()
                || record.getSourceBundleHash() == null || record.getSourceBundleHash().isBlank()
                || record.getSourceSnapshotHash() == null || record.getSourceSnapshotHash().isBlank()) {
            throw invalidParamException("原批次缺少有效的完工凭据");
        }
        var receipt = receipts.getByReceiptId(receiptId, tenant);
        if (receipt == null || !tenant.equals(receipt.getTenantId())
                || !credential.equals(String.valueOf(receipt.getReceiptId()))
                || !application.getActiveOrderId().equals(receipt.getActiveOrderId())
                || !application.getWorkOrderId().equals(receipt.getWorkOrderId())
                || !record.getSourceCredentialHash().equals(receipt.getReceiptHash())
                || !record.getSourceSnapshotHash().equals(receipt.getSourceSnapshotHash())) {
            throw invalidParamException("放行申请与原批次完工回执不一致");
        }
        var event = MesProEdhrBatchProvisionedEvent.fromRecord(record, actor);
        var result = delivery.handle(event);
        if (!MesProEdhrBatchTraceTxCProducer.MAPPING_STATUS_CAPTURED.equals(result.getStatus())
                || !batchId.equals(result.getBatchExecutionId()) || !event.getEventId().equals(result.getEventId())) {
            throw invalidParamException("批次追溯未能恢复，请核对完工回执和批次来源");
        }
        return true;
    }
}
