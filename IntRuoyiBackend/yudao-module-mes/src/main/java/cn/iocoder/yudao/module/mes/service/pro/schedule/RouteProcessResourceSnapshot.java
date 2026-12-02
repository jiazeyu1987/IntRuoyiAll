package cn.iocoder.yudao.module.mes.service.pro.schedule;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.calendar.MesProScheduleCalendarWorkOrderAnalysisRespVO.ProcessAnalysisItem;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderProcessDO;
import lombok.Data;

import java.util.Collections;
import java.util.List;

/** 排产工序已经保存的资源依据；缺失的历史字段保持未知，不读取现配置补写历史。 */
@Data
public class RouteProcessResourceSnapshot {

    private Long workstationId;
    private String workstationName;
    private Long productionLineId;
    private String capacitySource;
    private Integer machineCount;
    private Integer configuredWorkerCount;
    private Integer currentWorkerCount;

    static RouteProcessResourceSnapshot read(MesProScheduleOrderProcessDO process) {
        if (process == null || StrUtil.isBlank(process.getResourceSnapshotJson())) {
            return null;
        }
        return JsonUtils.parseObject(process.getResourceSnapshotJson(), RouteProcessResourceSnapshot.class);
    }

    void applyTo(ProcessAnalysisItem item) {
        if (StrUtil.isNotBlank(capacitySource)) {
            item.setCapacitySource(capacitySource);
        }
        item.setWorkstationCount(workstationId == null ? null : 1);
        item.setWorkstationNames(workstationId != null && StrUtil.isNotBlank(workstationName)
                ? List.of(workstationName) : Collections.emptyList());
        item.setMachineCount(machineCount);
        item.setConfiguredWorkerCount(configuredWorkerCount);
        item.setCurrentWorkerCount(currentWorkerCount);
    }
}
