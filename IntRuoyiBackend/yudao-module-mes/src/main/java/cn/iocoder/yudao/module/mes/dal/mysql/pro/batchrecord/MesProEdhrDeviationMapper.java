package cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord;

import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Param;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.time.LocalDateTime;

@Mapper
public interface MesProEdhrDeviationMapper extends BaseMapperX<MesProEdhrDeviationDO> {

    @Select("""
            SELECT deviation_code FROM mes_pro_edhr_deviation
            WHERE tenant_id = #{tenantId} AND status = 'OPEN' AND deleted = 0
              AND (active_order_id = #{activeOrderId} OR batch_execution_id IN (
                  SELECT batch_execution_id FROM mes_pro_edhr_batch_execution_origin
                  WHERE tenant_id = #{tenantId} AND active_order_id = #{activeOrderId} AND deleted = 0
                    AND entry_type IN ('ACTIVE_ORDER_COMPLETION','ACTIVE_ORDER_SCHEDULED','ACTIVE_ORDER_PQC','MANUAL_CONTROLLED_RETRY')))
            ORDER BY id
            """)
    java.util.List<String> selectOpenCodesByActiveOrder(@Param("tenantId") Long tenantId,
                                                        @Param("activeOrderId") Long activeOrderId);

    @Update("""
            UPDATE mes_pro_edhr_deviation
            SET receiver_id=#{receiverId}, receiver_name=#{receiverName}, updater=#{actor}, version=version+1
            WHERE tenant_id=#{tenantId} AND id=#{id} AND version=#{expectedVersion}
              AND status='OPEN' AND receiver_id IS NULL AND deleted=0
            """)
    int assignMissingReceiver(@Param("tenantId") Long tenantId, @Param("id") Long id,
            @Param("expectedVersion") Integer expectedVersion, @Param("receiverId") Long receiverId,
            @Param("receiverName") String receiverName, @Param("actor") Long actor);

