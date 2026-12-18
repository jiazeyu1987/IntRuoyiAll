package cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;

import java.util.List;

/** 执行交接可办范围。完工后周期仍可能 ACTIVE，放行、QA 评审及处置有各自的生命周期。 */
public final class MesHandoffExecutionScope {
    private MesHandoffExecutionScope() { }

    public static final List<String> EXECUTION_TYPES = List.of(
            "PRODUCTION_HANDOFF", "PRODUCTION_REVIEW", "PRODUCTION_RETURN",
            "PQC_HANDOFF", "PQC_REVIEW", "PQC_RETURN");
    public static final String EXECUTION_TYPES_SQL = "('" + String.join("','", EXECUTION_TYPES) + "')";
    private static final String OPEN_EXECUTION_SQL = """
            ao.business_status NOT IN ('COMPLETED','RELEASED')
            AND ao.release_decision_id IS NULL AND ao.released_at IS NULL
            AND NOT EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order_release_application ra
                JOIN mes_pro_edhr_release_transaction rt ON rt.id=ra.release_transaction_id
                 AND rt.tenant_id=ra.tenant_id AND rt.deleted=0 AND rt.release_status='RELEASED'
                WHERE ra.active_order_id=ao.id AND ra.tenant_id=ao.tenant_id AND ra.deleted=0)
            """;
    public static final String CURRENT_SQL = currentSql("mes_active_order_handoff_task");
    public static final String ALIASED_CURRENT_SQL = currentSql("h");

    // 接手绑定检验任务；退回、复核（含签名再审）绑定事件，按事件当前的正式检验关联判断，不猜测快照 ID。
    private static String currentSql(String handoff) {
        return """
                EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order ao
                  WHERE ao.id=%1$s.active_order_id AND ao.tenant_id=%1$s.tenant_id AND ao.deleted=0
                    AND CAST(ao.active_status AS BINARY) = CAST('ACTIVE' AS BINARY)
                    AND (%1$s.task_type NOT IN %2$s OR ao.work_order_id=%1$s.work_order_id AND %4$s)
                    AND (%1$s.task_type <> 'PQC_HANDOFF' OR EXISTS (
                      SELECT 1 FROM mes_pqc_inspection_task t
                      WHERE t.id=%1$s.source_id AND t.tenant_id=ao.tenant_id AND t.deleted=0
                        AND t.active_order_id=ao.id AND t.work_order_id=ao.work_order_id AND %3$s
                        AND CAST(%1$s.source_type AS BINARY)=CAST('PQC_INSPECTION_TASK' AS BINARY)
                        AND CAST(t.task_status AS BINARY)=CAST('PENDING' AS BINARY)))
                    AND (%1$s.task_type NOT IN ('PQC_REVIEW','PQC_RETURN') OR EXISTS (
                      SELECT 1 FROM mes_pro_process_pool_event pe
                      JOIN mes_pqc_inspection_task t ON t.id=pe.feedback_source_id AND t.tenant_id=pe.tenant_id
                        AND t.submitted_event_id=pe.id AND t.work_order_id=pe.work_order_id AND t.deleted=0
                      WHERE pe.id=%1$s.source_id AND pe.tenant_id=ao.tenant_id AND pe.deleted=0
                        AND pe.event_type='PQC_INSPECTION' AND pe.feedback_source_type='MES_PQC_INSPECTION_TASK'
                        AND %1$s.source_type IN ('PROCESS_POOL_EVENT','PROCESS_POOL_EVENT_SIGNED_REVISION')
                        AND t.task_status IN ('SUBMITTED','CONFIRMED')
                        AND t.active_order_id=ao.id AND t.work_order_id=ao.work_order_id AND %3$s)))
                """.formatted(handoff, EXECUTION_TYPES_SQL,
                        MesPqcInspectionTaskMapper.INITIAL_TASK_SCOPE_SQL.formatted("t"), OPEN_EXECUTION_SQL).trim();
    }
}
