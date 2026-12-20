package cn.iocoder.yudao.module.mes.dal.dataobject.pro.route;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** 独立于普通路线草稿；一张单只允许整单审批和生效。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mes_pro_route_product_migration")
public class MesProRouteProductMigrationDO extends TenantBaseDO {
    @TableId
    private Long id;
    /** 无 BOM 纠正整单首行 ID；普通迁移为空。只有首行持有审批请求 ID。 */
    private Long correctionId;
    private boolean futureOnly;
    private Long itemId;
    private String itemCode;
    private String specification;
    private Long sourceRouteId;
    private Long sourceProjectId;
    private String sourceLabel;
    private Long sourceVersionId;
    private Long targetRouteId;
    private Long targetProjectId;
    private String targetLabel;
    private Long targetVersionId;
    private Integer bomCount;
    private String fingerprint;
    private String reason;
    private String status;
    private Long applicantId;
    private Long approvalRequestId;
    private String processInstanceId;
    private LocalDateTime submittedTime;
    private Long decisionBy;
    private String decisionReason;
    private Long publishedSourceVersionId;
    private Long publishedTargetVersionId;
}
