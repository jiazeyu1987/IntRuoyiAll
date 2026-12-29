package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class MesProductionMaterialListDeleteService {
    @Resource private MesKingdeeProductionMaterialListMapper materialListMapper;

    @Transactional(rollbackFor = Exception.class)
    public void delete(@NotBlank String sourceBillNo) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var rows = materialListMapper.selectBillForEdit(tenantId, sourceBillNo, true);
        if (rows.isEmpty()) throw new ServiceException(400, "用料清单不存在或不属于当前租户");
        if (rows.stream().anyMatch(row -> !sourceBillNo.equals(row.getSourceBillNo()))) {
            throw new IllegalStateException("用料清单查询返回其他单据，停止删除");
        }
        if (materialListMapper.hasDeleteDependencies(tenantId, sourceBillNo)) {
            throw new ServiceException(400, "用料清单已被生产领料、补料或工单领料登记引用，不能删除");
        }
        // BaseMapper logical delete retains source rows and all edit history.
        if (materialListMapper.softDeleteBill(tenantId, sourceBillNo) != rows.size()) {
            throw new ServiceException(400, "用料清单明细已变化，删除失败，请刷新后重试");
        }
        if (!materialListMapper.selectBillForEdit(tenantId, sourceBillNo, false).isEmpty()) {
            throw new ServiceException(400, "用料清单未完整删除");
        }
    }
}
