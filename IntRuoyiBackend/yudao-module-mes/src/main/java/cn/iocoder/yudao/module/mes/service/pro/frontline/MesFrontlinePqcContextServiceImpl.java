package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesFrontlinePqcProcessRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamLeaderScopeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionSignatureService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.template.FrontlineTemplateCodes;
import cn.iocoder.yudao.module.mes.service.pro.frontline.template.FrontlineTemplateTypes;
import cn.iocoder.yudao.module.mes.service.pro.processpool.MesProcessPoolEventService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.dto.MesProcessPoolCreatePqcInspectionReqDTO;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotRule;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceSelectionSnapshotCodec;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption;
import cn.iocoder.yudao.module.mes.service.qa.regulation.MesQaInspectionRegulationService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress.calculateInspectionProgressPercent;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO.LEADER_TYPE_PQC;
import static cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamLeaderScopeDO.SCOPE_TYPE_EMPLOYEE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_NEGATIVE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SCRAP_QUANTITY_EXCEEDS_ACTUAL;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_ACTIVE_ORDER_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_EMPLOYEE_NOT_BOUND;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_REGULATION_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_ROUTE_PROCESS_EMPTY;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_TASK_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_PQC_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_FRONTLINE_EXECUTION_STATE_BLOCKED;

