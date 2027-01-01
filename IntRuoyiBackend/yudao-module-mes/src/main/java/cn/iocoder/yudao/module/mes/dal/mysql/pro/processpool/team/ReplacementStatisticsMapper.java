package cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ReplacementStatisticsMapper {
    @Data
    class Order {
        private Long activeOrderId;
        private Long workOrderId;
        private Long batchId;
        private Long receiptId;
        private String code;
        private LocalDateTime joined;
        private LocalDateTime completed;
        private LocalDateTime production;
        private LocalDateTime market;
    }

    // 参考订单可以没有替换关系。统计只取工单自己的工序配置，按正式来源连接，不按工单号关联批次。
    @Select("""
            <script>
            SELECT DISTINCT a.id AS active_order_id, a.work_order_id, w.code, b.id AS batch_id, c.id AS receipt_id,
                   a.joined_at AS joined, c.completed_at AS completed,
                   CASE WHEN p.pqc_decision='APPROVE' THEN p.pqc_decided_at END AS production,
                   CASE WHEN t.release_status='RELEASED' THEN t.approved_at END AS market
              FROM mes_pro_process_pool_active_order a
              JOIN mes_pro_work_order w ON w.tenant_id=a.tenant_id AND w.id=a.work_order_id AND w.deleted=0
              LEFT JOIN mes_pro_process_pool_active_order_completion_receipt c
                ON c.tenant_id=a.tenant_id AND c.active_order_id=a.id AND c.work_order_id=a.work_order_id
               AND c.withdrawn_application_id=0 AND c.deleted=0 AND c.receipt_status='BACKFILL_SUCCEEDED'
              LEFT JOIN mes_pro_edhr_batch_execution_origin o
                ON o.tenant_id=a.tenant_id AND o.active_order_id=a.id AND o.work_order_id=a.work_order_id AND o.deleted=0
               AND o.completion_backfill_receipt_id=c.id
              LEFT JOIN mes_pro_edhr_batch_execution b
                ON b.tenant_id=o.tenant_id AND b.id=o.batch_execution_id AND b.work_order_id=o.work_order_id AND b.deleted=0
              LEFT JOIN mes_pro_process_pool_active_order_release_application p
                ON p.tenant_id=a.tenant_id AND p.active_order_id=a.id AND p.work_order_id=a.work_order_id
               AND p.batch_execution_id=b.id AND p.deleted=0
               AND p.id=(SELECT MAX(app.id) FROM mes_pro_process_pool_active_order_release_application app
                          WHERE app.tenant_id=a.tenant_id AND app.active_order_id=a.id AND app.deleted=0
                            AND app.batch_execution_id=b.id AND app.work_order_id=a.work_order_id)
              LEFT JOIN mes_pro_edhr_release_transaction t
                ON t.tenant_id=a.tenant_id AND t.id=p.release_transaction_id AND t.batch_execution_id=b.id
               AND t.work_order_id=a.work_order_id AND t.deleted=0
             WHERE a.tenant_id=#{tenant} AND a.leader_user_id IS NOT NULL
               AND ((a.active_status='ACTIVE' AND a.deleted=0) OR a.business_status='RELEASED')
               AND (o.id IS NULL OR b.status NOT IN (50,60))
             <if test="mapped">
               AND (c.formal_source_snapshot_json LIKE '%"mappedInputLots"%'
                    OR (c.id IS NULL AND EXISTS (
                      SELECT 1 FROM mes_pro_process_pool_active_order_process_snapshot s
                       WHERE s.active_order_id=a.id AND s.tenant_id=a.tenant_id AND s.deleted=0
                         AND s.production_config_snapshot_json LIKE '%"inputReplacements"%')))
             </if>
             ORDER BY a.id DESC, b.id DESC
            </script>
            """)
    List<Order> candidates(@Param("tenant") long tenant, @Param("mapped") boolean mapped);
}
