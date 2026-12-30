package cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
public class MesProWorkOrderEditReqVO {
    @Setter
    @NotNull(message = "订单编号不能为空")
    private Long id;
    private String name;
    private LocalDateTime requestDate;
    private String remark;
    @JsonIgnore
    private boolean namePresent;
    @JsonIgnore
    private boolean requestDatePresent;
    @JsonIgnore
    private boolean remarkPresent;

    public void setName(String name) {
        this.name = name;
        this.namePresent = true;
    }

    public void setRequestDate(LocalDateTime requestDate) {
        this.requestDate = requestDate;
        this.requestDatePresent = true;
    }

    public void setRemark(String remark) {
        this.remark = remark;
        this.remarkPresent = true;
    }

    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("修改生产订单不允许字段：" + field);
    }
}
