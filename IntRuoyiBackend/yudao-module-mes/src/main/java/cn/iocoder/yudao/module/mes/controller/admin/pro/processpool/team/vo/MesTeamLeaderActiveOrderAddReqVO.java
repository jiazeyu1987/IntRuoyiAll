package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - MES 班组长活跃订单新增 Request VO")
@Data
@Accessors(chain = true)
public class MesTeamLeaderActiveOrderAddReqVO {

    @Schema(description = "生产订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "9001")
    @NotNull
    private Long workOrderId;
    private java.util.Map<String, Long> materialSelections;

}
