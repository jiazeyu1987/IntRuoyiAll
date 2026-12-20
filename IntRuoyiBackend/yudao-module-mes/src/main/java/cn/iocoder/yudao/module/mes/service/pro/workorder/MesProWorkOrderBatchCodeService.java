package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSupplementBatchCodeReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class MesProWorkOrderBatchCodeService {
    private static final Set<Integer> SUPPLEMENT_STATUSES = Set.of(MesProWorkOrderStatusEnum.PREPARE.getStatus(),
            MesProWorkOrderStatusEnum.CONFIRMED.getStatus(), MesProWorkOrderStatusEnum.FINISHED.getStatus());

    private final MesProWorkOrderMapper orders;
    private final MesProcessPoolActiveOrderMapper activeOrders;
    private final MesProcessPoolActiveOrderCompletionReceiptMapper receipts;
    private final MesReportAllocationReleaseStateService releaseState;
    private final GxpAuditService ledger;
    private final MesProEdhrOperationAuditService audit;

    private static boolean localActor(LoginUser actor, Long tenantId) {
        return !TenantContextHolder.isIgnore() && actor != null && actor.getId() != null && actor.getId() > 0
                && tenantId.equals(actor.getTenantId());
    }

    public boolean isCandidate(MesProWorkOrderDO order) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return localActor(SecurityFrameworkUtils.getLoginUser(), tenantId) && tenantId.equals(order.getTenantId())
                && StrUtil.isBlank(order.getBatchCode()) && openForSupplement(order);
    }

    private static boolean openForSupplement(MesProWorkOrderDO order) {
        // ERP 已完成不等于 eDHR 已完工或放行，正式回执和各周期在提交时锁定核对。
        return order.getStatus() != null && SUPPLEMENT_STATUSES.contains(order.getStatus())
                && !Boolean.TRUE.equals(order.getTemporaryFrozen()) && order.getCancelDate() == null
                && order.getReleaseDecisionId() == null && order.getReleasedAt() == null && order.getReleasedBy() == null;
    }

    @Transactional(rollbackFor = Exception.class)
    public void supplement(MesProWorkOrderSupplementBatchCodeReqVO request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        LoginUser actor = SecurityFrameworkUtils.getLoginUser();
        if (!localActor(actor, tenantId)) throw invalidParamException("仅限本租户登录用户补录批号");
        Long id = request.id();
        if (id == null || id <= 0) throw invalidParamException("请提供有效的生产订单编号");
        String batchCode = StrUtil.trim(request.batchCode());
        if (StrUtil.isBlank(batchCode) || batchCode.length() > 64 || Set.of("-", "--", "—").contains(batchCode)
                || batchCode.chars().anyMatch(Character::isISOControl)) {
            throw invalidParamException("请按原始凭证填写 1 至 64 个字符的正式生产批号，不能填写占位符或控制字符");
        }

        // 与 ERP 同步、班长完工共用锁顺序。不能只看当前周期，历史完工回执也固定了批号。
        ledger.acquireLedgerLock();
        var cycles = activeOrders.selectAllByWorkOrderIdForUpdate(id);
        var order = orders.selectByIdForUpdate(id);
        if (order == null || !tenantId.equals(order.getTenantId())) throw invalidParamException("生产订单不存在");
        if (StrUtil.isNotBlank(order.getBatchCode())) throw invalidParamException("生产订单已有批号，不能覆盖，请刷新列表");
        if (!openForSupplement(order)) throw invalidParamException("生产订单已冻结、取消、放行或状态无效，不能补录批号");
        if (cycles.stream().anyMatch(c -> c.getReleaseDecisionId() != null || c.getReleasedAt() != null
                || c.getReleasedBy() != null || "COMPLETED".equals(c.getBusinessStatus())
                || "RELEASED".equals(c.getBusinessStatus()))
                || receipts.selectFirstByWorkOrderIdForUpdate(id) != null
                || !releaseState.findReleaseApplicationLockedActiveOrderIdsForUpdate(
                        cycles.stream().map(MesProcessPoolActiveOrderDO::getId).toList()).isEmpty()) {
            throw invalidParamException("生产订单已完工或已进入放行流程，不能补录批号");
        }
        if (orders.supplementBatchCode(order, batchCode) != 1) {
            throw invalidParamException("生产订单已放行或批号已变化，未补录，请刷新列表");
        }
        var details = JsonNodeFactory.instance.objectNode()
                .put("tenantId", tenantId.toString()).put("workOrderId", id.toString()).put("workOrderCode", order.getCode())
                .put("actorUserId", actor.getId().toString()).put("source", "MANUAL")
                .put("previousBatchCode", order.getBatchCode()).put("batchCode", batchCode);
        var event = audit.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId(UUID.randomUUID().toString()).setObjectType("WORK_ORDER").setObjectId(id.toString())
                .setOperationType("SUPPLEMENT_BATCH_CODE").setActionName("补录正式生产批号")
                .setActorUserId(actor.getId()).setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode("mes:pro-work-order:update").setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS").setMetadataJson(details.toString()));
        if (event == null || event.getId() == null) throw new IllegalStateException("补录生产批号审计未写入");
    }
}
