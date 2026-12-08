package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptDO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MesFormalProductionLossSummaryTest {
    @Test void invalidFactsAreUnknownRatherThanZero() {
        var view = MesFormalProductionLossSummary.fromRead(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setProcessSources(List.of()).setBlockers(List.of(new MesTeamLeaderActiveOrderReleaseBlocker()
                        .setBlockerType("LOSS_SOURCE_INVALID").setReason("签名损耗缺失"))));
        assertEquals("INVALID", view.getStatus());
        assertNull(view.getLossQuantity());
        assertEquals("签名损耗缺失", view.getBlockers().get(0).getReason());
    }

    @Test void absentApprovalIsExplicitlyPending() {
        var view = MesFormalProductionLossSummary.fromRead(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult()
                .setProcessSources(List.of()).setBlockers(List.of(new MesTeamLeaderActiveOrderReleaseBlocker()
                        .setBlockerType("LOSS_SOURCE_NOT_FORMED"))));
        assertEquals("PENDING", view.getStatus());
        assertEquals(BigDecimal.ZERO, view.getLossQuantity());
    }

    @Test void completedReceiptUsesFrozenSourceAndPreciseIdentifiers() {
        var receipt = receipt();
        var view = MesFormalProductionLossSummary.fromReceipt(receipt);
        assertEquals("FROZEN", view.getStatus());
        assertEquals(new BigDecimal("2"), view.getLossQuantity());
        assertEquals("2000000000000000001", view.getSources().get(0).getEventId());
        assertEquals("裁切", view.getSources().get(0).getLossDetails().get(0).getReasonName());
    }

    @Test void receiptAndSourceTotalsMustAgree() {
        assertThrows(IllegalStateException.class, () -> MesFormalProductionLossSummary.fromReceipt(receipt().setLossQuantity(BigDecimal.TEN)));
        assertThrows(IllegalStateException.class, () -> MesFormalProductionLossSummary.fromReceipt(receipt().setHasActualLoss(false)));
    }

    @Test void historicalSignedReceiptIsExplicitAndNeverRecalculated() {
        var receipt = receipt().setLossQuantity(BigDecimal.ZERO).setHasActualLoss(false)
                .setLossConditionFactsJson("[{\"processId\":1,\"lossQuantity\":0,\"status\":\"NO_LOSS\"}]");
        var view = MesFormalProductionLossSummary.fromReceipt(receipt);
        assertEquals("HISTORICAL_FROZEN", view.getStatus());
        assertEquals("HISTORICAL_SIGNED", view.getDeterminationMode());
        assertEquals(BigDecimal.ZERO, view.getLossQuantity());
        assertTrue(view.getSources().isEmpty());
    }

    @Test void unknownOrMixedPolicyCannotBeTreatedAsHistorical() {
        assertThrows(IllegalStateException.class, () -> MesFormalProductionLossSummary.fromReceipt(receipt()
                .setLossConditionFactsJson("[{\"determinationMode\":\"UNKNOWN\"}]")));
        assertThrows(IllegalStateException.class, () -> MesFormalProductionLossSummary.fromReceipt(receipt()
                .setLossConditionFactsJson("[{\"determinationMode\":\"APPROVED_PRODUCTION_LOSS_V1\"},{}]")));
    }

    @Test void frozenReasonTotalCannotDisagreeWithFrozenQuantity() {
        var receipt = receipt();
        var conditions = JsonUtils.parseArray(receipt.getLossConditionFactsJson(), MesTeamLeaderActiveOrderCompletionLossCondition.class);
        conditions.get(0).getLossDetails().get(0).setQuantity(BigDecimal.ONE);
        receipt.setLossConditionFactsJson(JsonUtils.toJsonString(conditions));
        assertThrows(IllegalStateException.class, () -> MesFormalProductionLossSummary.fromReceipt(receipt));
    }

    private MesProcessPoolActiveOrderCompletionReceiptDO receipt() {
        var condition = new MesTeamLeaderActiveOrderCompletionLossCondition()
                .setDeterminationMode(MesTeamLeaderActiveOrderReleaseLossSourceReader.DETERMINATION_MODE)
                .setEventId(2000000000000000001L).setFeedbackId(2L).setReviewId(3L)
                .setHasActualLoss(true).setStatus(MesTeamLeaderActiveOrderCompletionLossCondition.REQUIRED)
                .setRouteProcessId(4L).setProcessId(5L).setLossQuantity(new BigDecimal("2"))
                .setLossDetails(List.of(new MesTeamLeaderActiveOrderReleaseLossSourceReadResult.LossDetail()
                        .setReasonId(6L).setReasonCode("CUT").setReasonName("裁切").setQuantity(new BigDecimal("2"))));
        return new MesProcessPoolActiveOrderCompletionReceiptDO().setLossQuantity(new BigDecimal("2"))
                .setHasActualLoss(true).setLossConditionFactsJson(JsonUtils.toJsonString(List.of(condition)));
    }
}
