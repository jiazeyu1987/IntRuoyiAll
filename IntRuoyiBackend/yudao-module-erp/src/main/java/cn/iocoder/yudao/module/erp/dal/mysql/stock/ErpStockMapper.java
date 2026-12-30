package cn.iocoder.yudao.module.erp.dal.mysql.stock;

import cn.iocoder.yudao.module.erp.enums.stock.ErpStockRecordBizTypeEnum;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.stock.ErpStockPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.ErpStockDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * ERP 产品库存 Mapper
 *
 * @author 瑛泰源码
 */
@Mapper
public interface ErpStockMapper extends BaseMapperX<ErpStockDO> {

    default boolean hasDeletedStock(Long productId, Long warehouseId) {
        return existsDeletedStock(TenantContextHolder.getRequiredTenantId(), productId, warehouseId);
    }

    @Select("""
            SELECT EXISTS(SELECT 1 FROM erp_stock WHERE tenant_id = #{tenantId} AND deleted = 1
                AND product_id = #{productId} AND warehouse_id = #{warehouseId})
            """)
    boolean existsDeletedStock(@Param("tenantId") Long tenantId, @Param("productId") Long productId,
                               @Param("warehouseId") Long warehouseId);

    // 本地新建库存时，同一事务写入以库存 ID 为业务编号的初始化流水。
    default java.util.Set<Long> manualStockIds(Long stockId) {
        return selectInitialStockIds(TenantContextHolder.getRequiredTenantId(),
                ErpStockRecordBizTypeEnum.INITIAL_STOCK.getType(), stockId);
    }

    @Select("""
            <script>
            SELECT biz_id FROM erp_stock_record WHERE tenant_id = #{tenantId} AND deleted = 0
                AND biz_type = #{bizType} AND biz_id = biz_item_id
                <if test="stockId != null">AND biz_id = #{stockId}</if>
            </script>
            """)
    java.util.Set<Long> selectInitialStockIds(@Param("tenantId") Long tenantId, @Param("bizType") Integer bizType,
                                              @Param("stockId") Long stockId);


    // 锁住已有产品，使同一产品的初始化请求依次执行。租户条件由租户拦截器添加。
    @Select("SELECT id FROM erp_product WHERE id = #{productId} AND deleted = 0 FOR UPDATE")
    Long lockProductForStockCreate(@Param("productId") Long productId);

    default ErpStockDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getId, id)
                .apply("tenant_id = {0}", TenantContextHolder.getRequiredTenantId())
                .last("FOR UPDATE"));
    }

    default int deleteZeroStock(Long id) {
        // MyBatis-Plus 逻辑删除，保留租户及未删除条件，并再次约束数量为零。
        return delete(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getId, id)
                .apply("tenant_id = {0}", TenantContextHolder.getRequiredTenantId())
                .eq(ErpStockDO::getCount, BigDecimal.ZERO));
    }

    default ErpStockDO selectForCreate(Long productId, Long warehouseId) {
        return selectOne(new LambdaQueryWrapperX<ErpStockDO>()
                .eq(ErpStockDO::getProductId, productId)
                .eq(ErpStockDO::getWarehouseId, warehouseId)
                .last("FOR UPDATE"));
    }


    default PageResult<ErpStockDO> selectPage(ErpStockPageReqVO reqVO) {
        return selectPage(reqVO, apply(reqVO, new LambdaQueryWrapperX<ErpStockDO>()
                .eqIfPresent(ErpStockDO::getProductId, reqVO.getProductId())
                .eqIfPresent(ErpStockDO::getWarehouseId, reqVO.getWarehouseId())
                .orderByDesc(ErpStockDO::getId), listFilterFields()));
    }

    default ErpStockDO selectByProductIdAndWarehouseId(Long productId, Long warehouseId) {
        return selectOne(ErpStockDO::getProductId, productId,
                ErpStockDO::getWarehouseId, warehouseId);
    }

    default int updateCountIncrement(Long id, BigDecimal count, boolean negativeEnable) {
        LambdaUpdateWrapper<ErpStockDO> updateWrapper = new LambdaUpdateWrapper<ErpStockDO>()
                .eq(ErpStockDO::getId, id);
        if (count.compareTo(BigDecimal.ZERO) > 0) {
            updateWrapper.setSql("count = count + " + count);
        } else if (count.compareTo(BigDecimal.ZERO) < 0) {
            if (!negativeEnable) {
                updateWrapper.ge(ErpStockDO::getCount, count.abs());
            }
            updateWrapper.setSql("count = count - " + count.abs());
        }
        return update(null, updateWrapper);
    }

    default BigDecimal selectSumByProductId(Long productId) {
        // SQL sum 查询
        List<Map<String, Object>> result = selectMaps(new QueryWrapper<ErpStockDO>()
                .select("SUM(count) AS sum_count")
                .eq("product_id", productId));
        // 获得数量
        if (CollUtil.isEmpty(result)) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(MapUtil.getDouble(result.get(0), "sum_count", 0D));
    }


    static java.util.Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> listFilterFields() {
        return java.util.Map.ofEntries(
                java.util.Map.entry("id", number("erp_stock.id")),
                java.util.Map.entry("productId", number("erp_stock.product_id")),
                java.util.Map.entry("warehouseId", number("erp_stock.warehouse_id")),
                java.util.Map.entry("count", number("erp_stock.count")),
                java.util.Map.entry("createTime", dateTime("erp_stock.create_time")),
                java.util.Map.entry("productName", text("(SELECT p.name FROM erp_product p WHERE p.id=erp_stock.product_id AND p.deleted=0 AND p.tenant_id=erp_stock.tenant_id)")),
                java.util.Map.entry("productBarCode", text("(SELECT p.bar_code FROM erp_product p WHERE p.id=erp_stock.product_id AND p.deleted=0 AND p.tenant_id=erp_stock.tenant_id)")),
                java.util.Map.entry("unitName", text("(SELECT x.name FROM erp_product p JOIN erp_product_unit x ON x.id=p.unit_id AND x.deleted=0 AND x.tenant_id=p.tenant_id WHERE p.id=erp_stock.product_id AND p.deleted=0 AND p.tenant_id=erp_stock.tenant_id)")),
                java.util.Map.entry("categoryName", text("(SELECT x.name FROM erp_product p JOIN erp_product_category x ON x.id=p.category_id AND x.deleted=0 AND x.tenant_id=p.tenant_id WHERE p.id=erp_stock.product_id AND p.deleted=0 AND p.tenant_id=erp_stock.tenant_id)")),
                java.util.Map.entry("warehouseName", text("(SELECT w.name FROM erp_warehouse w WHERE w.id=erp_stock.warehouse_id AND w.deleted=0 AND w.tenant_id=erp_stock.tenant_id)")));
    }
}
