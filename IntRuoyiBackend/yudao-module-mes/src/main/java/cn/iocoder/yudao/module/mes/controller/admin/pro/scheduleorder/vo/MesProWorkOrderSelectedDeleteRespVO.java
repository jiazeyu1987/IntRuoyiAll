package cn.iocoder.yudao.module.mes.controller.admin.pro.scheduleorder.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class MesProWorkOrderSelectedDeleteRespVO {
    private int deletedCount;
    private List<RetainedItem> retainedItems = new ArrayList<>();

    public record RetainedItem(Long workOrderId, String workOrderCode, String reason) {}
}
