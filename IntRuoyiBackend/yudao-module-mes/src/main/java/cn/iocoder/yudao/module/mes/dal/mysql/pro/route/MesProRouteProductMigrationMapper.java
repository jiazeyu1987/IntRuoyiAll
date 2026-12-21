package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductMigrationDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MesProRouteProductMigrationMapper extends BaseMapperX<MesProRouteProductMigrationDO> {
    @Select("SELECT * FROM mes_pro_route_product_migration WHERE deleted=0 AND id=#{id} FOR UPDATE")
    MesProRouteProductMigrationDO lock(Long id);

    @Select("""
            SELECT * FROM mes_pro_route_product_migration WHERE deleted=0
              AND (source_route_id=#{routeId} OR target_route_id=#{routeId})
            ORDER BY CASE WHEN status IN ('DRAFT','PENDING') THEN 0 ELSE 1 END, id DESC LIMIT 100
            """)
    List<MesProRouteProductMigrationDO> history(Long routeId);

    @Select("""
            SELECT id FROM mes_pro_route_product_migration WHERE deleted=0 AND status IN ('DRAFT','PENDING')
              AND (item_id=#{itemId} OR source_route_id IN (#{source},#{target})
                   OR target_route_id IN (#{source},#{target})) FOR UPDATE
            """)
    List<Long> lockConflicts(@Param("itemId") Long itemId, @Param("source") Long source, @Param("target") Long target);

    @Select("""
            SELECT id FROM mes_pro_route_product_migration WHERE deleted=0 AND item_id=#{itemId}
              AND status IN ('DRAFT','PENDING') LIMIT 1 FOR UPDATE
            """)
    Long lockOpenByItem(Long itemId);

    @Select("SELECT * FROM mes_pro_route_product_migration WHERE deleted=0 AND correction_id=#{id} ORDER BY id FOR UPDATE")
    List<MesProRouteProductMigrationDO> lockCorrection(Long id);

    @Select("SELECT * FROM mes_pro_route_product_migration WHERE deleted=0 AND correction_id=#{id} ORDER BY id")
    List<MesProRouteProductMigrationDO> correction(Long id);

    @Select("SELECT id FROM mes_md_product_bom WHERE deleted=0 AND item_id=#{itemId} LIMIT 1 FOR UPDATE")
    Long lockAnyMasterBom(Long itemId);

    @Select("SELECT id FROM mes_pro_route_product_bom WHERE deleted=0 AND product_id=#{itemId} LIMIT 1 FOR UPDATE")
    Long lockAnyProcessBom(Long itemId);

    // 只保留已入池的工单。没有活跃订单却已有生产痕迹的工单也返回，交给业务层阻断。
    record OrderRoute(Long workOrderId, Long routeId, Long versionId, Long activeId, Integer valid, Integer pinned) {}

    // 只有草稿、已取消任务且四项数量都明确为零，才有证据判为未执行。
    String HAS_UNSAFE_TASK = """
            EXISTS (SELECT 1 FROM mes_pro_task t WHERE t.tenant_id=w.tenant_id AND t.work_order_id=w.id
                AND t.deleted=0 AND CASE WHEN t.status IN (0,5)
                    AND t.produced_quantity=0 AND t.qualify_quantity=0
                    AND t.unqualify_quantity=0 AND t.changed_quantity=0
                    THEN 0 ELSE 1 END=1)
            """;

    // QA 作废不删除活跃行。只排除本租户、本工单、本周期已关闭作废且无在途业务的记录。
    // 单张排产单的数量是产品数；自动排产写入工单的却是所有未取消任务的数量之和
    // （ScheduleApplier.syncQuantityScheduled）。只有同产品、同路线、未开始的任务才能解释该汇总。
    @Select("""
            SELECT w.id AS workOrderId, a.route_id AS routeId, a.route_version_id AS versionId, a.id AS activeId,
                   CASE WHEN v.id IS NOT NULL AND a.active_status='ACTIVE' AND a.business_status IN ('ACTIVE','COMPLETED')
                     AND w.deleted=0 AND w.status IN (0,1,2,3)
                     AND (p.work_order_id IS NULL OR (p.item_id=w.product_id AND p.route_id=a.route_id
                         AND p.route_version_id=a.route_version_id)) THEN 1 ELSE 0 END AS valid,
                   CASE WHEN p.work_order_id IS NULL THEN 0 ELSE 1 END AS pinned
            FROM mes_pro_work_order w
            LEFT JOIN mes_pro_work_order_route_pin p ON p.tenant_id=w.tenant_id AND p.work_order_id=w.id
            LEFT JOIN mes_pro_process_pool_active_order a ON a.tenant_id=w.tenant_id AND a.work_order_id=w.id
              AND a.deleted=0 AND (a.active_status IS NULL OR a.active_status NOT IN ('CLOSED','REMOVED'))
            LEFT JOIN mes_pro_route_version v ON v.tenant_id=w.tenant_id AND v.deleted=0
              AND v.id=a.route_version_id AND v.route_id=a.route_id
            WHERE w.product_id=#{itemId}
              AND NOT EXISTS (
                SELECT 1 FROM mes_pro_edhr_nonconformance_review n
                WHERE n.tenant_id=w.tenant_id AND n.work_order_id=w.id AND n.active_order_id=a.id
                  AND n.deleted=0 AND n.review_status='closed' AND n.disposition='void'
                  AND a.active_status='ACTIVE' AND a.business_status IN ('ACTIVE','COMPLETED')
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution b WHERE b.tenant_id=w.tenant_id
                      AND b.work_order_id=w.id AND b.deleted=0 AND (b.status IS NULL OR b.status NOT IN (30,40,50,60)))
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_schedule_order so WHERE so.tenant_id=w.tenant_id
                      AND so.work_order_id=w.id AND so.deleted=0 AND (so.status IS NULL OR so.status NOT IN (3,4)))
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_task t WHERE t.tenant_id=w.tenant_id
                      AND t.work_order_id=w.id AND t.deleted=0 AND (t.status IS NULL OR t.status NOT IN (4,5))))
              AND (a.id IS NOT NULL OR (w.deleted=0 AND
              (w.status IS NULL OR w.status NOT IN (0,1,2,3) OR (w.status IN (0,1) AND
                (w.quantity_produced <> 0 OR w.released_at IS NOT NULL OR w.release_decision_id IS NOT NULL
                 OR
            """ + HAS_UNSAFE_TASK + """
                 OR (w.quantity_scheduled <> 0 AND NOT EXISTS (
                     SELECT 1 FROM mes_pro_schedule_order so WHERE so.tenant_id=w.tenant_id AND so.deleted=0
                       AND so.work_order_id=w.id AND so.product_id=w.product_id AND so.status IN (0,1)
                       AND so.removed_from_schedule=0 AND (
                         (so.quantity=w.quantity_scheduled AND NOT EXISTS (
                            SELECT 1 FROM mes_pro_task t WHERE t.tenant_id=w.tenant_id AND t.work_order_id=w.id
                              AND t.deleted=0 AND (t.status IS NULL OR t.status<>5)))
                         OR (so.quantity=w.quantity AND w.quantity_scheduled=(
                            SELECT SUM(t.quantity) FROM mes_pro_task t
                            WHERE t.tenant_id=w.tenant_id AND t.work_order_id=w.id AND t.deleted=0
                              AND (t.status IS NULL OR t.status<>5)
                            HAVING COUNT(*)=COUNT(CASE WHEN t.status=0 AND t.quantity>0
                              AND t.route_id=so.route_id AND t.item_id=so.product_id THEN 1 END)))
                       ))))))))
            ORDER BY w.id, a.id FOR UPDATE
            """)
    List<OrderRoute> lockMigrationOrders(Long itemId);

    // 未结束的执行批次始终必须匹配活跃订单，不能按未投产排产处理。
    @Select("""
            SELECT x.id FROM mes_pro_edhr_batch_execution x
            LEFT JOIN mes_pro_work_order w ON w.tenant_id=x.tenant_id AND w.id=x.work_order_id AND w.deleted=0
            LEFT JOIN mes_pro_process_pool_active_order a ON a.tenant_id=w.tenant_id AND a.work_order_id=w.id
              AND a.deleted=0 AND a.active_status='ACTIVE' AND a.route_id=x.route_id AND a.route_version_id=x.route_version_id
            WHERE x.deleted=0 AND (x.product_id=#{itemId} OR w.product_id=#{itemId})
              AND (a.id IS NULL OR x.product_id IS NULL OR w.product_id IS NULL OR x.product_id<>w.product_id)
              AND (x.status IS NULL OR x.status NOT IN (30,40,50,60)) LIMIT 1 FOR UPDATE
            """)
    Long lockUnmatchedBatch(Long itemId);

    String UNREPORTED_SCHEDULE = """
                  x.status IN (0,1) AND x.quantity>0
                  AND x.removed_from_schedule=0 AND x.reentry_blocked=0 AND x.manual_finished=0
                  AND (x.completed_quantity IS NULL OR x.completed_quantity=0)
                  AND (x.progress_percent IS NULL OR x.progress_percent=0)
                  AND EXISTS (SELECT 1 FROM mes_pro_schedule_order_process sp
                      WHERE sp.tenant_id=x.tenant_id AND sp.schedule_order_id=x.id AND sp.deleted=0)
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_schedule_order_process sp
                      WHERE sp.tenant_id=x.tenant_id AND sp.schedule_order_id=x.id AND sp.deleted=0
                        AND (sp.reported_quantity IS NULL OR sp.reported_quantity<>0 OR sp.progress_percent<>0
                             OR sp.actual_start_time IS NOT NULL OR sp.actual_end_time IS NOT NULL))
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_feedback f WHERE f.tenant_id=w.tenant_id AND f.deleted=0
                      AND (f.work_order_id=w.id OR f.schedule_order_id=x.id))
            """;

    String NO_STARTED_TASKS = "NOT " + HAS_UNSAFE_TASK;

    // 排产刷新可以只更新工序明细，版本号不必等于表头，但每条明细都必须能追溯到同租户的原工艺。
    String TRACEABLE_UNUSED_PLAN = UNREPORTED_SCHEDULE + """
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_schedule_order_process sp
                      LEFT JOIN mes_pro_route_version pv ON pv.tenant_id=sp.tenant_id AND pv.id=sp.route_version_id
                        AND pv.deleted=0 AND pv.lifecycle_status IN ('ACTIVE','SUPERSEDED')
                      WHERE sp.tenant_id=x.tenant_id AND sp.schedule_order_id=x.id AND sp.deleted=0
                        AND (pv.id IS NULL OR pv.route_id IS NULL OR pv.route_id<>x.route_id))
            """;

    // 仅留存旧排产，不参与重排。已放行工单的成品账不等于原排产报工，须核实放行链及排产、任务各自的证据。
    // 普通关单在级联任务完成后取时间，放行关单则先取时间，不能用两者的时间先后判断放行任务是否执行。
    String CLOSED_UNUSED_PLAN = TRACEABLE_UNUSED_PLAN
            + " AND ((w.released_at IS NULL AND w.release_decision_id IS NULL AND w.quantity_produced=0 AND "
            + NO_STARTED_TASKS + """
                  ) OR (w.status=2 AND w.finish_date IS NOT NULL
                      AND ((w.released_at IS NULL AND w.release_decision_id IS NULL AND w.quantity_produced=0)
                           OR (w.released_at IS NOT NULL AND rb.id IS NOT NULL))
                      AND NOT EXISTS (SELECT 1 FROM mes_pro_task t
                          WHERE t.tenant_id=w.tenant_id AND t.work_order_id=w.id AND t.deleted=0
                            AND CASE WHEN t.produced_quantity=0 AND t.qualify_quantity=0
                                       AND t.unqualify_quantity=0 AND t.changed_quantity=0
                                       AND (t.status=5 OR (t.status=4 AND t.finish_date IS NOT NULL
                                            AND (rb.id IS NOT NULL OR t.finish_date<=w.finish_date)
                                            AND t.route_id=x.route_id AND t.item_id=x.product_id))
                                     THEN 0 ELSE 1 END=1)))
            """;

    String UNSTARTED_PLAN = TRACEABLE_UNUSED_PLAN + " AND " + NO_STARTED_TASKS + """
                  AND w.status=1 AND w.quantity_produced=0
                  AND w.released_at IS NULL AND w.release_decision_id IS NULL
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_work_order_route_pin p
                      WHERE p.tenant_id=w.tenant_id AND p.work_order_id=w.id)
                  AND NOT EXISTS (SELECT 1 FROM mes_pro_process_pool_active_order h
                      WHERE h.tenant_id=w.tenant_id AND h.work_order_id=w.id AND h.deleted=0)
            """;

    // 重排只处理已生效的保留式产品迁移。原计划的版本必须可追溯，且重新检查入池、批次和生产事实。
    @Select("""
            SELECT x.id FROM mes_pro_schedule_order x
            JOIN mes_pro_work_order w ON w.tenant_id=x.tenant_id AND w.id=x.work_order_id AND w.deleted=0
            JOIN mes_pro_route_version v ON v.tenant_id=x.tenant_id AND v.id=x.route_version_id
              AND v.route_id=x.route_id AND v.deleted=0 AND v.lifecycle_status IN ('ACTIVE','SUPERSEDED')
            JOIN mes_pro_route_product r ON r.tenant_id=x.tenant_id AND r.item_id=x.product_id AND r.deleted=0
            WHERE x.id=#{id} AND x.deleted=0 AND x.frozen=0 AND x.product_id=w.product_id AND x.quantity=w.quantity
              AND x.route_id=#{source} AND r.route_id=#{target} AND x.route_id<>r.route_id
              AND EXISTS (SELECT 1 FROM mes_pro_route_product_migration m WHERE m.tenant_id=x.tenant_id
                AND m.deleted=0 AND m.status='APPLIED' AND m.future_only=1 AND m.item_id=x.product_id
                AND m.source_route_id=x.route_id AND m.target_route_id=r.route_id AND m.published_target_version_id IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM mes_pro_edhr_batch_execution b WHERE b.tenant_id=w.tenant_id
                AND b.work_order_id=w.id AND b.deleted=0 AND (b.status IS NULL OR b.status NOT IN (30,40,50,60)))
              AND
            """ + UNSTARTED_PLAN)
    Long selectMigratedUnstartedPlan(@Param("id") Long id, @Param("source") Long source, @Param("target") Long target);

    record ScheduleConflict(Long id, String scheduleCode, String workOrderCode, Long scheduledVersion,
                            Long activeVersion, String reason) {}

    // 排产不等同于加入活跃池。已入池必须精确匹配原版本；未入池只接受有有效来源且无生产事实的计划。
    // 新排产单尚未汇总时表头进度可为空；须有工序明细且逐项证实未报工，不能只看页面进度。
    // 已完结生产单不允许重排。没有活跃订单、且原排产从未执行时，只保留历史计划，不将其纳入新工艺重排。
    // 不固定未投产工单的工艺：以后加入活跃池时仍按届时的产品绑定。
    @Select("""
            SELECT x.id, x.code AS scheduleCode, w.code AS workOrderCode, x.route_version_id AS scheduledVersion,
                   a.route_version_id AS activeVersion,
                   CASE WHEN x.product_id IS NULL OR w.product_id IS NULL OR x.product_id<>w.product_id THEN '生产订单缺失或产品不一致'
                        WHEN v.id IS NULL THEN '排产工艺版本不可追溯'
                        WHEN a.id IS NOT NULL AND (a.active_status IS NULL OR a.active_status<>'ACTIVE') THEN '活跃周期状态异常或正在升版'
                        WHEN a.id IS NOT NULL AND (a.route_id IS NULL OR a.route_id<>x.route_id) THEN '排产与活跃订单的工艺不同'
                        WHEN a.id IS NOT NULL THEN '排产与活跃订单的工艺版本不同'
                        WHEN x.route_id<>#{source} THEN '排产不属于原工艺'
                        WHEN w.status IN (2,3) AND (w.quantity IS NULL OR x.quantity IS NULL OR x.quantity<>w.quantity)
                          THEN '已完结生产订单与排产数量不一致'
                        WHEN w.status=2 AND (w.released_at IS NOT NULL OR w.release_decision_id IS NOT NULL) THEN
                          CASE WHEN w.released_at IS NULL OR rt.id IS NULL THEN '上市放行时间缺失，或放行决定与事务未双向生效'
                               WHEN rb.id IS NULL THEN '放行批次未关闭或归档，或与生产订单、产品、原工艺不一致'
                               WHEN w.finish_date IS NULL THEN '已放行生产订单缺少完成时间'
                               WHEN
            """ + UNREPORTED_SCHEDULE + """
                                 THEN '已放行，原排产工序版本或关联任务的结束状态、工艺、产品、数量校验未通过'
                               ELSE '已放行，原排产缺少有效工序、状态异常或存在执行记录' END
                        WHEN w.status=2 THEN '生产订单已完成，但无法确认原排产和关联任务均未执行'
                        ELSE '没有匹配的活跃订单，且无法确认计划从未执行' END AS reason
            FROM mes_pro_schedule_order x
            LEFT JOIN mes_pro_work_order w ON w.tenant_id=x.tenant_id AND w.id=x.work_order_id AND w.deleted=0
            LEFT JOIN mes_pro_process_pool_active_order a ON a.tenant_id=x.tenant_id AND a.work_order_id=x.work_order_id
              AND a.deleted=0 AND (a.active_status IS NULL OR a.active_status NOT IN ('CLOSED','REMOVED'))
            LEFT JOIN mes_pro_route_version v ON v.tenant_id=x.tenant_id AND v.id=x.route_version_id
              AND v.route_id=x.route_id AND v.deleted=0 AND v.lifecycle_status IN ('ACTIVE','SUPERSEDED')
            LEFT JOIN mes_pro_edhr_release_decision rd ON rd.tenant_id=w.tenant_id AND rd.work_order_id=w.id
              AND rd.id=w.release_decision_id AND rd.deleted=0 AND rd.decision_status='RELEASED'
            LEFT JOIN mes_pro_edhr_release_transaction rt ON rt.tenant_id=rd.tenant_id AND rt.work_order_id=rd.work_order_id
              AND rt.id=rd.release_transaction_id AND rt.release_decision_id=rd.id AND rt.batch_execution_id=rd.batch_execution_id
              AND rt.deleted=0 AND rt.release_status='RELEASED'
            LEFT JOIN mes_pro_edhr_batch_execution rb ON rb.tenant_id=rt.tenant_id AND rb.work_order_id=rt.work_order_id
              AND rb.id=rt.batch_execution_id AND rb.product_id=x.product_id AND rb.route_id=x.route_id
              AND rb.deleted=0 AND rb.status IN (30,40)
            WHERE x.deleted=0 AND (x.product_id=#{itemId} OR w.product_id=#{itemId})
              AND (x.status IS NULL OR x.status NOT IN (3,4))
              AND CASE
                WHEN x.product_id IS NULL OR w.product_id IS NULL OR x.product_id<>w.product_id OR v.id IS NULL THEN 1
                WHEN a.active_status='ACTIVE' AND a.route_id=x.route_id AND a.route_version_id=x.route_version_id THEN 0
                WHEN a.id IS NULL AND x.route_id=#{source} AND w.status IN (2,3) AND x.quantity=w.quantity AND
            """ + CLOSED_UNUSED_PLAN + """
                THEN 0
                WHEN a.id IS NULL AND x.route_id=#{source} AND
            """ + UNSTARTED_PLAN + """
                THEN 0
                ELSE 1 END=1
            ORDER BY x.id LIMIT 1 FOR UPDATE
            """)
    ScheduleConflict lockUnmatchedSchedule(@Param("itemId") Long itemId, @Param("source") Long source);

    @Insert("""
            <script>INSERT INTO mes_pro_work_order_route_pin
            (tenant_id,work_order_id,item_id,route_id,route_version_id,migration_id) VALUES
            <foreach collection="orders" item="o" separator=",">
            (#{tenantId},#{o.workOrderId},#{row.itemId},#{o.routeId},#{o.versionId},#{row.id})
            </foreach></script>
            """)
    int insertOrderPins(@Param("tenantId") Long tenantId, @Param("row") MesProRouteProductMigrationDO row,
                        @Param("orders") List<OrderRoute> orders);

    // 未完工的工单只能是未投产的草稿/已确认单；还要另查活跃订单、排产、执行批次。
    @Select("""
            SELECT id FROM mes_pro_work_order WHERE deleted=0 AND product_id=#{itemId}
              AND (status IS NULL OR status NOT IN (0,1,2,3) OR (status IN (0,1) AND
                (quantity_produced <> 0 OR quantity_scheduled <> 0 OR released_at IS NOT NULL
                 OR release_decision_id IS NOT NULL))) LIMIT 1 FOR UPDATE
            """)
    Long lockStartedWorkOrder(Long itemId);

    // 正式解绑不等于允许改线。只认最后一次正式归属；原流程可恢复，已删除流程不占用。
    @Select("""
            SELECT p.item_id FROM mes_pro_route_product p
            JOIN mes_pro_route r ON r.id=p.route_id AND r.tenant_id=p.tenant_id AND r.deleted=0
            JOIN (SELECT tenant_id, item_id, MAX(id) AS last_id FROM mes_pro_route_product
                  GROUP BY tenant_id, item_id HAVING MIN(deleted+0)=1) previous
              ON previous.tenant_id=p.tenant_id AND previous.last_id=p.id
            WHERE p.deleted=1 AND p.route_id != #{routeId}
            """)
    List<Long> lastUnboundByOtherRoutes(Long routeId);

    @Select("""
            SELECT id FROM mes_pro_route_version WHERE deleted=0 AND route_id=#{routeId}
              AND lifecycle_status IN ('DRAFT','PENDING_APPROVAL','READY_TO_PUBLISH') LIMIT 1 FOR UPDATE
            """)
    Long lockOpenVersion(Long routeId);

    @Select("""
            SELECT * FROM mes_md_product_bom WHERE deleted=0 AND item_id=#{itemId} AND status=0
            ORDER BY bom_item_id, id FOR UPDATE
            """)
    List<MesMdProductBomDO> lockEnabledBom(Long itemId);

    @Select("""
            SELECT b.* FROM mes_pro_route_dcc_project_binding b
            JOIN dcc_project_code p ON p.id=b.dcc_project_code_id AND p.tenant_id=b.tenant_id AND p.deleted=0
            WHERE b.deleted=0 AND b.route_id=#{routeId} AND p.status='ENABLE' FOR UPDATE
            """)
    MesRouteDccProjectBindingDO lockProjectBinding(Long routeId);

    // 只阻断该产品未结束的业务。终态工单、排产、活跃订单和批记录不迁移，不重绑。
    @Select("""
            SELECT id FROM mes_pro_work_order WHERE deleted=0 AND product_id=#{itemId}
              AND (status IS NULL OR status NOT IN (2,3)) LIMIT 1 FOR UPDATE
            """)
    Long lockWorkOrder(Long itemId);

    @Select("""
            SELECT a.id FROM mes_pro_process_pool_active_order a
            JOIN mes_pro_work_order w ON w.id=a.work_order_id AND w.tenant_id=a.tenant_id
            WHERE a.deleted=0 AND w.product_id=#{itemId}
              AND (a.active_status IS NULL OR a.active_status NOT IN ('CLOSED','REMOVED')) LIMIT 1 FOR UPDATE
            """)
    Long lockActiveOrder(Long itemId);

    @Select("""
            SELECT id FROM mes_pro_schedule_order WHERE deleted=0 AND product_id=#{itemId}
              AND (status IS NULL OR status NOT IN (3,4)) LIMIT 1 FOR UPDATE
            """)
    Long lockSchedule(Long itemId);

    @Select("""
            SELECT id FROM mes_pro_edhr_batch_execution WHERE deleted=0 AND product_id=#{itemId}
              AND (status IS NULL OR status NOT IN (30,40,50,60)) LIMIT 1 FOR UPDATE
            """)
    Long lockBatch(Long itemId);
}
