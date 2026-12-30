package cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.Collection;
import java.util.List;

/** 仅在已定位的生产订单范围核对正式签名和完工来源，避免全表 JSON 扫描。 */
@Mapper
public interface ErpProductionReplenishmentListDeleteReferenceMapper {
    @Select("""
        <script>
        SELECT id FROM mes_pro_work_order WHERE tenant_id=#{tenantId} AND deleted=0 AND code IN
        <foreach collection="codes" item="code" open="(" separator="," close=")">#{code}</foreach>
        ORDER BY id
        </script>
        """)
    List<Long> selectWorkOrderIds(@Param("tenantId") Long tenantId, @Param("codes") Collection<String> codes);

    @Select("""
        <script>
        SELECT id FROM mes_pro_process_pool_active_order WHERE tenant_id=#{tenantId} AND deleted=0 AND work_order_id IN
        <foreach collection="workOrderIds" item="id" open="(" separator="," close=")">#{id}</foreach>
        ORDER BY id
        </script>
        """)
    List<Long> selectActiveOrderIds(@Param("tenantId") Long tenantId, @Param("workOrderIds") Collection<Long> workOrderIds);

    @Select("SELECT id FROM mes_pro_process_pool_active_order WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockActiveOrder(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id FROM mes_pro_work_order WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockWorkOrder(@Param("tenantId") Long tenantId, @Param("id") Long id);

    default List<Long> lockActiveOrders(Long tenantId, Collection<String> codes) {
        var workOrderIds = selectWorkOrderIds(tenantId, codes);
        if (workOrderIds == null) throw new IllegalStateException("生产工单关联查询未返回结果");
        if (workOrderIds.isEmpty()) return List.of();
        var orderIds = selectActiveOrderIds(tenantId, workOrderIds);
        if (orderIds == null) throw new IllegalStateException("活跃订单关联查询未返回结果");
        // 完工及签名业务先锁活跃订单，再锁生产工单，逐ID加锁确保顺序明确。
        for (Long id : orderIds.stream().sorted().toList()) {
            if (!java.util.Objects.equals(id, lockActiveOrder(tenantId, id))) {
                throw new IllegalStateException("活跃订单已变化，请刷新后重试删除");
            }
        }
        for (Long id : workOrderIds.stream().sorted().toList()) {
            if (!java.util.Objects.equals(id, lockWorkOrder(tenantId, id))) {
                throw new IllegalStateException("生产工单已变化，请刷新后重试删除");
            }
        }
        return orderIds;
    }

    @Select("""
        <script>
        SELECT COUNT(*) FROM mes_pro_edhr_operation_audit_event
        WHERE tenant_id=#{tenantId} AND deleted=0 AND object_type='ACTIVE_ORDER_REPLENISHMENT'
          AND object_id=CAST(#{orderId} AS CHAR) AND operation_type='REPLENISHMENT_PROCESS_BIND'
          AND result_status='SUCCESS' AND request_id IN
        <foreach collection="itemIds" item="itemId" open="(" separator="," close=")">
          CONCAT('REPLENISHMENT_BIND:', #{orderId}, ':', #{itemId})
        </foreach>
        </script>
        """)
    long countSignedBindings(@Param("tenantId") Long tenantId, @Param("orderId") Long orderId,
                             @Param("itemIds") Collection<Long> itemIds);

    @Select("""
        SELECT COUNT(*) FROM mes_pro_process_pool_active_order_completion_receipt
        WHERE tenant_id=#{tenantId} AND active_order_id=#{orderId} AND deleted=0
          AND JSON_SEARCH(formal_source_snapshot_json, 'one', CAST(#{headerId} AS CHAR), NULL,
            '$.replenishmentDocuments[*].documentId') IS NOT NULL
        """)
    long countCompletionSources(@Param("tenantId") Long tenantId, @Param("orderId") Long orderId,
                                @Param("headerId") Long headerId);
}
