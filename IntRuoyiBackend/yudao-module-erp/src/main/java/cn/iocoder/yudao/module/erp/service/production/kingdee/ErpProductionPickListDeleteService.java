package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpProductionPickListDeleteReferenceMapper;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class ErpProductionPickListDeleteService {
    @Resource private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Resource private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;

    @Resource private ErpProductionPickListDeleteReferenceMapper references;

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        if (id == null || id <= 0) throw invalidParamException("领料单编号无效");
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var itemIds = new TreeSet<>(references.selectItemIds(tenantId, id));
        var orderNumbers = new TreeSet<>(references.selectOrderNumbers(tenantId, id));
        // 正式绑定及完工先锁活跃订单，后锁工单，最后读取ERP来源。保持同一顺序。
        var workOrderIds = new TreeSet<Long>();
        for (var number : orderNumbers) workOrderIds.addAll(references.selectWorkOrderIds(tenantId, number));
        var activeOrderIds = new TreeSet<Long>();
        for (var workOrderId : workOrderIds) activeOrderIds.addAll(references.selectActiveOrderIds(tenantId, workOrderId));
        for (var activeOrderId : activeOrderIds) {
            if (references.lockActiveOrder(tenantId, activeOrderId) == null) {
                throw invalidParamException("领料单关联活跃订单已变更，请刷新后重试");
            }
        }
        for (var workOrderId : workOrderIds) {
            if (references.lockWorkOrder(tenantId, workOrderId) == null) {
                throw invalidParamException("领料单关联工单已变更，请刷新后重试");
            }
        }
        var header = productionPickListMapper.selectOne(new LambdaQueryWrapper<ErpKingdeeProductionPickListDO>()
                .eq(ErpKingdeeProductionPickListDO::getId, id)
                .eq(ErpKingdeeProductionPickListDO::getTenantId, tenantId).last("FOR UPDATE"));
        if (header == null || !Objects.equals(tenantId, header.getTenantId())) {
            throw invalidParamException("领料单不存在或无权访问");
        }
        var items = productionPickListItemMapper.selectList(new LambdaQueryWrapper<ErpKingdeeProductionPickListItemDO>()
                .eq(ErpKingdeeProductionPickListItemDO::getProductionPickListId, id)
                .eq(ErpKingdeeProductionPickListItemDO::getTenantId, tenantId)
                .orderByAsc(ErpKingdeeProductionPickListItemDO::getId).last("FOR UPDATE"));
        if (items.stream().anyMatch(item -> !Objects.equals(tenantId, item.getTenantId())
                || !Objects.equals(id, item.getProductionPickListId()))) throw invalidParamException("领料明细归属不一致");
        var lockedItemIds = items.stream().map(ErpKingdeeProductionPickListItemDO::getId)
                .collect(Collectors.toCollection(TreeSet::new));
        if (!itemIds.equals(lockedItemIds)) throw invalidParamException("领料单明细已变更，请刷新后重试");
        var lockedNumbers = items.stream().map(ErpKingdeeProductionPickListItemDO::getProductionOrderNo)
                .filter(number -> number != null && !number.isBlank()).collect(Collectors.toCollection(TreeSet::new));
        if (!orderNumbers.equals(lockedNumbers)) throw invalidParamException("领料单生产订单关联已变更，请刷新后重试");
        if (references.lockBindingReference(tenantId, id) != null
                || references.lockBindingItemReference(tenantId, id) != null
                || references.lockBatchOriginReference(tenantId, id) != null) {
            throw invalidParamException("领料单已被活跃订单领料绑定或批记录引用，不能删除");
        }
        // 唯一索引包含 deleted。用每行 ID 区分历史版本，避免同号重建后再次删除冲突。
        // 保留业务单号、来源 FID、分录 ID 和修改历史，历史表头的表单标识追加版本。
        int deletedItems = productionPickListItemMapper.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionPickListItemDO>()
                .eq(ErpKingdeeProductionPickListItemDO::getProductionPickListId, id)
                .eq(ErpKingdeeProductionPickListItemDO::getTenantId, tenantId)
                .setSql("source_line_key = CONCAT('DELETED:', id)")
                .set(ErpKingdeeProductionPickListItemDO::getDeleted, true));
        if (deletedItems != items.size()) throw new IllegalStateException("领料明细删除数量不一致");
        if (productionPickListMapper.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionPickListDO>()
                .eq(ErpKingdeeProductionPickListDO::getId, id)
                .eq(ErpKingdeeProductionPickListDO::getTenantId, tenantId)
                .setSql("source_form_id = CONCAT(source_form_id, ':D:', id)")
                .set(ErpKingdeeProductionPickListDO::getDeleted, true)) != 1) {
            throw new IllegalStateException("领料单删除失败");
        }
    }
}
