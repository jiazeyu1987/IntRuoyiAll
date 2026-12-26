package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.bpm.enums.task.BpmTaskSignTypeEnum;

import java.util.List;

/** The workflow decision is signed separately from the person's original comment. */
public record DccWorkflowRoutingFacts(String actionType, String returnTarget, List<Long> participantIds, String signType) {
    public DccWorkflowRoutingFacts {
        participantIds = participantIds.stream().sorted().toList();
        boolean valid = switch (actionType) {
            case "RETURN" -> returnTarget != null && !returnTarget.isBlank() && participantIds.isEmpty() && signType == null;
            case "TRANSFER" -> returnTarget == null && participantIds.size() == 1 && signType == null;
            case "ADD_SIGN" -> returnTarget == null && !participantIds.isEmpty()
                    && BpmTaskSignTypeEnum.of(signType) != null;
            default -> false;
        };
        if (!valid || participantIds.stream().distinct().count() != participantIds.size()) {
            throw new IllegalArgumentException("文控签名的流程目标与操作不一致");
        }
    }
}
