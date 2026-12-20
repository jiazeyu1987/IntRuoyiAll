package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderConfirmOutputReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseDecisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditCommand;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrOperationAuditService;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class MesProWorkOrderOutputService {
    private final MesProWorkOrderMapper orders;
    private final MesProEdhrOperationAuditService audit;

    public Map<Long, String> confirmableDecisionIds(List<MesProWorkOrderDO> rows) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (!localActor(SecurityFrameworkUtils.getLoginUser(), tenantId)) return Map.of();
        Map<Long, String> result = new HashMap<>();
        confirmedReleases(rows, tenantId, false).forEach((id, decision) -> result.put(id, decision.getId().toString()));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmOutput(MesProWorkOrderConfirmOutputReqVO request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        LoginUser actor = SecurityFrameworkUtils.getLoginUser();
        if (!localActor(actor, tenantId)) throw invalidParamException("仅限本租户登录用户确认成品数量");
        if (request.id() == null || request.id() <= 0 || request.releaseDecisionId() == null || request.releaseDecisionId() <= 0) {
            throw invalidParamException("请提供有效的工单和上市放行决定编号");
        }
        if (request.quantity() == null || !request.quantity().matches("[0-9]{1,18}(\\.[0-9]{1,6})?")) {
            throw invalidParamException("成品数量必须是正十进制数，最多18位整数、6位小数");
        }
        BigDecimal quantity = new BigDecimal(request.quantity());
        if (quantity.signum() <= 0) throw invalidParamException("成品数量必须大于零");
        String evidence = StrUtil.trim(request.evidence());
        if (StrUtil.isBlank(evidence) || evidence.codePointCount(0, evidence.length()) > 300) {
            throw invalidParamException("请填写1至300字的凭证编号或核实依据");
        }

        MesProWorkOrderDO order = orders.selectByIdForUpdate(request.id());
        if (order == null || !request.releaseDecisionId().equals(order.getReleaseDecisionId())) {
            throw invalidParamException("工单不存在或上市放行决定已变更，请刷新后核对");
        }
        var decision = confirmedReleases(List.of(order), tenantId, true).get(order.getId());
        if (decision == null) {
            throw invalidParamException("仅可确认已完成、上市放行一致且原产量为零或未填的待核实工单");
        }
        // 只更新产量核算，不触碰放行、签名、完工时间。原原因完整保存在同一事务的审计中。
        var update = new MesProWorkOrderDO().setId(order.getId()).setQuantityProduced(quantity)
                .setOutputAccountingStatus("RECORDED").setOutputAccountingReason("人工确认");
        if (orders.updateById(update) != 1) throw new IllegalStateException("人工确认成品数量更新工单失败");
        // 历史库的数量列可能只有两位小数，写入后在提交前核对，禁止静默舍入。
        var saved = orders.selectByIdForUpdate(order.getId());
        if (saved == null || saved.getQuantityProduced() == null || quantity.compareTo(saved.getQuantityProduced()) != 0) {
            throw invalidParamException("成品数量无法按原精度保存，确认已撤销");
        }
        recordConfirmation(order, decision, actor, quantity, evidence);
    }

    private static boolean localActor(LoginUser actor, Long tenantId) {
        return !TenantContextHolder.isIgnore() && actor != null && actor.getId() != null && actor.getId() > 0
                && tenantId.equals(actor.getTenantId());
    }

    private Map<Long, MesProEdhrReleaseDecisionDO> confirmedReleases(List<MesProWorkOrderDO> rows,
                                                                   Long tenantId, boolean lockRows) {
        Map<Long, Long> candidates = new HashMap<>();
        for (var row : rows) {
            if (tenantId.equals(row.getTenantId()) && MesProWorkOrderStatusEnum.FINISHED.getStatus().equals(row.getStatus())
                    && row.getReleaseDecisionId() != null && row.getReleaseDecisionId() > 0
                    && (row.getOutputAccountingStatus() == null || "PENDING".equals(row.getOutputAccountingStatus()))
                    && (row.getQuantityProduced() == null || row.getQuantityProduced().signum() == 0)) {
                candidates.put(row.getId(), row.getReleaseDecisionId());
            }
        }
        if (candidates.isEmpty()) return Map.of();
        Map<Long, MesProEdhrReleaseDecisionDO> result = new HashMap<>();
        for (var decision : orders.selectReleasedOutputDecisions(tenantId, candidates.values(), lockRows)) {
            if (decision.getId().equals(candidates.get(decision.getWorkOrderId()))) {
                result.put(decision.getWorkOrderId(), decision);
            }
        }
        return result;
    }

    private void recordConfirmation(MesProWorkOrderDO order, MesProEdhrReleaseDecisionDO decision,
                                    LoginUser actor, BigDecimal quantity, String evidence) {
        var details = JsonNodeFactory.instance.objectNode()
                .put("tenantId", order.getTenantId().toString()).put("workOrderId", order.getId().toString())
                .put("releaseDecisionId", decision.getId().toString())
                .put("releaseTransactionId", decision.getReleaseTransactionId().toString())
                .put("actorUserId", actor.getId().toString()).put("source", "MANUAL")
                .put("previousStatus", order.getOutputAccountingStatus()).put("previousReason", order.getOutputAccountingReason())
                .put("previousQuantity", order.getQuantityProduced() == null ? null : order.getQuantityProduced().toPlainString())
                .put("status", "RECORDED").put("quantity", quantity.toPlainString()).put("evidence", evidence);
        var event = audit.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId(UUID.randomUUID().toString()).setObjectType("WORK_ORDER").setObjectId(order.getId().toString())
                .setBatchExecutionId(decision.getBatchExecutionId()).setOperationType("CONFIRM_OUTPUT")
                .setActionName("人工确认工单成品数量").setActorUserId(actor.getId())
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode("mes:pro-work-order:update").setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS").setMetadataJson(details.toString()));
        if (event == null || event.getId() == null) throw new IllegalStateException("人工确认成品数量审计未写入");
    }
}
