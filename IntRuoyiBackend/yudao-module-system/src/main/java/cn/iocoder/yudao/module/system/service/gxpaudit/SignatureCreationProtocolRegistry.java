package cn.iocoder.yudao.module.system.service.gxpaudit;

/** Exact frozen creation sources; registration does not activate a signature writer. */
public final class SignatureCreationProtocolRegistry {
    private SignatureCreationProtocolRegistry() {}

    public static Protocol require(String evidenceFormatVersion) {
        if ("V1".equals(evidenceFormatVersion)) {
            return new Protocol("V1", "signature.record.create", "SERVICE_METHOD",
                    "ElectronicSignatureServiceImpl.sign");
        }
        if ("V2".equals(evidenceFormatVersion)) {
            return new Protocol("V2", "signature.record.create", "SERVICE_METHOD",
                    "ElectronicSignatureTransactionExecutor.executeAuthenticated");
        }
        throw new IllegalArgumentException("Unsupported signature creation protocol: " + evidenceFormatVersion);
    }

    public static boolean isFileReceipt(String module, String type, String action) {
        return "DCC".equals(module) && "DCC_CONTROLLED_FILE".equals(type) && "DISTRIBUTION_ACK".equals(action);
    }

    public static String auditSubject(boolean receipt, String type, String subjectId) {
        return type + ":" + (receipt ? "SHA256:" + cn.hutool.crypto.digest.DigestUtil.sha256Hex(subjectId) : subjectId);
    }

    public static String auditKey(boolean receipt, String key) {
        return key == null ? null : (receipt ? "DCC_RECEIPT_SIGNATURE:" : "SIGNATURE:") + cn.hutool.crypto.digest.DigestUtil.sha256Hex(key);
    }

    public record Protocol(String evidenceFormatVersion, String operationId, String sourceType, String sourceLocator) {}
}
