package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import org.springframework.beans.BeanUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Shared only by readers in one request, never by the singleton services. */
public final class MesProEdhrReverseTraceReadSession {
    private Long tenantId;
    final Map<Long, MesProEdhrReverseTraceModels.ChainContext> chainContexts = new HashMap<>();
    private final Map<Long, MesProcessPoolActiveOrderCompletionReceiptDO> validatedReceipts = new HashMap<>();

    void validateReceipt(MesProEdhrBatchExecutionDO batch, MesProEdhrBatchExecutionOriginDO origin,
                         MesProcessPoolActiveOrderCompletionReceiptDO receipt) {
        // Every caller must still prove its own batch/origin binding, even on a content-cache hit.
        MesProEdhrReverseTraceReceiptValidator.validateBinding(batch, origin, receipt);
        if (tenantId == null) tenantId = batch.getTenantId();
        else if (!Objects.equals(tenantId, batch.getTenantId())) {
            throw new IllegalStateException("SOURCE_CONFLICT:读取会话批次租户不一致");
        }
        if (receipt.equals(validatedReceipts.get(receipt.getId()))) return;
        MesProEdhrReverseTraceReceiptValidator.validateContent(receipt);
        // All persisted receipt properties are immutable value types. Keep a separate bean so a
        // changed body (even with the old ID/hash) cannot reuse a successful validation.
        var validated = new MesProcessPoolActiveOrderCompletionReceiptDO();
        BeanUtils.copyProperties(receipt, validated);
        validatedReceipts.put(receipt.getId(), validated);
    }
}
