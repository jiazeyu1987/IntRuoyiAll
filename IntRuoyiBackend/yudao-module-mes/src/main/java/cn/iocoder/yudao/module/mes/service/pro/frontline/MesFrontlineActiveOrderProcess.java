package cn.iocoder.yudao.module.mes.service.pro.frontline;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record MesFrontlineActiveOrderProcess(Long activeOrderId,
                                             Long routeId,
                                             Long routeVersionId,
                                             String routeCode,
                                             String routeName,
                                             Long routeProcessId,
                                             Long processId,
                                             String processCode,
                                             String processName,
                                             Integer sort,
                                             Long workstationId,
                                             String workstationCode,
                                             String workstationName,
                                             BigDecimal lossCoefficient,
                                             BigDecimal targetQuantity,
                                             BigDecimal submittedQuantity,
                                             BigDecimal totalLossQuantity,
                                             Boolean checkFlag,
                                             Map<Long, BigDecimal> outputSubmittedQuantities,
                                             Map<Long, BigDecimal> lastOutputQuantities,
                                             BigDecimal lastSubmittedQuantity,
                                             boolean reportAnyOutput,
                                             Long publishedNodeId) {

    public MesFrontlineActiveOrderProcess(Long activeOrderId,
                                          Long routeId,
                                          Long routeVersionId,
                                          String routeCode,
                                          String routeName,
                                          Long routeProcessId,
                                          Long processId,
                                          String processCode,
                                          String processName,
                                          Integer sort,
                                          Long workstationId,
                                          String workstationCode,
                                          String workstationName,
                                          BigDecimal lossCoefficient,
                                          BigDecimal targetQuantity) {
        this(activeOrderId, routeId, routeVersionId, routeCode, routeName, routeProcessId, processId, processCode,
                processName, sort, workstationId, workstationCode, workstationName, lossCoefficient,
                targetQuantity, BigDecimal.ZERO, BigDecimal.ZERO, Boolean.FALSE, Map.of(), Map.of(), null, false, routeProcessId);
    }

    public MesFrontlineActiveOrderProcess(Long activeOrderId,
                                          Long routeId,
                                          Long routeVersionId,
                                          String routeCode,
                                          String routeName,
                                          Long routeProcessId,
                                          Long processId,
                                          String processCode,
                                          String processName,
                                          Integer sort,
                                          Long workstationId,
                                          String workstationCode,
                                          String workstationName,
                                          BigDecimal lossCoefficient,
                                          BigDecimal targetQuantity,
                                          Boolean checkFlag) {
        this(activeOrderId, routeId, routeVersionId, routeCode, routeName, routeProcessId, processId, processCode,
                processName, sort, workstationId, workstationCode, workstationName, lossCoefficient,
                targetQuantity, BigDecimal.ZERO, BigDecimal.ZERO, checkFlag, Map.of(), Map.of(), null, false, routeProcessId);
    }

    public MesFrontlineRouteProcessCandidate toRouteProcessCandidate() {
        return new MesFrontlineRouteProcessCandidate(routeId, routeCode, routeName, routeProcessId, processId,
                processCode, processName, sort, null, null, null, workstationId, workstationCode, workstationName,
                activeOrderId, null, null, null, null, null, null, null, null, List.of(), List.of(), List.of(),
                MesFrontlineRouteProcessCandidate.CONTEXT_SOURCE_ROUTE_START_PRODUCTION_LEADER, checkFlag);
    }
}
