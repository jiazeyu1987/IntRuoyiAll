package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import lombok.Builder;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import java.util.List;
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
    private List<MesRouteMaterialGroups.Choice> materialChoices;
    private String candidateState;
    private boolean eligible;
    private String ineligibleReason;
}
