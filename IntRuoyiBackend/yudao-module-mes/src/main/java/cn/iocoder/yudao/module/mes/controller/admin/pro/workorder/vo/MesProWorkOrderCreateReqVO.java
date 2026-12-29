package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderSourceTypeEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "管理后台 - 正式手工新建生产订单，不接收外部来源和业务结果字段")
public class MesProWorkOrderCreateReqVO {

    @NotBlank(message = "工单编码不能为空")
    private String code;
    @NotBlank(message = "工单名称不能为空")
    private String name;
    @NotNull(message = "工单类型不能为空")
    @InEnum(MesProWorkOrderTypeEnum.class)
    private Integer type;
    @NotNull(message = "工单来源不能为空")
    @InEnum(MesProWorkOrderSourceTypeEnum.class)
    private Integer orderSourceType;
    @NotNull(message = "产品不能为空")
    private Long productId;
    private Long parentId;
    @NotNull(message = "生产数量不能为空")
    @DecimalMin(value = "0", inclusive = false, message = "生产数量必须大于0")
    private BigDecimal quantity;
    private Long clientId;
    private Long vendorId;
    private String batchCode;
    @NotNull(message = "需求日期不能为空")
    private LocalDateTime requestDate;
    private String remark;

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("手工新建生产订单不允许字段：" + field);
    }
}
