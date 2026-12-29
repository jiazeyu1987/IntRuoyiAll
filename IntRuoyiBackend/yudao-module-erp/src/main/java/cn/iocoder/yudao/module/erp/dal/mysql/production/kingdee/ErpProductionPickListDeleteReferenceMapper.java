package cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee;

import org.apache.ibatis.annotations.*;
import java.util.List;

/** 删除领料单使用的跨业务引用与既有工单锁，集中在本删除入口。 */
@Mapper
public interface ErpProductionPickListDeleteReferenceMapper {
    @Select("SELECT id FROM erp_kingdee_production_pick_list_item WHERE tenant_id=#{tenantId} AND production_pick_list_id=#{id} AND deleted=0 ORDER BY id")
    List<Long> selectItemIds(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT DISTINCT production_order_no FROM erp_kingdee_production_pick_list_item WHERE tenant_id=#{tenantId} AND production_pick_list_id=#{id} AND deleted=0 AND production_order_no IS NOT NULL AND TRIM(production_order_no)<>'' ORDER BY production_order_no")
    List<String> selectOrderNumbers(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id FROM mes_pro_work_order WHERE tenant_id=#{tenantId} AND code=#{code} AND deleted=0 ORDER BY id")
    List<Long> selectWorkOrderIds(@Param("tenantId") Long tenantId, @Param("code") String code);

    @Select("SELECT id FROM mes_pro_process_pool_active_order WHERE tenant_id=#{tenantId} AND work_order_id=#{workOrderId} AND deleted=0 ORDER BY id")
    List<Long> selectActiveOrderIds(@Param("tenantId") Long tenantId, @Param("workOrderId") Long workOrderId);

    @Select("SELECT id FROM mes_pro_process_pool_active_order WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockActiveOrder(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id FROM mes_pro_work_order WHERE tenant_id=#{tenantId} AND id=#{id} AND deleted=0 FOR UPDATE")
    Long lockWorkOrder(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id FROM mes_pro_process_pool_active_order_pick_list_binding WHERE tenant_id=#{tenantId} AND pick_list_id=#{id} AND deleted=0 ORDER BY id LIMIT 1 FOR UPDATE")
    Long lockBindingReference(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT bi.id FROM mes_pro_process_pool_active_order_pick_list_binding_item bi JOIN erp_kingdee_production_pick_list_item i ON i.id=bi.pick_list_item_id AND i.tenant_id=bi.tenant_id WHERE bi.tenant_id=#{tenantId} AND i.production_pick_list_id=#{id} AND bi.deleted=0 ORDER BY bi.id LIMIT 1 FOR UPDATE")
    Long lockBindingItemReference(@Param("tenantId") Long tenantId, @Param("id") Long id);

    @Select("SELECT id FROM mes_pro_edhr_batch_execution_origin WHERE tenant_id=#{tenantId} AND pick_list_id=#{id} AND deleted=0 ORDER BY id LIMIT 1 FOR UPDATE")
    Long lockBatchOriginReference(@Param("tenantId") Long tenantId, @Param("id") Long id);
}
