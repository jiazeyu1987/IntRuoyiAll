package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionPickListRespVO;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class ErpProductionPickListEditService {
    @Resource private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Resource private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;
    @Resource private DataSyncEditHistoryService historyService;

    public ErpProductionPickListRespVO get(Long id) {
        var header = requiredHeader(id, false);
        var result = BeanUtils.toBean(header, ErpProductionPickListRespVO.class);
        result.setItems(BeanUtils.toBean(items(id, false), ErpProductionPickListRespVO.Item.class));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(ErpProductionMaterialDocumentUpdateReqVO request) {
        ValidationUtils.validate(request);
        var header = requiredHeader(request.getId(), true);
        var lines = items(header.getId(), true);
        var before = snapshot(header, lines);
        var byId = new HashMap<Long, ErpKingdeeProductionPickListItemDO>();
        lines.forEach(line -> byId.put(line.getId(), line));
        var requestedIds = new HashSet<Long>();
        for (var item : request.getItems()) {
            var original = byId.get(item.getId());
            if (!requestedIds.add(item.getId()) || original == null) throw invalidParamException("明细编号无效或重复");
            if (!Objects.equals(original.getMaterialNumber(), item.getMaterialNumber())
                    || !Objects.equals(original.getProductionOrderNo(), item.getProductionOrderNo())) {
                throw invalidParamException("物料编码和生产订单编号不可修改");
            }
        }
        if (!requestedIds.equals(byId.keySet())) throw invalidParamException("不允许新增或删除明细");
        if (productionPickListMapper.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionPickListDO>()
                .eq(ErpKingdeeProductionPickListDO::getId, header.getId())
                .eq(ErpKingdeeProductionPickListDO::getTenantId, header.getTenantId())
                .set(ErpKingdeeProductionPickListDO::getBillDate, request.getBillDate())
                .set(ErpKingdeeProductionPickListDO::getStockOrgName, request.getStockOrgName())
                .set(ErpKingdeeProductionPickListDO::getProductionOrgName, request.getProductionOrgName())
                .set(ErpKingdeeProductionPickListDO::getDepartmentName, request.getDepartmentName())
                .set(ErpKingdeeProductionPickListDO::getDescription, request.getDescription())) != 1) throw new IllegalStateException("领料单修改失败");
        for (var item : request.getItems()) updateItem(item, header);
        var saved = requiredHeader(header.getId(), false);
        var after = snapshot(saved, items(header.getId(), false));
        historyService.record("pick", String.valueOf(header.getId()), before, after);
    }

    private void updateItem(ErpProductionMaterialDocumentUpdateReqVO.Item request, ErpKingdeeProductionPickListDO header) {
        if (productionPickListItemMapper.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionPickListItemDO>()
                .eq(ErpKingdeeProductionPickListItemDO::getId, request.getId())
                .eq(ErpKingdeeProductionPickListItemDO::getProductionPickListId, header.getId())
                .eq(ErpKingdeeProductionPickListItemDO::getTenantId, header.getTenantId())
                .set(ErpKingdeeProductionPickListItemDO::getMaterialName, request.getMaterialName())
                .set(ErpKingdeeProductionPickListItemDO::getMaterialSpecification, request.getMaterialSpecification())
                .set(ErpKingdeeProductionPickListItemDO::getUnitName, request.getUnitName())
                .set(ErpKingdeeProductionPickListItemDO::getRequestedQuantity, request.getRequestedQuantity())
                .set(ErpKingdeeProductionPickListItemDO::getActualQuantity, request.getActualQuantity())
                .set(ErpKingdeeProductionPickListItemDO::getWarehouseName, request.getWarehouseName())
                .set(ErpKingdeeProductionPickListItemDO::getStockLocationName, request.getStockLocationName())
                .set(ErpKingdeeProductionPickListItemDO::getLotNumber, request.getLotNumber())
                .set(ErpKingdeeProductionPickListItemDO::getWorkshopName, request.getWorkshopName())
                .set(ErpKingdeeProductionPickListItemDO::getStockStatusName, request.getStockStatusName())) != 1) throw new IllegalStateException("领料明细修改失败");
    }

    private ErpKingdeeProductionPickListDO requiredHeader(Long id, boolean lock) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var query = new LambdaQueryWrapper<ErpKingdeeProductionPickListDO>()
                .eq(ErpKingdeeProductionPickListDO::getId, id)
                .eq(ErpKingdeeProductionPickListDO::getTenantId, tenant);
        if (lock) query.last("FOR UPDATE");
        var header = productionPickListMapper.selectOne(query);
        if (header == null || !Objects.equals(tenant, header.getTenantId())) throw invalidParamException("领料单不存在或无权访问");
        return header;
    }

    private List<ErpKingdeeProductionPickListItemDO> items(Long id, boolean lock) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var query = new LambdaQueryWrapper<ErpKingdeeProductionPickListItemDO>()
                .eq(ErpKingdeeProductionPickListItemDO::getProductionPickListId, id)
                .eq(ErpKingdeeProductionPickListItemDO::getTenantId, tenant)
                .orderByAsc(ErpKingdeeProductionPickListItemDO::getId);
        if (lock) query.last("FOR UPDATE");
        var items = productionPickListItemMapper.selectList(query);
        if (items.stream().anyMatch(item -> !Objects.equals(tenant, item.getTenantId()) || !Objects.equals(id, item.getProductionPickListId()))) {
            throw invalidParamException("领料明细归属不一致");
        }
        return items;
    }

    private Map<String, Object> snapshot(ErpKingdeeProductionPickListDO header, List<ErpKingdeeProductionPickListItemDO> items) {
        var result = new LinkedHashMap<String, Object>();
        result.put("billDate", header.getBillDate());
        result.put("stockOrgName", header.getStockOrgName());
        result.put("productionOrgName", header.getProductionOrgName());
        result.put("departmentName", header.getDepartmentName());
        result.put("description", header.getDescription());
        result.put("items", items.stream().map(item -> {
            var row = new LinkedHashMap<String, Object>();
            row.put("id", item.getId());
            row.put("materialNumber", item.getMaterialNumber());
            row.put("materialName", item.getMaterialName());
            row.put("materialSpecification", item.getMaterialSpecification());
            row.put("unitName", item.getUnitName());
            row.put("requestedQuantity", item.getRequestedQuantity());
            row.put("actualQuantity", item.getActualQuantity());
            row.put("warehouseName", item.getWarehouseName());
            row.put("stockLocationName", item.getStockLocationName());
            row.put("lotNumber", item.getLotNumber());
            row.put("productionOrderNo", item.getProductionOrderNo());
            row.put("workshopName", item.getWorkshopName());
            row.put("stockStatusName", item.getStockStatusName());
            return row;
        }).toList());
        return result;
    }
}
