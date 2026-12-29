package cn.iocoder.yudao.module.erp.dal.mysql.product;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ErpProductPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import org.apache.ibatis.annotations.Mapper;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;

import java.util.Collection;
import java.util.List;

/**
 * ERP 产品 Mapper
 *
 * @author 瑛泰源码
 */
@Mapper
public interface ErpProductMapper extends BaseMapperX<ErpProductDO> {

    default boolean hasDeletedBarCode(String code) {
        return existsDeletedProduct(TenantContextHolder.getRequiredTenantId(), code);
    }

    @Select("SELECT EXISTS(SELECT 1 FROM erp_product WHERE tenant_id = #{tenantId} AND bar_code = #{code} AND deleted = 1)")
    boolean existsDeletedProduct(@Param("tenantId") Long tenantId, @Param("code") String code);


    @org.apache.ibatis.annotations.Select("""
            SELECT
              EXISTS(SELECT 1 FROM erp_stock WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_stock_record WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_stock_in_item WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_stock_out_item WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_stock_move_item WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_stock_check_item WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_purchase_order_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_purchase_in_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_purchase_return_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_sale_order_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_sale_out_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
              OR EXISTS(SELECT 1 FROM erp_sale_return_items WHERE product_id=#{id} AND tenant_id=#{tenantId} AND deleted=0)
            """)
    boolean hasBusinessReferences(@org.apache.ibatis.annotations.Param("id") Long id,
                                  @org.apache.ibatis.annotations.Param("tenantId") Long tenantId);

    default int deleteSelectedProduct(Long id) {
        return delete(new LambdaQueryWrapperX<ErpProductDO>()
                .eq(ErpProductDO::getId, id)
                .apply("tenant_id = {0}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId()));
    }

    default ErpProductDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ErpProductDO>()
                .eq(ErpProductDO::getId, id)
                .apply("tenant_id = {0}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                .last("FOR UPDATE"));
    }

    default int updateBusinessFields(ErpProductDO row) {
        return update(new ErpProductDO(), new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpProductDO>()
                .eq(ErpProductDO::getId, row.getId())
                .apply("tenant_id = {0}", cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId())
                .set(ErpProductDO::getName, row.getName())
                .set(ErpProductDO::getBarCode, row.getBarCode())
                .set(ErpProductDO::getCategoryId, row.getCategoryId())
                .set(ErpProductDO::getUnitId, row.getUnitId())
                .set(ErpProductDO::getStatus, row.getStatus())
                .set(ErpProductDO::getStandard, row.getStandard())
                .set(ErpProductDO::getRemark, row.getRemark())
                .set(ErpProductDO::getExpiryDay, row.getExpiryDay())
                .set(ErpProductDO::getWeight, row.getWeight())
                .set(ErpProductDO::getPurchasePrice, row.getPurchasePrice())
                .set(ErpProductDO::getSalePrice, row.getSalePrice())
                .set(ErpProductDO::getMinPrice, row.getMinPrice()));
    }

    default int updateErpMaterialSnapshot(ErpProductDO row) {
        return update(new ErpProductDO(), new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpProductDO>()
                .eq(ErpProductDO::getId, row.getId())
                .eq(ErpProductDO::getManualCreated, false)
                .set(ErpProductDO::getName, row.getName())
                .set(ErpProductDO::getCategoryId, row.getCategoryId())
                .set(ErpProductDO::getUnitId, row.getUnitId())
                .set(ErpProductDO::getStatus, row.getStatus())
                .set(ErpProductDO::getStandard, row.getStandard())
                .set(ErpProductDO::getSourceCreateTime, row.getSourceCreateTime()));
    }


    default PageResult<ErpProductDO> selectPage(ErpProductPageReqVO reqVO) {
        return selectPage(reqVO, apply(reqVO, new LambdaQueryWrapperX<ErpProductDO>()
                .eqIfPresent(ErpProductDO::getBarCode, reqVO.getSyncCode())
                .eqIfPresent(ErpProductDO::getStatus, reqVO.getStatus())
                .likeIfPresent(ErpProductDO::getName, reqVO.getName())
                .likeIfPresent(ErpProductDO::getBarCode, reqVO.getBarCode())
                .eqIfPresent(ErpProductDO::getCategoryId, reqVO.getCategoryId())
                .betweenIfPresent(ErpProductDO::getCreateTime, reqVO.getCreateTime())
                .and(org.apache.commons.lang3.StringUtils.isNotBlank(reqVO.getKeyword()), q -> q
                        .like(ErpProductDO::getName, reqVO.getKeyword())
                        .or().like(ErpProductDO::getBarCode, reqVO.getKeyword()))
                .orderByDesc(ErpProductDO::getId), listFilterFields()));
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(ErpProductDO::getCategoryId, categoryId);
    }

    default Long selectCountByUnitId(Long unitId) {
        return selectCount(ErpProductDO::getUnitId, unitId);
    }

    default List<ErpProductDO> selectListByStatus(Integer status) {
        return selectList(ErpProductDO::getStatus, status);
    }

    default ErpProductDO selectByBarCode(String barCode) {
        return selectOne(ErpProductDO::getBarCode, barCode);
    }

    default List<ErpProductDO> selectListByBarCodes(Collection<String> barCodes) {
        if (barCodes == null || barCodes.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        // Full ERP imports contain hundreds of thousands of codes; bound each SQL parse.
        List<String> codes = new java.util.ArrayList<>(new java.util.LinkedHashSet<>(barCodes));
        List<ErpProductDO> products = new java.util.ArrayList<>();
        for (int start = 0; start < codes.size(); start += 1000) {
            products.addAll(selectList(ErpProductDO::getBarCode,
                    codes.subList(start, Math.min(start + 1000, codes.size()))));
        }
        return products;
    }


    static java.util.Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> listFilterFields() {
        return java.util.Map.ofEntries(
                java.util.Map.entry("id", number("erp_product.id")),
                java.util.Map.entry("name", text("erp_product.name")),
                java.util.Map.entry("barCode", text("erp_product.bar_code")),
                java.util.Map.entry("categoryId", number("erp_product.category_id")),
                java.util.Map.entry("unitId", number("erp_product.unit_id")),
                java.util.Map.entry("status", number("erp_product.status")),
                java.util.Map.entry("standard", text("erp_product.standard")),
                java.util.Map.entry("remark", text("erp_product.remark")),
                java.util.Map.entry("expiryDay", number("erp_product.expiry_day")),
                java.util.Map.entry("weight", number("erp_product.weight")),
                java.util.Map.entry("purchasePrice", number("erp_product.purchase_price")),
                java.util.Map.entry("salePrice", number("erp_product.sale_price")),
                java.util.Map.entry("minPrice", number("erp_product.min_price")),
                java.util.Map.entry("createTime", dateTime("erp_product.create_time")),
                java.util.Map.entry("categoryName", text("(SELECT c.name FROM erp_product_category c WHERE c.id=erp_product.category_id AND c.deleted=0 AND c.tenant_id=erp_product.tenant_id)")),
                java.util.Map.entry("unitName", text("(SELECT u.name FROM erp_product_unit u WHERE u.id=erp_product.unit_id AND u.deleted=0 AND u.tenant_id=erp_product.tenant_id)")));
    }
}
