package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Collection;

@Mapper
public interface MesProEdhrNonconformanceReviewMapper extends BaseMapperX<MesProEdhrNonconformanceReviewDO> {

    @lombok.Data
    @lombok.experimental.Accessors(chain = true)
    class FreezeCount {
        private String scope;
        private Long scopeId;
        private Long reviewCount;
    }

    default List<FreezeCount> selectFreezeCounts(Collection<Long> batchIds, Collection<Long> workOrderIds,
                                                Collection<Long> activeOrderIds) {
        if (batchIds.isEmpty()) return List.of();
        return selectFreezeCountsInternal(batchIds, workOrderIds, activeOrderIds,
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
    }

    @Select("""
            <script>
            SELECT 'BATCH' AS scope, r.batch_execution_id AS scope_id, COUNT(*) AS review_count
            FROM mes_pro_edhr_nonconformance_review r
            WHERE r.tenant_id = #{tenantId} AND r.deleted = 0
              AND CAST(r.review_status AS BINARY) = CAST('pending_review' AS BINARY)
              AND r.batch_execution_id IN
              <foreach collection="batchIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY r.batch_execution_id
            <if test="!workOrderIds.isEmpty()">
            UNION ALL
            SELECT 'WORK_ORDER' AS scope, r.work_order_id AS scope_id, COUNT(*) AS review_count
            FROM mes_pro_edhr_nonconformance_review r
            WHERE r.tenant_id = #{tenantId} AND r.deleted = 0
              AND (r.review_status = 'pending_review' OR r.disposition = 'void')
              AND r.work_order_id IN
              <foreach collection="workOrderIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY r.work_order_id
            </if>
            <if test="!activeOrderIds.isEmpty()">
            UNION ALL
            SELECT 'ACTIVE_ORDER' AS scope, r.active_order_id AS scope_id, COUNT(*) AS review_count
            FROM mes_pro_edhr_nonconformance_review r
            WHERE r.tenant_id = #{tenantId} AND r.deleted = 0
              AND CAST(r.source_type AS BINARY) &lt;&gt; CAST('PQC_RELEASE' AS BINARY)
              AND (r.review_status = 'pending_review' OR r.disposition = 'void')
              AND r.active_order_id IN
              <foreach collection="activeOrderIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY r.active_order_id
            </if>
            </script>
            """)
    List<FreezeCount> selectFreezeCountsInternal(@Param("batchIds") Collection<Long> batchIds,
            @Param("workOrderIds") Collection<Long> workOrderIds,
            @Param("activeOrderIds") Collection<Long> activeOrderIds, @Param("tenantId") Long tenantId);

    String STATUS_PENDING_REVIEW = "pending_review";

    @Select("SELECT * FROM mes_pro_edhr_nonconformance_review WHERE id = #{id} "
            + "AND deleted = b'0' FOR UPDATE")
    MesProEdhrNonconformanceReviewDO selectByIdForUpdate(@Param("id") Long id);

    @Select("SELECT * FROM mes_pro_edhr_nonconformance_review "
            + "WHERE tenant_id = #{tenantId} AND idempotency_key = #{idempotencyKey} "
            + "AND deleted = b'0' FOR UPDATE")
    MesProEdhrNonconformanceReviewDO selectByTenantAndIdempotencyKeyForUpdate(
            @Param("tenantId") Long tenantId, @Param("idempotencyKey") String idempotencyKey);

    @Select("SELECT * FROM mes_pro_edhr_nonconformance_review "
            + "WHERE tenant_id = #{tenantId} AND idempotency_key = #{idempotencyKey} AND deleted = b'0'")
    MesProEdhrNonconformanceReviewDO selectByTenantAndIdempotencyKey(
            @Param("tenantId") Long tenantId, @Param("idempotencyKey") String idempotencyKey);

    @Update("UPDATE mes_pro_edhr_nonconformance_review "
            + "SET qa_create_signature_id = #{signatureId}, qa_signature = #{signature}, qa_user_id = #{qaUserId} "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = b'0'")
    int attachCreateSignature(@Param("tenantId") Long tenantId, @Param("id") Long id,
                              @Param("signatureId") Long signatureId, @Param("signature") String signature,
                              @Param("qaUserId") Long qaUserId);

    default PageResult<MesProEdhrNonconformanceReviewDO> selectPage(
            MesProEdhrNonconformanceReviewPageReqVO reqVO) {
        return selectPage(reqVO, buildPageQuery(reqVO));
    }

    default PageResult<MesProEdhrNonconformanceReviewDO> selectPendingPage(
            MesProEdhrNonconformanceReviewPageReqVO reqVO) {
        return selectPage(reqVO, buildPageQuery(reqVO)
                .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW));
    }

    default MesProEdhrNonconformanceReviewDO selectPendingByBatchExecutionId(Long batchExecutionId) {
        return selectOne(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getBatchExecutionId, batchExecutionId)
                .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW)
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId));
    }

    default MesProEdhrNonconformanceReviewDO selectPendingBySource(String sourceType, Long sourceId) {
        if (sourceType == null || sourceType.isBlank() || sourceId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getSourceType, sourceType)
                .eq(MesProEdhrNonconformanceReviewDO::getSourceId, sourceId)
                .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW)
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId)
                .last("LIMIT 1"));
    }

    default MesProEdhrNonconformanceReviewDO selectLatestBySource(String sourceType, Long sourceId) {
        if (sourceType == null || sourceType.isBlank() || sourceId == null) {
            return null;
        }
        return selectOne(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getSourceType, sourceType)
                .eq(MesProEdhrNonconformanceReviewDO::getSourceId, sourceId)
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId)
                .last("LIMIT 1"));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectLatestBySourceIds(
            String sourceType, Collection<Long> sourceIds) {
        return selectLatestBySourceIds(sourceType, sourceIds, null);
    }

    default List<MesProEdhrNonconformanceReviewDO> selectLatestBySourceIds(
            String sourceType, Collection<Long> sourceIds, Long tenantId) {
        if (sourceType == null || sourceType.isBlank() || sourceIds == null || sourceIds.isEmpty()) {
            return List.of();
        }
        return selectLatestBySourceIdsInternal(sourceType, sourceIds, tenantId);
    }

    @Select({
            "<script>",
            "SELECT r.* FROM mes_pro_edhr_nonconformance_review r",
            "WHERE r.source_type = #{sourceType} AND r.deleted = FALSE",
            "<if test='tenantId != null'> AND r.tenant_id = #{tenantId} </if>",
            "  AND r.source_id IN",
            "  <foreach collection='sourceIds' item='sourceId' open='(' separator=',' close=')'>",
            "    #{sourceId}",
            "  </foreach>",
            "  AND NOT EXISTS (",
            "    SELECT 1 FROM mes_pro_edhr_nonconformance_review newer",
            "    WHERE newer.source_type = r.source_type",
            "      AND newer.source_id = r.source_id",
            "      AND newer.deleted = FALSE",
            "<if test='tenantId != null'>      AND newer.tenant_id = #{tenantId} </if>",
            "      AND newer.id &gt; r.id",
            "  )",
            "ORDER BY r.id DESC",
            "</script>"
    })
    List<MesProEdhrNonconformanceReviewDO> selectLatestBySourceIdsInternal(
            @Param("sourceType") String sourceType,
            @Param("sourceIds") Collection<Long> sourceIds,
            @Param("tenantId") Long tenantId);

    default List<MesProEdhrNonconformanceReviewDO> selectLatestByActiveOrderIds(
            Collection<Long> activeOrderIds, Long tenantId) {
        if (activeOrderIds == null || activeOrderIds.isEmpty()) {
            return List.of();
        }
        return selectLatestByActiveOrderIdsInternal(activeOrderIds, tenantId);
    }

    default List<MesProEdhrNonconformanceReviewDO> selectListByActiveOrderIds(
            Collection<Long> activeOrderIds, Long tenantId) {
        if (activeOrderIds == null || activeOrderIds.isEmpty()) {
            return List.of();
        }
        return selectListByActiveOrderIdsInternal(activeOrderIds, tenantId);
    }

    @Select({
            "<script>",
            "SELECT r.* FROM mes_pro_edhr_nonconformance_review r",
            "WHERE r.active_order_id IN",
            "  <foreach collection='activeOrderIds' item='activeOrderId' open='(' separator=',' close=')'>",
            "    #{activeOrderId}",
            "  </foreach>",
            "  AND r.deleted = FALSE",
            "  <if test='tenantId != null'> AND r.tenant_id = #{tenantId} </if>",
            "ORDER BY r.id DESC",
            "</script>"
    })
    List<MesProEdhrNonconformanceReviewDO> selectListByActiveOrderIdsInternal(
            @Param("activeOrderIds") Collection<Long> activeOrderIds,
            @Param("tenantId") Long tenantId);

    @Select({
            "<script>",
            "SELECT r.* FROM mes_pro_edhr_nonconformance_review r",
            "WHERE r.active_order_id IN",
            "  <foreach collection='activeOrderIds' item='activeOrderId' open='(' separator=',' close=')'>",
            "    #{activeOrderId}",
            "  </foreach>",
            "  AND r.deleted = b'0'",
            "<if test='tenantId != null'> AND r.tenant_id = #{tenantId} </if>",
            "  AND NOT EXISTS (",
            "    SELECT 1 FROM mes_pro_edhr_nonconformance_review newer",
            "    WHERE newer.active_order_id = r.active_order_id",
            "      AND newer.deleted = b'0'",
            "<if test='tenantId != null'>      AND newer.tenant_id = #{tenantId} </if>",
            "      AND newer.id &gt; r.id",
            "  )",
            "ORDER BY r.id DESC",
            "</script>"
    })
    List<MesProEdhrNonconformanceReviewDO> selectLatestByActiveOrderIdsInternal(
            @Param("activeOrderIds") Collection<Long> activeOrderIds,
            @Param("tenantId") Long tenantId);


    default Long selectPendingCountByWorkOrderId(Long workOrderId) {
        return selectCount(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getWorkOrderId, workOrderId)
                .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW));
    }

    default Long selectPendingCount() {
        return selectCount(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectBlockingByWorkOrderIds(Collection<Long> workOrderIds) {
        if (workOrderIds.isEmpty()) {
            return List.of();
        }
        return selectList(blockingReviewQuery()
                .select(MesProEdhrNonconformanceReviewDO::getWorkOrderId)
                .in(MesProEdhrNonconformanceReviewDO::getWorkOrderId, workOrderIds));
    }

    default Long selectBlockingCountByWorkOrderId(Long workOrderId) {
        return selectCount(blockingReviewQuery().eq(MesProEdhrNonconformanceReviewDO::getWorkOrderId, workOrderId));
    }

    default MesProEdhrNonconformanceReviewDO selectFirstBlockingByWorkOrderId(Long workOrderId) {
        return selectOne(blockingReviewQuery()
                .eq(MesProEdhrNonconformanceReviewDO::getWorkOrderId, workOrderId)
                .last("ORDER BY CASE WHEN review_status = 'pending_review' THEN 0 ELSE 1 END, id DESC LIMIT 1"));
    }

    default MesProEdhrNonconformanceReviewDO selectFirstBlockingPqcSubmissionByActiveOrderId(Long activeOrderId) {
        return selectOne(blockingPqcSubmissionQuery()
                .eq(MesProEdhrNonconformanceReviewDO::getActiveOrderId, activeOrderId)
                .last("ORDER BY CASE WHEN review_status = 'pending_review' THEN 0 ELSE 1 END, id DESC LIMIT 1"));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectBlockingPqcSubmissionsByActiveOrderIds(Collection<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return selectList(blockingPqcSubmissionQuery()
                .select(MesProEdhrNonconformanceReviewDO::getActiveOrderId)
                .in(MesProEdhrNonconformanceReviewDO::getActiveOrderId, ids));
    }

    private static LambdaQueryWrapper<MesProEdhrNonconformanceReviewDO> blockingPqcSubmissionQuery() {
        return blockingReviewQuery().ne(MesProEdhrNonconformanceReviewDO::getSourceType, "PQC_RELEASE");
    }

    private static LambdaQueryWrapper<MesProEdhrNonconformanceReviewDO> blockingReviewQuery() {
        return new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .and(query -> query
                        .eq(MesProEdhrNonconformanceReviewDO::getReviewStatus, STATUS_PENDING_REVIEW)
                        .or()
                        .eq(MesProEdhrNonconformanceReviewDO::getDisposition, "void"));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectFreezeLifecycleByWorkOrderId(Long workOrderId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getWorkOrderId, workOrderId)
                .orderByAsc(MesProEdhrNonconformanceReviewDO::getFrozenAt)
                .orderByAsc(MesProEdhrNonconformanceReviewDO::getId));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectListByBatchExecutionId(Long batchExecutionId) {
        return selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getBatchExecutionId, batchExecutionId)
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectListByActiveOrderId(Long activeOrderId) {
        if (activeOrderId == null) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .eq(MesProEdhrNonconformanceReviewDO::getActiveOrderId, activeOrderId)
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId));
    }

    default List<MesProEdhrNonconformanceReviewDO> selectListByReviewMaterialFileId(Long fileId) {
        if (fileId == null) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .and(query -> query.eq(MesProEdhrNonconformanceReviewDO::getReviewMaterialFileId, fileId)
                        .or().apply("JSON_CONTAINS(review_materials_json, JSON_OBJECT('fileId', {0}), '$.activeMaterials')", fileId)
                        .or().apply("JSON_CONTAINS(review_materials_json, JSON_OBJECT('fileId', {0}), '$.activeMaterials')", fileId.toString()))
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId));
    }

    private LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO> buildPageQuery(
            MesProEdhrNonconformanceReviewPageReqVO reqVO) {
        return ListFilterQueryUtils.apply(reqVO, new LambdaQueryWrapperX<MesProEdhrNonconformanceReviewDO>()
                .likeIfPresent(MesProEdhrNonconformanceReviewDO::getReviewCode, reqVO.getReviewCode())
                .eqIfPresent(MesProEdhrNonconformanceReviewDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(MesProEdhrNonconformanceReviewDO::getSourceId, reqVO.getSourceId())
                .eqIfPresent(MesProEdhrNonconformanceReviewDO::getBatchExecutionId, reqVO.getBatchExecutionId())
                .likeIfPresent(MesProEdhrNonconformanceReviewDO::getBatchExecutionCode,
                        reqVO.getBatchExecutionCode())
                .likeIfPresent(MesProEdhrNonconformanceReviewDO::getWorkOrderCode, reqVO.getWorkOrderCode())
                .likeIfPresent(MesProEdhrNonconformanceReviewDO::getBatchCode, reqVO.getBatchCode())
                .eqIfPresent(MesProEdhrNonconformanceReviewDO::getReviewStatus, reqVO.getReviewStatus())
                .eqIfPresent(MesProEdhrNonconformanceReviewDO::getDisposition, reqVO.getDisposition())
                .orderByDesc(MesProEdhrNonconformanceReviewDO::getId), java.util.Map.ofEntries(
                java.util.Map.entry("reviewCode", text("CONCAT(COALESCE(review_code, '--'), ' ', CASE source_type WHEN 'ACTIVE_ORDER' THEN '活跃订单' WHEN 'PQC_RELEASE' THEN 'PQC生产放行' WHEN 'PQC_SUBMISSION' THEN 'PQC提交记录' WHEN 'DEVIATION' THEN '偏差' ELSE '未知来源' END)")),
                java.util.Map.entry("workOrderCode", text("CONCAT(COALESCE(work_order_code, '--'), ' ', COALESCE(batch_code, '--'))")),
                java.util.Map.entry("batchCode", text("batch_code")),
                java.util.Map.entry("nonconformanceReason", text("nonconformance_reason")),
                java.util.Map.entry("reviewStatus", text("CASE WHEN review_status = 'pending_review' THEN '进行中' ELSE '已关闭' END")),
                java.util.Map.entry("disposition", text("CASE disposition WHEN 'concession_release' THEN '让步放行' WHEN 'rework' THEN '返工' WHEN 'void' THEN '作废' ELSE '未处置' END")),
                java.util.Map.entry("frozenAt", dateTime("frozen_at"))
        ));
    }
}
