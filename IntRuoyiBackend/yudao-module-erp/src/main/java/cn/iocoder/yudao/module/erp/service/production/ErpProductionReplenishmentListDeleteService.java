package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpProductionReplenishmentListDeleteReferenceMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class ErpProductionReplenishmentListDeleteService {
    @Resource private ErpKingdeeProductionReplenishmentListMapper headers;
    @Resource private ErpKingdeeProductionReplenishmentListItemMapper items;
    @Resource private ErpProductionReplenishmentListDeleteReferenceMapper references;

    // 预读明细后可能等待活跃订单锁，获得锁后需读取刚提交的签名及完工凭据。
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void delete(Long id) {
        if (id == null || id <= 0) throw invalidParamException("缺少有效的生产补料单编号");
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        // 与签名关联及完工的既有顺序一致，先锁订单，再锁补料来源。
        var initialHeader = headers.selectOne(new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListDO>()
                .eq(ErpKingdeeProductionReplenishmentListDO::getId, id)
                .eq(ErpKingdeeProductionReplenishmentListDO::getTenantId, tenantId));
        if (initialHeader == null || !Objects.equals(tenantId, initialHeader.getTenantId())) {
            throw invalidParamException("生产补料单不存在或无权删除");
        }
        var initialLines = items.selectList(new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListItemDO>()
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId, id)
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getTenantId, tenantId)
                .orderByAsc(ErpKingdeeProductionReplenishmentListItemDO::getId));
        if (initialLines == null || initialLines.stream().anyMatch(line -> !Objects.equals(tenantId, line.getTenantId())
                || !Objects.equals(id, line.getProductionReplenishmentListId()))) {
            throw new IllegalStateException("补料明细所属单据或租户不一致");
        }
        var initialCodes = orderCodes(initialLines);
        List<Long> orderIds = initialCodes.isEmpty() ? List.of() : references.lockActiveOrders(tenantId, initialCodes);
        if (orderIds == null) throw new IllegalStateException("生产订单关联查询未返回结果");
        var header = headers.selectOne(new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListDO>()
                .eq(ErpKingdeeProductionReplenishmentListDO::getId, id)
                .eq(ErpKingdeeProductionReplenishmentListDO::getTenantId, tenantId).last("FOR UPDATE"));
        if (header == null || !Objects.equals(tenantId, header.getTenantId())) {
            throw invalidParamException("生产补料单不存在或无权删除");
        }
        var lines = items.selectList(new LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListItemDO>()
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId, id)
                .eq(ErpKingdeeProductionReplenishmentListItemDO::getTenantId, tenantId)
                .orderByAsc(ErpKingdeeProductionReplenishmentListItemDO::getId).last("FOR UPDATE"));
        if (lines == null || lines.stream().anyMatch(line -> !Objects.equals(tenantId, line.getTenantId())
                || !Objects.equals(id, line.getProductionReplenishmentListId()))) {
            throw new IllegalStateException("补料明细所属单据或租户不一致");
        }
        if (!orderCodes(lines).equals(initialCodes)
                || !lines.stream().map(ErpKingdeeProductionReplenishmentListItemDO::getId).toList().equals(
                    initialLines.stream().map(ErpKingdeeProductionReplenishmentListItemDO::getId).toList())) {
            throw invalidParamException("补料来源已变化，请刷新后重试删除");
        }
        var itemIds = lines.stream().map(ErpKingdeeProductionReplenishmentListItemDO::getId).toList();
        for (Long orderId : orderIds) {
            if ((!itemIds.isEmpty() && references.countSignedBindings(tenantId, orderId, itemIds) > 0)
                    || references.countCompletionSources(tenantId, orderId, id) > 0) {
                throw invalidParamException("生产补料单已用于签名工序关联或正式完工，不能删除");
            }
        }
        // 唯一索引包含 deleted。用每行 ID 区分历史版本，避免同号重建后再次删除冲突。
        // 保留业务单号、来源 FID、分录 ID 和修改历史，历史表头的表单标识追加版本。
        if (!lines.isEmpty()) {
            int deleted = items.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionReplenishmentListItemDO>()
                    .eq(ErpKingdeeProductionReplenishmentListItemDO::getProductionReplenishmentListId, id)
                    .eq(ErpKingdeeProductionReplenishmentListItemDO::getTenantId, tenantId)
                    .setSql("source_line_key = CONCAT('DELETED:', id)")
                    .set(ErpKingdeeProductionReplenishmentListItemDO::getDeleted, true));
            if (deleted != lines.size()) throw new IllegalStateException("生产补料明细删除数量不一致");
        }
        int deleted = headers.update(null, new LambdaUpdateWrapper<ErpKingdeeProductionReplenishmentListDO>()
                .eq(ErpKingdeeProductionReplenishmentListDO::getId, id)
                .eq(ErpKingdeeProductionReplenishmentListDO::getTenantId, tenantId)
                .setSql("source_form_id = CONCAT(source_form_id, ':D:', id)")
                .set(ErpKingdeeProductionReplenishmentListDO::getDeleted, true));
        if (deleted != 1) throw new IllegalStateException("生产补料单删除失败");
    }
    private List<String> orderCodes(List<ErpKingdeeProductionReplenishmentListItemDO> lines) {
        return lines.stream().map(ErpKingdeeProductionReplenishmentListItemDO::getProductionOrderNo)
                .filter(Objects::nonNull).filter(code -> !code.isBlank()).distinct().sorted().toList();
    }
}
