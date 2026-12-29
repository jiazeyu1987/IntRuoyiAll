package cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback;

import org.apache.ibatis.annotations.*;
import java.time.LocalDateTime;
import java.util.List;

/** Read real transitions and historical signed reviews, deduplicated by evidence hash. */
@Mapper
public interface MesFeedbackApprovalFactMapper {
    String FACTS = "(SELECT tenant_id, feedback_id, action, actor_id, acted_at, reason, "
            + "CONCAT('event:',id) evidence, id sequence_id FROM mes_pro_feedback_approval_event WHERE deleted=0 "
            + "UNION ALL SELECT s.tenant_id, CAST(s.task_id AS UNSIGNED), s.action_code, s.actor_id, s.signed_at, s.reason, "
            + "CONCAT('signature:',s.id), s.id FROM system_electronic_signature s WHERE s.deleted=0 "
            + "AND s.module_code='BPM' AND s.subject_type='BPM_APPROVAL_TASK' "
            + "AND s.node_code='MES_PRO_FEEDBACK' AND s.action_code IN ('APPROVE','REJECT') "
            + "AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json,'$.moduleCode'))='MES_FEEDBACK' "
            + "AND NOT EXISTS (SELECT 1 FROM mes_pro_feedback_approval_event e WHERE e.deleted=0 "
            + "AND e.tenant_id=s.tenant_id AND e.feedback_id=CAST(s.task_id AS UNSIGNED) AND e.signature_evidence_hash=s.evidence_hash))";

    @Select("SELECT action, actor_id, acted_at, reason, evidence FROM " + FACTS
            + " fact WHERE tenant_id=#{tenantId} AND feedback_id=#{feedbackId} ORDER BY acted_at,sequence_id")
    List<Fact> selectFacts(@Param("tenantId") Long tenantId, @Param("feedbackId") Long feedbackId);

    @lombok.Data
    class Fact {
        private String action;
        private Long actorId;
        private LocalDateTime actedAt;
        private String reason;
        private String evidence;
    }
}
