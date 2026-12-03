package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Builder;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Builder
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderCandidateBO {

    private Long workOrderId;
    private String workOrderCode;
    private String projectCode;
    private String productName;
    private String candidateState;
    private boolean eligible;
    private String ineligibleReason;
}
