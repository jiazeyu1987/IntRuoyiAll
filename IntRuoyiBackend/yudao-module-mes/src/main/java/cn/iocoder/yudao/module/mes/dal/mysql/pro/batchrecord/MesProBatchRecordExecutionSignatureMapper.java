package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProBatchRecordExecutionSignaturePageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Mapper
public interface MesProBatchRecordExecutionSignatureMapper extends BaseMapperX<MesProBatchRecordExecutionSignatureDO> {

    // Batch IDs and execution IDs use independent sequences. Only form actions belong in this view.
    @Select("""
            SELECT * FROM (
                SELECT s.id, s.tenant_id, e.id AS execution_id, s.action_code AS action_type,
                       s.actor_id, s.signed_at, s.business_occurred_at, s.signed_at AS signature_display_at,
                       'SERVER_TIME' AS signature_time_mode, s.process_instance_id, s.task_id AS bpm_task_id,
                       s.node_code AS bpm_task_definition_key, s.reason, s.reason AS comment,
                       s.meaning_label AS signature_purpose, s.authentication_method,
                       CASE WHEN s.authentication_method LIKE '%PIN' THEN 'PIN' ELSE 'PASSWORD' END AS signature_mode,
                       1 AS password_verified,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureIdentity.displayName')), 'null') AS actor_name,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureIdentity.displayName')), 'null') AS actor_nickname_snapshot,
                       NULL AS actor_username_snapshot, NULL AS actor_dept_name_snapshot,
                       NULL AS actor_post_names_snapshot, NULL AS actor_role_names_snapshot,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.bpmTaskName')), '') AS bpm_task_name,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureCellKey')), '') AS signature_cell_key,
                       CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureRowIndex')), '') AS UNSIGNED) AS signature_row_index,
                       CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureColumnIndex')), '') AS UNSIGNED) AS signature_column_index,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceType')), '') AS review_source_type,
                       CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceId')), '') AS UNSIGNED) AS review_source_id,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.reviewSourceName')), '') AS review_source_name,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.approvalResult')), '') AS approval_result,
                       CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.fieldAuditRevision')), '') AS UNSIGNED) AS field_audit_revision,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.fieldAuditHeadHash')), '') AS field_audit_head_hash,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.cellValuesHash')), '') AS cell_values_hash,
                       NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.signatureChallengeHash')), '') AS signature_challenge_hash
                FROM system_electronic_signature s
                JOIN mes_pro_batch_record_execution e ON e.tenant_id = s.tenant_id AND e.deleted = 0
                  AND CAST(e.id AS CHAR) = JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.executionId'))
                WHERE s.deleted = 0 AND s.verification_status = 'VALID'
                  AND s.module_code = 'MES' AND s.subject_type = 'MES_BATCH_RECORD'
                  AND s.action_code IN ('SUBMIT','FORM_REVIEW','FIELD_CHANGE','REVIEW_APPROVE','APPROVE','REJECT','ARCHIVE_SEAL')
                  AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.adapter')) = 'MES_BATCH_RECORD'
                  AND JSON_UNQUOTE(JSON_EXTRACT(s.canonical_content_json, '$.actionType')) = s.action_code
            ) mes_pro_batch_record_execution_signature ${ew.customSqlSegment}
            """)
    List<MesProBatchRecordExecutionSignatureDO> selectFormalSignatures(
            IPage<MesProBatchRecordExecutionSignatureDO> page,
            @Param("ew") Wrapper<MesProBatchRecordExecutionSignatureDO> filters);

    default List<MesProBatchRecordExecutionSignatureDO> selectListByExecutionId(Long executionId) {
        return selectFormalSignatures(null, new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .eq(MesProBatchRecordExecutionSignatureDO::getExecutionId, executionId)
                .orderByDesc(MesProBatchRecordExecutionSignatureDO::getSignedAt));
    }

    default List<MesProBatchRecordExecutionSignatureDO> selectListByReviewSource(String reviewSourceType,
                                                                                   Long reviewSourceId) {
        return selectList(new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .eq(MesProBatchRecordExecutionSignatureDO::getReviewSourceType, reviewSourceType)
                .eq(MesProBatchRecordExecutionSignatureDO::getReviewSourceId, reviewSourceId)
                .orderByAsc(MesProBatchRecordExecutionSignatureDO::getSignedAt)
                .orderByAsc(MesProBatchRecordExecutionSignatureDO::getId));
    }

    default List<MesProBatchRecordExecutionSignatureDO> selectTimelineListByExecutionId(Long executionId) {
        return selectFormalSignatures(null, new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .eq(MesProBatchRecordExecutionSignatureDO::getExecutionId, executionId)
                .orderByAsc(MesProBatchRecordExecutionSignatureDO::getSignedAt)
                .orderByAsc(MesProBatchRecordExecutionSignatureDO::getId));
    }

    default List<MesProBatchRecordExecutionSignatureDO> selectResponsibilityListByIds(
            Collection<Long> signatureIds) {
        if (signatureIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .in(MesProBatchRecordExecutionSignatureDO::getId, signatureIds)
                .orderByAsc(MesProBatchRecordExecutionSignatureDO::getId));
    }

    default PageResult<MesProBatchRecordExecutionSignatureDO> selectPage(MesProBatchRecordExecutionSignaturePageReqVO reqVO) {
        return selectPage(reqVO, (Collection<Long>) null);
    }

