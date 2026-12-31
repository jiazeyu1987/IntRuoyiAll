package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool;

/** 退回后复用原事件。提交时间和选填的完成时间必须来自同一次本人重签。 */
public final class MesPqcSubmissionTimeSql {
    private MesPqcSubmissionTimeSql() {}

    public static final String HAS_RESUBMISSION = """
            pool_event.event_type = 'PQC_INSPECTION' AND JSON_VALID(pool_event.raw_payload)
            AND JSON_EXTRACT(pool_event.raw_payload, '$.pqcResubmissionRejectedReviewId') IS NOT NULL
            """;

    // 后续组长更正可能保留同一个退回标记。仅标记发生变化的那次有效签署算重新提交。
    private static final String RESUBMISSION_SOURCE = """
             FROM mes_pro_process_pool_event_revision resub
             JOIN mes_pro_process_pool_submission_review rejected
               ON rejected.tenant_id = resub.tenant_id AND rejected.event_id = resub.event_id
              AND rejected.deleted = 0 AND rejected.leader_type = 'PQC' AND rejected.review_status = 'REJECTED'
              AND rejected.reviewed_at <= resub.server_revision_time
             JOIN system_electronic_signature resub_sign
               ON resub_sign.tenant_id = resub.tenant_id AND resub_sign.id = resub.revision_signature_id
              AND resub_sign.deleted = 0 AND resub_sign.module_code = 'MES' AND resub_sign.action_code = 'FIELD_CHANGE'
              AND resub_sign.verification_status = 'VALID' AND resub_sign.actor_id = resub.revision_signature_user_id
             WHERE resub.tenant_id = pool_event.tenant_id AND resub.event_id = pool_event.id
               AND resub.deleted = 0 AND resub.revision_status = 'EFFECTIVE'
               AND resub.revision_signature_user_id = pool_event.actual_employee_id
               AND resub.modified_by_user_id = pool_event.actual_employee_id
               AND JSON_TYPE(JSON_EXTRACT(pool_event.raw_payload, '$.pqcResubmissionRejectedReviewId')) IN ('INTEGER','UNSIGNED INTEGER')
               AND JSON_UNQUOTE(JSON_EXTRACT(pool_event.raw_payload, '$.pqcResubmissionRejectedReviewId')) = CONCAT('', rejected.id)
               AND JSON_VALID(resub.before_payload) AND JSON_VALID(resub.after_payload)
               AND JSON_EXTRACT(resub.after_payload, '$.pqcResubmissionRejectedReviewId') =
                   JSON_EXTRACT(pool_event.raw_payload, '$.pqcResubmissionRejectedReviewId')
               AND JSON_EXTRACT(resub.after_payload, '$.supersededReviewId') =
                   JSON_EXTRACT(resub.after_payload, '$.pqcResubmissionRejectedReviewId')
               AND (JSON_EXTRACT(resub.before_payload, '$.pqcResubmissionRejectedReviewId') IS NULL
                    OR JSON_EXTRACT(resub.before_payload, '$.pqcResubmissionRejectedReviewId') <>
                       JSON_EXTRACT(resub.after_payload, '$.pqcResubmissionRejectedReviewId'))
            """;

    static final String RESUBMITTED_AT = "(SELECT resub.server_revision_time " + RESUBMISSION_SOURCE + ")";
    public static final String RESUBMISSION_SIGNATURE_ID = "(SELECT resub_sign.id " + RESUBMISSION_SOURCE + ")";
    // 未手选完成时间时只取同一笔签名的签署时间，重签不可借用首签。
    static final String ORIGINAL_COMPLETED_AT = "COALESCE(s.business_occurred_at, s.signed_at)";
    static final String COMPLETED_AT = "CASE WHEN " + HAS_RESUBMISSION
            + " THEN (SELECT COALESCE(resub_sign.business_occurred_at, resub_sign.signed_at) " + RESUBMISSION_SOURCE + ")"
            + " ELSE " + ORIGINAL_COMPLETED_AT + " END";

    static final String SIGNED_AT = "CASE WHEN " + HAS_RESUBMISSION
            + " THEN (SELECT resub_sign.signed_at " + RESUBMISSION_SOURCE + ") ELSE s.signed_at END";

    public static final String SUBMITTED_AT = "CASE WHEN " + HAS_RESUBMISSION + " THEN " + RESUBMITTED_AT
            + " ELSE pool_event.server_submit_time END";

    public static final String GROUP_RESUBMITTED_AT = ("CASE WHEN " + HAS_RESUBMISSION + " THEN "
            + RESUBMITTED_AT + " END").replace("pool_event.", "group_event.");
}