@Service
@Validated
public class MesFrontlinePqcContextServiceImpl implements MesFrontlinePqcContextService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(
            MesFrontlinePqcContextServiceImpl.class);

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderActionLog actionLog;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver concessionProgressResolver;

    private static final String PQC_INSPECTION_TASK_SOURCE_TYPE = "MES_PQC_INSPECTION_TASK";
    private static final String GXP_PQC_SUBMIT_OPERATION = "mes.pqc.submit";
    private static final String GXP_PQC_SOURCE_LOCATOR =
            "cn.iocoder.yudao.module.mes.service.pro.frontline."
                    + "MesFrontlinePqcContextServiceImpl#submitPqcInspection";
    private static final String PQC_TASK_STATUS_PENDING = "PENDING";
    private static final String PQC_TASK_STATUS_SUBMITTED = "SUBMITTED";
    private static final String PQC_TASK_STATUS_CONFIRMED = "CONFIRMED";
    private static final String PQC_TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String REGULATION_SOURCE_TYPE_PRODUCT_QA = "PRODUCT_QA";
    private static final String REGULATION_SOURCE_TYPE_COMMON_PACKAGING = "COMMON_PACKAGING";
    private static final Set<String> LOCKED_QA_VERSION_STATUSES = Set.of("PUBLISHED", "RETIRED");
    private static final Map<String, RuleIdentity> PQC_RULE_IDENTITIES = Map.of(
            "FIRST", new RuleIdentity("FIRST", "FIRST", 1, 10),
            "PATROL", new RuleIdentity("PATROL", "PATROL", 1, 20),
            "FINAL", new RuleIdentity("FINAL", "FINAL", 1, 40));
    private static final Set<String> PQC_TASK_STATUSES = Set.of(
            PQC_TASK_STATUS_PENDING, PQC_TASK_STATUS_SUBMITTED,
            PQC_TASK_STATUS_CONFIRMED, PQC_TASK_STATUS_CANCELLED);

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.MesFrontlineReturnCorrectionService ownReturnService;
    @jakarta.annotation.Resource
    private MesFrontlinePqcReviewHistoryReader pqcReviewHistoryReader;

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProProcessPoolEventMapper processPoolEventMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProcessPoolTeamDeviceMapper teamDeviceMapper;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesProRouteMapper routeMapper;
    private final MesProRouteVersionMapper routeVersionMapper;
    private final DccProjectCodeMapper dccProjectCodeMapper;
    private final MesQaInspectionRegulationMapper regulationMapper;
    private final MesQaInspectionRegulationVersionMapper versionMapper;
    private final MesQaInspectionRegulationProcessMapper regulationProcessMapper;
    private final MesQaInspectionRegulationItemMapper regulationItemMapper;
    private final MesQaInspectionRegulationService regulationService;
    private final MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService;
    private final MesPqcInspectionTaskMapper pqcTaskMapper;
    private final MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    private final MesMdItemService itemService;
    private final MesProcessPoolTeamLeaderScopeMapper scopeMapper;
    private final AdminUserApi adminUserApi;
    private final MesProcessPoolEventService processPoolEventService;
    private final MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private final MesProBatchRecordExecutionSignatureService signatureService;
    private final MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    private final GxpAuditService gxpAuditService;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService roundReleaseStateService;

    public MesFrontlinePqcContextServiceImpl(MesProcessPoolActiveOrderMapper activeOrderMapper,
                                             MesProProcessPoolEventMapper processPoolEventMapper,
                                             MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
                                             MesProcessPoolTeamDeviceMapper teamDeviceMapper,
                                             MesProWorkOrderMapper workOrderMapper,
                                             MesProRouteMapper routeMapper,
                                             MesProRouteVersionMapper routeVersionMapper,
                                             DccProjectCodeMapper dccProjectCodeMapper,
                                             MesQaInspectionRegulationMapper regulationMapper,
                                             MesQaInspectionRegulationVersionMapper versionMapper,
                                             MesQaInspectionRegulationProcessMapper regulationProcessMapper,
                                             MesQaInspectionRegulationItemMapper regulationItemMapper,
                                             MesQaInspectionRegulationService regulationService,
                                             MesPqcItemEquipmentConfigService pqcItemEquipmentConfigService,
                                             MesPqcInspectionTaskMapper pqcTaskMapper,
                                             MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper,
                                             MesMdItemService itemService,
                                             MesProcessPoolTeamLeaderScopeMapper scopeMapper,
                                              AdminUserApi adminUserApi,
                                              MesProcessPoolEventService processPoolEventService,
                                              MesProProcessPoolPqcRecordMapper pqcRecordMapper,
                                              MesProBatchRecordExecutionSignatureService signatureService,
                                              MesProEdhrNonconformanceReviewService nonconformanceReviewService,
                                              GxpAuditService gxpAuditService) {
        this.activeOrderMapper = activeOrderMapper;
        this.processPoolEventMapper = processPoolEventMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.teamDeviceMapper = teamDeviceMapper;
        this.workOrderMapper = workOrderMapper;
        this.routeMapper = routeMapper;
        this.routeVersionMapper = routeVersionMapper;
        this.dccProjectCodeMapper = dccProjectCodeMapper;
        this.regulationMapper = regulationMapper;
        this.versionMapper = versionMapper;
        this.regulationProcessMapper = regulationProcessMapper;
        this.regulationItemMapper = regulationItemMapper;
        this.regulationService = regulationService;
        this.pqcItemEquipmentConfigService = pqcItemEquipmentConfigService;
        this.pqcTaskMapper = pqcTaskMapper;
        this.pqcPieceDetailMapper = pqcPieceDetailMapper;
        this.itemService = itemService;
        this.scopeMapper = scopeMapper;
        this.adminUserApi = adminUserApi;
        this.processPoolEventService = processPoolEventService;
        this.pqcRecordMapper = pqcRecordMapper;
        this.signatureService = signatureService;
        this.nonconformanceReviewService = nonconformanceReviewService;
        this.gxpAuditService = gxpAuditService;
    }

    @Override
    public List<MesFrontlineActiveOrderCandidate> listActiveOrders() {
        return projectActiveOrders(activeOrderMapper.selectActiveList());
    }

    @Override
    public List<MesFrontlineActiveOrderCandidate> projectActiveOrders(List<MesProcessPoolActiveOrderDO> activeOrders) {
        if (CollUtil.isEmpty(activeOrders)) {
            return List.of();
        }

        for (MesProcessPoolActiveOrderDO activeOrder : activeOrders) {
            requireActiveOrderIdentity(activeOrder);
        }
        Set<Long> activeOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> pendingActiveOrderIds = pqcTaskMapper.selectActiveOrderIdsByTaskStatus(
                activeOrderIds, PQC_TASK_STATUS_PENDING);
        List<LatestActiveOrderContext> activeOrderContexts = new ArrayList<>();
        for (MesProcessPoolActiveOrderDO activeOrder : activeOrders) {
            if (pendingActiveOrderIds.contains(activeOrder.getId())
                    || ("ACTIVE".equals(activeOrder.getBusinessStatus()) && activeOrder.getReleaseDecisionId() == null)) {
                activeOrderContexts.add(new LatestActiveOrderContext(activeOrder, activeOrder.getJoinedAt()));
            }
        }
        if (activeOrderContexts.isEmpty()) return List.of();
        Set<Long> candidateActiveOrderIds = activeOrderContexts.stream()
                .map(context -> context.activeOrder().getId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, List<MesPqcInspectionTaskDO>> tasksByActiveOrderId = pqcTaskMapper
                .selectListByActiveOrderIds(candidateActiveOrderIds).stream()
                .collect(Collectors.groupingBy(MesPqcInspectionTaskDO::getActiveOrderId));
        var concessionReviewLookup = concessionProgressResolver.loadReviewLookup(
                activeOrderContexts.stream().map(LatestActiveOrderContext::activeOrder).toList(),
                tasksByActiveOrderId);
        var pqcQaRuleData = pqcCoverageService.loadPqcQaRuleData(activeOrderContexts.stream()
                .map(LatestActiveOrderContext::activeOrder).toList());
        Set<Long> workOrderIds = activeOrderContexts.stream()
                .map(context -> context.activeOrder().getWorkOrderId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> routeIds = activeOrderContexts.stream()
                .map(context -> context.activeOrder().getRouteId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, MesProWorkOrderDO> workOrderMap = mapById(workOrderMapper.selectListByIds(workOrderIds),
                MesProWorkOrderDO::getId);
        Map<Long, MesProRouteDO> routeMap = mapById(routeMapper.selectListByIdsIgnoreDeleted(routeIds),
                MesProRouteDO::getId);
        Set<Long> productIds = workOrderMap.values().stream()
                .map(MesProWorkOrderDO::getProductId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, MesMdItemDO> itemMap = productIds.isEmpty() ? Map.of() : itemService.getItemMap(productIds);
        Map<Long, MesProRouteVersionDO> routeVersions = new LinkedHashMap<>();

        List<MesFrontlineActiveOrderCandidate> candidates = new ArrayList<>();
        for (LatestActiveOrderContext context : activeOrderContexts) {
            MesProcessPoolActiveOrderDO activeOrder = context.activeOrder();
            MesProWorkOrderDO workOrder = requireWorkOrder(workOrderMap, activeOrder.getWorkOrderId());
            MesProRouteDO route = requireRoute(routeMap, activeOrder.getRouteId());
            requireActiveOrderIdentity(activeOrder);
            requirePositive(activeOrder.getRouteVersionId(), "activeOrder.routeVersionId");
            MesProRouteVersionDO routeVersion = routeVersions.computeIfAbsent(
                    activeOrder.getRouteVersionId(), routeVersionMapper::selectById);
            requirePublishedRouteVersion(activeOrder, routeVersion);
            MesMdItemDO item = requireProduct(itemMap, workOrder.getProductId());
            validateActiveOrderSummary(workOrder, item);
            String readBlockReason = null;
            BigDecimal inspectionProgressPercent = null;
            try {
                MesPqcQaSources.requireVersionIds(activeOrder);
                var tasks = new ArrayList<>(tasksByActiveOrderId.getOrDefault(activeOrder.getId(), List.of()));
                applyCurrentStandardSamplingFallback(activeOrder, workOrder, tasks);
                for (MesPqcInspectionTaskDO task : tasks) {
                    try {
                        if ("PATROL".equals(task.getInspectionType())) {
                            samplingRecalculation.calculate(task, defaultInspectionTotal(workOrder.getQuantity()));
                        } else {
                            MesPqcInspectionItemPlan.requireSampling(task);
                        }
                    } catch (IllegalArgumentException | IllegalStateException ex) {
                        var blocked = exception(PRO_PQC_SAMPLING_EVIDENCE_REQUIRED, activeOrder.getId(), task.getId());
                        blocked.initCause(ex);
                        throw blocked;
                    }
                }
                var effectiveTasks = tasks.stream()
                        .filter(task -> !PQC_TASK_STATUS_CANCELLED.equals(task.getTaskStatus())).toList();
                int missing = pqcCoverageService.missingExpectedPqcTaskIdentities(
                        activeOrder, effectiveTasks, pqcQaRuleData).size();
                inspectionProgressPercent = calculateInspectionProgressPercent(effectiveTasks, missing,
                        concessionProgressResolver.completedTaskIds(activeOrder, effectiveTasks,
                                concessionReviewLookup));
            } catch (ServiceException ex) {
                if (!Objects.equals(ex.getCode(), PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED.getCode())
                        && !Objects.equals(ex.getCode(), PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode())
                        && !Objects.equals(ex.getCode(), PRO_PQC_SAMPLING_EVIDENCE_REQUIRED.getCode())) {
                    throw ex;
                }
                readBlockReason = ex.getMessage();
            }
            if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
                readBlockReason = "生产工单已冻结或作废，暂不可填写PQC";
            }
            candidates.add(new MesFrontlineActiveOrderCandidate(activeOrder.getId(),
                    workOrder.getId(), workOrder.getCode(),
                    workOrder.getName(), workOrder.getProductId(), item.getCode(), item.getName(),
                    workOrder.getBatchCode(), workOrder.getQuantity(),
                    route.getId(), activeOrder.getRouteVersionId(), route.getCode(), route.getName(),
                    context.latestSubmitTime(), inspectionProgressPercent, readBlockReason != null, readBlockReason));
        }
        candidates.sort(Comparator
                .comparing(MesFrontlineActiveOrderCandidate::latestSubmitTime,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(MesFrontlineActiveOrderCandidate::activeOrderId));
        return candidates;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_CREATE_DAILY_PROCESS_INSPECTIONS")
    public int createDailyInspectionTasks(Long loginUserId, Long activeOrderId, LocalDate businessDate,
                                          List<Long> qaProcessIds) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);
        requirePqcEmployee(loginUserId, loginUserId);
        var order = lockEditableInspectionOrder(loginUserId, activeOrderId, "按日期选择生产工序");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        if (businessDate == null || businessDate.isAfter(today)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "检验日期不能晚于今天");
        }
        if (qaProcessIds == null || qaProcessIds.isEmpty()
                || qaProcessIds.stream().anyMatch(Objects::isNull)
                || qaProcessIds.stream().distinct().count() != qaProcessIds.size()) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "请选择有效且不重复的当天生产工序");
        }

        List<MesPqcInspectionTaskDO> existing = new ArrayList<>(
                pqcTaskMapper.selectListByActiveOrderIdForUpdate(activeOrderId));
        var processes = buildProcesses(order, existing);
        Map<Long, List<MesFrontlinePqcProcessRespVO>> processesById = processes.stream()
                .collect(Collectors.groupingBy(MesFrontlinePqcProcessRespVO::getQaProcessId));
        int createdCount = 0;
        int configuredTaskCount = 0;
        for (Long qaProcessId : qaProcessIds) {
            List<MesFrontlinePqcProcessRespVO> matches = processesById.getOrDefault(qaProcessId, List.of());
            if (matches.size() != 1) {
                throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                        matches.isEmpty() ? "所选生产工序不属于当前订单，请刷新后重选" : "当前订单存在重复 QA 工序编号，请联系管理员核对发布版本");
            }
            MesFrontlinePqcProcessRespVO process = matches.get(0);
            Map<String, List<MesFrontlinePqcProcessRespVO.PqcInspectionItem>> applicableItemsByType =
                    new LinkedHashMap<>();
            for (String type : List.of("FIRST", "PATROL")) {
                boolean hasRule = process.getInspectionTypeRules().stream()
                        .anyMatch(rule -> type.equals(rule.getKey()));
                if (!hasRule) continue;
                List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> applicableItems = process.getInspectionItems().stream()
                        .filter(item -> item.getApplicableInspectionTypes().contains(type)).toList();
                if (!applicableItems.isEmpty()) applicableItemsByType.put(type, applicableItems);
            }
            configuredTaskCount += applicableItemsByType.values().stream().mapToInt(List::size).sum();
            for (Map.Entry<String, List<MesFrontlinePqcProcessRespVO.PqcInspectionItem>> configuredType
                    : applicableItemsByType.entrySet()) {
                String type = configuredType.getKey();
                createdCount += splitPendingGroupedPqcTask(existing, process, type, businessDate, 1,
                        configuredType.getValue(), loginUserId);
                List<Integer> legacyRounds = existing.stream().filter(task ->
                                Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                                        && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                                        && StrUtil.isBlank(task.getQaItemCode())
                                        && Objects.equals(type, task.getInspectionType())
                                        && Objects.equals(type, task.getInspectionRuleKey())
                                        && Objects.equals(businessDate, task.getBusinessDate())
                                        && task.getRoundNo() != null && task.getRoundNo() > 1
                                        && PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus()))
                        .map(MesPqcInspectionTaskDO::getRoundNo).distinct().toList();
                for (Integer legacyRound : legacyRounds) {
                    createdCount += splitPendingGroupedPqcTask(existing, process, type, businessDate,
                            legacyRound, configuredType.getValue(), loginUserId);
                }
                for (var item : configuredType.getValue()) {
                    List<MesPqcInspectionTaskDO> matchingTasks = existing.stream().filter(task ->
                            Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                                    && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                                    && (Objects.equals(item.getItemCode(), task.getQaItemCode())
                                            || (StrUtil.isBlank(task.getQaItemCode())
                                            && !PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())))
                                    && type.equals(task.getInspectionRuleKey())
                                    && Objects.equals(type, task.getInspectionType())
                                    && Objects.equals(type, task.getShiftCode())
                                    && Objects.equals(1, task.getRoundNo())
                                    && Objects.equals(businessDate, task.getBusinessDate())).toList();
                    if (matchingTasks.size() > 1) {
                        throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH,
                                process.getQaProcessName() + "当天存在重复的" + ("FIRST".equals(type) ? "首检" : "第一轮巡检")
                                        + "检验项目" + item.getItemCode());
                    }
                    if (!matchingTasks.isEmpty()) continue;
                    MesPqcInspectionTaskDO task = buildDailyProcessInspectionTask(order, process, type,
                            List.of(item), businessDate);
                    if (pqcTaskMapper.insert(task) != 1) throw new IllegalStateException("按检验项目创建任务失败");
                    handoffService.pqcReady(task.getId(), loginUserId);
                    existing.add(task);
                    createdCount++;
                }
            }
            for (String type : applicableItemsByType.keySet()) {
                for (var item : applicableItemsByType.get(type)) {
                    boolean covered = existing.stream().anyMatch(task ->
                            Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                                    && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                                    && (Objects.equals(item.getItemCode(), task.getQaItemCode())
                                            || (StrUtil.isBlank(task.getQaItemCode())
                                            && !PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())))
                                    && type.equals(task.getInspectionRuleKey())
                                    && type.equals(task.getInspectionType())
                                    && type.equals(task.getShiftCode())
                                    && Objects.equals(1, task.getRoundNo())
                                    && Objects.equals(businessDate, task.getBusinessDate()));
                    if (!covered) {
                        throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                                process.getQaProcessName() + "当天缺少" + ("FIRST".equals(type) ? "首检" : "第一轮巡检")
                                        + "项目" + item.getItemCode() + "任务");
                    }
                }
            }
        }
        if (configuredTaskCount == 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "所选工序没有配置首检或巡检项目");
        }
        actionLog.record(loginUserId, activeOrderId, "PQC_DAILY_PROCESS_CREATE",
                Map.of("businessDate", businessDate.toString(), "qaProcessIds", qaProcessIds, "taskCount", createdCount));
        return createdCount;
    }

    private MesPqcInspectionTaskDO buildDailyProcessInspectionTask(MesProcessPoolActiveOrderDO order,
            MesFrontlinePqcProcessRespVO process, String type,
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> applicableItems, LocalDate businessDate) {
        var rule = process.getInspectionTypeRules().stream().filter(item -> type.equals(item.getKey()))
                .findFirst().orElseThrow(() ->
                exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                        process.getQaProcessName() + "未配置" + ("FIRST".equals(type) ? "首检" : "巡检") + "规则"));
        long total = defaultInspectionTotal(requireWorkOrder(order.getWorkOrderId()).getQuantity());
        Map<String, Integer> plan = new LinkedHashMap<>();
        Map<String, MesQcSamplingPlan.Evidence> sampling = new LinkedHashMap<>();
        for (var item : applicableItems) {

            Integer quantity;
            if ("PATROL".equals(type)) {
                try {
                    var evidence = MesQcSamplingPlan.calculate(BigDecimal.valueOf(total), item.getInspectionLevel(), item.getAql());
                    quantity = evidence.inspectionQuantity();
                    sampling.put(item.getItemCode(), evidence);
                } catch (IllegalArgumentException ex) {
                    throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                            "巡检项目 " + item.getItemCode() + "：" + ex.getMessage());
                }
            } else {
                quantity = item.getFirstInspectionQuantity();
            }
            if (quantity == null || quantity <= 0 || plan.putIfAbsent(item.getItemCode(), quantity) != null) {
                throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                        process.getQaProcessName() + "缺少有效的" + ("FIRST".equals(type) ? "首检" : "巡检") + "项目抽样数量");
            }
        }
        if (plan.isEmpty()) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    process.getQaProcessName() + "没有适用于" + ("FIRST".equals(type) ? "首检" : "巡检") + "的检验项目");
        }
        var version = versionMapper.selectById(process.getRegulationVersionId());
        if (version == null) throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "QA发布版本不存在");
        return MesPqcInspectionTaskDO.builder().activeOrderId(order.getId()).inspectionGroupNo(1)
                .workOrderId(order.getWorkOrderId()).routeId(order.getRouteId()).routeVersionId(order.getRouteVersionId())
                .dccProjectCodeId(process.getDccProjectCodeId()).qaRegulationId(process.getRegulationId())
                .regulationVersionId(process.getRegulationVersionId()).qaProcessId(process.getQaProcessId())
                .qaRegulationVersionNo(version.getVersionNo()).qaItemCode(applicableItems.get(0).getItemCode())
                .inspectionRuleKey(type).inspectionType(type).shiftCode(type).roundNo(1).businessDate(businessDate)
                .plannedInspectionQuantity(plan.values().stream().mapToInt(Integer::intValue).max().orElseThrow())
                .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(plan))
                .inspectionSamplingPlanJson(sampling.isEmpty() ? null : JsonUtils.toJsonString(sampling))
                .actualInspectionQuantity(0).taskStatus(PQC_TASK_STATUS_PENDING).simulated(order.getSimulated())
                .simulationStage(order.getSimulationStage()).simulationRunId(order.getSimulationRunId()).build();
    }

    private int splitPendingGroupedPqcTask(List<MesPqcInspectionTaskDO> existing,
                                           MesFrontlinePqcProcessRespVO process,
                                           String type, LocalDate businessDate, Integer roundNo,
                                           List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> items,
                                           Long loginUserId) {
        List<MesPqcInspectionTaskDO> legacyTasks = existing.stream().filter(task ->
                Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                        && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                        && StrUtil.isBlank(task.getQaItemCode())
                        && Objects.equals(type, task.getInspectionType())
                        && Objects.equals(type, task.getInspectionRuleKey())
                        && (businessDate == null || Objects.equals(businessDate, task.getBusinessDate()))
                        && (roundNo == null || Objects.equals(roundNo, task.getRoundNo()))
                        && PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())).toList();
        if (legacyTasks.size() > 1) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH,
                    process.getQaProcessName() + "存在多个待拆分的" + type + "工序任务");
        }
        if (legacyTasks.isEmpty()) return 0;
        MesPqcInspectionTaskDO grouped = legacyTasks.get(0);
        Map<String, Integer> frozenPlan = MesPqcInspectionItemPlan.require(grouped);
        Set<String> expectedCodes = items.stream().map(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getItemCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!frozenPlan.keySet().equals(expectedCodes) || items.isEmpty()) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH,
                    process.getQaProcessName() + "的" + type + "工序任务项目与已发布QA规程不一致");
        }
        Map<String, MesQcSamplingPlan.Evidence> frozenSampling = MesPqcInspectionItemPlan.requireSampling(grouped);
        int inserted = 0;
        for (int index = 0; index < items.size(); index++) {
            var item = items.get(index);
            String itemCode = item.getItemCode();
            Integer quantity = frozenPlan.get(itemCode);
            Map<String, Integer> itemPlan = Map.of(itemCode, quantity);
            Map<String, MesQcSamplingPlan.Evidence> itemSampling = frozenSampling.containsKey(itemCode)
                    ? Map.of(itemCode, frozenSampling.get(itemCode)) : Map.of();
            String samplingJson = JsonUtils.toJsonString(itemSampling);
            if (index == 0) {
                MesPqcInspectionTaskDO update = new MesPqcInspectionTaskDO().setId(grouped.getId())
                        .setQaItemCode(itemCode).setPlannedInspectionQuantity(quantity)
                        .setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan))
                        .setInspectionSamplingPlanJson(samplingJson);
                if (pqcTaskMapper.updateById(update) != 1) {
                    throw new IllegalStateException("拆分PQC检验项目时更新原任务失败");
                }
                grouped.setQaItemCode(itemCode).setPlannedInspectionQuantity(quantity)
                        .setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan))
                        .setInspectionSamplingPlanJson(samplingJson);
                continue;
            }
            MesPqcInspectionTaskDO child = MesPqcInspectionTaskDO.builder()
                    .activeOrderId(grouped.getActiveOrderId()).inspectionGroupNo(grouped.getInspectionGroupNo())
                    .workOrderId(grouped.getWorkOrderId()).routeId(grouped.getRouteId())
                    .routeVersionId(grouped.getRouteVersionId()).routeProcessId(grouped.getRouteProcessId())
                    .processId(grouped.getProcessId()).dccProjectCodeId(grouped.getDccProjectCodeId())
                    .dccProjectCode(grouped.getDccProjectCode()).dccProjectName(grouped.getDccProjectName())
                    .qaRegulationId(grouped.getQaRegulationId()).qaProcessId(grouped.getQaProcessId())
                    .qaItemCode(itemCode).regulationVersionId(grouped.getRegulationVersionId())
                    .qaRegulationVersionNo(grouped.getQaRegulationVersionNo())
                    .inspectionType(grouped.getInspectionType()).inspectionRuleKey(grouped.getInspectionRuleKey())
                    .businessDate(grouped.getBusinessDate()).shiftCode(grouped.getShiftCode())
                    .roundNo(grouped.getRoundNo()).plannedInspectionQuantity(quantity)
                    .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan))
                    .inspectionSamplingPlanJson(samplingJson).actualInspectionQuantity(0)
                    .taskStatus(PQC_TASK_STATUS_PENDING).simulated(grouped.getSimulated())
                    .simulationStage(grouped.getSimulationStage()).simulationRunId(grouped.getSimulationRunId()).build();
            if (pqcTaskMapper.insert(child) != 1) throw new IllegalStateException("拆分PQC检验项目时创建子任务失败");
            handoffService.pqcReady(child.getId(), loginUserId);
            existing.add(child);
            inserted++;
        }
        return inserted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_CREATE_PATROL_ROUND")
    public Integer createPatrolRound(Long loginUserId, Long activeOrderId, LocalDate businessDate,
                                     Integer expectedPreviousRoundNo) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);

        requirePqcEmployee(loginUserId, loginUserId);
        if (expectedPreviousRoundNo == null || expectedPreviousRoundNo < 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "巡检轮次无效");
        }
        MesProcessPoolActiveOrderDO lockedOrder = lockEditableInspectionOrder(loginUserId, activeOrderId, "新建巡检");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        if (businessDate == null || businessDate.isAfter(today)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "检验日期不能晚于今天");
        }
        List<MesPqcInspectionTaskDO> existing = pqcTaskMapper.selectListByActiveOrderIdForUpdate(activeOrderId);
        existing = existing.stream().filter(task -> Objects.equals(businessDate, task.getBusinessDate())).toList();
        List<MesPqcInspectionTaskDO> dayTasks = existing;
        if (dayTasks.stream().filter(task -> "PATROL".equals(task.getInspectionType()))
                .anyMatch(task -> task.getRoundNo() == null || task.getRoundNo() <= 0)) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, "巡检任务轮次无效");
        }
        int previousRound = dayTasks.stream().filter(task -> "PATROL".equals(task.getInspectionType()))
                .mapToInt(task -> task.getRoundNo()).max().orElse(0);
        if (previousRound != expectedPreviousRoundNo) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "巡检轮次已变化，请刷新后新建");
        }
        int round = Math.addExact(previousRound, 1);
        long inspectionTotal = defaultInspectionTotal(requireWorkOrder(lockedOrder.getWorkOrderId()).getQuantity());
        Set<String> selectedProcessKeys = dayTasks.stream()
                .filter(task -> "FIRST".equals(task.getInspectionRuleKey()) || "PATROL".equals(task.getInspectionRuleKey()))
                .map(task -> task.getRegulationVersionId() + ":" + task.getQaProcessId()).collect(Collectors.toSet());
        if (selectedProcessKeys.isEmpty()) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "所选日期还没有已确认工序的首检和巡检记录");
        }
        List<MesFrontlinePqcProcessRespVO> processes = buildProcesses(lockedOrder, dayTasks).stream()
                .filter(process -> selectedProcessKeys.contains(process.getRegulationVersionId() + ":" + process.getQaProcessId()))
                .toList();
        if (processes.size() != selectedProcessKeys.size()) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "所选日期的检验工序与冻结规程不一致");
        }
        for (var process : processes) {
            for (String type : List.of("FIRST", "PATROL")) {
                boolean applicable = process.getInspectionItems().stream()
                        .anyMatch(item -> item.getApplicableInspectionTypes().contains(type));
                if (applicable && dayTasks.stream().noneMatch(task ->
                        Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                                && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                                && type.equals(task.getInspectionRuleKey()) && Objects.equals(1, task.getRoundNo()))) {
                    throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "所选日期的首检或第一轮巡检记录不完整，请刷新后核对");
                }
            }
        }
        int count = 0;
        for (MesFrontlinePqcProcessRespVO process : processes) {
            boolean enabled = process.getInspectionTypeRules().stream().anyMatch(rule ->
                    "PATROL".equals(rule.getKey()));
            if (!enabled) continue;
            MesQaInspectionRegulationVersionDO version = versionMapper.selectById(process.getRegulationVersionId());
            if (version == null) throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "QA发布版本不存在");
            for (MesFrontlinePqcProcessRespVO.PqcInspectionItem item : process.getInspectionItems()) {
                if (!item.getApplicableInspectionTypes().contains("PATROL")) continue;
                MesQcSamplingPlan.Evidence evidence;
                try {
                    evidence = MesQcSamplingPlan.calculate(BigDecimal.valueOf(inspectionTotal),
                            item.getInspectionLevel(), item.getAql());
                } catch (IllegalArgumentException ex) {
                    throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                            "巡检项目 " + item.getItemCode() + "：" + ex.getMessage());
                }
                int quantity = evidence.inspectionQuantity();
                if (quantity <= 0) {
                    throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, "巡检项目数量无效：" + item.getItemCode());
                }
                Map<String, Integer> itemPlan = Map.of(item.getItemCode(), quantity);
                Map<String, MesQcSamplingPlan.Evidence> samplingEvidence = Map.of(item.getItemCode(), evidence);
                MesPqcInspectionTaskDO task = MesPqcInspectionTaskDO.builder()
                        .activeOrderId(activeOrderId).workOrderId(lockedOrder.getWorkOrderId())
                        .routeId(lockedOrder.getRouteId()).routeVersionId(lockedOrder.getRouteVersionId())
                        .dccProjectCodeId(process.getDccProjectCodeId()).qaRegulationId(process.getRegulationId())
                        .regulationVersionId(process.getRegulationVersionId()).qaProcessId(process.getQaProcessId())
                        .qaItemCode(item.getItemCode()).inspectionRuleKey("PATROL").inspectionType("PATROL").shiftCode("PATROL")
                        .businessDate(businessDate).roundNo(round).plannedInspectionQuantity(quantity)
                        .inspectionSamplingPlanJson(JsonUtils.toJsonString(samplingEvidence))
                        .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan)).actualInspectionQuantity(0)
                        .taskStatus(PQC_TASK_STATUS_PENDING).simulated(lockedOrder.getSimulated())
                        .simulationStage(lockedOrder.getSimulationStage()).simulationRunId(lockedOrder.getSimulationRunId())
                        .build();
                task.setQaRegulationVersionNo(version.getVersionNo());
                if (pqcTaskMapper.insert(task) != 1) throw new IllegalStateException("巡检任务创建失败");
                handoffService.pqcReady(task.getId(), loginUserId);
                count++;
            }
        }
        if (count == 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "当前订单没有启用巡检的检验工序");
        }
        actionLog.record(loginUserId, activeOrderId, "PQC_PATROL_CREATE",
                Map.of("businessDate", businessDate.toString(), "roundNo", round, "taskCount", count));
        return round;
    }

    @Override
    public Map<String, MesQcSamplingPlan.Evidence> previewInspectionSampling(Long taskId, long total) {
        var task = pqcTaskMapper.selectById(taskId);
        boolean ownReturned = task != null && PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                && ownReturnService.listOwnReturned(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(), "PQC")
                .stream().anyMatch(row -> Objects.equals(row.eventId(), task.getSubmittedEventId())
                        && Objects.equals(row.activeOrderId(), task.getActiveOrderId()));
        if (task == null || (!PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus()) && !ownReturned)) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, "请选择待填或本人已退回检验任务");
        }
        return samplingForTotal(task, total);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_SAVE_PATROL_ITEM_QUANTITY_DRAFT")
    public Map<String, Integer> savePatrolInspectionItemQuantityDraft(Long loginUserId, Long activeOrderId,
                                                                       Long pqcTaskId, String itemCode,
                                                                       Integer quantity) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);
        MesWorkflowDiagnostics.reference("pqcTaskId", pqcTaskId);
        MesWorkflowDiagnostics.stage("VALIDATE_PQC");
        requireValue(loginUserId, "loginUserId");
        requirePositive(pqcTaskId, "pqcTaskId");
        if (itemCode == null || itemCode.isBlank() || quantity == null || quantity <= 0) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "巡检项目和数量必须有效");
        }

        MesProcessPoolActiveOrderDO activeOrder = lockEditableInspectionOrder(loginUserId, activeOrderId,
                "修改巡检数量草稿");
        MesPqcInspectionTaskDO task = pqcTaskMapper.selectByIdForUpdate(pqcTaskId);
        if (task == null || !Objects.equals(task.getActiveOrderId(), activeOrderId)
                || !Objects.equals(task.getWorkOrderId(), activeOrder.getWorkOrderId())
                || !Objects.equals(task.getRouteId(), activeOrder.getRouteId())
                || !Objects.equals(task.getRouteVersionId(), activeOrder.getRouteVersionId())
                || !"PATROL".equals(task.getInspectionType())) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        if (!PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())) {
            throw exception(PRO_FRONTLINE_PQC_TASK_STATUS_INVALID, task.getId(), task.getTaskStatus());
        }

        Map<String, Integer> frozenPlan = MesPqcInspectionItemPlan.require(task);
        Integer minimum = frozenPlan.get(itemCode);
        if (minimum == null) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        if (quantity < minimum) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                    "巡检数量不能小于规程要求的抽样数量");
        }
        Map<String, Integer> currentDraft = MesPqcInspectionItemPlan.requireDraftQuantities(task, frozenPlan);
        Map<String, Integer> nextDraft = new LinkedHashMap<>(currentDraft);
        if (quantity.equals(minimum)) nextDraft.remove(itemCode);
        else nextDraft.put(itemCode, quantity);
        if (currentDraft.equals(nextDraft)) return Map.copyOf(currentDraft);

        String draftJson = nextDraft.isEmpty() ? null : JsonUtils.toJsonString(nextDraft);
        if (pqcTaskMapper.updateDraftPatrolItemQuantities(task.getId(), activeOrderId, draftJson) != 1) {
            throw exception(PRO_FRONTLINE_PQC_TASK_STATUS_INVALID, task.getId(), task.getTaskStatus());
        }
        int previousQuantity = currentDraft.getOrDefault(itemCode, minimum);
        actionLog.record(loginUserId, activeOrderId, "PQC_PATROL_ITEM_QUANTITY_DRAFT_SAVE",
                Map.of("pqcTaskId", pqcTaskId, "itemCode", itemCode,
                        "previousQuantity", previousQuantity, "quantity", quantity));
        return Map.copyOf(nextDraft);
    }

    @jakarta.annotation.Resource
    private MesPqcSamplingRecalculation samplingRecalculation;

    private Map<String, MesQcSamplingPlan.Evidence> samplingForTotal(MesPqcInspectionTaskDO task, long total) {
        return samplingRecalculation.calculate(task, total);
    }

    private void applyCurrentStandardSamplingFallback(MesProcessPoolActiveOrderDO activeOrder,
                                                       MesProWorkOrderDO workOrder,
                                                       List<MesPqcInspectionTaskDO> tasks) {
        long total = defaultInspectionTotal(workOrder.getQuantity());
        List<Long> lockedVersionIds = MesPqcQaSources.requireVersionIds(activeOrder);
        for (MesPqcInspectionTaskDO task : tasks) {
            if (!samplingRecalculation.requiresCurrentStandardFallback(task)) continue;
            if (!lockedVersionIds.contains(task.getRegulationVersionId())) {
                throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
            }
            Map<String, MesQcSamplingPlan.Evidence> evidence = samplingRecalculation.calculate(task, total);
            Map<String, Integer> itemPlan = new LinkedHashMap<>(MesPqcInspectionItemPlan.requireItems(task));
            if (!itemPlan.keySet().equals(evidence.keySet())) {
                throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
            }
            evidence.forEach((itemCode, sampling) -> itemPlan.put(itemCode, sampling.inspectionQuantity()));
            task.setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan));
            task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
            task.setPlannedInspectionQuantity(itemPlan.values().stream().mapToInt(Integer::intValue).max().orElseThrow());
        }
    }

    static long defaultInspectionTotal(BigDecimal orderQuantity) {
        if (orderQuantity == null || orderQuantity.signum() <= 0 || orderQuantity.stripTrailingZeros().scale() > 0)
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "订单总数量必须是正整数");
        return orderQuantity.longValueExact();
    }

    private MesProcessPoolActiveOrderDO lockEditableInspectionOrder(Long loginUserId, Long activeOrderId, String action) {
        requirePqcEmployee(loginUserId, loginUserId);
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        var order = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (order == null || !"ACTIVE".equals(order.getActiveStatus()) || !"ACTIVE".equals(order.getBusinessStatus())
                || order.getReleaseDecisionId() != null) {
            throw exception(PRO_FRONTLINE_PQC_ACTIVE_ORDER_REQUIRED, activeOrderId, null);
        }
        nonconformanceReviewService.ensurePqcSubmissionNotFrozen(activeOrderId, order.getWorkOrderId(), action);
        if (roundReleaseStateService.findReleasedActiveOrderIdsForUpdate(List.of(activeOrderId)).contains(activeOrderId)
                || roundReleaseStateService.isReleaseApplicationLockedForUpdate(activeOrderId)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "放行申请已锁定，禁止调整检验轮次");
        }
        MesFrontlineExecutionStateGuard.requireOpenActiveOrder(order);
        MesFrontlineExecutionStateGuard.requireExecutableWorkOrder(
                workOrderMapper.selectByIdForUpdate(order.getWorkOrderId()), order.getTenantId());
        requireWorkOrder(order.getWorkOrderId());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_CANCEL_PATROL_ROUND")
    public void cancelPatrolRound(Long loginUserId, Long activeOrderId, LocalDate businessDate, Integer roundNo) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);

        lockEditableInspectionOrder(loginUserId, activeOrderId, "撤销巡检轮次");
        if (businessDate == null || businessDate.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")))
                || roundNo == null || roundNo <= 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "请选择有效巡检轮次");
        }
        var tasks = pqcTaskMapper.selectListByActiveOrderIdForUpdate(activeOrderId).stream()
                .filter(task -> Objects.equals(businessDate, task.getBusinessDate())
                        && "PATROL".equals(task.getInspectionType()) && roundNo.equals(task.getRoundNo())).toList();
        if (tasks.isEmpty() || tasks.stream().anyMatch(task -> !"PENDING".equals(task.getTaskStatus())
                || task.getSubmittedEventId() != null || StrUtil.isNotBlank(task.getSubmittedContentHash())
                || CollUtil.isNotEmpty(pqcPieceDetailMapper.selectListByTaskIdForUpdate(task.getId())))) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "只能撤销整轮均未提交的巡检，请刷新轮次状态");
        }
        var cancelledAt = LocalDateTime.now();
        for (var task : tasks) {
            if (pqcTaskMapper.updateById(new MesPqcInspectionTaskDO().setId(task.getId())
                    .setTaskStatus("CANCELLED").setCancelReason("确认撤销第 " + roundNo + " 轮巡检").setCancelledBy(loginUserId)
                    .setCancelledAt(cancelledAt)) != 1) throw new IllegalStateException("巡检撤销失败");
            handoffService.cancelPqcHandoff(task.getId(),loginUserId);
        }
        actionLog.record(loginUserId, activeOrderId, "PQC_PATROL_CANCEL",
                Map.of("businessDate", businessDate.toString(), "roundNo", roundNo, "taskCount", tasks.size()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_RESTORE_PATROL_ROUND")
    public void restorePatrolRound(Long loginUserId, Long activeOrderId, LocalDate businessDate, Integer roundNo) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);

        var order = lockEditableInspectionOrder(loginUserId, activeOrderId, "恢复巡检轮次");
        if (businessDate == null || businessDate.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")))
                || roundNo == null || roundNo <= 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "请选择有效巡检轮次");
        }
        var existing = pqcTaskMapper.selectListByActiveOrderIdForUpdate(activeOrderId);
        var tasks = existing.stream().filter(task -> Objects.equals(businessDate, task.getBusinessDate())
                && "PATROL".equals(task.getInspectionType())
                && roundNo.equals(task.getRoundNo())).toList();
        if (tasks.isEmpty() || tasks.stream().anyMatch(task -> !PQC_TASK_STATUS_CANCELLED.equals(task.getTaskStatus())
                || task.getSubmittedEventId() != null || StrUtil.isNotBlank(task.getSubmittedContentHash())
                || (task.getActualInspectionQuantity() != null && task.getActualInspectionQuantity() != 0)
                || CollUtil.isNotEmpty(pqcPieceDetailMapper.selectListByTaskIdForUpdate(task.getId())))) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "只能恢复整轮已撤销且未提交的巡检，请刷新轮次状态");
        }
        var processes = buildProcesses(order, existing);
        for (var task : tasks) {
            if (processes.stream().noneMatch(process -> Objects.equals(process.getRegulationVersionId(), task.getRegulationVersionId())
                    && Objects.equals(process.getQaProcessId(), task.getQaProcessId()))) {
                throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "本轮检验来源已不在当前订单快照中，不能恢复");
            }
            MesPqcInspectionItemPlan.require(task);
        }
        for (var task : tasks) {
            // Keep the original task, creation time, sampling plan and last cancellation audit fields.
            if (pqcTaskMapper.updateById(new MesPqcInspectionTaskDO().setId(task.getId())
                    .setTaskStatus(PQC_TASK_STATUS_PENDING)) != 1) {
                throw new IllegalStateException("巡检恢复失败");
            }
            handoffService.restorePqcHandoff(task.getId(),loginUserId);
        }
        actionLog.record(loginUserId, activeOrderId, "PQC_PATROL_RESTORE",
                Map.of("businessDate", businessDate.toString(), "roundNo", roundNo, "taskCount", tasks.size()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_CREATE_FINAL_INSPECTION")
    public void createFinalInspection(Long loginUserId, Long activeOrderId) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);

        var order = lockEditableInspectionOrder(loginUserId, activeOrderId, "新建末检");
        var existing = pqcTaskMapper.selectListByActiveOrderIdForUpdate(activeOrderId);
        int count = 0;
        int applicableCount = 0;
        for (var process : buildProcesses(order, existing)) {
            if (!Boolean.TRUE.equals(process.getFinalInspectionApplicable())) continue;
            applicableCount++;
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> finalItems = process.getInspectionItems().stream()
                    .filter(item -> item.getApplicableInspectionTypes().contains("FINAL")).toList();
            count += splitPendingGroupedPqcTask(existing, process, "FINAL", null, 1, finalItems, loginUserId);
            var rule = process.getInspectionTypeRules().stream().filter(r -> "FINAL".equals(r.getKey())
                    && Boolean.TRUE.equals(r.getRequired())).findFirst().orElseThrow(() ->
                    exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "末检工序缺少正式末检规则"));
            var version = versionMapper.selectById(process.getRegulationVersionId());
            if (version == null) throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "QA发布版本不存在");
            for (var item : process.getInspectionItems()) {
                if (!item.getApplicableInspectionTypes().contains("FINAL")) continue;
                boolean alreadyPresent = existing.stream().anyMatch(task ->
                        Objects.equals(task.getRegulationVersionId(), process.getRegulationVersionId())
                                && Objects.equals(task.getQaProcessId(), process.getQaProcessId())
                                && (Objects.equals(item.getItemCode(), task.getQaItemCode())
                                        || (StrUtil.isBlank(task.getQaItemCode())
                                        && !PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())))
                                && "FINAL".equals(task.getInspectionRuleKey())
                                && "FINAL".equals(task.getInspectionType()));
                if (alreadyPresent) continue;
                if (item.getFinalInspectionQuantity() == null || item.getFinalInspectionQuantity() <= 0)
                    throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "末检工序缺少正式抽样数量");
                Map<String, Integer> itemPlan = Map.of(item.getItemCode(), item.getFinalInspectionQuantity());
                var task = MesPqcInspectionTaskDO.builder().activeOrderId(activeOrderId).workOrderId(order.getWorkOrderId())
                        .routeId(order.getRouteId()).routeVersionId(order.getRouteVersionId())
                        .dccProjectCodeId(process.getDccProjectCodeId()).qaRegulationId(process.getRegulationId())
                        .regulationVersionId(process.getRegulationVersionId()).qaProcessId(process.getQaProcessId())
                        .qaRegulationVersionNo(version.getVersionNo()).qaItemCode(item.getItemCode()).inspectionRuleKey("FINAL")
                        .inspectionType("FINAL").shiftCode("FINAL").businessDate(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")))
                        .roundNo(1).plannedInspectionQuantity(item.getFinalInspectionQuantity())
                        .inspectionItemPlanJson(MesPqcInspectionItemPlan.encode(itemPlan)).actualInspectionQuantity(0)
                        .taskStatus("PENDING").simulated(order.getSimulated()).simulationStage(order.getSimulationStage())
                        .simulationRunId(order.getSimulationRunId()).build();
                if (pqcTaskMapper.insert(task) != 1) throw new IllegalStateException("末检创建失败");
                handoffService.pqcReady(task.getId(), loginUserId);
                existing.add(task);
                count++;
            }
        }
        if (applicableCount == 0) throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "当前订单没有开启末检的检验工序");
        if (count > 0) actionLog.record(loginUserId, activeOrderId, "PQC_FINAL_CREATE", Map.of("taskCount", count));
    }

    @Override
    public List<MesFrontlinePqcProcessRespVO> listProcessesByActiveOrder(Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrder(activeOrderId);
        var tasks = pqcTaskMapper.selectListByActiveOrderId(activeOrder.getId());
        var processes = buildProcesses(activeOrder, tasks);
        var latest = pqcTaskMapper.selectLatestSubmittedForWorkOrder(activeOrder.getWorkOrderId());
        var orderQuantity = requireWorkOrder(activeOrder.getWorkOrderId()).getQuantity();
        var byId = mapById(tasks, MesPqcInspectionTaskDO::getId);
        for (var process : processes) {
            for (var option : process.getPqcTaskOptions()) {
                if (!PQC_TASK_STATUS_PENDING.equals(option.getTaskStatus())) continue;
                var total = defaultInspectionTotal(orderQuantity);
                option.setInspectionTotal(total);
                option.setQuantitySourceEventId(latest == null ? null : latest.getSubmittedEventId());
                var task = byId.get(option.getPqcTaskId());
                // FIRST already has the fixed item quantities from the locked QA version.
                if ("FIRST".equals(task.getInspectionType())) continue;
                Map<String, MesQcSamplingPlan.Evidence> evidence;
                if ("PATROL".equals(task.getInspectionType())) {
                    evidence = samplingForTotal(task, total);
                } else {
                    // The published projection carries the item's shared sampling level. Fixed-only items retain
                    // their approved quantity; items with a sampling level use the lot size on initial load too.
                    Map<String, MesQcSamplingPlan.Rule> rules = new LinkedHashMap<>();
                    option.getInspectionItems().stream().filter(item -> item.getInspectionLevel() != null)
                            .forEach(item -> rules.put(item.getItemCode(),
                                    new MesQcSamplingPlan.Rule(item.getInspectionLevel(), item.getAql())));
                    evidence = MesPqcSamplingRecalculation.samplingForRules(task, total, rules);
                }
                if (!evidence.isEmpty()) {
                    option.getInspectionItems().forEach(item -> {
                        var sampling = evidence.get(item.getItemCode());
                        if (sampling != null) {
                            item.setSamplingEvidence(sampling);
                            item.setPlannedInspectionQuantity(sampling.inspectionQuantity());
                        }
                    });
                    option.setPlannedInspectionQuantity(option.getInspectionItems().stream()
                            .mapToInt(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getPlannedInspectionQuantity)
                            .max().orElseThrow());
                }
            }
        }
        return processes;
    }

    List<MesFrontlinePqcProcessRespVO> buildProcesses(MesProcessPoolActiveOrderDO activeOrder,
                                                    List<MesPqcInspectionTaskDO> activeOrderTasks) {
        MesProWorkOrderDO workOrder = requireWorkOrder(activeOrder.getWorkOrderId());
        MesProRouteDO route = requireRoute(activeOrder.getRouteId());
        List<MesQaInspectionRegulationPublishedVersionRespVO> qaSources =
                resolveLockedQaSources(activeOrder, workOrder);
        Map<Long, Set<Long>> qaProcessIdsByVersionId = qaSources.stream()
                .collect(Collectors.toMap(
                        MesQaInspectionRegulationPublishedVersionRespVO::getPublishedVersionId,
                        qaSource -> qaSource.getProcesses().stream()
                                .map(MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess::getQaProcessId)
                                .collect(Collectors.toCollection(LinkedHashSet::new)),
                        (left, right) -> {
                            left.addAll(right);
                            return left;
                        }, LinkedHashMap::new));
        Map<PqcSourceProcessIdentity, List<MesPqcInspectionTaskDO>> tasksByQaProcess = groupLockedTasksByQaProcess(
                activeOrderTasks, qaProcessIdsByVersionId);
        requireTasksBackedByLockedQa(activeOrder, qaProcessIdsByVersionId, tasksByQaProcess);
        applyCurrentStandardSamplingFallback(activeOrder, workOrder, activeOrderTasks);
        List<MesFrontlineProductionSubmitCandidate> productionSubmitCandidates = List.of();
        List<MesFrontlinePqcProcessRespVO> processes = new ArrayList<>();
        for (MesQaInspectionRegulationPublishedVersionRespVO qaSource : qaSources) {
            List<MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> inspectionTypeRules =
                    parseLockedInspectionTypeRules(qaSource);
            Map<String, MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> inspectionTypeRuleByKey =
                    inspectionTypeRules.stream().collect(Collectors.toMap(
                            MesFrontlinePqcProcessRespVO.QaInspectionTypeRule::getKey,
                            Function.identity(), (left, right) -> left, LinkedHashMap::new));
            for (MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess qaProcess
                    : qaSource.getProcesses()) {
                List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems =
                        buildPublishedInspectionItemResponses(qaProcess.getItems());
                List<MesPqcInspectionTaskDO> tasksForProcess = tasksByQaProcess.getOrDefault(
                        new PqcSourceProcessIdentity(qaSource.getPublishedVersionId(), qaProcess.getQaProcessId()),
                        List.of());
                Map<ProductionProcessIdentity, PqcRouteDeviceContext> routeDevicesByProcessIdentity = Map.of();
                boolean commonSource = REGULATION_SOURCE_TYPE_COMMON_PACKAGING.equals(
                        resolveRegulationSourceType(activeOrder, qaSource));
                if (commonSource) {
                    for (int index = 0; index < qaProcess.getItems().size(); index++) {
                        var source = qaProcess.getItems().get(index);
                        inspectionItems.stream().filter(item -> Objects.equals(item.getItemCode(), source.getItemCode()))
                                .findFirst().ifPresent(item -> {
                                    item.setEquipmentRequired(source.getEquipmentRequired());
                                    item.setEquipmentOptions(CollUtil.isEmpty(source.getEquipmentOptions()) ? List.of()
                                            : source.getEquipmentOptions().stream()
                                            .map(MesFrontlinePqcContextServiceImpl::toPqcEquipmentOptionRespVO).toList());
                                });
                    }
                }
                applyCurrentEquipmentOptions(qaSource.getDccProjectCodeId(),
                        qaSource.getPublishedVersionId(), inspectionItems, Map.of());
                if (inspectionItems.isEmpty()) {
                    throw exception(PRO_FRONTLINE_PQC_REGULATION_REQUIRED,
                            activeOrder.getId(), qaSource.getPublishedVersionId(), qaProcess.getQaProcessId());
                }
                processes.add(toPqcProcessRespVO(route, activeOrder, qaSource, qaProcess, inspectionItems,
                        tasksForProcess,
                        inspectionTypeRules, inspectionTypeRuleByKey, productionSubmitCandidates,
                        routeDevicesByProcessIdentity));
            }
        }
        return arrangePqcProcessDisplayOrder(processes);
    }

    private List<MesQaInspectionRegulationPublishedVersionRespVO> resolveLockedQaSources(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProWorkOrderDO workOrder) {
        MesQaInspectionRegulationPublishedVersionRespVO productQaSource =
                regulationService.getLockedVersionForOrder(
                        activeOrder.getDccProjectCodeId(), activeOrder.getQaRegulationId(),
                        activeOrder.getQaRegulationVersionId());
        requireLockedQaAggregate(activeOrder, productQaSource,
                activeOrder.getDccProjectCodeId(),
                activeOrder.getQaRegulationId(), activeOrder.getQaRegulationVersionId());
        List<MesQaInspectionRegulationPublishedVersionRespVO> qaSources = new ArrayList<>();
        qaSources.add(productQaSource);
        if (workOrder.getProductId() == null) {
            throw exception(PRO_FRONTLINE_PQC_REGULATION_REQUIRED,
                    activeOrder.getId(), activeOrder.getQaRegulationVersionId(), null);
        }
        qaSources.addAll(resolveLockedCommonQaSources(activeOrder));
        return qaSources;
    }

    private List<MesQaInspectionRegulationPublishedVersionRespVO> resolveLockedCommonQaSources(
            MesProcessPoolActiveOrderDO activeOrder) {
        Set<Long> commonRegulationVersionIds = new LinkedHashSet<>(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources.requireVersionIds(activeOrder));
        commonRegulationVersionIds.remove(activeOrder.getQaRegulationVersionId());
        if (commonRegulationVersionIds.isEmpty()) {
            return List.of();
        }
        List<MesQaInspectionRegulationPublishedVersionRespVO> commonSources = new ArrayList<>();
        for (Long regulationVersionId : commonRegulationVersionIds) {
            MesQaInspectionRegulationVersionDO version = versionMapper.selectById(regulationVersionId);
            MesQaInspectionRegulationDO regulation = version == null || version.getRegulationId() == null
                    ? null : regulationMapper.selectById(version.getRegulationId());
            if (regulation == null || version == null
                    || !Objects.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON,
                    regulation.getOwnerModule())
                    || !Objects.equals(regulation.getId(), version.getRegulationId())
                    || !LOCKED_QA_VERSION_STATUSES.contains(version.getLifecycleStatus())) {
                throw exception(PRO_FRONTLINE_PQC_REGULATION_REQUIRED,
                        activeOrder.getId(), regulationVersionId, null);
            }
            MesQaInspectionRegulationPublishedVersionRespVO commonQaSource =
                    regulationService.getLockedCommonVersionForOrder(regulation.getId(), regulationVersionId);
            requireLockedQaAggregate(activeOrder, commonQaSource, regulation.getDccProjectCodeId(),
                    regulation.getId(), regulationVersionId);
            commonSources.add(commonQaSource);
        }
        return commonSources;
    }

    @Override
    public List<MesFrontlinePqcProcessRespVO> listProcessesByActiveOrder(Long activeOrderId,
                                                                          Long loginUserId,
                                                                          Long actualEmployeeId) {
        List<MesFrontlinePqcProcessRespVO> processes = listProcessesByActiveOrder(activeOrderId);
        applyLastSelectedEquipmentDefaults(loginUserId, actualEmployeeId, processes);
        return processes;
    }

    private void applyLastSelectedEquipmentDefaults(Long loginUserId,
                                                    Long actualEmployeeId,
                                                    List<MesFrontlinePqcProcessRespVO> processes) {
        if (loginUserId == null || actualEmployeeId == null || CollUtil.isEmpty(processes)) {
            return;
        }
        requirePqcEmployee(loginUserId, actualEmployeeId);
        Map<String, MesPqcInspectionPieceDetailDO> latestByItemCode = new LinkedHashMap<>();
        for (MesFrontlinePqcProcessRespVO process : processes) {
            if (process == null || CollUtil.isEmpty(process.getInspectionItems())) {
                continue;
            }
            for (MesFrontlinePqcProcessRespVO.PqcInspectionItem item : process.getInspectionItems()) {
                applyLastSelectedEquipmentDefault(actualEmployeeId, latestByItemCode, item);
            }
            if (CollUtil.isNotEmpty(process.getPqcTaskOptions())) {
                for (MesFrontlinePqcProcessRespVO.PqcTaskOption taskOption : process.getPqcTaskOptions()) {
                    if (taskOption == null || CollUtil.isEmpty(taskOption.getInspectionItems())) {
                        continue;
                    }
                    for (MesFrontlinePqcProcessRespVO.PqcInspectionItem item : taskOption.getInspectionItems()) {
                        applyLastSelectedEquipmentDefault(actualEmployeeId, latestByItemCode, item);
                    }
                }
            }
        }
    }

    private void applyLastSelectedEquipmentDefault(Long actualEmployeeId,
                                                   Map<String, MesPqcInspectionPieceDetailDO> latestByItemCode,
                                                   MesFrontlinePqcProcessRespVO.PqcInspectionItem item) {
        if (item == null || StrUtil.isBlank(item.getItemCode()) || CollUtil.isEmpty(item.getEquipmentOptions())) {
            return;
        }
        MesPqcInspectionPieceDetailDO latestDetail = latestByItemCode.computeIfAbsent(item.getItemCode(),
                itemCode -> pqcPieceDetailMapper.selectLatestSelectedEquipmentByActualEmployeeAndItemCode(
                        actualEmployeeId, itemCode));
        if (latestDetail == null || latestDetail.getSelectedEquipmentId() == null
                || StrUtil.isBlank(latestDetail.getSelectedEquipmentNumber())) {
            return;
        }
        boolean stillConfigured = item.getEquipmentOptions().stream().anyMatch(option ->
                Objects.equals(option.getEquipmentId(), latestDetail.getSelectedEquipmentId())
                        && Objects.equals(option.getEquipmentNumber(),
                        latestDetail.getSelectedEquipmentNumber()));
        if (!stillConfigured) {
            return;
        }
        item.setLastSelectedEquipmentId(latestDetail.getSelectedEquipmentId());
        item.setLastSelectedEquipmentNumber(latestDetail.getSelectedEquipmentNumber());
    }

    private MesFrontlinePqcProcessRespVO toPqcProcessRespVO(
            MesProRouteDO route,
            MesProcessPoolActiveOrderDO activeOrder,
            MesQaInspectionRegulationPublishedVersionRespVO qaSource,
            MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess qaProcess,
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems,
            List<MesPqcInspectionTaskDO> tasksForProcess,
            List<MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> inspectionTypeRules,
            Map<String, MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> inspectionTypeRuleByKey,
            List<MesFrontlineProductionSubmitCandidate> productionSubmitCandidates,
            Map<ProductionProcessIdentity, PqcRouteDeviceContext> routeDevicesByProcessIdentity) {
        List<MesFrontlinePqcProcessRespVO.PqcTaskOption> taskOptions = buildTaskOptions(
                activeOrder, qaSource.getPublishedVersionId(), qaSource.getFinalInspectionApplicable(),
                qaProcess.getQaProcessId(), inspectionItems, tasksForProcess,
                inspectionTypeRuleByKey, routeDevicesByProcessIdentity);
        MesFrontlinePqcProcessRespVO.PqcTaskSummary taskSummary = buildTaskSummary(tasksForProcess);

        MesFrontlinePqcProcessRespVO respVO = new MesFrontlinePqcProcessRespVO();
        respVO.setRouteId(route.getId());
        respVO.setRouteCode(route.getCode());
        respVO.setRouteName(route.getName());
        respVO.setDccProjectCodeId(qaSource.getDccProjectCodeId());
        respVO.setRegulationId(qaSource.getRegulationId());
        respVO.setRegulationCode(qaSource.getRegulationCode());
        respVO.setRegulationName(qaSource.getRegulationName());
        String regulationSourceType = resolveRegulationSourceType(activeOrder, qaSource);
        respVO.setRegulationSourceType(regulationSourceType);
        respVO.setRegulationVersionId(qaSource.getPublishedVersionId());
        respVO.setQaProcessId(qaProcess.getQaProcessId());
        respVO.setQaProcessCode(qaProcess.getProcessCode());
        respVO.setQaProcessName(resolveQaProcessDisplayName(regulationSourceType, qaProcess.getProcessName()));
        respVO.setQaProcessSort(qaProcess.getSort());
        respVO.setActiveOrderId(activeOrder.getId());
        respVO.setFinalInspectionApplicable(inspectionItems.stream()
                .anyMatch(item -> item.getApplicableInspectionTypes().contains("FINAL")));
        respVO.setInspectionTypeRules(inspectionTypeRules);
        respVO.setInspectionItems(inspectionItems);
        respVO.setTaskSummary(taskSummary);
        respVO.setPqcTaskOptions(taskOptions);
        respVO.setProductionSubmitCandidates(productionSubmitCandidates.stream()
                .map(MesFrontlinePqcContextServiceImpl::toProductionSubmitCandidateRespVO)
                .toList());
        return respVO;
    }

    private List<MesFrontlinePqcProcessRespVO.PqcTaskOption> buildTaskOptions(
            MesProcessPoolActiveOrderDO activeOrder,
            Long regulationVersionId,
            Boolean finalInspectionApplicable,
            Long qaProcessId,
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems,
            List<MesPqcInspectionTaskDO> tasks,
            Map<String, MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> inspectionTypeRuleByKey,
            Map<ProductionProcessIdentity, PqcRouteDeviceContext> routeDevicesByProcessIdentity) {
        List<MesPqcInspectionTaskDO> pendingTasks = tasks.stream()
                .filter(task -> PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus()))
                .toList();
        List<MesFrontlinePqcTaskOverlay.ExpectedTaskIdentity> expectedTasks = pendingTasks.stream()
                .map(task -> new MesFrontlinePqcTaskOverlay.ExpectedTaskIdentity(
                        activeOrder.getId(), task.getRouteProcessId(), task.getProcessId(), regulationVersionId, qaProcessId,
                        task.getQaItemCode(), task.getInspectionRuleKey(), task.getInspectionType(), task.getBusinessDate(),
                        task.getShiftCode(), task.getRoundNo(), finalInspectionApplicable,
                        task.getPlannedInspectionQuantity(),
                        toOverlayInspectionItems(inspectionItems, task), task.getInspectionGroupNo()))
                .toList();
        Set<Long> overlaidPendingTaskIds = MesFrontlinePqcTaskOverlay
                .fromExpectedTasks(expectedTasks, pendingTasks).stream()
                .map(MesFrontlinePqcTaskOverlay::pqcTaskOption)
                .map(MesFrontlinePqcTaskOption::pqcTaskId)
                .collect(Collectors.toSet());
        if (overlaidPendingTaskIds.size() != pendingTasks.size()) {
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH,
                    "activeOrderId=" + activeOrder.getId() + "，regulationVersionId="
                            + regulationVersionId + "，qaProcessId=" + qaProcessId);
        }
        return tasks.stream()
                .map(task -> {
                    var option = toPqcTaskOptionRespVO(task, finalInspectionApplicable,
                        inspectionItems, inspectionTypeRuleByKey.get(task.getInspectionRuleKey()),
                        routeDevicesByProcessIdentity);
                    if (PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                            || "CONFIRMED".equals(task.getTaskStatus())) {
                        var event = requireUniqueSubmittedEvent(task);
                        var payload = JSONObject.parseObject(event.getRawPayload());
                        option.setInspectionTotal(payload.getLong("inspectionTotal"));
                        option.setQuantitySourceEventId(payload.getLong("quantitySourceEventId"));
                        option.setSubmittedDate(event.getServerSubmitTime().toLocalDate());
                        option.setSubmittedAt(event.getServerSubmitTime());
                        Map<String, Object> signatureSnapshot = JsonUtils.parseObject(
                                event.getSignatureSnapshot(), Map.class);
                        if (signatureSnapshot == null
                                || !Objects.equals(String.valueOf(task.getId()),
                                        String.valueOf(signatureSnapshot.get("pqcTaskId")))
                                || !Objects.equals(String.valueOf(event.getActualEmployeeId()),
                                        String.valueOf(signatureSnapshot.get("actorId")))
                                || !MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT
                                        .equals(signatureSnapshot.get("actionType"))) {
                            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                                    "pqcTask.signatureSnapshot taskId=" + task.getId());
                        }
                        String performedBy = MesFrontlineAuditIdentity.persistedPqc(
                                signatureSnapshot.get("performedBy"), event.getActualEmployeeId());
                        Map<String, Object> persistedIdentity = JsonUtils.parseObject(performedBy, Map.class);
                        option.setSubmittedByName(String.valueOf(persistedIdentity.get("displayName")));
                        option.setSubmittedInspection(buildSubmittedInspection(task, event,
                                pqcPieceDetailMapper.selectListByTaskId(task.getId())));
                        var reviewProjection = pqcReviewHistoryReader.read(activeOrder, task, event);
                        option.setReviewHistory(reviewProjection.reviewHistory());
                        option.setCurrentReviewStatus(reviewProjection.currentReviewStatus());
                    }
                    return option;
                })
                .sorted(Comparator
                        .comparing(MesFrontlinePqcProcessRespVO.PqcTaskOption::getBusinessDate)
                        .thenComparingInt(MesFrontlinePqcProcessRespVO.PqcTaskOption::getRuleSort)
                        .thenComparing(MesFrontlinePqcProcessRespVO.PqcTaskOption::getRoundNo)
                        .thenComparing(MesFrontlinePqcProcessRespVO.PqcTaskOption::getPqcTaskId))
                .toList();
    }

    private static MesFrontlinePqcProcessRespVO.PqcTaskOption toPqcTaskOptionRespVO(
            MesPqcInspectionTaskDO task,
            Boolean finalInspectionApplicable,
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems,
            MesFrontlinePqcProcessRespVO.QaInspectionTypeRule inspectionTypeRule,
            Map<ProductionProcessIdentity, PqcRouteDeviceContext> routeDevicesByProcessIdentity) {
        RuleIdentity ruleIdentity = PQC_RULE_IDENTITIES.get(task.getInspectionRuleKey());
        if (ruleIdentity == null || inspectionTypeRule == null
                || !Objects.equals(task.getInspectionRuleKey(), inspectionTypeRule.getKey())) {
            log.warn("PQC task rule identity mismatch while rebuilding context: task={}, "
                            + "inspectionRuleKey={}, inspectionType={}, shiftCode={}, resolvedRuleKey={}",
                    pqcTaskDiagnosticText(task), task.getInspectionRuleKey(), task.getInspectionType(),
                    task.getShiftCode(), inspectionTypeRule == null ? null : inspectionTypeRule.getKey());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        MesFrontlinePqcProcessRespVO.PqcTaskOption option = new MesFrontlinePqcProcessRespVO.PqcTaskOption();
        option.setPqcTaskId(task.getId());
        option.setRouteProcessId(task.getRouteProcessId());
        option.setProcessId(task.getProcessId());
        option.setRegulationVersionId(task.getRegulationVersionId());
        option.setQaProcessId(task.getQaProcessId());
        option.setQaItemCode(task.getQaItemCode());
        option.setInspectionRuleKey(task.getInspectionRuleKey());
        option.setTaskStatus(task.getTaskStatus());
        option.setRuleSort(ruleIdentity.ruleSort());
        option.setInspectionTypeRule(inspectionTypeRule);
        option.setFinalInspectionApplicable(finalInspectionApplicable);
        option.setInspectionType(task.getInspectionType());
        option.setBusinessDate(task.getBusinessDate());
        option.setShiftCode(task.getShiftCode());
        option.setRoundNo(task.getRoundNo());
        option.setInspectionGroupNo(task.getInspectionGroupNo());
        option.setCreateTime(task.getCreateTime());
        option.setCancelReason(task.getCancelReason());
        option.setSubmittedEventId(task.getSubmittedEventId());
        option.setSubmittedContentHash(task.getSubmittedContentHash());
        option.setPlannedInspectionQuantity(task.getPlannedInspectionQuantity());
        List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> taskInspectionItems = inspectionItems.stream()
                .filter(item -> inspectionItemBelongsToTask(task, item.getItemCode(),
                        item.getApplicableInspectionTypes()))
                .toList();
        Map<String, Integer> itemPlan = MesPqcInspectionItemPlan.require(task);
        option.setDraftInspectionItemQuantities(
                MesPqcInspectionItemPlan.requireDraftQuantities(task, itemPlan));
        Set<String> resolvedItemCodes = taskInspectionItems.stream()
                .map(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getItemCode)
                .collect(Collectors.toSet());
        if (!itemPlan.keySet().equals(resolvedItemCodes)) {
            log.warn("PQC task inspection item scope mismatch while rebuilding context: task={}, "
                            + "frozenPlanItemCodes={}, resolvedQaItemCodes={}, qaItemCode={}, inspectionType={}",
                    pqcTaskDiagnosticText(task), itemPlan.keySet(), resolvedItemCodes, task.getQaItemCode(),
                    task.getInspectionType());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> copies = copyInspectionItemsWithDeviceParameters(
                taskInspectionItems, new PqcRouteDeviceContext(null, Set.of(), Map.of()));
        Map<String, MesQcSamplingPlan.Evidence> evidence =
                MesPqcInspectionItemPlan.requireSampling(task);
        copies.forEach(item -> {
            item.setPlannedInspectionQuantity(itemPlan.get(item.getItemCode()));
            item.setSamplingEvidence(evidence.get(item.getItemCode()));
        });
        option.setInspectionItems(copies);
        if (option.getInspectionItems().isEmpty()) {
            throw exception(PRO_FRONTLINE_PQC_REGULATION_REQUIRED,
                    task.getActiveOrderId(), task.getRegulationVersionId(), task.getQaProcessId());
        }
        return option;
    }

    static MesFrontlinePqcProcessRespVO.SubmittedInspection buildSubmittedInspection(
            MesPqcInspectionTaskDO task, MesProProcessPoolEventDO event,
            List<MesPqcInspectionPieceDetailDO> details) {
        JSONObject payload = JSONObject.parseObject(event.getRawPayload());
        Integer scrapQuantity = payload == null ? null : payload.getInteger("scrapQuantity");
        if (task.getActualInspectionQuantity() == null || scrapQuantity == null || details.isEmpty()
                || details.stream().anyMatch(detail -> !Objects.equals(task.getId(), detail.getTaskId()))) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcSubmittedInspection taskId=" + task.getId());
        }
        Map<String, List<MesPqcInspectionPieceDetailDO>> byItem = details.stream()
                .sorted(Comparator.comparing(MesPqcInspectionPieceDetailDO::getSampleNo))
                .collect(Collectors.groupingBy(MesPqcInspectionPieceDetailDO::getItemCode,
                        LinkedHashMap::new, Collectors.toList()));
        MesFrontlinePqcProcessRespVO.SubmittedInspection result =
                new MesFrontlinePqcProcessRespVO.SubmittedInspection();
        result.setActualInspectionQuantity(task.getActualInspectionQuantity());
        result.setScrapQuantity(scrapQuantity);
        result.setItems(byItem.entrySet().stream().map(entry -> {
            MesFrontlinePqcProcessRespVO.SubmittedInspectionItem item =
                    new MesFrontlinePqcProcessRespVO.SubmittedInspectionItem();
            item.setItemCode(entry.getKey());
            item.setSelectedEquipmentNumber(entry.getValue().get(0).getSelectedEquipmentNumber());
            item.setSampleValues(entry.getValue().stream()
                    .map(MesPqcInspectionPieceDetailDO::getMeasuredValue).toList());
            return item;
        }).toList());
        return result;
    }

    private static List<MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> parseLockedInspectionTypeRules(
            MesQaInspectionRegulationPublishedVersionRespVO qaSource) {
        List<MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule> sourceRules =
                qaSource.getInspectionTypeRules();
        if (sourceRules == null || sourceRules.size() != PQC_RULE_IDENTITIES.size()) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "lockedQaInspectionTypeRules regulationVersionId=" + qaSource.getPublishedVersionId());
        }
        Map<String, MesFrontlinePqcProcessRespVO.QaInspectionTypeRule> rulesByKey = new LinkedHashMap<>();
        for (MesQaInspectionRegulationPublishedVersionRespVO.InspectionTypeRule source : sourceRules) {
            RuleIdentity identity = source == null ? null : PQC_RULE_IDENTITIES.get(source.getKey());
            if (identity == null || !Objects.equals(identity.inspectionType(), source.getInspectionType())
                    || rulesByKey.containsKey(source.getKey())) {
                throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                        "lockedQaInspectionTypeRules regulationVersionId=" + qaSource.getPublishedVersionId());
            }
            MesFrontlinePqcProcessRespVO.QaInspectionTypeRule rule =
                    new MesFrontlinePqcProcessRespVO.QaInspectionTypeRule();
            rule.setKey(source.getKey());
            rule.setInspectionType(source.getInspectionType());
            rule.setLabel(source.getLabel());
            rule.setRoundLabel(source.getRoundLabel());
            rule.setRequired(source.getRequired());
            rule.setFixedQuantity(source.getFixedQuantity());
            rule.setNotApplicableReason(source.getNotApplicableReason());
            rule.setTaskRule(source.getTaskRule());
            rule.setReleaseGate(source.getReleaseGate());
            rulesByKey.put(rule.getKey(), rule);
        }
        if (!rulesByKey.keySet().equals(PQC_RULE_IDENTITIES.keySet())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "lockedQaInspectionTypeRules regulationVersionId=" + qaSource.getPublishedVersionId());
        }
        return rulesByKey.values().stream()
                .sorted(Comparator.comparingInt(rule -> PQC_RULE_IDENTITIES.get(rule.getKey()).ruleSort()))
                .toList();
    }

    private static MesFrontlinePqcProcessRespVO.PqcTaskSummary buildTaskSummary(
            List<MesPqcInspectionTaskDO> tasks) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : PQC_TASK_STATUSES) {
            counts.put(status, 0);
        }
        for (MesPqcInspectionTaskDO task : tasks) {
            counts.compute(task.getTaskStatus(), (status, count) -> count + 1);
        }
        MesFrontlinePqcProcessRespVO.PqcTaskSummary summary =
                new MesFrontlinePqcProcessRespVO.PqcTaskSummary();
        summary.setTotalCount(tasks.size());
        summary.setPendingCount(counts.get(PQC_TASK_STATUS_PENDING));
        summary.setSubmittedCount(counts.get(PQC_TASK_STATUS_SUBMITTED));
        summary.setConfirmedCount(counts.get(PQC_TASK_STATUS_CONFIRMED));
        summary.setCancelledCount(counts.get(PQC_TASK_STATUS_CANCELLED));
        if (tasks.isEmpty()) {
            summary.setState(MesFrontlinePqcTaskOverlay.STATUS_NOT_CREATED);
        } else if (counts.values().stream().filter(count -> count > 0).count() > 1) {
            summary.setState("MIXED");
        } else {
            summary.setState(tasks.get(0).getTaskStatus());
        }
        return summary;
    }

    private static List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> buildPublishedInspectionItemResponses(
            List<MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem> items) {
        if (CollUtil.isEmpty(items)) {
            return List.of();
        }
        return items.stream()
                .map(MesFrontlinePqcContextServiceImpl::buildPublishedInspectionItemResponse)
                .sorted(Comparator.comparing(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getItemSort)
                        .thenComparing(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getItemCode))
                .toList();
    }

    private static MesFrontlinePqcProcessRespVO.PqcInspectionItem buildPublishedInspectionItemResponse(
            MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem source) {
        if (source == null || CollUtil.isEmpty(source.getApplicableInspectionTypes())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "lockedQaInspectionItem");
        }
        MesFrontlinePqcProcessRespVO.PqcInspectionItem item =
                new MesFrontlinePqcProcessRespVO.PqcInspectionItem();
        item.setItemSort(source.getItemSort());
        item.setItemCode(source.getItemCode());
        item.setItemName(source.getItemName());
        item.setInspectionMethod(source.getInspectionMethod());
        item.setStandardText(source.getStandardText());
        item.setInspectionTool(source.getInspectionTool());
        item.setEquipmentUnboundReason(source.getEquipmentUnboundReason());
        item.setSamplingPlanText(source.getSamplingPlanText());
        item.setStandardLowerLimit(source.getStandardLowerLimit());
        item.setStandardUpperLimit(source.getStandardUpperLimit());
        item.setStandardUnit(source.getStandardUnit());
        item.setStandardPrecision(source.getStandardPrecision());
        item.setEquipmentRequired(null);
        item.setResultType(source.getResultType());
        item.setApplicableInspectionTypes(source.getApplicableInspectionTypes());
        item.setFirstInspectionQuantity(source.getFirstInspectionQuantity());
        item.setFinalInspectionQuantity(source.getFinalInspectionQuantity());
        item.setInspectionLevel(source.getInspectionLevel());
        item.setAql(source.getAql());
        item.setCritical(source.getCritical());
        item.setFailureRule(source.getFailureRule());
        item.setSourceNote(source.getSourceNote());
        item.setSourceOriginalPage(source.getSourceOriginalPage());
        item.setSourceOriginalItem(source.getSourceOriginalItem());
        item.setSourceOriginalExcerpt(source.getSourceOriginalExcerpt());
        item.setSourceOriginalMethod(source.getSourceOriginalMethod());
        item.setEquipmentOptions(List.of());
        return item;
    }

    private void applyCurrentEquipmentOptions(
            Long dccProjectCodeId,
            Long regulationVersionId,
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems,
            Map<Long, List<MesFrontlinePqcProcessRespVO.PqcDeviceParameter>> parametersByDeviceId) {
        if (CollUtil.isEmpty(inspectionItems)) {
            return;
        }
        List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> dynamicItems = inspectionItems.stream()
                .filter(item -> !Boolean.FALSE.equals(item.getEquipmentRequired())
                        && (CollUtil.isEmpty(item.getEquipmentOptions())
                        || StrUtil.isNotBlank(item.getEquipmentUnboundReason()))).toList();
        Map<String, List<MesPqcItemEquipmentOption>> optionsByItemCode = dynamicItems.isEmpty() ? Map.of() :
                pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                        dccProjectCodeId, regulationVersionId,
                        dynamicItems.stream()
                                .map(MesFrontlinePqcProcessRespVO.PqcInspectionItem::getItemCode)
                                .filter(StrUtil::isNotBlank)
                                .toList());
        inspectionItems.forEach(item -> {
            if (Boolean.FALSE.equals(item.getEquipmentRequired())) {
                return;
            }
            // 通用正式快照的已绑定设备是执行依据；明确待绑定项目仍按动态配置补齐。
            if (CollUtil.isNotEmpty(item.getEquipmentOptions()) && StrUtil.isBlank(item.getEquipmentUnboundReason())) {
                item.setEquipmentRequired(true);
                return;
            }
            List<MesPqcItemEquipmentOption> options =
                    optionsByItemCode.getOrDefault(item.getItemCode(), List.of());
            requireEquipmentReady(item.getItemName(), item.getEquipmentUnboundReason(), options);
            List<MesFrontlinePqcProcessRespVO.PqcEquipmentOption> responseOptions = options.stream()
                    .map(option -> toPqcEquipmentOptionRespVO(option, parametersByDeviceId))
                    .toList();
            item.setEquipmentRequired(!responseOptions.isEmpty());
            item.setEquipmentOptions(responseOptions);
        });
    }

    private static List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> copyInspectionItemsWithDeviceParameters(
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> sourceItems,
            PqcRouteDeviceContext routeDeviceContext) {
        return sourceItems.stream().map(source -> {
            MesFrontlinePqcProcessRespVO.PqcInspectionItem target = new MesFrontlinePqcProcessRespVO.PqcInspectionItem();
            target.setItemSort(source.getItemSort());
            target.setItemCode(source.getItemCode());
            target.setItemName(source.getItemName());
            target.setInspectionMethod(source.getInspectionMethod());
            target.setStandardText(source.getStandardText());
            target.setInspectionTool(source.getInspectionTool());
            target.setEquipmentUnboundReason(source.getEquipmentUnboundReason());
            target.setSamplingPlanText(source.getSamplingPlanText());
            target.setStandardLowerLimit(source.getStandardLowerLimit());
            target.setStandardUpperLimit(source.getStandardUpperLimit());
            target.setStandardUnit(source.getStandardUnit());
            target.setStandardPrecision(source.getStandardPrecision());
            target.setResultType(source.getResultType());
            target.setApplicableInspectionTypes(source.getApplicableInspectionTypes());
            target.setFirstInspectionQuantity(source.getFirstInspectionQuantity());
            target.setFinalInspectionQuantity(source.getFinalInspectionQuantity());
            target.setInspectionLevel(source.getInspectionLevel());
            target.setAql(source.getAql());
            target.setCritical(source.getCritical());
            target.setFailureRule(source.getFailureRule());
            target.setSourceNote(source.getSourceNote());
            target.setSourceOriginalPage(source.getSourceOriginalPage());
            target.setSourceOriginalItem(source.getSourceOriginalItem());
            target.setSourceOriginalExcerpt(source.getSourceOriginalExcerpt());
            target.setSourceOriginalMethod(source.getSourceOriginalMethod());
            target.setLastSelectedEquipmentId(source.getLastSelectedEquipmentId());
            target.setLastSelectedEquipmentNumber(source.getLastSelectedEquipmentNumber());
            List<MesFrontlinePqcProcessRespVO.PqcEquipmentOption> equipmentOptions = (source.getEquipmentOptions() == null
                    ? List.<MesFrontlinePqcProcessRespVO.PqcEquipmentOption>of()
                    : source.getEquipmentOptions()).stream()
                    .map(option -> copyEquipmentOptionWithParameters(
                            option, routeDeviceContext.parametersByDeviceCode()))
                    .toList();
            target.setEquipmentRequired(!equipmentOptions.isEmpty());
            target.setEquipmentOptions(equipmentOptions);
            return target;
        }).toList();
    }

    private static MesFrontlinePqcProcessRespVO.PqcEquipmentOption copyEquipmentOptionWithParameters(
            MesFrontlinePqcProcessRespVO.PqcEquipmentOption source,
            Map<String, List<MesFrontlinePqcProcessRespVO.PqcDeviceParameter>> parametersByDeviceCode) {
        MesFrontlinePqcProcessRespVO.PqcEquipmentOption target =
                new MesFrontlinePqcProcessRespVO.PqcEquipmentOption();
        target.setEquipmentId(source.getEquipmentId());
        target.setEquipmentCode(source.getEquipmentCode());
        target.setEquipmentName(source.getEquipmentName());
        target.setEquipmentNumber(source.getEquipmentNumber());
        target.setDefaultFlag(source.getDefaultFlag());
        target.setSort(source.getSort());
        target.setParameters(parametersByDeviceCode.getOrDefault(
                normalizeEquipmentCode(source.getEquipmentCode()), List.of()));
        return target;
    }

    private static List<MesFrontlinePqcInspectionItem> toOverlayInspectionItems(
            List<MesFrontlinePqcProcessRespVO.PqcInspectionItem> inspectionItems,
            MesPqcInspectionTaskDO task) {
        return inspectionItems.stream()
                .filter(item -> inspectionItemBelongsToTask(task, item.getItemCode(),
                        item.getApplicableInspectionTypes()))
                .map(item -> new MesFrontlinePqcInspectionItem(
                        item.getItemCode(), item.getItemName(), item.getInspectionMethod(),
                        item.getStandardText(), item.getInspectionTool(), item.getSamplingPlanText(),
                        item.getStandardLowerLimit(), item.getStandardUpperLimit(), item.getStandardUnit(),
                        item.getStandardPrecision(), item.getEquipmentRequired(), item.getResultType(),
                        item.getEquipmentOptions().stream()
                                .map(option -> new MesFrontlinePqcInspectionItem.EquipmentOption(
                                        option.getEquipmentId(), option.getEquipmentCode(),
                                        option.getEquipmentName(), option.getEquipmentNumber(),
                                        option.getDefaultFlag(), option.getSort()))
                                .toList()))
                .toList();
    }


    private static MesFrontlinePqcProcessRespVO.ProductionSubmitCandidate toProductionSubmitCandidateRespVO(
            MesFrontlineProductionSubmitCandidate candidate) {
        MesFrontlinePqcProcessRespVO.ProductionSubmitCandidate respVO =
                new MesFrontlinePqcProcessRespVO.ProductionSubmitCandidate();
        respVO.setEventId(candidate.eventId());
        respVO.setServerSubmitTime(candidate.serverSubmitTime());
        respVO.setActiveOrderId(candidate.activeOrderId());
        respVO.setRouteProcessId(candidate.routeProcessId());
        respVO.setProcessId(candidate.processId());
        return respVO;
    }

    private static void requireLockedQaAggregate(
            MesProcessPoolActiveOrderDO activeOrder,
            MesQaInspectionRegulationPublishedVersionRespVO qaSource,
            Long expectedDccProjectCodeId,
            Long expectedRegulationId,
            Long expectedRegulationVersionId) {
        requirePositive(activeOrder.getDccProjectCodeId(), "activeOrder.dccProjectCodeId");
        // 产品规程的项目来自已校验的订单；通用规程以锁定规程/版本标识，允许无产品项目。
        if (expectedDccProjectCodeId != null) {
            requirePositive(expectedDccProjectCodeId, "expectedDccProjectCodeId");
        }
        requirePositive(expectedRegulationId, "expectedRegulationId");
        requirePositive(expectedRegulationVersionId, "expectedRegulationVersionId");
        if (qaSource == null
                || !Objects.equals(expectedDccProjectCodeId, qaSource.getDccProjectCodeId())
                || !Objects.equals(expectedRegulationId, qaSource.getRegulationId())
                || !Objects.equals(expectedRegulationVersionId, qaSource.getPublishedVersionId())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "lockedQaAggregate activeOrderId=" + activeOrder.getId());
        }
        if (CollUtil.isEmpty(qaSource.getProcesses())) {
            throw exception(PRO_FRONTLINE_PQC_ROUTE_PROCESS_EMPTY,
                    activeOrder.getWorkOrderId(), activeOrder.getRouteId());
        }
        Set<Long> processIds = new LinkedHashSet<>();
        for (MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess process : qaSource.getProcesses()) {
            if (process == null || process.getQaProcessId() == null
                    || StrUtil.isBlank(process.getProcessCode()) || StrUtil.isBlank(process.getProcessName())
                    || process.getSort() == null || !processIds.add(process.getQaProcessId())
                    || CollUtil.isEmpty(process.getItems())) {
                throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                        "lockedQaProcess regulationVersionId=" + qaSource.getPublishedVersionId());
            }
            for (MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem item : process.getItems()) {
                if (item == null || StrUtil.isBlank(item.getItemCode())
                        || CollUtil.isEmpty(item.getApplicableInspectionTypes())) {
                    throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                            "lockedQaInspectionItems regulationVersionId=" + qaSource.getPublishedVersionId()
                                    + "，qaProcessId=" + process.getQaProcessId());
                }
            }
        }
    }

    private static MesFrontlinePqcProcessRespVO.PqcEquipmentOption toPqcEquipmentOptionRespVO(
            MesFrontlinePqcInspectionItem.EquipmentOption option) {
        MesFrontlinePqcProcessRespVO.PqcEquipmentOption respVO =
                new MesFrontlinePqcProcessRespVO.PqcEquipmentOption();
        respVO.setEquipmentId(option.equipmentId());
        respVO.setEquipmentCode(option.equipmentCode());
        respVO.setEquipmentName(option.equipmentName());
        respVO.setEquipmentNumber(option.equipmentNumber());
        respVO.setDefaultFlag(option.defaultFlag());
        respVO.setSort(option.sort());
        return respVO;
    }

    private static MesFrontlinePqcProcessRespVO.PqcEquipmentOption toPqcEquipmentOptionRespVO(
            MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption option) {
        MesFrontlinePqcProcessRespVO.PqcEquipmentOption respVO =
                new MesFrontlinePqcProcessRespVO.PqcEquipmentOption();
        respVO.setEquipmentId(option.getEquipmentId());
        respVO.setEquipmentCode(option.getEquipmentCode());
        respVO.setEquipmentName(option.getEquipmentName());
        respVO.setEquipmentNumber(option.getEquipmentNumber());
        respVO.setDefaultFlag(option.getDefaultFlag());
        respVO.setSort(option.getSort());
        return respVO;
    }

    private static String resolveRegulationSourceType(
            MesProcessPoolActiveOrderDO activeOrder,
            MesQaInspectionRegulationPublishedVersionRespVO qaSource) {
        return Objects.equals(activeOrder.getQaRegulationId(), qaSource.getRegulationId())
                && Objects.equals(activeOrder.getQaRegulationVersionId(), qaSource.getPublishedVersionId())
                ? REGULATION_SOURCE_TYPE_PRODUCT_QA
                : REGULATION_SOURCE_TYPE_COMMON_PACKAGING;
    }

    private static List<MesFrontlinePqcProcessRespVO> arrangePqcProcessDisplayOrder(
            List<MesFrontlinePqcProcessRespVO> processes) {
        if (CollUtil.isEmpty(processes)) {
            return processes;
        }
        List<MesFrontlinePqcProcessRespVO> productProcesses = new ArrayList<>();
        List<MesFrontlinePqcProcessRespVO> commonPackagingProcesses = new ArrayList<>();
        for (MesFrontlinePqcProcessRespVO process : processes) {
            if (Objects.equals(REGULATION_SOURCE_TYPE_PRODUCT_QA, process.getRegulationSourceType())) {
                productProcesses.add(process);
                continue;
            }
            if (Objects.equals(REGULATION_SOURCE_TYPE_COMMON_PACKAGING, process.getRegulationSourceType())) {
                commonPackagingProcesses.add(process);
                continue;
            }
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcRegulationSourceType=" + process.getRegulationSourceType());
        }
        productProcesses.sort(Comparator
                .comparing(MesFrontlinePqcProcessRespVO::getQaProcessSort,
                        Comparator.nullsLast(Integer::compareTo))
                .thenComparing(MesFrontlinePqcProcessRespVO::getQaProcessId,
                        Comparator.nullsLast(Long::compareTo)));
        Integer productMaxSort = productProcesses.stream()
                .map(MesFrontlinePqcProcessRespVO::getQaProcessSort)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);
        int nextSort = productMaxSort;
        for (MesFrontlinePqcProcessRespVO process : commonPackagingProcesses) {
            process.setQaProcessSort(++nextSort);
        }
        List<MesFrontlinePqcProcessRespVO> orderedProcesses = new ArrayList<>(
                productProcesses.size() + commonPackagingProcesses.size());
        orderedProcesses.addAll(productProcesses);
        orderedProcesses.addAll(commonPackagingProcesses);
        return orderedProcesses;
    }

    private static String resolveQaProcessDisplayName(String regulationSourceType, String processName) {
        if (!Objects.equals(REGULATION_SOURCE_TYPE_COMMON_PACKAGING, regulationSourceType)) {
            return processName;
        }
        String normalized = StrUtil.trim(processName);
        if (Objects.equals("初包装", normalized) || Objects.equals("初包装过程检验规程", normalized)) {
            return "小包装";
        }
        if (Objects.equals("大中包装", normalized) || Objects.equals("大中包装过程检验规程", normalized)) {
            return "中大包装";
        }
        return processName;
    }

    private static MesFrontlinePqcProcessRespVO.PqcEquipmentOption toPqcEquipmentOptionRespVO(
            MesPqcItemEquipmentOption option) {
        return toPqcEquipmentOptionRespVO(option, Map.of());
    }

    private static MesFrontlinePqcProcessRespVO.PqcEquipmentOption toPqcEquipmentOptionRespVO(
            MesPqcItemEquipmentOption option,
            Map<Long, List<MesFrontlinePqcProcessRespVO.PqcDeviceParameter>> parametersByDeviceId) {
        MesFrontlinePqcProcessRespVO.PqcEquipmentOption respVO =
                new MesFrontlinePqcProcessRespVO.PqcEquipmentOption();
        respVO.setEquipmentId(option.equipmentId());
        respVO.setEquipmentCode(option.equipmentCode());
        respVO.setEquipmentName(option.equipmentName());
        respVO.setEquipmentNumber(option.equipmentNumber());
        respVO.setDefaultFlag(option.defaultFlag());
        respVO.setSort(option.sort());
        respVO.setParameters(parametersByDeviceId.getOrDefault(option.equipmentId(), List.of()));
        return respVO;
    }

    private static MesFrontlinePqcProcessRespVO.PqcDeviceParameter toPqcDeviceParameterRespVO(
            MesDeviceParameterSnapshotRule rule) {
        MesFrontlinePqcProcessRespVO.PqcDeviceParameter respVO =
                new MesFrontlinePqcProcessRespVO.PqcDeviceParameter();
        respVO.setParameterCode(rule.getParameterCode());
        respVO.setParameterName(rule.getParameterName());
        respVO.setUnit(rule.getUnit());
        respVO.setLowerLimit(rule.getLowerLimit());
        respVO.setUpperLimit(rule.getUpperLimit());
        respVO.setDefaultValue(rule.getDefaultValue());
        respVO.setValueType(rule.getValueType());
        respVO.setStandardText(rule.getStandardText());
        respVO.setOptionValues(parseOptionValues(rule.getOptionValuesJson()));
        respVO.setDefaultText(rule.getDefaultText());
        respVO.setDecimalScale(rule.getDecimalScale());
        return respVO;
    }

    private static List<String> parseOptionValues(String optionValuesJson) {
        if (StrUtil.isBlank(optionValuesJson)) {
            return List.of();
        }
        List<String> values = JsonUtils.parseArray(optionValuesJson, String.class);
        return values == null ? List.of() : values.stream()
                .filter(StrUtil::isNotBlank)
                .map(StrUtil::trim)
                .toList();
    }

    private static void requirePublishedRouteVersion(MesProcessPoolActiveOrderDO activeOrder,
                                                     MesProRouteVersionDO routeVersion) {
        // The active order already owns its frozen route and QA sources. Product bindings
        // can be added after publication and must not invalidate that execution identity.
        if (!isPublishedRouteVersion(activeOrder, routeVersion)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "activeOrder.routeVersion activeOrderId=" + activeOrder.getId()
                            + "，routeId=" + activeOrder.getRouteId()
                            + "，routeVersionId=" + activeOrder.getRouteVersionId());
        }
    }
    private static boolean isPublishedRouteVersion(MesProcessPoolActiveOrderDO activeOrder,
                                                   MesProRouteVersionDO routeVersion) {
        if (routeVersion == null || !Objects.equals(activeOrder.getRouteId(), routeVersion.getRouteId())) {
            return false;
        }
        return (Boolean.TRUE.equals(routeVersion.getActive())
                && "ACTIVE".equals(routeVersion.getLifecycleStatus()))
                || (Boolean.FALSE.equals(routeVersion.getActive())
                && "SUPERSEDED".equals(routeVersion.getLifecycleStatus()));
    }

    @Override
    public List<MesFrontlineEmployeeCandidate> listPqcEmployeeCandidates(Long loginUserId) {
        requireValue(loginUserId, "loginUserId");
        List<MesProcessPoolTeamLeaderScopeDO> scopes = scopeMapper.selectActiveScopesByLeaderType(LEADER_TYPE_PQC);
        Set<Long> userIds = new LinkedHashSet<>();
        // An enabled login user may sign their own PQC work without a team assignment.
        userIds.add(loginUserId);
        boolean loginUserIsLeader = scopes.stream().anyMatch(scope -> scope != null
                && Boolean.TRUE.equals(scope.getEnabled())
                && Objects.equals(scope.getLeaderUserId(), loginUserId));
        for (MesProcessPoolTeamLeaderScopeDO scope : scopes) {
            if (scope == null || !Boolean.TRUE.equals(scope.getEnabled())) {
                continue;
            }
            if (loginUserIsLeader && Objects.equals(scope.getLeaderUserId(), loginUserId)
                    && SCOPE_TYPE_EMPLOYEE.equals(scope.getScopeType()) && scope.getEmployeeUserId() != null) {
                userIds.add(scope.getEmployeeUserId());
            }
        }
        List<AdminUserRespDTO> users = adminUserApi.getUserList(userIds);
        if (CollUtil.isEmpty(users)) {
            throw exception(PRO_FRONTLINE_PQC_EMPLOYEE_NOT_BOUND, loginUserId);
        }
        Map<Long, MesFrontlineEmployeeCandidate> candidateByUserId = new LinkedHashMap<>();
        for (AdminUserRespDTO user : users) {
            if (user == null || user.getId() == null || !CommonStatusEnum.isEnable(user.getStatus())) {
                continue;
            }
            if (userIds.contains(user.getId())) {
                candidateByUserId.putIfAbsent(user.getId(),
                        new MesFrontlineEmployeeCandidate(user.getId(), user.getUsername(), user.getNickname()));
            }
        }
        if (!candidateByUserId.containsKey(loginUserId)) {
            throw exception(PRO_FRONTLINE_PQC_EMPLOYEE_NOT_BOUND, loginUserId);
        }
        return candidateByUserId.values().stream()
                .sorted(Comparator
                        .comparing((MesFrontlineEmployeeCandidate candidate) -> displayName(candidate),
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(MesFrontlineEmployeeCandidate::userId))
                .toList();
    }

    @Override
    public MesFrontlineEmployeeCandidate requirePqcEmployee(Long loginUserId, Long actualEmployeeId) {
        requireValue(loginUserId, "loginUserId");
        requireValue(actualEmployeeId, "actualEmployeeId");
        return listPqcEmployeeCandidates(loginUserId).stream()
                .filter(candidate -> Objects.equals(candidate.userId(), actualEmployeeId))
                .findFirst()
                .orElseThrow(() -> exception(PRO_FRONTLINE_PQC_EMPLOYEE_NOT_BOUND, actualEmployeeId));
    }

    @Override
    public MesFrontlinePqcEmployeeSwitchResult switchPqcActualEmployee(Long loginUserId, Long activeOrderId,
                                                                       Long regulationVersionId,
                                                                       Long qaProcessId, Long pqcTaskId,
                                                                       Long actualEmployeeId) {
        requireValue(loginUserId, "loginUserId");
        requirePqcEmployee(loginUserId, actualEmployeeId);
        MesPqcInspectionTaskDO task = pqcTaskMapper.selectById(pqcTaskId);
        boolean ownReturned = task != null && PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())
                && ownReturnService.listOwnReturned(loginUserId, "PQC").stream()
                .anyMatch(row -> Objects.equals(row.eventId(), task.getSubmittedEventId())
                        && Objects.equals(row.activeOrderId(), activeOrderId));
        List<String> mismatchFields = new ArrayList<>();
        if (task == null) {
            mismatchFields.add("taskMissing");
        } else {
            if (!PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus()) && !ownReturned) mismatchFields.add("taskStatus");
            if (!Objects.equals(activeOrderId, task.getActiveOrderId())) mismatchFields.add("activeOrderId");
            if (!Objects.equals(regulationVersionId, task.getRegulationVersionId())) mismatchFields.add("regulationVersionId");
            if (!Objects.equals(qaProcessId, task.getQaProcessId())) mismatchFields.add("qaProcessId");
        }
        if (!mismatchFields.isEmpty()) {
            log.warn("PQC employee switch identity rejected: loginUserId={}, actualEmployeeId={}, "
                            + "request(activeOrderId={}, regulationVersionId={}, qaProcessId={}, pqcTaskId={}), "
                            + "storedTask={}, mismatchFields={}",
                    loginUserId, actualEmployeeId, activeOrderId, regulationVersionId, qaProcessId, pqcTaskId,
                    pqcTaskDiagnosticText(task), mismatchFields);
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        List<MesFrontlinePqcProcessRespVO> processes = listProcessesByActiveOrder(activeOrderId);
        List<Long> rebuiltTaskIds = processes.stream()
                .filter(candidate -> Objects.equals(regulationVersionId, candidate.getRegulationVersionId())
                        && Objects.equals(qaProcessId, candidate.getQaProcessId()))
                .flatMap(candidate -> candidate.getPqcTaskOptions().stream())
                .map(MesFrontlinePqcProcessRespVO.PqcTaskOption::getPqcTaskId)
                .toList();
        MesFrontlinePqcProcessRespVO process = processes.stream()
                .filter(candidate -> Objects.equals(regulationVersionId, candidate.getRegulationVersionId())
                        && Objects.equals(qaProcessId, candidate.getQaProcessId())
                        && candidate.getPqcTaskOptions().stream().anyMatch(option ->
                        Objects.equals(pqcTaskId, option.getPqcTaskId())
                                && (PQC_TASK_STATUS_PENDING.equals(option.getTaskStatus())
                                    || (ownReturned && PQC_TASK_STATUS_SUBMITTED.equals(option.getTaskStatus())))))
                .findFirst().orElse(null);
        if (process == null) {
            log.warn("PQC employee switch task missing from rebuilt context: loginUserId={}, actualEmployeeId={}, "
                            + "request(activeOrderId={}, regulationVersionId={}, qaProcessId={}, pqcTaskId={}), "
                            + "storedTask={}, rebuiltTaskIdsForProcess={}",
                    loginUserId, actualEmployeeId, activeOrderId, regulationVersionId, qaProcessId, pqcTaskId,
                    pqcTaskDiagnosticText(task), rebuiltTaskIds);
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        MesFrontlinePqcTemplateDescriptor template = new MesFrontlinePqcTemplateDescriptor(
                FrontlineTemplateCodes.PQC_SIMPLIFIED, FrontlineTemplateTypes.PQC,
                process.getQaProcessId(), actualEmployeeId);
        return new MesFrontlinePqcEmployeeSwitchResult(loginUserId, actualEmployeeId, process.getRouteId(),
                process.getDccProjectCodeId(), process.getRegulationVersionId(), process.getQaProcessId(),
                false, template);
    }

    @Override
    public Optional<MesFrontlinePqcSubmitResult> getSubmittedPqcInspection(Long loginUserId, Long pqcTaskId) {
        requireValue(loginUserId, "loginUserId");
        requirePositive(pqcTaskId, "pqcTaskId");
        MesPqcInspectionTaskDO task = pqcTaskMapper.selectById(pqcTaskId);
        if (task == null || !PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())) {
            return Optional.empty();
        }
        MesProProcessPoolEventDO event = requireUniqueSubmittedEvent(task);
        requirePqcEmployee(loginUserId, event.getActualEmployeeId());
        return Optional.of(loadPqcSubmitResult(event.getId(), pqcTaskId, task.getSubmittedContentHash()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("PQC_SUBMIT_PQC_INSPECTION")
    public MesFrontlinePqcSubmitResult submitPqcInspection(Long loginUserId, MesFrontlinePqcSubmitCommand command) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("loginUserId", loginUserId);
        MesWorkflowDiagnostics.reference("actualEmployeeId", command == null ? null : command.getActualEmployeeId());
        MesWorkflowDiagnostics.reference("workOrderId", command == null ? null : command.getWorkOrderId());
        MesWorkflowDiagnostics.reference("activeOrderId", command == null ? null : command.getActiveOrderId());
        MesWorkflowDiagnostics.reference("pqcTaskId", command == null ? null : command.getPqcTaskId());
        MesWorkflowDiagnostics.reference("routeId", command == null ? null : command.getRouteId());
        log.info("PQC submit request identity received: loginUserId={}, pqcTaskId={}, activeOrderId={}, "
                        + "regulationVersionId={}, workOrderId={}, routeId={}, qaProcessId={}, inspectionType={}, "
                        + "businessDate={}, shiftCode={}, roundNo={}, actualEmployeeId={}, itemCodes={}",
                loginUserId, command == null ? null : command.getPqcTaskId(),
                command == null ? null : command.getActiveOrderId(),
                command == null ? null : command.getRegulationVersionId(),
                command == null ? null : command.getWorkOrderId(), command == null ? null : command.getRouteId(),
                command == null ? null : command.getQaProcessId(), command == null ? null : command.getInspectionType(),
                command == null ? null : command.getBusinessDate(), command == null ? null : command.getShiftCode(),
                command == null ? null : command.getRoundNo(), command == null ? null : command.getActualEmployeeId(),
                pqcSubmitItemCodes(command));

        requireValue(loginUserId, "loginUserId");
        MesWorkflowDiagnostics.stage("VALIDATE_PQC");
        requirePqcSubmitCommand(command);
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        // 与生产分配及下游进度回写保持同序：先锁活跃订单，再锁任务和工单。
        activeOrderMapper.selectByIdForUpdate(command.getActiveOrderId());
        MesPqcInspectionTaskDO task = pqcTaskMapper.selectByIdForUpdate(command.getPqcTaskId());
        Long regulationDccProjectCodeId = applyPqcTaskContext(command, task, loginUserId);
        nonconformanceReviewService.ensurePqcSubmissionNotFrozen(task.getActiveOrderId(), task.getWorkOrderId(),
                "PQC提交");
        List<MesFrontlinePqcInspectionItem> inspectionItems = resolveSubmittedInspectionItems(
                task, command, regulationDccProjectCodeId);
        List<MesPqcInspectionPieceDetailDO> pieceDetails = buildPieceDetails(task, command,
                inspectionItems);
        String inspectionResult = resolvePqcInspectionResult(pieceDetails);
        signatureService.validatePqcSubmitSignature(command.getActualEmployeeId(), command.getSignaturePassword());
        String contentHash = CanonicalPqcSubmissionV2.hash(task, command, pieceDetails);
        if (PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus())) {
            MesProProcessPoolEventDO event = requireUniqueSubmittedEvent(task);
            if (!Objects.equals(contentHash, task.getSubmittedContentHash())
                    && !Objects.equals(
                    CanonicalPqcSubmissionV1.hash(task, command, readLegacyNonconformanceDescription(event),
                            pieceDetails),
                    task.getSubmittedContentHash())) {
                throw exception(PRO_FRONTLINE_PQC_SUBMISSION_CONTENT_CONFLICT, task.getId());
            }
            MesFrontlinePqcSubmitResult result = loadPqcSubmitResult(event.getId(), task.getId(),
                    task.getSubmittedContentHash());
            appendPqcSubmitGxpAudit(task, event.getId());
            return result;
        }
        var formalWorkOrder = workOrderMapper.selectByIdForUpdate(task.getWorkOrderId());
        MesFrontlineExecutionStateGuard.requireExecutableWorkOrder(formalWorkOrder, task.getTenantId());
        var activeOrder = requireActiveOrder(task.getActiveOrderId());
        MesFrontlineExecutionStateGuard.requireOpenActiveOrder(activeOrder);
        if (roundReleaseStateService.isReleaseApplicationLockedForUpdate(activeOrder.getId())
                || roundReleaseStateService.findReleasedActiveOrderIdsForUpdate(List.of(activeOrder.getId()))
                        .contains(activeOrder.getId())) {
            throw exception(PRO_FRONTLINE_EXECUTION_STATE_BLOCKED, "放行申请已锁定或订单已放行");
        }
        if (PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())) {
            var planUpdate = MesPqcInspectionTaskDO.builder().id(task.getId())
                    .inspectionSamplingPlanJson(task.getInspectionSamplingPlanJson())
                    .inspectionItemPlanJson(task.getInspectionItemPlanJson())
                    .plannedInspectionQuantity(task.getPlannedInspectionQuantity()).build();
            if (pqcTaskMapper.updateById(planUpdate) != 1) throw new IllegalStateException("检验抽样依据保存失败");
        }
        var formalPayload = JsonUtils.parseObject(buildPqcInspectionEventRawPayload(command, pieceDetails, inspectionResult),
                com.fasterxml.jackson.databind.node.ObjectNode.class);
        formalPayload.put("inspectionTotal", command.getInspectionTotal());
        formalPayload.put("quantitySourceEventId", command.getQuantitySourceEventId());
        formalPayload.set("inspectionItemPlan", JsonUtils.getObjectMapper().valueToTree(MesPqcInspectionItemPlan.require(task)));
        formalPayload.set("inspectionSamplingPlan", JsonUtils.getObjectMapper().valueToTree(MesPqcInspectionItemPlan.requireSampling(task)));
        String rawPayload = JsonUtils.toJsonString(formalPayload);
        String performedBy = MesFrontlineAuditIdentity.pqc(
                requirePqcEmployee(loginUserId, command.getActualEmployeeId()));
        int taskUpdated = pqcTaskMapper.updateSubmittedIfPending(task.getId(), command.getActualInspectionQuantity(),
                contentHash, PQC_TASK_STATUS_PENDING, PQC_TASK_STATUS_SUBMITTED);
        if (taskUpdated != 1) {
            throw exception(PRO_FRONTLINE_PQC_TASK_STATUS_INVALID, task.getId(), task.getTaskStatus());
        }
        Long signatureId = signatureService.recordPqcSubmitSignature(command.getActualEmployeeId(), task.getId(),
                command.getSignaturePassword(),
                "PQC任务" + task.getId() + "正式提交");
        requirePositive(signatureId, "signatureId");
        Map<String, Object> signatureSnapshot = new LinkedHashMap<>();
        signatureSnapshot.put("signatureId", signatureId);
        signatureSnapshot.put("actorId", command.getActualEmployeeId());
        signatureSnapshot.put("requestUserId", loginUserId);
        signatureSnapshot.put("actionType", MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT);
        signatureSnapshot.put("pqcTaskId", task.getId());
        signatureSnapshot.put("performedBy", JsonUtils.parseObject(performedBy, Map.class));

        if (CollUtil.isNotEmpty(pieceDetails)) {
            pqcPieceDetailMapper.insertBatch(pieceDetails);
        }
        Long eventId = processPoolEventService.createPqcInspectionEvent(MesProcessPoolCreatePqcInspectionReqDTO.builder()
                .workOrderId(command.getWorkOrderId())
                .productionSubmitEventId(command.getProductionSubmitEventId())
                .pqcSubmissionIdempotencyKey(command.getPqcSubmissionIdempotencyKey())
                .routeId(command.getRouteId())
                .qaProcessId(command.getQaProcessId())
                .actualEmployeeId(command.getActualEmployeeId())
                .deviceAccountId(command.getDeviceAccountId())
                .deviceId(command.getDeviceId())
                .workstationId(command.getWorkstationId())
                .templateType(command.getTemplateType())
                .feedbackSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .feedbackSourceId(task.getId())
                .recordbookSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .recordbookSourceId(task.getId())
                .inspectionResult(inspectionResult)
                .rawPayload(rawPayload)
                .clientSubmitTime(command.getClientSubmitTime())
                .signatureId(signatureId)
                .signatureUserId(command.getActualEmployeeId())
                .signatureSnapshot(JsonUtils.toJsonString(signatureSnapshot))
                .build());
        if (pqcTaskMapper.updateSubmittedEventId(task.getId(), eventId) != 1) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcTask.submittedEventId taskId=" + task.getId());
        }
        task.setActualInspectionQuantity(command.getActualInspectionQuantity())
                .setSubmittedContentHash(contentHash)
                .setSubmittedEventId(eventId)
                .setTaskStatus(PQC_TASK_STATUS_SUBMITTED);
        MesFrontlinePqcSubmitResult result = loadPqcSubmitResult(eventId, task.getId(), contentHash);
        appendPqcSubmitGxpAudit(task, eventId);
        handoffService.pqcSubmitted(task.getId(), eventId, command.getActualEmployeeId());
        return result;
    }

    private void appendPqcSubmitGxpAudit(MesPqcInspectionTaskDO task, Long eventId) {
        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        MesProProcessPoolPqcRecordDO record = pqcRecordMapper.selectByEventId(eventId);
        List<MesPqcInspectionPieceDetailDO> persistedDetails = pqcPieceDetailMapper.selectListByTaskId(task.getId());
        if (event == null || record == null || CollUtil.isEmpty(persistedDetails)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcAudit.formalSource taskId=" + task.getId() + ", eventId=" + eventId);
        }
        Long signatureId = event.getSignatureId() == null ? record.getSignatureId() : event.getSignatureId();
        requirePositive(signatureId, "pqcAudit.signatureId");
        requirePositive(event.getActualEmployeeId(), "pqcAudit.actualEmployeeId");
        if (!Objects.equals(event.getActualEmployeeId(), event.getSignatureUserId())
                || !Objects.equals(event.getActualEmployeeId(), record.getActualEmployeeId())
                || !Objects.equals(event.getActualEmployeeId(), record.getSignatureUserId())
                || !Objects.equals(event.getSignatureId(), record.getSignatureId())
                || StrUtil.isBlank(event.getSignatureSnapshot())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "pqcAudit.formalIdentity");
        }
        Map<String, Object> identitySnapshot = JsonUtils.parseObject(event.getSignatureSnapshot(), Map.class);
        if (identitySnapshot == null
                || !Objects.equals(String.valueOf(signatureId), String.valueOf(identitySnapshot.get("signatureId")))
                || !Objects.equals(String.valueOf(event.getActualEmployeeId()), String.valueOf(identitySnapshot.get("actorId")))
                || !Objects.equals(String.valueOf(task.getId()), String.valueOf(identitySnapshot.get("pqcTaskId")))
                || !MesProBatchRecordExecutionSignatureService.ACTION_PQC_SUBMIT.equals(identitySnapshot.get("actionType"))) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "pqcAudit.signatureIdentity");
        }
        String performedBy = MesFrontlineAuditIdentity.persistedPqc(
                identitySnapshot.get("performedBy"), event.getActualEmployeeId());
        String afterJson = buildPqcSubmitAfterStateJson(task, event, record, persistedDetails);
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId(GXP_PQC_SUBMIT_OPERATION)
                .performedBy(performedBy)
                .subjectId(PQC_INSPECTION_TASK_SOURCE_TYPE + ":" + task.getId())
                .subjectVersion(String.valueOf(eventId))
                .reason("一线PQC提交已通过正式校验并完成持久化")
                .reasonCode("MES_PQC_SUBMIT")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ABSENT")
                        .canonicalJson("{\"state\":\"ABSENT\"}")
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state(PQC_TASK_STATUS_SUBMITTED)
                        .objectVersion(String.valueOf(eventId))
                        .canonicalJson(afterJson)
                        .build())
                .idempotencyKey("PQC_SUBMIT:" + task.getId() + ":" + eventId)
                .requestId("MES-PQC-SUBMIT:" + task.getId() + ":" + eventId)
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator(GXP_PQC_SOURCE_LOCATOR)
                .signatureRecordId(String.valueOf(signatureId))
                .links(List.of(
                        new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                                String.valueOf(task.getActiveOrderId()), null, null),
                        new GxpAuditRelation("SOURCE", "PQC_INSPECTION_TASK",
                                String.valueOf(task.getId()), String.valueOf(eventId), null),
                        new GxpAuditRelation("SOURCE", "PQC_INSPECTION_EVENT",
                                String.valueOf(eventId), String.valueOf(eventId), null),
                        new GxpAuditRelation("SIGNATURE", "SIGNATURE",
                                String.valueOf(signatureId), null, null)))
                .evidences(List.of(
                        new GxpAuditEvidence("FORMAL_PQC_EVENT_SNAPSHOT", String.valueOf(eventId),
                                String.valueOf(eventId), null, "PQC"),
                        new GxpAuditEvidence("FORMAL_PQC_TASK_SNAPSHOT", String.valueOf(task.getId()),
                                String.valueOf(eventId), null, "PQC")))
                .build());
    }

    private String buildPqcSubmitAfterStateJson(MesPqcInspectionTaskDO task,
                                                 MesProProcessPoolEventDO event,
                                                 MesProProcessPoolPqcRecordDO record,
                                                 List<MesPqcInspectionPieceDetailDO> details) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        Map<String, Object> taskSnapshot = new LinkedHashMap<>();
        taskSnapshot.put("pqcTaskId", task.getId());
        taskSnapshot.put("inspectionGroupNo", task.getInspectionGroupNo());
        taskSnapshot.put("activeOrderId", task.getActiveOrderId());
        taskSnapshot.put("workOrderId", task.getWorkOrderId());
        taskSnapshot.put("routeId", task.getRouteId());
        taskSnapshot.put("routeProcessId", task.getRouteProcessId());
        taskSnapshot.put("processId", task.getProcessId());
        taskSnapshot.put("regulationVersionId", task.getRegulationVersionId());
        taskSnapshot.put("qaProcessId", task.getQaProcessId());
        taskSnapshot.put("inspectionType", task.getInspectionType());
        taskSnapshot.put("inspectionRuleKey", task.getInspectionRuleKey());
        taskSnapshot.put("businessDate", task.getBusinessDate());
        taskSnapshot.put("shift", task.getShiftCode());
        taskSnapshot.put("round", task.getRoundNo());
        taskSnapshot.put("inspectionItemPlan", MesPqcInspectionItemPlan.require(task));
        taskSnapshot.put("inspectionSamplingPlan", MesPqcInspectionItemPlan.requireSampling(task));
        taskSnapshot.put("actualInspectionQuantity", task.getActualInspectionQuantity());
        taskSnapshot.put("taskStatus", task.getTaskStatus());
        taskSnapshot.put("submittedContentHash", task.getSubmittedContentHash());
        taskSnapshot.put("submittedEventId", task.getSubmittedEventId());
        snapshot.put("task", taskSnapshot);

        Map<String, Object> eventSnapshot = new LinkedHashMap<>();
        eventSnapshot.put("eventId", event.getId());
        eventSnapshot.put("serverSubmitTime", event.getServerSubmitTime());
        eventSnapshot.put("actualEmployeeId", event.getActualEmployeeId());
        eventSnapshot.put("deviceAccountId", event.getDeviceAccountId());
        eventSnapshot.put("deviceId", event.getDeviceId());
        eventSnapshot.put("workstationId", event.getWorkstationId());
        eventSnapshot.put("templateType", event.getTemplateType());
        eventSnapshot.put("rawPayload", event.getRawPayload());
        snapshot.put("formalPqcEvent", eventSnapshot);

        Map<String, Object> recordSnapshot = new LinkedHashMap<>();
        recordSnapshot.put("recordId", record.getId());
        recordSnapshot.put("eventId", record.getEventId());
        recordSnapshot.put("inspectionResult", record.getInspectionResult());
        recordSnapshot.put("actualEmployeeId", record.getActualEmployeeId());
        recordSnapshot.put("signatureId", record.getSignatureId());
        recordSnapshot.put("signatureUserId", record.getSignatureUserId());
        recordSnapshot.put("serverSubmitTime", record.getServerSubmitTime());
        recordSnapshot.put("rawPayload", record.getRawPayload());
        snapshot.put("formalPqcRecord", recordSnapshot);

        snapshot.put("samples", details.stream().map(this::pqcDetailSnapshot).toList());
        Map<String, Object> signatureSnapshot = new LinkedHashMap<>();
        signatureSnapshot.put("signatureId", event.getSignatureId());
        signatureSnapshot.put("signatureUserId", event.getSignatureUserId());
        signatureSnapshot.put("signatureSnapshot", event.getSignatureSnapshot());
        snapshot.put("formalSignature", signatureSnapshot);
        return JsonUtils.toJsonString(snapshot);
    }

    private Map<String, Object> pqcDetailSnapshot(MesPqcInspectionPieceDetailDO detail) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("detailId", detail.getId());
        snapshot.put("taskId", detail.getTaskId());
        snapshot.put("sampleNo", detail.getSampleNo());
        snapshot.put("itemCode", detail.getItemCode());
        snapshot.put("itemName", detail.getItemName());
        snapshot.put("inspectionMethod", detail.getInspectionMethod());
        snapshot.put("standardText", detail.getStandardText());
        snapshot.put("standardLowerLimit", detail.getStandardLowerLimit());
        snapshot.put("standardUpperLimit", detail.getStandardUpperLimit());
        snapshot.put("standardUnit", detail.getStandardUnit());
        snapshot.put("standardPrecision", detail.getStandardPrecision());
        snapshot.put("resultType", detail.getResultType());
        snapshot.put("selectedEquipmentId", detail.getSelectedEquipmentId());
        snapshot.put("selectedEquipmentCode", detail.getSelectedEquipmentCode());
        snapshot.put("selectedEquipmentName", detail.getSelectedEquipmentName());
        snapshot.put("selectedEquipmentNumber", detail.getSelectedEquipmentNumber());
        snapshot.put("measuredValue", detail.getMeasuredValue());
        snapshot.put("itemResult", detail.getItemResult());
        snapshot.put("judgement", detail.getJudgement());
        return snapshot;
    }

    public static String buildPqcInspectionEventRawPayload(MesFrontlinePqcSubmitCommand command,
                                                     List<MesPqcInspectionPieceDetailDO> pieceDetails,
                                                     String inspectionResult) {
        Map<String, Object> payload = new LinkedHashMap<>(command.getRawPayload());
        payload.put("activeOrderId", command.getActiveOrderId());
        payload.put("pqcTaskId", command.getPqcTaskId());
        payload.put("regulationVersionId", command.getRegulationVersionId());
        payload.put("workOrderId", command.getWorkOrderId());
        payload.put("routeId", command.getRouteId());
        payload.put("qaProcessId", command.getQaProcessId());
        payload.put("productionSubmitEventId", command.getProductionSubmitEventId());
        payload.put("inspectionType", command.getInspectionType());
        payload.put("businessDate", command.getBusinessDate());
        payload.put("shiftCode", command.getShiftCode());
        payload.put("roundNo", command.getRoundNo());
        payload.put("actualInspectionQuantity", command.getActualInspectionQuantity());
        payload.put("scrapQuantity", command.getScrapQuantity());
        payload.put("inspectionResult", inspectionResult);
        payload.remove("nonconformanceDescription");
        payload.remove("defectDescription");
        Object rawPqcDraft = payload.get("pqcDraft");
        if (rawPqcDraft instanceof Map<?, ?> pqcDraft) {
            Map<String, Object> sanitizedPqcDraft = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : pqcDraft.entrySet()) {
                if (!Objects.equals("nonconformanceDescription", entry.getKey())
                        && !Objects.equals("defectDescription", entry.getKey())) {
                    sanitizedPqcDraft.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            payload.put("pqcDraft", sanitizedPqcDraft);
        }
        payload.put("pqcItemDetails", buildPqcItemDetailsSnapshot(pieceDetails));
        payload.put("pieceDetailCount", pieceDetails.size());
        return JsonUtils.toJsonString(payload);
    }

    private static List<Map<String, Object>> buildPqcItemDetailsSnapshot(List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        Map<String, Map<String, Object>> snapshotByItem = new LinkedHashMap<>();
        for (MesPqcInspectionPieceDetailDO detail : pieceDetails) {
            String itemCode = detail.getItemCode();
            Map<String, Object> item = snapshotByItem.computeIfAbsent(itemCode, key -> {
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
            if (MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(detail.getJudgement())) {
                item.put("judgement", MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE);
            }
            @SuppressWarnings("unchecked")
            List<String> sampleValues = (List<String>) item.get("sampleValues");
            sampleValues.add(detail.getMeasuredValue());
        }
        return new ArrayList<>(snapshotByItem.values());
    }

    private MesProcessPoolCreatePqcInspectionReqDTO buildPqcInspectionLookup(
            MesFrontlinePqcSubmitCommand command) {
        return MesProcessPoolCreatePqcInspectionReqDTO.builder()
                .workOrderId(command.getWorkOrderId())
                .pqcSubmissionIdempotencyKey(command.getPqcSubmissionIdempotencyKey())
                .routeId(command.getRouteId())
                .qaProcessId(command.getQaProcessId())
                .actualEmployeeId(command.getActualEmployeeId())
                .deviceAccountId(command.getDeviceAccountId())
                .deviceId(command.getDeviceId())
                .workstationId(command.getWorkstationId())
                .templateType(command.getTemplateType())
                .feedbackSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .feedbackSourceId(command.getPqcTaskId())
                .recordbookSourceType(PQC_INSPECTION_TASK_SOURCE_TYPE)
                .recordbookSourceId(command.getPqcTaskId())
                .clientSubmitTime(command.getClientSubmitTime())
                .build();
    }

    private void requirePqcSubmitCommand(MesFrontlinePqcSubmitCommand command) {
        if (command == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "request");
        }
        requirePositive(command.getPqcTaskId(), "pqcTaskId");
        requirePositive(command.getActiveOrderId(), "activeOrderId");
        requirePositive(command.getRegulationVersionId(), "regulationVersionId");
        requirePositive(command.getQaProcessId(), "qaProcessId");
        requirePositive(command.getActualEmployeeId(), "actualEmployeeId");
        if (command.getActualInspectionQuantity() == null || command.getActualInspectionQuantity() <= 0) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "actualInspectionQuantity");
        }
        requireText(command.getSignaturePassword(), "signaturePassword");
    }

    private Long applyPqcTaskContext(MesFrontlinePqcSubmitCommand command, MesPqcInspectionTaskDO task,
                                     Long loginUserId) {
        if (task == null || task.getId() == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "pqcTaskId");
        }
        // The authenticated server caller owns the operator fact; clients cannot select it.
        command.setDeviceAccountId(loginUserId);
        command.setWorkOrderId(task.getWorkOrderId());
        command.setRouteId(task.getRouteId());
        command.setInspectionType(task.getInspectionType());
        command.setBusinessDate(task.getBusinessDate());
        command.setShiftCode(task.getShiftCode());
        command.setRoundNo(task.getRoundNo());
        command.setPqcSubmissionIdempotencyKey("pqc-task-" + task.getId());
        command.setTemplateType(FrontlineTemplateCodes.PQC_SIMPLIFIED);
        return validatePqcTaskSubmissionIdentity(command, task, loginUserId);
    }

    private Long validatePqcTaskSubmissionIdentity(MesFrontlinePqcSubmitCommand command,
                                                   MesPqcInspectionTaskDO task,
                                                   Long loginUserId) {
        boolean taskStatusAllowed = PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())
                || PQC_TASK_STATUS_SUBMITTED.equals(task.getTaskStatus());
        boolean itemScopeValid = taskItemScopeMatches(task);
        List<String> mismatchFields = new ArrayList<>();
        if (!taskStatusAllowed) mismatchFields.add("taskStatus");
        if (task.getQaProcessId() == null) mismatchFields.add("storedQaProcessIdMissing");
        if (task.getRegulationVersionId() == null) mismatchFields.add("storedRegulationVersionIdMissing");
        if (!itemScopeValid) mismatchFields.add("qaItemCodeVsFrozenItemPlan");
        if (!Objects.equals(command.getActiveOrderId(), task.getActiveOrderId())) mismatchFields.add("activeOrderId");
        if (!Objects.equals(command.getWorkOrderId(), task.getWorkOrderId())) mismatchFields.add("workOrderId");
        if (!Objects.equals(command.getRouteId(), task.getRouteId())) mismatchFields.add("routeId");
        if (!Objects.equals(command.getRegulationVersionId(), task.getRegulationVersionId())) mismatchFields.add("regulationVersionId");
        if (!Objects.equals(command.getQaProcessId(), task.getQaProcessId())) mismatchFields.add("qaProcessId");
        if (!Objects.equals(command.getInspectionType(), task.getInspectionType())) mismatchFields.add("inspectionType");
        if (!Objects.equals(command.getBusinessDate(), task.getBusinessDate())) mismatchFields.add("businessDate");
        if (!Objects.equals(command.getShiftCode(), task.getShiftCode())) mismatchFields.add("shiftCode");
        if (!Objects.equals(command.getRoundNo(), task.getRoundNo())) mismatchFields.add("roundNo");
        if (!PQC_RULE_IDENTITIES.containsKey(task.getInspectionRuleKey())) mismatchFields.add("inspectionRuleKey");
        if (!ruleIdentityMatches(task)) mismatchFields.add("inspectionRuleDefinition");
        if (!mismatchFields.isEmpty()) {
            log.warn("PQC task identity rejected during submit: loginUserId={}, actualEmployeeId={}, "
                            + "normalizedRequest(activeOrderId={}, workOrderId={}, routeId={}, regulationVersionId={}, "
                            + "qaProcessId={}, inspectionType={}, businessDate={}, shiftCode={}, roundNo={}), "
                            + "storedTask={}, mismatchFields={}",
                    loginUserId, command.getActualEmployeeId(), command.getActiveOrderId(), command.getWorkOrderId(),
                    command.getRouteId(), command.getRegulationVersionId(), command.getQaProcessId(),
                    command.getInspectionType(), command.getBusinessDate(), command.getShiftCode(), command.getRoundNo(),
                    pqcTaskDiagnosticText(task), mismatchFields);
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        requirePqcEmployee(loginUserId, command.getActualEmployeeId());
        if (command.getScrapQuantity() == null) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_REQUIRED);
        }
        if (command.getScrapQuantity() < 0) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_NEGATIVE, command.getScrapQuantity());
        }
        if (command.getScrapQuantity() > command.getActualInspectionQuantity()) {
            throw exception(PRO_PQC_SCRAP_QUANTITY_EXCEEDS_ACTUAL,
                    command.getScrapQuantity(), command.getActualInspectionQuantity());
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(task.getActiveOrderId());
        if (activeOrder == null || !Objects.equals("ACTIVE", activeOrder.getActiveStatus())
                || !Objects.equals(task.getWorkOrderId(), activeOrder.getWorkOrderId())
                || !Objects.equals(task.getRouteId(), activeOrder.getRouteId())
                || !Objects.equals(task.getRouteVersionId(), activeOrder.getRouteVersionId())) {
            log.warn("PQC submission active-order identity mismatch: task={}, activeOrder(found={}, id={}, status={}, "
                            + "workOrderId={}, routeId={}, routeVersionId={})",
                    pqcTaskDiagnosticText(task), activeOrder != null, activeOrder == null ? null : activeOrder.getId(),
                    activeOrder == null ? null : activeOrder.getActiveStatus(),
                    activeOrder == null ? null : activeOrder.getWorkOrderId(),
                    activeOrder == null ? null : activeOrder.getRouteId(),
                    activeOrder == null ? null : activeOrder.getRouteVersionId());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        if (PQC_TASK_STATUS_PENDING.equals(task.getTaskStatus())) {
            var latest = pqcTaskMapper.selectLatestSubmittedForWorkOrder(task.getWorkOrderId());
            Long latestId = latest == null ? null : latest.getSubmittedEventId();
            if (!Objects.equals(command.getQuantitySourceEventId(), latestId)) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "订单已有新的检验提交，请刷新后确认检验总数");
            }
            if (command.getInspectionTotal() == null) {
                throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "inspectionTotal");
            }
            if (command.getInspectionTotal() <= 0) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "检验总数必须是正整数");
            }
            Map<String, MesQcSamplingPlan.Evidence> evidence = "FIRST".equals(task.getInspectionType())
                    ? Map.of()
                    : samplingForTotal(task, command.getInspectionTotal());
            if (!evidence.isEmpty()) {
                Map<String, Integer> plan = new LinkedHashMap<>(MesPqcInspectionItemPlan.requireItems(task));
                evidence.forEach((key, value) -> plan.put(key, value.inspectionQuantity()));
                task.setInspectionItemPlanJson(MesPqcInspectionItemPlan.encode(plan));
                task.setInspectionSamplingPlanJson(JsonUtils.toJsonString(evidence));
                task.setPlannedInspectionQuantity(plan.values().stream().mapToInt(Integer::intValue).max().orElseThrow());
            }
        }
        MesPqcInspectionItemPlan.require(task);
        if (command.getActualInspectionQuantity() < task.getPlannedInspectionQuantity()) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "actualInspectionQuantity");
        }
        MesQaInspectionRegulationProcessDO qaProcess = regulationProcessMapper.selectById(task.getQaProcessId());
        MesQaInspectionRegulationVersionDO version = versionMapper.selectById(task.getRegulationVersionId());
        MesQaInspectionRegulationDO regulation = version == null ? null : regulationMapper.selectById(
                version.getRegulationId());
        boolean qaProcessVersionMatches = qaProcess != null && version != null
                && Objects.equals(version.getId(), qaProcess.getRegulationVersionId());
        boolean regulationVersionMatches = regulation != null && version != null
                && Objects.equals(regulation.getId(), version.getRegulationId());
        boolean projectIdentityValid = regulation != null && regulationProjectIdentityValid(regulation);
        boolean versionLifecycleAllowed = version != null
                && (Objects.equals("PUBLISHED", version.getLifecycleStatus())
                || Objects.equals("RETIRED", version.getLifecycleStatus()));
        if (qaProcess == null || version == null || regulation == null || !qaProcessVersionMatches
                || !regulationVersionMatches || !projectIdentityValid || !versionLifecycleAllowed) {
            log.warn("PQC submission QA identity mismatch: task={}, qaProcess(found={}, regulationVersionId={}), "
                            + "version(found={}, id={}, regulationId={}, lifecycleStatus={}), "
                            + "regulation(found={}, id={}, ownerModule={}, dccProjectCodeId={}), "
                            + "checks(qaProcessVersionMatches={}, regulationVersionMatches={}, "
                            + "projectIdentityValid={}, versionLifecycleAllowed={})",
                    pqcTaskDiagnosticText(task), qaProcess != null,
                    qaProcess == null ? null : qaProcess.getRegulationVersionId(), version != null,
                    version == null ? null : version.getId(), version == null ? null : version.getRegulationId(),
                    version == null ? null : version.getLifecycleStatus(), regulation != null,
                    regulation == null ? null : regulation.getId(),
                    regulation == null ? null : regulation.getOwnerModule(),
                    regulation == null ? null : regulation.getDccProjectCodeId(), qaProcessVersionMatches,
                    regulationVersionMatches, projectIdentityValid, versionLifecycleAllowed);
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        boolean commonSource = MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON
                .equals(regulation.getOwnerModule());
        List<Long> orderLockedVersionIds = MesPqcQaSources.requireVersionIds(activeOrder);
        boolean versionLockedByOrder = orderLockedVersionIds.contains(version.getId());
        boolean regulationMatchesOrder = commonSource || (Objects.equals(activeOrder.getDccProjectCodeId(),
                regulation.getDccProjectCodeId()) && Objects.equals(activeOrder.getQaRegulationId(), regulation.getId()));
        if (!versionLockedByOrder || !regulationMatchesOrder) {
            log.warn("PQC submission QA source is not locked to active order: task={}, activeOrder(id={}, "
                            + "dccProjectCodeId={}, qaRegulationId={}), taskRegulationVersionId={}, "
                            + "orderLockedVersionIds={}, commonSource={}, versionLockedByOrder={}, regulationMatchesOrder={}",
                    pqcTaskDiagnosticText(task), activeOrder.getId(), activeOrder.getDccProjectCodeId(),
                    activeOrder.getQaRegulationId(), version.getId(), orderLockedVersionIds, commonSource,
                    versionLockedByOrder, regulationMatchesOrder);
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        boolean hasTaskItems = regulationItemMapper.selectListByVersionId(version.getId()).stream()
                .anyMatch(item -> regulationItemBelongsToTask(task, item));
        if (!hasTaskItems) {
            log.warn("PQC submission task has no matching QA item: task={}, versionId={}, qaProcessId={}, "
                            + "qaItemCode={}, inspectionItemPlanJson={}", pqcTaskDiagnosticText(task),
                    task.getRegulationVersionId(), task.getQaProcessId(), task.getQaItemCode(),
                    task.getInspectionItemPlanJson());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        command.setProductionSubmitEventId(null);
        return regulation.getDccProjectCodeId();
    }

    private boolean regulationProjectIdentityValid(MesQaInspectionRegulationDO regulation) {
        if (regulation.getDccProjectCodeId() == null) {
            return MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(regulation.getOwnerModule());
        }
        return regulation.getDccProjectCodeId() > 0
                && dccProjectCodeMapper.selectById(regulation.getDccProjectCodeId()) != null;
    }

    private List<MesFrontlinePqcInspectionItem> resolveSubmittedInspectionItems(
            MesPqcInspectionTaskDO task, MesFrontlinePqcSubmitCommand command,
            Long regulationDccProjectCodeId) {
        if (task == null || task.getRegulationVersionId() == null || CollUtil.isEmpty(command.getItemResults())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "itemResults");
        }
        if (regulationDccProjectCodeId != null) {
            requirePositive(regulationDccProjectCodeId, "regulationDccProjectCodeId");
        }
        List<MesQaInspectionRegulationItemDO> publishedItems = regulationItemMapper
                .selectListByVersionId(task.getRegulationVersionId()).stream()
                .filter(Objects::nonNull)
                .filter(item -> Objects.equals(item.getQaProcessId(), task.getQaProcessId()))
                .filter(item -> inspectionItemBelongsToTask(task, item.getItemCode(),
                        List.of(item.getInspectionType())))
                .sorted(Comparator.comparing(MesQaInspectionRegulationItemDO::getItemCode))
                .toList();
        Map<String, MesFrontlinePqcSubmitCommand.ItemResult> submittedByCode = new LinkedHashMap<>();
        for (MesFrontlinePqcSubmitCommand.ItemResult result : command.getItemResults()) {
            if (result == null || StrUtil.isBlank(result.getItemCode())
                    || submittedByCode.put(result.getItemCode().trim(), result) != null) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "itemResults.itemCode");
            }
        }
        Set<String> expectedCodes = publishedItems.stream().map(MesQaInspectionRegulationItemDO::getItemCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!submittedByCode.keySet().equals(expectedCodes)) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "itemResults.itemCode");
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(task.getActiveOrderId());
        if (activeOrder == null || activeOrder.getDccProjectCodeId() == null) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "activeOrder.dccProjectCodeId");
        }
        // 提交必须重新核验任务锁定版本及当前配置，不能依赖客户端曾打开过上下文。
        MesQaInspectionRegulationVersionDO lockedVersion = versionMapper.selectById(task.getRegulationVersionId());
        if (lockedVersion == null) {
            log.warn("PQC submission locked QA version is missing: task={}, regulationVersionId={}",
                    pqcTaskDiagnosticText(task), task.getRegulationVersionId());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        if (StrUtil.isBlank(lockedVersion.getSnapshotJson())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "lockedQaSnapshot缺失，无法核实器具绑定状态");
        }
        var snapshot = com.alibaba.fastjson.JSON.parseObject(lockedVersion.getSnapshotJson(),
                cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.class);
        if (snapshot == null || snapshot.getProcesses() == null) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "lockedQaSnapshot.processes");
        }
        Map<String, cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO.InspectionItem>
                lockedItems = new LinkedHashMap<>();
        for (var process : snapshot.getProcesses()) {
            if (process == null || CollUtil.isEmpty(process.getItems())) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "lockedQaSnapshot.items不完整");
            }
            for (var item : process.getItems()) {
                if (item == null || StrUtil.isBlank(item.getItemCode())
                        || lockedItems.putIfAbsent(item.getItemCode(), item) != null) {
                    throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "lockedQaSnapshot.items缺少编号或重复");
                }
            }
        }
        if (!lockedItems.keySet().containsAll(expectedCodes)) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "lockedQaSnapshot.items不完整");
        }
        MesQaInspectionRegulationDO lockedRegulation = regulationMapper.selectById(lockedVersion.getRegulationId());
        if (lockedRegulation == null) {
            log.warn("PQC submission locked QA regulation is missing: task={}, lockedVersionId={}, regulationId={}",
                    pqcTaskDiagnosticText(task), lockedVersion.getId(), lockedVersion.getRegulationId());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        boolean commonSource = MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON.equals(
                lockedRegulation.getOwnerModule());
        Set<String> dynamicCodes = expectedCodes.stream().filter(code -> !commonSource
                || (!Boolean.FALSE.equals(lockedItems.get(code).getEquipmentRequired())
                && (StrUtil.isNotBlank(lockedItems.get(code).getEquipmentUnboundReason())
                || CollUtil.isEmpty(lockedItems.get(code).getEquipmentOptions()))))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, List<MesPqcItemEquipmentOption>> equipmentByItem = new LinkedHashMap<>();
        if (!dynamicCodes.isEmpty()) {
            equipmentByItem.putAll(pqcItemEquipmentConfigService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                    regulationDccProjectCodeId, task.getRegulationVersionId(), dynamicCodes));
        }
        if (commonSource) {
            for (String code : expectedCodes) {
                var item = lockedItems.get(code);
                if (StrUtil.isBlank(item.getEquipmentUnboundReason()) && CollUtil.isNotEmpty(item.getEquipmentOptions())) {
                    equipmentByItem.put(code, item.getEquipmentOptions().stream().map(option ->
                            new MesPqcItemEquipmentOption(code, option.getEquipmentId(), option.getEquipmentCode(),
                                    option.getEquipmentName(), option.getEquipmentNumber(), option.getDefaultFlag(), option.getSort()))
                            .toList());
                }
            }
        }
        final Map<String, List<MesPqcItemEquipmentOption>> resolvedEquipmentByItem = equipmentByItem;
        expectedCodes.forEach(code -> requireEquipmentReady(lockedItems.get(code).getItemName(),
                lockedItems.get(code).getEquipmentUnboundReason(), resolvedEquipmentByItem.getOrDefault(code, List.of())));
        Set<String> frozenItemCodes = MesPqcInspectionItemPlan.require(task).keySet();
        if (!frozenItemCodes.equals(expectedCodes)) {
            log.warn("PQC submission item plan differs from locked QA items: task={}, frozenPlanItemCodes={}, "
                            + "publishedItemCodes={}, lockedSnapshotItemCodesForProcess={}",
                    pqcTaskDiagnosticText(task), frozenItemCodes, expectedCodes,
                    lockedItems.keySet());
            throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
        }
        return publishedItems.stream()
                .map(item -> toInspectionItem(item, resolvedEquipmentByItem.getOrDefault(item.getItemCode(), List.of())
                        .stream()
                        .toList()))
                .toList();
    }

    private static void requireEquipmentReady(String itemName, String unboundReason,
                                             List<MesPqcItemEquipmentOption> currentOptions) {
        // 旧版本未记录待绑定原因的空配置不自动升级为新阻断；真实动态配置补齐后即可执行。
        if (StrUtil.isNotBlank(unboundReason) && CollUtil.isEmpty(currentOptions)) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                    "检验项目【" + itemName + "】器具未绑定：" + unboundReason + "；请先在QA补齐设备配置");
        }
    }


    private MesProProcessPoolEventDO requireUniqueSubmittedEvent(MesPqcInspectionTaskDO task) {
        List<MesProProcessPoolEventDO> events = processPoolEventMapper.selectListPqcByTaskId(
                PQC_INSPECTION_TASK_SOURCE_TYPE, task.getId());
        if (task.getSubmittedEventId() == null || events.size() != 1
                || !Objects.equals(task.getSubmittedEventId(), events.get(0).getId())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcTask.submittedEventId taskId=" + task.getId());
        }
        return events.get(0);
    }

    private String resolvePqcInspectionResult(List<MesPqcInspectionPieceDetailDO> pieceDetails) {
        if (pieceDetails.stream().anyMatch(detail ->
                MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE.equals(detail.getJudgement()))) {
            return MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE;
        }
        return MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS;
    }

    private MesFrontlinePqcSubmitResult loadPqcSubmitResult(Long eventId, Long expectedTaskId, String payloadHash) {
        requirePositive(eventId, "pqcEventId");
        MesProProcessPoolEventDO event = processPoolEventMapper.selectById(eventId);
        MesProProcessPoolPqcRecordDO record = pqcRecordMapper.selectByEventId(eventId);
        if (event == null || record == null
                || !MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                || !Objects.equals(expectedTaskId, event.getFeedbackSourceId())
                || !Objects.equals(event.getId(), record.getEventId())
                || !Objects.equals(event.getSignatureId(), record.getSignatureId())
                || !Objects.equals(event.getServerSubmitTime(), record.getServerSubmitTime())
                || !Objects.equals(record.getInspectionResult(),
                        MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_SUCCESS)
                        && !Objects.equals(record.getInspectionResult(),
                        MesProProcessPoolPqcRecordDO.INSPECTION_RESULT_FAILURE)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "pqcSubmitReceipt.eventId=" + eventId);
        }
        requirePositive(record.getId(), "pqcRecordId");
        requirePositive(record.getSignatureId(), "pqcSubmitReceipt.signatureId");
        requireValue(record.getServerSubmitTime(), "pqcSubmitReceipt.serverSubmitTime");
        if (StrUtil.isBlank(payloadHash)) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "pqcSubmitReceipt.payloadHash taskId=" + expectedTaskId);
        }
        return new MesFrontlinePqcSubmitResult(expectedTaskId, eventId, eventId, payloadHash, record.getId(),
                record.getSignatureId(), record.getInspectionResult(), record.getServerSubmitTime());
    }

    /**
     * Reads only the persisted event payload for V1 repeat-submit compatibility.
     * The value is never accepted from the new request contract or copied to a
     * newly created event.
     */
    private String readLegacyNonconformanceDescription(MesProProcessPoolEventDO event) {
        if (event == null || StrUtil.isBlank(event.getRawPayload())) {
            return null;
        }
        JSONObject payload = JSONObject.parseObject(event.getRawPayload());
        String value = payload.getString("nonconformanceDescription");
        if (StrUtil.isBlank(value)) {
            value = payload.getString("defectDescription");
        }
        JSONObject pqcDraft = payload.getJSONObject("pqcDraft");
        if (StrUtil.isBlank(value) && pqcDraft != null) {
            value = pqcDraft.getString("nonconformanceDescription");
            if (StrUtil.isBlank(value)) {
                value = pqcDraft.getString("defectDescription");
            }
        }
        return StrUtil.isBlank(value) ? null : value.trim();
    }

    private MesProcessPoolActiveOrderDO requireActiveOrder(Long activeOrderId) {
        requirePositive(activeOrderId, "activeOrderId");
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectById(activeOrderId);
        if (activeOrder == null || !Objects.equals("ACTIVE", activeOrder.getActiveStatus())) {
            throw exception(PRO_FRONTLINE_PQC_ACTIVE_ORDER_REQUIRED, activeOrderId, null);
        }
        requireActiveOrderIdentity(activeOrder);
        requirePositive(activeOrder.getRouteVersionId(), "activeOrder.routeVersionId");
        return activeOrder;
    }

    private static Map<PqcSourceProcessIdentity, List<MesPqcInspectionTaskDO>> groupLockedTasksByQaProcess(
            List<MesPqcInspectionTaskDO> tasks,
            Map<Long, Set<Long>> lockedQaProcessIdsByVersionId) {
        if (CollUtil.isEmpty(tasks)) {
            return Map.of();
        }
        List<MesPqcInspectionTaskDO> lockedTasks = new ArrayList<>();
        for (MesPqcInspectionTaskDO task : tasks) {
            if (task == null || !PQC_TASK_STATUSES.contains(task.getTaskStatus())) {
                throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
            }
            boolean belongsToLockedQa = task.getRegulationVersionId() != null
                    && task.getQaProcessId() != null
                    && lockedQaProcessIdsByVersionId.getOrDefault(
                    task.getRegulationVersionId(), Set.of()).contains(task.getQaProcessId());
            if (PQC_TASK_STATUS_CANCELLED.equals(task.getTaskStatus()) && !belongsToLockedQa) {
                continue;
            }
            if (task.getQaProcessId() == null || task.getRegulationVersionId() == null) {
                throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH, pqcTaskIdentityText(task));
            }
            lockedTasks.add(task);
        }
        return lockedTasks.stream().collect(Collectors.groupingBy(
                task -> new PqcSourceProcessIdentity(task.getRegulationVersionId(), task.getQaProcessId()),
                LinkedHashMap::new, Collectors.toList()));
    }

    private static void requireTasksBackedByLockedQa(
            MesProcessPoolActiveOrderDO activeOrder,
            Map<Long, Set<Long>> qaProcessIdsByVersionId,
            Map<PqcSourceProcessIdentity, List<MesPqcInspectionTaskDO>> tasksByProcess) {
        for (Map.Entry<PqcSourceProcessIdentity, List<MesPqcInspectionTaskDO>> entry : tasksByProcess.entrySet()) {
            PqcSourceProcessIdentity sourceProcess = entry.getKey();
            boolean valid = qaProcessIdsByVersionId.getOrDefault(
                    sourceProcess.regulationVersionId(), Set.of()).contains(sourceProcess.qaProcessId())
                    && entry.getValue().stream()
                    .allMatch(task -> Objects.equals(activeOrder.getId(), task.getActiveOrderId())
                            && Objects.equals(activeOrder.getWorkOrderId(), task.getWorkOrderId())
                            && Objects.equals(activeOrder.getRouteId(), task.getRouteId())
                            && Objects.equals(activeOrder.getRouteVersionId(), task.getRouteVersionId())
                            && Objects.equals(sourceProcess.regulationVersionId(), task.getRegulationVersionId())
                            && Objects.equals(sourceProcess.qaProcessId(), task.getQaProcessId())
                            && PQC_TASK_STATUSES.contains(task.getTaskStatus())
                            && task.getRouteProcessId() == null && task.getProcessId() == null
                            && task.getBusinessDate() != null && task.getRoundNo() != null
                            && task.getId() != null
                            && taskItemScopeMatches(task)
                            && ruleIdentityMatches(task));
            if (!valid) {
                throw exception(PRO_FRONTLINE_PQC_TASK_IDENTITY_MISMATCH,
                        "activeOrderId=" + activeOrder.getId() + "，regulationVersionId="
                                + sourceProcess.regulationVersionId() + "，qaProcessId="
                                + sourceProcess.qaProcessId());
            }
        }
    }

    private static boolean ruleIdentityMatches(MesPqcInspectionTaskDO task) {
        RuleIdentity identity = PQC_RULE_IDENTITIES.get(task.getInspectionRuleKey());
        return identity != null
                && Objects.equals(identity.inspectionType(), task.getInspectionType())
                && Objects.equals(identity.shiftCode(), task.getShiftCode())
                && task.getRoundNo() != null && task.getRoundNo() > 0
                && (!"FINAL".equals(task.getInspectionType()) || Objects.equals(1, task.getRoundNo()));
    }

    private static boolean taskItemScopeMatches(MesPqcInspectionTaskDO task) {
        if (task == null) return false;
        if (StrUtil.isBlank(task.getQaItemCode())) return true;
        Map<String, Integer> itemPlan = MesPqcInspectionItemPlan.require(task);
        return itemPlan.size() == 1 && itemPlan.containsKey(task.getQaItemCode().trim());
    }

    private static boolean inspectionItemBelongsToTask(MesPqcInspectionTaskDO task,
                                                       String itemCode,
                                                       List<String> applicableInspectionTypes) {
        if (task == null || StrUtil.isBlank(itemCode) || applicableInspectionTypes == null
                || !applicableInspectionTypes.contains(task.getInspectionType())) {
            return false;
        }
        return StrUtil.isBlank(task.getQaItemCode()) || Objects.equals(task.getQaItemCode().trim(), itemCode.trim());
    }

    private static boolean regulationItemBelongsToTask(MesPqcInspectionTaskDO task,
                                                       MesQaInspectionRegulationItemDO item) {
        return item != null
                && Objects.equals(task.getQaProcessId(), item.getQaProcessId())
                && inspectionItemBelongsToTask(task, item.getItemCode(), List.of(item.getInspectionType()));
    }

    private static String pqcTaskIdentityText(MesPqcInspectionTaskDO task) {
        if (task == null) {
            return "task=null";
        }
        return "taskId=" + task.getId()
                + "，activeOrderId=" + task.getActiveOrderId()
                + "，regulationVersionId=" + task.getRegulationVersionId()
                + "，qaProcessId=" + task.getQaProcessId()
                + "，qaItemCode=" + task.getQaItemCode();
    }

    private static String pqcTaskDiagnosticText(MesPqcInspectionTaskDO task) {
        if (task == null) return "task=null";
        return pqcTaskIdentityText(task)
                + ", workOrderId=" + task.getWorkOrderId()
                + ", routeId=" + task.getRouteId()
                + ", routeVersionId=" + task.getRouteVersionId()
                + ", taskStatus=" + task.getTaskStatus()
                + ", inspectionType=" + task.getInspectionType()
                + ", inspectionRuleKey=" + task.getInspectionRuleKey()
                + ", businessDate=" + task.getBusinessDate()
                + ", shiftCode=" + task.getShiftCode()
                + ", roundNo=" + task.getRoundNo()
                + ", inspectionItemPlanJson=" + task.getInspectionItemPlanJson();
    }

    private static List<String> pqcSubmitItemCodes(MesFrontlinePqcSubmitCommand command) {
        if (command == null || command.getItemResults() == null) return List.of();
        return command.getItemResults().stream().filter(Objects::nonNull)
                .map(MesFrontlinePqcSubmitCommand.ItemResult::getItemCode).toList();
    }

    private static MesFrontlinePqcInspectionItem toInspectionItem(MesQaInspectionRegulationItemDO item,
                                                                  List<MesPqcItemEquipmentOption> equipmentOptions) {
        if (item == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "inspectionItem");
        }
        if (StrUtil.isBlank(item.getSamplingPlanText())) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "inspectionItem.samplingPlanText");
        }
        if (StrUtil.isBlank(item.getInspectionTool()) && CollUtil.isNotEmpty(equipmentOptions)) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, "inspectionItem.inspectionTool");
        }
        return buildInspectionItem(item, equipmentOptions);
    }

    private static MesFrontlinePqcInspectionItem buildInspectionItem(
            MesQaInspectionRegulationItemDO item,
            List<MesPqcItemEquipmentOption> equipmentOptions) {
        boolean equipmentRequired = CollUtil.isNotEmpty(equipmentOptions);
        String inspectionTool = StrUtil.isNotBlank(item.getInspectionTool())
                ? item.getInspectionTool() : "目测";
        return new MesFrontlinePqcInspectionItem(item.getItemCode(), item.getItemName(),
                item.getInspectionMethod(), item.getStandardText(), inspectionTool,
                item.getSamplingPlanText(), item.getStandardLowerLimit(),
                item.getStandardUpperLimit(), item.getStandardUnit(), item.getStandardPrecision(),
                equipmentRequired, item.getResultType(), equipmentOptions.stream()
                        .map(option -> new MesFrontlinePqcInspectionItem.EquipmentOption(
                                option.equipmentId(), option.equipmentCode(), option.equipmentName(),
                                option.equipmentNumber(), option.defaultFlag(), option.sort()))
                        .toList());
    }

    private List<MesPqcInspectionPieceDetailDO> buildPieceDetails(MesPqcInspectionTaskDO task, MesFrontlinePqcSubmitCommand command,
                                                                  List<MesFrontlinePqcInspectionItem> inspectionItems) {
        Map<String, MesFrontlinePqcInspectionItem> itemByCode = inspectionItems.stream()
                .filter(Objects::nonNull)
                .filter(item -> StrUtil.isNotBlank(item.itemCode()))
                .collect(Collectors.toMap(MesFrontlinePqcInspectionItem::itemCode,
                        Function.identity(), (left, right) -> left, LinkedHashMap::new));
        List<MesPqcInspectionPieceDetailDO> details = new ArrayList<>();
        for (MesFrontlinePqcSubmitCommand.ItemResult itemResult : command.getItemResults()) {
            MesFrontlinePqcInspectionItem item = itemByCode.get(itemResult.getItemCode().trim());
            if (item == null) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "itemResults.itemCode");
            }
            MesFrontlinePqcInspectionItem.EquipmentOption selectedEquipment =
                    resolveSelectedEquipment(item, itemResult);
            List<String> values = itemResult.getSampleValues();
            if (values == null || values.size() < MesPqcInspectionItemPlan.require(task).get(item.itemCode())) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "itemResults.sampleValues");
            }
            for (int sampleIndex = 0; sampleIndex < values.size(); sampleIndex += 1) {
                PqcResultValueValidator.ValidatedValue validated;
                try {
                    validated = PqcResultValueValidator.validate(item.resultType(), values.get(sampleIndex),
                            item.standardLowerLimit(), item.standardUpperLimit(), item.standardPrecision());
                } catch (IllegalArgumentException ex) {
                    throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                            item.itemCode() + ": " + ex.getMessage());
                }
                details.add(MesPqcInspectionPieceDetailDO.builder()
                        .taskId(task.getId())
                        .sampleNo(sampleIndex + 1)
                        .itemCode(item.itemCode())
                        .itemName(item.itemName())
                        .inspectionMethod(item.inspectionMethod())
                        .standardText(item.standardText())
                        .selectedEquipmentId(selectedEquipment == null ? null : selectedEquipment.equipmentId())
                        .selectedEquipmentCode(selectedEquipment == null ? null : selectedEquipment.equipmentCode())
                        .selectedEquipmentName(selectedEquipment == null ? null : selectedEquipment.equipmentName())
                        .selectedEquipmentNumber(selectedEquipment == null ? null : selectedEquipment.equipmentNumber())
                        .standardLowerLimit(item.standardLowerLimit())
                        .standardUpperLimit(item.standardUpperLimit())
                        .standardUnit(item.standardUnit())
                        .standardPrecision(item.standardPrecision())
                        .resultType(item.resultType())
                        .itemResult(validated.normalizedValue())
                        .measuredValue(validated.normalizedValue())
                        .judgement(validated.judgement())
                        .build());
            }
        }
        Map<String, Integer> actualQuantities = details.stream().collect(Collectors.groupingBy(
                MesPqcInspectionPieceDetailDO::getItemCode, Collectors.summingInt(detail -> 1)));
        if (!MesPqcInspectionItemPlan.matchesActualQuantities(task, actualQuantities, command.getActualInspectionQuantity())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID, "actualInspectionQuantity");
        }
        return details;
    }

    static MesFrontlinePqcInspectionItem.EquipmentOption resolveSelectedEquipment(
            MesFrontlinePqcInspectionItem item, MesFrontlinePqcSubmitCommand.ItemResult itemResult) {
        boolean hasSelectedEquipment = itemResult.getSelectedEquipmentId() != null
                || StrUtil.isNotBlank(itemResult.getSelectedEquipmentNumber());
        if (!Boolean.TRUE.equals(item.equipmentRequired()) && hasSelectedEquipment) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                    item.itemCode() + ".selectedEquipment");
        }
        if (!hasSelectedEquipment) {
            return null;
        }
        if (itemResult.getSelectedEquipmentId() == null) {
            String customEquipmentText = StrUtil.trim(itemResult.getSelectedEquipmentNumber());
            if (StrUtil.isBlank(customEquipmentText) || customEquipmentText.length() > 64) {
                throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                        item.itemCode() + ".selectedEquipment");
            }
            return new MesFrontlinePqcInspectionItem.EquipmentOption(
                    null, null, null, customEquipmentText, false, Integer.MAX_VALUE);
        }
        if (StrUtil.isBlank(itemResult.getSelectedEquipmentNumber())) {
            throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                    item.itemCode() + ".selectedEquipment");
        }
        if (CollUtil.isNotEmpty(item.equipmentOptions())) {
            Optional<MesFrontlinePqcInspectionItem.EquipmentOption> configuredEquipment =
                    item.equipmentOptions().stream()
                            .filter(option -> Objects.equals(option.equipmentId(), itemResult.getSelectedEquipmentId())
                                    && Objects.equals(option.equipmentNumber(), itemResult.getSelectedEquipmentNumber()))
                            .findFirst();
            if (configuredEquipment.isPresent()) {
                return configuredEquipment.get();
            }
        }
        throw exception(PRO_FRONTLINE_PQC_RESULT_CONTRACT_INVALID,
                item.itemCode() + ".selectedEquipment");
    }

    private MesProWorkOrderDO requireWorkOrder(Long workOrderId) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectById(workOrderId);
        if (workOrder == null || workOrder.getProductId() == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "workOrderId=" + workOrderId);
        }
        return workOrder;
    }

    private static MesProWorkOrderDO requireWorkOrder(Map<Long, MesProWorkOrderDO> workOrderMap, Long workOrderId) {
        MesProWorkOrderDO workOrder = workOrderMap.get(workOrderId);
        if (workOrder == null || workOrder.getProductId() == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "workOrderId=" + workOrderId);
        }
        return workOrder;
    }

    private MesProRouteDO requireRoute(Long routeId) {
        MesProRouteDO route = routeMapper.selectByIdIgnoreDeleted(routeId);
        if (route == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "routeId=" + routeId);
        }
        return route;
    }

    private static MesProRouteDO requireRoute(Map<Long, MesProRouteDO> routeMap, Long routeId) {
        MesProRouteDO route = routeMap.get(routeId);
        if (route == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "routeId=" + routeId);
        }
        return route;
    }

    private static MesMdItemDO requireProduct(Map<Long, MesMdItemDO> itemMap, Long productId) {
        MesMdItemDO item = itemMap.get(productId);
        if (item == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "productId=" + productId);
        }
        return item;
    }

    private static void validateActiveOrderSummary(MesProWorkOrderDO workOrder, MesMdItemDO item) {
        if (StrUtil.isBlank(item.getName())) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "productName productId=" + workOrder.getProductId());
        }
        if (workOrder.getQuantity() == null || workOrder.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID,
                    "quantity workOrderId=" + workOrder.getId());
        }
    }

    private static void requireActiveOrderIdentity(MesProcessPoolActiveOrderDO activeOrder) {
        if (activeOrder == null || activeOrder.getId() == null
                || activeOrder.getWorkOrderId() == null || activeOrder.getRouteId() == null) {
            throw exception(PRO_FRONTLINE_DEVICE_ACCOUNT_CONTEXT_INVALID, "active order");
        }
    }

    private static void requireValue(Object value, String fieldName) {
        if (value == null) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, fieldName);
        }
    }

    private static void requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, fieldName);
        }
    }

    private static void requireText(String value, String fieldName) {
        if (StrUtil.isBlank(value)) {
            throw exception(PRO_FRONTLINE_SUBMIT_CONTEXT_REQUIRED, fieldName);
        }
    }

    private static boolean isAfter(LocalDateTime candidate, LocalDateTime current) {
        if (candidate == null) {
            return false;
        }
        if (current == null) {
            return true;
        }
        return candidate.isAfter(current);
    }

    private static String displayName(MesFrontlineEmployeeCandidate candidate) {
        if (candidate.nickname() != null) {
            return candidate.nickname();
        }
        return candidate.username();
    }

    private static String normalizeEquipmentCode(String value) {
        return StrUtil.isBlank(value) ? null : StrUtil.trim(value).toUpperCase(Locale.ROOT);
    }

    private static <T> Map<Long, T> mapById(Collection<T> rows, Function<T, Long> idGetter) {
        if (CollUtil.isEmpty(rows)) {
            return Map.of();
        }
        return rows.stream()
                .filter(Objects::nonNull)
                .filter(row -> idGetter.apply(row) != null)
                .collect(Collectors.toMap(idGetter, Function.identity(), (left, right) -> left, LinkedHashMap::new));
    }

    private record LatestActiveOrderContext(MesProcessPoolActiveOrderDO activeOrder, LocalDateTime latestSubmitTime) {
    }

    private record ProductionProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record PqcSourceProcessIdentity(Long regulationVersionId, Long qaProcessId) {
    }

    private record PqcRouteDeviceContext(
            String productionProcessName,
            Set<String> deviceCodes,
            Map<String, List<MesFrontlinePqcProcessRespVO.PqcDeviceParameter>> parametersByDeviceCode) {
    }

    private record RuleIdentity(String inspectionType,
                                String shiftCode,
                                Integer roundNo,
                                Integer ruleSort) {
    }

}
