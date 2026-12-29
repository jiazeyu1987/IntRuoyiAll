package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionReplenishmentListRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class ErpProductionReplenishmentListEditService {
    @Resource private ErpKingdeeProductionReplenishmentListMapper headers;
    @Resource private ErpKingdeeProductionReplenishmentListItemMapper items;
    @Resource private DataSyncEditHistoryService historyService;

    @Transactional(readOnly = true)
    public ErpProductionReplenishmentListRespVO get(Long id) {
        var header = requireHeader(id, false);
        var detail = BeanUtils.toBean(header, ErpProductionReplenishmentListRespVO.class);
        detail.setItems(BeanUtils.toBean(readItems(id, false), ErpProductionReplenishmentListRespVO.Item.class));
        return detail;
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(ErpProductionMaterialDocumentUpdateReqVO request) {
        ValidationUtils.validate(request);
        Long id = request.getId();
        var header = requireHeader(id, true);
        var storedItems = readItems(id, true);
        Map<Long, ErpKingdeeProductionReplenishmentListItemDO> byId = storedItems.stream()
                .collect(Collectors.toMap(ErpKingdeeProductionReplenishmentListItemDO::getId, Function.identity()));
        Set<Long> requestedIds = request.getItems().stream().map(ErpProductionMaterialDocumentUpdateReqVO.Item::getId)
                .collect(Collectors.toSet());
        if (requestedIds.size() != request.getItems().size() || !requestedIds.equals(byId.keySet())) {
            throw invalidParamException("补料明细已变化，请重新打开单据；不能增删或替换明细");
        }
        for (var line : request.getItems()) {
            var stored = byId.get(line.getId());
            if (!Objects.equals(stored.getMaterialNumber(), line.getMaterialNumber())
                    || !Objects.equals(stored.getProductionOrderNo(), line.getProductionOrderNo())) {
                throw invalidParamException("不能修改补料明细的物料编码或生产订单编号");
            }
        }
        var before = snapshot(header, storedItems);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var headerUpdate = new LambdaUpdateWrapper<ErpKingdeeProductionReplenishmentListDO>()
                .eq(ErpKingdeeProductionReplenishmentListDO::getId, id)
                .eq(ErpKingdeeProductionReplenishmentListDO::getTenantId, tenantId)
                .set(ErpKingdeeProductionReplenishmentListDO::getBillDate, request.getBillDate())
                .set(ErpKingdeeProductionReplenishmentListDO::getStockOrgName, request.getStockOrgName())
                .set(ErpKingdeeProductionReplenishmentListDO::getProductionOrgName, request.getProductionOrgName())
                .set(ErpKingdeeProductionReplenishmentListDO::getDepartmentName, request.getDepartmentName())
                .set(ErpKingdeeProductionReplenishmentListDO::getDescription, request.getDescription());
        if (headers.update(null, headerUpdate) != 1) throw new IllegalStateException("补料单修改失败");
        for (var line : request.getItems()) {
            var lineUpdate = new LambdaUpdateWrapper<ErpKingdeeProductionReplenishmentListItemDO>()
                    .eq(ErpKingdeeProductionReplenishmentListItemDO::getId, line.getId())
                    .eq(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId, id)
                    .eq(ErpKingdeeProductionReplenishmentListItemDO::getTenantId, tenantId)
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getMaterialName, line.getMaterialName())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getMaterialSpecification, line.getMaterialSpecification())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getUnitName, line.getUnitName())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getRequestedQuantity, line.getRequestedQuantity())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getActualQuantity, line.getActualQuantity())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getWarehouseName, line.getWarehouseName())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getStockLocationName, line.getStockLocationName())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getLotNumber, line.getLotNumber())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getWorkshopName, line.getWorkshopName())
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getStockStatusName, line.getStockStatusName());
            if (items.update(null, lineUpdate) != 1) throw new IllegalStateException("补料明细修改失败");
        }
        // 从数据库重读实际结果，审计记录失败时整笔事务回滚。
        var after = snapshot(requireHeader(id, false), readItems(id, false));
        historyService.record("replenish", String.valueOf(id), before, after);
    }

    private ErpKingdeeProductionReplenishmentListDO requireHeader(Long id, boolean lock) {
        if (id == null) throw invalidParamException("缺少补料单编号");
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var query = new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListDO>()
                .eq(ErpKingdeeProductionReplenishmentListDO::getId, id)
                .eq(ErpKingdeeProductionReplenishmentListDO::getTenantId, tenantId);
        if (lock) query.last("FOR UPDATE");
        var header = headers.selectOne(query);
        if (header == null || !Objects.equals(tenantId, header.getTenantId())) {
            throw invalidParamException("补料单不存在或无权访问");
        }
        return header;
    }

    private List<ErpKingdeeProductionReplenishmentListItemDO> readItems(Long id, boolean lock) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var query = new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListItemDO>()
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId, id)
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getTenantId, tenantId)
                .orderByAsc(ErpKingdeeProductionReplenishmentListItemDO::getId);
        if (lock) query.last("FOR UPDATE");
        var result = items.selectList(query);
        if (result == null || result.stream().anyMatch(line -> !Objects.equals(tenantId, line.getTenantId())
                || !Objects.equals(id, line.getProductionReplenishmentListId()))) {
            throw new IllegalStateException("补料明细所属单据或租户不一致");
        }
        return result;
    }

    private Map<String, Object> snapshot(ErpKingdeeProductionReplenishmentListDO header,
            List<ErpKingdeeProductionReplenishmentListItemDO> lines) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", header.getId());
        result.put("billDate", header.getBillDate());
        result.put("stockOrgName", header.getStockOrgName());
        result.put("productionOrgName", header.getProductionOrgName());
        result.put("departmentName", header.getDepartmentName());
        result.put("description", header.getDescription());
        result.put("items", lines.stream().map(line -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", line.getId());
            item.put("materialName", line.getMaterialName());
            item.put("materialSpecification", line.getMaterialSpecification());
            item.put("unitName", line.getUnitName());
            item.put("requestedQuantity", line.getRequestedQuantity());
            item.put("actualQuantity", line.getActualQuantity());
            item.put("warehouseName", line.getWarehouseName());
            item.put("stockLocationName", line.getStockLocationName());
            item.put("lotNumber", line.getLotNumber());
            item.put("workshopName", line.getWorkshopName());
            item.put("stockStatusName", line.getStockStatusName());
            return item;
        }).toList());
        return result;
    }
}
