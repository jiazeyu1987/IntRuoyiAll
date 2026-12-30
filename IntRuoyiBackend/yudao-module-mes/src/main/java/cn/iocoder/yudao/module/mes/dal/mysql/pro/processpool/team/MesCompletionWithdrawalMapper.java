package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/** Only the lifecycle links change. The signed completion receipt and all backfill payloads stay intact. */
@Mapper
public interface MesCompletionWithdrawalMapper {

    @Update("""
            UPDATE mes_pro_process_pool_active_order_release_application
            SET application_status='PQC_RELEASE_WITHDRAWN', version=version+1, updater=#{actor}, update_time=NOW()
            WHERE tenant_id=#{tenant} AND id=#{application} AND active_order_id=#{order} AND deleted=0
              AND applied_by=#{actor} AND version=#{version} AND application_status='PQC_RELEASE_PENDING'
              AND pqc_decision IS NULL AND pqc_decided_at IS NULL AND pqc_decided_by IS NULL
              AND release_transaction_id IS NULL AND release_approval_work_task_id IS NULL
              AND qa_closure_review_id IS NULL
            """)
    int withdraw(@Param("tenant") Long tenant, @Param("order") Long order, @Param("application") Long application,
                 @Param("version") Integer version, @Param("actor") Long actor);

    @Update("""
            UPDATE mes_pro_process_pool_active_order_completion_receipt
            SET withdrawn_application_id=#{application}
            WHERE tenant_id=#{tenant} AND id=#{receipt} AND active_order_id=#{order}
              AND withdrawn_application_id=0 AND deleted=0
            """)
    int retireReceipt(@Param("tenant") Long tenant, @Param("order") Long order,
                      @Param("receipt") Long receipt, @Param("application") Long application);

    @Update("""
            UPDATE mes_pro_process_pool_active_order_completion_backfill
            SET withdrawn_application_id=#{application}
            WHERE tenant_id=#{tenant} AND active_order_id=#{order} AND work_order_id=#{workOrder}
              AND withdrawn_application_id=0 AND deleted=0
              AND ((id=#{production} AND backfill_type='BATCH_RECORD')
                OR (id=#{inspection} AND backfill_type='PROCESS_INSPECTION')
                OR (id=#{loss} AND backfill_type='LOSS_REPORT'))
            """)
    int retireBackfills(@Param("tenant") Long tenant, @Param("order") Long order, @Param("workOrder") Long workOrder,
                        @Param("application") Long application, @Param("production") Long production,
                        @Param("inspection") Long inspection, @Param("loss") Long loss);

    @Update("""
            UPDATE mes_pro_process_pool_order_process_completion
            SET backfill_status='NOT_REQUIRED', backfill_execution_id=NULL, updater=#{actor}, update_time=NOW()
            WHERE tenant_id=#{tenant} AND work_order_id=#{workOrder} AND deleted=0
              AND backfill_execution_id=#{production} AND backfill_status='SUCCESS'
            """)
    int detachProduction(@Param("tenant") Long tenant, @Param("workOrder") Long workOrder,
                         @Param("production") Long production, @Param("actor") Long actor);

    // 沿用批次终态 60。仅限本轮自动创建、从未使用的空批次，已办理的批次仍须走正式作废审批。
    @Update("""
            UPDATE mes_pro_edhr_batch_execution
            SET status=60, active_context_key=NULL, updater=#{actor}, update_time=NOW()
            WHERE tenant_id=#{tenant} AND id=#{batch} AND active_context_key=#{context} AND deleted=0
              AND status=0 AND task_total=0 AND close_signature_id IS NULL AND reject_signature_id IS NULL
              AND superseded_by_batch_execution_id IS NULL AND closed_at IS NULL AND rejected_at IS NULL
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_task
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_archive
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution_signature
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_work_task
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0
                                AND id != #{pqcTask})
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_deviation
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_nonconformance_review
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_release_transaction
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_record_change_event
                              WHERE tenant_id=#{tenant} AND batch_execution_id=#{batch} AND deleted=0)
            """)
    int retireGeneratedBatch(@Param("tenant") Long tenant, @Param("batch") Long batch,
                             @Param("context") String context, @Param("actor") Long actor, @Param("pqcTask") Long pqcTask);

    @Update("""
            UPDATE mes_pro_process_pool_active_order
            SET business_status='ACTIVE', version=version+1, updater=#{actor}, update_time=NOW()
            WHERE tenant_id=#{tenant} AND id=#{order} AND version=#{version} AND deleted=0
              AND active_status='ACTIVE' AND business_status='COMPLETED'
              AND released_at IS NULL AND release_decision_id IS NULL
            """)
    int resume(@Param("tenant") Long tenant, @Param("order") Long order,
               @Param("version") Integer version, @Param("actor") Long actor);
}
