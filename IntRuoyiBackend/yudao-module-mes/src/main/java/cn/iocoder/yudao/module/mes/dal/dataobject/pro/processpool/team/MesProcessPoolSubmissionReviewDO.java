package cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team;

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

import java.time.LocalDateTime;

@TableName("mes_pro_process_pool_submission_review")
@KeySequence("mes_pro_process_pool_submission_review_seq")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class MesProcessPoolSubmissionReviewDO extends TenantBaseDO {

    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    @TableId
    private Long id;

    private Long eventId;
    private Long leaderUserId;
    private String leaderType;
    private String reviewStatus;
    private String reviewRemark;
    private LocalDateTime reviewedAt;
    private Long reviewSignatureId;
    private Long reviewSignatureUserId;
    private String reviewSignatureSnapshotJson;
    private Integer reviewRound;
    private Long sourceRevisionId;
    private Long supersededReviewId;
    private Boolean simulated;
    private String simulationStage;
    private String simulationRunId;

    // 撤回批准会替代上一轮批准。普通驳回（含更正后再次驳回）不要求原员工再改。
    public boolean withdrawsProductionApproval() {
        return "PRODUCTION".equals(leaderType) && STATUS_REJECTED.equals(reviewStatus)
                && supersededReviewId != null && sourceRevisionId == null;
    }

    public static boolean hasApprovedReviewEvidence(MesProcessPoolSubmissionReviewDO review) {
        return review != null
                && review.getId() != null
                && MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(review.getReviewStatus())
                && review.getReviewedAt() != null
                && review.getReviewSignatureId() != null
                && review.getReviewSignatureUserId() != null
                && cn.hutool.core.util.StrUtil.isNotBlank(review.getReviewSignatureSnapshotJson());
    }
}
