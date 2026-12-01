package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderCompletionCommand {

    private Long activeOrderId;
    private Boolean confirmNoReplenishmentInfo;

    /** 用户明确确认按当前实际进度完工。 */
    private Boolean confirmIncompleteProgress;
    private Integer expectedVersion;
    private String idempotencyKey;
}
