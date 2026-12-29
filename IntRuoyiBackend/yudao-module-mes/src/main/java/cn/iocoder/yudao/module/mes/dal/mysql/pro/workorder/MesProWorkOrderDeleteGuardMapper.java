package cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 手动删除补充保护，包含已逻辑删除的历史引用，不清理下游数据。 */
@Mapper
public interface MesProWorkOrderDeleteGuardMapper {
    @Select("""
        SELECT CASE
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_origin WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_deviation WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_nonconformance_review WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_release_decision WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_release_transaction WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_traveler_instance WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_edhr_work_task WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_feedback_material WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_active_order_handoff_task WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_review_copy WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_event WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_event_revision WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_pqc_record WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_quantity_fragment WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pqc_inspection_task WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pqc_process_inspection_aggregate_detail WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_completion_backfill WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_completion_receipt WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_pick_list_binding WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_process_snapshot WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_release_application WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_transfer_trace WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_order_process_completion WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_report_allocation_adjustment_audit WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_report_allocation WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_team_leader_scope WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_work_order_abnormal WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_production_quantity_draft WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_schedule_issue WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_schedule_order_diff WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_task_issue WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_local_test_run_manifest WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}) THEN '生产订单存在关联业务或历史记录，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_kingdee_production_material_list WHERE tenant_id = #{tenantId} AND (work_order_id = #{workOrderId} OR work_order_code = #{workOrderCode} OR production_order_no = #{workOrderCode} OR production_order_no IN (SELECT source_bill_no FROM mes_kingdee_production_order_sync_record WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}))) THEN '生产订单存在生产用料清单，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_feedback_import_record WHERE tenant_id = #{tenantId} AND work_order_code = #{workOrderCode}) THEN '生产订单存在报工导入历史，不能删除'
          WHEN EXISTS (SELECT 1 FROM erp_kingdee_production_pick_list_item WHERE tenant_id = #{tenantId} AND (production_order_no = #{workOrderCode} OR production_order_no IN (SELECT source_bill_no FROM mes_kingdee_production_order_sync_record WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}))) THEN '生产订单存在生产领料单，不能删除'
          WHEN EXISTS (SELECT 1 FROM erp_kingdee_production_replenishment_list_item WHERE tenant_id = #{tenantId} AND (production_order_no = #{workOrderCode} OR production_order_no IN (SELECT source_bill_no FROM mes_kingdee_production_order_sync_record WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}))) THEN '生产订单存在生产补料单，不能删除'
          WHEN EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_pick_list_binding_item WHERE tenant_id = #{tenantId} AND (production_order_no = #{workOrderCode} OR production_order_no IN (SELECT source_bill_no FROM mes_kingdee_production_order_sync_record WHERE tenant_id = #{tenantId} AND work_order_id = #{workOrderId}))) THEN '生产订单存在正式领料绑定，不能删除'
          ELSE NULL
        END
        """)
    String selectRetainReason(@Param("tenantId") Long tenantId, @Param("workOrderId") Long workOrderId, @Param("workOrderCode") String workOrderCode);
}
