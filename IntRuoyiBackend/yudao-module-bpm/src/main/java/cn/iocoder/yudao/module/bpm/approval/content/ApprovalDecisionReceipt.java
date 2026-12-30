package cn.iocoder.yudao.module.bpm.approval.content;
public record ApprovalDecisionReceipt(String receiptId, String idempotencyKey, String prepareId,
        String signatureId, String evidenceHash, String resultCode, String resultingStatus, String committedAt,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        String completedAt) {
    public ApprovalDecisionReceipt withCompletion(java.time.LocalDateTime time) {
        return new ApprovalDecisionReceipt(receiptId, idempotencyKey, prepareId, signatureId, evidenceHash,
                resultCode, resultingStatus, committedAt, time.atOffset(java.time.ZoneOffset.ofHours(8)).toString());
    }
}
