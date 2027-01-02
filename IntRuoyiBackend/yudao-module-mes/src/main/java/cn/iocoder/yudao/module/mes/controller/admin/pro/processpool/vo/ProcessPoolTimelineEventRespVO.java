package cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - MES 工序池提交事件时间轴 Response VO")
@Data
@Accessors(chain = true)
public class ProcessPoolTimelineEventRespVO {

    @Schema(description = "工序池提交事件编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    private Long id;
    private String displayedPayloadHash;
    /** Independent persisted review and verified signature projection; never request expectations. */
    private List<cn.iocoder.yudao.module.mes.service.pro.processpool.TimelineReviewEvidenceReader.Evidence> displayedReviewEvidence;

    @Schema(description = "工序池编号", example = "10")
    private Long processPoolId;

    @Schema(description = "本次服务端提交时间，检验重提取本人签署修订的时间")
    private LocalDateTime submittedAt;

    @Schema(description = "检验退回后重新提交时保留的首次服务端提交时间")
    private LocalDateTime initialSubmittedAt;

    @Schema(description = "登录账号用户编号", example = "100")
    private Long loginUserId;

    @Schema(description = "登录账号名称", example = "device-account-A")
    private String loginUserName;

    @Schema(description = "实际填写员工编号", example = "2001")
    private Long actualEmployeeUserId;

    @Schema(description = "实际填写员工姓名", example = "张三")
    private String actualEmployeeUserName;

    @Schema(description = "电子签名员工编号", example = "2001")
    private Long signatureEmployeeUserId;

    @Schema(description = "电子签名员工姓名", example = "张三")
    private String signatureEmployeeUserName;

    @Schema(description = "电子签名编号", example = "8001")
    private Long electronicSignatureId;

    @Schema(description = "当前显示提交对应的真实电子签名，PQC分组包含各来源事件的签名")
    private List<SignatureRespVO> submissionSignatures;

    @Schema(description = "当前显示的最新正式复核对应的真实电子签名")
    private List<SignatureRespVO> reviewSignatures;

    @Schema(description = "设备编号", example = "9001")
    private Long deviceId;

    @Schema(description = "设备编码", example = "EQ-001")
    private String deviceCode;

    @Schema(description = "设备名称", example = "灌装设备")
    private String deviceName;

    @Schema(description = "工作站编号", example = "3001")
    private Long workstationId;

    @Schema(description = "工作站编码", example = "WS-01")
    private String workstationCode;

    @Schema(description = "工作站名称", example = "一线工作站")
    private String workstationName;

    @Schema(description = "工艺路线编号", example = "4001")
    private Long routeId;

    @Schema(description = "工艺路线编码", example = "ROUTE-A")
    private String routeCode;

    @Schema(description = "工艺路线工序编号", example = "5001")
    private Long routeProcessId;

    @Schema(description = "工序编号", example = "6001")
    private Long processId;

    @Schema(description = "工序编码", example = "P-001")
    private String processCode;

    @Schema(description = "工序名称", example = "粗洗")
    private String processName;

    @Schema(description = "模板类型", example = "PRODUCTION")
    private String templateType;

    @Schema(description = "模板类型名称", example = "生产模板")
    private String templateTypeName;

    @Schema(description = "生产工单编号", example = "30001")
    private Long workOrderId;

    @Schema(description = "生产工单编码", example = "WO-20260730001")
    private String workOrderCode;

    @Schema(description = "生产工单名称", example = "生产工单")
    private String workOrderName;

    @Schema(description = "生产工单是否正在不合格评审中")
    private Boolean nonconformanceReviewPending;

    @Schema(description = "生产工单是否临时冻结")
    private Boolean temporaryFrozen;

    @Schema(description = "产品编号", example = "91001")
    private Long productId;

    @Schema(description = "产品编码", example = "PP-88")
    private String productCode;

    @Schema(description = "产品名称", example = "球囊扩张压力泵")
    private String productName;

    @Schema(description = "PQC 关联活跃订单编号", example = "880001")
    private Long activeOrderId;

    @Schema(description = "PQC 提交对应 eDHR 批次执行ID", example = "990001")
    private Long batchExecutionId;

    @Schema(description = "PQC 关联活跃订单是否已放行")
    private Boolean released;

    @Schema(description = "生产报工关联的任一活跃订单已有完工回执或放行申请，报工只读，不代表已上市放行")
    private Boolean productionReportLocked;

    @Schema(description = "PQC 检验任务编号", example = "980001")
    private Long pqcTaskId;

    private String batchRangeName;

    @Schema(description = "PQC 检验类型", example = "PATROL")
    private String inspectionType;

    @Schema(description = "PQC 业务日期")
    private LocalDate pqcBusinessDate;

    @Schema(description = "PQC 班次编码", example = "DAY")
    private String pqcShiftCode;

    @Schema(description = "PQC 检验轮次", example = "2")
    private Integer roundNo;

    @Schema(description = "PQC 同一次正式提交动作标识")
    private String pqcSubmissionGroupId;

    @Schema(description = "PQC 同一次正式提交的来源事件编号")
    private List<Long> groupedEventIds;

    @Schema(description = "PQC 同一次正式提交的来源 payload")
    private List<String> groupedOriginalPayloadJsons;

    @Schema(description = "来源报工编号", example = "7001")
    private Long sourceFeedbackId;

    @Schema(description = "来源记录本条目编号", example = "7101")
    private Long sourceRecordbookEntryId;

    @Schema(description = "来源记录本事件编号", example = "7201")
    private Long sourceRecordbookEventId;

    @Schema(description = "完成数量")
    private BigDecimal outputQuantity;

    @Schema(description = "当前生产工单总量")
    private BigDecimal workOrderQuantity;

    @Schema(description = "当前工单当前工序的有效报工分配累计数量")
    private BigDecimal processReportedQuantity;

    @Schema(description = "损耗数量")
    private BigDecimal lossQuantity;

    @Schema(description = "当前报工分配订单")
    private List<ReportAllocationRespVO> reportAllocations;

    @Schema(description = "当前已分配数量")
    private BigDecimal reportAllocatedQuantity;

    @Schema(description = "当前未分配数量")
    private BigDecimal reportUnallocatedQuantity;

    @Schema(description = "报工管理状态", example = "PARTIALLY_ALLOCATED")
    private String reportManagementStatus;

    @Schema(description = "报工分配放行状态", example = "PARTIALLY_RELEASED")
    private String reportReleaseStatus;

    @Schema(description = "损耗原因明细")
    private List<LossDetailRespVO> lossDetails;

    @Schema(description = "逐物料报工明细")
    private List<MaterialDetailRespVO> materialDetails;

    @Schema(description = "选用设备快照")
    private SelectedDeviceRespVO selectedDevice;
    private List<SelectedDeviceRespVO> selectedDevices;

    @Schema(description = "选用设备参数读数")
    private List<DeviceParameterReadingRespVO> deviceParameterReadings;

    @Schema(description = "提交摘要")
    private String submittedSummary;

    @Schema(description = "原始 payload")
    private String originalPayloadJson;
    private Long displayedRevisionId;
    private Long displayedReviewId;
    private Integer displayedReviewRound;
    private java.util.List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSubmissionReviewExpectedContext> expectedReviews;
    private java.util.List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail.InternalSubmission> internalReviewItems;

    @Schema(description = "PQC 结果", example = "PASS")
    private String pqcResult;

    @Schema(description = "PQC 摘要")
    private String pqcSummary;

    @Schema(description = "过程检验汇集状态", example = "AGGREGATED")
    private String processInspectionAggregationStatus;

    @Schema(description = "触发过程检验汇集的复核编号", example = "7003")
    private Long processInspectionReviewId;

    @Schema(description = "过程检验汇集时间")
    private LocalDateTime processInspectionAggregatedAt;

    @Schema(description = "FIFO 分配状态", example = "PARTIAL")
    private String fifoAllocationStatus;

    @Schema(description = "FIFO 分配摘要")
    private String fifoAllocationSummary;

    @Schema(description = "审核副本状态", example = "PENDING")
    private String auditCopyStatus;

    @Schema(description = "审核副本摘要")
    private String auditCopySummary;

    @Schema(description = "最新组长复核状态", example = "REJECTED")
    private String submissionReviewStatus;

    @Schema(description = "最新组长复核说明")
    private String submissionReviewRemark;

    @Schema(description = "最新组长复核人用户编号", example = "3001")
    private Long submissionReviewLeaderUserId;

    @Schema(description = "最新组长复核人姓名", example = "生产组长")
    private String submissionReviewLeaderUserName;

    @Schema(description = "最新组长复核时间")
    private LocalDateTime submissionReviewedAt;

    @Schema(description = "修改历史摘要")
    private String modificationHistorySummary;

    @Data
    @Accessors(chain = true)
    public static class SignatureRespVO {
        private Long signatureId;
        private String signerName;
        private LocalDateTime signedAt;
        private LocalDateTime completedAt;
    }

    @Data
    @Accessors(chain = true)
    public static class LossDetailRespVO {
        private Long reasonId;
        private String reasonCode;
        private String reasonName;
        private BigDecimal quantity;
    }

    @Data
    @Accessors(chain = true)
    public static class MaterialDetailRespVO {
        private Long materialId;
        private String materialCode;
        private String materialName;
        private BigDecimal outputQuantity;
        private BigDecimal lossQuantity;
        private List<LossDetailRespVO> lossDetails;
        private SelectedDeviceRespVO selectedDevice;
        private List<SelectedDeviceRespVO> selectedDevices;
        private List<DeviceParameterReadingRespVO> deviceParameterReadings;
    }

    @Data
    @Accessors(chain = true)
    public static class SelectedDeviceRespVO {
        private Long deviceId;
        private String deviceCode;
        private String deviceName;
    }

    @Data
    @Accessors(chain = true)
    public static class DeviceParameterReadingRespVO {
        private Long deviceId;
        private String deviceCode;
        private String deviceName;
        private String parameterCode;
        private String parameterName;
        private String unit;
        private Object value;
        private String textValue;
        private String valueType;
        private List<String> optionValues;
        private Map<String, Object> displayConfig;
        private BigDecimal lowerLimit;
        private BigDecimal upperLimit;
        private String validationMode;
        private List<cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterRange> ranges;
        private Integer decimalScale;
        private String parameterStatus;
    }

    @Data
    @Accessors(chain = true)
    public static class ReportAllocationRespVO {
        private Long allocationId;
        private Long activeOrderId;
        private Long workOrderId;
        private String workOrderCode;
        private BigDecimal allocatedQuantity;
        private BigDecimal overageQuantity;
        private Boolean needsAdjustment;
        private Boolean released;
        private Boolean editable;
    }

}
