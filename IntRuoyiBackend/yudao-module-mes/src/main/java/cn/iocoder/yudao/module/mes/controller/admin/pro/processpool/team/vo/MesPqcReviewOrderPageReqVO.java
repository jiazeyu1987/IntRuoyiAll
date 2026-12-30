package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "PQC组长待审查订单分页")
public class MesPqcReviewOrderPageReqVO extends PageParam {
    @Schema(description = "生产订单号，支持模糊查询")
    private String workOrderCode;
}
