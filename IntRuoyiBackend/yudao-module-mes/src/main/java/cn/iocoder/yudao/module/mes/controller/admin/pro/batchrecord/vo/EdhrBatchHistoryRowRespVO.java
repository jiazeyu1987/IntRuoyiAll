package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo;

import lombok.Data;
import java.time.LocalDateTime;

/** 历史追溯列表投影；任务、权限动作和表单证据由详情接口按需读取。 */
@Data
public class EdhrBatchHistoryRowRespVO {
    private Long id;
    /** Standalone QA voids use the review identity and the exact production cycle. */
    private Long activeOrderId;
    private String recordCode;
    private String batchExecutionCode;
    private String workOrderCode;
    private String batchCode;
    private String productName;
    private String materialSpecification;
    private java.math.BigDecimal orderQuantity;
    private Integer status;
    private LocalDateTime startedAt;
    private LocalDateTime pqcReleasedAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long releaseTransactionId;
    private String releaseStatus;
    private LocalDateTime releaseApprovedAt;
    private LocalDateTime flowProductionAt;
    private LocalDateTime flowMarketAt;
}
