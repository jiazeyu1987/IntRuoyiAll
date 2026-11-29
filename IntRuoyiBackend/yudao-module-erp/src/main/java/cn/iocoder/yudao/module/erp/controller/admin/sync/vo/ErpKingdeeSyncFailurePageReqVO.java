package cn.iocoder.yudao.module.erp.controller.admin.sync.vo;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data
@EqualsAndHashCode(callSuper = true)
public class ErpKingdeeSyncFailurePageReqVO extends PageParam {
    @NotNull(message = "运行编号不能为空")
    private Long runId;
}
