package cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class MesKingdeeBomListUpdateReqVO extends MesKingdeeBomListCreateReqVO.Detail {
    @NotNull @Positive
    private Long id;
}
