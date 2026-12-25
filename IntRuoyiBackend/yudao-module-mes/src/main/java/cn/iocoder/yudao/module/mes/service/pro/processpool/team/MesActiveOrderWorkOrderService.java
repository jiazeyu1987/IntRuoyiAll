package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderBatchCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class MesActiveOrderWorkOrderService {
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper workOrders;
    private final MesMdItemMapper items;
    private final MesProcessPoolTeamMaintenanceAuditMapper audits;
    private final MesPackagingLeaderAccess packagingAccess;
    private final MesProWorkOrderBatchCodeService batchCodes;

    public MesProWorkOrderRespVO detail(Long actorId, Long activeOrderId) {
        var order = requireAccess(actorId, orders.selectById(activeOrderId));
        var workOrder = requireWorkOrder(workOrders.selectById(order.getWorkOrderId()));
        var result = BeanUtils.toBean(workOrder, MesProWorkOrderRespVO.class);
        result.setBatchCodeCorrectable("ACTIVE".equals(order.getBusinessStatus())
                && MesProWorkOrderBatchCodeService.openForBatchChange(workOrder));
        result.setProductSpecification(workOrder.getMaterialSpecification());
        var item = items.selectById(workOrder.getProductId());
        if (item == null) throw invalidParamException("生产订单关联的产品不存在");
        result.setProductCode(item.getCode()).setProductName(item.getName());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void fillBatchCode(Long actorId, Long activeOrderId, String batchCode) {
        if (StrUtil.isBlank(batchCode) || batchCode.trim().length() > 64) {
            throw invalidParamException("批次号不能为空且不能超过64个字符");
        }
        var order = requireAccess(actorId, orders.selectByIdForUpdate(activeOrderId));
        // Lock the work order as well: the same work order can appear in multiple active orders.
        var workOrder = requireWorkOrder(workOrders.selectByIdForUpdate(order.getWorkOrderId()));
        if (StrUtil.isNotBlank(workOrder.getBatchCode())) {
            throw invalidParamException("该订单已有批次号，请刷新查看，不允许覆盖");
        }
        String value = batchCode.trim();
        var update = new MesProWorkOrderDO();
        update.setId(workOrder.getId());
        update.setBatchCode(value);
        if (workOrders.updateById(update) != 1) throw invalidParamException("批次号保存失败");
        TeamMaintenanceAuditSupport.insertAudit(audits, order.getLeaderUserId(), actorId, "FILL_WORK_ORDER_BATCH_CODE",
                "WORK_ORDER", workOrder.getId(), "SUCCESS", "补填生产订单批次号",
                workOrder.getBatchCode(), value);
    }

    @Transactional(rollbackFor = Exception.class)
    public void correctBatchCode(Long actorId, Long activeOrderId, String expectedBatchCode, String batchCode) {
        String value = MesProWorkOrderBatchCodeService.validateBatchCode(batchCode);
        var initial = requireAccess(actorId, orders.selectById(activeOrderId));
        var locked = batchCodes.lockForBatchChange(initial.getWorkOrderId());
        // 锁定全部周期后重新核对归属，避免交接或移除后仍可保存。
        var order = requireAccess(actorId, locked.cycles().stream()
                .filter(cycle -> activeOrderId.equals(cycle.getId())).findFirst().orElse(null));
        if (!"ACTIVE".equals(order.getBusinessStatus())) {
            throw invalidParamException("仅在制订单允许修改批次号");
        }
        var workOrder = locked.order();
        String previous = workOrder.getBatchCode();
        if (StrUtil.isBlank(previous) || !previous.equals(expectedBatchCode)) {
            throw invalidParamException("批次号已变化，请重新打开生产订单详情后再修改");
        }
        if (value.equals(previous)) throw invalidParamException("新批次号与原批次号相同");
        if (workOrders.updateUnreleasedBatchCode(workOrder, value) != 1) {
            throw invalidParamException("生产订单已放行或批次号已变化，请刷新后核对");
        }
        int recorded = TeamMaintenanceAuditSupport.insertAudit(audits, order.getLeaderUserId(), actorId, "CORRECT_WORK_ORDER_BATCH_CODE",
                "WORK_ORDER", workOrder.getId(), "SUCCESS", "修改生产订单批次号", previous, value);
        if (recorded != 1) throw new IllegalStateException("批次号修改记录未写入");
    }

    private MesProcessPoolActiveOrderDO requireAccess(Long actorId, MesProcessPoolActiveOrderDO order) {
        // Match the workbench: packaging leaders may also maintain orders across teams.
        if (actorId == null || order == null
                || !(Objects.equals(actorId, order.getLeaderUserId()) || packagingAccess.canAccess(actorId, order))
                || !"ACTIVE".equals(order.getActiveStatus())) {
            throw invalidParamException("活跃订单不存在或无权操作");
        }
        return order;
    }

    private MesProWorkOrderDO requireWorkOrder(MesProWorkOrderDO order) {
        if (order == null) throw invalidParamException("生产订单不存在");
        return order;
    }
}
