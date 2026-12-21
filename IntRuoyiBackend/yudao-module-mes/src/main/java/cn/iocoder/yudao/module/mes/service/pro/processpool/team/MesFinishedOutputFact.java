package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import java.math.BigDecimal;
import java.util.Objects;

/** 由组长完工时冻结；上市放行只能读取已核验的原回执，不能重查已变化的路线或报工。 */
public record MesFinishedOutputFact(Long snapshotId, Long productId, Long reworkSourceActiveOrderId,
                                    boolean wholeOrderRework, BigDecimal quantity, String reason) {

    static MesFinishedOutputFact freeze(MesFinishedOutputCalculator.Result result, Long previousCycle,
                                        boolean wholeOrderRework) {
        String reason = result.reason();
        if (previousCycle != null && !wholeOrderRework) {
            reason = "部分返工或返工范围未确认，须核对前轮保留数量与本轮产出";
        } else if (previousCycle == null && wholeOrderRework) {
            reason = "整单返工确认与当前生产周期不符";
        }
        return new MesFinishedOutputFact(result.snapshotId(), result.productId(), previousCycle,
                wholeOrderRework, result.quantity(), reason);
    }

    public static MesFinishedOutputFact fromVerifiedReceipt(MesFlow6CompletionBackfillReceipt receipt) {
        String json = receipt.getFormalSourceSnapshotJson();
        if (json == null || json.isBlank()) return null;
        var source = MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.parseExact(json);
        var output = source.path("finishedOutput");
        // 历史回执和未指定计量工序的回执均不得从计划量或工序进度推算。
        if (output.isMissingNode()) return null;
        var order = source.path("activeOrderBinding");
        var work = source.path("workOrderBinding");
        if (!Objects.equals(receipt.getTenantId(), order.path("tenantId").asLong())
                || !Objects.equals(receipt.getActiveOrderId(), order.path("id").asLong())
                || !Objects.equals(receipt.getWorkOrderId(), order.path("workOrderId").asLong())
                || !Objects.equals(receipt.getWorkOrderId(), work.path("id").asLong())
                || !output.hasNonNull("productId") || output.path("productId").asLong() != work.path("productId").asLong()) {
            throw new IllegalStateException("完工回执的成品计量来源与订单不符");
        }
        return cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(output.toString(), MesFinishedOutputFact.class);
    }
}
