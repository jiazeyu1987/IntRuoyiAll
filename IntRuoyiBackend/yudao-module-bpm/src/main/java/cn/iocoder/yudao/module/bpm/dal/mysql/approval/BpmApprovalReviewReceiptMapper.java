package cn.iocoder.yudao.module.bpm.dal.mysql.approval;
import cn.iocoder.yudao.module.bpm.dal.dataobject.approval.BpmApprovalReviewReceiptDO;
import org.apache.ibatis.annotations.*;
@Mapper
public interface BpmApprovalReviewReceiptMapper {
    // Same row and lock order for commit and recovery, including environments without ledger auditing.
    @Select("SELECT id FROM bpm_approval_review_prepare WHERE tenant_id=#{tenantId} AND actor_id=#{actor} "
            + "AND prepare_id=#{prepareId} AND owner_code='EDHR' AND source_task_type='EDHR_WORK_TASK' "
            + "AND source_task_id=#{taskId} FOR UPDATE")
    Long lockEdhrPreview(@Param("tenantId") Long tenantId, @Param("actor") Long actor,
                         @Param("prepareId") String prepareId, @Param("taskId") String taskId);

    @Select("SELECT idempotency_key FROM bpm_edhr_review_prepare_retirement WHERE tenant_id=#{tenantId} AND prepare_id=#{prepareId} FOR UPDATE")
    String retiredRequest(@Param("tenantId") Long tenantId, @Param("prepareId") String prepareId);

    @Insert("INSERT INTO bpm_edhr_review_prepare_retirement (tenant_id,prepare_id,actor_id,source_task_id,idempotency_key) "
            + "VALUES (#{tenantId},#{prepareId},#{actor},#{taskId},#{key})")
    int retirePreview(@Param("tenantId") Long tenantId, @Param("prepareId") String prepareId,
                      @Param("actor") Long actor, @Param("taskId") String taskId, @Param("key") String key);

    @Select("SELECT * FROM bpm_approval_review_receipt WHERE tenant_id=#{tenantId} AND idempotency_key=#{key}")
    BpmApprovalReviewReceiptDO selectExact(@Param("tenantId") Long tenantId,@Param("key") String key);
    @Select("SELECT * FROM bpm_approval_review_receipt WHERE tenant_id=#{tenantId} AND idempotency_key=#{key} AND actor_id=#{actorId} AND operator_id=#{actorId}")
    BpmApprovalReviewReceiptDO selectExactForActor(@Param("tenantId") Long tenantId,
            @Param("key") String key,@Param("actorId") Long actorId);
    @Select("SELECT * FROM bpm_approval_review_receipt WHERE tenant_id=#{tenantId} AND idempotency_key=#{key} FOR UPDATE")
    BpmApprovalReviewReceiptDO selectExactCurrent(@Param("tenantId") Long tenantId,@Param("key") String key);
    @Insert("INSERT INTO bpm_approval_review_receipt (id,tenant_id,actor_id,operator_id,identity_domain,idempotency_key,request_hash,request_hash_version,prepare_id,identity_json,content_policy_version,subject_version,preview_content_hash,canonical_business_content_json,action_code,reason,center_signature_id,center_evidence_hash,signature_creation_audit_id,result_code,resulting_status,domain_links_json,response_json,receipt_audit_id,receipt_record_hash,committed_at) VALUES (#{id},#{tenantId},#{actorId},#{operatorId},#{identityDomain},#{idempotencyKey},#{requestHash},#{requestHashVersion},#{prepareId},#{identityJson},#{contentPolicyVersion},#{subjectVersion},#{previewContentHash},#{canonicalBusinessContentJson},#{actionCode},#{reason},#{centerSignatureId},#{centerEvidenceHash},#{signatureCreationAuditId},#{resultCode},#{resultingStatus},#{domainLinksJson},#{responseJson},#{receiptAuditId},#{receiptRecordHash},#{committedAt})")
    int insert(BpmApprovalReviewReceiptDO row);
}
