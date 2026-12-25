package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.feedback.MesProFeedbackDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolQuantityFragmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamProcessDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackTypeEnum;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialBatchQueryService;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialCreateCommand;
import cn.iocoder.yudao.module.mes.service.pro.feedback.frontline.MesProFeedbackMaterialService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreateEventReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolQuantityFragmentCreateDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED;

@Service
@Validated
public class MesTeamLeaderActiveOrderSimulationService {

    private static final String ACTIVE_STATUS_ACTIVE = "ACTIVE";
    private static final String PLACEHOLDER_MATERIAL_CODE = "/";
    private static final String PQC_INSPECTION_TASK_SOURCE_TYPE = "MES_PQC_INSPECTION_TASK";
    private static final String PRODUCTION_FEEDBACK_SOURCE_TYPE = "MES_PRO_FEEDBACK";
    private static final String SIMULATION_TEMPLATE_TYPE_PRODUCTION = "SIMULATED_PRODUCTION_SUBMIT";
    private static final String SIMULATION_TEMPLATE_TYPE_PQC = "SIMULATED_PQC_INSPECTION";
    private static final String SIMULATION_SOURCE_TYPE = "MES_ACTIVE_ORDER_SIMULATION";
    private static final String SIMULATION_STAGE_STAGE1 = "STAGE1";
    private static final String INSPECTION_TYPE_PATROL = "PATROL";
    private static final String JUDGEMENT_PASS = "SUCCESS";
    private static final String DEVICE_STATUS_ENABLED = "ENABLED";
    private static final BigDecimal PERCENT_DIVISOR = BigDecimal.valueOf(100);
    private static final int PROGRESS_PERCENT_SCALE = 6;
    private static final int SIMULATED_PQC_SCRAP_QUANTITY = 1;

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProRouteVersionMapper routeVersionMapper;
    private final MesProcessPoolReportAllocationMapper reportAllocationMapper;
    private final MesProcessPoolSubmissionReviewMapper submissionReviewMapper;
    private final MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    private final MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper;
    private final MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper;
    private final MesQaInspectionRegulationMapper inspectionRegulationMapper;
    private final MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService;
    private final MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    private final MesProFeedbackMapper feedbackMapper;
    private final MesMdItemMapper itemMapper;
    private final MesProFeedbackMaterialBatchQueryService materialBatchQueryService;
    private final MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    private final MesProcessPoolTeamDeviceMapper deviceMapper;
    private final MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper;
    private final MesProRouteProcessMapper routeProcessMapper;
    private final MesProFeedbackMaterialService feedbackMaterialService;
    private final MesProcessPoolEventService processPoolEventService;
    private final MesProProcessPoolEventMapper processPoolEventMapper;
    private final MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private final MesReportAllocationCommandService reportAllocationCommandService;
    private final MesPqcProcessInspectionAggregationService pqcProcessInspectionAggregationService;
    private final MesTeamLeaderOrderProcessCompletionService orderProcessCompletionService;
    private final MesProBatchRecordExecutionSignatureService signatureService;
    private final cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    public MesTeamLeaderActiveOrderSimulationService(
            MesProcessPoolActiveOrderMapper activeOrderMapper,
            MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
            MesProRouteVersionMapper routeVersionMapper,
            MesProcessPoolReportAllocationMapper reportAllocationMapper,
            MesProcessPoolSubmissionReviewMapper submissionReviewMapper,
            MesPqcInspectionTaskMapper pqcInspectionTaskMapper,
            MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper,
            MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper,
            MesQaInspectionRegulationMapper inspectionRegulationMapper,
            MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService,
            MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper,
            MesProFeedbackMapper feedbackMapper,
            MesMdItemMapper itemMapper,
            MesProFeedbackMaterialBatchQueryService materialBatchQueryService,
            MesProcessPoolTeamProcessDeviceMapper processDeviceMapper,
            MesProcessPoolTeamDeviceMapper deviceMapper,
            MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper,
            MesProRouteProcessMapper routeProcessMapper,
            MesProFeedbackMaterialService feedbackMaterialService,
            MesProcessPoolEventService processPoolEventService,
            MesProProcessPoolEventMapper processPoolEventMapper,
            MesProProcessPoolPqcRecordMapper pqcRecordMapper,
            MesReportAllocationCommandService reportAllocationCommandService,
            MesPqcProcessInspectionAggregationService pqcProcessInspectionAggregationService,
            MesTeamLeaderOrderProcessCompletionService orderProcessCompletionService,
            MesProBatchRecordExecutionSignatureService signatureService,
            cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService) {
        this.activeOrderMapper = activeOrderMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.routeVersionMapper = routeVersionMapper;
        this.reportAllocationMapper = reportAllocationMapper;
        this.submissionReviewMapper = submissionReviewMapper;
        this.pqcInspectionTaskMapper = pqcInspectionTaskMapper;
        this.inspectionRegulationItemMapper = inspectionRegulationItemMapper;
        this.inspectionRegulationVersionMapper = inspectionRegulationVersionMapper;
        this.inspectionRegulationMapper = inspectionRegulationMapper;
        this.pqcItemEquipmentConfigService = pqcItemEquipmentConfigService;
        this.pqcPieceDetailMapper = pqcPieceDetailMapper;
        this.feedbackMapper = feedbackMapper;
        this.itemMapper = itemMapper;
        this.materialBatchQueryService = materialBatchQueryService;
        this.processDeviceMapper = processDeviceMapper;
        this.deviceMapper = deviceMapper;
        this.parameterRuleMapper = parameterRuleMapper;
        this.routeProcessMapper = routeProcessMapper;
        this.feedbackMaterialService = feedbackMaterialService;
        this.processPoolEventService = processPoolEventService;
        this.processPoolEventMapper = processPoolEventMapper;
        this.pqcRecordMapper = pqcRecordMapper;
        this.reportAllocationCommandService = reportAllocationCommandService;
        this.pqcProcessInspectionAggregationService = pqcProcessInspectionAggregationService;
        this.orderProcessCompletionService = orderProcessCompletionService;
        this.signatureService = signatureService;
        this.pqcCoverageService = pqcCoverageService;
    }

    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderActiveOrderSimulationResult simulateActiveOrderCompletion(Long leaderUserId,
                                                                                  Long activeOrderId) {
        return simulateActiveOrderCompletion(leaderUserId, activeOrderId, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderActiveOrderSimulationResult simulateActiveOrderCompletion(Long leaderUserId,
                                                                                  Long activeOrderId,
                                                                                  String simulationStage,
                                                                                  String simulationRunId) {
        requirePositive(leaderUserId, "leaderUserId");
        requirePositive(activeOrderId, "activeOrderId");
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrderForLeader(leaderUserId, activeOrderId);
        MesProRouteVersionDO routeVersion = requireRouteVersion(activeOrder);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots =
                processSnapshotMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<ProcessIdentity> snapshotIdentities = requireProgressProcessIdentities(activeOrder, snapshots);
        List<ProcessIdentity> formalIdentities = resolveFormalProgressProcessIdentities(activeOrder, routeVersion,
                snapshotIdentities);
        Set<ProcessIdentity> formalIdentitySet = new LinkedHashSet<>(formalIdentities);
        List<MesPqcInspectionTaskDO> pqcTasks =
                pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(activeOrder.getId());
        validatePqcTasksBeforeWrite(activeOrder, formalIdentitySet, pqcTasks);
        var missingCoverage = pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, pqcTasks);
        if (!missingCoverage.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单加入时生成的首次 PQC 任务不完整，无法模拟完成：" + String.join("；", missingCoverage));
        }

        ProductionSimulationSummary productionSummary =
                simulateProductionSubmissions(activeOrder, routeVersion, snapshots, leaderUserId, simulationStage,
                        simulationRunId);
        PqcSimulationSummary pqcSummary = simulatePqcSubmissions(activeOrder, formalIdentitySet, pqcTasks,
                leaderUserId, simulationStage, simulationRunId);
        ProgressSnapshot progress = calculateProgress(activeOrder, routeVersion, snapshots);
        if (progress.productionProgressPercent().compareTo(PERCENT_DIVISOR) != 0
                || progress.inspectionProgressPercent().compareTo(PERCENT_DIVISOR) != 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrderSimulation.progress");
        }
        return MesTeamLeaderActiveOrderSimulationResult.builder()
                .activeOrderId(activeOrder.getId())
                .productionSubmitCount(productionSummary.productionSubmitCount())
                .productionReviewCount(productionSummary.productionReviewCount())
                .pqcSubmitCount(pqcSummary.pqcSubmitCount())
                .pqcReviewCount(pqcSummary.pqcReviewCount())
                .productionProgressPercent(progress.productionProgressPercent())
                .inspectionProgressPercent(progress.inspectionProgressPercent())
                .build();
    }

    private MesProcessPoolActiveOrderDO requireActiveOrderForLeader(Long leaderUserId, Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null
                || !Objects.equals(leaderUserId, activeOrder.getLeaderUserId())
                || !ACTIVE_STATUS_ACTIVE.equals(activeOrder.getActiveStatus())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        requirePositive(activeOrder.getTenantId(), "activeOrder.tenantId");
        if (activeOrder.getWorkOrderId() == null || activeOrder.getRouteId() == null
                || activeOrder.getRouteVersionId() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return activeOrder;
    }

    private MesProRouteVersionDO requireRouteVersion(MesProcessPoolActiveOrderDO activeOrder) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(activeOrder.getRouteVersionId());
        if (routeVersion == null || !Objects.equals(activeOrder.getRouteId(), routeVersion.getRouteId())) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        return routeVersion;
    }

    private void validatePqcTasksBeforeWrite(MesProcessPoolActiveOrderDO activeOrder,
                                             Set<ProcessIdentity> formalIdentitySet,
                                             List<MesPqcInspectionTaskDO> pqcTasks) {
        if (pqcTasks == null || pqcTasks.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单缺少固定 PQC 任务，activeOrderId=" + activeOrder.getId());
        }
        for (MesPqcInspectionTaskDO task : pqcTasks) {
            if (task != null && "CANCELLED".equals(task.getTaskStatus())) continue;
            validatePqcTask(activeOrder, formalIdentitySet, task);
        }
    }

    private void validatePqcTask(MesProcessPoolActiveOrderDO activeOrder, Set<ProcessIdentity> formalIdentitySet,
                                 MesPqcInspectionTaskDO task) {
        if (task == null
                || !Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                || !Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())
                || !Objects.equals(activeOrder.getRouteId(), task.getRouteId())
                || !Objects.equals(activeOrder.getRouteVersionId(), task.getRouteVersionId())
                || !Objects.equals(activeOrder.getTenantId(), task.getTenantId())
                || task.getRouteProcessId() != null
                || task.getProcessId() != null
                || task.getQaProcessId() == null
                || task.getRegulationVersionId() == null
                || !MesPqcInspectionItemPlan.matchesTaskItem(task)
                || StrUtil.isBlank(task.getInspectionType())
                || StrUtil.isBlank(task.getInspectionRuleKey())
                || task.getBusinessDate() == null
                || StrUtil.isBlank(task.getShiftCode())
                || task.getRoundNo() == null
                || !(MesPqcInspectionTaskDO.TASK_STATUS_PENDING.equals(task.getTaskStatus())
                || MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                || MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus()))) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单 PQC 任务身份不完整，activeOrderId=" + activeOrder.getId());
        }
        if (!MesPqcInspectionTaskDO.TASK_STATUS_PENDING.equals(task.getTaskStatus())
                && (task.getActualInspectionQuantity() == null || task.getActualInspectionQuantity() <= 0)) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单 PQC 任务检验数量不完整，activeOrderId=" + activeOrder.getId());
        }
    }

    private ProductionSimulationSummary simulateProductionSubmissions(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProRouteVersionDO routeVersion,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            Long leaderUserId, String simulationStage, String simulationRunId) {
        Map<ProcessIdentity, BigDecimal> allocatedByProcess = aggregateAllocatedByProcess(activeOrder.getId());
        int submitCount = 0;
        int reviewCount = 0;
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            ProcessIdentity process = new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId());
            BigDecimal plannedQuantity = requireProductionTargetQuantity(activeOrder, snapshot);
            BigDecimal allocatedQuantity = allocatedByProcess.getOrDefault(process, BigDecimal.ZERO);
            BigDecimal remainingQuantity = plannedQuantity.subtract(allocatedQuantity);
            if (remainingQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            Long eventId = createProductionSubmitEvent(activeOrder, routeVersion, snapshot, remainingQuantity, leaderUserId,
                    simulationStage, simulationRunId);
            reportAllocationCommandService.createInitialAllocation(eventId, activeOrder.getId(), remainingQuantity);
            markSimulationAllocations(eventId, simulationStage, simulationRunId);
            MesProcessPoolSubmissionReviewDO review = insertApprovedReview(eventId, MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT, leaderUserId,
                    MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PRODUCTION, "模拟生产组长复核",
                    simulationStage, simulationRunId);
            List<MesProcessPoolReportAllocationDO> confirmedAllocations = linkAllocationsToReview(eventId, review);
            orderProcessCompletionService.reconcileAffectedAllocations(simulatedProductionEvent(
                    eventId, activeOrder, snapshot, leaderUserId), confirmedAllocations);
            submitCount++;
            reviewCount++;
        }
        return new ProductionSimulationSummary(submitCount, reviewCount);
    }

    private MesProProcessPoolEventDO simulatedProductionEvent(Long eventId,
                                                              MesProcessPoolActiveOrderDO activeOrder,
                                                              MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                              Long leaderUserId) {
        MesProProcessPoolEventDO event = MesProProcessPoolEventDO.builder()
                .id(eventId)
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .workOrderId(activeOrder.getWorkOrderId())
                .routeId(activeOrder.getRouteId())
                .routeProcessId(snapshot.getRouteProcessId())
                .processId(snapshot.getProcessId())
                .actualEmployeeId(leaderUserId)
                .build();
        event.setTenantId(activeOrder.getTenantId());
        return event;
    }

    private Long createProductionSubmitEvent(MesProcessPoolActiveOrderDO activeOrder,
                                             MesProRouteVersionDO routeVersion,
                                             MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                             BigDecimal quantity,
                                             Long leaderUserId, String simulationStage,
                                             String simulationRunId) {
        LocalDateTime now = LocalDateTime.now();
        String idempotencyKey = "SIM-AO-PROD-" + activeOrder.getId() + "-" + snapshot.getRouteProcessId()
                + "-" + snapshot.getProcessId();
        SimulationDevice defaultDevice = resolveDefaultSimulationDevice(leaderUserId, snapshot.getProcessId());
        Long workstationId = requireFormalWorkstation(activeOrder, snapshot);
        List<Map<String, Object>> deviceParameterReadings =
                resolveSimulationDeviceParameterReadings(snapshot, leaderUserId, defaultDevice);
        Map<String, Object> payload = buildSimulationMaterialPayload(activeOrder, snapshot, quantity,
                defaultDevice, deviceParameterReadings, "STAGE1".equals(simulationStage));
        payload.put("simulated", true);
        payload.put("activeOrderId", activeOrder.getId());
        payload.put("routeProcessId", snapshot.getRouteProcessId());
        payload.put("processId", snapshot.getProcessId());
        requirePositive(snapshot.getId(), "activeOrderProcessSnapshotId");
        payload.put("activeOrderProcess", Map.of(
                "activeOrderId", activeOrder.getId(),
                "activeOrderProcessSnapshotId", snapshot.getId(),
                "routeProcessId", snapshot.getRouteProcessId(),
                "processId", snapshot.getProcessId()));
        payload.put("hasActualLoss", false);
        payload.put("zeroLossConfirmed", true);
        payload.put("lossDecision", "NO_LOSS");
        payload.put("outputQuantity", quantity);
        payload.put("lossQuantity", BigDecimal.ZERO);
        payload.put("lossDetails", List.of());
        payload.put("source", "active-order-simulate-completion");
        putSimulationMetadata(payload, simulationStage, simulationRunId);
        if (simulationRunId != null && !simulationRunId.isBlank()) {
            idempotencyKey = idempotencyKey + "-" + simulationRunId;
        }
        Long feedbackId = createZeroLossProductionFeedback(activeOrder, snapshot, quantity, leaderUserId, now,
                simulationStage, simulationRunId);
        createSimulationOutputMaterialFacts(activeOrder, snapshot, feedbackId, quantity, defaultDevice,
                deviceParameterReadings);
        Long signatureId = recordStage1SimulationSignature(leaderUserId,
                MesProBatchRecordExecutionSignatureService.ACTION_PRODUCTION_SUBMIT, activeOrder.getId(),
                simulationStage, simulationRunId);
        return processPoolEventService.createEvent(MesProcessPoolCreateEventReqDTO.builder()
                .eventType(MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT)
                .eventIdempotencyKey(idempotencyKey)
                .workOrderId(activeOrder.getWorkOrderId())
                .routeId(activeOrder.getRouteId())
                .routeProcessId(snapshot.getRouteProcessId())
                .processId(snapshot.getProcessId())
                .actualEmployeeId(leaderUserId)
                .deviceAccountId(leaderUserId)
                .deviceId(defaultDevice == null ? null : defaultDevice.deviceId())
                .workstationId(workstationId)
                .templateType(SIMULATION_TEMPLATE_TYPE_PRODUCTION)
                .feedbackSourceType(PRODUCTION_FEEDBACK_SOURCE_TYPE)
                .feedbackSourceId(feedbackId)
                .rawPayload(JsonUtils.toJsonString(payload))
                .clientSubmitTime(now)
                .signatureId(signatureId)
                .signatureUserId(leaderUserId)
                .signatureSnapshot(buildStage1SimulationSignatureSnapshot(signatureId, leaderUserId,
                        MesProBatchRecordExecutionSignatureService.ACTION_PRODUCTION_SUBMIT, activeOrder.getId(),
                        now, simulationStage, simulationRunId))
                .simulated(simulationStage != null && !simulationStage.isBlank())
                .simulationStage(simulationStage)
                .simulationRunId(simulationRunId)
                .quantityFragments(List.of(MesProcessPoolQuantityFragmentCreateDTO.builder()
                        .sourceQuantityType(MesProProcessPoolQuantityFragmentDO.SOURCE_QUANTITY_TYPE_OUTPUT)
                        .totalQuantity(quantity)
                        .rawPayload(JsonUtils.toJsonString(payload))
                        .simulated(simulationStage != null && !simulationStage.isBlank())
                        .simulationStage(simulationStage)
                        .simulationRunId(simulationRunId)
                        .build()))
                .build());
    }

    private Map<String, Object> buildSimulationMaterialPayload(MesProcessPoolActiveOrderDO activeOrder,
                                                                MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                                BigDecimal outputQuantity,
                                                                SimulationDevice defaultDevice,
                                                                List<Map<String, Object>> deviceParameterReadings,
                                                                boolean progressOnly) {
        JSONObject processConfig = requireFrozenProductionConfig(activeOrder, snapshot);
        MesRouteMaterialGroups.validateSnapshot(processConfig, snapshot);
        List<Long> inputMaterialIds = parseMaterialIds(processConfig, "inputMaterialIds");
        List<Long> outputMaterialIds = parseMaterialIds(processConfig, "outputMaterialIds");
        Map<Long, BigDecimal> outputFactors = requireOutputMaterialFactors(activeOrder, processConfig,
                outputMaterialIds);
        BigDecimal orderQuantity = requireOrderQuantity(activeOrder, snapshot);
        Map<Long, MesMdItemDO> materialsById = requireMaterialMasters(inputMaterialIds, outputMaterialIds);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceParameterReadings", deviceParameterReadings);
        payload.put("clearanceConfirmations", simulationClearanceConfirmations());
        payload.put("inputMaterialDetails", inputMaterialIds.stream()
                .map(materialId -> inputMaterialDetail(materialsById.get(materialId), activeOrder.getWorkOrderId(), progressOnly))
                .toList());
        payload.put("materialDetails", outputMaterialIds.stream()
                .map(materialId -> outputMaterialDetail(materialsById.get(materialId),
                        orderQuantity.multiply(outputFactors.get(materialId)),
                        defaultDevice, deviceParameterReadings))
                .toList());
        return payload;
    }

    private Long requireFormalWorkstation(MesProcessPoolActiveOrderDO activeOrder,
                                          MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        MesProRouteProcessDO routeProcess = routeProcessMapper.selectByIdIgnoreDeleted(snapshot.getRouteProcessId());
        if (routeProcess == null || !Objects.equals(activeOrder.getRouteId(), routeProcess.getRouteId())
                || !Objects.equals(snapshot.getProcessId(), routeProcess.getProcessId())
                || routeProcess.getWorkstationId() == null || routeProcess.getWorkstationId() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeProcess.workstationId");
        }
        return routeProcess.getWorkstationId();
    }

    private void createSimulationOutputMaterialFacts(MesProcessPoolActiveOrderDO activeOrder,
                                                     MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                     Long feedbackId, BigDecimal outputQuantity,
                                                     SimulationDevice defaultDevice,
                                                     List<Map<String, Object>> deviceParameterReadings) {
        JSONObject processConfig = requireFrozenProductionConfig(activeOrder, snapshot);
        MesRouteMaterialGroups.validateSnapshot(processConfig, snapshot);
        List<Long> outputMaterialIds = parseMaterialIds(processConfig, "outputMaterialIds");
        if (outputMaterialIds.isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> outputFactors = requireOutputMaterialFactors(activeOrder, processConfig,
                outputMaterialIds);
        BigDecimal orderQuantity = requireOrderQuantity(activeOrder, snapshot);
        Map<Long, MesMdItemDO> materials = requireMaterialMasters(List.of(), outputMaterialIds);
        List<MesProFeedbackMaterialCreateCommand.Entry> entries = outputMaterialIds.stream()
                .map(materialId -> toSimulationMaterialEntry(materials.get(materialId),
                        orderQuantity.multiply(outputFactors.get(materialId)), defaultDevice,
                        deviceParameterReadings))
                .toList();
        feedbackMaterialService.createMaterials(new MesProFeedbackMaterialCreateCommand(feedbackId,
                activeOrder.getId(), activeOrder.getWorkOrderId(), activeOrder.getRouteId(),
                activeOrder.getRouteVersionId(), snapshot.getRouteProcessId(), snapshot.getProcessId(), entries));
    }

    private JSONObject requireFrozenProductionConfig(MesProcessPoolActiveOrderDO activeOrder,
                                                      MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        try {
            JSONObject config = JSON.parseObject(snapshot.getProductionConfigSnapshotJson());
            if (config == null || !Objects.equals(config.getLong("routeProcessId"), snapshot.getRouteProcessId())
                    || !Objects.equals(config.getLong("processId"), snapshot.getProcessId())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "productionConfigSnapshot");
            }
            return config;
        } catch (RuntimeException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "activeOrderId=" + activeOrder.getId() + ", productionConfigSnapshot");
        }
    }

    private Map<Long, BigDecimal> requireOutputMaterialFactors(MesProcessPoolActiveOrderDO activeOrder,
                                                               JSONObject config,
                                                               List<Long> outputMaterialIds) {
        JSONObject rawFactors = config.getJSONObject("outputMaterialQuantityFactors");
        if (rawFactors == null && outputMaterialIds.isEmpty()) return Map.of();
        if (rawFactors == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "activeOrderId=" + activeOrder.getId() + ", outputMaterialQuantityFactors");
        }
        Set<String> expected = outputMaterialIds.stream().map(String::valueOf)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (!rawFactors.keySet().equals(expected)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "activeOrderId=" + activeOrder.getId() + ", outputMaterialQuantityFactorScope");
        }
        Map<Long, BigDecimal> factors = new LinkedHashMap<>();
        for (Long materialId : outputMaterialIds) {
            BigDecimal factor = rawFactors.getBigDecimal(String.valueOf(materialId));
            if (factor == null || factor.signum() <= 0) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                        "activeOrderId=" + activeOrder.getId() + ", outputMaterialQuantityFactor");
            }
            factors.put(materialId, factor);
        }
        return factors;
    }

    private BigDecimal requireOrderQuantity(MesProcessPoolActiveOrderDO activeOrder,
                                            MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        BigDecimal quantity = snapshot.getErpFixedQuantitySnapshot();
        if (quantity == null || quantity.signum() <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "activeOrderId=" + activeOrder.getId() + ", erpFixedQuantitySnapshot");
        }
        return quantity;
    }

    private MesProFeedbackMaterialCreateCommand.Entry toSimulationMaterialEntry(MesMdItemDO material,
                                                                                  BigDecimal outputQuantity,
                                                                                  SimulationDevice defaultDevice,
                                                                                  List<Map<String, Object>> deviceParameterReadings) {
        return new MesProFeedbackMaterialCreateCommand.Entry(material.getId(), material.getCode(), material.getName(),
                material.getSpecification(), null, outputQuantity, BigDecimal.ZERO,
                JsonUtils.toJsonString(deviceParameterReadings),
                defaultDevice == null ? null : JsonUtils.toJsonString(selectedDevicePayload(defaultDevice)),
                JsonUtils.toJsonString(deviceParameterReadings));
    }

    private SimulationDevice resolveDefaultSimulationDevice(Long leaderUserId, Long processId) {
        List<MesProcessPoolTeamProcessDeviceDO> bindings = processDeviceMapper.selectList(
                new LambdaQueryWrapperX<MesProcessPoolTeamProcessDeviceDO>()
                        .eq(MesProcessPoolTeamProcessDeviceDO::getLeaderUserId, leaderUserId)
                        .eq(MesProcessPoolTeamProcessDeviceDO::getProcessId, processId)
                        .eq(MesProcessPoolTeamProcessDeviceDO::getEnabled, Boolean.TRUE)
                        .orderByAsc(MesProcessPoolTeamProcessDeviceDO::getId));
        if (bindings == null || bindings.isEmpty()) {
            return null;
        }
        return bindings.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(MesProcessPoolTeamProcessDeviceDO::getId,
                        Comparator.nullsLast(Long::compareTo)))
                .map(binding -> deviceMapper.selectById(binding.getDeviceId()))
                .filter(device -> device != null
                        && Objects.equals(leaderUserId, device.getLeaderUserId())
                        && Boolean.TRUE.equals(device.getEnabled())
                        && DEVICE_STATUS_ENABLED.equals(device.getDeviceStatus())
                        && StrUtil.isNotBlank(device.getDeviceCode())
                        && StrUtil.isNotBlank(device.getDeviceName()))
                .findFirst()
                .map(device -> new SimulationDevice(device.getId(), device.getDeviceCode(), device.getDeviceName()))
                .orElse(null);
    }

    private JSONObject parseRouteSnapshot(MesProcessPoolActiveOrderDO activeOrder,
                                          MesProRouteVersionDO routeVersion) {
        if (StrUtil.isBlank(routeVersion.getRouteSnapshotJson())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson");
        }
        try {
            JSONObject snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
            if (snapshot == null || !Objects.equals(activeOrder.getRouteId(), snapshot.getLong("routeId"))) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.routeId");
            }
            return snapshot;
        } catch (com.alibaba.fastjson.JSONException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson");
        }
    }

    private JSONObject requireSingleProcessConfig(JSONObject routeSnapshot, Long routeProcessId) {
        JSONObject configSnapshots = routeSnapshot.getJSONObject("configSnapshots");
        Object rawConfigs = configSnapshots == null ? null : configSnapshots.get("batchUseConfigs");
        List<JSONObject> configs = normalizeProcessConfigs(rawConfigs);
        JSONObject matched = null;
        for (JSONObject config : configs) {
            if (!Objects.equals(routeProcessId, config.getLong("routeProcessId"))) {
                continue;
            }
            if (matched != null) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.duplicateRouteProcessId");
            }
            matched = config;
        }
        return matched == null ? new JSONObject(true) : matched;
    }

    private List<JSONObject> normalizeProcessConfigs(Object rawConfigs) {
        if (rawConfigs == null) {
            return List.of();
        }
        if (rawConfigs instanceof JSONArray array) {
            return array.stream().map(this::toJsonObject).toList();
        }
        if (rawConfigs instanceof JSONObject object) {
            return object.values().stream().map(this::toJsonObject).toList();
        }
        throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.batchUseConfigs");
    }

    private JSONObject toJsonObject(Object value) {
        if (value instanceof JSONObject object) {
            return object;
        }
        try {
            JSONObject object = JSON.parseObject(JSON.toJSONString(value));
            if (object == null) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.batchUseConfigs");
            }
            return object;
        } catch (RuntimeException ex) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.batchUseConfigs");
        }
    }

    private List<Long> parseMaterialIds(JSONObject processConfig, String fieldName) {
        Object rawIds = processConfig.get(fieldName);
        if (rawIds == null) {
            return List.of();
        }
        if (!(rawIds instanceof JSONArray ids)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson." + fieldName);
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Object rawId : ids) {
            if (!(rawId instanceof Number number) || number.longValue() <= 0
                    || !normalized.add(number.longValue())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson." + fieldName);
            }
        }
        return List.copyOf(normalized);
    }

    private Map<Long, MesMdItemDO> requireMaterialMasters(List<Long> inputMaterialIds,
                                                          List<Long> outputMaterialIds) {
        Set<Long> materialIds = new LinkedHashSet<>();
        materialIds.addAll(inputMaterialIds);
        materialIds.addAll(outputMaterialIds);
        if (materialIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, MesMdItemDO> materialsById = new LinkedHashMap<>();
        for (Long materialId : materialIds) {
            MesMdItemDO material = itemMapper.selectById(materialId);
            if (material == null || !Objects.equals(materialId, material.getId())
                    || StrUtil.isBlank(material.getCode()) || StrUtil.isBlank(material.getName())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "routeSnapshotJson.materialMaster");
            }
            materialsById.put(materialId, material);
        }
        return materialsById;
    }

    private Map<String, Object> inputMaterialDetail(MesMdItemDO material, Long workOrderId, boolean progressOnly) {
        Map<String, Object> detail = materialIdentity(material, "INPUT");
        if (isPlaceholderMaterialCode(material.getCode())) {
            detail.put("batchCodes", List.of());
            detail.put("placeholderMaterial", true);
            return detail;
        }
        // P1 prepares simulated progress only. Material lots remain unrecorded until real evidence is available.
        detail.put("batchCodes", progressOnly ? List.of()
                : materialBatchQueryService.listBatchCodes(workOrderId, material.getCode()));
        return detail;
    }

    private Map<String, Object> outputMaterialDetail(MesMdItemDO material, BigDecimal outputQuantity,
                                                      SimulationDevice defaultDevice,
                                                      List<Map<String, Object>> deviceParameterReadings) {
        Map<String, Object> detail = materialIdentity(material, "OUTPUT");
        detail.put("outputQuantity", outputQuantity);
        detail.put("lossQuantity", BigDecimal.ZERO);
        detail.put("lossDetails", List.of());
        detail.put("clearanceConfirmations", simulationClearanceConfirmations());
        detail.put("selectedDevice", defaultDevice == null ? null : selectedDevicePayload(defaultDevice));
        detail.put("selectedDevices", defaultDevice == null ? List.of() : List.of(selectedDevicePayload(defaultDevice)));
        detail.put("deviceParameterReadings", deviceParameterReadings);
        return detail;
    }

    private Map<String, Object> selectedDevicePayload(SimulationDevice defaultDevice) {
        Map<String, Object> selectedDevice = new LinkedHashMap<>();
        selectedDevice.put("deviceId", defaultDevice.deviceId());
        selectedDevice.put("deviceCode", defaultDevice.deviceCode());
        selectedDevice.put("deviceName", defaultDevice.deviceName());
        selectedDevice.put("inMeteringValidityPeriod", Boolean.TRUE);
        return selectedDevice;
    }

    private List<Map<String, Object>> simulationClearanceConfirmations() {
        return List.of(
                clearanceConfirmation("workplace", "清场"),
                clearanceConfirmation("material", "物料"),
                clearanceConfirmation("cleaning", "清洁"));
    }

    private Map<String, Object> clearanceConfirmation(String key, String label) {
        Map<String, Object> confirmation = new LinkedHashMap<>();
        confirmation.put("key", key);
        confirmation.put("label", label);
        confirmation.put("confirmed", Boolean.TRUE);
        return confirmation;
    }

    private List<Map<String, Object>> resolveSimulationDeviceParameterReadings(
            MesProcessPoolActiveOrderProcessSnapshotDO snapshot, Long leaderUserId, SimulationDevice defaultDevice) {
        if (defaultDevice == null) {
            return List.of();
        }
        List<MesProcessPoolDeviceParameterRuleDO> rules = parameterRuleMapper.selectList(
                new LambdaQueryWrapperX<MesProcessPoolDeviceParameterRuleDO>()
                        .eq(MesProcessPoolDeviceParameterRuleDO::getRouteProcessId, snapshot.getRouteProcessId())
                        .eq(MesProcessPoolDeviceParameterRuleDO::getProcessId, snapshot.getProcessId())
                        .eq(MesProcessPoolDeviceParameterRuleDO::getDeviceId, defaultDevice.deviceId())
                        .eq(MesProcessPoolDeviceParameterRuleDO::getEnabled, Boolean.TRUE)
                        .orderByAsc(MesProcessPoolDeviceParameterRuleDO::getParameterCode)
                        .orderByAsc(MesProcessPoolDeviceParameterRuleDO::getId));
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        return rules.stream()
                .filter(Objects::nonNull)
                .map(rule -> buildSimulationDeviceParameterReading(defaultDevice, rule))
                .toList();
    }

    private Map<String, Object> buildSimulationDeviceParameterReading(
            SimulationDevice defaultDevice, MesProcessPoolDeviceParameterRuleDO rule) {
        Map<String, Object> reading = new LinkedHashMap<>();
        BigDecimal value = resolveSimulationParameterValue(rule);
        reading.put("deviceId", defaultDevice.deviceId());
        reading.put("deviceCode", defaultDevice.deviceCode());
        reading.put("deviceName", defaultDevice.deviceName());
        reading.put("parameterCode", rule.getParameterCode());
        reading.put("parameterName", rule.getParameterName());
        reading.put("unit", rule.getUnit());
        reading.put("value", value);
        reading.put("textValue", resolveSimulationParameterText(rule, value));
        reading.put("lowerLimit", rule.getLowerLimit());
        reading.put("upperLimit", rule.getUpperLimit());
        reading.put("parameterStatus", resolveSimulationParameterStatus(rule, value));
        return reading;
    }

    private BigDecimal resolveSimulationParameterValue(MesProcessPoolDeviceParameterRuleDO rule) {
        if (rule.getDefaultValue() != null) {
            return normalizeSimulationDecimal(rule.getDefaultValue(), rule.getDecimalScale());
        }
        if (!MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_INTEGER.equals(rule.getValueType())
                && !MesProcessPoolDeviceParameterRuleDO.VALUE_TYPE_DECIMAL.equals(rule.getValueType())) {
            return null;
        }
        if (rule.getLowerLimit() == null || rule.getUpperLimit() == null) {
            return null;
        }
        BigDecimal midpoint = rule.getLowerLimit().add(rule.getUpperLimit()).divide(BigDecimal.valueOf(2),
                Math.max(0, rule.getDecimalScale() == null ? 2 : rule.getDecimalScale()), RoundingMode.HALF_UP);
        return normalizeSimulationDecimal(midpoint, rule.getDecimalScale());
    }

    private BigDecimal normalizeSimulationDecimal(BigDecimal value, Integer decimalScale) {
        if (value == null || decimalScale == null || decimalScale < 0) {
            return value;
        }
        return value.setScale(decimalScale, RoundingMode.HALF_UP);
    }

    private String resolveSimulationParameterText(MesProcessPoolDeviceParameterRuleDO rule, BigDecimal value) {
        if (value != null) {
            return formatSimulationParameterValue(value);
        }
        if (StrUtil.isNotBlank(rule.getDefaultText())) {
            return rule.getDefaultText();
        }
        if (StrUtil.isNotBlank(rule.getStandardText())) {
            return rule.getStandardText();
        }
        return null;
    }

    private String formatSimulationParameterValue(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private String resolveSimulationParameterStatus(MesProcessPoolDeviceParameterRuleDO rule, BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (rule.getLowerLimit() != null && value.compareTo(rule.getLowerLimit()) < 0) {
            return "BELOW_LOWER";
        }
        if (rule.getUpperLimit() != null && value.compareTo(rule.getUpperLimit()) > 0) {
            return "ABOVE_UPPER";
        }
        return "NORMAL";
    }

    private Map<String, Object> materialIdentity(MesMdItemDO material, String direction) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("materialId", material.getId());
        detail.put("materialCode", material.getCode());
        detail.put("materialName", material.getName());
        detail.put("materialSpecification", material.getSpecification());
        detail.put("direction", direction);
        return detail;
    }

    private boolean isPlaceholderMaterialCode(String materialCode) {
        return materialCode != null && PLACEHOLDER_MATERIAL_CODE.equals(materialCode.trim());
    }

    private Long createZeroLossProductionFeedback(MesProcessPoolActiveOrderDO activeOrder,
                                                  MesProcessPoolActiveOrderProcessSnapshotDO snapshot,
                                                  BigDecimal quantity,
                                                  Long leaderUserId,
                                                  LocalDateTime feedbackTime,
                                                  String simulationStage,
                                                  String simulationRunId) {
        MesProFeedbackDO feedback = MesProFeedbackDO.builder()
                .code(feedbackCode(activeOrder, snapshot))
                .type(MesProFeedbackTypeEnum.SELF.getType())
                .channel("ACTIVE_ORDER_SIMULATION")
                .feedbackTime(feedbackTime)
                .workstationId(leaderUserId)
                .routeId(activeOrder.getRouteId())
                .processId(snapshot.getProcessId())
                .workOrderId(activeOrder.getWorkOrderId())
                .scheduledQuantity(quantity)
                .feedbackQuantity(quantity)
                .qualifiedQuantity(quantity)
                .unqualifiedQuantity(BigDecimal.ZERO)
                .uncheckQuantity(BigDecimal.ZERO)
                .laborScrapQuantity(BigDecimal.ZERO)
                .materialScrapQuantity(BigDecimal.ZERO)
                .otherScrapQuantity(BigDecimal.ZERO)
                .feedbackUserId(leaderUserId)
                .approveUserId(leaderUserId)
                .status(MesProFeedbackStatusEnum.FINISHED.getStatus())
                .remark(feedbackRemark(leaderUserId, simulationStage, simulationRunId))
                .build();
        if (feedbackMapper.insert(feedback) <= 0 || feedback.getId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "productionFeedback");
        }
        return feedback.getId();
    }

    private String feedbackCode(MesProcessPoolActiveOrderDO activeOrder,
                                MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return "S1-FB-" + activeOrder.getId() + "-" + snapshot.getRouteProcessId();
    }

    private String feedbackRemark(Long leaderUserId, String simulationStage, String simulationRunId) {
        if (simulationStage == null || simulationStage.isBlank()
                || simulationRunId == null || simulationRunId.isBlank()) {
            return "active-order-simulate-completion";
        }
        return "[" + simulationStage + "_SIMULATION][simulationRunId=" + simulationRunId
                + "][actorUserId=" + leaderUserId + "]";
    }

    private void markSimulationAllocations(Long eventId, String simulationStage, String simulationRunId) {
        if (simulationStage == null || simulationStage.isBlank()
                || simulationRunId == null || simulationRunId.isBlank()) {
            return;
        }
        for (MesProcessPoolReportAllocationDO allocation :
                reportAllocationMapper.selectListByEventIdForUpdate(eventId)) {
            allocation.setSimulated(Boolean.TRUE)
                    .setSimulationStage(simulationStage)
                    .setSimulationRunId(simulationRunId);
            reportAllocationMapper.updateById(allocation);
        }
    }

    private List<MesProcessPoolReportAllocationDO> linkAllocationsToReview(Long eventId,
                                                                           MesProcessPoolSubmissionReviewDO review) {
        if (review == null || review.getId() == null || review.getReviewedAt() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "productionAllocation.review");
        }
        List<MesProcessPoolReportAllocationDO> allocations =
                reportAllocationMapper.selectListByEventIdForUpdate(eventId);
        if (allocations.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "productionAllocation.reviewId");
        }
        for (MesProcessPoolReportAllocationDO allocation : allocations) {
            if (allocation.getReviewId() != null && !Objects.equals(allocation.getReviewId(), review.getId())) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "productionAllocation.reviewId");
            }
            boolean changed = false;
            if (allocation.getReviewId() == null) {
                allocation.setReviewId(review.getId());
                changed = true;
            }
            if (!Objects.equals(allocation.getConfirmedAt(), review.getReviewedAt())) {
                allocation.setConfirmedAt(review.getReviewedAt());
                changed = true;
            }
            if (changed) {
                reportAllocationMapper.updateById(allocation);
            }
        }
        return allocations;
    }

    private PqcSimulationSummary simulatePqcSubmissions(MesProcessPoolActiveOrderDO activeOrder,
                                                        Set<ProcessIdentity> formalIdentitySet,
                                                        List<MesPqcInspectionTaskDO> lockedTasks,
                                                        Long leaderUserId, String simulationStage,
                                                        String simulationRunId) {
        int submitCount = 0;
        int reviewCount = 0;
        List<MesPqcInspectionTaskDO> simulationTasks = deduplicatePqcSimulationTasks(activeOrder, lockedTasks);
        for (MesPqcInspectionTaskDO task : simulationTasks) {
            if (MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus())) {
                normalizeConfirmedPqcSimulationSubmission(activeOrder, task, simulationStage, simulationRunId);
                continue;
            }
            Long eventId;
            if (MesPqcInspectionTaskDO.TASK_STATUS_PENDING.equals(task.getTaskStatus())) {
                String pqcSubmissionGroupId = buildPqcSubmissionGroupId(activeOrder, task, simulationRunId);
                eventId = submitPqcTask(activeOrder, task, leaderUserId, simulationStage, simulationRunId,
                        pqcSubmissionGroupId);
                submitCount++;
            } else if (MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())) {
                eventId = requirePositive(task.getSubmittedEventId(), "pqcTask.submittedEventId");
            } else {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                        "活跃订单 PQC 任务状态不可模拟，activeOrderId=" + activeOrder.getId());
            }
            MesProcessPoolSubmissionReviewDO review = insertApprovedReview(eventId, MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION, leaderUserId,
                    MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC, "模拟PQC组长复核",
                    simulationStage, simulationRunId);
            if (isStage1Simulation(simulationStage)) {
                confirmPqcTaskAfterApprovedReview(task, eventId);
            } else {
                pqcProcessInspectionAggregationService.aggregateApprovedPqcSubmission(eventId, review.getId());
            }
            reviewCount++;
        }
        BigDecimal inspectionProgressPercent = calculateInspectionProgressPercent(activeOrder, formalIdentitySet,
                pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(activeOrder.getId()));
        if (inspectionProgressPercent.compareTo(PERCENT_DIVISOR) != 0) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单固定 PQC 任务确认后仍未完成，activeOrderId=" + activeOrder.getId());
        }
        return new PqcSimulationSummary(submitCount, reviewCount);
    }

    private void confirmPqcTaskAfterApprovedReview(MesPqcInspectionTaskDO task, Long eventId) {
        int updated = pqcInspectionTaskMapper.updateConfirmedIfSubmitted(task.getId(),
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED,
                MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED);
        if (updated != 1) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcTask.confirmedAfterReview.eventId=" + eventId);
        }
        task.setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED);
    }

    private static boolean isStage1Simulation(String simulationStage) {
        return SIMULATION_STAGE_STAGE1.equals(simulationStage);
    }

    private List<MesPqcInspectionTaskDO> deduplicatePqcSimulationTasks(MesProcessPoolActiveOrderDO activeOrder,
                                                                       List<MesPqcInspectionTaskDO> lockedTasks) {
        Map<PqcSimulationTaskIdentity, MesPqcInspectionTaskDO> tasksByIdentity = new LinkedHashMap<>();
        for (MesPqcInspectionTaskDO task : lockedTasks) {
            PqcSimulationTaskIdentity identity = PqcSimulationTaskIdentity.of(task);
            MesPqcInspectionTaskDO existing = tasksByIdentity.putIfAbsent(identity, task);
            if (existing != null) {
                validateDuplicatePqcSimulationTask(activeOrder, identity, existing, task);
                if (pqcSimulationTaskStatusPriority(task) > pqcSimulationTaskStatusPriority(existing)) {
                    tasksByIdentity.put(identity, task);
                }
            }
        }
        return new ArrayList<>(tasksByIdentity.values());
    }

    private static int pqcSimulationTaskStatusPriority(MesPqcInspectionTaskDO task) {
        if (task == null) {
            return 0;
        }
        if (MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus())) {
            return 3;
        }
        if (MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())) {
            return 2;
        }
        if (MesPqcInspectionTaskDO.TASK_STATUS_PENDING.equals(task.getTaskStatus())) {
            return 1;
        }
        return 0;
    }

    private void validateDuplicatePqcSimulationTask(MesProcessPoolActiveOrderDO activeOrder,
                                                    PqcSimulationTaskIdentity identity,
                                                    MesPqcInspectionTaskDO existing,
                                                    MesPqcInspectionTaskDO duplicate) {
        if (!Objects.equals(existing.getPlannedInspectionQuantity(), duplicate.getPlannedInspectionQuantity())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "Stage1 PQC重复任务计划检验数量不一致，activeOrderId=" + activeOrder.getId()
                            + "，identity=" + identity + "，taskId=" + duplicate.getId());
        }
    }

    private void normalizeConfirmedPqcSimulationSubmission(MesProcessPoolActiveOrderDO activeOrder,
                                                           MesPqcInspectionTaskDO task,
                                                           String simulationStage,
                                                           String simulationRunId) {
        if (simulationStage == null || simulationStage.isBlank()) {
            return;
        }
        Long submittedEventId = requirePositive(task.getSubmittedEventId(), "pqcTask.submittedEventId");
        MesProProcessPoolEventDO event = processPoolEventMapper.selectByIdForUpdate(task.getSubmittedEventId());
        MesProProcessPoolPqcRecordDO record = pqcRecordMapper.selectByEventId(submittedEventId);
        if (event == null || record == null
                || !Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                || !Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())
                || !Objects.equals(event.getId(), record.getEventId())
                || !Objects.equals(event.getFeedbackSourceId(), task.getId())
                || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                || !MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || !Boolean.TRUE.equals(event.getSimulated())
                || !Objects.equals(simulationStage, event.getSimulationStage())
                || !Boolean.TRUE.equals(record.getSimulated())
                || !Objects.equals(simulationStage, record.getSimulationStage())) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcTask.confirmedSimulationEvent");
        }
        Integer actualInspectionQuantity = requirePositiveInteger(task.getActualInspectionQuantity(),
                "pqcTask.actualInspectionQuantity");
        List<MesPqcInspectionPieceDetailDO> pieceDetails = pqcPieceDetailMapper.selectListByTaskId(task.getId());
        validateConfirmedPqcPieceDetails(record, task, pieceDetails, submittedEventId);
        Integer scrapQuantity = simulatedPqcScrapQuantity(actualInspectionQuantity);
        String inspectionResult = simulatedPqcInspectionResult(pieceDetails);
        String normalizedPayload = normalizePqcSimulationPayload(event.getRawPayload(), scrapQuantity, inspectionResult,
                simulationStage, simulationRunId);
        int eventUpdated = processPoolEventMapper.updateById(new MesProProcessPoolEventDO()
                .setId(submittedEventId)
                .setRawPayload(normalizedPayload)
                .setSimulationRunId(simulationRunId));
        int recordUpdated = pqcRecordMapper.updateById(new MesProProcessPoolPqcRecordDO()
                .setId(record.getId())
                .setInspectionResult(inspectionResult)
                .setRawPayload(normalizedPayload)
                .setSimulationRunId(simulationRunId));
        if (eventUpdated != 1 || recordUpdated != 1) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcTask.confirmedSimulationPayload");
        }
    }

    private void validateConfirmedPqcPieceDetails(MesProProcessPoolPqcRecordDO record, MesPqcInspectionTaskDO task,
                                                  List<MesPqcInspectionPieceDetailDO> pieceDetails, Long eventId) {
        if (pieceDetails == null || pieceDetails.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcPieceDetails.confirmedSimulation");
        }
        if (pieceDetails.stream().anyMatch(pieceDetail -> pieceDetail == null
                || !Objects.equals(record.getTenantId(), pieceDetail.getTenantId())
                || !Objects.equals(task.getId(), pieceDetail.getTaskId())
                || pieceDetail.getSampleNo() == null
                || StrUtil.isBlank(pieceDetail.getJudgement()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED,
                    "pqcPieceDetails.confirmedSimulation.eventId=" + eventId);
        }
    }

    private String normalizePqcSimulationPayload(String rawPayload, Integer scrapQuantity, String inspectionResult,
                                                 String simulationStage, String simulationRunId) {
        if (StrUtil.isBlank(rawPayload)) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcPayload.confirmedSimulation");
        }
        JSONObject payload = JSON.parseObject(rawPayload);
        payload.put("scrapQuantity", scrapQuantity);
        payload.put("inspectionResult", inspectionResult);
        if (simulationStage != null && !simulationStage.isBlank()) {
            payload.put("simulationStage", simulationStage);
        }
        if (simulationRunId != null && !simulationRunId.isBlank()) {
            payload.put("simulationRunId", simulationRunId);
        }
        return payload.toJSONString();
    }

    private Long submitPqcTask(MesProcessPoolActiveOrderDO activeOrder, MesPqcInspectionTaskDO task,
                               Long leaderUserId, String simulationStage, String simulationRunId,
                               String pqcSubmissionGroupId) {
        Integer actualInspectionQuantity = requirePositiveInteger(task.getPlannedInspectionQuantity(),
                "pqcTask.plannedInspectionQuantity");
        List<MesPqcInspectionPieceDetailDO> existingDetails = pqcPieceDetailMapper.selectListByTaskId(task.getId());
        if (!existingDetails.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "待提交 PQC 任务已经存在逐支明细，taskId=" + task.getId());
        }
        PqcPieceBuildResult pieceBuildResult = buildSimulatedPieceDetails(activeOrder, task,
                actualInspectionQuantity, simulationStage, simulationRunId);
        List<MesPqcInspectionPieceDetailDO> pieceDetails = pieceBuildResult.pieceDetails();
        pieceDetails.forEach(pieceDetail -> pieceDetail.setTenantId(task.getTenantId()));
        if (!Boolean.TRUE.equals(pqcPieceDetailMapper.insertBatch(pieceDetails))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcPieceDetails");
        }
        Integer scrapQuantity = simulatedPqcScrapQuantity(actualInspectionQuantity);
        String inspectionResult = simulatedPqcInspectionResult(pieceDetails);
        String contentHash = cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                "SIMULATED:" + task.getId() + ":" + actualInspectionQuantity
                        + ":scrapQuantity:" + scrapQuantity + ":inspectionResult:" + inspectionResult);
        int updated = pqcInspectionTaskMapper.updateSubmittedIfPending(task.getId(), actualInspectionQuantity,
                contentHash, MesPqcInspectionTaskDO.TASK_STATUS_PENDING,
                MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED);
        if (updated != 1) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务提交状态更新失败，taskId=" + task.getId());
        }
        pqcInspectionTaskMapper.updateSimulationMetadata(task.getId(),
                simulationStage != null && !simulationStage.isBlank(), simulationStage, simulationRunId);
        LocalDateTime now = LocalDateTime.now();
        String pqcIdempotencyKey = "SIM-AO-PQC-" + task.getId();
        if (simulationRunId != null && !simulationRunId.isBlank()) {
            pqcIdempotencyKey = pqcIdempotencyKey + "-" + simulationRunId;
        }
        Long signatureId = recordStage1SimulationSignature(leaderUserId,
                MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT, activeOrder.getId(),
                simulationStage, simulationRunId);
        Long eventId = processPoolEventService.createPqcInspectionEvent(MesProcessPoolCreatePqcInspectionReqDTO
                .builder()
                .workOrderId(task.getWorkOrderId())
                .pqcSubmissionIdempotencyKey(pqcIdempotencyKey)
                .routeId(task.getRouteId())
                .qaProcessId(task.getQaProcessId())
                .actualEmployeeId(leaderUserId)
                // Task-based PQC keeps inspection equipment in item evidence, independently of production workstations.
                .templateType(SIMULATION_TEMPLATE_TYPE_PQC)
                .feedbackSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .feedbackSourceId(task.getId())
                .recordbookSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .recordbookSourceId(task.getId())
                .inspectionResult(inspectionResult)
                .rawPayload(buildPqcRawPayload(activeOrder, task, actualInspectionQuantity, scrapQuantity, pieceDetails,
                        inspectionResult,
                        pieceBuildResult.selectedEquipment(), simulationStage, simulationRunId,
                        pqcSubmissionGroupId))
                .clientSubmitTime(now)
                .signatureId(signatureId)
                .signatureUserId(leaderUserId)
                .signatureSnapshot(buildStage1SimulationSignatureSnapshot(signatureId, leaderUserId,
                        MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT, activeOrder.getId(),
                        now, simulationStage, simulationRunId))
                .simulated(simulationStage != null && !simulationStage.isBlank())
                .simulationStage(simulationStage)
                .simulationRunId(simulationRunId)
                .build());
        if (pqcInspectionTaskMapper.updateSubmittedEventId(task.getId(), eventId) != 1) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcTask.submittedEventId");
        }
        task.setTaskStatus(MesPqcInspectionTaskDO.TASK_STATUS_SUBMITTED);
        task.setSubmittedEventId(eventId);
        task.setActualInspectionQuantity(actualInspectionQuantity);
        task.setSubmittedContentHash(contentHash);
        return eventId;
    }

    private PqcPieceBuildResult buildSimulatedPieceDetails(MesProcessPoolActiveOrderDO activeOrder,
                                                           MesPqcInspectionTaskDO task,
                                                           Integer actualInspectionQuantity,
                                                           String simulationStage,
                                                           String simulationRunId) {
        List<MesQaInspectionRegulationItemDO> matchedItems = inspectionRegulationItemMapper
                .selectListByVersionId(task.getRegulationVersionId()).stream()
                .filter(item -> inspectionItemBelongsToTask(task, item))
                .sorted(Comparator.comparing(MesQaInspectionRegulationItemDO::getItemSort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesQaInspectionRegulationItemDO::getId,
                                Comparator.nullsLast(Long::compareTo)))
                .toList();
        Map<String, Integer> itemPlan = MesPqcInspectionItemPlan.require(task);
        if (!itemPlan.keySet().equals(matchedItems.stream().map(MesQaInspectionRegulationItemDO::getItemCode)
                .collect(Collectors.toSet()))) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED, "PQC冻结检验项目与QA不一致");
        }
        List<MesPqcInspectionPieceDetailDO> result = new ArrayList<>();
        PqcEquipment eventEquipment = null;
        for (MesQaInspectionRegulationItemDO item : matchedItems) {
            validateInspectionItemForSimulation(task, item);
            PqcEquipment selectedEquipment = resolveDefaultPqcEquipment(activeOrder, task, item);
            if (eventEquipment == null) eventEquipment = selectedEquipment;
        for (int sampleNo = 1; sampleNo <= itemPlan.get(item.getItemCode()); sampleNo++) {
            String measuredValue = simulatedMeasuredValue(item);
            result.add(MesPqcInspectionPieceDetailDO.builder()
                    .taskId(task.getId())
                    .sampleNo(sampleNo)
                    .itemCode(item.getItemCode().trim())
                    .itemName(item.getItemName().trim())
                    .inspectionMethod(item.getInspectionMethod().trim())
                    .standardText(item.getStandardText().trim())
                    .selectedEquipmentId(selectedEquipment == null ? null : selectedEquipment.equipmentId())
                    .selectedEquipmentCode(selectedEquipment == null ? null : selectedEquipment.equipmentCode())
                    .selectedEquipmentName(selectedEquipment == null ? null : selectedEquipment.equipmentName())
                    .selectedEquipmentNumber(selectedEquipment == null ? null : selectedEquipment.equipmentNumber())
                    .standardLowerLimit(item.getStandardLowerLimit())
                    .standardUpperLimit(item.getStandardUpperLimit())
                    .standardUnit(item.getStandardUnit())
                    .standardPrecision(item.getStandardPrecision())
                    .resultType(item.getResultType().trim())
                    .itemResult(measuredValue)
                    .measuredValue(measuredValue)
                    .judgement(JUDGEMENT_PASS)
                    .simulated(simulationStage != null && !simulationStage.isBlank())
                    .simulationStage(simulationStage)
                    .simulationRunId(simulationRunId)
                    .build());
        }
        }
        return new PqcPieceBuildResult(result, eventEquipment);
    }

    private String buildPqcSubmissionGroupId(MesProcessPoolActiveOrderDO activeOrder, MesPqcInspectionTaskDO task,
                                             String simulationRunId) {
        return String.join(":",
                "SIM-AO-PQC-GROUP",
                String.valueOf(activeOrder.getId()),
                String.valueOf(task.getRouteProcessId()),
                String.valueOf(task.getProcessId()),
                String.valueOf(task.getQaProcessId()),
                String.valueOf(task.getInspectionType()),
                String.valueOf(task.getBusinessDate()),
                String.valueOf(task.getShiftCode()),
                String.valueOf(task.getRoundNo()),
                String.valueOf(simulationRunId));
    }

    private Integer simulatedPqcScrapQuantity(Integer actualInspectionQuantity) {
        if (actualInspectionQuantity == null || actualInspectionQuantity <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "pqcTask.actualInspectionQuantity");
        }
        return SIMULATED_PQC_SCRAP_QUANTITY;
    }

    private String simulatedPqcInspectionResult(List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        if (pieceDetails.stream().anyMatch(detail ->
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(detail.getJudgement()))) {
            return MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE;
        }
        return MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS;
    }

    private PqcEquipment resolveDefaultPqcEquipment(MesProcessPoolActiveOrderDO activeOrder,
                                                    MesPqcInspectionTaskDO task,
                                                    MesQaInspectionRegulationItemDO item) {
        String itemCode = item.getItemCode().trim();
        List<MesPqcItemEquipmentOption> options = resolvePqcTaskEquipmentOptions(task, itemCode).stream()
                .sorted(Comparator.comparing((MesPqcItemEquipmentOption option) ->
                                Boolean.TRUE.equals(option.defaultFlag()) ? 0 : 1)
                        .thenComparing(MesPqcItemEquipmentOption::sort,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(MesPqcItemEquipmentOption::equipmentId,
                                Comparator.nullsLast(Long::compareTo))
                        .thenComparing(MesPqcItemEquipmentOption::equipmentNumber,
                                Comparator.nullsLast(String::compareTo)))
                .toList();
        if (options.isEmpty()) {
            return null;
        }
        MesPqcItemEquipmentOption selected = options.get(0);
        if (selected.equipmentId() == null || selected.equipmentId() <= 0
                || StrUtil.isBlank(selected.equipmentCode())
                || StrUtil.isBlank(selected.equipmentName())
                || StrUtil.isBlank(selected.equipmentNumber())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务检验设备配置不完整，taskId=" + task.getId());
        }
        return new PqcEquipment(selected.equipmentId(), selected.equipmentCode().trim(),
                selected.equipmentName().trim(), selected.equipmentNumber().trim());
    }

    private List<MesPqcItemEquipmentOption> resolvePqcTaskEquipmentOptions(MesPqcInspectionTaskDO task, String itemCode) {
        MesQaInspectionRegulationVersionDO version = inspectionRegulationVersionMapper.selectById(task.getRegulationVersionId());
        MesQaInspectionRegulationDO regulation = version == null ? null
                : inspectionRegulationMapper.selectById(version.getRegulationId());
        if (regulation != null && MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(regulation.getOwnerModule())) {
            if (!Objects.equals(version.getId(), task.getRegulationVersionId())
                    || !Objects.equals(regulation.getId(), task.getQaRegulationId())
                    || StrUtil.isBlank(version.getSnapshotJson())) {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED, "通用PQC任务锁定规程版本不完整，taskId=" + task.getId());
            }
            var snapshot = JSON.parseObject(version.getSnapshotJson(),
                    cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.class);
            var matches = snapshot.getProcesses() == null ? List.<cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.InspectionItem>of()
                    : snapshot.getProcesses().stream().filter(process -> process.getItems() != null)
                        .flatMap(process -> process.getItems().stream())
                        .filter(candidate -> itemCode.equals(candidate.getItemCode())).toList();
            if (matches.size() != 1) {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED, "通用PQC任务锁定版本缺少唯一检验项：" + itemCode);
            }
            var equipment = matches.get(0).getEquipmentOptions();
            return equipment == null ? List.of() : equipment.stream().map(option -> new MesPqcItemEquipmentOption(
                    itemCode, option.getEquipmentId(), option.getEquipmentCode(), option.getEquipmentName(),
                    option.getEquipmentNumber(), option.getDefaultFlag(), option.getSort())).toList();
        }
        Long projectId = resolvePqcTaskDccProjectCodeId(task);
        return pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                projectId, task.getRegulationVersionId(), List.of(itemCode)).getOrDefault(itemCode, List.of());
    }

    private Long resolvePqcTaskDccProjectCodeId(MesPqcInspectionTaskDO task) {
        MesQaInspectionRegulationVersionDO version =
                inspectionRegulationVersionMapper.selectById(task.getRegulationVersionId());
        if (version == null || !Objects.equals(task.getRegulationVersionId(), version.getId())
                || version.getRegulationId() == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务锁定QA规程版本不存在，taskId=" + task.getId()
                            + "，regulationVersionId=" + task.getRegulationVersionId());
        }
        MesQaInspectionRegulationDO regulation = inspectionRegulationMapper.selectById(version.getRegulationId());
        if (regulation == null || regulation.getDccProjectCodeId() == null
                || regulation.getDccProjectCodeId() <= 0) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务锁定QA规程缺少DCC项目代码，taskId=" + task.getId()
                            + "，regulationId=" + version.getRegulationId());
        }
        if (task.getQaRegulationId() != null && !Objects.equals(task.getQaRegulationId(), regulation.getId())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务QA规程身份与锁定版本不一致，taskId=" + task.getId()
                            + "，regulationVersionId=" + task.getRegulationVersionId());
        }
        if (task.getDccProjectCodeId() != null && task.getDccProjectCodeId() > 0
                && !Objects.equals(task.getDccProjectCodeId(), regulation.getDccProjectCodeId())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务DCC项目代码与锁定版本不一致，taskId=" + task.getId()
                            + "，regulationVersionId=" + task.getRegulationVersionId());
        }
        return regulation.getDccProjectCodeId();
    }

    private boolean inspectionItemBelongsToTask(MesPqcInspectionTaskDO task,
                                                MesQaInspectionRegulationItemDO item) {
        return item != null
                && Objects.equals(task.getRegulationVersionId(), item.getRegulationVersionId())
                && Objects.equals(task.getQaProcessId(), item.getQaProcessId())
                && (StrUtil.isBlank(task.getQaItemCode()) || Objects.equals(task.getQaItemCode(), item.getItemCode()))
                && Objects.equals(normalizeInspectionType(task.getInspectionType()),
                normalizeInspectionType(item.getInspectionType()));
    }

    private void validateInspectionItemForSimulation(MesPqcInspectionTaskDO task,
                                                     MesQaInspectionRegulationItemDO item) {
        if (StrUtil.isBlank(item.getItemCode())
                || StrUtil.isBlank(item.getItemName())
                || StrUtil.isBlank(item.getInspectionMethod())
                || StrUtil.isBlank(item.getStandardText())
                || StrUtil.isBlank(item.getResultType())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "PQC任务检验项目快照字段不完整，taskId=" + task.getId());
        }
    }

    private String buildPqcRawPayload(MesProcessPoolActiveOrderDO activeOrder, MesPqcInspectionTaskDO task,
                                      Integer actualInspectionQuantity,
                                      Integer scrapQuantity,
                                      List<MesPqcInspectionPieceDetailDO> pieceDetails,
                                      String inspectionResult,
                                      PqcEquipment selectedEquipment,
                                      String simulationStage,
                                      String simulationRunId,
                                      String pqcSubmissionGroupId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("simulated", true);
        payload.put("pqcSubmissionGroupId", pqcSubmissionGroupId);
        payload.put("activeOrderId", activeOrder.getId());
        payload.put("pqcTaskId", task.getId());
        payload.put("regulationVersionId", task.getRegulationVersionId());
        payload.put("workOrderId", task.getWorkOrderId());
        payload.put("routeId", task.getRouteId());
        payload.put("routeVersionId", task.getRouteVersionId());
        payload.put("routeProcessId", task.getRouteProcessId());
        payload.put("processId", task.getProcessId());
        payload.put("qaProcessId", task.getQaProcessId());
        payload.put("qaItemCode", task.getQaItemCode());
        payload.put("inspectionType", task.getInspectionType());
        payload.put("inspectionItemPlan", MesPqcInspectionItemPlan.require(task));
        payload.put("inspectionSamplingPlan", MesPqcInspectionItemPlan.requireSampling(task));
        payload.put("businessDate", task.getBusinessDate());
        payload.put("shiftCode", task.getShiftCode());
        payload.put("roundNo", task.getRoundNo());
        payload.put("actualInspectionQuantity", actualInspectionQuantity);
        payload.put("scrapQuantity", scrapQuantity);
        payload.put("inspectionResult", inspectionResult);
        payload.put("selectedEquipment", selectedEquipment == null ? null : Map.of(
                "equipmentId", selectedEquipment.equipmentId(),
                "equipmentCode", selectedEquipment.equipmentCode(),
                "equipmentName", selectedEquipment.equipmentName(),
                "equipmentNumber", selectedEquipment.equipmentNumber()));
        payload.put("pqcItemDetails", buildPqcItemDetailsSnapshot(pieceDetails));
        payload.put("pieceDetailCount", pieceDetails.size());
        payload.put("source", "active-order-simulate-completion");
        putSimulationMetadata(payload, simulationStage, simulationRunId);
        return JsonUtils.toJsonString(payload);
    }

    private List<Map<String, Object>> buildPqcItemDetailsSnapshot(List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        Map<String, Map<String, Object>> snapshotByItem = new LinkedHashMap<>();
        for (MesPqcInspectionPieceDetailDO detail : pieceDetails) {
            Map<String, Object> item = snapshotByItem.computeIfAbsent(detail.getItemCode(), key -> {
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("itemCode", detail.getItemCode());
                value.put("itemName", detail.getItemName());
                value.put("selectedEquipmentId", detail.getSelectedEquipmentId());
                value.put("selectedEquipmentCode", detail.getSelectedEquipmentCode());
                value.put("selectedEquipmentName", detail.getSelectedEquipmentName());
                value.put("selectedEquipmentNumber", detail.getSelectedEquipmentNumber());
                value.put("standardText", detail.getStandardText());
                value.put("standardLowerLimit", detail.getStandardLowerLimit());
                value.put("standardUpperLimit", detail.getStandardUpperLimit());
                value.put("standardUnit", detail.getStandardUnit());
                value.put("standardPrecision", detail.getStandardPrecision());
                value.put("inspectionMethod", detail.getInspectionMethod());
                value.put("resultType", detail.getResultType());
                value.put("sampleValues", new ArrayList<String>());
                value.put("judgement", detail.getJudgement());
                return value;
            });
            @SuppressWarnings("unchecked")
            List<String> sampleValues = (List<String>) item.get("sampleValues");
            sampleValues.add(detail.getMeasuredValue());
        }
        return new ArrayList<>(snapshotByItem.values());
    }

    private MesProcessPoolSubmissionReviewDO insertApprovedReview(Long eventId, String eventType, Long leaderUserId, String leaderType,
                                                                  String remark, String simulationStage,
                                                                  String simulationRunId) {
        MesProcessPoolSubmissionReviewDO existing = submissionReviewMapper.selectLatestByEventIdForUpdate(eventId);
        if (existing != null) {
            if (MesProcessPoolSubmissionReviewDO.STATUS_APPROVED.equals(existing.getReviewStatus())
                    && Objects.equals(leaderType, existing.getLeaderType())) {
                return existing;
            }
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "submissionReview.status");
        }
        LocalDateTime now = LocalDateTime.now();
        Long signatureId = recordStage1SimulationSignature(leaderUserId,
                MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW, eventId,
                simulationStage, simulationRunId);
        MesProcessPoolSubmissionReviewDO review = MesProcessPoolSubmissionReviewDO.builder()
                .eventId(eventId)
                .leaderUserId(leaderUserId)
                .leaderType(leaderType)
                .reviewStatus(MesProcessPoolSubmissionReviewDO.STATUS_APPROVED)
                .reviewRemark(withSimulationMetadata(remark, simulationStage, simulationRunId))
                .reviewedAt(now)
                .reviewSignatureId(signatureId)
                .reviewSignatureUserId(leaderUserId)
                .reviewSignatureSnapshotJson(buildStage1SimulationReviewSignatureSnapshot(signatureId, leaderUserId,
                        eventId, eventType, leaderType, now, simulationStage, simulationRunId))
                .simulated(simulationStage != null && !simulationStage.isBlank())
                .simulationStage(simulationStage)
                .simulationRunId(simulationRunId)
                .build();
        submissionReviewMapper.insert(review);
        return review;
    }

    private ProgressSnapshot calculateProgress(MesProcessPoolActiveOrderDO activeOrder,
                                               MesProRouteVersionDO routeVersion,
                                               List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        List<ProcessIdentity> snapshotIdentities = requireProgressProcessIdentities(activeOrder, snapshots);
        List<ProcessIdentity> formalIdentities = resolveFormalProgressProcessIdentities(activeOrder, routeVersion,
                snapshotIdentities);
        Set<ProcessIdentity> formalIdentitySet = new LinkedHashSet<>(formalIdentities);
        Map<ProcessIdentity, BigDecimal> targetQuantityByProcess = progressTargetQuantities(activeOrder, snapshots);
        Map<ProcessIdentity, BigDecimal> allocatedByProcess = aggregateAllocatedByProcess(activeOrder.getId());
        List<MesPqcInspectionTaskDO> pqcTasks = pqcInspectionTaskMapper.selectEffectiveListByActiveOrderId(
                activeOrder.getId());
        long completedProcessCount = formalIdentities.stream()
                .filter(process -> isProductionProcessFullyAllocated(activeOrder, process, targetQuantityByProcess,
                        allocatedByProcess))
                .count();
        return new ProgressSnapshot(toProgressPercent(completedProcessCount, formalIdentities.size()),
                calculateInspectionProgressPercent(activeOrder, formalIdentitySet, pqcTasks));
    }

    private BigDecimal calculateInspectionProgressPercent(MesProcessPoolActiveOrderDO activeOrder,
                                                          Set<ProcessIdentity> formalIdentitySet,
                                                          List<MesPqcInspectionTaskDO> pqcTasks) {
        if (pqcTasks == null || pqcTasks.isEmpty()) {
            return zeroProgressPercent();
        }
        Map<PqcSimulationTaskIdentity, Boolean> confirmedByIdentity = new LinkedHashMap<>();
        for (MesPqcInspectionTaskDO task : pqcTasks) {
            if (task != null && "CANCELLED".equals(task.getTaskStatus())) continue;
            validatePqcTask(activeOrder, formalIdentitySet, task);
            PqcSimulationTaskIdentity identity = PqcSimulationTaskIdentity.of(task);
            boolean confirmed = MesPqcInspectionTaskDO.TASK_STATUS_CONFIRMED.equals(task.getTaskStatus());
            confirmedByIdentity.merge(identity, confirmed, Boolean::logicalOr);
        }
        long confirmedTaskCount = confirmedByIdentity.values().stream().filter(Boolean::booleanValue).count();
        var effectiveTasks = pqcTasks.stream().filter(task -> !"CANCELLED".equals(task.getTaskStatus())).toList();
        int missing = pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, effectiveTasks).size();
        return toProgressPercent(confirmedTaskCount, confirmedByIdentity.size() + missing);
    }

    private Map<ProcessIdentity, BigDecimal> aggregateAllocatedByProcess(Long activeOrderId) {
        return reportAllocationMapper.selectListByActiveOrderIds(List.of(activeOrderId)).stream()
                .filter(allocation -> allocation.getRouteProcessId() != null && allocation.getProcessId() != null)
                .collect(Collectors.groupingBy(allocation -> new ProcessIdentity(allocation.getRouteProcessId(),
                                allocation.getProcessId()),
                        LinkedHashMap::new, Collectors.reducing(BigDecimal.ZERO,
                                this::requireAllocationQuantity, BigDecimal::add)));
    }

    private BigDecimal requireAllocationQuantity(MesProcessPoolReportAllocationDO allocation) {
        if (allocation.getAllocatedQuantity() == null) {
            throw exception(PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED, allocation.getWorkOrderId());
        }
        return allocation.getAllocatedQuantity();
    }

    private static Map<ProcessIdentity, BigDecimal> progressTargetQuantities(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        Map<ProcessIdentity, BigDecimal> targets = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            targets.put(new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId()),
                    requireProductionTargetQuantity(activeOrder, snapshot));
        }
        return targets;
    }

    private static boolean isProductionProcessFullyAllocated(
            MesProcessPoolActiveOrderDO activeOrder,
            ProcessIdentity process,
            Map<ProcessIdentity, BigDecimal> targetQuantityByProcess,
            Map<ProcessIdentity, BigDecimal> allocatedQuantityByProcess) {
        BigDecimal targetQuantity = targetQuantityByProcess.get(process);
        if (targetQuantity == null) {
            BigDecimal erpQuantity = activeOrder.getErpFixedQuantitySnapshot();
            if (erpQuantity == null || erpQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
            targetQuantity = erpQuantity;
        }
        return allocatedQuantityByProcess.getOrDefault(process, BigDecimal.ZERO).compareTo(targetQuantity) >= 0;
    }

    private static List<ProcessIdentity> resolveFormalProgressProcessIdentities(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProRouteVersionDO routeVersion,
            List<ProcessIdentity> snapshotProcessIdentities) {
        List<ProcessIdentity> routeProcessIdentities = parseRouteSnapshotProcessIdentities(activeOrder,
                routeVersion);
        if (routeProcessIdentities.isEmpty()) {
            return snapshotProcessIdentities;
        }
        Set<ProcessIdentity> formalIdentitySet = new LinkedHashSet<>(routeProcessIdentities);
        boolean snapshotOutsideFormalRoute = snapshotProcessIdentities.stream()
                .anyMatch(snapshot -> !formalIdentitySet.contains(snapshot));
        if (snapshotOutsideFormalRoute) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        return routeProcessIdentities;
    }

    private static List<ProcessIdentity> parseRouteSnapshotProcessIdentities(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProRouteVersionDO routeVersion) {
        if (routeVersion == null || routeVersion.getRouteSnapshotJson() == null
                || routeVersion.getRouteSnapshotJson().isBlank()) {
            return List.of();
        }
        JSONObject root = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        JSONObject configSnapshots = root == null ? null : root.getJSONObject("configSnapshots");
        JSONObject flowGraph = configSnapshots == null ? null : configSnapshots.getJSONObject("flowGraph");
        JSONArray nodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        List<ProcessIdentity> identities = new ArrayList<>();
        for (int index = 0; index < nodes.size(); index++) {
            JSONObject node = nodes.getJSONObject(index);
            Long routeProcessId = node == null ? null : node.getLong("routeProcessId");
            Long processId = node == null ? null : node.getLong("processId");
            if (routeProcessId == null || processId == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
            identities.add(new ProcessIdentity(routeProcessId, processId));
        }
        Set<ProcessIdentity> distinctIdentities = new LinkedHashSet<>(identities);
        if (distinctIdentities.size() != identities.size()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        return List.copyOf(distinctIdentities);
    }

    private static List<ProcessIdentity> requireProgressProcessIdentities(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        if (activeOrder.getId() == null || snapshots == null || snapshots.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        List<ProcessIdentity> identities = snapshots.stream()
                .map(snapshot -> {
                    if (!Objects.equals(activeOrder.getWorkOrderId(), snapshot.getWorkOrderId())
                            || !Objects.equals(activeOrder.getRouteId(), snapshot.getRouteId())
                            || !Objects.equals(activeOrder.getRouteVersionId(), snapshot.getRouteVersionId())
                            || snapshot.getRouteProcessId() == null
                            || snapshot.getProcessId() == null) {
                        throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
                    }
                    return new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId());
                })
                .toList();
        Set<ProcessIdentity> distinctIdentities = new LinkedHashSet<>(identities);
        if (distinctIdentities.size() != identities.size()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        return List.copyOf(distinctIdentities);
    }

    private static BigDecimal requireProductionTargetQuantity(MesProcessPoolActiveOrderDO activeOrder,
                                                     MesProcessPoolActiveOrderProcessSnapshotDO snapshot) {
        return MesProductionQuantityRange.of(snapshot).lower();
    }

    private static BigDecimal toProgressPercent(long completedProcessCount, int totalProcessCount) {
        if (totalProcessCount <= 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, "activeOrderProgress");
        }
        return BigDecimal.valueOf(completedProcessCount)
                .multiply(PERCENT_DIVISOR)
                .divide(BigDecimal.valueOf(totalProcessCount), PROGRESS_PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zeroProgressPercent() {
        return BigDecimal.ZERO.setScale(PROGRESS_PERCENT_SCALE, RoundingMode.UNNECESSARY);
    }

    private String simulatedMeasuredValue(MesQaInspectionRegulationItemDO item) {
        BigDecimal lower = item.getStandardLowerLimit();
        BigDecimal upper = item.getStandardUpperLimit();
        Integer precision = item.getStandardPrecision() == null ? 2 : Math.max(0, item.getStandardPrecision());
        if (lower != null && upper != null) {
            return lower.add(upper).divide(BigDecimal.valueOf(2), precision, RoundingMode.HALF_UP)
                    .stripTrailingZeros().toPlainString();
        }
        if (lower != null) {
            return lower.setScale(precision, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        if (upper != null) {
            return upper.setScale(precision, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        return "OK";
    }

    private Long recordStage1SimulationSignature(Long actorId, String actionType, Long objectId,
                                                 String simulationStage, String simulationRunId) {
        return signatureService.recordStage1SimulationSignature(actorId, actionType, objectId,
                simulationStage, simulationRunId);
    }

    private String buildStage1SimulationSignatureSnapshot(Long signatureId, Long actorId, String actionType,
                                                          Long objectId, LocalDateTime occurredAt,
                                                          String simulationStage, String simulationRunId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("simulated", true);
        payload.put("signatureId", signatureId);
        payload.put("actorId", actorId);
        payload.put("actionType", actionType);
        payload.put("objectId", objectId);
        payload.put("occurredAt", occurredAt);
        putSimulationMetadata(payload, simulationStage, simulationRunId);
        return JsonUtils.toJsonString(payload);
    }

    private String buildStage1SimulationReviewSignatureSnapshot(Long signatureId, Long actorId,
                                                                Long eventId, String eventType, String leaderType,
                                                                LocalDateTime occurredAt,
                                                                String simulationStage, String simulationRunId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("simulated", true);
        payload.put("signatureId", signatureId);
        payload.put("actorId", actorId);
        payload.put("actionType", MesProBatchRecordExecutionSignatureService.ACTION_TEAM_LEADER_REVIEW);
        payload.put("objectId", eventId);
        payload.put("processPoolEventId", eventId);
        payload.put("eventType", eventType);
        payload.put("leaderType", leaderType);
        payload.put("reviewStatus", MesProcessPoolSubmissionReviewDO.STATUS_APPROVED);
        payload.put("occurredAt", occurredAt);
        putSimulationMetadata(payload, simulationStage, simulationRunId);
        return JsonUtils.toJsonString(payload);
    }
    private void putSimulationMetadata(Map<String, Object> payload, String simulationStage,
                                       String simulationRunId) {
        if (simulationStage != null && !simulationStage.isBlank()) {
            payload.put("simulationStage", simulationStage);
        }
        if (simulationRunId != null && !simulationRunId.isBlank()) {
            payload.put("simulationRunId", simulationRunId);
        }
    }

    private String withSimulationMetadata(String remark, String simulationStage, String simulationRunId) {
        if (simulationStage == null || simulationStage.isBlank()
                || simulationRunId == null || simulationRunId.isBlank()) {
            return remark;
        }
        return remark + " [simulationStage=" + simulationStage + "][simulationRunId="
                + simulationRunId + "]";
    }

    private static Long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
        }
        return value;
    }

    private static Integer requirePositiveInteger(Integer value, String fieldName) {
        if (value == null || value <= 0) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, fieldName);
        }
        return value;
    }

    private static String normalizeInspectionType(String inspectionType) {
        if (inspectionType == null) {
            return null;
        }
        String trimmed = inspectionType.trim();
        return trimmed.startsWith(INSPECTION_TYPE_PATROL) ? INSPECTION_TYPE_PATROL : trimmed;
    }

    private static String normalizeQaItemCode(String qaItemCode) {
        if (qaItemCode == null) {
            return null;
        }
        String trimmed = qaItemCode.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record ProgressSnapshot(BigDecimal productionProgressPercent, BigDecimal inspectionProgressPercent) {
    }

    private record ProductionSimulationSummary(Integer productionSubmitCount, Integer productionReviewCount) {
    }

    private record SimulationDevice(Long deviceId, String deviceCode, String deviceName) {
    }

    private record PqcEquipment(Long equipmentId, String equipmentCode, String equipmentName, String equipmentNumber) {
    }

    private record PqcPieceBuildResult(List<MesPqcInspectionPieceDetailDO> pieceDetails,
                                       PqcEquipment selectedEquipment) {
    }

    private record PqcSimulationTaskIdentity(Long routeProcessId, Long processId,
                                             Long regulationVersionId, Long qaProcessId, String qaItemCode,
                                             String inspectionRuleKey, String inspectionType,
                                             LocalDate businessDate, String shiftCode, Integer roundNo) {

        private static PqcSimulationTaskIdentity of(MesPqcInspectionTaskDO task) {
            return new PqcSimulationTaskIdentity(task.getRouteProcessId(), task.getProcessId(),
                    task.getRegulationVersionId(), task.getQaProcessId(), normalizeQaItemCode(task.getQaItemCode()),
                    StrUtil.trimToEmpty(task.getInspectionRuleKey()), normalizeInspectionType(task.getInspectionType()),
                    task.getBusinessDate(), StrUtil.trimToEmpty(task.getShiftCode()), task.getRoundNo());
        }
    }

    private record PqcSimulationSummary(Integer pqcSubmitCount, Integer pqcReviewCount) {
    }
}
