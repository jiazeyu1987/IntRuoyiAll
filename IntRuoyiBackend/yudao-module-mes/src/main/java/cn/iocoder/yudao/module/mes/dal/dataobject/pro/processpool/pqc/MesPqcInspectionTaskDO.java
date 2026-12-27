package cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

import java.time.LocalDate;

@TableName("mes_pqc_inspection_task")
@KeySequence("mes_pqc_inspection_task_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class MesPqcInspectionTaskDO extends TenantBaseDO {

    public static final String TASK_STATUS_PENDING = "PENDING";
    public static final String TASK_STATUS_SUBMITTED = "SUBMITTED";
    public static final String TASK_STATUS_CONFIRMED = "CONFIRMED";

    @TableId
    private Long id;

    private Long activeOrderId;
    /** Order-level inspection tab; historical and initial tasks belong to group 1. */
    @Builder.Default
    @com.baomidou.mybatisplus.annotation.TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.NEVER)
    private Integer inspectionGroupNo = 1;
    private Long workOrderId;
    private Long routeId;
    private Long routeVersionId;
    private Long routeProcessId;
    private Long processId;
    private Long dccProjectCodeId;
    private String dccProjectCode;
    private String dccProjectName;
    private Long qaRegulationId;
    private Long qaProcessId;
    private String qaItemCode;
    private Long regulationVersionId;
    private String qaRegulationVersionNo;
    private String inspectionType;
    private String inspectionRuleKey;
    private LocalDate businessDate;
    /** 手动登记的工序日合计。未分日的初始任务及整单末检为空。 */
    private Long dailyProductionQuantity;
    private String shiftCode;
    private Integer roundNo;
    private Integer plannedInspectionQuantity;
    /** Frozen sampling quantities by QA item; one task covers one QA process and inspection stage. */
    private String inspectionItemPlanJson;
    private String draftInspectionItemQuantityJson;
    private String inspectionSamplingPlanJson;
    private Integer actualInspectionQuantity;
    private String taskStatus;
    // 已签检验始终保留原始版本。只有核对过且要求相同的项目才能对应到新计划。
    private Long planRouteVersionId;
    private Long planRegulationVersionId;
    private Long planQaProcessId;
    private Boolean superseded;

    public Long currentRouteVersionId() {
        return planRouteVersionId == null ? routeVersionId : planRouteVersionId;
    }

    public Long currentRegulationVersionId() {
        return planRegulationVersionId == null ? regulationVersionId : planRegulationVersionId;
    }

    public Long currentQaProcessId() {
        return planQaProcessId == null ? qaProcessId : planQaProcessId;
    }

    private String cancelReason;
    private Long cancelledBy;
    private java.time.LocalDateTime cancelledAt;
    private String submittedContentHash;
    private Long submittedEventId;
    private Boolean simulated;
    private String simulationStage;
    private String simulationRunId;
}
