package cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;
import java.time.LocalDateTime;
/** Actual transitions, never inferred from mutable draft fields. */
@TableName("mes_pro_feedback_approval_event")
@Data @EqualsAndHashCode(callSuper = true) @Builder @NoArgsConstructor @AllArgsConstructor
public class MesProFeedbackApprovalEventDO extends TenantBaseDO {
    @TableId private Long id;
    private Long feedbackId;
    private String action;
    private Long actorId;
    private LocalDateTime actedAt;
    private String reason;
    private String signatureEvidenceHash;
}
