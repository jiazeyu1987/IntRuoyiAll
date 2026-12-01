package cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.util.List;

@Data
public class MesProWorkOrderSelectedDeleteReqVO {
    @NotEmpty
    @Size(max = 1000)
    private List<@NotNull Long> workOrderIds;
}
