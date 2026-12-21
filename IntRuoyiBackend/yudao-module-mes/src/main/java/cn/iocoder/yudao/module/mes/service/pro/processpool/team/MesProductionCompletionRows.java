package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 工序重算可能留下无有效分配的零值行。保留它作为异常事实，不作为报工或复核签名。 */
record MesProductionCompletionRows(List<MesProcessPoolOrderProcessCompletionDO> reported,
                                   List<MesProcessPoolOrderProcessCompletionDO> unreported) {
    private static final String UNREPORTED = "unreportedZeroCompletions";

    static MesProductionCompletionRows split(List<MesProcessPoolOrderProcessCompletionDO> rows) {
        var reported = new ArrayList<MesProcessPoolOrderProcessCompletionDO>();
        var unreported = new ArrayList<MesProcessPoolOrderProcessCompletionDO>();
        for (var row : rows) {
            (isUnreported(row) ? unreported : reported).add(row);
        }
        return new MesProductionCompletionRows(List.copyOf(reported), List.copyOf(unreported));
    }

    static boolean zero(MesProcessPoolOrderProcessCompletionDO row) {
        return row != null && row.getConfirmedQuantity() != null && row.getConfirmedQuantity().signum() == 0;
    }

    static boolean isUnreported(MesProcessPoolOrderProcessCompletionDO row) {
        // 没有分配时重算器仍可能保留触发事件 ID；它不代表该工序有获批报工。
        return zero(row) && row.getId() != null && row.getTargetQuantity() != null && row.getTargetQuantity().signum() > 0
                && MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(row.getCompletionStatus())
                && MesProcessPoolOrderProcessCompletionDO.BACKFILL_STATUS_NOT_REQUIRED.equals(row.getBackfillStatus())
                && row.getBackfillExecutionId() == null && row.getBackfillError() == null && row.getCompletedAt() == null
                && row.getLastReviewId() == null && (row.getLastEventId() == null || row.getLastEventId() > 0)
                && StrUtil.isNotBlank(row.getAggregateHash())
                && emptyIds(row.getSourceEventIdsJson()) && emptyIds(row.getSourceAllocationIdsJson());
    }

    private static boolean emptyIds(String json) {
        return json != null && json.matches("\\s*\\[\\s*]\\s*");
    }

    void freezeInto(Map<String, Object> seed) {
        seed.put("completions", reportedFacts());
        if (!unreported.isEmpty()) seed.put(UNREPORTED, unreported);
    }

    boolean matches(JsonNode frozen) {
        return same(frozen.path("completions"), reportedFacts())
                && (unreported.isEmpty() ? !frozen.has(UNREPORTED) : same(frozen.path(UNREPORTED), unreported));
    }

    private static boolean same(JsonNode frozen, List<?> rows) {
        return frozen.isArray() && MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(frozen.toString())
                .equals(MesTeamLeaderActiveOrderCompletionSourceSnapshotCanonicalizer.canonicalize(JsonUtils.toJsonString(rows)));
    }

    private List<ObjectNode> reportedFacts() {
        return reported.stream().map(row -> {
            var fact = (ObjectNode) JsonUtils.parseTree(JsonUtils.toJsonString(row));
            // 仅剔除回填产生的输出；未报工零值行不应被写入，完整比对。
            fact.remove(List.of("backfillStatus", "backfillExecutionId", "backfillError", "updateTime", "updater"));
            return fact;
        }).toList();
    }
}
