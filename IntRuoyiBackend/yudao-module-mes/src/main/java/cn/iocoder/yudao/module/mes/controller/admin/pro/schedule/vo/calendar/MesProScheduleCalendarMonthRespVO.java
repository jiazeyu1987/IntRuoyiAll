package cn.iocoder.yudao.module.mes.controller.admin.pro.schedule.vo.calendar;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Schema(description = "绠＄悊鍚庡彴 - MES 鎺掔▼鏃ュ巻鏈堜唤瑙嗗浘 Response VO")
@Data
public class MesProScheduleCalendarMonthRespVO {

    private String month;

    @Schema(description = "月内任务主键去重数，跨日任务计一次")
    private Integer monthTaskCount;

    @Schema(description = "月内工单主键去重数，同一工单多个任务计一次")
    private Integer monthOrderCount;

    private String simulationCurrentDate;

    private CurrentScheduleStatus currentScheduleStatus;

    private List<DaySummaryItem> days;

    @Data
    @Builder
    public static class CurrentScheduleStatus {
        private Boolean hasCurrentSchedule;
        private String updatedAt;
        private Integer totalTaskCount;
    }

    @Data
    @Builder
    public static class DaySummaryItem {
        private String date;
        private Boolean holiday;
        private String dateShiftMode;
        private Integer totalTaskCount;
        private Integer totalOrderCount;
        private Integer dayShiftTaskCount;
        private Integer nightShiftTaskCount;
        private Integer shortageCount;
    }

}
