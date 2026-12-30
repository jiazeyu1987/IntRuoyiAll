package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesProductionMaterialListCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;

@Service
@Validated
public class MesProductionMaterialListCreateService {
    @Resource private MesKingdeeProductionMaterialListMapper materialListMapper;
    @Resource private MesProWorkOrderMapper workOrderMapper;
    @Resource private MesProWorkOrderBomMapper bomMapper;
    @Resource private MesMdItemMapper itemMapper;
    @Resource private MesMdUnitMeasureMapper unitMapper;

    @Transactional(rollbackFor = Exception.class)
    public String create(@Valid MesProductionMaterialListCreateReqVO req) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var order = workOrderMapper.selectByTenantIdAndCodeForUpdate(tenantId, req.getProductionOrderNo().trim());
        if (order == null) throw new ServiceException(400, "生产订单不存在或不属于当前租户");
        var product = itemMapper.selectById(order.getProductId());
        if (product == null) throw new ServiceException(400, "生产订单对应的产品不存在");
        String billNo = "LOCAL-PML-" + UUID.randomUUID().toString().replace("-", "");
        var boms = bomMapper.selectListByWorkOrderId(order.getId());
        var codes = new HashSet<String>();
        var rows = new ArrayList<MesKingdeeProductionMaterialListDO>();
        for (var detail : req.getDetails()) {
            var item = itemMapper.selectByCode(detail.getChildMaterialCode().trim());
            if (item == null) throw new ServiceException(400, "子项物料不存在：" + detail.getChildMaterialCode());
            if (!codes.add(item.getCode().toUpperCase(java.util.Locale.ROOT))) {
                throw new ServiceException(400, "子项物料不能重复：" + item.getCode());
            }
            var unit = item.getUnitMeasureId() == null ? null : unitMapper.selectById(item.getUnitMeasureId());
            if (unit == null) throw new ServiceException(400, "子项物料未配置有效计量单位：" + item.getCode());
            var bomId = boms.stream().filter(b -> item.getId().equals(b.getItemId()))
                    .map(b -> b.getId()).min(Long::compareTo).orElse(null);
            rows.add(MesKingdeeProductionMaterialListDO.builder()
                    .sourceFormId("LOCAL_MANUAL").sourceBillNo(billNo)
                    .productCode(product.getCode()).productId(product.getId())
                    .productionOrderNo(order.getCode()).productionOrderLineNo(req.getProductionOrderLineNo())
                    .workOrderId(order.getId()).workOrderCode(order.getCode()).workOrderBomId(bomId)
                    .childMaterialId(item.getId()).childMaterialCode(item.getCode()).childMaterialName(item.getName())
                    .childMaterialSpecification(item.getSpecification()).childUnitName(unit.getName())
                    .requiredQuantity(detail.getRequiredQuantity()).numerator(detail.getNumerator())
                    .denominator(detail.getDenominator()).demandTime(detail.getDemandTime())
                    .drawingNumber(detail.getDrawingNumber()).build());
        }
        // 仅插入人工单据。已有 ERP 行及工单 BOM 均不修改。
        for (var row : rows) {
            if (materialListMapper.insert(row) != 1) {
                throw new IllegalStateException("生产用料清单明细保存失败");
            }
        }
        return billNo;
    }
}
