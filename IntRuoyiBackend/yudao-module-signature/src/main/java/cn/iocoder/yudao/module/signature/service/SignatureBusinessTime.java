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

    private static String requestedTime() {
        var request = ServletUtils.getRequest();
        if (request == null) return null;
        var values = Collections.list(request.getHeaders(HEADER));
        if (values.size() > 1) throw exception(ESIGN_COMMAND_INVALID, "只能指定一个实际完成时间");
        return values.isEmpty() ? null : values.get(0);
    }

    static ElectronicSignatureCommand bind(ElectronicSignatureCommand command) {
        String selected = requestedTime();
        if (selected == null) return command;
        return withTime(command, selected);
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
        if (command.businessOccurredAt() != null || command.businessTimeZone() != null) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间重复指定");
        }
        if (selected == null) return command;
        return new ElectronicSignatureCommand(command.moduleCode(), command.actionCode(), command.subjectType(),
                command.subjectId(), command.expectedSubjectVersion(), command.credential(), command.reason(),
                command.idempotencyKey(), selected, ZONE);
    }

    /** Include the same optional declaration in receipts checked before the signing service runs. */
    public static void bindRequest(Map<String, Object> receipt) {
        String value = requestedTime();
        if (value != null) addTo(receipt, validate(value, ZONE, LocalDateTime.now(java.time.ZoneId.of(ZONE))));
    }

    public static boolean matchesRequest(String stored) {
        String value = requestedTime();
        if (value != null) validate(value, ZONE, LocalDateTime.now(java.time.ZoneId.of(ZONE)));
        return java.util.Objects.equals(stored, value);
    }

    /** The caller must first establish the original record's identity. A missing row is not a blank time. */
    public static boolean matchesStored(LocalDateTime stored) {
        return matchesRequest(recordedValue(stored));
    }

    /** For business receipts created by bindRequest, check both fields together, including absence. */
    public static boolean matchesReceipt(Map<String, ?> stored) {
        var value = stored.get("businessOccurredAt");
        if (!stored.containsKey("businessOccurredAt") && !stored.containsKey("businessTimeZone")) {
            return matchesRequest(null);
        }
        return value instanceof String time && ZONE.equals(stored.get("businessTimeZone")) && matchesRequest(time);
    }

    public static LocalDateTime fromRequest(LocalDateTime signedAt) {
        String selected = requestedTime();
        return selected == null ? null : validate(selected, ZONE, signedAt);
    }

    static LocalDateTime validate(ElectronicSignatureCommand command, LocalDateTime signedAt) {
        if (command.businessOccurredAt() == null && command.businessTimeZone() == null) return null;
        return validate(command.businessOccurredAt(), command.businessTimeZone(), signedAt);
    }

    private static LocalDateTime validate(String value, String zone, LocalDateTime signedAt) {
        if (!ZONE.equals(zone) || value == null || value.length() != 19) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间须填写完整的北京时间");
        }
        LocalDateTime time;
        try {
            time = LocalDateTime.parse(value, FORMAT);
        } catch (DateTimeParseException invalid) {
            throw exception(ESIGN_COMMAND_INVALID, "实际完成时间格式无效");
        }
        if (time.getYear() < 1000) throw exception(ESIGN_COMMAND_INVALID, "实际完成时间年份无效");
        if (time.isAfter(signedAt)) throw exception(ESIGN_COMMAND_INVALID, "实际完成时间不能晚于签署时间");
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
