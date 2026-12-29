package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_COMMAND_INVALID;

/** A signer's optional statement about the action. The server owns signedAt and its clock evidence. */
public final class SignatureBusinessTime {
    public static final String HEADER = "X-Signature-Business-Time";
    private static final String ZONE = "Asia/Shanghai";
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);

    private SignatureBusinessTime() {}

    /**
     * 用于业务统计和展示。仅在未手选完成时间时使用同一笔电子签名的服务器时间。
     * 原始声明仍可为空，验签、重试和存档摘要必须继续读取原值。
     */
    public static LocalDateTime completedAt(LocalDateTime businessOccurredAt, LocalDateTime signedAt) {
        return businessOccurredAt != null ? businessOccurredAt : signedAt;
    }

    private static String requestedTime() {
        var request = ServletUtils.getRequest();
        if (request == null) return null;
        var values = Collections.list(request.getHeaders(HEADER));
        if (values.size() > 1) throw exception(ESIGN_COMMAND_INVALID, "只能指定一个实际完成时间");
        return values.isEmpty() ? null : values.get(0);
    }

    static ElectronicSignatureCommand bind(ElectronicSignatureCommand command) {
        String selected = requestedTime();
        if (selected != null) return withTime(command, selected);
        // Keep the request fingerprint and stored evidence on the same display convention.
        return copyWithTime(command, command.businessOccurredAt());
    }

    /** Reconstruct a verified receipt from the signed row alone. Never consult the current request. */
    public static ElectronicSignatureCommand withRecordedTime(ElectronicSignatureCommand command, LocalDateTime stored) {
        return withTime(command, recordedValue(stored));
    }

    private static String recordedValue(LocalDateTime stored) {
        if (stored == null) return null;
        if (stored.getNano() != 0 || stored.getYear() < 1000 || stored.getYear() > 9999) {
            throw exception(ESIGN_COMMAND_INVALID, "原签名的实际完成时间无效");
        }
        return FORMAT.format(stored);
    }

    private static ElectronicSignatureCommand withTime(ElectronicSignatureCommand command, String selected) {
        if (command.businessOccurredAt() != null) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间重复指定");
        }
        return copyWithTime(command, selected);
    }

    private static ElectronicSignatureCommand copyWithTime(ElectronicSignatureCommand command, String selected) {
        return new ElectronicSignatureCommand(command.moduleCode(), command.actionCode(), command.subjectType(),
                command.subjectId(), command.expectedSubjectVersion(), command.credential(), command.reason(),
                command.idempotencyKey(), selected, selected == null ? null : ZONE);
    }

    /** Include the same optional declaration in receipts checked before the signing service runs. */
    public static void bindRequest(Map<String, Object> receipt) {
        String value = requestedTime();
        if (value != null) addTo(receipt, parse(value));
    }

    public static boolean matchesRequest(String stored) {
        String value = requestedTime();
        if (value != null) parse(value);
        return java.util.Objects.equals(stored, value);
    }

    /** The caller must first establish the original record's identity. A missing row is not a blank time. */
    public static boolean matchesStored(LocalDateTime stored) {
        return matchesRequest(recordedValue(stored));
    }

    /** Retries must match the declared time, including absence. The zone label is not compared. */
    public static boolean matchesReceipt(Map<String, ?> stored) {
        var value = stored.get("businessOccurredAt");
        if (!stored.containsKey("businessOccurredAt")) {
            return matchesRequest(null);
        }
        return value instanceof String time && matchesRequest(time);
    }

    public static LocalDateTime fromRequest(LocalDateTime ignoredSignedAt) {
        String selected = requestedTime();
        return selected == null ? null : parse(selected);
    }

    static LocalDateTime validate(ElectronicSignatureCommand command) {
        if (command.businessOccurredAt() == null) return null;
        return parse(command.businessOccurredAt());
    }

    private static LocalDateTime parse(String value) {
        if (value.length() != 19) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间须填写完整");
        }
        LocalDateTime time;
        try {
            time = LocalDateTime.parse(value, FORMAT);
        } catch (DateTimeParseException invalid) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间格式无效");
        }
        if (time.getYear() < 1000) throw exception(ESIGN_COMMAND_INVALID, "实际完成时间年份无效");
        return time;
    }

    // Omit absent fields so records without a declaration retain their original evidence bytes.
    static String evidenceSuffix(LocalDateTime time) {
        return time == null ? "" : "|businessOccurredAt=" + FORMAT.format(time) + "|" + ZONE;
    }

    static void addTo(Map<String, Object> fields, LocalDateTime time) {
        if (time != null) {
            fields.put("businessOccurredAt", FORMAT.format(time));
            fields.put("businessTimeZone", ZONE);
        }
    }
}
