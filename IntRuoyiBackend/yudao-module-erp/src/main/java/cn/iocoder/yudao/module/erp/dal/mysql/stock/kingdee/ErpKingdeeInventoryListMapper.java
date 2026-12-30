package cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListPageReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import org.apache.ibatis.annotations.Mapper;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListUpdateReqVO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;

@Mapper
public interface ErpKingdeeInventoryListMapper extends BaseMapperX<ErpKingdeeInventoryListDO> {

    // 删除时释放了 source_line_key，按保留的组织、仓库、物料和批号识别原记录。
    default boolean hasDeletedLot(String org, String warehouse, String material, String lot) {
        return existsDeletedLot(TenantContextHolder.getRequiredTenantId(), org, warehouse, material, lot);
    }

    @Select("""
            SELECT EXISTS(SELECT 1 FROM erp_kingdee_inventory_list
                WHERE tenant_id = #{tenantId} AND deleted = 1 AND stock_org_number = #{org}
                  AND warehouse_number = #{warehouse} AND material_number = #{material}
                  AND (lot_number = #{lot} OR (lot_number IS NULL AND #{lot} IS NULL)))
            """)
    boolean existsDeletedLot(@Param("tenantId") Long tenantId, @Param("org") String org,
                             @Param("warehouse") String warehouse, @Param("material") String material,
                             @Param("lot") String lot);


    default ErpKingdeeInventoryListDO selectForEdit(Long id, Long tenantId, boolean lock) {
        var query = new LambdaQueryWrapperX<ErpKingdeeInventoryListDO>()
                .eq(ErpKingdeeInventoryListDO::getId, id)
                .apply("tenant_id = {0}", tenantId);
        if (lock) query.last("FOR UPDATE");
        return selectOne(query);
    }

    default int deleteSelected(Long id, Long tenantId) {
        // 同一次写入标记逻辑删除并释放四维唯一技术键，业务字段和按 id 关联的历史保持原样。
        return update(null, new LambdaUpdateWrapper<ErpKingdeeInventoryListDO>()
                .eq(ErpKingdeeInventoryListDO::getId, id)
                .apply("tenant_id = {0}", tenantId)
                .set(ErpKingdeeInventoryListDO::getSourceLineKey, "DELETED:" + id)
                .set(ErpKingdeeInventoryListDO::getDeleted, true));
    }

    default int updateBusinessFields(ErpKingdeeInventoryListUpdateReqVO req, Long tenantId) {
        return update(null, new LambdaUpdateWrapper<ErpKingdeeInventoryListDO>()
                .eq(ErpKingdeeInventoryListDO::getId, req.getId())
                .apply("tenant_id = {0}", tenantId)
                .set(ErpKingdeeInventoryListDO::getMaterialName, req.getMaterialName().trim())
                .set(ErpKingdeeInventoryListDO::getMaterialSpecification, req.getMaterialSpecification())
                .set(ErpKingdeeInventoryListDO::getWarehouseName, req.getWarehouseName().trim())
                .set(ErpKingdeeInventoryListDO::getUnitName, req.getUnitName())
                .set(ErpKingdeeInventoryListDO::getStockOrgName, req.getStockOrgName().trim())
                .set(ErpKingdeeInventoryListDO::getQuantity, req.getQuantity()));
    }

    default PageResult<ErpKingdeeInventoryListDO> selectPage(ErpKingdeeInventoryListPageReqVO reqVO) {
        return selectPage(reqVO, apply(reqVO, new LambdaQueryWrapperX<ErpKingdeeInventoryListDO>()
                .eqIfPresent(ErpKingdeeInventoryListDO::getMaterialNumber, reqVO.getSyncCode())
                .likeIfPresent(ErpKingdeeInventoryListDO::getMaterialNumber, reqVO.getMaterialNumber())
                .likeIfPresent(ErpKingdeeInventoryListDO::getMaterialName, reqVO.getMaterialName())
                .likeIfPresent(ErpKingdeeInventoryListDO::getWarehouseName, reqVO.getWarehouseName())
                .likeIfPresent(ErpKingdeeInventoryListDO::getLotNumber, reqVO.getLotNumber())
                .last("ORDER BY CASE WHEN source_form_id = 'LOCAL_MANUAL' THEN create_time ELSE source_modify_time END DESC, id DESC"), listFilterFields()));
    }

    default ErpKingdeeInventoryListDO selectBySourceLine(String sourceLineKey) {
        return selectOne(ErpKingdeeInventoryListDO::getSourceLineKey, sourceLineKey);
    }


    static java.util.Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> listFilterFields() {
        return java.util.Map.ofEntries(
                java.util.Map.entry("id", number("erp_kingdee_inventory_list.id")),
                java.util.Map.entry("sourceFormId", text("erp_kingdee_inventory_list.source_form_id")),
                java.util.Map.entry("sourceLineKey", text("erp_kingdee_inventory_list.source_line_key")),
                java.util.Map.entry("materialNumber", text("erp_kingdee_inventory_list.material_number")),
                java.util.Map.entry("materialName", text("erp_kingdee_inventory_list.material_name")),
                java.util.Map.entry("materialSpecification", text("erp_kingdee_inventory_list.material_specification")),
                java.util.Map.entry("warehouseNumber", text("erp_kingdee_inventory_list.warehouse_number")),
                java.util.Map.entry("warehouseName", text("erp_kingdee_inventory_list.warehouse_name")),
                java.util.Map.entry("lotNumber", text("erp_kingdee_inventory_list.lot_number")),
                java.util.Map.entry("unitName", text("erp_kingdee_inventory_list.unit_name")),
                java.util.Map.entry("quantity", number("erp_kingdee_inventory_list.quantity")),
                java.util.Map.entry("stockOrgNumber", text("erp_kingdee_inventory_list.stock_org_number")),
                java.util.Map.entry("stockOrgName", text("erp_kingdee_inventory_list.stock_org_name")),
                java.util.Map.entry("sourceModifyTime", dateTime("erp_kingdee_inventory_list.source_modify_time")),
                java.util.Map.entry("lastSyncTime", dateTime("erp_kingdee_inventory_list.last_sync_time")),
                java.util.Map.entry("createTime", dateTime("erp_kingdee_inventory_list.create_time")));
    }
}
