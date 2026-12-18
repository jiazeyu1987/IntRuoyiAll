package cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.flowconfig;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class MesRouteMaterialGroupVO {
    @Schema(description = "ALL 全部必需，ANY 加入订单时任选一种，ORDER_LIST 按应发清单选一种，MODEL 按工单规格型号精确匹配")
    private String mode;
    private List<Long> materialIds;
    @Schema(description = "仅 MODEL 使用，键为物料 ID，值为明确的工单规格型号")
    private Map<String, String> modelByMaterialId;
}
