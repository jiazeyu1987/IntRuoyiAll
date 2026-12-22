package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchProvisioningRecordDO;
import lombok.Data;
import lombok.experimental.Accessors;

/** Flow 6 to Flow 7 handoff. The event contains only persisted witnesses. */
@Data
@Accessors(chain = true)
public class MesProEdhrBatchProvisionedEvent {

    private Long tenantId;
    private Long batchExecutionId;
    private Long provisioningReceiptId;
    private String eventId;
    private String idempotencyKey;
    private String expectedSourceSnapshotHash;
    private String expectedSourceBundleHash;
    private String expectedCompletionBackfillReceiptHash;
    private String expectedSourceVersion;
    private String expectedSourceCredentialId;
    private String expectedSourceCredentialHash;
    private Long capturedBy;

    /** Initial delivery and recovery must use exactly the same persisted witnesses and event keys. */
    static MesProEdhrBatchProvisionedEvent fromRecord(MesProEdhrBatchProvisioningRecordDO record, Long actor) {
        requireText(record.getIdempotencyKey(), "provisioning idempotencyKey");
        String suffix = DigestUtil.sha256Hex(record.getIdempotencyKey()).substring(0, 32);
        Long batchId = record.getBatchExecutionId();
        return new MesProEdhrBatchProvisionedEvent()
                .setTenantId(record.getTenantId()).setBatchExecutionId(batchId)
                .setProvisioningReceiptId(record.getId())
                .setEventId("FLOW7-TXC-" + batchId + "-" + suffix)
                .setIdempotencyKey("FLOW7-TXC-IDEM-" + batchId + "-" + suffix)
                .setExpectedSourceSnapshotHash(record.getSourceSnapshotHash())
                .setExpectedSourceBundleHash(record.getSourceBundleHash())
                .setExpectedCompletionBackfillReceiptHash(record.getSourceCredentialHash())
                .setExpectedSourceVersion(record.getSourceVersion())
                .setExpectedSourceCredentialId(record.getSourceCredentialId())
                .setExpectedSourceCredentialHash(record.getSourceCredentialHash())
                .setCapturedBy(actor);
    }

    MesProEdhrBatchTraceTxCCommand toCommand() {
        require(tenantId, "tenantId");
        require(batchExecutionId, "batchExecutionId");
        require(provisioningReceiptId, "provisioningReceiptId");
        requireText(eventId, "eventId");
        requireText(idempotencyKey, "idempotencyKey");
        return new MesProEdhrBatchTraceTxCCommand()
                .setBatchExecutionId(batchExecutionId)
                .setProvisioningReceiptId(provisioningReceiptId)
                .setEventId(eventId)
                .setIdempotencyKey(idempotencyKey)
                .setExpectedSourceSnapshotHash(expectedSourceSnapshotHash)
                .setExpectedSourceBundleHash(expectedSourceBundleHash)
                .setExpectedCompletionBackfillReceiptHash(expectedCompletionBackfillReceiptHash)
                .setExpectedSourceVersion(expectedSourceVersion)
                .setCapturedBy(capturedBy);
    }

    private static void require(Long value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("Flow 6 provision event requires " + field);
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Flow 6 provision event requires " + field);
        }
    }
}