    default Page<MesProEdhrDeviationDO> selectPageByTenant(Page<MesProEdhrDeviationDO> page, Long tenantId,
                                                            String status, String level, Long batchExecutionId, Long activeOrderId,
                                                            String search, String sortField, String sortOrder,
                                                            LocalDateTime initiatedAtStart, LocalDateTime initiatedAtEnd,
                                                            cn.iocoder.yudao.framework.common.pojo.PageParam filters) {
        var wrapper = new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<MesProEdhrDeviationDO>()
                .eq(MesProEdhrDeviationDO::getTenantId, tenantId)
                .eq(status != null && !status.isBlank(), MesProEdhrDeviationDO::getStatus, status)
                .eq(level != null && !level.isBlank(), MesProEdhrDeviationDO::getLevel, level)
                .and(activeOrderId != null, w -> w.eq(MesProEdhrDeviationDO::getActiveOrderId, activeOrderId)
                        .or().apply("batch_execution_id IN (SELECT batch_execution_id FROM mes_pro_edhr_batch_execution_origin WHERE tenant_id = {0} AND active_order_id = {1} AND deleted = 0 AND entry_type IN ('ACTIVE_ORDER_COMPLETION','ACTIVE_ORDER_SCHEDULED','ACTIVE_ORDER_PQC','MANUAL_CONTROLLED_RETRY'))", tenantId, activeOrderId))
                .and(batchExecutionId != null, w -> w.eq(MesProEdhrDeviationDO::getBatchExecutionId, batchExecutionId)
                        .or().apply("active_order_id IN (SELECT active_order_id FROM mes_pro_edhr_batch_execution_origin WHERE tenant_id = {0} AND batch_execution_id = {1} AND deleted = 0 AND entry_type IN ('ACTIVE_ORDER_COMPLETION','ACTIVE_ORDER_SCHEDULED','ACTIVE_ORDER_PQC','MANUAL_CONTROLLED_RETRY'))", tenantId, batchExecutionId))
                .and(search != null && !search.isBlank(), w -> w.like(MesProEdhrDeviationDO::getDeviationCode, search)
                        .or().like(MesProEdhrDeviationDO::getBatchExecutionCode, search)
                        .or().like(MesProEdhrDeviationDO::getBatchCode, search)
                        .or().like(MesProEdhrDeviationDO::getWorkOrderCode, search))
                ;
        if (filters instanceof cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationPageReqVO request
                && request.getScopedReaderId() != null) {
            Long actor = request.getScopedReaderId();
            wrapper.and(w -> w.eq(MesProEdhrDeviationDO::getInitiatorUserId, actor)
                    .or().eq(MesProEdhrDeviationDO::getReceiverId, actor)
                    .or().apply("id IN (SELECT deviation_id FROM mes_pro_edhr_deviation_handling "
                            + "WHERE tenant_id = {0} AND deleted = 0 AND (corrective_owner_id = {1} "
                            + "OR JSON_CONTAINS(JSON_EXTRACT(reviewer_assignments_json, '$.*'), CAST({1} AS JSON))))",
                            tenantId, actor));
        }
        if (initiatedAtStart != null) {
            wrapper.ge(MesProEdhrDeviationDO::getInitiatedAt, initiatedAtStart);
        }
        if (initiatedAtEnd != null) {
            wrapper.le(MesProEdhrDeviationDO::getInitiatedAt, initiatedAtEnd);
        }
        ListFilterQueryUtils.apply(filters, wrapper, java.util.Map.ofEntries(
                java.util.Map.entry("deviationCode", text("deviation_code")),
                java.util.Map.entry("workOrderCode", text("work_order_code")),
                java.util.Map.entry("batchExecutionCode", text("batch_execution_code")),
                java.util.Map.entry("batchCode", text("batch_code")),
                java.util.Map.entry("level", text("CASE WHEN level = 'CRITICAL' THEN '重大' ELSE '普通' END")),
                java.util.Map.entry("status", text("CASE WHEN status = 'OPEN' THEN '未处理' ELSE '已处理' END")),
                java.util.Map.entry("initiatedAt", dateTime("initiated_at"))
        ));
        boolean asc = "asc".equalsIgnoreCase(sortOrder);
        switch (sortField == null ? "" : sortField) {
            case "deviationCode" -> { if (asc) wrapper.orderByAsc(MesProEdhrDeviationDO::getDeviationCode); else wrapper.orderByDesc(MesProEdhrDeviationDO::getDeviationCode); }
            case "level" -> { if (asc) wrapper.orderByAsc(MesProEdhrDeviationDO::getLevel); else wrapper.orderByDesc(MesProEdhrDeviationDO::getLevel); }
            case "status" -> { if (asc) wrapper.orderByAsc(MesProEdhrDeviationDO::getStatus); else wrapper.orderByDesc(MesProEdhrDeviationDO::getStatus); }
            case "initiatedAt" -> { if (asc) wrapper.orderByAsc(MesProEdhrDeviationDO::getInitiatedAt); else wrapper.orderByDesc(MesProEdhrDeviationDO::getInitiatedAt); }
            default -> wrapper.orderByDesc(MesProEdhrDeviationDO::getId);
        }
        return selectPage(page, wrapper);
    }