    default List<Long> selectExecutionIdsByActorName(String actorName) {
        return selectFormalSignatures(null, new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                        .likeIfPresent(MesProBatchRecordExecutionSignatureDO::getActorName, actorName))
                .stream()
                .map(MesProBatchRecordExecutionSignatureDO::getExecutionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    default PageResult<MesProBatchRecordExecutionSignatureDO> selectPage(MesProBatchRecordExecutionSignaturePageReqVO reqVO,
                                                                         Collection<Long> executionIds) {
        var filters = ListFilterQueryUtils.apply(reqVO, new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .eqIfPresent(MesProBatchRecordExecutionSignatureDO::getExecutionId, reqVO.getExecutionId())
                .inIfPresent(MesProBatchRecordExecutionSignatureDO::getExecutionId, executionIds)
                .eqIfPresent(MesProBatchRecordExecutionSignatureDO::getActionType, reqVO.getActionType())
                .eqIfPresent(MesProBatchRecordExecutionSignatureDO::getActorId, reqVO.getActorId())
                .likeIfPresent(MesProBatchRecordExecutionSignatureDO::getActorName, reqVO.getActorName())
                .eqIfPresent(MesProBatchRecordExecutionSignatureDO::getProcessInstanceId, reqVO.getProcessInstanceId())
                .eqIfPresent(MesProBatchRecordExecutionSignatureDO::getBpmTaskId, reqVO.getBpmTaskId())
                .betweenIfPresent(MesProBatchRecordExecutionSignatureDO::getSignedAt,
                        reqVO.getSignedAtStart() == null ? reqVO.getBeginSignedAt() : reqVO.getSignedAtStart(),
                        reqVO.getSignedAtEnd() == null ? reqVO.getEndSignedAt() : reqVO.getSignedAtEnd())
                .apply(cn.hutool.core.util.StrUtil.isNotBlank(reqVO.getExecutionCode()), "EXISTS (SELECT 1 FROM mes_pro_batch_record_execution e WHERE e.id = mes_pro_batch_record_execution_signature.execution_id AND e.tenant_id = mes_pro_batch_record_execution_signature.tenant_id AND e.deleted = 0 AND e.execution_code LIKE {0})", "%" + reqVO.getExecutionCode() + "%")
                .orderByDesc(MesProBatchRecordExecutionSignatureDO::getSignedAt)
                .orderByDesc(MesProBatchRecordExecutionSignatureDO::getId), java.util.Map.ofEntries(
                java.util.Map.entry("execution", text("COALESCE((SELECT e.execution_code FROM mes_pro_batch_record_execution e WHERE e.id = mes_pro_batch_record_execution_signature.execution_id AND e.deleted = 0 AND e.tenant_id = mes_pro_batch_record_execution_signature.tenant_id), CONCAT('执行 #', execution_id))")),
                java.util.Map.entry("actionType", text("CASE action_type WHEN 'FIELD_CHANGE' THEN '字段变更' WHEN 'FORM_REVIEW' THEN '表单复核' WHEN 'SUBMIT' THEN '提交审批' WHEN 'REVIEW_APPROVE' THEN '审核签名' WHEN 'APPROVE' THEN '最终批准' WHEN 'REJECT' THEN '审批驳回' WHEN 'ARCHIVE_SEAL' THEN '归档封存' ELSE COALESCE(action_type, '') END")),
                java.util.Map.entry("meaningText", text("CASE action_type WHEN 'FIELD_CHANGE' THEN '字段变更' WHEN 'FORM_REVIEW' THEN '表单复核' WHEN 'SUBMIT' THEN '提交审批' WHEN 'REVIEW_APPROVE' THEN '审核签名' WHEN 'APPROVE' THEN '最终批准' WHEN 'REJECT' THEN '审批驳回' WHEN 'ARCHIVE_SEAL' THEN '归档封存' ELSE COALESCE(action_type, '') END")),
                java.util.Map.entry("actorName", text("COALESCE(NULLIF(actor_name,''), '--')")),
                java.util.Map.entry("actorUsernameSnapshot", text("COALESCE(NULLIF(actor_username_snapshot,''), '--')")),
                java.util.Map.entry("actorDeptPost", text("CONCAT(COALESCE(NULLIF(actor_dept_name_snapshot,''), '--'), ' ', COALESCE(NULLIF(actor_post_names_snapshot,''), '--'))")),
                java.util.Map.entry("actorRoleNamesSnapshot", text("COALESCE(NULLIF(actor_role_names_snapshot,''), '--')")),
                java.util.Map.entry("signaturePurpose", text("COALESCE(NULLIF(signature_purpose,''), CASE action_type WHEN 'FIELD_CHANGE' THEN '字段变更' WHEN 'FORM_REVIEW' THEN '表单复核' WHEN 'SUBMIT' THEN '提交审批' WHEN 'REVIEW_APPROVE' THEN '审核签名' WHEN 'APPROVE' THEN '最终批准' WHEN 'REJECT' THEN '审批驳回' WHEN 'ARCHIVE_SEAL' THEN '归档封存' ELSE COALESCE(action_type, '') END)")),
                java.util.Map.entry("signatureConfirm", text("CONCAT(CASE signature_mode WHEN 'PASSWORD' THEN '密码签名' WHEN 'PIN' THEN 'PIN 码签名' ELSE COALESCE(signature_mode,'') END, ' ', CASE WHEN password_verified THEN '通过' ELSE '失败' END)")),
                java.util.Map.entry("comment", text("COALESCE(NULLIF(reason,''), NULLIF(comment,''), '--')")),
                java.util.Map.entry("signedAt", dateTime("signed_at"))));
        if (PageParam.PAGE_SIZE_NONE.equals(reqVO.getPageSize())) {
            var all = selectFormalSignatures(null, filters);
            return new PageResult<>(all, (long) all.size());
        }
        IPage<MesProBatchRecordExecutionSignatureDO> page = MyBatisUtils.buildPage(reqVO);
        var rows = selectFormalSignatures(page, filters);
        return new PageResult<>(rows, page.getTotal());
    }
}
