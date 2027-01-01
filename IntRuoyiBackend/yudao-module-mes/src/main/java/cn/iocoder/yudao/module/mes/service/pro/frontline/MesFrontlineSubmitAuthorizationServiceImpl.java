package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_SIGNATURE_EMPLOYEE_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_TEMPLATE_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_EXECUTION_STATE_BLOCKED;

@Service
public class MesFrontlineSubmitAuthorizationServiceImpl implements MesFrontlineSubmitAuthorizationService {
    @jakarta.annotation.Resource private MesInternalReportingSettingService internalReporting;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess packagingAccess;


    private final MesFrontlineDeviceAccountContextService contextService;
    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesFrontlineSessionSnapshotService sessionSnapshotService;
    private final MesReportAllocationReleaseStateService releaseStateService;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper workOrderMapper;
    @jakarta.annotation.Resource
    private MesFrontlineSequenceGuard sequenceGuard;

    @Override
    public void authorizeNewSubmission(Long employeeId, String identityDomain) {
        requireValue(employeeId, "employeeId");
        // The controller authorizes the login operator; the selected employee is validated
        // through the team snapshot, formal identity and their own electronic signature.
        if (!Set.of("SYSTEM_USER", "MES_EMPLOYEE_PROFILE").contains(identityDomain == null ? "" : identityDomain)) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "signatureIdentityDomain");
        }
    }

    public MesFrontlineSubmitAuthorizationServiceImpl(MesFrontlineDeviceAccountContextService contextService,
                                                      MesProcessPoolActiveOrderMapper activeOrderMapper,
                                                      MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
                                                      MesFrontlineSessionSnapshotService sessionSnapshotService,
                                                      MesReportAllocationReleaseStateService releaseStateService) {
        this.contextService = contextService;
        this.activeOrderMapper = activeOrderMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.sessionSnapshotService = sessionSnapshotService;
        this.releaseStateService = releaseStateService;
    }

    @Override
    public void authorizeActiveOrder(Long loginUserId, Long activeOrderId, Long workOrderId, Long routeId,
                                     Long routeProcessId, Long processId, MesFrontlineProductionSubmitContext session) {
        requireValue(activeOrderId, "activeOrderId");
        requireValue(workOrderId, "workOrderId");
        requireValue(routeId, "routeId");
        requireValue(routeProcessId, "routeProcessId");
        requireValue(processId, "processId");
        Long leaderUserId = contextService.resolveResponsibleLeaderUserId(loginUserId);
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || !"ACTIVE".equals(activeOrder.getActiveStatus())
                || !(Objects.equals(leaderUserId, activeOrder.getLeaderUserId()) || packagingAccess.canAccess(leaderUserId, activeOrder))
                || !Objects.equals(workOrderId, activeOrder.getWorkOrderId())
                || !Objects.equals(routeId, activeOrder.getRouteId())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "activeOrder");
        }
        assertActiveOrderOpenForProduction(activeOrder);
        var order = workOrderMapper.selectByIdForUpdate(workOrderId);
        MesFrontlineExecutionStateGuard.requireExecutableWorkOrder(order, activeOrder.getTenantId());
        var snapshot = requireFrozenActiveOrderProcess(activeOrder, routeProcessId, processId);
        // 组长更新后，未刷新的旧页面不能再按旧工艺签署报工。
        boolean mapped = (hasPieceMapping(snapshot.getProductionConfigSnapshotJson())
                || (session != null && hasPieceMapping(session.productionConfigSnapshotJson())))
                && internalReporting.isEnabled();
        if ((snapshot.getPublishedRouteProcessId() != null || mapped) && (session == null
                || !Objects.equals(snapshot.getId(), session.activeOrderProcessSnapshotId())
                || StrUtil.isBlank(snapshot.getProductionConfigSnapshotSha256())
                || !Objects.equals(snapshot.getProductionConfigSnapshotSha256(), session.productionConfigSnapshotSha256()))) {
            throw exception(PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID, "订单工艺已更新，请刷新后重新报工");
        }
        sequenceGuard.requireAllowed(activeOrder, routeProcessId);
    }

    private static boolean hasPieceMapping(String json) {
        if (json == null || !json.contains("internalProcessMapping")) return false;
        var mapping = com.alibaba.fastjson.JSON.parseObject(json).getJSONObject("internalProcessMapping");
        return mapping != null && "PIECE".equals(mapping.getString("mode"));
    }

    private void assertActiveOrderOpenForProduction(MesProcessPoolActiveOrderDO activeOrder) {
        MesFrontlineExecutionStateGuard.requireOpenActiveOrder(activeOrder);
        if (releaseStateService.isReleaseApplicationLockedForUpdate(activeOrder.getId())) {
            throw exception(PRO_FRONTLINE_EXECUTION_STATE_BLOCKED,
                    "放行申请已锁定，不能继续报工或检验");
        }
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO requireFrozenActiveOrderProcess(MesProcessPoolActiveOrderDO activeOrder,
                                                 Long routeProcessId,
                                                 Long processId) {
        if (activeOrder.getRouteVersionId() == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "activeOrder.routeVersionId");
        }
        MesProcessPoolActiveOrderProcessSnapshotDO snapshot =
                processSnapshotMapper.selectByActiveOrderAndProcess(activeOrder.getId(), routeProcessId, processId);
        if (snapshot == null
                || !Objects.equals(activeOrder.getId(), snapshot.getActiveOrderId())
                || !Objects.equals(activeOrder.getWorkOrderId(), snapshot.getWorkOrderId())
                || !Objects.equals(activeOrder.getRouteId(), snapshot.getRouteId())
                || !Objects.equals(activeOrder.getRouteVersionId(), snapshot.getRouteVersionId())
                || !Objects.equals(routeProcessId, snapshot.getRouteProcessId())
                || !Objects.equals(processId, snapshot.getProcessId())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "activeOrderProcessSnapshot");
        }
        return snapshot;
    }

    @Override
    public MesFrontlineSubmitIdentityTrace authorize(MesFrontlineSubmitIdentityCommand command) {
        requireCommand(command);
        if (!Objects.equals(command.actualEmployeeId(), command.signatureEmployeeId())) {
            throw exception(PRO_FRONTLINE_SIGNATURE_EMPLOYEE_MISMATCH,
                    command.actualEmployeeId(), command.signatureEmployeeId());
        }
        MesFrontlineSessionSnapshot snapshot = sessionSnapshotService.require(command.frontlineSessionSnapshotId(),
                command.frontlineSessionSnapshotHash(), command.loginUserId());
        MesFrontlineSessionSnapshotContent content = snapshot.content();
        if (!Objects.equals(command.routeId(), content.routeId())
                || !Objects.equals(command.routeProcessId(), content.routeProcessId())
                || !Objects.equals(command.processId(), content.processId())
                || !Objects.equals(command.workstationId(), content.workstationId())) {
            throw exception(PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID, "process context");
        }
        MesFrontlineEmployeeSwitchResult employeeSnapshot = requireEmployeeSnapshot(
                content.employeeSwitchSnapshots(), command.actualEmployeeId(), command.signatureIdentityDomain());
        MesFrontlineTemplateDescriptor template = employeeSnapshot.template();
        if (!Objects.equals(command.templateNo(), template.templateNo())) {
            throw exception(PRO_FRONTLINE_TEMPLATE_MISMATCH, command.templateNo());
        }
        if (command.deviceId() != null && content.devices().stream()
                .noneMatch(device -> Objects.equals(device.deviceId(), command.deviceId()))) {
            throw exception(PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID, "deviceId=" + command.deviceId());
        }
        return new MesFrontlineSubmitIdentityTrace(command.loginUserId(), command.actualEmployeeId(),
                command.signatureEmployeeId(), command.deviceId(), command.workstationId(), content.routeId(),
                content.routeProcessId(), content.processId(), command.templateNo(), snapshot.snapshotId(),
                snapshot.snapshotHash(), snapshot);
    }

    private static MesFrontlineEmployeeSwitchResult requireEmployeeSnapshot(
            List<MesFrontlineEmployeeSwitchResult> employeeSnapshots, Long actualEmployeeId, String identityDomain) {
        if (employeeSnapshots == null) {
            throw exception(PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID, "employee snapshots");
        }
        return employeeSnapshots.stream()
                .filter(item -> item != null && Objects.equals(item.actualEmployeeId(), actualEmployeeId)
                        && Objects.equals(item.identityDomain(), identityDomain))
                .findFirst()
                .orElseThrow(() -> exception(PRO_FRONTLINE_SESSION_SNAPSHOT_INVALID,
                        "actualEmployeeId=" + actualEmployeeId));
    }

    private static void requireCommand(MesFrontlineSubmitIdentityCommand command) {
        if (command == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "submitIdentityCommand");
        }
        if (!Set.of("SYSTEM_USER", "MES_EMPLOYEE_PROFILE").contains(command.signatureIdentityDomain() == null ? "" : command.signatureIdentityDomain())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "signatureIdentityDomain");
        }
        requireValue(command.loginUserId(), "loginUserId");
        requireValue(command.actualEmployeeId(), "actualEmployeeId");
        requireValue(command.signatureEmployeeId(), "signatureEmployeeId");
        requireValue(command.workstationId(), "workstationId");
        requireValue(command.routeId(), "routeId");
        requireValue(command.routeProcessId(), "routeProcessId");
        requireValue(command.processId(), "processId");
        if (StrUtil.isBlank(command.templateNo())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "templateNo");
        }
        if (StrUtil.isBlank(command.frontlineSessionSnapshotId())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "frontlineSessionSnapshotId");
        }
        if (StrUtil.isBlank(command.frontlineSessionSnapshotHash())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "frontlineSessionSnapshotHash");
        }
    }

    private static void requireValue(Object value, String fieldName) {
        if (value == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, fieldName);
        }
    }

}
