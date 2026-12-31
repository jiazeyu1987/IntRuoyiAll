package cn.iocoder.yudao.module.bpm.approval.content;
public record ApprovalDecisionReceipt(String receiptId, String idempotencyKey, String prepareId,
        String signatureId, String evidenceHash, String resultCode, String resultingStatus, String committedAt,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        String completedAt,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        String signerName,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        String signedAt) {
    public ApprovalDecisionReceipt(String receiptId, String idempotencyKey, String prepareId,
            String signatureId, String evidenceHash, String resultCode, String resultingStatus,
            String committedAt, String completedAt) {
        this(receiptId, idempotencyKey, prepareId, signatureId, evidenceHash, resultCode, resultingStatus,
                committedAt, completedAt, null, null);
    }
    public ApprovalDecisionReceipt withCompletion(java.time.LocalDateTime time) {
        return new ApprovalDecisionReceipt(receiptId, idempotencyKey, prepareId, signatureId, evidenceHash,
                resultCode, resultingStatus, committedAt, time.atOffset(java.time.ZoneOffset.ofHours(8)).toString(),
                signerName, signedAt);
    }
    public ApprovalDecisionReceipt withSigner(String name, java.time.LocalDateTime time) {
        return new ApprovalDecisionReceipt(receiptId, idempotencyKey, prepareId, signatureId, evidenceHash,
                resultCode, resultingStatus, committedAt, completedAt, name,
                time.atOffset(java.time.ZoneOffset.ofHours(8)).toString());
    }
}
