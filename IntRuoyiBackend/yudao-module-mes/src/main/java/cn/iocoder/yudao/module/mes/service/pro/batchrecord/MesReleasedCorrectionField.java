package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import java.util.List;
import java.util.function.Consumer;

/** A batch-view field; setters must only mutate the detached response DTO. */
public record MesReleasedCorrectionField(String identity, String group, String label, String type,
        Object originalValue, List<Option> options, String blockedReason,
        boolean reviewRequired, String reviewReason, Consumer<Object> validate, Consumer<Object> apply) {
    public record Option(Object value, String label) {}
}
