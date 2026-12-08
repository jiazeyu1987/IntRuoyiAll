package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderReleaseLossSourceReadResult {

    private String determinationMode = MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE;
    private List<ProcessLossSource> processSources;
    private List<MesTeamLeaderActiveOrderReleaseBlocker> blockers;

    @Data
    @Accessors(chain = true)
    public static class ProcessLossSource {

        private String determinationMode = MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE;
        private MesProcessPoolActiveOrderProcessSnapshotDO snapshot;
        private MesProFeedbackDO feedback;
        private MesProProcessPoolEventDO event;
        private MesProcessPoolReportAllocationDO allocation;
        private MesProcessPoolSubmissionReviewDO review;
        private List<LossDetail> lossDetails;
        private Boolean hasActualLoss;
        private Boolean zeroLossConfirmed;
        private String lossDecision;
        private BigDecimal formalLossQuantity;
        private List<ReplenishmentSource> replenishmentSources;
    }

    @Data
    @Accessors(chain = true)
    public static class ReplenishmentSource {
        private Long bindingEventId;
        private Long bindingSignatureId;
        private String bindingChallengeHash;
        private Long headerId;
        private Long itemId;
        private String sourceBillNo;
        private String materialCode;
        private String materialName;
        private String lotNumber;
        private BigDecimal actualQuantity;
    }

    @Data
    @Accessors(chain = true)
    public static class LossDetail {

        private Long reasonId;
        private String reasonCode;
        private String reasonName;
        private BigDecimal quantity;
    }
}
