package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesWorkOrderAbnormalCloseReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesWorkOrderAbnormalSignatureAdapter.*;

@Service
@RequiredArgsConstructor
public class MesWorkOrderAbnormalCloseService {
    private final GxpAuditService ledger;
    private final AdminUserApi users;
    private final DccElectronicSignatureAuthorizationService authorization;
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProWorkOrderMapper workOrders;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private final MesProEdhrNonconformanceReviewService reviews;
    private final MesProEdhrDeviationMapper deviations;
    private final MesProcessPoolWorkOrderAbnormalMapper abnormalities;
    private final ElectronicSignatureService signatures;
    private final MesProcessPoolTeamMaintenanceAuditMapper audits;

    @Transactional(rollbackFor = Exception.class)
    public void close(Long actor, MesWorkOrderAbnormalCloseReqVO request) {
        if (actor == null || request.getCloseRemark() == null || request.getCloseRemark().isBlank()
                || request.getCloseRemark().length() > 1000 || request.getSignaturePassword() == null
                || request.getSignaturePassword().isBlank()) {
            throw new ServiceException(400, "请填写处置结论并使用本人电子签名");
        }
        Long tenant = TenantContextHolder.getRequiredTenantId();
        // 与报工复核使用相同锁序。上报、QA处置和本操作共用活跃订单行锁。
        ledger.acquireLedgerLock();
        users.lockSignatureIdentity(actor);
        if (!authorization.isElectronicSignatureEnabled(actor)) {
            throw new ServiceException(403, "未获电子签名授权");
        }
        var context = lockDisposition(tenant, actor, request.getActiveOrderId());
        var current = context.current();
        var order = context.order();
        Long workId = order.getWorkOrderId();
        if (!current.getId().equals(request.getAbnormalId())
                || !context.view().expectedVersion().equals(request.getExpectedVersion())) {
            throw new ServiceException(409, "异常或订单已变更，请重新打开处置窗口");
        }
        String remark = request.getCloseRemark().strip();
        var subject = snapshot(order, current, remark);
        var signed = signatures.sign(new ElectronicSignatureCommand(MODULE, ACTION, SUBJECT,
                subject.subjectId(), subject.subjectVersion(), request.getSignaturePassword(), remark,
                ACTION + "|" + tenant + "|" + current.getId(), null, null));
        if (signed == null || !"VALID".equals(signed.verificationStatus()) || signed.signatureId() == null
                || signed.signedAt() == null || !subject.subjectVersion().equals(signed.subjectVersion())) {
            throw new ServiceException(409, "异常处置签名未通过校验");
        }
        if (abnormalities.closeOpen(current, remark, signed.signedAt()) != 1) {
            throw new ServiceException(409, "异常状态已变更，请刷新订单");
        }
        String after = JsonUtils.toJsonString(Map.of("abnormalId", current.getId(), "workOrderId", workId,
                "reportStatus", "CLOSED", "closedAt", signed.signedAt(), "closeRemark", remark,
                "signatureId", signed.signatureId(), "closedBy", actor));
        if (audits.insert(MesProcessPoolTeamMaintenanceAuditDO.builder().leaderUserId(actor).operatorUserId(actor)
                .actionType(ACTION).targetType("ACTIVE_ORDER").targetId(order.getId()).resultStatus("SUCCESS")
                .changeSummary("签名解除工单异常 #" + current.getId()).auditTime(signed.signedAt())
                .beforeSnapshot(JsonUtils.toJsonString(current)).afterSnapshot(after).build()) != 1) {
            throw new ServiceException(409, "异常处置审计保存失败");
        }
    }

    public record Disposition(String activeOrderId, String workOrderCode, String batchCode, String abnormalId,
                              String abnormalDescription, LocalDateTime reportedAt, String expectedVersion) {}

    private record Context(MesProcessPoolActiveOrderDO order, MesProcessPoolWorkOrderAbnormalDO current,
                           Disposition view) {}

    // 列表是持久化汇总。处置只信任实时查询，旧汇总无需补字段或重建。
    @Transactional(rollbackFor = Exception.class)
    public Disposition disposition(Long actor, Long activeOrderId) {
        return lockDisposition(TenantContextHolder.getRequiredTenantId(), actor, activeOrderId).view();
    }

    private Context lockDisposition(Long tenant, Long actor, Long activeOrderId) {
        if (actor == null || activeOrderId == null || activeOrderId <= 0) {
            throw new ServiceException(400, "缺少所属组长或活跃订单编号");
        }
        var order = orders.selectByIdForUpdate(activeOrderId);
        if (order == null || !tenant.equals(order.getTenantId()) || !actor.equals(order.getLeaderUserId())
                || order.getWorkOrderId() == null || !"ACTIVE".equals(order.getActiveStatus())
                || !"ACTIVE".equals(order.getBusinessStatus()) || order.getReleaseDecisionId() != null
                || order.getReleasedAt() != null || order.getJoinedAt() == null || order.getVersion() == null
                || !activeOrderId.equals(order.getId())) {
            throw new ServiceException(409, "仅所属生产组长可处置当前在制订单异常，请刷新订单");
        }
        Long workId = order.getWorkOrderId();
        var work = workOrders.selectByIdForUpdate(workId);
        if (work == null || !workId.equals(work.getId()) || !tenant.equals(work.getTenantId())
                || Boolean.TRUE.equals(work.getTemporaryFrozen())
                || Objects.equals(work.getStatus(), MesProWorkOrderStatusEnum.CANCELED.getStatus())
                || work.getReleaseDecisionId() != null || work.getReleasedAt() != null
                || !applications.selectListByActiveOrderIdsForUpdate(List.of(order.getId())).isEmpty()) {
            throw new ServiceException(409, "工单已冻结、取消或已进入放行流程，不可解除异常");
        }
        reviews.ensureWorkOrderNotFrozen(workId, "解除工单异常");
        if (deviations.selectOne(new LambdaQueryWrapperX<MesProEdhrDeviationDO>()
                .eq(MesProEdhrDeviationDO::getTenantId, tenant)
                .eq(MesProEdhrDeviationDO::getWorkOrderId, workId)
                .ne(MesProEdhrDeviationDO::getStatus, "CLOSED").last("LIMIT 1 FOR UPDATE")) != null) {
            throw new ServiceException(409, "该工单尚有未关闭偏差，请先完成偏差处置和签署");
        }
        var current = abnormalities.selectLatestOpenForUpdate(tenant, workId);
        if (current == null || !tenant.equals(current.getTenantId()) || !workId.equals(current.getWorkOrderId())
                || current.getId() == null || current.getClosedAt() != null
                || current.getReportedAt() == null || current.getReportedAt().isBefore(order.getJoinedAt())
                || !"ACTIVE_ORDER_ABNORMAL".equals(current.getAbnormalReasonCode())
                || !(MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_REPORTED.equals(current.getReportStatus())
                || MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_PROCESSING.equals(current.getReportStatus()))) {
            throw new ServiceException(409, "异常已处理、已变更或不属于本轮次，请刷新订单");
        }
        String version = DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(
                snapshot(order, current, "").subjectVersion(), work.getCode(), work.getBatchCode())));
        return new Context(order, current, new Disposition(order.getId().toString(), work.getCode(), work.getBatchCode(),
                current.getId().toString(), current.getAbnormalDescription(), current.getReportedAt(), version));
    }
}
