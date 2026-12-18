package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductMigrationDO;
import org.apache.ibatis.annotations.Mapper;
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