    @Select("""
            SELECT *
            FROM mes_pro_edhr_deviation
            WHERE tenant_id = #{tenantId}
              AND create_idempotency_key = #{idempotencyKey}
              AND deleted = 0
            LIMIT 1
            FOR UPDATE
            """)
    MesProEdhrDeviationDO selectByTenantAndCreateIdempotencyKeyForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("idempotencyKey") String idempotencyKey);

    @Select("""
            SELECT *
            FROM mes_pro_edhr_deviation
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND deleted = 0
            """)
    MesProEdhrDeviationDO selectByTenantAndId(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("""
            SELECT *
            FROM mes_pro_edhr_deviation
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND deleted = 0
            LIMIT 1
            FOR UPDATE
            """)
    MesProEdhrDeviationDO selectByTenantAndIdForUpdate(@Param("tenantId") Long tenantId,
                                                        @Param("id") Long id);

    @Update("""
            UPDATE mes_pro_edhr_deviation
            SET status = 'CLOSED',
                close_reason = #{closeReason},
                closed_at = #{closedAt},
                closed_by = #{closedBy},
                closed_content_version = #{contentVersion},
                closed_content_hash = #{contentHash},
                closed_signature_ids_json = #{signatureIdsJson},
                updater = #{closedBy},
                version = version + 1
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND status = 'OPEN'
              AND deleted = 0
            """)
    int closeNormally(@Param("tenantId") Long tenantId,
                      @Param("id") Long id,
                      @Param("closeReason") String closeReason,
                      @Param("closedAt") java.time.LocalDateTime closedAt,
                      @Param("closedBy") Long closedBy,
                      @Param("contentVersion") Integer contentVersion,
                      @Param("contentHash") String contentHash,
                      @Param("signatureIdsJson") String signatureIdsJson);

    @Select("""
            SELECT id
            FROM mes_pro_edhr_deviation
            WHERE tenant_id = #{tenantId}
              AND (batch_execution_id = #{batchExecutionId} OR active_order_id IN (
                  SELECT active_order_id FROM mes_pro_edhr_batch_execution_origin
                  WHERE tenant_id = #{tenantId} AND batch_execution_id = #{batchExecutionId}
                    AND deleted = 0 AND entry_type IN ('ACTIVE_ORDER_COMPLETION','ACTIVE_ORDER_SCHEDULED','ACTIVE_ORDER_PQC','MANUAL_CONTROLLED_RETRY')))
              AND status = 'OPEN'
              AND deleted = 0
            ORDER BY id ASC
            LIMIT 1
            FOR UPDATE
            """)
    Long selectOpenIdByTenantAndBatchExecutionIdForUpdate(@Param("tenantId") Long tenantId,
                                                          @Param("batchExecutionId") Long batchExecutionId);

    @Update("""
            UPDATE mes_pro_edhr_deviation
            SET initiator_signature_id = #{signatureId},
                initiator_content_hash = #{contentHash},
                initiator_name = #{initiatorName}
            WHERE tenant_id = #{tenantId}
              AND id = #{id}
              AND initiator_signature_id IS NULL
              AND deleted = 0
            """)
    int attachInitiatorSignature(@Param("tenantId") Long tenantId,
                                 @Param("id") Long id,
                                 @Param("signatureId") Long signatureId,
                                 @Param("contentHash") String contentHash,
                                 @Param("initiatorName") String initiatorName);

    @Update({
            "<script>",
            "UPDATE mes_pro_edhr_deviation",
            "SET status = 'CLOSED', close_reason = 'TRANSFERRED_TO_NCR',",
            "    nonconformance_review_id = #{reviewId}, closed_at = #{closedAt}, version = version + 1",
            "WHERE tenant_id = #{tenantId}",
            "<choose><when test='batchExecutionId != null'>AND batch_execution_id = #{batchExecutionId}</when>",
            "<otherwise>AND batch_execution_id IS NULL AND active_order_id = #{activeOrderId}</otherwise></choose>",
            "  AND status = 'OPEN' AND deleted = 0 AND id IN",
            "<foreach collection='deviationIds' item='deviationId' open='(' separator=',' close=')'>",
            "  #{deviationId}",
            "</foreach>",
            "</script>"
    })
    int closeToNonconformance(@Param("tenantId") Long tenantId,
                              @Param("batchExecutionId") Long batchExecutionId,
                              @Param("activeOrderId") Long activeOrderId,
                              @Param("deviationIds") java.util.Collection<Long> deviationIds,
                              @Param("reviewId") Long reviewId,
                              @Param("closedAt") java.time.LocalDateTime closedAt);
}
