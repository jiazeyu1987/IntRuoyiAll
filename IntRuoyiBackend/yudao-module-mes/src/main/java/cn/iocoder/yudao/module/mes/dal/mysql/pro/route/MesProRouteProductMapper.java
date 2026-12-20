package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * MES 工艺路线产品 Mapper
 *
 * @author 瑛泰源码
 */
@Mapper
public interface MesProRouteProductMapper extends BaseMapperX<MesProRouteProductDO> {

    @Select("""
            <script><bind name="tenant" value="@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getRequiredTenantId()"/>
            SELECT * FROM mes_pro_work_order_route_pin WHERE tenant_id=#{tenant} AND work_order_id=#{workOrderId}</script>
            """)
    MesWorkOrderRoutePin selectOrderPin(@Param("workOrderId") Long workOrderId);

    @Select("""
            <script><bind name="tenant" value="@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getRequiredTenantId()"/>
            SELECT * FROM mes_pro_work_order_route_pin WHERE tenant_id=#{tenant} AND work_order_id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach></script>
            """)
    List<MesWorkOrderRoutePin> selectOrderPins(@Param("ids") Collection<Long> ids);

    @Select("""
            <script><bind name="tenant" value="@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getRequiredTenantId()"/>
            SELECT DISTINCT item_id FROM mes_pro_work_order_route_pin WHERE tenant_id=#{tenant} AND route_id IN
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach></script>
            """)
    List<Long> selectPinnedItemIds(@Param("ids") Collection<Long> ids);

    // 路线锁可能等到迁移生效后才获得，必须用锁定读再次确认入池时的版本。
    @Select("""
            SELECT v.id FROM mes_pro_work_order w
            JOIN mes_pro_route_version v ON v.tenant_id=w.tenant_id AND v.deleted=0
              AND v.id=#{version} AND v.route_id=#{route}
            LEFT JOIN mes_pro_work_order_route_pin p ON p.tenant_id=w.tenant_id AND p.work_order_id=w.id
            LEFT JOIN mes_pro_route_product r ON r.tenant_id=w.tenant_id AND r.item_id=w.product_id
              AND r.deleted=0 AND r.route_id=v.route_id
            WHERE w.deleted=0 AND w.id=#{work} AND w.product_id=#{item}
              AND ((p.work_order_id IS NULL AND r.id IS NOT NULL AND v.active=1 AND v.lifecycle_status='ACTIVE')
                OR (p.item_id=w.product_id AND p.route_id=v.route_id AND p.route_version_id=v.id
                    AND v.lifecycle_status IN ('ACTIVE','SUPERSEDED'))) FOR UPDATE
            """)
    Long lockAdmissionVersion(@Param("work") Long work, @Param("item") Long item,
                              @Param("route") Long route, @Param("version") Long version);

    // 领料单只能引用该工单自己已冻结的工序，不能仅凭物料相同认领其他订单的工艺。
    @Select("""
            SELECT COUNT(*) FROM mes_pro_process_pool_active_order_process_snapshot s
            JOIN mes_pro_work_order_route_pin p ON p.work_order_id=s.work_order_id AND p.tenant_id=s.tenant_id
              AND p.route_id=s.route_id AND p.route_version_id=s.route_version_id
            WHERE s.deleted=0 AND s.active_order_id=#{activeId} AND s.work_order_id=#{pin.workOrderId}
              AND p.route_id=#{pin.routeId} AND p.route_version_id=#{pin.routeVersionId} AND p.item_id=#{pin.itemId}
              AND (s.route_process_id=#{processId} OR s.published_route_process_id=#{processId})
            """)
    int countPinnedOrderProcess(@Param("pin") MesWorkOrderRoutePin pin, @Param("activeId") Long activeId,
                                @Param("processId") Long processId);

    @org.apache.ibatis.annotations.Select("""
            SELECT DISTINCT p.item_id FROM mes_pro_route_product p
            JOIN mes_pro_route r ON r.id = p.route_id AND r.deleted = 0
            WHERE p.deleted = 0 AND p.route_id != #{routeId}
            """)
    List<Long> selectOtherRouteFormalItemIds(Long routeId);

    // Only transfer the product IDs, not the complete process snapshots.
    @org.apache.ibatis.annotations.Select("""
            SELECT CASE JSON_TYPE(JSON_EXTRACT(v.route_snapshot_json, '$.configSnapshots.products'))
                WHEN 'OBJECT' THEN JSON_EXTRACT(v.route_snapshot_json, '$.configSnapshots.products.*.itemId')
                WHEN 'ARRAY' THEN JSON_EXTRACT(v.route_snapshot_json, '$.configSnapshots.products[*].itemId')
                END AS product_ids
            FROM mes_pro_route_version v JOIN mes_pro_route r ON r.id = v.route_id AND r.deleted = 0
            WHERE v.deleted = 0 AND v.route_id != #{routeId}
              AND ((v.active = 1 AND v.lifecycle_status = 'ACTIVE') OR
                   (v.active = 0 AND v.lifecycle_status IN ('DRAFT', 'PENDING_APPROVAL', 'READY_TO_PUBLISH')))
            """)
    List<String> selectOtherRouteVersionItemIds(Long routeId);

    default List<MesProRouteProductDO> selectListByRouteId(Long routeId) {
        return selectList(MesProRouteProductDO::getRouteId, routeId);
    }

    default MesProRouteProductDO selectByItemId(Long itemId) {
        return selectOne(MesProRouteProductDO::getItemId, itemId);
    }

    default List<MesProRouteProductDO> selectListByItemId(Long itemId) {
        return selectList(MesProRouteProductDO::getItemId, itemId);
    }

    default List<MesProRouteProductDO> selectListByItemIds(Collection<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProRouteProductDO>()
                .in(MesProRouteProductDO::getItemId, itemIds)
                .orderByAsc(MesProRouteProductDO::getId));
    }

    default MesProRouteProductDO selectByRouteIdAndItemId(Long routeId, Long itemId) {
        return selectOne(MesProRouteProductDO::getRouteId, routeId,
                MesProRouteProductDO::getItemId, itemId);
    }

    default List<MesProRouteProductDO> selectListByRouteIds(Collection<Long> routeIds) {
        if (routeIds == null || routeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProRouteProductDO>()
                .in(MesProRouteProductDO::getRouteId, routeIds)
                .orderByAsc(MesProRouteProductDO::getRouteId)
                .orderByAsc(MesProRouteProductDO::getId));
    }

    default void deleteByRouteId(Long routeId) {
        delete(new LambdaQueryWrapperX<MesProRouteProductDO>()
                .eq(MesProRouteProductDO::getRouteId, routeId));
    }

}
