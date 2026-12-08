package cn.iocoder.yudao.module.mes.controller.admin.pro.schedulerworkbench.vo;

import cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.calendar.MesProScheduleCalendarRulesRespVO;
import lombok.Data;

@Data
public class MesProSchedulerWorkbenchSettingsRespVO {
    private MesProSchedulerWorkbenchShiftHoursRespVO shiftHours;
    private MesProScheduleCalendarRulesRespVO rules;
    private MesProSchedulerWorkbenchPolicySettingsRespVO policy;
    private String schedulerSyncError;
}
