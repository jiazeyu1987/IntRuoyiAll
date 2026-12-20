package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "管理后台 - 补录生产订单正式批号")
public record MesProWorkOrderSupplementBatchCodeReqVO(
        @JsonDeserialize(using = MesProWorkOrderConfirmOutputReqVO.IdDeserializer.class) Long id,
        @Schema(description = "原始凭证上的正式批号，保留前导零")
        @JsonDeserialize(using = MesProWorkOrderConfirmOutputReqVO.TextDeserializer.class) String batchCode) {
}
