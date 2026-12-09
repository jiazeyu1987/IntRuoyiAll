package cn.iocoder.yudao.module.mes.controller.admin.pro.schedulerworkbench.vo;

import cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.calendar.MesProScheduleCalendarRulesSaveReqVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MesProSchedulerWorkbenchSettingsSaveReqVO {
    private boolean retrySchedulerSync;
    @Valid @NotNull
    private MesProSchedulerWorkbenchShiftHoursSaveReqVO shiftHours;
    @Valid @NotNull
    private MesProScheduleCalendarRulesSaveReqVO rules;
    @Valid @NotNull
    private MesProSchedulerWorkbenchPolicySettingsRespVO policy;
}
