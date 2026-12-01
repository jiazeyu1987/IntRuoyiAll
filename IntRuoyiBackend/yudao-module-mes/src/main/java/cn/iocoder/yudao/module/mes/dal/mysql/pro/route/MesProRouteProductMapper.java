package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import org.apache.ibatis.annotations.Mapper;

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
