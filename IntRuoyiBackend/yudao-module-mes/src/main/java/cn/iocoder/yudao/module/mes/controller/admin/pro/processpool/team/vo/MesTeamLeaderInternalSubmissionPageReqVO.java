package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class MesTeamLeaderInternalSubmissionPageReqVO extends PageParam {
    public enum View { DETAIL, EMPLOYEE, STEP, EMPLOYEE_STEP, DAY, MONTH }

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;
    private List<String> employees;
    private List<String> steps;
    @NotNull
    private View view = View.DETAIL;
    private boolean includeOptions;
}
