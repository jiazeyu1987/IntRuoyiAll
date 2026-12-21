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

    // 只提示迁移后仍保留旧有效排产的未固定工单；排产不参与决定入池路线。
    // 候选批量只读去重；提交按单工单检查，LIMIT 1 返回是否有阻断，不对锁定结果去重。
    // 重排应用先锁工单；提交直接联表锁定读工单、排产、绑定、迁移和 pin，避免子查询读取旧快照。
    @Select("""
            <script><bind name="tenant" value="@cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder@getRequiredTenantId()"/>
            SELECT <if test="!lockRows">DISTINCT</if> w.id FROM mes_pro_work_order w
            JOIN mes_pro_schedule_order x ON x.tenant_id=w.tenant_id AND x.work_order_id=w.id
              AND x.product_id=w.product_id AND x.deleted=0 AND x.removed_from_schedule=0
              AND (x.status IS NULL OR x.status NOT IN (3,4))
            JOIN mes_pro_route_product r ON r.tenant_id=x.tenant_id AND r.item_id=x.product_id
              AND r.deleted=0 AND x.route_id&lt;&gt;r.route_id
            JOIN mes_pro_route_product_migration m ON m.tenant_id=x.tenant_id AND m.item_id=x.product_id
              AND m.source_route_id=x.route_id AND m.target_route_id=r.route_id
              AND m.deleted=0 AND m.status='APPLIED' AND m.future_only=1
              AND m.published_target_version_id IS NOT NULL
            LEFT JOIN mes_pro_work_order_route_pin p ON p.tenant_id=w.tenant_id AND p.work_order_id=w.id
            WHERE w.tenant_id=#{tenant} AND w.deleted=0
            <choose><when test="ids != null and !ids.isEmpty()">
              AND w.id IN <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </when><otherwise>AND 1=0</otherwise></choose>
              AND p.work_order_id IS NULL
            ORDER BY w.id
            <if test="lockRows">LIMIT 1 FOR UPDATE</if></script>
            """)
    List<Long> selectPendingMigrationReplanIds(@Param("ids") Collection<Long> ids, @Param("lockRows") boolean lockRows);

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
