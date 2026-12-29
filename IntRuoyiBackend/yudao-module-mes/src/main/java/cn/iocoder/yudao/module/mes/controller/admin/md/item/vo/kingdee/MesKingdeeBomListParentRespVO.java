package cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - ERP 物料清单父项")
@Data
public class MesKingdeeBomListParentRespVO {

    private String parentMaterialCode;
    private String parentMaterialName;
    private Long lineCount;

    @JsonIgnore
    private long matchedParentCount;
}
