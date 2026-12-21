package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

public final class MesPqcInspectionProgress {
    private MesPqcInspectionProgress() {}

    public static BigDecimal calculateInspectionProgressPercent(List<MesPqcInspectionTaskDO> effectiveTasks, int missingCount) {
        return calculateInspectionProgressPercent(effectiveTasks, missingCount, Set.of());
    }

    public static boolean isConceded(MesPqcInspectionTaskDO task, Set<Long> concessionTaskIds) {
        return MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                && task.getId() != null && concessionTaskIds.contains(task.getId());
    }

    public static boolean isCompleted(MesPqcInspectionTaskDO task, Set<Long> concessionTaskIds) {
        return MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus())
                || isConceded(task, concessionTaskIds);
    }

    /** Completion is not a passing quality result or a production/market release decision. */
    public static BigDecimal calculateInspectionProgressPercent(List<MesPqcInspectionTaskDO> effectiveTasks,
                                                                int missingCount, Set<Long> concessionTaskIds) {
        long confirmed = effectiveTasks.stream()
                .filter(task -> isCompleted(task, concessionTaskIds))
                .count();
        int total = effectiveTasks.size() + missingCount;
        return total == 0 ? BigDecimal.ZERO.setScale(6) : BigDecimal.valueOf(confirmed)
                .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
    }
}
