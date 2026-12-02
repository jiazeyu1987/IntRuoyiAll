package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public final class MesPqcInspectionProgress {
    private MesPqcInspectionProgress() {}

    public static BigDecimal calculateInspectionProgressPercent(List<MesPqcInspectionTaskDO> effectiveTasks, int missingCount) {
        long confirmed = effectiveTasks.stream()
                .filter(task -> MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus()))
                .count();
        int total = effectiveTasks.size() + missingCount;
        return total == 0 ? BigDecimal.ZERO.setScale(6) : BigDecimal.valueOf(confirmed)
                .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
    }
}
