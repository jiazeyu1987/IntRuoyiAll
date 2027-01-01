package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesWorkOrderRoutePin;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.iocoder.yudao.module.mes.service.qc.sampling.MesQcSamplingPlan;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_EVIDENCE_LOCKED;

import cn.hutool.core.util.IdUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionItemPlan;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderVoidedActiveOrderPageReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolDeviceParameterRuleDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamProcessDeviceDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolOrderProcessCompletionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolReportAllocationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolSubmissionReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionPieceDetailDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolPqcRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProductDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesRouteDccProjectBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.scheduleorder.MesProScheduleOrderProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationProductBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionMemberDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionPieceDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionDiffMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventRevisionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolPqcRecordMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolQuantityFragmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProcessPoolReviewCopyFieldMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProcessPoolReviewCopyMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback.MesProFeedbackMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolDeviceParameterRuleMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamProcessDeviceMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolOrderProcessCompletionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationAdjustmentAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolReportAllocationStateMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolSubmissionReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteProductMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesRouteDccProjectBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.scheduleorder.MesProScheduleOrderProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderBomMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productissue.MesWmProductIssueMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesTeamLeaderDataCleanupMapper;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderPickListBindingItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationProductBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMemberMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderTypeEnum;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderService;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSaveReqVO;
import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteMaterialGroups;
import cn.iocoder.yudao.module.mes.service.pro.route.MesOutputCompletionRule;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteOutputFactors;
import cn.iocoder.yudao.module.mes.service.pro.route.MesRouteProjectProductInvariant;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteCandidateConfigServiceImpl;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionProgress.calculateInspectionProgressPercent;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_INSPECTION_TASK_IDENTITY_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_SAMPLING_EVIDENCE_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_CONFIRM_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_SHARED_REPORT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_VERSION_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_HISTORY_AMBIGUOUS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_REPORT_ALLOCATION_QUANTITY_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_NOT_APPROVED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_WORK_ORDER_MISMATCH;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_DETAIL_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_PICK_LIST_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_PICK_LIST_CONFLICT;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_DATA_CLEANUP_CONFIRM_REQUIRED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_DATA_CLEANUP_SCOPE_CHANGED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_PROCESS_POOL_DATA_CLEANUP_BLOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddResult.ACTION_ADD;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddResult.ACTION_RECOVER;
import static cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderAddResult.ACTION_REUSE;

@Service
@Validated
public class MesTeamLeaderActiveOrderServiceImpl implements MesTeamLeaderActiveOrderService {
    @jakarta.annotation.Resource private MesPackagingLeaderAccess packagingAccess;

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper correctionReviewMapper;


    @jakarta.annotation.Resource private MesActiveOrderNcrResponsibilityReader ncrResponsibilityReader;

    private static final Logger LOGGER = LoggerFactory.getLogger(MesTeamLeaderActiveOrderServiceImpl.class);

    @Resource
    private MesProProcessMapper processMapper;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private javax.sql.DataSource dataSource;

    static final String STATUS_ACTIVE = "ACTIVE";
    static final String STATUS_REMOVED = "REMOVED";
    private static final String SIMULATION_STAGE_STAGE1 = "STAGE1";
    private static final String STAGE1_MARKER = "[STAGE1_SIMULATION]";
    private static final String CANDIDATE_STATE_ADDABLE = "ADDABLE";
    private static final String CANDIDATE_STATE_REUSABLE = "REUSABLE";
    private static final String CANDIDATE_STATE_RECOVERABLE = "RECOVERABLE";
    private static final String CANDIDATE_STATE_BLOCKED = "BLOCKED";
    private static final String SIMULATION_STAGE_LATEST_VERSION_COPY = "LATEST_VERSION_COPY";
    private static final String SIMULATION_COPY_CODE_PREFIX = "SIM-COPY-";
    private static final String PQC_STATUS_PENDING = "PENDING";
    private static final String PQC_INSPECTION_TASK_SOURCE_TYPE = "MES_PQC_INSPECTION_TASK";
    private static final String NONCONFORMANCE_REWORK = "NONCONFORMANCE_REWORK";
    private static final String INSPECTION_TYPE_FIRST = "FIRST";
    private static final String INSPECTION_TYPE_PATROL = "PATROL";
    private static final String INSPECTION_TYPE_FINAL = "FINAL";
    private static final String RULE_KEY_FIRST = "FIRST";
    private static final String RULE_KEY_PATROL = "PATROL";
    private static final String RULE_KEY_FINAL = "FINAL";
    private static final String SHIFT_FIRST = "FIRST";
    private static final String SHIFT_PATROL = "PATROL";
    private static final String SHIFT_FINAL = "FINAL";
    private static final int DEFAULT_ROUND_NO = 1;
    private static final int ACTIVE_ORDER_CANDIDATE_LIMIT = 20;
    private static final String RELEASED_ADMISSION_REASON = "生产工单已放行，不能重新加入活跃订单";
    private static final String MIGRATION_REPLAN_REASON = "生产工单工艺已迁移，但仍在使用旧工艺排产，请先重排后再加入活跃订单";
    private static final BigDecimal DEFAULT_PRODUCTION_QUANTITY_FACTOR =
            BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
    private static final String PRODUCTION_CONFIG_MIGRATION_SOURCE_ROUTE_VERSION = "ROUTE_VERSION";
    private static final String PRODUCTION_PROCESS_CONFIGS_KEY = "productionProcessConfigs";

    private final MesProcessPoolActiveOrderMapper activeOrderMapper;
    private final MesProWorkOrderService workOrderService;
    private final MesProWorkOrderMapper workOrderMapper;
    private final MesMdItemMapper itemMapper;
    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper balanceUnits;
    private final MesProcessPoolTeamMaintenanceAuditMapper auditMapper;
    private final MesProScheduleOrderMapper scheduleOrderMapper;
    private final MesProScheduleOrderProcessMapper scheduleOrderProcessMapper;
    private final MesProRouteProductMapper routeProductMapper;
    private final MesProRouteMapper routeMapper;
    private final MesProRouteVersionMapper routeVersionMapper;
    private final MesRouteDccProjectBindingMapper routeDccProjectBindingMapper;
    private final MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    private final MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper;
    private final MesProcessPoolTeamProcessDeviceMapper processDeviceMapper;
    private final MesProcessPoolReportAllocationMapper reportAllocationMapper;
    private final MesProcessPoolReportAllocationStateMapper reportAllocationStateMapper;
    private final MesProcessPoolReportAllocationAdjustmentAuditMapper reportAllocationAdjustmentAuditMapper;
    private final MesProcessPoolOrderProcessCompletionMapper orderProcessCompletionMapper;
    @Resource
    private MesTeamLeaderOrderProcessCompletionService orderProcessCompletionService;
    private final MesProProcessPoolEventMapper processPoolEventMapper;
    private final MesProFeedbackMapper feedbackMapper;
    private final MesProProcessPoolPqcRecordMapper pqcRecordMapper;
    private final MesProcessPoolSubmissionReviewMapper submissionReviewMapper;
    private final MesProcessPoolReviewCopyFieldMapper reviewCopyFieldMapper;
    private final MesProcessPoolReviewCopyMapper reviewCopyMapper;
    private final MesProProcessPoolEventRevisionDiffMapper eventRevisionDiffMapper;
    private final MesProProcessPoolEventRevisionMapper eventRevisionMapper;
    private final MesProProcessPoolQuantityFragmentMapper quantityFragmentMapper;
    private final MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper;
    private final MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper;
    private final MesQaInspectionRegulationMapper inspectionRegulationMapper;
    private final MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper;
    private final MesQaInspectionRegulationProcessMapper inspectionRegulationProcessMapper;
    private final MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper;
    private final MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper;
    private final MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper;
    private final MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesOrderReleaseCompletenessService pqcCoverageService;

    @jakarta.annotation.Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcConcessionProgressResolver concessionProgressResolver;
    private final MesWorkOrderAbnormalStateService abnormalStateService;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    private final DccProjectCodeMapper dccProjectCodeMapper;
    private final MesReportAllocationOrderChangeService reportAllocationOrderChangeService;
    private final MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper;
    private final MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper;
    private final MesProWorkOrderBomMapper workOrderBomMapper;
    @Resource
    private MesKingdeeProductionMaterialListMapper simulationMaterialListMapper;
    private final MesProEdhrBatchExecutionMapper batchExecutionMapper;
    private final MesWmProductIssueMapper productIssueMapper;
    private final MesProcessPoolWorkOrderAbnormalMapper workOrderAbnormalMapper;
    private final MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService;
    private final MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionReceiptMapper completionReceiptMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderCompletionBackfillMapper completionBackfillMapper;
    @Resource
    private MesTeamLeaderDataCleanupMapper dataCleanupMapper;
    @Resource
    private MesFixedTestOrderDownstreamCleanupService fixedTestOrderDownstreamCleanupService;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;
    @Resource
    private MesFixedTestOrderModeGuard fixedTestOrderModeGuard;

    @Resource
    private MesLocalTestRunSourceGuard localTestRunSourceGuard;

    @Resource
    private MesFixedTestOrderInitializer fixedTestOrderInitializer;
    @Resource
    private MesFixedTestOrderPickListInitializer fixedTestOrderPickListInitializer;

    private static final String FIXED_TEST_WORK_ORDER_CODE =
            "SIM-COPY-CODX-PQC-20260807-SP-WO-05-OPYAO451788352161891";
    private static final BigDecimal FIXED_TEST_WORK_ORDER_QUANTITY = new BigDecimal("5000");

    public MesTeamLeaderActiveOrderServiceImpl(MesProcessPoolActiveOrderMapper activeOrderMapper,
                                               MesProWorkOrderService workOrderService,
                                               MesProWorkOrderMapper workOrderMapper,
                                               MesMdItemMapper itemMapper,
                                               MesProcessPoolTeamMaintenanceAuditMapper auditMapper,
                                               MesProScheduleOrderMapper scheduleOrderMapper,
                                               MesProScheduleOrderProcessMapper scheduleOrderProcessMapper,
                                               MesProRouteProductMapper routeProductMapper,
                                               MesProRouteMapper routeMapper,
                                               MesProRouteVersionMapper routeVersionMapper,
                                               MesRouteDccProjectBindingMapper routeDccProjectBindingMapper,
                                               MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper,
                                               MesProcessPoolDeviceParameterRuleMapper parameterRuleMapper,
                                               MesProcessPoolTeamProcessDeviceMapper processDeviceMapper,
                                               MesProcessPoolReportAllocationMapper reportAllocationMapper,
                                               MesProcessPoolReportAllocationStateMapper reportAllocationStateMapper,
                                               MesProcessPoolReportAllocationAdjustmentAuditMapper reportAllocationAdjustmentAuditMapper,
                                               MesProcessPoolOrderProcessCompletionMapper orderProcessCompletionMapper,
                                               MesProProcessPoolEventMapper processPoolEventMapper,
                                               MesProFeedbackMapper feedbackMapper,
                                               MesProProcessPoolPqcRecordMapper pqcRecordMapper,
                                               MesProcessPoolSubmissionReviewMapper submissionReviewMapper,
                                               MesProcessPoolReviewCopyFieldMapper reviewCopyFieldMapper,
                                               MesProcessPoolReviewCopyMapper reviewCopyMapper,
                                               MesProProcessPoolEventRevisionDiffMapper eventRevisionDiffMapper,
                                               MesProProcessPoolEventRevisionMapper eventRevisionMapper,
                                               MesProProcessPoolQuantityFragmentMapper quantityFragmentMapper,
                                               MesPqcProcessInspectionAggregateDetailMapper pqcAggregateDetailMapper,
                                               MesPqcInspectionPieceDetailMapper pqcPieceDetailMapper,
                                               MesQaInspectionRegulationMapper inspectionRegulationMapper,
                                               MesQaInspectionRegulationVersionMapper inspectionRegulationVersionMapper,
                                               MesQaInspectionRegulationProcessMapper inspectionRegulationProcessMapper,
                                               MesQaInspectionRegulationItemMapper inspectionRegulationItemMapper,
                                               MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper,
                                               MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper,
                                               MesPqcInspectionTaskMapper pqcInspectionTaskMapper,
                                               MesWorkOrderAbnormalStateService abnormalStateService,
                                               MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper,
                                               DccProjectCodeMapper dccProjectCodeMapper,
                                               MesReportAllocationOrderChangeService reportAllocationOrderChangeService,
                                               MesProcessPoolActiveOrderPickListBindingMapper pickListBindingMapper,
                                               MesProcessPoolActiveOrderPickListBindingItemMapper pickListBindingItemMapper,
                                               MesProWorkOrderBomMapper workOrderBomMapper,
                                               MesProEdhrBatchExecutionMapper batchExecutionMapper,
                                               MesWmProductIssueMapper productIssueMapper,
                                               MesProcessPoolWorkOrderAbnormalMapper workOrderAbnormalMapper,
                                               MesRouteStartProductionLeaderAuthorizationService routeStartAuthorizationService,
                                               MesProEdhrNonconformanceReviewService nonconformanceReviewService) {
        this.activeOrderMapper = activeOrderMapper;
        this.workOrderService = workOrderService;
        this.workOrderMapper = workOrderMapper;
        this.itemMapper = itemMapper;
        this.auditMapper = auditMapper;
        this.scheduleOrderMapper = scheduleOrderMapper;
        this.scheduleOrderProcessMapper = scheduleOrderProcessMapper;
        this.routeProductMapper = routeProductMapper;
        this.routeMapper = routeMapper;
        this.routeVersionMapper = routeVersionMapper;
        this.routeDccProjectBindingMapper = routeDccProjectBindingMapper;
        this.processSnapshotMapper = processSnapshotMapper;
        this.parameterRuleMapper = parameterRuleMapper;
        this.processDeviceMapper = processDeviceMapper;
        this.reportAllocationMapper = reportAllocationMapper;
        this.reportAllocationStateMapper = reportAllocationStateMapper;
        this.reportAllocationAdjustmentAuditMapper = reportAllocationAdjustmentAuditMapper;
        this.orderProcessCompletionMapper = orderProcessCompletionMapper;
        this.processPoolEventMapper = processPoolEventMapper;
        this.feedbackMapper = feedbackMapper;
        this.pqcRecordMapper = pqcRecordMapper;
        this.submissionReviewMapper = submissionReviewMapper;
        this.reviewCopyFieldMapper = reviewCopyFieldMapper;
        this.reviewCopyMapper = reviewCopyMapper;
        this.eventRevisionDiffMapper = eventRevisionDiffMapper;
        this.eventRevisionMapper = eventRevisionMapper;
        this.quantityFragmentMapper = quantityFragmentMapper;
        this.pqcAggregateDetailMapper = pqcAggregateDetailMapper;
        this.pqcPieceDetailMapper = pqcPieceDetailMapper;
        this.inspectionRegulationMapper = inspectionRegulationMapper;
        this.inspectionRegulationVersionMapper = inspectionRegulationVersionMapper;
        this.inspectionRegulationProcessMapper = inspectionRegulationProcessMapper;
        this.inspectionRegulationItemMapper = inspectionRegulationItemMapper;
        this.commonRegulationProductBindingMapper = commonRegulationProductBindingMapper;
        this.commonRegulationSetVersionMemberMapper = commonRegulationSetVersionMemberMapper;
        this.pqcInspectionTaskMapper = pqcInspectionTaskMapper;
        this.abnormalStateService = abnormalStateService;
        this.releaseApplicationMapper = releaseApplicationMapper;
        this.dccProjectCodeMapper = dccProjectCodeMapper;
        this.reportAllocationOrderChangeService = reportAllocationOrderChangeService;
        this.pickListBindingMapper = pickListBindingMapper;
        this.pickListBindingItemMapper = pickListBindingItemMapper;
        this.workOrderBomMapper = workOrderBomMapper;
        this.batchExecutionMapper = batchExecutionMapper;
        this.productIssueMapper = productIssueMapper;
        this.workOrderAbnormalMapper = workOrderAbnormalMapper;
        this.routeStartAuthorizationService = routeStartAuthorizationService;
        this.nonconformanceReviewService = nonconformanceReviewService;
    }

    @Override
    public List<MesTeamLeaderActiveOrderCandidateBO> searchActiveOrderCandidates(Long leaderUserId, String keyword) {
        String searchText = keyword == null ? "" : keyword.trim();
        if (searchText.isEmpty()) {
            return List.of();
        }
        List<Long> responsibleRouteIds = routeStartAuthorizationService.listResponsibleRoutes(leaderUserId).stream()
                .map(MesProRouteDO::getId)
                .distinct()
                .toList();
        if (responsibleRouteIds.isEmpty()) {
            return List.of();
        }
        List<Long> currentProductIds = routeProductMapper.selectListByRouteIds(responsibleRouteIds).stream()
                .map(MesProRouteProductDO::getItemId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        var responsibleProductIds = new ArrayList<>(currentProductIds);
        var pinnedItems = routeProductMapper.selectPinnedItemIds(responsibleRouteIds);
        for (Long itemId : pinnedItems) {
            if (!currentProductIds.contains(itemId)) responsibleProductIds.add(itemId);
        }
        if (responsibleProductIds.isEmpty()) {
            return List.of();
        }
        List<Long> productIds = itemMapper.selectListByCodeOrNameInIds(searchText, responsibleProductIds).stream()
                .map(MesMdItemDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<MesProWorkOrderDO> workOrders = workOrderMapper.selectCandidatesByKeyword(searchText, productIds, responsibleProductIds);
        Map<Long, List<MesProcessPoolActiveOrderDO>> historyByWorkOrderId = loadCandidateHistory(workOrders);
        var pins = orderPins(workOrders);
        // 按工单而不是按物料过滤。新旧订单不能互相借用组长权限。
        workOrders = workOrders.stream().filter(order -> {
            var pin = pins.get(order.getId());
            if (pin == null) return !pinnedItems.contains(order.getProductId()) || currentProductIds.contains(order.getProductId());
            var history = historyByWorkOrderId.getOrDefault(order.getId(), List.of());
            return responsibleRouteIds.contains(pin.getRouteId()) && pin.getItemId().equals(order.getProductId())
                    && history.stream().filter(h -> STATUS_ACTIVE.equals(h.getActiveStatus())).allMatch(h ->
                    pin.getRouteId().equals(h.getRouteId()) && pin.getRouteVersionId().equals(h.getRouteVersionId()));
        }).toList();
        List<MesProWorkOrderDO> workOrdersRequiringCurrentContext = workOrders.stream()
                .filter(workOrder -> workOrder.getId() != null)
                .filter(workOrder -> {
                    List<MesProcessPoolActiveOrderDO> history =
                            historyByWorkOrderId.getOrDefault(workOrder.getId(), List.of());
                    return history.isEmpty() || history.size() == 1
                            && STATUS_REMOVED.equals(history.get(0).getActiveStatus());
                })
                .toList();
        CandidateEligibilityContext context = buildCandidateEligibilityContext(workOrdersRequiringCurrentContext, true, pins);
        List<Long> admissionIds = workOrdersRequiringCurrentContext.stream()
                .map(MesProWorkOrderDO::getId).distinct().toList();
        Set<Long> pendingReplanIds = admissionIds.isEmpty() ? Set.of()
                : new LinkedHashSet<>(routeProductMapper.selectPendingMigrationReplanIds(admissionIds, false));
        List<MesTeamLeaderActiveOrderCandidateBO> candidates = workOrders.stream()
                .map(workOrder -> toActiveOrderCandidate(workOrder, context, historyByWorkOrderId, pendingReplanIds))
                .sorted((left, right) -> Boolean.compare(right.isEligible(), left.isEligible()))
                .limit(ACTIVE_ORDER_CANDIDATE_LIMIT)
                .toList();
        Map<Long, MesProWorkOrderDO> workOrderById = workOrders.stream()
                .collect(Collectors.toMap(MesProWorkOrderDO::getId, Function.identity()));
        for (MesTeamLeaderActiveOrderCandidateBO candidate : candidates) {
            MesProWorkOrderDO workOrder = workOrderById.get(candidate.getWorkOrderId());
            MesMdItemDO product = workOrder.getProductId() == null ? null
                    : itemMapper.selectById(workOrder.getProductId());
            candidate.setProductName(product == null ? null : product.getName());
            List<MesProcessPoolActiveOrderDO> history = historyByWorkOrderId
                    .getOrDefault(workOrder.getId(), List.of());
            Long projectId = null;
            // Reusable orders retain their frozen project; new/recovered orders use the current binding.
            if (history.size() == 1 && !STATUS_REMOVED.equals(history.get(0).getActiveStatus())) {
                projectId = history.get(0).getDccProjectCodeId();
            } else if (history.isEmpty() || history.size() == 1) {
                List<Long> routeIds = context.routeIds(workOrder);
                if (routeIds.size() == 1) {
                    MesRouteDccProjectBindingDO binding = routeDccProjectBindingMapper
                            .selectCurrentByRouteId(routeIds.get(0));
                    projectId = binding == null ? null : binding.getDccProjectCodeId();
                }
            }
            DccProjectCodeDO project = projectId == null ? null : dccProjectCodeMapper.selectById(projectId);
            candidate.setProjectCode(project == null ? null : project.getProjectCode());
            if (candidate.isEligible() && !CANDIDATE_STATE_REUSABLE.equals(candidate.getCandidateState())) {
                var source = resolveProductionRouteSource(workOrder, context).source();
                var version = context.versions(workOrder, source.routeId()).get(0);
                var configs = readRouteProcessConfigs(workOrder, version).getJSONArray("batchUseConfigs");
                Map<Long, String> names = source.routeProcesses().stream().collect(Collectors.toMap(
                        MesProScheduleOrderProcessDO::getRouteProcessId, MesProScheduleOrderProcessDO::getProcessName));
                List<MesRouteMaterialGroups.Choice> choices = new ArrayList<>();
                for (Object value : configs) {
                    JSONObject config = (JSONObject) value;
                    String name = names.get(config.getLong("routeProcessId"));
                    if (name != null && MesRouteMaterialGroups.configured(config)) {
                        choices.addAll(MesRouteMaterialGroups.choices(config, version.getId(), name, itemMapper::selectListByIds));
                    }
                }
                candidate.setMaterialChoices(choices);
            }
        }
        return candidates;
    }

    private Map<Long, List<MesProcessPoolActiveOrderDO>> loadCandidateHistory(List<MesProWorkOrderDO> workOrders) {
        if (workOrders == null || workOrders.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> workOrderIds = workOrders.stream()
                .map(MesProWorkOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (workOrderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return activeOrderMapper.selectHistoryByWorkOrderIds(workOrderIds).stream()
                .filter(MesTeamLeaderActiveOrderServiceImpl::isRecoverableHistory)
                .filter(history -> history.getWorkOrderId() != null)
                .collect(Collectors.groupingBy(MesProcessPoolActiveOrderDO::getWorkOrderId,
                        LinkedHashMap::new, Collectors.toList()));
    }

    private Map<Long, MesWorkOrderRoutePin> orderPins(List<MesProWorkOrderDO> orders) {
        var ids = orders.stream().map(MesProWorkOrderDO::getId).filter(Objects::nonNull).distinct().toList();
        return ids.isEmpty() ? Map.of() : routeProductMapper.selectOrderPins(ids).stream()
                .collect(Collectors.toMap(MesWorkOrderRoutePin::getWorkOrderId, Function.identity()));
    }

    private CandidateEligibilityContext buildRouteSourceContext(List<MesProWorkOrderDO> workOrders) {
        return buildCandidateEligibilityContext(workOrders, false, orderPins(workOrders));
    }

    private CandidateEligibilityContext buildCandidateEligibilityContext(List<MesProWorkOrderDO> workOrders,
                                                                          boolean includeQaEligibility,
                                                                          Map<Long, MesWorkOrderRoutePin> pins) {
        if (workOrders == null || workOrders.isEmpty()) {
            return emptyCandidateEligibilityContext();
        }
        List<Long> workOrderProductIds = workOrders.stream()
                .filter(workOrder -> !isCancelledWorkOrder(workOrder))
                .map(MesProWorkOrderDO::getProductId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (workOrderProductIds.isEmpty()) {
            return emptyCandidateEligibilityContext();
        }
        List<MesProRouteProductDO> workOrderRouteBindings = routeProductMapper
                .selectListByItemIds(workOrderProductIds);
        Map<Long, List<MesProRouteProductDO>> routeBindingsByProductId = workOrderRouteBindings.stream()
                .filter(binding -> binding.getItemId() != null)
                .filter(binding -> binding.getRouteId() != null)
                .collect(Collectors.groupingBy(MesProRouteProductDO::getItemId));
        var versionIds = workOrders.stream().map(w -> pins.get(w.getId())).filter(Objects::nonNull)
                .map(MesWorkOrderRoutePin::getRouteVersionId).distinct().toList();
        Map<Long, MesProRouteVersionDO> frozen = versionIds.isEmpty() ? Map.of()
                : routeVersionMapper.selectBatchIds(versionIds).stream()
                .collect(Collectors.toMap(MesProRouteVersionDO::getId, Function.identity()));
        List<Long> routeIds = java.util.stream.Stream.concat(
                workOrderRouteBindings.stream().map(MesProRouteProductDO::getRouteId),
                frozen.values().stream().map(MesProRouteVersionDO::getRouteId))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (routeIds.isEmpty()) {
            return new CandidateEligibilityContext(pins, frozen, routeBindingsByProductId, Collections.emptyMap(),
                    Collections.emptySet(), Collections.emptyMap());
        }
        Set<Long> existingRouteIds = routeMapper.selectBatchIds(routeIds).stream()
                .map(MesProRouteDO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<Long> validRouteIds = routeIds.stream()
                .filter(existingRouteIds::contains)
                .toList();
        if (validRouteIds.isEmpty()) {
            return new CandidateEligibilityContext(pins, frozen, routeBindingsByProductId, Collections.emptyMap(),
                    existingRouteIds, Collections.emptyMap());
        }
        Map<Long, List<MesProRouteVersionDO>> activeRouteVersionsByRouteId = routeVersionMapper
                .selectListByRouteIds(validRouteIds).stream()
                .filter(version -> Boolean.TRUE.equals(version.getActive()))
                .filter(version -> Objects.equals("ACTIVE", version.getLifecycleStatus()))
                .filter(version -> version.getRouteId() != null)
                .filter(version -> version.getId() != null)
                .collect(Collectors.groupingBy(MesProRouteVersionDO::getRouteId));
        Map<Long, CandidateEligibility> qaEligibility = includeQaEligibility
                ? buildRouteQaEligibility(validRouteIds) : Collections.emptyMap();
        return new CandidateEligibilityContext(pins, frozen, routeBindingsByProductId, activeRouteVersionsByRouteId,
                existingRouteIds, qaEligibility);
    }

    private static RouteSourceResolution routeSourceFailure(String reason, RouteSourceFailureType failureType) {
        return new RouteSourceResolution(null, reason, failureType);
    }

    private static CandidateEligibilityContext emptyCandidateEligibilityContext() {
        return new CandidateEligibilityContext(Map.of(), Map.of(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptySet(),
                Collections.emptyMap());
    }

    private Map<Long, CandidateEligibility> buildRouteQaEligibility(Collection<Long> routeIds) {
        Map<Long, CandidateEligibility> eligibilityByRouteId = new LinkedHashMap<>();
        Map<Long, Long> dccProjectIdByRouteId = new LinkedHashMap<>();
        Map<Long, DccProjectCodeDO> enabledProjectById = new LinkedHashMap<>();
        for (Long routeId : routeIds) {
            MesRouteDccProjectBindingDO binding = routeDccProjectBindingMapper.selectCurrentByRouteId(routeId);
            if (binding == null || binding.getDccProjectCodeId() == null) {
                eligibilityByRouteId.put(routeId, blockedCandidate("工艺路线缺少 DCC 项目代码绑定"));
                continue;
            }
            DccProjectCodeDO project = dccProjectCodeMapper.selectById(binding.getDccProjectCodeId());
            if (project == null || !DccProjectCodeStatusConstants.ENABLE.equals(project.getStatus())) {
                eligibilityByRouteId.put(routeId, blockedCandidate("DCC 项目代码不存在或已停用"));
                continue;
            }
            try {
                requireCurrentRouteProducts(routeId);
            } catch (ServiceException ex) {
                eligibilityByRouteId.put(routeId, blockedCandidate(ex.getMessage()));
                continue;
            }
            dccProjectIdByRouteId.put(routeId, project.getId());
            enabledProjectById.put(project.getId(), project);
        }
        if (enabledProjectById.isEmpty()) {
            return eligibilityByRouteId;
        }
        List<Long> dccProjectIds = List.copyOf(enabledProjectById.keySet());
        Map<Long, List<MesQaInspectionRegulationDO>> regulationsByDccProjectId = inspectionRegulationMapper
                .selectListByDccProjectCodeIds(dccProjectIds).stream()
                .filter(regulation -> regulation.getDccProjectCodeId() != null)
                .collect(Collectors.groupingBy(MesQaInspectionRegulationDO::getDccProjectCodeId));
        Map<Long, MesQaInspectionRegulationVersionDO> latestPublishedVersionByRegulationId =
                regulationsByDccProjectId.values().stream()
                        .filter(regulations -> regulations.size() == 1)
                        .map(regulations -> regulations.get(0))
                        .filter(regulation -> regulation.getId() != null)
                        .map(regulation -> inspectionRegulationVersionMapper
                                .selectLatestPublishedByRegulationId(regulation.getId()))
                        .filter(Objects::nonNull)
                        .filter(version -> version.getRegulationId() != null)
                        .collect(Collectors.toMap(MesQaInspectionRegulationVersionDO::getRegulationId,
                                Function.identity(), (left, right) -> left, LinkedHashMap::new));
        for (Map.Entry<Long, Long> entry : dccProjectIdByRouteId.entrySet()) {
            Long routeId = entry.getKey();
            List<MesQaInspectionRegulationDO> regulations = regulationsByDccProjectId
                    .getOrDefault(entry.getValue(), Collections.emptyList());
            if (regulations.size() != 1) {
                eligibilityByRouteId.put(routeId, blockedCandidate("DCC 项目代码缺少唯一 QA 规程"));
                continue;
            }
            MesQaInspectionRegulationDO regulation = regulations.get(0);
            MesQaInspectionRegulationVersionDO version = latestPublishedVersionByRegulationId.get(regulation.getId());
            if (!isPublishedQaVersion(regulation, version)) {
                eligibilityByRouteId.put(routeId, blockedCandidate("QA 规程缺少最新正式发布版本"));
                continue;
            }
            eligibilityByRouteId.put(routeId, eligibleCandidate(CANDIDATE_STATE_ADDABLE));
        }
        return eligibilityByRouteId;
    }

    private static boolean isPublishedQaVersion(MesQaInspectionRegulationDO regulation,
                                                 MesQaInspectionRegulationVersionDO version) {
        return regulation != null && version != null
                && Objects.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA, regulation.getOwnerModule())
                && Objects.equals(regulation.getId(), version.getRegulationId())
                && Objects.equals("PUBLISHED", version.getLifecycleStatus());
    }

    private Map<Long, List<DccProjectCodeDO>> resolveDccProjectsByRouteId(Collection<Long> routeIds) {
        Map<Long, List<DccProjectCodeDO>> result = new LinkedHashMap<>();
        for (Long routeId : routeIds) {
            MesRouteDccProjectBindingDO binding = routeDccProjectBindingMapper.selectCurrentByRouteId(routeId);
            if (binding == null || binding.getDccProjectCodeId() == null) {
                result.put(routeId, List.of());
                continue;
            }
            DccProjectCodeDO project = dccProjectCodeMapper.selectById(binding.getDccProjectCodeId());
            if (project == null || !DccProjectCodeStatusConstants.ENABLE.equals(project.getStatus())) {
                result.put(routeId, List.of());
                continue;
            }
            result.put(routeId, List.of(project));
        }
        return result;
    }

    private static boolean isCancelledWorkOrder(MesProWorkOrderDO workOrder) {
        return workOrder != null && Objects.equals(workOrder.getStatus(),
                MesProWorkOrderStatusEnum.CANCELED.getStatus());
    }

    private MesTeamLeaderActiveOrderCandidateBO toActiveOrderCandidate(MesProWorkOrderDO workOrder,
                                                                       CandidateEligibilityContext context,
                                                                       Map<Long, List<MesProcessPoolActiveOrderDO>> historyByWorkOrderId,
                                                                       Set<Long> pendingReplanIds) {
        CandidateEligibility eligibility = evaluateCandidateEligibility(workOrder, context, historyByWorkOrderId,
                pendingReplanIds);
        return MesTeamLeaderActiveOrderCandidateBO.builder()
                .workOrderId(workOrder.getId())
                .workOrderCode(workOrder.getCode())
                .candidateState(eligibility.candidateState())
                .eligible(eligibility.eligible())
                .ineligibleReason(eligibility.ineligibleReason())
                .build();
    }

    private CandidateEligibility evaluateCandidateEligibility(MesProWorkOrderDO workOrder,
                                                               CandidateEligibilityContext context,
                                                               Map<Long, List<MesProcessPoolActiveOrderDO>> historyByWorkOrderId,
                                                               Set<Long> pendingReplanIds) {
        if (workOrder == null || workOrder.getId() == null) {
            return blockedCandidate("缺少生产工单");
        }
        if (isCancelledWorkOrder(workOrder)) {
            return blockedCandidate("生产工单已取消");
        }
        if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
            return blockedCandidate("生产工单已冻结或作废，不能加入活跃订单");
        }
        List<MesProcessPoolActiveOrderDO> history = historyByWorkOrderId
                .getOrDefault(workOrder.getId(), Collections.emptyList());
        if (!history.isEmpty()) {
            return evaluateCandidateHistory(workOrder, context, history, pendingReplanIds);
        }
        if (isReleasedWorkOrder(workOrder)) return blockedCandidate(RELEASED_ADMISSION_REASON);
        if (pendingReplanIds.contains(workOrder.getId())) return blockedCandidate(MIGRATION_REPLAN_REASON);
        RouteSourceResolution resolution = resolveProductionRouteSource(workOrder, context);
        if (resolution.source() == null) {
            return blockedCandidate(resolution.ineligibleReason());
        }
        return context.qaEligibilityByRouteId().getOrDefault(resolution.source().routeId(),
                blockedCandidate("工艺路线缺少 DCC/QA 正式配置"));
    }

    private CandidateEligibility evaluateCandidateHistory(MesProWorkOrderDO workOrder,
                                                           CandidateEligibilityContext context,
                                                           List<MesProcessPoolActiveOrderDO> history,
                                                           Set<Long> pendingReplanIds) {
        if (history.stream().anyMatch(order -> "CLOSED".equals(order.getActiveStatus()))) {
            return blockedCandidate("生产工单已关闭或已放行，不能重新加入活跃订单");
        }
        if (history.size() > 1) {
            return blockedCandidate(exception(PRO_PROCESS_POOL_ACTIVE_ORDER_HISTORY_AMBIGUOUS, workOrder.getId(),
                    history.stream().map(MesProcessPoolActiveOrderDO::getId).toList()).getMessage());
        }
        MesProcessPoolActiveOrderDO historicalOrder = history.get(0);
        if (STATUS_ACTIVE.equals(historicalOrder.getActiveStatus())) {
            return eligibleCandidate(CANDIDATE_STATE_REUSABLE);
        }
        if (STATUS_REMOVED.equals(historicalOrder.getActiveStatus())) {
            if (isReleasedWorkOrder(workOrder)) return blockedCandidate(RELEASED_ADMISSION_REASON);
            if (pendingReplanIds.contains(workOrder.getId())) return blockedCandidate(MIGRATION_REPLAN_REASON);
            RouteSourceResolution resolution = resolveProductionRouteSource(workOrder, context);
            if (resolution.source() == null) {
                return blockedCandidate(resolution.ineligibleReason());
            }
            CandidateEligibility currentQaEligibility = context.qaEligibilityByRouteId().getOrDefault(
                    resolution.source().routeId(), blockedCandidate("工艺路线缺少 DCC/QA 正式配置"));
            if (!currentQaEligibility.eligible()) {
                return currentQaEligibility;
            }
            return eligibleCandidate(CANDIDATE_STATE_RECOVERABLE);
        }
        return blockedCandidate("活跃订单历史状态无效：activeOrderId=" + historicalOrder.getId()
                + "，activeStatus=" + historicalOrder.getActiveStatus());
    }

    private RouteSourceResolution resolveProductionRouteSource(MesProWorkOrderDO workOrder,
                                                               CandidateEligibilityContext context) {
        if (isCancelledWorkOrder(workOrder)) {
            return routeSourceFailure("生产工单已取消", RouteSourceFailureType.WORK_ORDER);
        }
        if (workOrder.getProductId() == null) {
            return routeSourceFailure("缺少产品ID", RouteSourceFailureType.ROUTE);
        }
        List<Long> boundRouteIds = context.routeIds(workOrder);
        if (boundRouteIds.isEmpty()) {
            return routeSourceFailure("缺少产品工艺路线绑定", RouteSourceFailureType.ROUTE);
        }
        List<Long> routeIds = boundRouteIds.stream()
                .filter(context.existingRouteIds()::contains)
                .toList();
        if (routeIds.isEmpty()) {
            return routeSourceFailure("产品工艺路线绑定指向已删除路线", RouteSourceFailureType.ROUTE);
        }
        if (routeIds.size() > 1) {
            return routeSourceFailure("产品工艺路线绑定不唯一", RouteSourceFailureType.ROUTE);
        }
        Long routeId = routeIds.get(0);
        List<MesProRouteVersionDO> activeRouteVersions = context.versions(workOrder, routeId);
        if (activeRouteVersions.isEmpty()) {
            return routeSourceFailure("工艺路线缺少ACTIVE版本", RouteSourceFailureType.ROUTE);
        }
        if (activeRouteVersions.size() > 1) {
            return routeSourceFailure("工艺路线ACTIVE版本不唯一", RouteSourceFailureType.ROUTE);
        }
        MesProRouteVersionDO activeRouteVersion = activeRouteVersions.get(0);
        JSONObject configs = readRouteProcessConfigs(workOrder, activeRouteVersion);
        String problem = MesRouteOutputFactors.problem(configs);
        if (problem != null) return routeSourceFailure(problem, RouteSourceFailureType.OUTPUT_FACTORS);
        List<MesProScheduleOrderProcessDO> routeProcesses = toRouteProcessSources(workOrder, activeRouteVersion, configs);
        if (routeProcesses.isEmpty()) {
            return routeSourceFailure("工艺路线快照缺少正式工序", RouteSourceFailureType.ROUTE);
        }
        return new RouteSourceResolution(new ActiveOrderRouteSource(routeId,
                activeRouteVersion.getId(), routeProcesses), null, null);
    }

    private List<MesProScheduleOrderProcessDO> toRouteProcessSources(MesProWorkOrderDO workOrder,
                                                                     MesProRouteVersionDO routeVersion) {
        JSONObject configs = readRouteProcessConfigs(workOrder, routeVersion);
        String problem = MesRouteOutputFactors.problem(configs);
        if (problem != null) throw invalidParamException("{}", problem);
        return toRouteProcessSources(workOrder, routeVersion, configs);
    }

    private JSONObject readRouteProcessConfigs(MesProWorkOrderDO workOrder, MesProRouteVersionDO routeVersion) {
        if (routeVersion == null || routeVersion.getRouteSnapshotJson() == null
                || routeVersion.getRouteSnapshotJson().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    workOrder == null ? null : workOrder.getId());
        }
        JSONObject root = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        return root == null ? null : root.getJSONObject("configSnapshots");
    }

    private List<MesProScheduleOrderProcessDO> toRouteProcessSources(MesProWorkOrderDO workOrder,
                                                                     MesProRouteVersionDO routeVersion,
                                                                     JSONObject configSnapshots) {
        JSONObject flowGraph = configSnapshots == null ? null : configSnapshots.getJSONObject("flowGraph");
        JSONArray nodes = flowGraph == null ? null : flowGraph.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    workOrder == null ? null : workOrder.getId());
        }
        Map<Long, JSONObject> scheduleConfigByRouteProcessId = scheduleConfigByRouteProcessId(configSnapshots);
        BigDecimal quantity = activeOrderQuantitySnapshot(workOrder).setScale(6, RoundingMode.HALF_UP);
        List<MesProScheduleOrderProcessDO> processes = new ArrayList<>();
        Set<ProcessIdentity> processIdentities = new LinkedHashSet<>();
        for (int index = 0; index < nodes.size(); index++) {
            JSONObject node = nodes.getJSONObject(index);
            Long routeProcessId = node == null ? null : node.getLong("routeProcessId");
            Long processId = node == null ? null : node.getLong("processId");
            if (routeProcessId == null || processId == null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                        workOrder == null ? null : workOrder.getId());
            }
            if (!node.containsKey("sopFileUrl")
                    || (node.get("sopFileUrl") != null && !(node.get("sopFileUrl") instanceof String))) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, routeVersion.getId());
            }
            String processCode = node.getString("processCode");
            String processName = node.getString("processName");
            if (processCode == null || processCode.isBlank() || processName == null || processName.isBlank()) {
                MesProProcessDO formalProcess = processMapper == null ? null
                        : processMapper.selectByIdIgnoreDeleted(processId);
                if (processCode == null || processCode.isBlank()) {
                    processCode = formalProcess == null ? null : formalProcess.getCode();
                }
                if (processName == null || processName.isBlank()) {
                    processName = formalProcess == null ? null : formalProcess.getName();
                }
            }
            processCode = requireSnapshotText(processCode, workOrder == null ? null : workOrder.getId());
            processName = requireSnapshotText(processName, workOrder == null ? null : workOrder.getId());
            ProcessIdentity identity = new ProcessIdentity(routeProcessId, processId);
            if (!processIdentities.add(identity)) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                        workOrder == null ? null : workOrder.getId());
            }
            JSONObject scheduleConfig = scheduleConfigByRouteProcessId.get(routeProcessId);
            BigDecimal factor = scheduleConfig == null || scheduleConfig.getBigDecimal("productionQuantityFactor") == null
                    ? DEFAULT_PRODUCTION_QUANTITY_FACTOR
                    : scheduleConfig.getBigDecimal("productionQuantityFactor");
            processes.add(MesProScheduleOrderProcessDO.builder()
                    .routeProcessId(routeProcessId)
                    .routeVersionId(routeVersion.getId())
                    .processId(processId)
                    .processCode(processCode)
                    .processName(processName)
                    .enabled(Boolean.TRUE)
                    .productionQuantityFactor(factor)
                    .plannedQuantity(quantity.multiply(productionQuantityFactorOrDefault(factor))
                            .setScale(6, RoundingMode.HALF_UP))
                    .build());
        }
        return processes;
    }

    private Map<Long, JSONObject> scheduleConfigByRouteProcessId(JSONObject configSnapshots) {
        JSONArray scheduleUseConfigs = configSnapshots == null ? null : configSnapshots.getJSONArray("scheduleUseConfigs");
        if (scheduleUseConfigs == null || scheduleUseConfigs.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, JSONObject> result = new LinkedHashMap<>();
        for (int index = 0; index < scheduleUseConfigs.size(); index++) {
            JSONObject config = scheduleUseConfigs.getJSONObject(index);
            Long routeProcessId = config == null ? null : config.getLong("routeProcessId");
            if (routeProcessId == null || Boolean.FALSE.equals(config.getBoolean("enabled"))) {
                continue;
            }
            result.put(routeProcessId, config);
        }
        return result;
    }

    private static List<PqcInspectionRule> parseCanonicalInspectionRules(MesQaInspectionRegulationVersionDO version) {
        return cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcInspectionRulePlan.require(version)
                .stream().map(stage -> new PqcInspectionRule(stage.ruleKey(), stage.inspectionType(),
                        stage.shiftCode(), stage.required())).toList();
    }

    private static String validateInspectionRuleTruthTable(List<PqcInspectionRule> rules,
                                                           List<MesQaInspectionRegulationItemDO> items) {
        return validateInspectionRuleTruthTable(rules, items, true);
    }

    private static String validateInspectionRuleTruthTable(List<PqcInspectionRule> rules,
                                                           List<MesQaInspectionRegulationItemDO> items,
                                                           boolean requireEveryEnabledRuleCoverage) {
        if (rules == null || rules.isEmpty()) {
            return "QA规程缺少检验类型规则";
        }
        if (rules.stream().noneMatch(PqcInspectionRule::required)) {
            return "QA规程缺少启用检验类型规则";
        }
        Set<String> itemInspectionTypes = new LinkedHashSet<>();
        for (MesQaInspectionRegulationItemDO item : items) {
            String inspectionType = normalizeInspectionType(item.getInspectionType());
            if (inspectionType == null) {
                return "QA检验类型无效";
            }
            itemInspectionTypes.add(inspectionType);
        }
        for (String inspectionType : itemInspectionTypes) {
            List<PqcInspectionRule> typeRules = rules.stream()
                    .filter(rule -> Objects.equals(inspectionType, rule.inspectionType()))
                    .toList();
            if (typeRules.isEmpty()) {
                return "QA检验类型无效";
            }
            if (typeRules.stream().noneMatch(PqcInspectionRule::required)) {
                return "QA规程缺少启用检验类型规则";
            }
        }
        if (!requireEveryEnabledRuleCoverage) {
            return null;
        }
        for (PqcInspectionRule rule : rules) {
            if (!rule.required()) {
                continue;
            }
            boolean hasItems = items.stream()
                    .anyMatch(item -> Objects.equals(rule.inspectionType(),
                            normalizeInspectionType(item.getInspectionType())));
            if (!hasItems) {
                return "QA检验规则缺少对应检验项目";
            }
        }
        return null;
    }

    private String validateRuleInspectionQuantity(BigDecimal plannedQuantity,
                                                  List<MesQaInspectionRegulationItemDO> items,
                                                  PqcInspectionRule rule) {
        var matchingItems = items.stream().filter(item -> Objects.equals(rule.inspectionType(),
                normalizeInspectionType(item.getInspectionType()))).toList();
        if (matchingItems.isEmpty()) return "缺少检验类型规则";
        for (var item : matchingItems) {
            String reason = Objects.equals(INSPECTION_TYPE_PATROL, rule.inspectionType())
                    ? validatePatrolInspectionQuantity(plannedQuantity, List.of(item))
                    : validateFixedInspectionQuantity(List.of(item), rule.inspectionType());
            if (reason != null) return reason;
        }
        return null;
    }

    private String validateFixedInspectionQuantity(List<MesQaInspectionRegulationItemDO> items,
                                                   String inspectionType) {
        Integer quantity = null;
        for (MesQaInspectionRegulationItemDO item : items) {
            if (!Objects.equals(inspectionType, normalizeInspectionType(item.getInspectionType()))) {
                continue;
            }
            Integer itemQuantity = item.getFirstInspectionQuantity();
            if (itemQuantity == null || itemQuantity <= 0) {
                return "固定检验数量无效";
            }
            if (quantity != null && !Objects.equals(quantity, itemQuantity)) {
                return "同一检验类型存在不同固定数量";
            }
            quantity = itemQuantity;
        }
        return quantity == null ? "缺少检验类型规则" : null;
    }

    private String validatePatrolInspectionQuantity(BigDecimal plannedQuantity,
                                                     List<MesQaInspectionRegulationItemDO> items) {
        try {
            for (var item : items) {
                MesQcSamplingPlan.calculate(plannedQuantity, item.getInspectionLevel(), item.getAql());
            }
            return items.isEmpty() ? "缺少巡检规则" : null;
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
    }

    private CandidateEligibility blockedCandidate(String reason) {
        return new CandidateEligibility(false, CANDIDATE_STATE_BLOCKED, reason);
    }

    private CandidateEligibility eligibleCandidate(String candidateState) {
        return new CandidateEligibility(true, candidateState, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_ADD")
    public MesTeamLeaderActiveOrderAddResult addActiveOrder(MesTeamLeaderActiveOrderAddReqBO reqBO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", reqBO == null ? null : reqBO.getLeaderUserId());
        MesWorkflowDiagnostics.reference("workOrderId", reqBO == null ? null : reqBO.getWorkOrderId());

        if (reqBO == null || reqBO.getLeaderUserId() == null || reqBO.getWorkOrderId() == null
                || reqBO.getIdempotencyKey() == null || reqBO.getIdempotencyKey().isBlank()) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrder");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        if (Boolean.TRUE.equals(reqBO.getSimulated())) {
            validateSimulationRunId(reqBO.getSimulationRunId());
            if (!Objects.equals(SIMULATION_STAGE_LATEST_VERSION_COPY, reqBO.getSimulationStage())) {
                throw new IllegalArgumentException("SIMULATION_COPY_STAGE_INVALID");
            }
        }
        // 从首次校验起就使用锁定的当前工单，避免等待放行或重排后仍按旧状态入池。
        MesProWorkOrderDO workOrder = workOrderService.validateWorkOrderExistsForUpdate(reqBO.getWorkOrderId());
        localTestRunSourceGuard.requireProductionAdmission(workOrder);
        nonconformanceReviewService.ensureWorkOrderNotFrozen(workOrder.getId(), "加入活跃订单");
        MesProcessPoolActiveOrderPickListBindingDO pickList = null;
        if (!Boolean.TRUE.equals(reqBO.getForceNewVersionUpgradeOrder())) {
            MesTeamLeaderActiveOrderAddResult historicalResult = resolveActiveOrderHistory(reqBO, pickList, workOrder);
            if (historicalResult != null) {
                return historicalResult;
            }
            requireUnreleasedWorkOrderForAdmission(workOrder);
        }
        BigDecimal erpFixedQuantity = activeOrderQuantitySnapshot(workOrder);
        ActiveOrderRouteSource routeSource = reqBO.getTargetRouteVersionId() == null
                ? requireProductionRouteSourceForAdd(workOrder)
                : resolveVersionUpgradeRouteSource(workOrder, reqBO.getTargetRouteVersionId());
        Long routeId = routeSource.routeId();
        if (routeMapper.selectByIdForUpdate(routeId) == null) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_NOT_EXISTS);
        }
        routeStartAuthorizationService.assertCanJoinRoute(reqBO.getLeaderUserId(), routeId);
        Long routeVersionId = routeSource.routeVersionId();
        if (reqBO.getTargetRouteVersionId() == null) {
            requireCurrentAdmissionVersion(workOrder, routeSource);
        }
        MesProcessPoolActiveOrderDO existing = selectExistingActiveOrder(reqBO.getWorkOrderId(), routeId,
                routeVersionId);
        if (existing != null && !Boolean.TRUE.equals(reqBO.getForceNewVersionUpgradeOrder())) {
            return addResult(existing.getId(), ACTION_REUSE, reqBO.getWorkOrderId(), null);
        }
        if (!Boolean.TRUE.equals(reqBO.getForceNewVersionUpgradeOrder())) {
            requireMigrationReplannedForAdmission(workOrder.getId());
        }
        ActiveOrderQaSource qaSource = reqBO.getTargetQaRegulationVersionId() == null
                ? requireLatestQaSource(routeId, workOrder)
                : resolveVersionUpgradeQaSource(routeId, reqBO.getTargetQaRegulationVersionId(),
                workOrder);
        LocalDateTime joinedAt = LocalDateTime.now();
        MesProcessPoolActiveOrderDO activeOrder = MesProcessPoolActiveOrderDO.builder()
                .leaderUserId(reqBO.getLeaderUserId())
                .workOrderId(reqBO.getWorkOrderId())
                .routeId(routeId)
                .routeVersionId(routeVersionId)
                .dccProjectCodeId(qaSource.dccProjectCodeId())
                .qaRegulationId(qaSource.regulation().getId())
                .qaRegulationVersionId(qaSource.version().getId())
                .erpFixedQuantitySnapshot(erpFixedQuantity)
                .activeStatus(STATUS_ACTIVE)
                .businessStatus(STATUS_ACTIVE)
                .joinedAt(joinedAt)
                .sortOrder(nextSortOrderForLeader(reqBO.getLeaderUserId()))
                .simulated(Boolean.TRUE.equals(reqBO.getSimulated()) ? Boolean.TRUE : null)
                .simulationStage(Boolean.TRUE.equals(reqBO.getSimulated()) ? reqBO.getSimulationStage() : null)
                .simulationRunId(Boolean.TRUE.equals(reqBO.getSimulated()) ? reqBO.getSimulationRunId() : null)
                .version(0)
                .build();
        // 先解析全部工序；缺少选择、清单歧义或型号不匹配时，不产生订单或工序写入。
        var plannedSnapshots = buildProcessSnapshots(activeOrder, erpFixedQuantity, routeSource.routeProcesses(),
                workOrder.getMaterialSpecification(), reqBO.getMaterialSelections());
        List<PlannedPqcTask> pqcTaskPlan = preparePqcTaskPlan(activeOrder, qaSource);
        try {
            MesWorkflowDiagnostics.stage("PERSIST_ACTIVE_ORDER");
            activeOrderMapper.insert(activeOrder);
            MesWorkflowDiagnostics.reference("activeOrderId", activeOrder.getId());
        } catch (DuplicateKeyException ex) {
            MesProcessPoolActiveOrderDO concurrentlyAdded = selectExistingActiveOrder(reqBO.getWorkOrderId(), routeId,
                    routeVersionId);
            if (concurrentlyAdded != null) {
                return addResult(concurrentlyAdded.getId(), ACTION_REUSE, reqBO.getWorkOrderId(), null);
            }
            if (!Boolean.TRUE.equals(reqBO.getForceNewVersionUpgradeOrder())) {
                MesTeamLeaderActiveOrderAddResult concurrentlyResolved = resolveActiveOrderHistory(reqBO, pickList, workOrder);
                if (concurrentlyResolved != null) {
                    return concurrentlyResolved;
                }
            }
            throw ex;
        }
        plannedSnapshots.forEach(snapshot -> snapshot.setActiveOrderId(activeOrder.getId()));
        insertProcessSnapshots(plannedSnapshots);
        freezePqcQaSourceSnapshot(activeOrder, qaSource);
        if (!Boolean.TRUE.equals(activeOrder.getSimulated())) {
            insertInitialPqcInspectionTasks(activeOrder, pqcTaskPlan);
        }
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, reqBO.getLeaderUserId(), "ADD_ACTIVE_ORDER",
                "ACTIVE_ORDER", activeOrder.getId(), null,
                activeOrder.toString());
        appendActiveOrderGxpAudit("mes.active-order.add",
                "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#addActiveOrder",
                "生产组长加入活跃订单", null, activeOrder, "JOIN");
        // Test copies prepare isolated simulation data; only formal orders dispatch production work.
        if (!Boolean.TRUE.equals(reqBO.getSimulated())) {
            handoffService.productionReady(activeOrder.getId(), reqBO.getLeaderUserId());
        }
        return addResult(activeOrder.getId(), ACTION_ADD, reqBO.getWorkOrderId(), null);
    }

    /**
     * Reset the one fixed simulation fixture used by the active-order acceptance page.
     * Mutable runtime facts are removed only for the exact current-tenant work order.
     * Append-only batch trace evidence is retained; the work-order master is kept for the formal add flow.
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderActiveOrderTestResetResult resetFixedSimulationActiveOrder(Long leaderUserId) {
        fixedTestOrderModeGuard.requireEnabled(leaderUserId);
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0 || leaderUserId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "resetFixedSimulationActiveOrder");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        fixedTestOrderInitializer.createWorkOrderIfMissing(leaderUserId);
        fixedTestOrderPickListInitializer.prepareForReset(FIXED_TEST_WORK_ORDER_CODE, leaderUserId);
        fixedTestOrderInitializer.ensureTestRouteProductBinding(leaderUserId);
        // Every tenant resets its own order without importing route or QA definitions.
        MesProWorkOrderDO workOrder = workOrderMapper.selectByTenantIdAndCodeForUpdate(
                tenantId, FIXED_TEST_WORK_ORDER_CODE);
        if (workOrder == null || workOrder.getId() == null) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS, FIXED_TEST_WORK_ORDER_CODE);
        }
        if (workOrder.getTenantId() != null && !Objects.equals(workOrder.getTenantId(), tenantId)) {
            throw new IllegalStateException("FIXED_ACTIVE_ORDER_TEST_RESET_TENANT_SCOPE_MISMATCH");
        }
        List<MesProcessPoolActiveOrderDO> activeOrders = activeOrderMapper.selectList(
                new LambdaQueryWrapperX<MesProcessPoolActiveOrderDO>()
                        .eq(MesProcessPoolActiveOrderDO::getTenantId, tenantId)
                        .eq(MesProcessPoolActiveOrderDO::getWorkOrderId, workOrder.getId())
                        .orderByAsc(MesProcessPoolActiveOrderDO::getId)
                        .last("FOR UPDATE"));
        if (activeOrders.isEmpty()) {
            fixedTestOrderInitializer.requireNoOrphanRuntime(tenantId, workOrder.getId());
            workOrder.setStatus(MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                    .setQuantity(FIXED_TEST_WORK_ORDER_QUANTITY)
                    .setTemporaryFrozen(Boolean.FALSE).setQuantityProduced(BigDecimal.ZERO);
            workOrderMapper.updateById(workOrder);
            MesTeamLeaderActiveOrderAddResult added = addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                    .leaderUserId(leaderUserId).workOrderId(workOrder.getId())
                    .idempotencyKey("ACTIVE_ORDER_TEST_RESET:" + tenantId + ":" + workOrder.getId()).build());
            if (added == null || added.getActiveOrderId() == null) throw new IllegalStateException("FIXED_ACTIVE_ORDER_TEST_RESET_ADD_FAILED");
            TeamMaintenanceAuditSupport.insertAudit(auditMapper, leaderUserId, "RESET_FIXED_TEST_ORDER",
                    "ACTIVE_ORDER", added.getActiveOrderId(), "workOrderId=" + workOrder.getId() + ",activeOrderIds=[]",
                    "newActiveOrderId=" + added.getActiveOrderId() + ",firstActivation=true,retainedAuditEvidence=true");
            return MesTeamLeaderActiveOrderTestResetResult.builder()
                    .workOrderCode(FIXED_TEST_WORK_ORDER_CODE).workOrderId(workOrder.getId())
                    .previousActiveOrderCount(0L).activeOrderId(added.getActiveOrderId()).action(added.getAction())
                    .deletedEventCount(0L).deletedBatchExecutionCount(0L).deletedRecordExecutionCount(0L).build();
        }
        MesProcessPoolActiveOrderDO simulationOwner = activeOrders.get(0);
        for (MesProcessPoolActiveOrderDO order : activeOrders) {
            requireCleanupIdentity(simulationOwner, order.getTenantId(), order.getSimulated(),
                    order.getSimulationStage(), order.getSimulationRunId(), true);
            // The fixed-test maintenance entry can reset historical cycles across leaders.
            // Scope is established by tenant and the exact fixed work order, not its former operator.
            if (!Objects.equals(order.getWorkOrderId(), workOrder.getId())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                        "测试工单历史活跃记录不属于指定工单，activeOrderId=" + order.getId());
            }
        }
        List<Long> activeOrderIds = activeOrders.stream().map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull).toList();
        List<Long> workOrderIds = List.of(workOrder.getId());
        List<Long> resetBackfillIds = dataCleanupMapper.selectResetCompletionBackfillIdsForUpdate(tenantId, activeOrderIds);
        List<Long> releaseApplicationIds = dataCleanupMapper
                .selectResetReleaseApplicationIdsForUpdate(tenantId, activeOrderIds);
        List<Long> activeOrderWorkOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> batchIds = dataCleanupMapper.selectBatchExecutionIdsByWorkOrderIds(tenantId, workOrderIds);
        List<Long> eventIds = dataCleanupMapper.selectEventIdsByWorkOrderIds(tenantId, workOrderIds);
        for (Long eventId : eventIds) {
            var event = processPoolEventMapper.selectByIdForUpdate(eventId);
            if (event == null || !Objects.equals(event.getWorkOrderId(), workOrder.getId())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "missing reset event=" + eventId);
            }
            requireCleanupIdentity(simulationOwner, event.getTenantId(), event.getSimulated(),
                    event.getSimulationStage(), event.getSimulationRunId(), true);
            for (var reference : dataCleanupMapper.selectSimulationEventAllocationsForUpdate(tenantId, eventId)) {
                requireCleanupIdentity(simulationOwner, reference.getTenantId(), reference.getSimulated(),
                        reference.getSimulationStage(), reference.getSimulationRunId(), true);
                if (!activeOrderIds.contains(reference.getActiveOrderId())) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "shared reset allocation");
                }
            }
        }
        if (!eventIds.isEmpty()) {
            for (var reference : dataCleanupMapper.selectCleanupReferencingTasksForUpdate(new LinkedHashSet<>(eventIds))) {
                requireCleanupIdentity(simulationOwner, reference.getTenantId(), reference.getSimulated(),
                        reference.getSimulationStage(), reference.getSimulationRunId(), true);
                if (!activeOrderIds.contains(reference.getActiveOrderId())
                        || !Objects.equals(workOrder.getId(), reference.getWorkOrderId())) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "shared reset PQC task");
                }
            }
        }
        List<Long> pqcTaskIds = new ArrayList<>();
        List<Long> executionIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectBatchRecordExecutionIds(tenantId, batchIds);
        // Field audits resolve their form/batch context through these live records.
        // Keeping the audit rows while deleting their source would create orphaned evidence.
        if (!executionIds.isEmpty()
                && !dataCleanupMapper.selectExecutionFieldAuditBatchIdsForUpdate(tenantId, executionIds).isEmpty()) {
            throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                    "存在表单填写审计日志，重置会丢失执行及批次上下文；请保留原记录");
        }
        List<Long> releaseTransactionIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectReleaseTransactionIds(tenantId, batchIds);
        List<Long> recordbookIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectRecordbookIds(tenantId, batchIds);
        List<Long> recordbookEntryIds = recordbookIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectRecordbookEntryIds(tenantId, recordbookIds);
        List<Long> formInstanceIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectFormInstanceIds(tenantId, batchIds);
        List<Long> travelerIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectTravelerIds(tenantId, batchIds);
        List<Long> feedbackIds = dataCleanupMapper.selectFeedbackIds(tenantId, workOrderIds);

        // Completion sources can span multiple rework cycles of this same fixed work order.
        List<MesProcessPoolReportAllocationDO> resetAllocations = new ArrayList<>();
        for (MesProcessPoolActiveOrderDO order : activeOrders) {
            var allocations = dataCleanupMapper.selectSimulationAllocationsForUpdate(tenantId, order.getId());
            for (var allocation : allocations) {
                requireCleanupIdentity(order, allocation.getTenantId(), allocation.getSimulated(),
                        allocation.getSimulationStage(), allocation.getSimulationRunId(), true);
                if (!Objects.equals(allocation.getActiveOrderId(), order.getId())
                        || !eventIds.contains(allocation.getEventId())) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven reset allocation source");
                }
            }
            resetAllocations.addAll(allocations);
        }
        // Validate the actual historical child candidates before even changing the work order.
        for (MesProcessPoolActiveOrderDO order : activeOrders) {
            var tasks = dataCleanupMapper.selectCleanupTasksForUpdate(tenantId, order.getId());
            var pieces = requireSimulationTaskEvidence(order, tasks, true);
            tasks.stream().map(MesPqcInspectionTaskDO::getId).filter(Objects::nonNull)
                    .filter(id -> !pqcTaskIds.contains(id)).forEach(pqcTaskIds::add);
            var records = requireSimulationOwnChildSources(order, new LinkedHashSet<>(eventIds), true, true);
            requireSimulationChildEvidence(order, resetAllocations, new LinkedHashSet<>(eventIds),
                    tasks, pieces, records, true, new LinkedHashSet<>(resetBackfillIds));
        }
        if (!feedbackIds.isEmpty()) {
            // A work-order link alone cannot establish exclusive ownership of a feedback.
            Set<Long> provenFeedbackIds = new LinkedHashSet<>();
            for (Long eventId : eventIds) {
                var event = processPoolEventMapper.selectByIdForUpdate(eventId);
                if (Objects.equals(event.getFeedbackSourceType(), "MES_PRO_FEEDBACK")
                        && event.getFeedbackSourceId() != null) {
                    provenFeedbackIds.add(event.getFeedbackSourceId());
                }
            }
            if (!provenFeedbackIds.equals(new LinkedHashSet<>(feedbackIds))) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven reset feedback source");
            }
            for (var reference : dataCleanupMapper.selectCleanupFeedbackEventsForUpdate(feedbackIds)) {
                requireCleanupIdentity(simulationOwner, reference.getTenantId(), reference.getSimulated(),
                        reference.getSimulationStage(), reference.getSimulationRunId(), true);
                if (!eventIds.contains(reference.getId())) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "shared reset feedback source");
                }
            }
        }

        workOrder.setStatus(MesProWorkOrderStatusEnum.CONFIRMED.getStatus())
                .setQuantity(FIXED_TEST_WORK_ORDER_QUANTITY)
                .setTemporaryFrozen(Boolean.FALSE)
                .setQuantityProduced(BigDecimal.ZERO);
        workOrderMapper.updateById(workOrder);

        // Retain old-cycle handoff history, and close its pending actions before removing runtime facts.
        for (Long oldActiveOrderId : activeOrderIds) {
            handoffService.retireCycle(oldActiveOrderId, leaderUserId, workOrder.getId());
        }
        fixedTestOrderDownstreamCleanupService.cleanup(tenantId, workOrder.getId(), activeOrderIds,
                batchIds, executionIds, releaseApplicationIds);
        if (!activeOrderIds.isEmpty()) {
            dataCleanupMapper.deleteFeedbackMaterials(tenantId, activeOrderIds);
        }
        if (!feedbackIds.isEmpty()) {
            dataCleanupMapper.deleteFeedbackImportRecords(tenantId, feedbackIds);
            dataCleanupMapper.deleteFeedbackMaterialsByFeedbackIds(tenantId, feedbackIds);
            dataCleanupMapper.deleteFeedbacks(tenantId, feedbackIds);
        }
        if (!eventIds.isEmpty()) {
            dataCleanupMapper.deleteFifoAllocationLines(tenantId, eventIds, workOrderIds);
            dataCleanupMapper.deleteEventRevisionDiffs(tenantId, eventIds);
            dataCleanupMapper.deleteEventRevisions(tenantId, eventIds);
            dataCleanupMapper.deleteSubmissionReviews(tenantId, eventIds);
            dataCleanupMapper.deleteReviewCopyFields(tenantId, eventIds);
            dataCleanupMapper.deleteReviewCopies(tenantId, eventIds);
            dataCleanupMapper.deleteQuantityFragments(tenantId, eventIds);
            dataCleanupMapper.deletePqcRecords(tenantId, eventIds);
            dataCleanupMapper.deleteAllocationStates(tenantId, eventIds);
            dataCleanupMapper.deleteEvents(tenantId, eventIds);
        }
        dataCleanupMapper.deleteProcessPoolRows(tenantId, workOrderIds);
        if (!activeOrderIds.isEmpty()) {
            dataCleanupMapper.deleteAllocationAdjustmentAudits(tenantId, activeOrderIds);
            dataCleanupMapper.deleteAllocations(tenantId, activeOrderIds);
            dataCleanupMapper.deletePqcAggregateDetails(tenantId, activeOrderIds);
            if (!pqcTaskIds.isEmpty()) {
                dataCleanupMapper.deletePqcPieceDetails(tenantId, pqcTaskIds);
            }
            dataCleanupMapper.deletePqcTasks(tenantId, activeOrderIds);
            dataCleanupMapper.deleteProcessSnapshots(tenantId, activeOrderIds);
            dataCleanupMapper.deleteTransferTraces(tenantId, activeOrderIds);
        }
        List<Long> bindingIds = activeOrderIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectPickListBindingIds(tenantId, activeOrderIds);
        if (!activeOrderIds.isEmpty()) {
            if (!bindingIds.isEmpty()) {
                dataCleanupMapper.deletePickListBindingItems(tenantId, bindingIds);
            }
            dataCleanupMapper.deletePickListBindings(tenantId, activeOrderIds);
        }
        dataCleanupMapper.deleteWorkOrderAbnormals(tenantId, workOrderIds);
        if (!activeOrderWorkOrderIds.isEmpty()) {
            dataCleanupMapper.deleteOrderProcessCompletions(tenantId, activeOrderWorkOrderIds);
        }
        if (!activeOrderIds.isEmpty()) {
            dataCleanupMapper.deleteCompletionBackfills(tenantId, activeOrderIds);
            dataCleanupMapper.deleteCompletionReceipts(tenantId, activeOrderIds);
        }
        if (!executionIds.isEmpty()) {
            dataCleanupMapper.deleteExecutionAttachments(tenantId, batchIds, executionIds);
            dataCleanupMapper.deleteApprovalSnapshots(tenantId, executionIds);
        }
        if (!batchIds.isEmpty()) {
            dataCleanupMapper.deleteWorkTasks(tenantId, batchIds);
            dataCleanupMapper.deleteBatchTasks(tenantId, batchIds);
            dataCleanupMapper.deleteDossierItems(tenantId, batchIds);
            dataCleanupMapper.deleteProvisioningRecords(tenantId, batchIds);
            dataCleanupMapper.deleteMaterialGateReceipts(tenantId, batchIds);
            dataCleanupMapper.deleteNonconformanceReviews(tenantId, batchIds);
            if (!travelerIds.isEmpty()) {
                dataCleanupMapper.deleteTravelerEvents(tenantId, travelerIds);
            }
            dataCleanupMapper.deleteTravelerInstances(tenantId, batchIds);
            if (!recordbookIds.isEmpty()) {
                dataCleanupMapper.deleteRecordbookTagBindings(tenantId, recordbookIds, recordbookEntryIds);
                dataCleanupMapper.deleteRecordbookEvents(tenantId, recordbookIds, recordbookEntryIds);
                dataCleanupMapper.deleteRecordbookEntries(tenantId, recordbookIds);
                dataCleanupMapper.deleteRecordbooks(tenantId, recordbookIds);
            }
            if (!formInstanceIds.isEmpty()) {
                dataCleanupMapper.deleteFormEvents(tenantId, formInstanceIds);
                dataCleanupMapper.deleteFormValues(tenantId, formInstanceIds);
                dataCleanupMapper.deleteFormInstances(tenantId, formInstanceIds);
            }
            if (!releaseTransactionIds.isEmpty()) {
                dataCleanupMapper.deleteReleaseCheckItems(tenantId, releaseTransactionIds);
                dataCleanupMapper.deleteReleaseTransactionEvents(tenantId, releaseTransactionIds);
            }
            dataCleanupMapper.deleteReleaseTransactions(tenantId, batchIds);
            dataCleanupMapper.deleteReleaseDecisions(tenantId, batchIds);
            dataCleanupMapper.deleteBatchFlowEvents(tenantId, batchIds);
            dataCleanupMapper.deleteBatchFlowInterventions(tenantId, batchIds);
            if (!executionIds.isEmpty()) {
                dataCleanupMapper.deleteExecutions(tenantId, executionIds);
            }
            dataCleanupMapper.deleteBatchExecutions(tenantId, batchIds);
        }

        if (!activeOrderIds.isEmpty()) {
            dataCleanupMapper.deleteReleaseApplications(tenantId, activeOrderIds);
            dataCleanupMapper.deleteNonconformanceReviewsByActiveOrderIds(tenantId, activeOrderIds);
            dataCleanupMapper.deleteActiveOrders(tenantId, activeOrderIds);
        }
        MesTeamLeaderActiveOrderAddResult addResult = addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(leaderUserId).workOrderId(workOrder.getId())
                .idempotencyKey("ACTIVE_ORDER_TEST_RESET:" + tenantId + ":" + workOrder.getId()).build());
        if (addResult == null || addResult.getActiveOrderId() == null) {
            throw new IllegalStateException("FIXED_ACTIVE_ORDER_TEST_RESET_ADD_FAILED");
        }
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, leaderUserId, "RESET_FIXED_TEST_ORDER",
                "ACTIVE_ORDER", addResult.getActiveOrderId(),
                "workOrderId=" + workOrder.getId() + ",activeOrderIds=" + activeOrderIds
                        + ",batchIds=" + batchIds + ",executionIds=" + executionIds,
                "newActiveOrderId=" + addResult.getActiveOrderId() + ",retainedAuditEvidence=true");
        return MesTeamLeaderActiveOrderTestResetResult.builder()
                .workOrderCode(FIXED_TEST_WORK_ORDER_CODE).workOrderId(workOrder.getId())
                .previousActiveOrderCount((long) activeOrders.size())
                .activeOrderId(addResult.getActiveOrderId()).action(addResult.getAction())
                .deletedEventCount((long) eventIds.size())
                .deletedBatchExecutionCount((long) batchIds.size())
                .deletedRecordExecutionCount((long) executionIds.size()).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderActiveOrderSimulationCopyResult copyLatestSimulationActiveOrder(
            Long leaderUserId, Long sourceActiveOrderId, String simulationRunId) {
        validateSimulationRunId(simulationRunId);
        if (leaderUserId == null || sourceActiveOrderId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "copyLatestSimulationActiveOrder");
        }
        MesProcessPoolActiveOrderDO sourceActiveOrder = activeOrderMapper.selectByIdForUpdate(sourceActiveOrderId);
        if (sourceActiveOrder == null || !Objects.equals(sourceActiveOrder.getLeaderUserId(), leaderUserId)
                || !STATUS_ACTIVE.equals(sourceActiveOrder.getActiveStatus())
                || sourceActiveOrder.getWorkOrderId() == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, sourceActiveOrderId);
        }
        MesProWorkOrderDO sourceWorkOrder = workOrderService.validateWorkOrderExists(sourceActiveOrder.getWorkOrderId());
        validateSimulationCopySource(sourceWorkOrder);
        String copyCode = buildSimulationCopyCode(sourceWorkOrder.getCode(), simulationRunId);
        String copyName = buildSimulationCopyName(sourceWorkOrder.getName(), simulationRunId);
        MesProWorkOrderDO idempotentWorkOrder = workOrderMapper.selectByCode(copyCode);
        if (idempotentWorkOrder != null) {
            return resolveIdempotentSimulationCopy(leaderUserId, sourceActiveOrderId, simulationRunId,
                    copyName, idempotentWorkOrder);
        }
        MesProWorkOrderSaveReqVO createReqVO = new MesProWorkOrderSaveReqVO()
                .setCode(copyCode)
                .setName(copyName)
                .setType(MesProWorkOrderTypeEnum.SELF.getType())
                .setOrderSourceType(sourceWorkOrder.getOrderSourceType())
                .setOrderSourceCode(buildSimulationCopySourceCode(sourceWorkOrder.getCode(), simulationRunId))
                .setProductId(sourceWorkOrder.getProductId())
                .setMaterialSpecification(sourceWorkOrder.getMaterialSpecification())
                .setQuantity(sourceWorkOrder.getQuantity())
                .setQuantityProduced(BigDecimal.ZERO)
                .setQuantityChanged(BigDecimal.ZERO)
                .setQuantityScheduled(BigDecimal.ZERO)
                .setClientId(sourceWorkOrder.getClientId())
                .setVendorId(sourceWorkOrder.getVendorId())
                .setBatchCode(copyCode)
                .setRequestDate(sourceWorkOrder.getRequestDate())
                .setParentId(MesProWorkOrderDO.PARENT_ID_NULL)
                .setRemark("[SIM-COPY][sourceActiveOrderId=" + sourceActiveOrderId
                        + "][simulationRunId=" + simulationRunId + "]");
        Long copiedWorkOrderId = workOrderService.createWorkOrder(createReqVO);
        workOrderService.confirmWorkOrder(copiedWorkOrderId);
        MesProWorkOrderDO copiedWorkOrder = workOrderService.validateWorkOrderExists(copiedWorkOrderId);
        copySimulationMaterialLists(sourceWorkOrder, copiedWorkOrder, simulationRunId);
        MesTeamLeaderActiveOrderAddResult added = addActiveOrder(MesTeamLeaderActiveOrderAddReqBO.builder()
                .leaderUserId(leaderUserId).workOrderId(copiedWorkOrder.getId())
                .idempotencyKey(simulationRunId).simulated(Boolean.TRUE)
                .simulationStage(SIMULATION_STAGE_LATEST_VERSION_COPY).simulationRunId(simulationRunId)
                .build());
        MesProcessPoolActiveOrderDO copiedActiveOrder = activeOrderMapper.selectById(added.getActiveOrderId());
        if (copiedActiveOrder == null || !Boolean.TRUE.equals(copiedActiveOrder.getSimulated())
                || !Objects.equals(SIMULATION_STAGE_LATEST_VERSION_COPY, copiedActiveOrder.getSimulationStage())
                || !Objects.equals(simulationRunId, copiedActiveOrder.getSimulationRunId())) {
            throw new IllegalStateException("SIMULATION_COPY_METADATA_NOT_PERSISTED");
        }
        MesProRouteVersionDO routeVersion = requireSimulationCopyRouteVersion(copiedActiveOrder);
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, leaderUserId, "COPY_LATEST_SIMULATION_ACTIVE_ORDER",
                "ACTIVE_ORDER", copiedActiveOrder.getId(), "sourceActiveOrderId=" + sourceActiveOrderId,
                "workOrderId=" + copiedWorkOrderId + ",routeVersionId=" + copiedActiveOrder.getRouteVersionId()
                        + ",qaRegulationVersionId=" + copiedActiveOrder.getQaRegulationVersionId());
        return MesTeamLeaderActiveOrderSimulationCopyResult.builder()
                .activeOrderId(copiedActiveOrder.getId())
                .workOrderId(copiedWorkOrderId)
                .workOrderCode(copyCode)
                .workOrderName(copyName)
                .routeId(copiedActiveOrder.getRouteId())
                .routeVersionId(copiedActiveOrder.getRouteVersionId())
                .routeVersionNo(routeVersion.getVersionNo())
                .qaRegulationVersionId(copiedActiveOrder.getQaRegulationVersionId())
                .simulationRunId(simulationRunId)
                .build();
    }

    private void copySimulationMaterialLists(MesProWorkOrderDO source, MesProWorkOrderDO target,
                                             String simulationRunId) {
        // Copy planned materials only. ERP identity, issued lots and historical evidence stay on the source.
        for (MesKingdeeProductionMaterialListDO row : simulationMaterialListMapper
                .selectListByProductionOrderNo(source.getCode())) {
            if (row.getWorkOrderId() != null && !Objects.equals(source.getId(), row.getWorkOrderId())) {
                throw new IllegalStateException("SIMULATION_COPY_MATERIAL_ORDER_MISMATCH");
            }
            Long id = IdUtil.getSnowflakeNextId();
            MesKingdeeProductionMaterialListDO copy = MesKingdeeProductionMaterialListDO.builder()
                    .id(id).sourceFormId("SIMULATION_COPY")
                    .sourceBillNo("SIM-MATERIAL-" + target.getId()).sourceEntryId(id.toString())
                    .productionOrderNo(target.getCode()).productionOrderLineNo(row.getProductionOrderLineNo())
                    .productionOrderStatus(row.getProductionOrderStatus())
                    .productCode(row.getProductCode()).productId(target.getProductId())
                    .workOrderId(target.getId()).workOrderCode(target.getCode())
                    .childMaterialId(row.getChildMaterialId()).childMaterialCode(row.getChildMaterialCode())
                    .childMaterialName(row.getChildMaterialName())
                    .childMaterialSpecification(row.getChildMaterialSpecification())
                    .childMaterialType(row.getChildMaterialType()).childUnitName(row.getChildUnitName())
                    .numerator(row.getNumerator()).denominator(row.getDenominator())
                    .requiredQuantity(row.getRequiredQuantity()).drawingNumber(row.getDrawingNumber())
                    .issueMethod(row.getIssueMethod()).demandTime(row.getDemandTime())
                    .rawPayload(JsonUtils.toJsonString(Map.of("sourceMaterialListId", row.getId(),
                            "sourceWorkOrderId", source.getId(), "simulationRunId", simulationRunId)))
                    .build();
            if (simulationMaterialListMapper.insert(copy) != 1) {
                throw new IllegalStateException("SIMULATION_COPY_MATERIAL_NOT_PERSISTED");
            }
        }
    }

    private MesTeamLeaderActiveOrderSimulationCopyResult resolveIdempotentSimulationCopy(
            Long leaderUserId, Long sourceActiveOrderId, String simulationRunId,
            String expectedName, MesProWorkOrderDO workOrder) {
        List<MesProcessPoolActiveOrderDO> history = activeOrderMapper
                .selectHistoryByWorkOrderIdForUpdate(workOrder.getId());
        if (history.size() != 1) {
            throw new IllegalStateException("SIMULATION_COPY_IDEMPOTENCY_CONFLICT");
        }
        MesProcessPoolActiveOrderDO activeOrder = history.get(0);
        String expectedMarker = "[SIM-COPY][sourceActiveOrderId=" + sourceActiveOrderId
                + "][simulationRunId=" + simulationRunId + "]";
        if (!Objects.equals(leaderUserId, activeOrder.getLeaderUserId())
                || !STATUS_ACTIVE.equals(activeOrder.getActiveStatus())
                || !Boolean.TRUE.equals(activeOrder.getSimulated())
                || !Objects.equals(SIMULATION_STAGE_LATEST_VERSION_COPY, activeOrder.getSimulationStage())
                || !Objects.equals(simulationRunId, activeOrder.getSimulationRunId())
                || !Objects.equals(expectedMarker, workOrder.getRemark())) {
            throw new IllegalStateException("SIMULATION_COPY_IDEMPOTENCY_CONFLICT");
        }
        MesProRouteVersionDO routeVersion = requireSimulationCopyRouteVersion(activeOrder);
        return MesTeamLeaderActiveOrderSimulationCopyResult.builder()
                .activeOrderId(activeOrder.getId())
                .workOrderId(workOrder.getId())
                .workOrderCode(workOrder.getCode())
                .workOrderName(expectedName)
                .routeId(activeOrder.getRouteId())
                .routeVersionId(activeOrder.getRouteVersionId())
                .routeVersionNo(routeVersion.getVersionNo())
                .qaRegulationVersionId(activeOrder.getQaRegulationVersionId())
                .simulationRunId(simulationRunId)
                .build();
    }

    private MesProRouteVersionDO requireSimulationCopyRouteVersion(MesProcessPoolActiveOrderDO activeOrder) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(activeOrder.getRouteVersionId());
        if (routeVersion == null || !Objects.equals(activeOrder.getRouteId(), routeVersion.getRouteId())) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, activeOrder.getRouteVersionId());
        }
        return routeVersion;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cleanupLatestSimulationActiveOrder(Long leaderUserId, Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || !Objects.equals(activeOrder.getLeaderUserId(), leaderUserId)
                || !STATUS_ACTIVE.equals(activeOrder.getActiveStatus())
                || !Boolean.TRUE.equals(activeOrder.getSimulated())
                || !Objects.equals(SIMULATION_STAGE_LATEST_VERSION_COPY, activeOrder.getSimulationStage())
                || activeOrder.getSimulationRunId() == null || activeOrder.getSimulationRunId().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        MesTeamLeaderActiveOrderRebuildPreview preview = buildRebuildPreview(activeOrder);
        List<MesProEdhrBatchExecutionDO> batches = batchExecutionMapper.selectList(
                new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>()
                        .eq(MesProEdhrBatchExecutionDO::getWorkOrderId, activeOrder.getWorkOrderId()));
        Long productIssueCount = productIssueMapper.selectCountByWorkOrderId(activeOrder.getWorkOrderId());
        if (!batches.isEmpty() || productIssueCount > 0 || preview.getReleaseApplicationCount() > 0) {
            throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                    "batchExecutionCount=" + batches.size() + ", productIssueCount=" + productIssueCount
                            + ", releaseApplicationCount=" + preview.getReleaseApplicationCount());
        }
        cleanupActiveOrderRuntimeHistory(activeOrder, preview);
        List<MesProcessPoolActiveOrderPickListBindingDO> bindings = pickListBindingMapper
                .selectListByActiveOrderId(activeOrderId);
        for (MesProcessPoolActiveOrderPickListBindingDO binding : bindings) {
            pickListBindingItemMapper.delete(new LambdaQueryWrapperX<MesProcessPoolActiveOrderPickListBindingItemDO>()
                    .eq(MesProcessPoolActiveOrderPickListBindingItemDO::getBindingId, binding.getId()));
            pickListBindingMapper.deleteById(binding.getId());
        }
        if (activeOrder.getWorkOrderId() != null) {
            workOrderAbnormalMapper.delete(new LambdaQueryWrapperX<MesProcessPoolWorkOrderAbnormalDO>()
                    .eq(MesProcessPoolWorkOrderAbnormalDO::getWorkOrderId, activeOrder.getWorkOrderId()));
            workOrderBomMapper.deleteByWorkOrderId(activeOrder.getWorkOrderId());
            simulationMaterialListMapper.delete(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                    .eq(MesKingdeeProductionMaterialListDO::getWorkOrderId, activeOrder.getWorkOrderId())
                    .eq(MesKingdeeProductionMaterialListDO::getSourceFormId, "SIMULATION_COPY"));
            workOrderMapper.deleteById(activeOrder.getWorkOrderId());
        }
        activeOrderMapper.deleteById(activeOrderId);
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, leaderUserId, "CLEANUP_LATEST_SIMULATION_ACTIVE_ORDER",
                "ACTIVE_ORDER", activeOrderId, "simulationRunId=" + activeOrder.getSimulationRunId(),
                "activeStatus=DELETED");
    }

    private static void validateSimulationRunId(String simulationRunId) {
        if (simulationRunId == null || !simulationRunId.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException("SIMULATION_COPY_RUN_ID_INVALID");
        }
    }

    private static void validateSimulationCopySource(MesProWorkOrderDO workOrder) {
        if (workOrder == null || workOrder.getId() == null || workOrder.getType() == null
                || workOrder.getOrderSourceType() == null || workOrder.getProductId() == null
                || workOrder.getQuantity() == null || workOrder.getQuantity().signum() <= 0
                || workOrder.getRequestDate() == null || workOrder.getCode() == null || workOrder.getCode().isBlank()
                || workOrder.getName() == null || workOrder.getName().isBlank()) {
            throw new IllegalStateException("SIMULATION_COPY_SOURCE_INVALID");
        }
    }

    private String buildSimulationCopyCode(String sourceCode, String simulationRunId) {
        String suffix = shortSimulationRunId(simulationRunId);
        String prefix = SIMULATION_COPY_CODE_PREFIX + sourceCode.trim() + "-";
        String candidate = prefix.substring(0, Math.min(prefix.length(), 64 - suffix.length() - 1))
                + suffix;
        if (candidate.length() > 64) {
            candidate = (SIMULATION_COPY_CODE_PREFIX + sourceCode.trim()).substring(0,
                    Math.min(64 - suffix.length() - 1, SIMULATION_COPY_CODE_PREFIX.length() + sourceCode.trim().length()))
                    + "-" + suffix;
        }
        return candidate;
    }

    private static String buildSimulationCopyName(String sourceName, String simulationRunId) {
        String name = sourceName.trim() + "-测试复制-" + shortSimulationRunId(simulationRunId);
        return name.length() <= 128 ? name : name.substring(0, 128);
    }

    private static String buildSimulationCopySourceCode(String sourceCode, String simulationRunId) {
        String suffix = shortSimulationRunId(simulationRunId);
        String prefix = "SIM-COPY:" + sourceCode.trim() + ":";
        return prefix.substring(0, Math.min(prefix.length(), 64 - suffix.length())) + suffix;
    }

    private static String shortSimulationRunId(String simulationRunId) {
        String normalized = simulationRunId.replaceAll("[^A-Za-z0-9]", "");
        if (normalized.isBlank()) {
            throw new IllegalArgumentException("SIMULATION_COPY_RUN_ID_INVALID");
        }
        return normalized.length() <= 20 ? normalized : normalized.substring(normalized.length() - 20);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderActiveOrderRebuildPreview previewRebuildActiveOrder(Long leaderUserId, Long activeOrderId) {
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrderForRebuild(leaderUserId, activeOrderId);
        return buildRebuildPreview(activeOrder);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesActiveOrderUpdate.Preview previewUpdate(Long leaderUserId, MesActiveOrderUpdate.Request request) {
        return planOrderUpdate(leaderUserId, request, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateActiveOrder(Long leaderUserId, MesActiveOrderUpdate.Request request) {
        if (!request.confirmed() || request.reason() == null || request.reason().isBlank()
                || request.previewHash() == null || request.previewHash().length() != 64) {
            throw invalidParamException("请先预览，填写原因并确认更新影响");
        }
        gxpAuditService.acquireLedgerLock();
        planOrderUpdate(leaderUserId, request, true);
    }

    /** 预览和提交走同一套规划。提交持有订单锁，重新核对预览期间的版本、报工和检验变化。 */
    private MesActiveOrderUpdate.Preview planOrderUpdate(Long leader, MesActiveOrderUpdate.Request request, boolean apply) {
        var order = requireActiveOrderForMaintenance(leader, request.activeOrderId(), "更新在制订单");
        if (!STATUS_ACTIVE.equals(order.getBusinessStatus()) || order.getReleaseDecisionId() != null
                || Boolean.TRUE.equals(order.getSimulated()) || order.getJoinedAt() == null) {
            throw invalidParamException("仅能更新未完工、未放行的正式在制订单");
        }
        if (!Objects.equals(order.getVersion(), request.expectedVersion())) throw invalidParamException("订单已变更，请刷新列表");
        if (!request.route() && !request.qa()) throw invalidParamException("请选择工艺流程或检验规程");
        requireNoReleaseApplication(order.getId());
        var workOrder = workOrderService.validateWorkOrderExists(order.getWorkOrderId());
        if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen()) || isCancelledWorkOrder(workOrder)
                || workOrder.getReleaseDecisionId() != null || workOrder.getReleasedAt() != null) {
            throw invalidParamException("生产工单已冻结、作废或放行，不允许更新");
        }
        if (routeMapper.selectByIdForUpdate(order.getRouteId()) == null) throw exception(PRO_ROUTE_NOT_EXISTS);
        routeStartAuthorizationService.assertCanJoinRoute(leader, order.getRouteId());
        var routeFrom = routeVersionMapper.selectById(order.getRouteVersionId());
        var qaFrom = inspectionRegulationVersionMapper.selectById(order.getQaRegulationVersionId());
        if (routeFrom == null || qaFrom == null || !order.getRouteId().equals(routeFrom.getRouteId())
                || order.getQaRegulationId() == null || !order.getQaRegulationId().equals(qaFrom.getRegulationId())) {
            throw invalidParamException("找不到原订单的冻结版本");
        }
        var routeSource = request.route() ? requireProductionRouteSourceForAdd(workOrder) : null;
        var routeTo = request.route() ? routeVersionMapper.selectActiveByRouteIdForUpdate(order.getRouteId()) : routeFrom;
        if (request.route() && (routeTo == null || !Objects.equals(order.getRouteId(), routeSource.routeId())
                || !Objects.equals(routeTo.getId(), routeSource.routeVersionId()))) {
            throw invalidParamException("工单产品当前绑定的工艺路线已更换，不能跨路线更新");
        }
        boolean routeChanged = !order.getRouteVersionId().equals(routeTo.getId());
        var qa = request.qa() ? requireLatestQaSource(order.getRouteId(), workOrder) : null;
        if (qa != null && (!Objects.equals(order.getDccProjectCodeId(), qa.dccProjectCodeId())
                || !Objects.equals(order.getQaRegulationId(), qa.regulation().getId()))) {
            throw invalidParamException("订单所属项目或产品规程已更换，不能跨项目更新");
        }
        var frozen = cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcQaSources.requireVersionIds(order);
        var versions = qa == null ? frozen : qa.sources().stream().map(s -> s.version().getId()).toList();
        boolean qaChanged = !new LinkedHashSet<>(versions).equals(new LinkedHashSet<>(frozen));
        var qaTo = qa == null ? qaFrom : qa.version();
        if (apply && qaChanged) {
            for (var source : qa.sources()) {
                // requireLatestQaSource 已按来源校验：仅通用规程套的固定成员允许使用已退役快照。
                // 加锁后核对同一版本及状态，不能把套成员重新当作单独发布的规程。
                var expected = source.version();
                var locked = inspectionRegulationVersionMapper.selectByIdForUpdate(expected.getId());
                if (locked == null || !Objects.equals(expected.getId(), locked.getId())
                        || !Objects.equals(source.regulation().getId(), locked.getRegulationId())
                        || !Objects.equals(expected.getLifecycleStatus(), locked.getLifecycleStatus())) {
                    throw invalidParamException("检验规程已变化，请重新预览");
                }
            }
        }
        var changes = new ArrayList<MesActiveOrderUpdate.Change>();
        if (qaChanged) {
            changes.add(new MesActiveOrderUpdate.Change("检验规程", "更新", "按产品及通用规程核对检验项目："
                    + qa.sources().stream().map(source -> source.version().getVersionNo()).collect(Collectors.joining("、"))));
        }
        var choices = new ArrayList<MesRouteMaterialGroups.Choice>();
        var targetProcesses = routeChanged ? routeSource.routeProcesses() : List.<MesProScheduleOrderProcessDO>of();
        if (routeChanged) {
            if (targetProcesses.isEmpty()) throw invalidParamException("新版工艺没有正式工序");
            for (var process : targetProcesses) {
                var config = requireRouteMaterialConfig(routeTo, order, process);
                choices.addAll(MesRouteMaterialGroups.choices(config, routeTo.getId(), process.getProcessName(), itemMapper::selectListByIds));
            }
        }
        boolean incomplete = choices.stream().anyMatch(choice -> request.materialSelections().get(choice.key()) == null);
        if (incomplete || (!routeChanged && !qaChanged)) {
            if (apply) throw invalidParamException("可用版本或物料选择已变化，请重新预览");
            return new MesActiveOrderUpdate.Preview(routeFrom.getVersionNo(), routeTo.getVersionNo(),
                    qaFrom.getVersionNo(), qaTo.getVersionNo(), choices, List.of(), null);
        }
        var target = new MesProcessPoolActiveOrderDO();
        org.springframework.beans.BeanUtils.copyProperties(order, target);
        target.setRouteVersionId(routeTo.getId()).setQaRegulationVersionId(qaTo.getId())
                .setPqcQaSourceVersionIdsJson(JSON.toJSONString(versions));
        var originals = processSnapshotMapper.selectListByActiveOrderIdForUpdate(order.getId());
        requireProgressProcessIdentities(order, originals);
        var tasks = pqcInspectionTaskMapper.selectInitialListByActiveOrderIdForUpdate(order.getId());
        var allocations = reportAllocationMapper.selectListByActiveOrderIdForUpdate(order.getId());
        var eventIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        List<MesProProcessPoolEventDO> events = eventIds.isEmpty() ? List.of()
                : processPoolEventMapper.selectProductionSubmitsByIdsForUpdate(eventIds);
        var reviewIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        var approved = MesOutputMaterialProgressCalculator.approvedAllocations(allocations,
                reviewIds.isEmpty() ? List.of() : submissionReviewMapper.selectListByIdsForUpdate(reviewIds));
        var snapshots = routeChanged ? buildProcessSnapshots(target, order.getErpFixedQuantitySnapshot(),
                targetProcesses, workOrder.getMaterialSpecification(), request.materialSelections()) : originals;
        var recalculate = new ArrayList<MesProcessPoolActiveOrderProcessSnapshotDO>();
        if (routeChanged) {
            planProcessChanges(target, originals, snapshots, events, allocations, approved, recalculate, changes);
            var eventsById = events.stream().collect(Collectors.toMap(MesProProcessPoolEventDO::getId, Function.identity()));
            var from = calculateActiveOrderProductionProgress(order, routeFrom, originals, allocations, approved, eventsById);
            var to = calculateActiveOrderProductionProgress(target, routeTo, snapshots, allocations, approved, eventsById);
            changes.add(0, progressChange("生产进度（已审核）", from.approvedPercent(), to.approvedPercent()));
            var priorSops = processSops(routeFrom);
            var updatedSops = processSops(routeTo);
            for (var row : snapshots) {
                if (row.getId() == null) continue;
                var prior = originals.stream().filter(old -> row.getId().equals(old.getId())).findFirst().orElseThrow();
                if (!Objects.equals(priorSops.get(prior.publishedNodeId()), updatedSops.get(row.publishedNodeId()))) {
                    changes.add(new MesActiveOrderUpdate.Change(row.getProcessNameSnapshot(), "操作指导书变更",
                            updatedSops.get(row.publishedNodeId()) == null ? "新版未绑定指导书" : "继续生产前请查看新版指导书"));
                }
            }
        }
        var inspection = planInspectionChanges(order, target, tasks, frozen, qaChanged ? qa : null);
        if (qaChanged) {
            var retired = inspection.patches.stream().filter(row -> Boolean.TRUE.equals(row.getSuperseded()))
                    .map(MesPqcInspectionTaskDO::getId).collect(Collectors.toSet());
            var planned = new ArrayList<>(inspection.additions);
            tasks.stream().filter(row -> !retired.contains(row.getId())).forEach(planned::add);
            changes.add(progressChange("检验进度", calculateInspectionProgressPercent(tasks,
                    pqcCoverageService.missingExpectedPqcTaskIdentities(order, tasks).size()),
                    calculateInspectionProgressPercent(planned, 0)));
        }
        changes.addAll(inspection.changes);
        String before = updateEvidence(order, originals, tasks, allocations);
        var inputs = new LinkedHashMap<String, Object>();
        inputs.put("before", before);
        inputs.put("route", routeTo.getId());
        inputs.put("qa", versions);
        inputs.put("approved", approved);
        inputs.put("config", snapshots.stream().map(MesProcessPoolActiveOrderProcessSnapshotDO::getProductionConfigSnapshotSha256).toList());
        inputs.put("changes", changes);
        inputs.put("inspection", inspection.additions);
        inputs.put("bindings", inspection.patches);
        var hash = DigestUtil.sha256Hex(JsonUtils.toJsonString(inputs));
        var preview = new MesActiveOrderUpdate.Preview(routeFrom.getVersionNo(), routeTo.getVersionNo(),
                qaFrom.getVersionNo(), qaTo.getVersionNo(), choices, changes, hash);
        if (!apply) return preview;
        if (!hash.equals(request.previewHash())) throw invalidParamException("版本、报工或检验已变化，请重新预览后确认");
        if (activeOrderMapper.refreshActiveOrderSnapshot(target) != 1) throw invalidParamException("订单已变化，请刷新");
        target.setVersion(order.getVersion() + 1);
        if (qaChanged) freezePqcQaSourceSnapshot(target, qa);
        if (routeChanged) {
            for (var snapshot : snapshots) {
                int written = snapshot.getId() == null ? processSnapshotMapper.insert(snapshot) : processSnapshotMapper.updateById(snapshot);
                if (written != 1) throw new IllegalStateException("更新工序快照失败：" + snapshot.getProcessNameSnapshot());
            }
            for (var changed : recalculate) {
                orderProcessCompletionService.recalculateApprovedOutput(target, changed, events, approved);
            }
        }
        for (var patch : inspection.patches) {
            boolean cancelled = "CANCELLED".equals(patch.getTaskStatus());
            if (cancelled) patch.setCancelledAt(LocalDateTime.now()).setCancelledBy(leader).setCancelReason(request.reason().trim());
            if (pqcInspectionTaskMapper.updateById(patch) != 1) throw new IllegalStateException("检验任务更新失败：" + patch.getId());
            if (cancelled) handoffService.cancelPqcHandoff(patch.getId(), leader);
        }
        for (var addition : inspection.additions) {
            if (pqcInspectionTaskMapper.insert(addition) != 1) throw new IllegalStateException("新增检验任务失败：" + addition.getQaItemCode());
            handoffService.pqcReady(addition.getId(), leader);
        }
        var current = pqcInspectionTaskMapper.selectEffectiveListByActiveOrderIdForUpdate(order.getId());
        var missing = pqcCoverageService.missingExpectedPqcTaskIdentities(target, current);
        if (current.isEmpty() || !missing.isEmpty()) throw invalidParamException("更新后的检验任务不完整：{}", missing);
        String after = updateEvidence(target, snapshots, current, allocations);
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, leader, leader, "UPDATE_ACTIVE_ORDER", "ACTIVE_ORDER",
                order.getId(), "SUCCESS", request.reason().trim(), before, after);
        appendActiveOrderMaintenanceGxpAudit("mes.active-order.update",
                "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#updateActiveOrder",
                leader, target, order.getVersion(), before, after, "UPDATE", request.reason().trim());
        return preview;
    }

    private static MesActiveOrderUpdate.Change progressChange(String label, BigDecimal before, BigDecimal after) {
        return new MesActiveOrderUpdate.Change(label, "预计进度", before.stripTrailingZeros().toPlainString()
                + "% → " + after.stripTrailingZeros().toPlainString() + "%");
    }

    private String updateEvidence(MesProcessPoolActiveOrderDO order,
                                  List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
                                  List<MesPqcInspectionTaskDO> tasks, List<MesProcessPoolReportAllocationDO> allocations) {
        var state = new LinkedHashMap<String, Object>();
        state.put("order", order);
        state.put("processSnapshots", snapshots);
        state.put("inspectionTasks", tasks);
        state.put("allocations", allocations);
        state.put("completionRecords", orderProcessCompletionMapper.selectListByWorkOrderIdsForUpdate(List.of(order.getWorkOrderId())));
        return JsonUtils.toJsonString(state);
    }

    private MesActiveOrderInspectionUpdate planInspectionChanges(MesProcessPoolActiveOrderDO order,
            MesProcessPoolActiveOrderDO target, List<MesPqcInspectionTaskDO> tasks, List<Long> frozen, ActiveOrderQaSource qa) {
        if (tasks.isEmpty()) throw invalidParamException("原单缺少检验计划，不能更新");
        var ids = tasks.stream().map(MesPqcInspectionTaskDO::getRegulationVersionId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (qa != null) qa.sources().forEach(source -> ids.add(source.version().getId()));
        var inspection = new MesActiveOrderInspectionUpdate(inspectionRegulationProcessMapper.selectListByVersionIds(ids),
                inspectionRegulationItemMapper.selectListByVersionIds(ids));
        var next = qa == null ? tasks : preparePqcTaskPlan(target, qa).stream()
                .map(plan -> initialPqcTask(target, plan, target.getJoinedAt().toLocalDate())).toList();
        inspection.compare(order, target.getRouteVersionId(), Set.copyOf(frozen), tasks, next);
        var changedIds = inspection.patches.stream().map(MesPqcInspectionTaskDO::getId).collect(Collectors.toSet());
        for (var task : tasks) {
            if (changedIds.contains(task.getId()) && PQC_STATUS_PENDING.equals(task.getTaskStatus())
                    && !pqcPieceDetailMapper.selectListByTaskIdForUpdate(task.getId()).isEmpty()) {
                throw invalidParamException("检验项目 {} 已有逐支记录，请先完成复核", task.getQaItemCode());
            }
        }
        return inspection;
    }

    private void planProcessChanges(MesProcessPoolActiveOrderDO target,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> originals, List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProProcessPoolEventDO> events, List<MesProcessPoolReportAllocationDO> allocations,
            List<MesProcessPoolReportAllocationDO> approved, List<MesProcessPoolActiveOrderProcessSnapshotDO> recalculate,
            List<MesActiveOrderUpdate.Change> changes) {
        requireProgressProcessIdentities(target, snapshots);
        var remaining = originals.stream().collect(Collectors.toMap(
                row -> new ProcessIdentity(row.publishedNodeId(), row.getProcessId()), Function.identity()));
        // 正式发布会重建节点。仅在两版都恰有一个同主档工序时，才可跨节点编号承接实绩。
        for (var next : snapshots) {
            var old = remaining.remove(new ProcessIdentity(next.getRouteProcessId(), next.getProcessId()));
            String name = next.getProcessNameSnapshot();
            if (old == null) {
                var matches = originals.stream().filter(row -> row.getProcessId().equals(next.getProcessId())).toList();
                if (!matches.isEmpty()) {
                    if (matches.size() != 1 || snapshots.stream().filter(row -> row.getProcessId().equals(next.getProcessId())).count() != 1) {
                        throw invalidParamException("{}：新旧工序无法唯一对应，不能自动更新", name);
                    }
                    old = remaining.remove(new ProcessIdentity(matches.get(0).publishedNodeId(), next.getProcessId()));
                }
            }
            if (old == null) {
                changes.add(new MesActiveOrderUpdate.Change(name, "新增工序", "从零开始，纳入完工检查"));
                continue;
            }
            if (old.getProductionConfigSnapshotJson() == null || !DigestUtil.sha256Hex(old.getProductionConfigSnapshotJson())
                    .equals(old.getProductionConfigSnapshotSha256())) throw invalidParamException("{}：原工序快照校验失败", name);
            if (old.getOutputV1LastEventId() != null) {
                throw invalidParamException("{}：原报工为旧版物料记录，无法按新版换算，请先核对", name);
            }
            next.setId(old.getId()).setPublishedRouteProcessId(next.getRouteProcessId())
                    .setRouteProcessId(old.getRouteProcessId());
            var previousConfig = JSON.parseObject(old.getProductionConfigSnapshotJson());
            var nextConfig = JSON.parseObject(next.getProductionConfigSnapshotJson());
            retainRecalculatedOutputScope(previousConfig, nextConfig, name);
            // 同一节点只改 SOP 或顺序时也要使旧的报工页面失效。
            nextConfig.put("routeVersionId", target.getRouteVersionId());
            String versionedConfig = JSON.toJSONString(nextConfig, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue);
            next.setProductionConfigSnapshotJson(versionedConfig).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(versionedConfig));
            var previousOutputs = previousConfig.getJSONArray("outputMaterialIds");
            var nextOutputs = nextConfig.getJSONArray("outputMaterialIds");
            if (previousOutputs == null || nextOutputs == null) throw invalidParamException("{}：缺少产出物料范围", name);
            if (!Set.copyOf(previousOutputs.toJavaList(Long.class)).equals(Set.copyOf(nextOutputs.toJavaList(Long.class)))
                    && allocations.stream().anyMatch(row -> Objects.equals(next.getRouteProcessId(), row.getRouteProcessId())
                    && Objects.equals(next.getProcessId(), row.getProcessId()))) {
                throw invalidParamException("{}：已有报工且新版产出物料范围不同，不能直接折算", name);
            }
            var reported = MesOutputMaterialProgressCalculator.calculateMaximumProcessQuantity(target, next, events, allocations);
            var progress = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(target, next, events, approved);
            if (reported.compareTo(MesProductionQuantityRange.of(next).upper()) > 0) {
                throw invalidParamException("{}：已报数量超过新版上限，请先核对报工", name);
            }
            var before = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(target, old, events, approved);
            if (before.compareTo(progress) != 0) recalculate.add(next);
            String action = before.compareTo(progress) == 0 ? "保留报工" : "重算进度";
            changes.add(new MesActiveOrderUpdate.Change(name, action, "已审核折算量 "
                    + before.stripTrailingZeros().toPlainString() + " → " + progress.stripTrailingZeros().toPlainString()
                    + "，后续用新版" + changedConfiguration(previousConfig, nextConfig)));
        }
        if (!remaining.isEmpty()) throw invalidParamException("新版移除或替换了工序 {}，不能丢弃原工序及其记录",
                remaining.values().stream().map(MesProcessPoolActiveOrderProcessSnapshotDO::getProcessNameSnapshot).toList());
    }

    // “任一完成”重算前的已签报工包含未选规格的零数量行。只在两版候选及选用规格均一致时承接该证据。
    static void retainRecalculatedOutputScope(JSONObject previous, JSONObject next, String processName) {
        if (!previous.getBooleanValue("outputRuleRecalculated")) return;
        var oldIds = previous.getJSONArray("outputMaterialIds");
        var newIds = next.getJSONArray("outputMaterialIds");
        if (oldIds == null || newIds == null || !oldIds.toJavaList(Long.class).equals(newIds.toJavaList(Long.class))
                || !MesOutputCompletionRule.candidates(previous, oldIds.toJavaList(Long.class))
                .equals(MesOutputCompletionRule.candidates(next, newIds.toJavaList(Long.class)))) {
            throw invalidParamException("{}：已按任一完成重算，候选或选用规格已变化，请先核对原报工", processName);
        }
        next.put("outputRuleRecalculated", true);
    }

    private static Map<Long, String> processSops(MesProRouteVersionDO version) {
        var result = new LinkedHashMap<Long, String>();
        var root = JSON.parseObject(version.getRouteSnapshotJson());
        var configs = root == null ? null : root.getJSONObject("configSnapshots");
        var graph = configs == null ? null : configs.getJSONObject("flowGraph");
        var nodes = graph == null ? null : graph.getJSONArray("nodes");
        if (nodes == null || nodes.isEmpty()) throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, version.getId());
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.getJSONObject(i);
            result.put(node.getLong("routeProcessId"), node.getString("sopFileUrl"));
        }
        return result;
    }

    private static String changedConfiguration(JSONObject previous, JSONObject next) {
        var labels = new LinkedHashSet<String>();
        Map.of("inputMaterialIds", "投入物料", "outputMaterialIds", "产出物料",
                "outputMaterialQuantityFactors", "产出换算", MesOutputCompletionRule.MODE, "产出完成判定", "overagePercent", "超产上限", "lossCoefficient", "损耗系数",
                "parameterRules", "参数", "deviceSelectionGroups", "设备", "lossReasons", "损耗原因")
                .forEach((key, label) -> {
                    if (!Objects.equals(previous.get(key), next.get(key))) labels.add(label);
                });
        return labels.isEmpty() ? "" : "；变化：" + labels.stream().sorted().collect(Collectors.joining("、"));
    }

    /** 按已发布的选料规则重算产出，不重建订单、不替换已签署报工。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_OUTPUT_RULES")
    public int recalculateOutputRules(Long leaderUserId, Long activeOrderId, Integer expectedVersion) {
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO order = requireActiveOrderForMaintenance(leaderUserId, activeOrderId, "重算产出进度");
        if (!STATUS_ACTIVE.equals(order.getBusinessStatus())) {
            throw invalidParamException("仅在制订单可以重算产出进度");
        }
        if (expectedVersion == null || !expectedVersion.equals(order.getVersion())) {
            throw invalidParamException("订单已变更，请刷新列表后再重算");
        }
        requireNoReleaseApplication(activeOrderId);
        var workOrder = workOrderService.validateWorkOrderExists(order.getWorkOrderId());
        var pin = routeProductMapper.selectOrderPin(order.getWorkOrderId());
        MesProRouteVersionDO published = pin == null ? routeVersionMapper.selectActiveByRouteIdForUpdate(order.getRouteId())
                : pin.requireVersion(workOrder.getProductId(), routeVersionMapper.selectById(order.getRouteVersionId()));
        if (published == null) throw invalidParamException("当前工艺路线没有生效版本");
        var processes = toRouteProcessSources(workOrder, published);
        var snapshots = processSnapshotMapper.selectListByActiveOrderIdForUpdate(activeOrderId);
        var allocations = reportAllocationMapper.selectListByActiveOrderIdForUpdate(activeOrderId);
        var eventIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getEventId).distinct().toList();
        List<MesProProcessPoolEventDO> events = eventIds.isEmpty() ? List.of()
                : processPoolEventMapper.selectProductionSubmitsByIdsForUpdate(eventIds);
        String before = outputRuleAuditSnapshot(order, snapshots);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> changes = new ArrayList<>();
        boolean alreadyFrozen = false;
        for (var process : processes) {
            JSONObject rule = requireRouteMaterialConfig(published, order, process);
            String mode = MesOutputCompletionRule.mode(rule);
            boolean groupedOutput = rule.get(MesRouteMaterialGroups.OUTPUT) != null;
            if (MesOutputCompletionRule.ALL.equals(mode) && !groupedOutput) continue;
            // 版本发布可能重新生成节点 ID，只允许按唯一工序主档匹配。
            var matches = snapshots.stream().filter(p -> process.getProcessId().equals(p.getProcessId())).toList();
            if (matches.size() != 1 || processes.stream().filter(p -> process.getProcessId().equals(p.getProcessId())).count() != 1) {
                throw invalidParamException("{}：新旧路线无法唯一对应工序，不能重算", process.getProcessName());
            }
            var frozen = matches.get(0);
            String original = frozen.getProductionConfigSnapshotJson();
            if (original == null || !DigestUtil.sha256Hex(original).equals(frozen.getProductionConfigSnapshotSha256())) {
                throw invalidParamException("{}：原工序快照校验失败", process.getProcessName());
            }
            JSONObject config = JSON.parseObject(original);
            if (config == null || !Objects.equals(frozen.publishedNodeId(), config.getLong("routeProcessId"))
                    || !Objects.equals(frozen.getProcessId(), config.getLong("processId"))
                    || !Objects.equals(order.getWorkOrderId(), frozen.getWorkOrderId())
                    || !Objects.equals(order.getRouteVersionId(), frozen.getRouteVersionId())) {
                throw invalidParamException("{}：原工序快照与订单不一致", process.getProcessName());
            }
            String previousMode = config.getString(MesOutputCompletionRule.MODE);
            if (!groupedOutput && mode.equals(previousMode)) {
                alreadyFrozen = true;
                continue;
            }
            MesRouteMaterialGroups.validateSnapshot(config, frozen);
            if (groupedOutput && config.get(MesRouteMaterialGroups.OUTPUT) != null) {
                requireSameFrozenOutputGroups(config, rule, frozen.getProcessNameSnapshot());
                alreadyFrozen = true;
                continue;
            }
            if (previousMode != null && !MesOutputCompletionRule.ALL.equals(previousMode)) {
                throw invalidParamException("{}：已按其他选料规则冻结，请通过更新工艺核对变更", process.getProcessName());
            }
            if (config.get(MesRouteMaterialGroups.OUTPUT) != null) {
                throw invalidParamException("{}已按组冻结产出，不可套用任一完成规则", process.getProcessName());
            }
            requireUnchangedOutputMaterials(order, process, config, rule);
            if (groupedOutput) {
                freezeRecalculatedOrderListOutputs(order, frozen, config, rule, published.getId());
            } else if (MesOutputCompletionRule.REPORT_ANY.equals(mode)) {
                config.put(MesOutputCompletionRule.MODE, mode);
                config.put("outputRuleSourceVersionId", published.getId());
            } else {
                selectOrderOutput(order, config, published.getId(), frozen.getProcessNameSnapshot());
                config.put("outputRuleRecalculated", true);
            }
            String updated = JSON.toJSONString(config, com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue);
            frozen.setProductionConfigSnapshotJson(updated).setProductionConfigSnapshotSha256(DigestUtil.sha256Hex(updated));
            // 所有工序和历史报工校验通过后才写入，避免部分更新。
            MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(order, frozen, events, allocations);
            changes.add(frozen);
        }
        if (changes.isEmpty()) {
            if (alreadyFrozen) return 0;
            throw invalidParamException("没有可更新的工序，请先发布本路线的选料规则");
        }
        var reviewIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        var approved = MesOutputMaterialProgressCalculator.approvedAllocations(allocations,
                reviewIds.isEmpty() ? List.of() : submissionReviewMapper.selectListByIdsForUpdate(reviewIds));
        for (var change : changes) {
            var update = MesProcessPoolActiveOrderProcessSnapshotDO.builder().id(change.getId())
                    .productionConfigSnapshotJson(change.getProductionConfigSnapshotJson())
                    .productionConfigSnapshotSha256(change.getProductionConfigSnapshotSha256()).build();
            if (processSnapshotMapper.updateById(update) != 1) throw new IllegalStateException("产出判定快照更新失败");
            orderProcessCompletionService.recalculateApprovedOutput(order, change, events, approved);
        }
        if (activeOrderMapper.advanceOutputRuleVersion(activeOrderId, expectedVersion) != 1) {
            throw invalidParamException("订单已变更，请刷新列表后再重算");
        }
        order.setVersion(expectedVersion + 1);
        appendActiveOrderMaintenanceGxpAudit("mes.active-order.output-rules",
                "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#recalculateOutputRules",
                leaderUserId, order, expectedVersion, before, outputRuleAuditSnapshot(order, snapshots), "OUTPUT_RULES");
        return changes.size();
    }

    private void requireSameFrozenOutputGroups(JSONObject config, JSONObject rule, String processName) {
        MesRouteMaterialGroups.validateRoute(rule);
        if (!Objects.equals(config.get(MesRouteMaterialGroups.OUTPUT), rule.get(MesRouteMaterialGroups.OUTPUT))) {
            throw invalidParamException("{}：产出分组已经冻结且规则不同，请通过更新工艺核对变更", processName);
        }
        var publishedFactors = MesRouteOutputFactors.requireForFreeze(rule, processName);
        var frozenFactors = config.getJSONObject("outputMaterialQuantityFactors");
        var selected = config.getJSONArray("outputMaterialIds").toJavaList(Long.class);
        if (frozenFactors == null || frozenFactors.size() != selected.size()
                || selected.stream().map(String::valueOf).anyMatch(id -> frozenFactors.getBigDecimal(id) == null
                || publishedFactors.getBigDecimal(id) == null
                || frozenFactors.getBigDecimal(id).compareTo(publishedFactors.getBigDecimal(id)) != 0)) {
            throw invalidParamException("{}：已冻结产出的换算系数已变化，请通过更新工艺核对变更", processName);
        }
    }

    private void freezeRecalculatedOrderListOutputs(MesProcessPoolActiveOrderDO order,
            MesProcessPoolActiveOrderProcessSnapshotDO frozen, JSONObject config, JSONObject rule, Long sourceVersionId) {
        MesRouteMaterialGroups.validateRoute(rule);
        var groups = MesRouteMaterialGroups.read(rule, MesRouteMaterialGroups.OUTPUT);
        if (groups.stream().noneMatch(group -> "ORDER_LIST".equals(group.getMode()))
                || groups.stream().anyMatch(group -> !Set.of("ALL", "ORDER_LIST").contains(group.getMode()))) {
            throw invalidParamException("{}：重算仅支持按用料清单选用的产出分组，其他规则请通过更新工艺核对变更",
                    frozen.getProcessNameSnapshot());
        }
        // 只冻结输出方向，原输入分组、设备、参数等配置均保留。
        JSONObject outputRule = new JSONObject(true);
        outputRule.put("inputMaterialIds", config.get("inputMaterialIds"));
        outputRule.put("outputMaterialIds", config.get("outputMaterialIds"));
        outputRule.put(MesRouteMaterialGroups.OUTPUT, rule.get(MesRouteMaterialGroups.OUTPUT));
        JSONObject outputSnapshot = new JSONObject(true);
        outputSnapshot.put("routeProcessId", config.get("routeProcessId"));
        outputSnapshot.put("processId", config.get("processId"));
        outputSnapshot.put("inputMaterialIds", config.get("inputMaterialIds"));
        outputSnapshot.put("outputMaterialIds", config.get("outputMaterialIds"));
        outputSnapshot.put("outputMaterialQuantityFactors", config.get("outputMaterialQuantityFactors"));
        // 分组仍归属原冻结工艺版本，另记本次采用规则的发布版本。
        MesRouteMaterialGroups.freeze(outputRule, outputSnapshot, frozen.getRouteVersionId(), order.getWorkOrderId(),
                frozen.getProcessNameSnapshot(), new LinkedHashMap<>(), null, itemMapper::selectListByIds,
                () -> simulationMaterialListMapper.selectListByWorkOrderId(order.getWorkOrderId()));
        JSONObject decisions = config.getJSONObject("materialGroupSelections");
        if (decisions == null) decisions = new JSONObject(true);
        decisions.putAll(outputSnapshot.getJSONObject("materialGroupSelections"));
        config.put("materialGroupSelections", decisions);
        for (String key : List.of(MesRouteMaterialGroups.OUTPUT, MesRouteMaterialGroups.OUTPUT_CODES,
                "materialGroupVersionId", "materialGroupWorkOrderId", "outputMaterialIds", "outputMaterialQuantityFactors")) {
            config.put(key, outputSnapshot.get(key));
        }
        config.put("outputRuleSourceVersionId", sourceVersionId);
        config.put("outputRuleRecalculated", true);
    }

    private String outputRuleAuditSnapshot(MesProcessPoolActiveOrderDO order,
                                            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        return JsonUtils.toJsonString(Map.of("processSnapshots", snapshots, "completionRecords",
                orderProcessCompletionMapper.selectListByWorkOrderIdsForUpdate(List.of(order.getWorkOrderId()))));
    }

    private void requireUnchangedOutputMaterials(MesProcessPoolActiveOrderDO order, MesProScheduleOrderProcessDO process,
                                                  JSONObject config, JSONObject rule) {
        MesOutputCompletionRule.mode(config);
        var originalIds = JSON.parseArray(requireMaterialIds(order, config.getJSONArray("outputMaterialIds")), Long.class);
        var publishedIds = JSON.parseArray(requireMaterialIds(order, rule.getJSONArray("outputMaterialIds")), Long.class);
        var factors = config.getJSONObject("outputMaterialQuantityFactors");
        var nextFactors = MesRouteOutputFactors.requireForFreeze(rule, process.getProcessName());
        if (!Set.copyOf(originalIds).equals(Set.copyOf(publishedIds)) || factors == null
                || !factors.keySet().equals(nextFactors.keySet()) || factors.size() != originalIds.size()
                || originalIds.stream().map(String::valueOf).anyMatch(key -> factors.getBigDecimal(key) == null
                    || nextFactors.getBigDecimal(key) == null || factors.getBigDecimal(key).signum() <= 0
                    || factors.getBigDecimal(key).compareTo(nextFactors.getBigDecimal(key)) != 0)) {
            throw invalidParamException("{}：输出物料或系数已变化，不能仅重算判定方式", process.getProcessName());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_REBUILD")
    public MesTeamLeaderActiveOrderRebuildResult rebuildActiveOrder(MesTeamLeaderActiveOrderRebuildReqBO reqBO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", reqBO == null ? null : reqBO.getLeaderUserId());
        MesWorkflowDiagnostics.reference("activeOrderId", reqBO == null ? null : reqBO.getActiveOrderId());

        if (reqBO == null || reqBO.getLeaderUserId() == null || reqBO.getActiveOrderId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "rebuildActiveOrder");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO activeOrder = requireActiveOrderForRebuild(reqBO.getLeaderUserId(),
                reqBO.getActiveOrderId());
        Integer beforeVersion = activeOrder.getVersion();
        MesTeamLeaderActiveOrderRebuildPreview preview = buildRebuildPreview(activeOrder);
        requireNoReleaseApplication(preview);
        requireNoRebuildEvidence(preview);
        String beforeSnapshot = activeOrderMaintenanceSnapshot(activeOrder);
        ActiveOrderRebuildCleanupSummary cleanupSummary = cleanupActiveOrderRuntimeHistory(activeOrder, preview);
        ActiveOrderRebuildSnapshotSource snapshotSource = refreshActiveOrderSnapshot(activeOrder);
        insertProcessSnapshots(buildProcessSnapshots(activeOrder, snapshotSource.erpFixedQuantity(),
                snapshotSource.routeSource().routeProcesses(), snapshotSource.productSpecification(), Map.of()));
        preparePqcTaskPlan(activeOrder, snapshotSource.qaSource());
        freezePqcQaSourceSnapshot(activeOrder, snapshotSource.qaSource());
        int rebuiltPqcTaskCount = 0;
        MesTeamLeaderActiveOrderRebuildResult result = MesTeamLeaderActiveOrderRebuildResult.builder()
                .activeOrderId(activeOrder.getId())
                .historicalRuntimeDataDeleted(preview.isHasHistoricalRuntimeData())
                .deletedProductionReportCount(cleanupSummary.deletedProductionReportCount())
                .deletedProductionProgressCount(cleanupSummary.deletedProductionProgressCount())
                .deletedPqcInspectionResultCount(cleanupSummary.deletedPqcInspectionResultCount())
                .deletedProcessSnapshotCount(cleanupSummary.deletedProcessSnapshotCount())
                .deletedPqcTaskCount(cleanupSummary.deletedPqcTaskCount())
                .rebuiltProcessSnapshotCount(snapshotSource.routeSource().routeProcesses().size())
                .rebuiltPqcTaskCount(rebuiltPqcTaskCount)
                .build();
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, reqBO.getLeaderUserId(), "REBUILD_ACTIVE_ORDER",
                "ACTIVE_ORDER", activeOrder.getId(), preview.toString(), result.toString());
        appendActiveOrderMaintenanceGxpAudit("mes.active-order.rebuild",
                "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#rebuildActiveOrder",
                reqBO.getLeaderUserId(), activeOrder, beforeVersion, beforeSnapshot,
                activeOrderMaintenanceSnapshot(activeOrder), "REBUILD");
        return result;
    }

    private MesProcessPoolActiveOrderDO requireActiveOrderForRebuild(Long leaderUserId, Long activeOrderId) {
        return requireActiveOrderForMaintenance(leaderUserId, activeOrderId, "活跃订单重建");
    }

    private MesProcessPoolActiveOrderDO requireActiveOrderForMaintenance(Long leaderUserId, Long activeOrderId,
                                                                       String action) {
        if (leaderUserId == null || activeOrderId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "rebuildActiveOrder");
        }
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || !Objects.equals(activeOrder.getLeaderUserId(), leaderUserId)
                || !STATUS_ACTIVE.equals(activeOrder.getActiveStatus())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        if (activeOrder.getWorkOrderId() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        nonconformanceReviewService.ensureWorkOrderNotFrozen(activeOrder.getWorkOrderId(), action);
        requireNoCompletionEvidence(activeOrder.getId());
        return activeOrder;
    }

    private void requireNoCompletionEvidence(Long activeOrderId) {
        if (completionReceiptMapper.selectByActiveOrderIdForUpdate(activeOrderId) != null
                || !completionBackfillMapper.selectListByActiveOrderIdForUpdate(activeOrderId).isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_EVIDENCE_LOCKED, activeOrderId);
        }
    }

    private void requireNoRebuildEvidence(MesTeamLeaderActiveOrderRebuildPreview preview) {
        if (preview.isHasHistoricalRuntimeData()) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                    .PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_EVIDENCE_BLOCKED, preview.getActiveOrderId());
        }
    }

    private void requireNoReleaseApplication(MesTeamLeaderActiveOrderRebuildPreview preview) {
        if (preview.getReleaseApplicationCount() > 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED,
                    preview.getActiveOrderId(), preview.getReleaseApplicationCount());
        }
    }

    private void requireNoReleaseApplication(Long activeOrderId) {
        List<MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplications =
                releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(activeOrderId));
        if (!releaseApplications.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_APPLICATION_LOCKED,
                    activeOrderId, releaseApplications.stream()
                            .map(MesProcessPoolActiveOrderReleaseApplicationDO::getId)
                            .filter(Objects::nonNull)
                            .toList());
        }
    }

    private ActiveOrderRebuildCleanupSummary cleanupActiveOrderRuntimeHistory(
            MesProcessPoolActiveOrderDO activeOrder, MesTeamLeaderActiveOrderRebuildPreview preview) {
        List<MesProcessPoolReportAllocationDO> allocations = Boolean.TRUE.equals(activeOrder.getSimulated())
                ? dataCleanupMapper.selectSimulationAllocationsForUpdate(currentTenantId(), activeOrder.getId())
                : reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesPqcInspectionTaskDO> tasks = Boolean.TRUE.equals(activeOrder.getSimulated())
                ? dataCleanupMapper.selectCleanupTasksForUpdate(currentTenantId(), activeOrder.getId())
                : pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<Long> taskIds = tasks.stream()
                .map(MesPqcInspectionTaskDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Set<Long> eventIds = resolveActiveOrderRuntimeEventIds(allocations, tasks);
        if (Boolean.TRUE.equals(activeOrder.getSimulated())) {
            Long tenantId = currentTenantId();
            List<Long> ownerIds = List.of(activeOrder.getId());
            if (!dataCleanupMapper.selectResetCompletionReceiptIdsForUpdate(tenantId, ownerIds).isEmpty()
                    || !dataCleanupMapper.selectResetCompletionBackfillIdsForUpdate(tenantId, ownerIds).isEmpty()
                    || !dataCleanupMapper.selectResetReleaseApplicationIdsForUpdate(tenantId, ownerIds).isEmpty()
                    || !dataCleanupMapper.selectResetNonconformanceIdsForUpdate(tenantId, ownerIds).isEmpty()
                    || (!eventIds.isEmpty() && !dataCleanupMapper
                    .selectUnprovenSimulationRevisionIdsForUpdate(tenantId, eventIds).isEmpty())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "formal simulation cleanup history");
            }
            for (MesProcessPoolReportAllocationDO allocation : allocations) {
                requireSimulationIdentity(activeOrder, allocation.getTenantId(), allocation.getSimulated(),
                        allocation.getSimulationStage(), allocation.getSimulationRunId());
            }
            var pieces = requireSimulationTaskEvidence(activeOrder, tasks, false);
            for (Long eventId : eventIds) {
                MesProProcessPoolEventDO event = processPoolEventMapper.selectByIdForUpdate(eventId);
                if (event == null) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                            "missing simulation event=" + eventId);
                }
                requireSimulationIdentity(activeOrder, event.getTenantId(), event.getSimulated(),
                        event.getSimulationStage(), event.getSimulationRunId());
                for (var reference : dataCleanupMapper.selectSimulationEventAllocationsForUpdate(currentTenantId(), eventId)) {
                    requireSimulationIdentity(activeOrder, reference.getTenantId(), reference.getSimulated(),
                            reference.getSimulationStage(), reference.getSimulationRunId());
                    if (!Objects.equals(reference.getActiveOrderId(), activeOrder.getId())) {
                        throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "shared simulation allocation");
                    }
                }
            }
            var records = requireSimulationOwnChildSources(activeOrder, eventIds, true, false);
            requireSimulationChildEvidence(activeOrder, allocations, eventIds, tasks, pieces, records, false, Set.of());
        }
        List<MesProProcessPoolEventDO> productionEvents = resolveProductionReportEvents(eventIds);
        requireExclusiveProductionReportOwnership(activeOrder.getId(), productionEvents);
        List<Long> feedbackIds = productionEvents.stream()
                .map(MesProProcessPoolEventDO::getFeedbackSourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (Boolean.TRUE.equals(activeOrder.getSimulated())) {
            if (!eventIds.isEmpty()) {
                for (var reference : dataCleanupMapper.selectCleanupReferencingTasksForUpdate(eventIds)) {
                    if (!Objects.equals(reference.getActiveOrderId(), activeOrder.getId())
                            || !taskIds.contains(reference.getId())) {
                        throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                                "shared PQC event, taskId=" + reference.getId());
                    }
                    requireSimulationIdentity(activeOrder, reference.getTenantId(), reference.getSimulated(),
                            reference.getSimulationStage(), reference.getSimulationRunId());
                }
            }
            if (!feedbackIds.isEmpty()) {
                for (var event : productionEvents) {
                    if (event.getFeedbackSourceId() != null
                            && !Objects.equals(event.getFeedbackSourceType(), "MES_PRO_FEEDBACK")) {
                        throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "invalid feedback source type");
                    }
                }
                var feedbacks = feedbackMapper.selectListByIdsForUpdate(feedbackIds);
                Set<Long> resolvedIds = feedbacks.stream().map(feedback -> feedback.getId()).collect(Collectors.toSet());
                if (!resolvedIds.equals(new LinkedHashSet<>(feedbackIds)) || feedbacks.stream()
                        .anyMatch(feedback -> !Objects.equals(feedback.getWorkOrderId(), activeOrder.getWorkOrderId()))) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven feedback work order");
                }
                for (var reference : dataCleanupMapper.selectCleanupFeedbackEventsForUpdate(feedbackIds)) {
                    requireSimulationIdentity(activeOrder, reference.getTenantId(), reference.getSimulated(),
                            reference.getSimulationStage(), reference.getSimulationRunId());
                    if (!eventIds.contains(reference.getId())) {
                        throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "shared feedback source");
                    }
                }
            }
        }

        pqcAggregateDetailMapper.deleteByActiveOrderId(activeOrder.getId());
        pqcPieceDetailMapper.deleteByTaskIds(taskIds);
        pqcRecordMapper.deleteByEventIds(eventIds);
        submissionReviewMapper.deleteByEventIds(eventIds);
        reviewCopyFieldMapper.deleteByEventIds(eventIds);
        reviewCopyMapper.deleteByEventIds(eventIds);
        eventRevisionDiffMapper.deleteByEventIds(eventIds);
        eventRevisionMapper.deleteByEventIds(eventIds);
        quantityFragmentMapper.deleteByEventIds(eventIds);
        reportAllocationStateMapper.deleteByEventIds(eventIds);
        reportAllocationAdjustmentAuditMapper.deleteByActiveOrderId(activeOrder.getId());
        reportAllocationMapper.deleteAllByActiveOrderId(activeOrder.getId());
        orderProcessCompletionMapper.deleteByWorkOrderId(activeOrder.getWorkOrderId());
        pqcInspectionTaskMapper.deleteByActiveOrderId(activeOrder.getId());
        processSnapshotMapper.deleteByActiveOrderId(activeOrder.getId());
        if (!eventIds.isEmpty()) {
            processPoolEventMapper.deleteActiveOrderRuntimeEventsByIds(eventIds);
        }
        if (!feedbackIds.isEmpty()) {
            feedbackMapper.deleteByIds(feedbackIds);
        }
        return new ActiveOrderRebuildCleanupSummary(
                preview.getProductionReportCount(),
                preview.getProductionProgressCount(),
                preview.getPqcInspectionResultCount(),
                preview.getProcessSnapshotCount(),
                preview.getPqcTaskCount());
    }

    private List<MesProProcessPoolPqcRecordDO> requireSimulationOwnChildSources(MesProcessPoolActiveOrderDO owner,
                                                 Set<Long> eventIds, boolean includeProductionSource, boolean fixedTestReset) {
        Long tenantId = currentTenantId();
        List<MesProProcessPoolPqcRecordDO> records = List.of();
        if (!eventIds.isEmpty()) {
            for (var fragment : dataCleanupMapper.selectSimulationFragmentsForUpdate(
                    tenantId, eventIds, includeProductionSource)) {
                requireCleanupIdentity(owner, fragment.getTenantId(), fragment.getSimulated(),
                        fragment.getSimulationStage(), fragment.getSimulationRunId(), fixedTestReset);
                if (!Objects.equals(fragment.getWorkOrderId(), owner.getWorkOrderId())
                        || !eventIds.contains(fragment.getEventId())
                        || (fragment.getProductionSubmitEventId() != null
                        && !eventIds.contains(fragment.getProductionSubmitEventId()))) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven fragment source");
                }
            }
            records = dataCleanupMapper.selectSimulationPqcRecordsForUpdate(tenantId, eventIds);
            for (var record : records) {
                requireCleanupIdentity(owner, record.getTenantId(), record.getSimulated(),
                        record.getSimulationStage(), record.getSimulationRunId(), fixedTestReset);
                if (!Objects.equals(record.getWorkOrderId(), owner.getWorkOrderId())
                        || !eventIds.contains(record.getEventId())
                        || (record.getProductionSubmitEventId() != null
                        && !eventIds.contains(record.getProductionSubmitEventId()))) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven PQC record source");
                }
            }
        }
        for (var snapshot : dataCleanupMapper.selectSimulationSnapshotsForUpdate(tenantId, List.of(owner.getId()))) {
            requireCleanupIdentity(owner, snapshot.getTenantId(), snapshot.getSimulated(),
                    snapshot.getSimulationStage(), snapshot.getSimulationRunId(), fixedTestReset);
            if (!Objects.equals(snapshot.getActiveOrderId(), owner.getId())
                    || !Objects.equals(snapshot.getWorkOrderId(), owner.getWorkOrderId())
                    || snapshot.getRouteVersionId() == null
                    || !Objects.equals(snapshot.getRouteVersionId(), owner.getRouteVersionId())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven process snapshot owner");
            }
        }
        var bindings = dataCleanupMapper.selectSimulationBindingsForUpdate(tenantId, List.of(owner.getId()));
        for (var binding : bindings) {
            requireCleanupIdentity(owner, binding.getTenantId(), binding.getSimulated(),
                    binding.getSimulationStage(), binding.getSimulationRunId(), fixedTestReset);
            if (!Objects.equals(binding.getActiveOrderId(), owner.getId())
                    || !Objects.equals(binding.getWorkOrderId(), owner.getWorkOrderId())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven pick binding owner");
            }
        }
        List<Long> bindingIds = bindings.stream().map(MesProcessPoolActiveOrderPickListBindingDO::getId).toList();
        if (!bindingIds.isEmpty()) {
            for (var item : dataCleanupMapper.selectSimulationBindingItemsForUpdate(tenantId, bindingIds)) {
                requireCleanupIdentity(owner, item.getTenantId(), item.getSimulated(),
                        item.getSimulationStage(), item.getSimulationRunId(), fixedTestReset);
                if (!bindingIds.contains(item.getBindingId())) {
                    throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven pick binding item owner");
                }
            }
        }
        return records;
    }

    private List<MesPqcInspectionPieceDetailDO> requireSimulationTaskEvidence(MesProcessPoolActiveOrderDO owner,
                                               List<MesPqcInspectionTaskDO> tasks, boolean fixedTestReset) {
        for (var task : tasks) {
            requireCleanupIdentity(owner, task.getTenantId(), task.getSimulated(),
                    task.getSimulationStage(), task.getSimulationRunId(), fixedTestReset);
            if (!Objects.equals(task.getActiveOrderId(), owner.getId())
                    || !Objects.equals(task.getWorkOrderId(), owner.getWorkOrderId())) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven task owner");
            }
        }
        List<Long> taskIds = tasks.stream().map(MesPqcInspectionTaskDO::getId).toList();
        List<MesPqcInspectionPieceDetailDO> pieces = taskIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectCleanupPiecesForUpdate(currentTenantId(), taskIds);
        for (var piece : pieces) {
                requireCleanupIdentity(owner, piece.getTenantId(), piece.getSimulated(),
                        piece.getSimulationStage(), piece.getSimulationRunId(), fixedTestReset);
        }
        if (pieces.stream().anyMatch(piece -> !taskIds.contains(piece.getTaskId()))) {
            throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED, "unproven piece owner");
        }
        return pieces;
    }

    private void requireSimulationChildEvidence(MesProcessPoolActiveOrderDO owner,
                                                List<MesProcessPoolReportAllocationDO> allocations,
                                                Set<Long> eventIds, List<MesPqcInspectionTaskDO> tasks,
                                                List<MesPqcInspectionPieceDetailDO> pieces,
                                                List<MesProProcessPoolPqcRecordDO> records, boolean fixedTestReset,
                                                Set<Long> resetBackfillIds) {
        Long tenantId = currentTenantId();
        Set<Long> reviewIds = new LinkedHashSet<>();
        Map<Long, MesProcessPoolSubmissionReviewDO> reviewsById = new java.util.HashMap<>();
        if (!eventIds.isEmpty()) {
            for (MesProcessPoolSubmissionReviewDO review :
                    dataCleanupMapper.selectCleanupReviewsForUpdate(tenantId, eventIds)) {
                requireCleanupIdentity(owner, review.getTenantId(), review.getSimulated(),
                        review.getSimulationStage(), review.getSimulationRunId(), fixedTestReset);
                reviewIds.add(review.getId());
                reviewsById.put(review.getId(), review);
            }
        }
        for (MesPqcProcessInspectionAggregateDetailDO aggregate :
                dataCleanupMapper.selectCleanupAggregatesForUpdate(tenantId, owner.getId())) {
            requireCleanupIdentity(owner, aggregate.getTenantId(), aggregate.getSimulated(),
                    aggregate.getSimulationStage(), aggregate.getSimulationRunId(), fixedTestReset);
            var record = records.stream().filter(row -> Objects.equals(row.getId(), aggregate.getSourcePqcRecordId()))
                    .findFirst().orElse(null);
            var piece = pieces.stream().filter(row -> Objects.equals(row.getId(), aggregate.getSourcePieceDetailId()))
                    .findFirst().orElse(null);
            var review = reviewsById.get(aggregate.getReviewId());
            // A correction advances the record's current review while historical aggregates keep theirs.
            var currentReview = reviewsById.get(record == null ? null : record.getProcessInspectionReviewId());
            var event = aggregate.getEventId() == null ? null
                    : processPoolEventMapper.selectByIdForUpdate(aggregate.getEventId());
            if (record == null || piece == null
                    || review == null || currentReview == null || event == null
                    || !Objects.equals(aggregate.getActiveOrderId(), owner.getId())
                    || !Objects.equals(aggregate.getWorkOrderId(), owner.getWorkOrderId())
                    || !Objects.equals(aggregate.getEventId(), record.getEventId())
                    || !reviewIds.contains(aggregate.getReviewId())
                    || !Objects.equals(review.getEventId(), aggregate.getEventId())
                    || !Objects.equals(currentReview.getEventId(), aggregate.getEventId())
                    || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getFeedbackSourceType())
                    || !Objects.equals(event.getFeedbackSourceId(), aggregate.getPqcTaskId())
                    || !PQC_INSPECTION_TASK_SOURCE_TYPE.equals(event.getRecordbookSourceType())
                    || !Objects.equals(event.getRecordbookSourceId(), aggregate.getPqcTaskId())
                    || !Objects.equals(aggregate.getProductionSubmitEventId(), record.getProductionSubmitEventId())
                    || !Objects.equals(aggregate.getPqcTaskId(), piece.getTaskId())
                    || tasks.stream().noneMatch(task -> Objects.equals(task.getId(), aggregate.getPqcTaskId()))) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                        "unproven aggregate source, aggregateId=" + aggregate.getId());
            }
        }
        Set<Long> allocationIds = allocations.stream().map(MesProcessPoolReportAllocationDO::getId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        for (MesProcessPoolOrderProcessCompletionDO completion :
                dataCleanupMapper.selectCleanupCompletionsForUpdate(tenantId, owner.getWorkOrderId())) {
            List<Long> sourceEvents = JsonUtils.parseArray(completion.getSourceEventIdsJson(), Long.class);
            List<Long> sourceAllocations = JsonUtils.parseArray(completion.getSourceAllocationIdsJson(), Long.class);
            if (!Objects.equals(completion.getTenantId(), tenantId)
                    || !Objects.equals(completion.getWorkOrderId(), owner.getWorkOrderId())
                    || sourceEvents == null || sourceEvents.isEmpty() || !eventIds.containsAll(sourceEvents)
                    || sourceAllocations == null || sourceAllocations.isEmpty()
                    || !allocationIds.containsAll(sourceAllocations)
                    || !sourceEvents.contains(completion.getLastEventId())
                    || (completion.getLastReviewId() != null && !reviewIds.contains(completion.getLastReviewId()))
                    || (completion.getBackfillExecutionId() != null
                        && (!fixedTestReset || !resetBackfillIds.contains(completion.getBackfillExecutionId())))) {
                throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                        "unproven completion source, completionId=" + completion.getId());
            }
        }
    }

    private void requireCleanupIdentity(MesProcessPoolActiveOrderDO owner, Long tenantId,
                                        Boolean simulated, String stage, String runId, boolean fixedTestReset) {
        if (!fixedTestReset) {
            requireSimulationIdentity(owner, tenantId, simulated, stage, runId);
            return;
        }
        // Only the hard-coded reset entry may use relational ownership instead of simulation tags.
        if (!Objects.equals(owner.getTenantId(), currentTenantId())
                || !Objects.equals(tenantId, owner.getTenantId())) {
            throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                    "fixed test reset tenant mismatch, activeOrderId=" + owner.getId());
        }
    }

    private void requireSimulationIdentity(MesProcessPoolActiveOrderDO owner, Long tenantId,
                                           Boolean simulated, String stage, String runId) {
        if (!Objects.equals(owner.getTenantId(), currentTenantId())
                || !Boolean.TRUE.equals(owner.getSimulated())
                || owner.getSimulationRunId() == null || owner.getSimulationRunId().isBlank()
                || owner.getSimulationStage() == null || owner.getSimulationStage().isBlank()
                || !Objects.equals(tenantId, owner.getTenantId()) || !Boolean.TRUE.equals(simulated)
                || !Objects.equals(stage, owner.getSimulationStage())
                || !Objects.equals(runId, owner.getSimulationRunId())) {
            throw exception(PRO_PROCESS_POOL_SIMULATION_COPY_CLEANUP_BLOCKED,
                    "unproven simulation identity, activeOrderId=" + owner.getId());
        }
    }

    private Set<Long> resolveActiveOrderRuntimeEventIds(List<MesProcessPoolReportAllocationDO> allocations,
                                                        List<MesPqcInspectionTaskDO> tasks) {
        Set<Long> eventIds = new LinkedHashSet<>();
        allocations.stream()
                .map(MesProcessPoolReportAllocationDO::getEventId)
                .filter(Objects::nonNull)
                .forEach(eventIds::add);
        for (MesPqcInspectionTaskDO task : tasks) {
            if (task.getSubmittedEventId() != null) {
                eventIds.add(task.getSubmittedEventId());
            }
            processPoolEventMapper.selectListPqcByTaskId(PQC_INSPECTION_TASK_SOURCE_TYPE, task.getId()).stream()
                    .map(MesProProcessPoolEventDO::getId)
                    .filter(Objects::nonNull)
                    .forEach(eventIds::add);
        }
        return eventIds;
    }

    private List<MesProProcessPoolEventDO> resolveProductionReportEvents(Set<Long> eventIds) {
        return eventIds.stream()
                .map(processPoolEventMapper::selectByIdForUpdate)
                .filter(Objects::nonNull)
                .filter(event -> MesProProcessPoolEventDO.EVENT_TYPE_PRODUCTION_SUBMIT.equals(event.getEventType()))
                .toList();
    }

    private void requireExclusiveProductionReportOwnership(Long activeOrderId,
                                                            List<MesProProcessPoolEventDO> productionEvents) {
        for (MesProProcessPoolEventDO event : productionEvents) {
            boolean sharedWithOtherActiveOrder = reportAllocationMapper
                    .selectAllListByEventIdForUpdate(event.getId()).stream()
                    .map(MesProcessPoolReportAllocationDO::getActiveOrderId)
                    .filter(Objects::nonNull)
                    .anyMatch(allocationActiveOrderId -> !Objects.equals(activeOrderId, allocationActiveOrderId));
            if (sharedWithOtherActiveOrder) {
                throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_REBUILD_SHARED_REPORT, activeOrderId, event.getId());
            }
        }
    }

    private ActiveOrderRebuildSnapshotSource refreshActiveOrderSnapshot(MesProcessPoolActiveOrderDO activeOrder) {
        var workOrder = workOrderService.validateWorkOrderExists(activeOrder.getWorkOrderId());
        return refreshActiveOrderSnapshot(activeOrder, resolveActiveOrderSnapshotSource(workOrder));
    }

    private ActiveOrderRebuildSnapshotSource resolveActiveOrderSnapshotSource(MesProWorkOrderDO workOrder) {
        BigDecimal erpFixedQuantity = activeOrderQuantitySnapshot(workOrder);
        ActiveOrderRouteSource routeSource = requireProductionRouteSourceForAdd(workOrder);
        ActiveOrderQaSource qaSource = requireLatestQaSource(routeSource.routeId(), workOrder);
        return new ActiveOrderRebuildSnapshotSource(erpFixedQuantity, routeSource, qaSource, workOrder.getMaterialSpecification());
    }

    private ActiveOrderRebuildSnapshotSource refreshActiveOrderSnapshot(
            MesProcessPoolActiveOrderDO activeOrder, ActiveOrderRebuildSnapshotSource snapshotSource) {
        BigDecimal erpFixedQuantity = snapshotSource.erpFixedQuantity();
        ActiveOrderRouteSource routeSource = snapshotSource.routeSource();
        ActiveOrderQaSource qaSource = snapshotSource.qaSource();
        MesProcessPoolActiveOrderDO update = MesProcessPoolActiveOrderDO.builder()
                .id(activeOrder.getId())
                .leaderUserId(activeOrder.getLeaderUserId())
                .routeId(routeSource.routeId())
                .routeVersionId(routeSource.routeVersionId())
                .dccProjectCodeId(qaSource.dccProjectCodeId())
                .qaRegulationId(qaSource.regulation().getId())
                .qaRegulationVersionId(qaSource.version().getId())
                .erpFixedQuantitySnapshot(erpFixedQuantity)
                .activeStatus(STATUS_ACTIVE)
                .businessStatus(STATUS_ACTIVE)
                .removedAt(null)
                .version(activeOrder.getVersion())
                .build();
        if (activeOrderMapper.refreshActiveOrderSnapshot(update) != 1) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrder.getId());
        }
        activeOrder.setRouteId(routeSource.routeId())
                .setRouteVersionId(routeSource.routeVersionId())
                .setDccProjectCodeId(qaSource.dccProjectCodeId())
                .setQaRegulationId(qaSource.regulation().getId())
                .setQaRegulationVersionId(qaSource.version().getId())
                .setErpFixedQuantitySnapshot(erpFixedQuantity)
                .setActiveStatus(STATUS_ACTIVE)
                .setBusinessStatus(STATUS_ACTIVE)
                .setRemovedAt(null);
        if (activeOrder.getVersion() != null) {
            activeOrder.setVersion(activeOrder.getVersion() + 1);
        }
        return snapshotSource;
    }

    private MesTeamLeaderActiveOrderRebuildPreview buildRebuildPreview(MesProcessPoolActiveOrderDO activeOrder) {
        List<MesProcessPoolReportAllocationDO> allocations =
                reportAllocationMapper.selectAllListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesPqcInspectionTaskDO> tasks = pqcInspectionTaskMapper
                .selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesProcessPoolOrderProcessCompletionDO> completions = orderProcessCompletionMapper
                .selectListByWorkOrderIdsForUpdate(List.of(activeOrder.getWorkOrderId()));
        List<MesProcessPoolActiveOrderProcessSnapshotDO> processSnapshots = processSnapshotMapper
                .selectListByActiveOrderIdForUpdate(activeOrder.getId());
        List<MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplications = releaseApplicationMapper
                .selectListByActiveOrderIdsForUpdate(List.of(activeOrder.getId()));
        Set<Long> eventIds = resolveActiveOrderRuntimeEventIds(allocations, tasks);
        List<MesProProcessPoolEventDO> productionEvents = resolveProductionReportEvents(eventIds);
        Set<Long> pqcEventIds = tasks.stream()
                .map(MesPqcInspectionTaskDO::getSubmittedEventId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (MesPqcInspectionTaskDO task : tasks) {
            processPoolEventMapper.selectListPqcByTaskId(PQC_INSPECTION_TASK_SOURCE_TYPE, task.getId()).stream()
                    .map(MesProProcessPoolEventDO::getId)
                    .filter(Objects::nonNull)
                    .forEach(pqcEventIds::add);
        }
        int aggregateResultCount = pqcAggregateDetailMapper.selectListByActiveOrderId(activeOrder.getId()).size();
        int pqcInspectionResultCount = pqcEventIds.size() + aggregateResultCount;
        boolean hasHistoricalRuntimeData = !eventIds.isEmpty()
                || !completions.isEmpty()
                || pqcInspectionResultCount > 0
                || !releaseApplications.isEmpty()
                || hasHistoricalChildEvidence(List.of(activeOrder.getId()), List.of(activeOrder.getWorkOrderId()));
        return MesTeamLeaderActiveOrderRebuildPreview.builder()
                .activeOrderId(activeOrder.getId())
                .hasHistoricalRuntimeData(hasHistoricalRuntimeData)
                .productionReportCount(productionEvents.size())
                .productionProgressCount(completions.size())
                .pqcInspectionResultCount(pqcInspectionResultCount)
                .processSnapshotCount(processSnapshots.size())
                .pqcTaskCount(tasks.size())
                .releaseApplicationCount(releaseApplications.size())
                .eventCount(eventIds.size())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_REMOVE")
    public void removeActiveOrder(MesTeamLeaderActiveOrderRemoveReqBO reqBO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", reqBO == null ? null : reqBO.getLeaderUserId());
        MesWorkflowDiagnostics.reference("activeOrderId", reqBO == null ? null : reqBO.getActiveOrderId());

        if (reqBO == null || reqBO.getLeaderUserId() == null || reqBO.getActiveOrderId() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "removeActiveOrder");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(reqBO.getActiveOrderId());
        if (activeOrder == null || !Objects.equals(activeOrder.getLeaderUserId(), reqBO.getLeaderUserId())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, reqBO.getActiveOrderId());
        }
        nonconformanceReviewService.ensureWorkOrderNotFrozen(activeOrder.getWorkOrderId(), "活跃订单移除");
        if (processPoolEventMapper.existsProductionReportByActiveOrder(currentTenantId(), activeOrder.getId())) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                    .PRO_PROCESS_POOL_ACTIVE_ORDER_REPORT_REMOVAL_BLOCKED);
        }
        requireNoCompletionEvidence(activeOrder.getId());
        requireNoReleaseApplication(activeOrder.getId());
        String beforeSnapshot = activeOrderMaintenanceSnapshot(activeOrder);
        reportAllocationOrderChangeService.invalidateActiveOrder(activeOrder.getId(), reqBO.getLeaderUserId(),
                "活跃订单移除");
        LocalDateTime removedAt = LocalDateTime.now();
        int updated = activeOrderMapper.removeActiveOrder(activeOrder.getId(), activeOrder.getVersion(), removedAt);
        if (updated <= 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, reqBO.getActiveOrderId());
        }
        handoffService.retireCycle(activeOrder.getId(),reqBO.getLeaderUserId(),activeOrder.getWorkOrderId());
        MesProcessPoolActiveOrderDO update = MesProcessPoolActiveOrderDO.builder()
                .id(activeOrder.getId())
                .activeStatus(STATUS_REMOVED)
                .businessStatus(STATUS_REMOVED)
                .removedAt(removedAt)
                .version(activeOrder.getVersion() == null ? null : activeOrder.getVersion() + 1)
                .build();
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, reqBO.getLeaderUserId(), "REMOVE_ACTIVE_ORDER",
                "ACTIVE_ORDER", activeOrder.getId(), activeOrder.toString(), update.toString());
        Integer beforeVersion = activeOrder.getVersion();
        activeOrder.setActiveStatus(STATUS_REMOVED).setBusinessStatus(STATUS_REMOVED)
                .setRemovedAt(removedAt).setVersion(update.getVersion());
        appendActiveOrderMaintenanceGxpAudit("mes.active-order.remove",
                "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#removeActiveOrder",
                reqBO.getLeaderUserId(), activeOrder, beforeVersion, beforeSnapshot,
                activeOrderMaintenanceSnapshot(activeOrder), "REMOVE");
    }

    @Override
    @Transactional(readOnly = true)
    public MesTeamLeaderDataCleanupPreview previewDataCleanup(Long leaderUserId) {
        requireCleanupContext(leaderUserId);
        List<MesProcessPoolActiveOrderDO> activeOrders = selectCleanupOrdersWithRelated(leaderUserId, false, false);
        List<MesProcessPoolActiveOrderDO> historyOrders = selectCleanupOrdersWithRelated(leaderUserId, false, true);
        List<Long> orderIds = activeOrders.stream().map(MesProcessPoolActiveOrderDO::getId).toList();
        List<Long> historyOrderIds = historyOrders.stream().map(MesProcessPoolActiveOrderDO::getId).toList();
        List<Integer> orderVersions = activeOrders.stream().map(MesProcessPoolActiveOrderDO::getVersion).toList();
        List<Long> eventIds = resolveCleanupEventIds();
        List<Long> eventWorkOrderIds = eventIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectWorkOrderIdsByEventIds(currentTenantId(), eventIds);
        List<Long> batchIds = resolveCleanupBatchExecutionIds();
        List<Long> batchWorkOrderIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectWorkOrderIdsByBatchExecutionIds(currentTenantId(), batchIds);
        List<Long> workOrderIds = resolveCleanupWorkOrderIds(historyOrders,
                java.util.stream.Stream.concat(eventWorkOrderIds.stream(), batchWorkOrderIds.stream()).toList());
        List<MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplications =
                releaseApplicationMapper.selectListByActiveOrderIds(historyOrderIds);
        List<Long> releaseTransactionIds = resolveReleaseTransactionIds(currentTenantId(), batchIds, releaseApplications);
        return MesTeamLeaderDataCleanupPreview.builder().leaderUserId(leaderUserId)
                .orderIds(orderIds).orderVersions(orderVersions).workOrderIds(workOrderIds)
                .batchExecutionIds(batchIds).activeOrderCount(orderIds.size())
                .reportEventCount(eventIds.size())
                .batchExecutionCount(batchIds.size())
                .releaseApplicationCount(releaseApplications.size())
                .releaseTransactionCount(releaseTransactionIds.size()).build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesTeamLeaderDataCleanupResult executeDataCleanup(Long leaderUserId,
                                                              MesTeamLeaderDataCleanupPreview expectedScope) {
        requireCleanupContext(leaderUserId);
        if (expectedScope == null || expectedScope.getOrderIds() == null
                || expectedScope.getOrderVersions() == null
                || expectedScope.getOrderVersions().size() != expectedScope.getOrderIds().size()) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_CONFIRM_REQUIRED);
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesTeamLeaderDataCleanupPreview current = previewDataCleanup(leaderUserId);
        if (!Objects.equals(current.getOrderIds(), expectedScope.getOrderIds())
                || !Objects.equals(current.getOrderVersions(), expectedScope.getOrderVersions())) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_SCOPE_CHANGED);
        }
        List<MesProcessPoolActiveOrderDO> lockedOrders = selectCleanupOrdersWithRelated(leaderUserId, true, false);
        List<Long> orderIds = lockedOrders.stream().map(MesProcessPoolActiveOrderDO::getId).toList();
        List<Integer> lockedVersions = lockedOrders.stream().map(MesProcessPoolActiveOrderDO::getVersion).toList();
        if (!Objects.equals(orderIds, current.getOrderIds())
                || !Objects.equals(lockedVersions, current.getOrderVersions())) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_SCOPE_CHANGED);
        }
        List<MesProcessPoolActiveOrderDO> historyOrders = selectCleanupOrdersWithRelated(leaderUserId, true, true);
        List<Long> historyOrderIds = historyOrders.stream().map(MesProcessPoolActiveOrderDO::getId).toList();
        Set<Long> eventIdSet = new LinkedHashSet<>(dataCleanupMapper.selectAllCleanupEventIdsForUpdate(currentTenantId()));
        List<Long> eventIds = eventIdSet.stream().toList();
        List<Long> eventWorkOrderIds = eventIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectWorkOrderIdsByEventIds(currentTenantId(), eventIds);
        List<Long> batchIds = dataCleanupMapper.selectAllBatchExecutionIdsForUpdate(currentTenantId());
        List<Long> batchWorkOrderIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectWorkOrderIdsByBatchExecutionIds(currentTenantId(), batchIds);
        List<Long> workOrderIds = resolveCleanupWorkOrderIds(historyOrders,
                java.util.stream.Stream.concat(eventWorkOrderIds.stream(), batchWorkOrderIds.stream()).toList());
        if (!Objects.equals(batchIds, current.getBatchExecutionIds())) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_SCOPE_CHANGED);
        }
        // Ordinary cleanup must not erase source evidence, including unfinished batches.
        // Simulation copies have a separate identity-checked cleanup entry point.
        if (!eventIds.isEmpty() || !batchIds.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_BLOCKED,
                    "存在报工、检验事件或批次执行证据，不能普通清理；测试副本请使用清理测试单");
        }
        List<MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplications =
                releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(historyOrderIds);
        List<Long> releaseApplicationIds = releaseApplications.stream()
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getId)
                .filter(Objects::nonNull).distinct().sorted().toList();
        List<Long> releaseTransactionIds = resolveReleaseTransactionIds(currentTenantId(), batchIds, releaseApplications);
        if (!releaseApplications.isEmpty() || !releaseTransactionIds.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_BLOCKED, "存在放行申请或放行事务证据，不能普通清理");
        }
        if (!Objects.equals(releaseApplicationIds.size(), current.getReleaseApplicationCount())
                || !Objects.equals(releaseTransactionIds.size(), current.getReleaseTransactionCount())) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_SCOPE_CHANGED);
        }
        if (hasHistoricalChildEvidence(historyOrderIds, workOrderIds)) {
            throw exception(PRO_PROCESS_POOL_DATA_CLEANUP_BLOCKED, "存在检验或完工历史子证据，不能普通清理");
        }
        List<Long> feedbackIds = new ArrayList<>(workOrderIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectFeedbackIds(currentTenantId(), workOrderIds));
        List<Long> executionIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectBatchRecordExecutionIds(currentTenantId(), batchIds);
        List<Long> pqcTaskIds = dataCleanupMapper.selectPqcTaskIds(currentTenantId(), historyOrderIds);
        List<Long> travelerIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectTravelerIds(currentTenantId(), batchIds);
        List<Long> recordbookIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectRecordbookIds(currentTenantId(), batchIds);
        List<Long> entryIds = recordbookIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectRecordbookEntryIds(currentTenantId(), recordbookIds);
        List<Long> instanceIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectFormInstanceIds(currentTenantId(), batchIds);
        List<Long> bindingIds = dataCleanupMapper.selectPickListBindingIds(currentTenantId(), historyOrderIds);
        List<Long> importRecordIds = feedbackIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectFeedbackImportRecordIds(currentTenantId(), feedbackIds);
        List<Long> labelInstanceIds = batchIds.isEmpty() ? List.of()
                : dataCleanupMapper.selectLabelInstanceIds(currentTenantId(), batchIds, travelerIds);
        List<Long> printTaskIds = (labelInstanceIds.isEmpty() && travelerIds.isEmpty()) ? List.of()
                : dataCleanupMapper.selectPrintTaskIds(currentTenantId(), labelInstanceIds, travelerIds);

        Long tenantId = currentTenantId();
        List<Long> processPoolIds = resolveCleanupProcessPoolIds();
        Map<String, List<Map<String, Object>>> beforeRows = captureDataCleanupRows(tenantId,
                historyOrderIds, workOrderIds, bindingIds, feedbackIds, importRecordIds, pqcTaskIds, processPoolIds);
        String beforeCleanupJson = dataCleanupAuditJson(tenantId, orderIds, workOrderIds, beforeRows);
        deleteIfAnyPresent(eventIds, workOrderIds,
                () -> dataCleanupMapper.deleteFifoAllocationLines(tenantId, eventIds, workOrderIds));
        deleteIfPresent(processPoolIds, () -> dataCleanupMapper.deleteProcessPoolRowsByIds(tenantId, processPoolIds));
        deleteIfAnyPresent(feedbackIds, importRecordIds,
                () -> dataCleanupMapper.deleteFeedbackSurplusAllocations(tenantId, feedbackIds, importRecordIds));
        deleteIfAnyPresent(feedbackIds, importRecordIds,
                () -> dataCleanupMapper.deleteFeedbackSurplusPools(tenantId, feedbackIds, importRecordIds));
        deleteIfPresent(pqcTaskIds, () -> dataCleanupMapper.deletePqcPieceDetails(tenantId, pqcTaskIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deletePqcAggregateDetails(tenantId, historyOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deletePqcTasks(tenantId, historyOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteAllocationAdjustmentAudits(tenantId, historyOrderIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteAllocationStates(tenantId, eventIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteAllocations(tenantId, historyOrderIds));
        deleteIfPresent(workOrderIds, () -> dataCleanupMapper.deleteOrderProcessCompletions(tenantId, workOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteCompletionBackfills(tenantId, historyOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteCompletionReceipts(tenantId, historyOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteTransferTraces(tenantId, historyOrderIds));
        deleteIfPresent(workOrderIds, () -> dataCleanupMapper.deleteWorkOrderAbnormals(tenantId, workOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteFeedbackMaterials(tenantId, historyOrderIds));
        deleteIfPresent(bindingIds, () -> dataCleanupMapper.deletePickListBindingItems(tenantId, bindingIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deletePickListBindings(tenantId, historyOrderIds));
        deleteIfPresent(feedbackIds, () -> dataCleanupMapper.deleteFeedbackMaterialsByFeedbackIds(tenantId, feedbackIds));
        deleteIfPresent(feedbackIds, () -> dataCleanupMapper.deleteFeedbackImportRecords(tenantId, feedbackIds));
        deleteIfPresent(feedbackIds, () -> dataCleanupMapper.deleteFeedbacks(tenantId, feedbackIds));
        deleteIfAnyPresent(historyOrderIds, workOrderIds,
                () -> dataCleanupMapper.deleteActiveOrderVersionUpgradeRequests(tenantId, historyOrderIds,
                        workOrderIds, batchIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteEventRevisionDiffs(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteEventRevisions(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteSubmissionReviews(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteReviewCopyFields(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteReviewCopies(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteQuantityFragments(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deletePqcRecords(tenantId, eventIds));
        deleteIfPresent(eventIds, () -> dataCleanupMapper.deleteEvents(tenantId, eventIds));
        deleteIfAnyPresent(batchIds, executionIds, () -> dataCleanupMapper.deleteExecutionAttachments(tenantId, batchIds, executionIds));
        deleteIfPresent(executionIds, () -> dataCleanupMapper.deleteExecutionSignatures(tenantId, executionIds));
        deleteIfPresent(executionIds, () -> dataCleanupMapper.deleteApprovalSnapshots(tenantId, executionIds));
        deleteIfAnyPresent(batchIds, executionIds, () -> dataCleanupMapper.deleteOperationAuditEvents(tenantId, batchIds, executionIds));
        deleteIfAnyPresent(batchIds, executionIds, () -> dataCleanupMapper.deleteRecordChangeEvents(tenantId, batchIds, executionIds));
        deleteIfPresent(executionIds, () -> dataCleanupMapper.deleteExecutions(tenantId, executionIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteWorkTasks(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchTasks(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchSignatures(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchArchives(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteDossierItems(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteProvisioningRecords(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteMaterialGateReceipts(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteNonconformanceReviews(tenantId, batchIds));
        deleteIfPresent(travelerIds, () -> dataCleanupMapper.deleteTravelerEvents(tenantId, travelerIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteTravelerInstances(tenantId, batchIds));
        deleteIfAnyPresent(recordbookIds, entryIds, () -> dataCleanupMapper.deleteRecordbookTagBindings(tenantId, recordbookIds, entryIds));
        deleteIfAnyPresent(recordbookIds, entryIds, () -> dataCleanupMapper.deleteRecordbookEvents(tenantId, recordbookIds, entryIds));
        deleteIfPresent(recordbookIds, () -> dataCleanupMapper.deleteRecordbookEntries(tenantId, recordbookIds));
        deleteIfPresent(recordbookIds, () -> dataCleanupMapper.deleteRecordbooks(tenantId, recordbookIds));
        deleteIfPresent(instanceIds, () -> dataCleanupMapper.deleteFormEvents(tenantId, instanceIds));
        deleteIfPresent(instanceIds, () -> dataCleanupMapper.deleteFormValues(tenantId, instanceIds));
        deleteIfPresent(instanceIds, () -> dataCleanupMapper.deleteFormInstances(tenantId, instanceIds));
        deleteIfPresent(printTaskIds, () -> dataCleanupMapper.deletePrintEvents(tenantId, printTaskIds));
        deleteIfPresent(printTaskIds, () -> dataCleanupMapper.deletePrintHistoryCopies(tenantId, printTaskIds));
        deleteIfPresent(printTaskIds, () -> dataCleanupMapper.deleteReprintRequests(tenantId, printTaskIds));
        deleteIfPresent(printTaskIds, () -> dataCleanupMapper.deletePrintTasks(tenantId, printTaskIds));
        deleteIfPresent(labelInstanceIds, () -> dataCleanupMapper.deleteLabelInstances(tenantId, labelInstanceIds));
        deleteIfPresent(releaseApplicationIds,
                () -> dataCleanupMapper.deletePqcReleaseNonconformanceReviews(tenantId, releaseApplicationIds));
        deleteIfPresent(releaseApplicationIds,
                () -> dataCleanupMapper.deleteReleaseWorkTasks(tenantId, releaseApplicationIds));
        deleteIfPresent(releaseTransactionIds,
                () -> dataCleanupMapper.deleteReleaseCheckItems(tenantId, releaseTransactionIds));
        deleteIfPresent(releaseTransactionIds,
                () -> dataCleanupMapper.deleteReleaseTransactionEvents(tenantId, releaseTransactionIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchFlowEvents(tenantId, batchIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchFlowInterventions(tenantId, batchIds));
        deleteIfPresent(releaseTransactionIds,
                () -> dataCleanupMapper.deleteReleaseDecisionsByTransactionIds(tenantId, releaseTransactionIds));
        deleteIfPresent(releaseTransactionIds,
                () -> dataCleanupMapper.deleteReleaseTransactionsByIds(tenantId, releaseTransactionIds));
        deleteIfPresent(batchIds, () -> dataCleanupMapper.deleteBatchExecutions(tenantId, batchIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteProcessSnapshots(tenantId, historyOrderIds));
        deleteIfPresent(historyOrderIds, () -> dataCleanupMapper.deleteReleaseApplications(tenantId, historyOrderIds));
        deleteIfPresent(orderIds,
                () -> dataCleanupMapper.softRemoveActiveOrders(tenantId, orderIds, leaderUserId, LocalDateTime.now()));
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, leaderUserId, "CLEAR_TEAM_LEADER_RUNTIME_DATA",
                "TEAM_LEADER", leaderUserId, current.toString(),
                "activeOrderCount=" + orderIds.size() + ",reportEventCount=" + eventIds.size()
                        + ",batchExecutionCount=" + batchIds.size()
                        + ",releaseApplicationCount=" + releaseApplicationIds.size());
        appendDataCleanupGxpAudit(leaderUserId, tenantId, historyOrders, beforeCleanupJson,
                dataCleanupAuditJson(tenantId, orderIds, workOrderIds, rereadDataCleanupRows(tenantId, beforeRows)));
        return MesTeamLeaderDataCleanupResult.builder().activeOrderCount(orderIds.size())
                .reportEventCount(eventIds.size()).batchExecutionCount(batchIds.size())
                .batchRecordExecutionCount(executionIds.size())
                .releaseApplicationCount(releaseApplicationIds.size())
                .releaseTransactionCount(releaseTransactionIds.size()).build();
    }


    /**
     * Exact physical cleanup rows, including soft-deleted children. These SELECTs mirror the
     * reachable DELETE predicates below the ordinary-cleanup evidence guards. JDBC participates
     * in the same DataSource transaction as the MyBatis cleanup and GxP writers.
     */
    private Map<String, List<Map<String, Object>>> captureDataCleanupRows(
            Long tenantId, List<Long> historyOrderIds, List<Long> workOrderIds,
            List<Long> bindingIds, List<Long> feedbackIds, List<Long> importRecordIds,
            List<Long> pqcTaskIds, List<Long> processPoolIds) {
        Map<String, List<Map<String, Object>>> rows = new LinkedHashMap<>();
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("tenantId", tenantId);
        parameters.put("orders", historyOrderIds);
        parameters.put("workOrders", workOrderIds);
        parameters.put("bindings", bindingIds);
        parameters.put("feedbacks", feedbackIds);
        parameters.put("imports", importRecordIds);
        parameters.put("tasks", pqcTaskIds);
        parameters.put("pools", processPoolIds);
        captureCleanupRows(rows, "mes_pro_process_pool_active_order", "id", "orders", parameters);
        for (String table : List.of("mes_pro_process_pool_active_order_process_snapshot",
                "mes_pqc_inspection_task", "mes_pqc_process_inspection_aggregate_detail",
                "mes_pro_process_pool_report_allocation", "mes_pro_process_pool_report_allocation_adjustment_audit",
                "mes_pro_process_pool_active_order_completion_receipt",
                "mes_pro_process_pool_active_order_completion_backfill",
                "mes_pro_process_pool_active_order_transfer_trace",
                "mes_pro_process_pool_active_order_pick_list_binding")) {
            captureCleanupRows(rows, table, "active_order_id", "orders", parameters);
        }
        captureCleanupRows(rows, "mes_pqc_inspection_piece_detail", "task_id", "tasks", parameters);
        captureCleanupRows(rows, "mes_pro_process_pool_order_process_completion", "work_order_id", "workOrders", parameters);
        captureCleanupRows(rows, "mes_pro_process_pool_work_order_abnormal", "work_order_id", "workOrders", parameters);
        captureCleanupRows(rows, "mes_pro_process_pool_active_order_pick_list_binding_item", "binding_id", "bindings", parameters);
        captureCleanupRows(rows, "mes_pro_feedback", "work_order_id", "workOrders", parameters);
        captureCleanupRows(rows, "mes_pro_feedback_import_record", "feedback_id", "feedbacks", parameters);
        captureCleanupRows(rows, "mes_pro_process_pool_fifo_allocation_line", "target_work_order_id", "workOrders", parameters);
        captureCleanupRows(rows, "mes_pro_process_pool", "id", "pools", parameters);
        rows.put("mes_pro_feedback_material", selectCleanupAuditRows("mes_pro_feedback_material",
                cleanupScopePredicate(parameters, Map.of("active_order_id", "orders", "feedback_id", "feedbacks")), parameters));
        rows.put("mes_pro_process_pool_active_order_version_upgrade_request", selectCleanupAuditRows(
                "mes_pro_process_pool_active_order_version_upgrade_request",
                cleanupScopePredicate(parameters, Map.of("source_active_order_id", "orders",
                        "target_active_order_id", "orders", "source_work_order_id", "workOrders")), parameters));
        var surplusPools = selectCleanupAuditRows("mes_pro_feedback_surplus_pool",
                cleanupScopePredicate(parameters, Map.of("source_feedback_id", "feedbacks",
                        "source_import_record_id", "imports")), parameters);
        rows.put("mes_pro_feedback_surplus_pool", surplusPools);
        parameters.put("surplusPools", surplusPools.stream().map(row -> row.get("id")).toList());
        rows.put("mes_pro_feedback_surplus_allocation", selectCleanupAuditRows("mes_pro_feedback_surplus_allocation",
                cleanupScopePredicate(parameters, Map.of("pool_id", "surplusPools",
                        "import_record_id", "imports")), parameters));
        return rows;
    }

    private void captureCleanupRows(Map<String, List<Map<String, Object>>> rows, String table,
                                    String column, String parameter, Map<String, Object> parameters) {
        rows.put(table, selectCleanupAuditRows(table,
                cleanupScopePredicate(parameters, Map.of(column, parameter)), parameters));
    }

    private String cleanupScopePredicate(Map<String, Object> parameters, Map<String, String> fields) {
        return fields.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .filter(entry -> !((Collection<?>) parameters.get(entry.getValue())).isEmpty())
                .map(entry -> entry.getKey() + " IN (:" + entry.getValue() + ")")
                .collect(Collectors.joining(" OR "));
    }

    private List<Map<String, Object>> selectCleanupAuditRows(String table, String predicate,
                                                            Map<String, Object> parameters) {
        // No IDs means an empty physical deletion scope, never an unrestricted tenant query.
        if (predicate.isEmpty()) {
            return List.of();
        }
        return new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(dataSource)
                .queryForList("SELECT * FROM " + table + " WHERE tenant_id = :tenantId AND ("
                        + predicate + ") ORDER BY id FOR UPDATE", parameters);
    }

    private Map<String, List<Map<String, Object>>> rereadDataCleanupRows(
            Long tenantId, Map<String, List<Map<String, Object>>> beforeRows) {
        Map<String, List<Map<String, Object>>> rows = new LinkedHashMap<>();
        beforeRows.forEach((table, before) -> {
            List<Object> ids = before.stream().map(row -> row.get("id")).toList();
            rows.put(table, selectCleanupAuditRows(table, ids.isEmpty() ? "" : "id IN (:ids)",
                    Map.of("tenantId", tenantId, "ids", ids)));
        });
        return rows;
    }

    private String dataCleanupAuditJson(Long tenantId, List<Long> orderIds, List<Long> workOrderIds,
                                        Map<String, List<Map<String, Object>>> rows) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("tenantId", tenantId);
        state.put("softRemoveActiveOrderIds", orderIds);
        state.put("workOrderIds", workOrderIds);
        state.put("tables", rows);
        return JsonUtils.toJsonString(state);
    }

    private void appendDataCleanupGxpAudit(Long leaderUserId, Long tenantId,
                                           List<MesProcessPoolActiveOrderDO> historyOrders,
                                           String beforeJson, String afterJson) {
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "TENANT", String.valueOf(tenantId), null, null));
        links.add(new GxpAuditRelation("ACTOR", "SYSTEM_USER", String.valueOf(leaderUserId), null, null));
        for (MesProcessPoolActiveOrderDO order : historyOrders) {
            links.add(new GxpAuditRelation("AFFECTED", "ACTIVE_ORDER", String.valueOf(order.getId()), null, null));
        }
        gxpAuditService.append(GxpAuditCommand.builder()
                .operationId("mes.active-order.data-cleanup")
                .subjectId("MES_RUNTIME_CLEANUP:" + tenantId)
                // This collection has no persisted aggregate revision. Child versions are in the states.
                .subjectVersion("UNVERSIONED")
                .reason("生产组长清理已确认范围内的运行数据")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder().state("PRESENT").canonicalJson(beforeJson).build())
                .afterState(GxpAuditStateEnvelope.builder().state("PRESENT").canonicalJson(afterJson).build())
                .idempotencyKey("CLEANUP:" + DigestUtil.sha256Hex(tenantId + ":" + leaderUserId + ":" + beforeJson))
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.processpool.team."
                        + "MesTeamLeaderActiveOrderServiceImpl#executeDataCleanup")
                .links(links)
                .build());
    }

    private String activeOrderReorderAuditJson(MesProcessPoolActiveOrderDO target,
                                               MesProcessPoolActiveOrderDO adjacent) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("target", JSONObject.parseObject(activeOrderAuditJson(target)));
        state.put("adjacent", JSONObject.parseObject(activeOrderAuditJson(adjacent)));
        return JsonUtils.toJsonString(state);
    }

    private boolean hasHistoricalChildEvidence(List<Long> activeOrderIds, List<Long> workOrderIds) {
        Long tenantId = currentTenantId();
        if (!activeOrderIds.isEmpty()) {
            List<Long> taskIds = dataCleanupMapper.selectHistoricalPqcTaskIdsForUpdate(tenantId, activeOrderIds);
            if (!taskIds.isEmpty()
                    && !dataCleanupMapper.selectHistoricalPqcPieceIdsForUpdate(tenantId, taskIds).isEmpty()) {
                return true;
            }
            if (!dataCleanupMapper.selectHistoricalPqcAggregateIdsForUpdate(tenantId, activeOrderIds).isEmpty()) {
                return true;
            }
        }
        return !workOrderIds.isEmpty()
                && !dataCleanupMapper.selectHistoricalCompletionIdsForUpdate(tenantId, workOrderIds).isEmpty();
    }

    private Long currentTenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0) {
            throw new IllegalStateException("生产组长数据清理缺少当前租户");
        }
        return tenantId;
    }

    private void requireCleanupContext(Long leaderUserId) {
        if (leaderUserId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "dataCleanup.leaderUserId");
        }
        currentTenantId();
    }

    private List<Long> resolveReleaseTransactionIds(
            Long tenantId,
            List<Long> batchIds,
            List<MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplications) {
        Set<Long> ids = new LinkedHashSet<>();
        if (batchIds != null && !batchIds.isEmpty()) {
            ids.addAll(dataCleanupMapper.selectReleaseTransactionIds(tenantId, batchIds));
        }
        if (releaseApplications != null) {
            releaseApplications.stream()
                    .map(MesProcessPoolActiveOrderReleaseApplicationDO::getReleaseTransactionId)
                    .filter(Objects::nonNull)
                    .forEach(ids::add);
        }
        return ids.stream().filter(Objects::nonNull).sorted().toList();
    }

    private List<Long> resolveCleanupEventIds() {
        return dataCleanupMapper.selectAllCleanupEventIds(currentTenantId()).stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    private List<Long> resolveCleanupBatchExecutionIds() {
        return dataCleanupMapper.selectAllBatchExecutionIds(currentTenantId()).stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    private List<Long> resolveCleanupProcessPoolIds() {
        return dataCleanupMapper.selectAllProcessPoolIds(currentTenantId()).stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    private List<Long> resolveCleanupRouteProcessIds(Long leaderUserId) {
        List<Long> activeOrderIds = selectCleanupOrdersWithRelated(leaderUserId, false, true).stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Set<Long> routeProcessIds = new LinkedHashSet<>();
        if (!activeOrderIds.isEmpty()) {
            processSnapshotMapper.selectListByActiveOrderIds(activeOrderIds).stream()
                    .map(MesProcessPoolActiveOrderProcessSnapshotDO::getRouteProcessId)
                    .filter(Objects::nonNull)
                    .forEach(routeProcessIds::add);
        }
        routeStartAuthorizationService.listAuthorizedRouteProcesses(leaderUserId).stream()
                .map(MesProRouteProcessDO::getId)
                .filter(Objects::nonNull)
                .forEach(routeProcessIds::add);
        return routeProcessIds.stream().sorted().toList();
    }

    private List<Long> resolveCleanupWorkOrderIds(List<MesProcessPoolActiveOrderDO> historyOrders,
                                                  List<Long> eventWorkOrderIds) {
        return java.util.stream.Stream.concat(
                        historyOrders.stream()
                                .map(MesProcessPoolActiveOrderDO::getWorkOrderId),
                        eventWorkOrderIds == null ? java.util.stream.Stream.empty() : eventWorkOrderIds.stream())
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }

    private List<MesProcessPoolActiveOrderDO> selectCleanupOrders(Long leaderUserId, boolean forUpdate) {
        return selectCleanupOrders(leaderUserId, forUpdate, false);
    }

    private List<MesProcessPoolActiveOrderDO> selectCleanupOrders(Long leaderUserId, boolean forUpdate,
                                                                  boolean includeRemoved) {
        LambdaQueryWrapperX<MesProcessPoolActiveOrderDO> query = new LambdaQueryWrapperX<>();
        requireCleanupContext(leaderUserId);
        query.eq(MesProcessPoolActiveOrderDO::getTenantId, currentTenantId());
        if (!includeRemoved) {
            query.eq(MesProcessPoolActiveOrderDO::getActiveStatus, STATUS_ACTIVE);
        }
        query.orderByAsc(MesProcessPoolActiveOrderDO::getId);
        if (forUpdate) {
            query.last("FOR UPDATE");
        }
        return activeOrderMapper.selectList(query);
    }

    private List<MesProcessPoolActiveOrderDO> selectCleanupOrdersWithRelated(Long leaderUserId, boolean forUpdate,
                                                                             boolean includeRemoved) {
        List<MesProcessPoolActiveOrderDO> ownedOrders = selectCleanupOrders(leaderUserId, forUpdate, includeRemoved);
        List<Long> ownedOrderIds = ownedOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<Long> workOrderIds = ownedOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (workOrderIds.isEmpty()) {
            return ownedOrders;
        }
        List<MesProcessPoolActiveOrderDO> relatedOrders = dataCleanupMapper
                .selectRelatedCleanupOrders(currentTenantId(), leaderUserId, workOrderIds, ownedOrderIds,
                        includeRemoved, forUpdate);
        if (relatedOrders == null || relatedOrders.isEmpty()) {
            return ownedOrders;
        }
        return java.util.stream.Stream.concat(ownedOrders.stream(), relatedOrders.stream())
                .filter(order -> order.getId() != null)
                .collect(Collectors.toMap(MesProcessPoolActiveOrderDO::getId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new))
                .values()
                .stream()
                .sorted(Comparator.comparing(MesProcessPoolActiveOrderDO::getId))
                .toList();
    }

    private static void deleteIfPresent(Collection<?> ids, Runnable action) {
        if (ids != null && !ids.isEmpty()) {
            action.run();
        }
    }

    private static void deleteIfAnyPresent(Collection<?> first, Collection<?> second, Runnable action) {
        if ((first != null && !first.isEmpty()) || (second != null && !second.isEmpty())) {
            action.run();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_MOVE")
    public void moveActiveOrder(MesTeamLeaderActiveOrderMoveReqBO reqBO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("leaderUserId", reqBO == null ? null : reqBO.getLeaderUserId());
        MesWorkflowDiagnostics.reference("activeOrderId", reqBO == null ? null : reqBO.getActiveOrderId());

        if (reqBO == null || reqBO.getLeaderUserId() == null || reqBO.getActiveOrderId() == null
                || (!"UP".equals(reqBO.getDirection()) && !"DOWN".equals(reqBO.getDirection()))) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "moveActiveOrder");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        List<MesProcessPoolActiveOrderDO> activeOrders =
                activeOrderMapper.selectActiveListByLeaderForUpdate(reqBO.getLeaderUserId());
        int targetIndex = -1;
        for (int index = 0; index < activeOrders.size(); index++) {
            if (Objects.equals(activeOrders.get(index).getId(), reqBO.getActiveOrderId())) {
                targetIndex = index;
                break;
            }
        }
        if (targetIndex < 0) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, reqBO.getActiveOrderId());
        }
        int adjacentIndex = "UP".equals(reqBO.getDirection()) ? targetIndex - 1 : targetIndex + 1;
        if (adjacentIndex < 0 || adjacentIndex >= activeOrders.size()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID,
                    "UP".equals(reqBO.getDirection()) ? "当前订单已经位于首位" : "当前订单已经位于末位");
        }
        MesProcessPoolActiveOrderDO target = activeOrders.get(targetIndex);
        MesProcessPoolActiveOrderDO adjacent = activeOrders.get(adjacentIndex);
        if (target.getSortOrder() == null || adjacent.getSortOrder() == null
                || Objects.equals(target.getSortOrder(), adjacent.getSortOrder())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID, "活跃订单排序值缺失或重复");
        }
        if (target.getVersion() == null || adjacent.getVersion() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrder.version");
        }
        String beforeReorderJson = activeOrderReorderAuditJson(target, adjacent);
        Integer beforeTargetVersion = target.getVersion();
        int updated = activeOrderMapper.swapActiveOrderSortOrders(reqBO.getLeaderUserId(),
                target.getId(), target.getSortOrder(), adjacent.getId(), adjacent.getSortOrder());
        if (updated != 2) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID, "排序已被并发修改，请刷新后重试");
        }
        String beforeSnapshot = "targetId=" + target.getId() + ",targetSortOrder=" + target.getSortOrder()
                + ",adjacentId=" + adjacent.getId() + ",adjacentSortOrder=" + adjacent.getSortOrder();
        String afterSnapshot = "targetId=" + target.getId() + ",targetSortOrder=" + adjacent.getSortOrder()
                + ",adjacentId=" + adjacent.getId() + ",adjacentSortOrder=" + target.getSortOrder();
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, reqBO.getLeaderUserId(), "MOVE_ACTIVE_ORDER",
                "ACTIVE_ORDER", target.getId(), beforeSnapshot, afterSnapshot);
        MesProcessPoolActiveOrderDO persistedTarget = activeOrderMapper.selectByIdForUpdate(target.getId());
        MesProcessPoolActiveOrderDO persistedAdjacent = activeOrderMapper.selectByIdForUpdate(adjacent.getId());
        if (persistedTarget == null || persistedAdjacent == null
                || !Objects.equals(persistedTarget.getSortOrder(), adjacent.getSortOrder())
                || !Objects.equals(persistedAdjacent.getSortOrder(), target.getSortOrder())
                || !Objects.equals(persistedTarget.getVersion(), beforeTargetVersion + 1)
                || !Objects.equals(persistedAdjacent.getVersion(), adjacent.getVersion() + 1)) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID, "排序写入后状态不一致");
        }
        gxpAuditService.append(GxpAuditCommand.builder()
                .operationId("mes.active-order.reorder")
                .subjectId("MES_ACTIVE_ORDER:" + target.getId())
                .subjectVersion(String.valueOf(persistedTarget.getVersion()))
                .reason("生产组长调整活跃订单生产优先顺序").reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder().state("PRESENT")
                        .objectVersion(String.valueOf(beforeTargetVersion)).canonicalJson(beforeReorderJson).build())
                .afterState(GxpAuditStateEnvelope.builder().state("PRESENT")
                        .objectVersion(String.valueOf(persistedTarget.getVersion()))
                        .canonicalJson(activeOrderReorderAuditJson(persistedTarget, persistedAdjacent)).build())
                .idempotencyKey("ACTIVE_ORDER:" + target.getId() + ":REORDER:" + persistedTarget.getVersion())
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.processpool.team."
                        + "MesTeamLeaderActiveOrderServiceImpl#moveActiveOrder")
                .links(List.of(
                        new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER", String.valueOf(target.getId()),
                                String.valueOf(persistedTarget.getVersion()), null),
                        new GxpAuditRelation("AFFECTED", "ACTIVE_ORDER", String.valueOf(adjacent.getId()),
                                String.valueOf(persistedAdjacent.getVersion()), null),
                        new GxpAuditRelation("ACTOR", "SYSTEM_USER", String.valueOf(reqBO.getLeaderUserId()), null, null)))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("ACTIVE_ORDER_CLOSE")
    public void closeForRelease(Long activeOrderId, Integer expectedVersion,
                                Long releaseDecisionId, Long actorUserId,
                                String parentSignatureRecordId) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", activeOrderId);
        MesWorkflowDiagnostics.reference("expectedVersion", expectedVersion);

        if (activeOrderId == null || expectedVersion == null || releaseDecisionId == null || actorUserId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "closeActiveOrderForRelease");
        }
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || !STATUS_ACTIVE.equals(activeOrder.getActiveStatus())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS, activeOrderId);
        }
        if (!Objects.equals(expectedVersion, activeOrder.getVersion())) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_VERSION_CONFLICT,
                    activeOrderId, expectedVersion, activeOrder.getVersion());
        }
        String beforeSnapshot = JsonUtils.toJsonString(activeOrder);
        LocalDateTime releasedAt = LocalDateTime.now();
        if (activeOrderMapper.closeForRelease(activeOrderId, expectedVersion,
                releaseDecisionId, actorUserId, releasedAt) != 1) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_RELEASE_VERSION_CONFLICT,
                    activeOrderId, expectedVersion, activeOrder.getVersion());
        }
        MesProcessPoolActiveOrderDO persistedAfter = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (persistedAfter == null) {
            throw new IllegalStateException("Released active order disappeared: " + activeOrderId);
        }
        String afterSnapshot = JsonUtils.toJsonString(persistedAfter);
        TeamMaintenanceAuditSupport.insertAudit(auditMapper, actorUserId, "CLOSE_ACTIVE_ORDER_BY_RELEASE",
                "ACTIVE_ORDER", activeOrderId, beforeSnapshot, afterSnapshot);
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                String.valueOf(activeOrderId), String.valueOf(expectedVersion + 1), null));
        links.add(new GxpAuditRelation("SOURCE", "RELEASE_DECISION",
                String.valueOf(releaseDecisionId), null, null));
        if (StrUtil.isNotBlank(parentSignatureRecordId)) {
            links.add(new GxpAuditRelation("SIGNATURE", "SIGNATURE", parentSignatureRecordId, null, null));
        }
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId("mes.active-order.close-by-release")
                .subjectId("ACTIVE_ORDER:" + activeOrderId)
                .subjectVersion(String.valueOf(expectedVersion + 1))
                .reason("上市放行成功后关闭活跃订单")
                .reasonCode("MES_ACTIVE_ORDER_CLOSE_BY_RELEASE")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("ACTIVE")
                        .objectVersion(String.valueOf(expectedVersion))
                        .canonicalJson(beforeSnapshot)
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("CLOSED")
                        .objectVersion(String.valueOf(expectedVersion + 1))
                        .canonicalJson(afterSnapshot)
                        .build())
                .idempotencyKey("ACTIVE_ORDER_CLOSE_BY_RELEASE:" + activeOrderId + ":" + releaseDecisionId)
                .requestId("MES-ACTIVE-ORDER-CLOSE-BY-RELEASE:" + activeOrderId + ":" + releaseDecisionId)
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.processpool.team."
                        + "MesTeamLeaderActiveOrderServiceImpl#closeForRelease")
                .signatureRecordId(parentSignatureRecordId)
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_RELEASE_DECISION",
                        String.valueOf(releaseDecisionId), null, null, "MARKET_RELEASE")))
                .build());
    }

    private MesProcessPoolActiveOrderDO selectExistingActiveOrder(Long workOrderId, Long routeId,
                                                                  Long routeVersionId) {
        return activeOrderMapper.selectActiveByWorkOrderRouteVersion(workOrderId, routeId, routeVersionId);
    }

    private MesTeamLeaderActiveOrderAddResult resolveActiveOrderHistory(
            MesTeamLeaderActiveOrderAddReqBO reqBO,
            MesProcessPoolActiveOrderPickListBindingDO pickList, MesProWorkOrderDO workOrder) {
        List<MesProcessPoolActiveOrderDO> history = activeOrderMapper
                .selectHistoryByWorkOrderIdForUpdate(reqBO.getWorkOrderId());
        if (history != null) {
            history = history.stream().filter(MesTeamLeaderActiveOrderServiceImpl::isRecoverableHistory).toList();
        }
        if (history == null || history.isEmpty()) {
            return null;
        }
        for (MesProcessPoolActiveOrderDO order : history) {
            if ("CLOSED".equals(order.getActiveStatus())) {
                throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                        .PRO_PROCESS_POOL_ACTIVE_ORDER_CLOSED_ADMISSION_FORBIDDEN, order.getId());
            }
        }
        if (history.size() > 1) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_HISTORY_AMBIGUOUS, reqBO.getWorkOrderId(),
                    history.stream().map(MesProcessPoolActiveOrderDO::getId).toList());
        }
        MesProcessPoolActiveOrderDO historicalOrder = history.get(0);
        routeStartAuthorizationService.assertCanJoinRoute(reqBO.getLeaderUserId(), historicalOrder.getRouteId());
        if (STATUS_ACTIVE.equals(historicalOrder.getActiveStatus())) {
            return addResult(historicalOrder.getId(), ACTION_REUSE, reqBO.getWorkOrderId(), pickList);
        }
        if (STATUS_REMOVED.equals(historicalOrder.getActiveStatus())) {
            requireUnreleasedWorkOrderForAdmission(workOrder);
            requireMigrationReplannedForAdmission(workOrder.getId());
            return reactivateRemovedActiveOrder(reqBO, historicalOrder, pickList, workOrder);
        }
        throw new IllegalStateException("Unexpected active order history status: "
                + historicalOrder.getActiveStatus() + ", activeOrderId=" + historicalOrder.getId());
    }

    private static boolean isRecoverableHistory(MesProcessPoolActiveOrderDO order) {
        return !"VERSION_UPGRADED".equals(order.getBusinessStatus())
                && !"REWORKED".equals(order.getBusinessStatus());
    }

    private static boolean isReleasedWorkOrder(MesProWorkOrderDO workOrder) {
        return workOrder.getReleaseDecisionId() != null || workOrder.getReleasedAt() != null;
    }

    private void requireUnreleasedWorkOrderForAdmission(MesProWorkOrderDO workOrder) {
        if (isReleasedWorkOrder(workOrder)) throw invalidParamException(RELEASED_ADMISSION_REASON);
    }

    private void requireCurrentAdmissionVersion(MesProWorkOrderDO workOrder, ActiveOrderRouteSource source) {
        if (!source.routeVersionId().equals(routeProductMapper.lockAdmissionVersion(
                workOrder.getId(), workOrder.getProductId(), source.routeId(), source.routeVersionId()))) {
            throw invalidParamException("产品工艺绑定或版本已变化，请刷新后重新加入活跃订单");
        }
    }

    private void requireMigrationReplannedForAdmission(Long workOrderId) {
        if (!routeProductMapper.selectPendingMigrationReplanIds(List.of(workOrderId), true).isEmpty()) {
            throw invalidParamException(MIGRATION_REPLAN_REASON);
        }
    }

    private MesTeamLeaderActiveOrderAddResult reactivateRemovedActiveOrder(
            MesTeamLeaderActiveOrderAddReqBO reqBO,
            MesProcessPoolActiveOrderDO removed,
            MesProcessPoolActiveOrderPickListBindingDO pickList, MesProWorkOrderDO workOrder) {
        nonconformanceReviewService.ensureWorkOrderNotFrozen(removed.getWorkOrderId(), "活跃订单重新加入");
        requireNoCompletionEvidence(removed.getId());
        MesTeamLeaderActiveOrderRebuildPreview recoveryPreview = buildRebuildPreview(removed);
        requireNoReleaseApplication(recoveryPreview);
        requireNoRebuildEvidence(recoveryPreview);
        ActiveOrderRebuildSnapshotSource snapshotSource = resolveActiveOrderSnapshotSource(workOrder);
        if (routeMapper.selectByIdForUpdate(snapshotSource.routeSource().routeId()) == null) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_ROUTE_NOT_EXISTS);
        }
        if (!Objects.equals(removed.getRouteId(), snapshotSource.routeSource().routeId())) {
            routeStartAuthorizationService.assertCanJoinRoute(reqBO.getLeaderUserId(), snapshotSource.routeSource().routeId());
        }
        requireCurrentAdmissionVersion(workOrder, snapshotSource.routeSource());
        LocalDateTime rejoinedAt = LocalDateTime.now();
        Long sortOrder = nextSortOrderForLeader(reqBO.getLeaderUserId());
        int updated = activeOrderMapper.reactivateRemovedActiveOrder(removed.getId(), reqBO.getLeaderUserId(),
                removed.getVersion(), rejoinedAt, sortOrder);
        if (updated > 0) {
            MesProcessPoolActiveOrderDO reactivated = MesProcessPoolActiveOrderDO.builder()
                    .id(removed.getId())
                    .leaderUserId(reqBO.getLeaderUserId())
                    .workOrderId(removed.getWorkOrderId())
                    .routeId(removed.getRouteId())
                    .routeVersionId(removed.getRouteVersionId())
                    .dccProjectCodeId(removed.getDccProjectCodeId())
                    .qaRegulationId(removed.getQaRegulationId())
                    .qaRegulationVersionId(removed.getQaRegulationVersionId())
                    .erpFixedQuantitySnapshot(removed.getErpFixedQuantitySnapshot())
                    .activeStatus(STATUS_ACTIVE)
                    .businessStatus(STATUS_ACTIVE)
                    .joinedAt(rejoinedAt)
                    .sortOrder(sortOrder)
                    .releaseDecisionId(removed.getReleaseDecisionId())
                    .releasedBy(removed.getReleasedBy())
                    .releasedAt(removed.getReleasedAt())
                    .simulated(removed.getSimulated())
                    .simulationStage(removed.getSimulationStage())
                    .simulationRunId(removed.getSimulationRunId())
                    .version(removed.getVersion() == null ? null : removed.getVersion() + 1)
                    .build();
            rebuildRecoveredActiveOrder(reactivated, snapshotSource, reqBO.getMaterialSelections());
            if (!Boolean.TRUE.equals(reactivated.getSimulated())) {
                handoffService.productionReady(reactivated.getId(), reqBO.getLeaderUserId());
            }
            TeamMaintenanceAuditSupport.insertAudit(auditMapper, reqBO.getLeaderUserId(), "REACTIVATE_ACTIVE_ORDER",
                    "ACTIVE_ORDER", removed.getId(), removed.toString(),
                    reactivated + ", latestQaRegulationVersionId=" + snapshotSource.qaSource().version().getId());
            appendActiveOrderGxpAudit("mes.active-order.restore",
                    "cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderServiceImpl#addActiveOrder",
                    "生产组长恢复已移除活跃订单", removed, reactivated, "RESTORE");
            return addResult(removed.getId(), ACTION_RECOVER, reqBO.getWorkOrderId(), pickList);
        }
        MesProcessPoolActiveOrderDO concurrentlyAdded = selectExistingActiveOrder(removed.getWorkOrderId(),
                removed.getRouteId(), removed.getRouteVersionId());
        if (concurrentlyAdded != null) {
            return addResult(concurrentlyAdded.getId(), ACTION_REUSE, reqBO.getWorkOrderId(), null);
        }
        throw new IllegalStateException("Failed to reactivate removed active order: " + removed.getId());
    }

    private void appendActiveOrderGxpAudit(String operationId, String sourceLocator, String reason,
                                           MesProcessPoolActiveOrderDO before,
                                           MesProcessPoolActiveOrderDO after, String transition) {
        String subjectVersion = String.valueOf(after.getVersion());
        gxpAuditService.append(GxpAuditCommand.builder()
                .operationId(operationId)
                .subjectId("MES_ACTIVE_ORDER:" + after.getId())
                .subjectVersion(subjectVersion)
                .reason(reason)
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state(before == null ? "ABSENT" : "PRESENT")
                        .objectVersion(before == null ? null : String.valueOf(before.getVersion()))
                        .canonicalJson(before == null ? "null" : activeOrderAuditJson(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("PRESENT")
                        .objectVersion(subjectVersion)
                        .canonicalJson(activeOrderAuditJson(after))
                        .build())
                .idempotencyKey("ACTIVE_ORDER:" + after.getId() + ":" + transition + ":" + subjectVersion)
                .sourceType("SERVICE_METHOD")
                .sourceLocator(sourceLocator)
                .links(List.of(
                        new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                                String.valueOf(after.getId()), subjectVersion, null),
                        new GxpAuditRelation("SOURCE", "WORK_ORDER",
                                String.valueOf(after.getWorkOrderId()), null, null),
                        new GxpAuditRelation("SOURCE", "ROUTE_VERSION",
                                String.valueOf(after.getRouteVersionId()), null, null)))
                .build());
    }

    private void appendActiveOrderMaintenanceGxpAudit(String operationId, String sourceLocator,
                                                      Long actorUserId, MesProcessPoolActiveOrderDO activeOrder,
                                                      Integer beforeVersion, String beforeJson, String afterJson,
                                                      String transition) {
        appendActiveOrderMaintenanceGxpAudit(operationId, sourceLocator, actorUserId, activeOrder,
                beforeVersion, beforeJson, afterJson, transition, null);
    }

    private void appendActiveOrderMaintenanceGxpAudit(String operationId, String sourceLocator,
                                                      Long actorUserId, MesProcessPoolActiveOrderDO activeOrder,
                                                      Integer beforeVersion, String beforeJson, String afterJson,
                                                      String transition, String userReason) {
        if (beforeVersion == null || activeOrder.getVersion() == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrder.version");
        }
        int nextVersion = activeOrder.getVersion();
        gxpAuditService.append(GxpAuditCommand.builder()
                .operationId(operationId)
                .subjectId("MES_ACTIVE_ORDER:" + activeOrder.getId())
                .subjectVersion(String.valueOf(nextVersion))
                .reason(switch (transition) {
                    case "UPDATE" -> userReason;
                    case "REMOVE" -> "生产组长移除活跃订单";
                    case "OUTPUT_RULES" -> "生产组长按已发布的任一完成规则重算在制订单";
                    case "REBUILD" -> "生产组长重建活跃订单运行快照";
                    default -> throw new IllegalArgumentException("未知活跃订单操作：" + transition);
                })
                .reasonSource("UPDATE".equals(transition) ? "USER" : "SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state("PRESENT")
                        .objectVersion(beforeVersion == null ? null : String.valueOf(beforeVersion))
                        .canonicalJson(beforeJson)
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state("PRESENT")
                        .objectVersion(String.valueOf(nextVersion))
                        .canonicalJson(afterJson)
                        .build())
                .idempotencyKey("ACTIVE_ORDER:" + activeOrder.getId() + ":" + transition + ":" + nextVersion)
                .sourceType("SERVICE_METHOD")
                .sourceLocator(sourceLocator)
                .links(List.of(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                        String.valueOf(activeOrder.getId()), String.valueOf(nextVersion), null),
                        new GxpAuditRelation("ACTOR", "SYSTEM_USER", String.valueOf(actorUserId), null, null),
                        new GxpAuditRelation("SOURCE", "WORK_ORDER",
                                String.valueOf(activeOrder.getWorkOrderId()), null, null)))
                .build());
    }

    private String activeOrderMaintenanceSnapshot(MesProcessPoolActiveOrderDO activeOrder) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("activeOrder", JSONObject.parseObject(activeOrderAuditJson(activeOrder)));
        snapshot.put("processSnapshots", processSnapshotMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId()));
        List<MesPqcInspectionTaskDO> tasks = pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(activeOrder.getId());
        snapshot.put("pqcTasks", tasks);
        List<MesProcessPoolReportAllocationDO> allocations = reportAllocationMapper
                .selectAllListByActiveOrderIdForUpdate(activeOrder.getId());
        snapshot.put("allocations", allocations);
        snapshot.put("completionRecords", orderProcessCompletionMapper
                .selectListByWorkOrderIdsForUpdate(List.of(activeOrder.getWorkOrderId())));
        snapshot.put("pqcAggregateDetails", pqcAggregateDetailMapper.selectListByActiveOrderId(activeOrder.getId()));
        snapshot.put("events", resolveActiveOrderRuntimeEventIds(allocations, tasks).stream().sorted()
                .map(processPoolEventMapper::selectByIdForUpdate).toList());
        return JsonUtils.toJsonString(snapshot);
    }

    private String activeOrderAuditJson(MesProcessPoolActiveOrderDO activeOrder) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", activeOrder.getId());
        payload.put("leaderUserId", activeOrder.getLeaderUserId());
        payload.put("workOrderId", activeOrder.getWorkOrderId());
        payload.put("routeId", activeOrder.getRouteId());
        payload.put("routeVersionId", activeOrder.getRouteVersionId());
        payload.put("dccProjectCodeId", activeOrder.getDccProjectCodeId());
        payload.put("qaRegulationId", activeOrder.getQaRegulationId());
        payload.put("qaRegulationVersionId", activeOrder.getQaRegulationVersionId());
        payload.put("erpFixedQuantitySnapshot", activeOrder.getErpFixedQuantitySnapshot());
        payload.put("activeStatus", activeOrder.getActiveStatus());
        payload.put("businessStatus", activeOrder.getBusinessStatus());
        payload.put("joinedAt", activeOrder.getJoinedAt());
        payload.put("sortOrder", activeOrder.getSortOrder());
        payload.put("removedAt", activeOrder.getRemovedAt());
        payload.put("releaseDecisionId", activeOrder.getReleaseDecisionId());
        payload.put("releasedBy", activeOrder.getReleasedBy());
        payload.put("releasedAt", activeOrder.getReleasedAt());
        payload.put("simulated", activeOrder.getSimulated());
        payload.put("simulationStage", activeOrder.getSimulationStage());
        payload.put("simulationRunId", activeOrder.getSimulationRunId());
        payload.put("version", activeOrder.getVersion());
        return JsonUtils.toJsonString(payload);
    }

    private ActiveOrderRebuildSnapshotSource rebuildRecoveredActiveOrder(
            MesProcessPoolActiveOrderDO activeOrder, ActiveOrderRebuildSnapshotSource snapshotSource,
            Map<String, Long> selections) {
        cleanupActiveOrderRuntimeHistory(activeOrder,
                MesTeamLeaderActiveOrderRebuildPreview.builder()
                        .activeOrderId(activeOrder.getId())
                        .build());
        refreshActiveOrderSnapshot(activeOrder, snapshotSource);
        insertProcessSnapshots(buildProcessSnapshots(activeOrder, snapshotSource.erpFixedQuantity(),
                snapshotSource.routeSource().routeProcesses(), snapshotSource.productSpecification(), selections));
        List<PlannedPqcTask> pqcTaskPlan = preparePqcTaskPlan(activeOrder, snapshotSource.qaSource());
        freezePqcQaSourceSnapshot(activeOrder, snapshotSource.qaSource());
        if (!Boolean.TRUE.equals(activeOrder.getSimulated())) {
            insertInitialPqcInspectionTasks(activeOrder, pqcTaskPlan);
        }
        return snapshotSource;
    }

    private static MesTeamLeaderActiveOrderAddResult addResult(Long activeOrderId, String action,
                                                                Long workOrderId,
                                                                MesProcessPoolActiveOrderPickListBindingDO binding) {
        return MesTeamLeaderActiveOrderAddResult.builder()
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .action(action)
                .pickListBindingId(binding == null ? null : binding.getId())
                .pickListId(binding == null ? null : binding.getPickListId())
                .sourceSnapshotHash(binding == null ? null : binding.getSourceSnapshotHash())
                .bindingVersion(binding == null ? null : binding.getBindingVersion())
                .build();
    }

    private Long nextSortOrderForLeader(Long leaderUserId) {
        MesProcessPoolActiveOrderDO first = activeOrderMapper.selectFirstByLeaderForUpdate(leaderUserId);
        if (first == null) {
            return 1L;
        }
        if (first.getSortOrder() == null || first.getSortOrder() == Long.MIN_VALUE) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_MOVE_INVALID, "无法分配新的活跃订单排序值");
        }
        // 列表按排序值升序展示，新加入或恢复的订单放在当前首位之前。
        return first.getSortOrder() - 1L;
    }

    @Override
    public List<MesTeamLeaderActiveOrderRow> listActiveOrders(Long leaderUserId) {
        if (leaderUserId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrderList");
        }
        return projectActiveOrders((packagingAccess.isPackagingLeader(leaderUserId) ? activeOrderMapper.selectActiveListByLeader(leaderUserId, true) : activeOrderMapper.selectActiveListByLeader(leaderUserId)));
    }

    @Override
    public List<MesTeamLeaderActiveOrderRow> projectActiveOrders(List<MesProcessPoolActiveOrderDO> activeOrders) {
        if (activeOrders.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> routeIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getRouteId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesProRouteDO> routesById = routeMapper.selectBatchIds(routeIds).stream()
                .filter(route -> route.getId() != null)
                .collect(Collectors.toMap(MesProRouteDO::getId, Function.identity(), (left, right) -> left));

        List<Long> routeVersionIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getRouteVersionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesProRouteVersionDO> routeVersionsById = routeVersionMapper.selectBatchIds(routeVersionIds).stream()
                .filter(routeVersion -> routeVersion.getId() != null)
                .collect(Collectors.toMap(MesProRouteVersionDO::getId, Function.identity(),
                        (left, right) -> left));
        List<MesProcessPoolActiveOrderDO> originalActiveOrders = List.copyOf(activeOrders);
        Map<Long, ServiceException> readErrors = new LinkedHashMap<>();
        Map<Long, String> routeNamesByActiveOrderId = new LinkedHashMap<>();
        List<MesProcessPoolActiveOrderDO> readableActiveOrders = new ArrayList<>();
        for (MesProcessPoolActiveOrderDO activeOrder : activeOrders) {
            if (activeOrder.getId() == null) {
                throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "activeOrderId");
            }
            try {
                routeNamesByActiveOrderId.put(activeOrder.getId(),
                        requireFormalRouteName(activeOrder, routesById, routeVersionsById));
                requireFormalRouteVersion(activeOrder, routeVersionsById);
                readableActiveOrders.add(activeOrder);
            } catch (ServiceException ex) {
                if (!isKnownActiveOrderReadError(ex)) {
                    throw ex;
                }
                recordActiveOrderReadError(activeOrder, "route", ex, readErrors);
            }
        }
        activeOrders = readableActiveOrders;
        Map<Long, MesProWorkOrderDO> workOrdersById = loadActiveOrderWorkOrders(originalActiveOrders);
        activeOrders = retainActiveOrdersWithWorkOrders(activeOrders, workOrdersById, readErrors);
        Map<Long, MesMdItemDO> productsById = loadActiveOrderProducts(workOrdersById.values());
        activeOrders = retainActiveOrdersWithProducts(activeOrders, workOrdersById, productsById, readErrors);
        List<Long> workOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .distinct()
                .toList();
        Map<Long, MesProcessPoolWorkOrderAbnormalDO> openAbnormalByWorkOrderId =
                abnormalStateService.findLatestOpenByWorkOrderIds(workOrderIds);
        Map<Long, ActiveOrderProgress> progressByActiveOrderId = activeOrders.isEmpty() ? Map.of()
                : loadActiveOrderProgress(activeOrders, routeVersionsById, readErrors);
        activeOrders = activeOrders.stream()
                .filter(activeOrder -> !readErrors.containsKey(activeOrder.getId()))
                .toList();
        Map<Long, MesProcessPoolActiveOrderReleaseApplicationDO> latestReleaseApplicationByActiveOrderId =
                loadLatestReleaseApplications(activeOrders);
        Map<Long, Stage1GeneratedDetailTarget> latestStage1GeneratedBySourceActiveOrderId =
                resolveLatestStage1GeneratedDetailTargets(activeOrders, workOrdersById);
        List<MesTeamLeaderActiveOrderRow> rows = originalActiveOrders.stream()
                .map(activeOrder -> readErrors.containsKey(activeOrder.getId())
                        ? toBlockedActiveOrderRow(activeOrder, workOrdersById, productsById,
                                readErrors.get(activeOrder.getId()), progressByActiveOrderId.get(activeOrder.getId()))
                        : toActiveOrderRow(activeOrder, routeVersionsById,
                        routeNamesByActiveOrderId,
                        workOrdersById, productsById, progressByActiveOrderId, openAbnormalByWorkOrderId,
                        latestReleaseApplicationByActiveOrderId, latestStage1GeneratedBySourceActiveOrderId))
                .toList();
        ncrResponsibilityReader.populate(rows);
        return rows;
    }

    @Override
    public PageResult<MesTeamLeaderActiveOrderRow> pageVoidedActiveOrders(
            Long leaderUserId, MesTeamLeaderVoidedActiveOrderPageReqVO reqVO) {
        if (leaderUserId == null) {
            throw exception(PRO_PROCESS_POOL_EVENT_CONTEXT_REQUIRED, "voidedActiveOrderPage");
        }
        List<MesProcessPoolActiveOrderDO> voidedOrders =
                activeOrderMapper.selectVoidedVersionUpgradedListByLeader(leaderUserId);
        if (voidedOrders.isEmpty()) {
            return new PageResult<>(List.of(), 0L);
        }
        Map<Long, MesProWorkOrderDO> workOrdersById = loadActiveOrderWorkOrders(voidedOrders);
        Map<Long, MesMdItemDO> productsById = loadActiveOrderProducts(workOrdersById.values());
        Map<Long, MesProRouteDO> routesById = loadRoutesById(voidedOrders);
        Map<Long, MesProRouteVersionDO> routeVersionsById = loadRouteVersionsById(voidedOrders);
        Map<Long, String> readBlockReasonsByActiveOrderId =
                loadVoidedActiveOrderReadBlockReasons(voidedOrders);
        List<MesTeamLeaderActiveOrderRow> filteredRows = voidedOrders.stream()
                .map(activeOrder -> toVoidedActiveOrderRow(
                        activeOrder, workOrdersById, productsById, routesById, routeVersionsById,
                        readBlockReasonsByActiveOrderId.get(activeOrder.getId())))
                .filter(row -> matchesVoidedActiveOrderFilter(row, reqVO))
                .toList();
        int pageNo = reqVO == null || reqVO.getPageNo() == null ? 1 : Math.max(reqVO.getPageNo(), 1);
        int pageSize = reqVO == null || reqVO.getPageSize() == null ? 10 : Math.max(reqVO.getPageSize(), 1);
        int fromIndex = Math.min((pageNo - 1) * pageSize, filteredRows.size());
        int toIndex = Math.min(fromIndex + pageSize, filteredRows.size());
        return new PageResult<>(filteredRows.subList(fromIndex, toIndex), (long) filteredRows.size());
    }

    private Map<Long, String> loadVoidedActiveOrderReadBlockReasons(
            List<MesProcessPoolActiveOrderDO> activeOrders) {
        List<Long> activeOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, List<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotsByActiveOrderId =
                processSnapshotMapper.selectListByActiveOrderIds(activeOrderIds).stream()
                        .filter(snapshot -> snapshot.getActiveOrderId() != null)
                        .collect(Collectors.groupingBy(MesProcessPoolActiveOrderProcessSnapshotDO::getActiveOrderId));
        String reason = "活跃订单缺少当前工序生产系数和目标数量快照";
        return activeOrders.stream()
                .filter(activeOrder -> !hasCompleteVoidedActiveOrderSnapshots(
                        activeOrder, snapshotsByActiveOrderId.get(activeOrder.getId())))
                .collect(Collectors.toMap(MesProcessPoolActiveOrderDO::getId,
                        activeOrder -> reason + "：" + activeOrder.getId(),
                        (left, right) -> left, LinkedHashMap::new));
    }

    private static boolean hasCompleteVoidedActiveOrderSnapshots(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        if (activeOrder == null || snapshots == null || snapshots.isEmpty()) {
            return false;
        }
        return snapshots.stream().allMatch(snapshot ->
                snapshot != null
                        && Objects.equals(activeOrder.getWorkOrderId(), snapshot.getWorkOrderId())
                        && Objects.equals(activeOrder.getRouteId(), snapshot.getRouteId())
                        && Objects.equals(activeOrder.getRouteVersionId(), snapshot.getRouteVersionId())
                        && snapshot.getRouteProcessId() != null
                        && snapshot.getProcessId() != null
                        && snapshot.getProductionQuantityFactorSnapshot() != null
                        && snapshot.getProductionQuantityFactorSnapshot().compareTo(BigDecimal.ZERO) > 0
                        && snapshot.getPlannedQuantitySnapshot() != null
                        && snapshot.getPlannedQuantitySnapshot().compareTo(BigDecimal.ZERO) > 0
                        && snapshot.getProcessNameSnapshot() != null
                        && !snapshot.getProcessNameSnapshot().isBlank());
    }

    private Map<Long, MesProRouteDO> loadRoutesById(List<MesProcessPoolActiveOrderDO> activeOrders) {
        List<Long> routeIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getRouteId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (routeIds.isEmpty()) {
            return Map.of();
        }
        return routeMapper.selectBatchIds(routeIds).stream()
                .filter(route -> route.getId() != null)
                .collect(Collectors.toMap(MesProRouteDO::getId, Function.identity(), (left, right) -> left));
    }

    private Map<Long, MesProRouteVersionDO> loadRouteVersionsById(List<MesProcessPoolActiveOrderDO> activeOrders) {
        List<Long> routeVersionIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getRouteVersionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (routeVersionIds.isEmpty()) {
            return Map.of();
        }
        return routeVersionMapper.selectBatchIds(routeVersionIds).stream()
                .filter(routeVersion -> routeVersion.getId() != null)
                .collect(Collectors.toMap(MesProRouteVersionDO::getId, Function.identity(),
                        (left, right) -> left));
    }

    private MesTeamLeaderActiveOrderRow toVoidedActiveOrderRow(
            MesProcessPoolActiveOrderDO activeOrder,
            Map<Long, MesProWorkOrderDO> workOrdersById,
            Map<Long, MesMdItemDO> productsById,
            Map<Long, MesProRouteDO> routesById,
            Map<Long, MesProRouteVersionDO> routeVersionsById,
            String readBlockReason) {
        MesProWorkOrderDO workOrder = workOrdersById.get(activeOrder.getWorkOrderId());
        MesMdItemDO product = workOrder == null ? null : productsById.get(workOrder.getProductId());
        MesProRouteDO route = routesById.get(activeOrder.getRouteId());
        MesProRouteVersionDO routeVersion = routeVersionsById.get(activeOrder.getRouteVersionId());
        return new MesTeamLeaderActiveOrderRow()
                .setId(activeOrder.getId())
                .setLeaderUserId(activeOrder.getLeaderUserId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setWorkOrderCode(workOrder == null ? null : workOrder.getCode())
                .setTemporaryFrozen(workOrder == null ? null : workOrder.getTemporaryFrozen())
                .setProductId(workOrder == null ? null : workOrder.getProductId())
                .setProductName(product == null ? null : product.getName())
                .setProductCode(product == null ? null : product.getCode())
                .setBatchCode(workOrder == null ? null : workOrder.getBatchCode())
                .setQuantity(workOrder == null ? null : workOrder.getQuantity())
                .setRouteId(activeOrder.getRouteId())
                .setRouteName(route == null ? null : route.getName())
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setRouteVersionNo(routeVersion == null ? null : routeVersion.getVersionNo())
                .setErpFixedQuantitySnapshot(activeOrder.getErpFixedQuantitySnapshot())
                .setProductionProgressPercent(BigDecimal.ZERO)
                .setInspectionProgressPercent(BigDecimal.ZERO)
                .setActiveStatus(activeOrder.getActiveStatus())
                .setBusinessStatus(activeOrder.getBusinessStatus())
                .setJoinedAt(activeOrder.getJoinedAt())
                .setRemovedAt(activeOrder.getRemovedAt())
                .setVersion(activeOrder.getVersion())
                .setAbnormal(false)
                .setSimulated(activeOrder.getSimulated())
                .setSimulationStage(activeOrder.getSimulationStage())
                .setSimulationRunId(activeOrder.getSimulationRunId())
                .setReadBlocked(readBlockReason != null)
                .setReadBlockReason(readBlockReason)
                .setAbnormal(readBlockReason != null)
                .setAbnormalReason(readBlockReason);
    }

    private static boolean matchesVoidedActiveOrderFilter(
            MesTeamLeaderActiveOrderRow row, MesTeamLeaderVoidedActiveOrderPageReqVO reqVO) {
        if (reqVO == null) {
            return true;
        }
        return containsIgnoreCase(row.getWorkOrderCode(), reqVO.getWorkOrderCode())
                && containsIgnoreCase(row.getProductName(), reqVO.getProductName())
                && containsIgnoreCase(row.getBatchCode(), reqVO.getBatchCode());
    }

    private static boolean containsIgnoreCase(String value, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return true;
        }
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword.trim().toLowerCase(Locale.ROOT));
    }

    private Map<Long, Stage1GeneratedDetailTarget> resolveLatestStage1GeneratedDetailTargets(
            List<MesProcessPoolActiveOrderDO> activeOrders,
            Map<Long, MesProWorkOrderDO> workOrdersById) {
        Map<Long, Stage1GeneratedDetailTarget> targets = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderDO activeOrder : activeOrders) {
            if (activeOrder == null || activeOrder.getId() == null
                    || !Boolean.TRUE.equals(activeOrder.getSimulated())
                    || !Objects.equals(SIMULATION_STAGE_STAGE1, activeOrder.getSimulationStage())) {
                continue;
            }
            MesProWorkOrderDO workOrder = workOrdersById.get(activeOrder.getWorkOrderId());
            Long sourceActiveOrderId = sourceActiveOrderIdFromStage1Marker(
                    workOrder == null ? null : workOrder.getRemark(), activeOrder.getLeaderUserId());
            if (sourceActiveOrderId == null || Objects.equals(sourceActiveOrderId, activeOrder.getId())) {
                continue;
            }
            Stage1GeneratedDetailTarget candidate = new Stage1GeneratedDetailTarget(
                    activeOrder.getId(),
                    workOrder == null ? null : workOrder.getCode(),
                    activeOrder.getJoinedAt());
            Stage1GeneratedDetailTarget existing = targets.get(sourceActiveOrderId);
            if (existing == null || isLaterStage1GeneratedTarget(candidate, existing)) {
                targets.put(sourceActiveOrderId, candidate);
            }
        }
        return targets;
    }

    private static boolean isLaterStage1GeneratedTarget(Stage1GeneratedDetailTarget candidate,
                                                        Stage1GeneratedDetailTarget existing) {
        LocalDateTime candidateJoinedAt = candidate.joinedAt();
        LocalDateTime existingJoinedAt = existing.joinedAt();
        if (candidateJoinedAt != null && existingJoinedAt != null
                && !Objects.equals(candidateJoinedAt, existingJoinedAt)) {
            return candidateJoinedAt.isAfter(existingJoinedAt);
        }
        if (candidateJoinedAt != null && existingJoinedAt == null) {
            return true;
        }
        if (candidateJoinedAt == null && existingJoinedAt != null) {
            return false;
        }
        return candidate.activeOrderId() != null && existing.activeOrderId() != null
                && candidate.activeOrderId() > existing.activeOrderId();
    }

    public static Long sourceActiveOrderIdFromStage1Marker(String value, Long actorUserId) {
        String actorToken = "][actorUserId=" + actorUserId + "]";
        String sourcePrefix = "[sourceActiveOrderId=";
        if (value == null || !value.startsWith(STAGE1_MARKER + "[simulationRunId=")
                || !value.contains(actorToken) || !value.endsWith("]")) {
            return null;
        }
        int sourceStart = value.indexOf(sourcePrefix, value.indexOf(actorToken));
        if (sourceStart < 0) {
            return null;
        }
        int valueStart = sourceStart + sourcePrefix.length();
        int valueEnd = value.indexOf(']', valueStart);
        if (valueEnd <= valueStart) {
            return null;
        }
        String rawSourceActiveOrderId = value.substring(valueStart, valueEnd);
        if (!rawSourceActiveOrderId.matches("\\d+")) {
            return null;
        }
        return Long.valueOf(rawSourceActiveOrderId);
    }

    private Map<Long, MesProcessPoolActiveOrderReleaseApplicationDO> loadLatestReleaseApplications(
            List<MesProcessPoolActiveOrderDO> activeOrders) {
        List<Long> activeOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesProcessPoolActiveOrderReleaseApplicationDO> latestByActiveOrderId = new LinkedHashMap<>();
        Set<Long> reworkClosedActiveOrderIds = new LinkedHashSet<>();
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                releaseApplicationMapper.selectLatestByActiveOrderIds(activeOrderIds);
        List<Long> applicationIds = applications.stream()
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Set<Long> reworkClosedApplicationIds = applicationIds.isEmpty()
                ? Collections.emptySet()
                : new LinkedHashSet<>(Objects.requireNonNull(
                releaseApplicationMapper.selectReworkClosedApplicationIds(applicationIds),
                "release application rework facts query returned null"));
        for (MesProcessPoolActiveOrderReleaseApplicationDO application : applications) {
            if (application.getActiveOrderId() == null
                    || latestByActiveOrderId.containsKey(application.getActiveOrderId())
                    || reworkClosedActiveOrderIds.contains(application.getActiveOrderId())) {
                continue;
            }
            if (isReworkClosedReleaseApplication(application)
                    || reworkClosedApplicationIds.contains(application.getId())) {
                reworkClosedActiveOrderIds.add(application.getActiveOrderId());
                continue;
            }
            if (!reworkClosedActiveOrderIds.contains(application.getActiveOrderId())) {
                latestByActiveOrderId.putIfAbsent(application.getActiveOrderId(), application);
            }
        }
        return latestByActiveOrderId;
    }

    private static boolean isReworkClosedReleaseApplication(MesProcessPoolActiveOrderReleaseApplicationDO application) {
        return application != null
                && NONCONFORMANCE_REWORK.equals(application.getApplicationStatus());
    }

    private String requireFormalRouteName(MesProcessPoolActiveOrderDO activeOrder,
                                          Map<Long, MesProRouteDO> routesById,
                                          Map<Long, MesProRouteVersionDO> routeVersionsById) {
        MesProRouteDO route = routesById.get(activeOrder.getRouteId());
        if (route != null && route.getName() != null && !route.getName().isBlank()) {
            return route.getName();
        }
        MesProRouteVersionDO routeVersion = routeVersionsById.get(activeOrder.getRouteVersionId());
        if (routeVersion == null) {
            throw exception(PRO_ROUTE_NOT_EXISTS);
        }
        if (!Objects.equals(activeOrder.getRouteId(), routeVersion.getRouteId())) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, activeOrder.getRouteVersionId());
        }
        JSONObject snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        if (snapshot == null || !Objects.equals(activeOrder.getRouteId(), snapshot.getLong("routeId"))
                || snapshot.getString("routeName") == null
                || snapshot.getString("routeName").isBlank()) {
            throw exception(PRO_ROUTE_NOT_EXISTS);
        }
        return snapshot.getString("routeName");
    }

    private void requireFormalRouteVersion(MesProcessPoolActiveOrderDO activeOrder,
                                           Map<Long, MesProRouteVersionDO> routeVersionsById) {
        MesProRouteVersionDO routeVersion = routeVersionsById.get(activeOrder.getRouteVersionId());
        if (routeVersion == null
                || !Objects.equals(activeOrder.getRouteId(), routeVersion.getRouteId())
                || routeVersion.getVersionNo() == null
                || routeVersion.getVersionNo().isBlank()) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS, activeOrder.getRouteVersionId());
        }
    }

    private static boolean isKnownActiveOrderReadError(ServiceException ex) {
        return Objects.equals(ex.getCode(), PRO_PQC_QA_SOURCE_SNAPSHOT_REQUIRED.getCode())
                || Objects.equals(ex.getCode(), PRO_PQC_SAMPLING_EVIDENCE_REQUIRED.getCode())
                || Objects.equals(ex.getCode(), PRO_PQC_QA_SOURCE_SNAPSHOT_INVALID.getCode())
                || Objects.equals(ex.getCode(), PRO_ROUTE_NOT_EXISTS.getCode())
                || Objects.equals(ex.getCode(), PRO_ROUTE_VERSION_NOT_EXISTS.getCode())
                || Objects.equals(ex.getCode(), PRO_WORK_ORDER_NOT_EXISTS.getCode())
                || Objects.equals(ex.getCode(), MD_ITEM_NOT_EXISTS.getCode())
                || Objects.equals(ex.getCode(), PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED.getCode())
                || Objects.equals(ex.getCode(), cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                        .PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING.getCode());
    }

    private void recordActiveOrderReadError(MesProcessPoolActiveOrderDO activeOrder, String stage,
                                           ServiceException ex, Map<Long, ServiceException> readErrors) {
        readErrors.putIfAbsent(activeOrder.getId(), ex);
        LOGGER.warn("Blocked active order read: activeOrderId={}, stage={}, code={}, message={}",
                activeOrder.getId(), stage, ex.getCode(), ex.getMessage());
    }

    private MesTeamLeaderActiveOrderRow toBlockedActiveOrderRow(MesProcessPoolActiveOrderDO activeOrder,
                                                               Map<Long, MesProWorkOrderDO> workOrders,
                                                               Map<Long, MesMdItemDO> products,
                                                               ServiceException error,
                                                               ActiveOrderProgress progress) {
        MesProWorkOrderDO workOrder = workOrders.get(activeOrder.getWorkOrderId());
        MesMdItemDO product = workOrder == null ? null : products.get(workOrder.getProductId());
        return new MesTeamLeaderActiveOrderRow()
                .setId(activeOrder.getId()).setLeaderUserId(activeOrder.getLeaderUserId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setWorkOrderCode(workOrder == null ? null : workOrder.getCode())
                .setTemporaryFrozen(workOrder == null ? null : workOrder.getTemporaryFrozen())
                .setProductId(workOrder == null ? null : workOrder.getProductId())
                .setProductCode(product == null ? null : product.getCode())
                .setProductName(product == null ? null : product.getName())
                .setBatchCode(workOrder == null ? null : workOrder.getBatchCode())
                .setQuantity(workOrder == null ? null : workOrder.getQuantity())
                .setRouteId(activeOrder.getRouteId()).setRouteVersionId(activeOrder.getRouteVersionId())
                .setErpFixedQuantitySnapshot(activeOrder.getErpFixedQuantitySnapshot())
                .setReportedProductionProgressPercent(progress == null ? null : progress.reportedProductionProgressPercent())
                .setProductionProgressPercent(progress == null ? null : progress.productionProgressPercent())
                .setInspectionProgressPercent(progress == null ? null : progress.inspectionProgressPercent())
                .setActiveStatus(activeOrder.getActiveStatus()).setBusinessStatus(activeOrder.getBusinessStatus())
                .setVersion(activeOrder.getVersion()).setJoinedAt(activeOrder.getJoinedAt())
                .setRemovedAt(activeOrder.getRemovedAt()).setSimulated(activeOrder.getSimulated())
                .setSimulationStage(activeOrder.getSimulationStage()).setSimulationRunId(activeOrder.getSimulationRunId())
                .setAbnormal(true).setAbnormalReason(error.getMessage())
                .setReadBlocked(true).setReadBlockReason(error.getMessage());
    }

    private List<MesProcessPoolActiveOrderDO> retainActiveOrdersWithWorkOrders(
            List<MesProcessPoolActiveOrderDO> activeOrders,
            Map<Long, MesProWorkOrderDO> workOrdersById, Map<Long, ServiceException> readErrors) {
        return activeOrders.stream()
                .filter(activeOrder -> {
                    boolean readable = activeOrder.getWorkOrderId() != null
                            && workOrdersById.containsKey(activeOrder.getWorkOrderId());
                    if (!readable) {
                        recordActiveOrderReadError(activeOrder, "workOrder",
                                exception(PRO_WORK_ORDER_NOT_EXISTS), readErrors);
                    }
                    return readable;
                })
                .toList();
    }

    private List<MesProcessPoolActiveOrderDO> retainActiveOrdersWithProducts(
            List<MesProcessPoolActiveOrderDO> activeOrders,
            Map<Long, MesProWorkOrderDO> workOrdersById,
            Map<Long, MesMdItemDO> productsById, Map<Long, ServiceException> readErrors) {
        return activeOrders.stream()
                .filter(activeOrder -> {
                    MesProWorkOrderDO workOrder = workOrdersById.get(activeOrder.getWorkOrderId());
                    boolean readable = workOrder != null && workOrder.getProductId() != null
                            && productsById.containsKey(workOrder.getProductId());
                    if (!readable) {
                        recordActiveOrderReadError(activeOrder, "product",
                                exception(MD_ITEM_NOT_EXISTS), readErrors);
                    }
                    return readable;
                })
                .toList();
    }

    private Map<Long, MesProWorkOrderDO> loadActiveOrderWorkOrders(
            List<MesProcessPoolActiveOrderDO> activeOrders) {
        List<Long> workOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesProWorkOrderDO> workOrdersById = workOrderIds.isEmpty()
                ? Collections.emptyMap()
                : workOrderMapper.selectBatchIds(workOrderIds).stream()
                .filter(workOrder -> workOrder.getId() != null)
                .collect(Collectors.toMap(MesProWorkOrderDO::getId, Function.identity(), (left, right) -> left));
        return workOrdersById;
    }

    private Map<Long, MesMdItemDO> loadActiveOrderProducts(Collection<MesProWorkOrderDO> workOrders) {
        List<Long> productIds = workOrders.stream()
                .map(MesProWorkOrderDO::getProductId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesMdItemDO> productsById = productIds.isEmpty()
                ? Collections.emptyMap()
                : itemMapper.selectBatchIds(productIds).stream()
                .filter(item -> item.getId() != null)
                .collect(Collectors.toMap(MesMdItemDO::getId, Function.identity(), (left, right) -> left));
        return productsById;
    }

    private Map<Long, ActiveOrderProgress> loadActiveOrderProgress(
            List<MesProcessPoolActiveOrderDO> activeOrders,
            Map<Long, MesProRouteVersionDO> routeVersionsById,
            Map<Long, ServiceException> readErrors) {
        List<Long> activeOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, List<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotsByActiveOrderId =
                processSnapshotMapper.selectListByActiveOrderIds(activeOrderIds).stream()
                        .filter(snapshot -> snapshot.getActiveOrderId() != null)
                        .collect(Collectors.groupingBy(MesProcessPoolActiveOrderProcessSnapshotDO::getActiveOrderId,
                                LinkedHashMap::new, Collectors.toList()));
        List<MesProcessPoolReportAllocationDO> reportAllocations =
                reportAllocationMapper.selectListByActiveOrderIds(activeOrderIds);
        List<Long> reviewIds = reportAllocations.stream().map(MesProcessPoolReportAllocationDO::getReviewId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, List<MesProcessPoolReportAllocationDO>> approvedByOrder =
                MesOutputMaterialProgressCalculator.approvedAllocations(reportAllocations,
                        reviewIds.isEmpty() ? List.of() : submissionReviewMapper.selectBatchIds(reviewIds)).stream()
                        .collect(Collectors.groupingBy(MesProcessPoolReportAllocationDO::getActiveOrderId));
        Map<Long, List<MesProcessPoolReportAllocationDO>> allocationsByActiveOrderId = reportAllocations.stream()
                .filter(allocation -> allocation.getActiveOrderId() != null)
                .collect(Collectors.groupingBy(MesProcessPoolReportAllocationDO::getActiveOrderId,
                        LinkedHashMap::new, Collectors.toList()));
        reportAllocations.stream()
                .filter(allocation -> allocation.getActiveOrderId() != null
                        && allocation.getRouteProcessId() != null
                        && allocation.getProcessId() != null)
                .forEach(this::requireAllocationQuantity);
        Map<Long, List<MesPqcInspectionTaskDO>> pqcTasksByActiveOrderId =
                pqcInspectionTaskMapper.selectInitialListByActiveOrderIds(activeOrderIds).stream()
                        .filter(task -> !"CANCELLED".equals(task.getTaskStatus()))
                        .filter(task -> task.getActiveOrderId() != null)
                        .collect(Collectors.groupingBy(MesPqcInspectionTaskDO::getActiveOrderId,
                                LinkedHashMap::new, Collectors.toList()));
        List<Long> sourceEventIds = reportAllocations.stream()
                .filter(allocation -> allocation.getAllocatedQuantity() != null && allocation.getAllocatedQuantity().signum() > 0)
                .map(MesProcessPoolReportAllocationDO::getEventId).filter(Objects::nonNull).distinct().toList();
        Map<Long, MesProProcessPoolEventDO> productionEventsById = (sourceEventIds.isEmpty()
                ? List.<MesProProcessPoolEventDO>of() : processPoolEventMapper.selectBatchIds(sourceEventIds)).stream()
                .collect(Collectors.toMap(MesProProcessPoolEventDO::getId, Function.identity()));
        List<Long> workOrderIds = activeOrders.stream().map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, List<MesProcessPoolOrderProcessCompletionDO>> completionsByWorkOrderId =
                (workOrderIds.isEmpty() ? List.<MesProcessPoolOrderProcessCompletionDO>of()
                        : orderProcessCompletionMapper.selectListByWorkOrderIds(workOrderIds)).stream()
                        .filter(completion -> completion.getWorkOrderId() != null)
                        .collect(Collectors.groupingBy(MesProcessPoolOrderProcessCompletionDO::getWorkOrderId,
                                LinkedHashMap::new, Collectors.toList()));
        Map<Long, ActiveOrderProgress> progressByActiveOrderId = new LinkedHashMap<>();
        activeOrders.forEach(activeOrder -> {
            try {
                List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots =
                        snapshotsByActiveOrderId.getOrDefault(activeOrder.getId(), List.of());
                List<MesProcessPoolReportAllocationDO> allocations =
                        allocationsByActiveOrderId.getOrDefault(activeOrder.getId(), List.of());
                ProductionProgress production = calculateActiveOrderProductionProgress(activeOrder,
                        routeVersionsById.get(activeOrder.getRouteVersionId()), snapshots, allocations,
                        approvedByOrder.getOrDefault(activeOrder.getId(), List.of()), productionEventsById);
                List<MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity> processRemainingQuantities =
                        resolveProcessRemainingQuantities(activeOrder, snapshots, production.reportedQuantities(),
                                production.events(), allocations);
                int quantityConflictProcessCount = (int) processRemainingQuantities.stream()
                        .filter(item -> Boolean.TRUE.equals(item.getQuantityConflict()))
                        .count();
                BigDecimal overageQuantity = processRemainingQuantities.stream()
                        .map(MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity::getOverageQuantity)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                List<MesPqcInspectionTaskDO> pqcTasks = pqcTasksByActiveOrderId.getOrDefault(activeOrder.getId(),
                        List.of());
                List<MesProcessPoolOrderProcessCompletionDO> completions = completionsByWorkOrderId
                        .getOrDefault(activeOrder.getWorkOrderId(), List.of());
                progressByActiveOrderId.put(activeOrder.getId(), new ActiveOrderProgress(
                        production.reportedPercent(), production.approvedPercent(),
                        calculateInspectionProgressPercent(pqcTasks, pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, pqcTasks).size(),
                                concessionProgressResolver.completedTaskIds(activeOrder, pqcTasks)),
                        hasFormalProductionReview(activeOrder, snapshots, completions),
                        processRemainingQuantities,
                        quantityConflictProcessCount > 0,
                        quantityConflictProcessCount,
                        overageQuantity,
                        production.events().stream().anyMatch(event -> hasAbnormalProductionParameters(activeOrder.getId(), event))));
            } catch (ServiceException ex) {
                if (!isKnownActiveOrderReadError(ex)) {
                    throw ex;
                }
                recordActiveOrderReadError(activeOrder, "progress", ex, readErrors);
                ActiveOrderProgressPercentages percentages = loadAvailableActiveOrderProgressPercentages(
                        activeOrder, routeVersionsById, snapshotsByActiveOrderId, allocationsByActiveOrderId,
                        approvedByOrder, productionEventsById, pqcTasksByActiveOrderId, readErrors);
                progressByActiveOrderId.put(activeOrder.getId(), new ActiveOrderProgress(
                        percentages.reportedProductionProgressPercent(), percentages.productionProgressPercent(),
                        percentages.inspectionProgressPercent(),
                        false, List.of(), false, 0, BigDecimal.ZERO, false));
            }
        });
        return progressByActiveOrderId;
    }


    /** Keep production and inspection percentages independent when one source is invalid. */
    private ActiveOrderProgressPercentages loadAvailableActiveOrderProgressPercentages(
            MesProcessPoolActiveOrderDO activeOrder,
            Map<Long, MesProRouteVersionDO> routeVersionsById,
            Map<Long, List<MesProcessPoolActiveOrderProcessSnapshotDO>> snapshotsByActiveOrderId,
            Map<Long, List<MesProcessPoolReportAllocationDO>> allocationsByActiveOrderId,
            Map<Long, List<MesProcessPoolReportAllocationDO>> approvedByOrder,
            Map<Long, MesProProcessPoolEventDO> productionEventsById,
            Map<Long, List<MesPqcInspectionTaskDO>> pqcTasksByActiveOrderId,
            Map<Long, ServiceException> readErrors) {
        BigDecimal reportedProductionProgressPercent = null;
        BigDecimal productionProgressPercent = null;
        try {
            ProductionProgress production = calculateActiveOrderProductionProgress(activeOrder,
                    routeVersionsById.get(activeOrder.getRouteVersionId()),
                    snapshotsByActiveOrderId.getOrDefault(activeOrder.getId(), List.of()),
                    allocationsByActiveOrderId.getOrDefault(activeOrder.getId(), List.of()),
                    approvedByOrder.getOrDefault(activeOrder.getId(), List.of()), productionEventsById);
            reportedProductionProgressPercent = production.reportedPercent();
            productionProgressPercent = production.approvedPercent();
        } catch (ServiceException ex) {
            if (!isKnownActiveOrderReadError(ex)) throw ex;
            recordActiveOrderReadError(activeOrder, "productionProgress", ex, readErrors);
        }

        BigDecimal inspectionProgressPercent = null;
        try {
            inspectionProgressPercent = calculateActiveOrderInspectionProgressPercent(activeOrder,
                    pqcTasksByActiveOrderId);
        } catch (ServiceException ex) {
            if (!isKnownActiveOrderReadError(ex)) throw ex;
            recordActiveOrderReadError(activeOrder, "inspectionProgress", ex, readErrors);
        }
        return new ActiveOrderProgressPercentages(reportedProductionProgressPercent, productionProgressPercent,
                inspectionProgressPercent);
    }

    private static ProductionProgress calculateActiveOrderProductionProgress(
            MesProcessPoolActiveOrderDO activeOrder, MesProRouteVersionDO routeVersion,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolReportAllocationDO> allocations,
            List<MesProcessPoolReportAllocationDO> approvedAllocations,
            Map<Long, MesProProcessPoolEventDO> productionEventsById) {
        List<ProcessIdentity> processIdentities = resolveFormalProgressProcessIdentities(activeOrder,
                routeVersion, snapshots);
        Map<ProcessIdentity, BigDecimal> targetQuantityByProcess = progressTargetQuantities(activeOrder, snapshots);
        List<MesProProcessPoolEventDO> productionEvents = allocations.stream()
                .filter(allocation -> allocation.getAllocatedQuantity().signum() > 0)
                .map(MesProcessPoolReportAllocationDO::getEventId).distinct()
                .map(productionEventsById::get).filter(Objects::nonNull).toList();
        Map<ActiveOrderProcessIdentity, BigDecimal> progressQuantityByProcess =
                resolveConservativeProcessProgressQuantities(activeOrder, snapshots, allocations, productionEvents);
        // 报工与批准共用正式路线、目标和物料折算。只有批准进度参与完工判断。
        BigDecimal reported = calculateProductionProgressPercent(activeOrder, processIdentities,
                targetQuantityByProcess, progressQuantityByProcess);
        BigDecimal approved = approvedAllocations.size() == allocations.size() ? reported
                : calculateProductionProgressPercent(activeOrder, processIdentities, targetQuantityByProcess,
                        resolveConservativeProcessProgressQuantities(activeOrder, snapshots,
                                approvedAllocations, productionEvents));
        return new ProductionProgress(reported, approved, progressQuantityByProcess, productionEvents);
    }

    private BigDecimal calculateActiveOrderInspectionProgressPercent(
            MesProcessPoolActiveOrderDO activeOrder,
            Map<Long, List<MesPqcInspectionTaskDO>> pqcTasksByActiveOrderId) {
        List<MesPqcInspectionTaskDO> pqcTasks = pqcTasksByActiveOrderId
                .getOrDefault(activeOrder.getId(), List.of());
        return calculateInspectionProgressPercent(pqcTasks,
                pqcCoverageService.missingExpectedPqcTaskIdentities(activeOrder, pqcTasks).size(),
                concessionProgressResolver.completedTaskIds(activeOrder, pqcTasks));
    }

    /** 保留旧的内部读取签名，供不需要诊断集合的严格调用和既有测试使用。 */
    private Map<Long, ActiveOrderProgress> loadActiveOrderProgress(
            List<MesProcessPoolActiveOrderDO> activeOrders,
            Map<Long, MesProRouteVersionDO> routeVersionsById) {
        return loadActiveOrderProgress(activeOrders, routeVersionsById, new LinkedHashMap<>());
    }

    /** 与生产明细一致，按已保存的状态和范围识别异常，不修改记录或人工异常状态。 */
    private static boolean hasAbnormalProductionParameters(Long activeOrderId, MesProProcessPoolEventDO event) {
        if (event.getRawPayload() == null || event.getRawPayload().isBlank()) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                    activeOrderId, "PRODUCTION_RAW_PAYLOAD eventId=" + event.getId());
        }
        JSONObject payload = JSON.parseObject(event.getRawPayload());
        if (payload == null) {
            throw exception(PRO_PROCESS_POOL_ACTIVE_ORDER_COMPLETION_SOURCE_MISSING,
                    activeOrderId, "PRODUCTION_RAW_PAYLOAD eventId=" + event.getId());
        }
        if (hasAbnormalParameterReadings(payload.getJSONArray("deviceParameterReadings"))) return true;
        JSONArray materials = payload.getJSONArray("materialDetails");
        if (materials != null) {
            for (int index = 0; index < materials.size(); index++) {
                if (hasAbnormalParameterReadings(materials.getJSONObject(index)
                        .getJSONArray("deviceParameterReadings"))) return true;
            }
        }
        return false;
    }

    private static boolean hasAbnormalParameterReadings(JSONArray readings) {
        if (readings == null) return false;
        for (int index = 0; index < readings.size(); index++) {
            JSONObject reading = readings.getJSONObject(index);
            String status = reading.getString("parameterStatus");
            if (status != null && !status.isBlank() && !"NORMAL".equals(status)) return true;
            BigDecimal lower = reading.getBigDecimal("lowerLimit");
            BigDecimal upper = reading.getBigDecimal("upperLimit");
            // 无数值上下限的文字参数只检查已保存状态，不将文字值转换成数字。
            if (lower == null && upper == null) continue;
            BigDecimal value = reading.getBigDecimal("value");
            if (value == null) continue;
            if ((lower != null && value.compareTo(lower) < 0)
                    || (upper != null && value.compareTo(upper) > 0)) return true;
        }
        return false;
    }

    private static Map<ActiveOrderProcessIdentity, BigDecimal> resolveConservativeProcessProgressQuantities(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            List<MesProcessPoolReportAllocationDO> allocations,
            List<MesProProcessPoolEventDO> productionEvents) {
        Map<ActiveOrderProcessIdentity, BigDecimal> result = new LinkedHashMap<>();
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            ActiveOrderProcessIdentity identity = new ActiveOrderProcessIdentity(activeOrder.getId(),
                    snapshot.getRouteProcessId(), snapshot.getProcessId());
            BigDecimal progressQuantity = MesOutputMaterialProgressCalculator.calculateConservativeProcessProgress(
                    activeOrder, snapshot, productionEvents, allocations);
            result.put(identity, progressQuantity);
        }
        return result;
    }

    private static List<MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity> resolveProcessRemainingQuantities(
            MesProcessPoolActiveOrderDO activeOrder,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
            Map<ActiveOrderProcessIdentity, BigDecimal> progressQuantityByProcess,
            List<MesProProcessPoolEventDO> productionEvents,
            List<MesProcessPoolReportAllocationDO> allocations) {
        return snapshots.stream()
                .map(snapshot -> {
                    BigDecimal plannedQuantity = snapshot.getPlannedQuantitySnapshot();
                    if (plannedQuantity == null || plannedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                        throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
                    }
                    BigDecimal allocatedQuantity = progressQuantityByProcess.getOrDefault(
                            new ActiveOrderProcessIdentity(activeOrder.getId(), snapshot.getRouteProcessId(),
                                    snapshot.getProcessId()),
                            BigDecimal.ZERO);
                    BigDecimal remainingQuantity = MesProductionQuantityRange.of(snapshot).lower().subtract(allocatedQuantity);
                    if (remainingQuantity.compareTo(BigDecimal.ZERO) < 0) {
                        remainingQuantity = BigDecimal.ZERO.setScale(plannedQuantity.scale(), RoundingMode.UNNECESSARY);
                    }
                    BigDecimal maximumQuantity = MesOutputMaterialProgressCalculator.calculateMaximumProcessQuantity(
                            activeOrder, snapshot, productionEvents, allocations);
                    BigDecimal overageQuantity = maximumQuantity.subtract(MesProductionQuantityRange.of(snapshot).upper());
                    if (overageQuantity.compareTo(BigDecimal.ZERO) < 0) {
                        overageQuantity = BigDecimal.ZERO.setScale(plannedQuantity.scale(), RoundingMode.UNNECESSARY);
                    }
                    return new MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity()
                            .setRouteProcessId(snapshot.getRouteProcessId())
                            .setProcessId(snapshot.getProcessId())
                            .setPlannedQuantity(plannedQuantity)
                            .setUpperQuantity(MesProductionQuantityRange.of(snapshot).upper())
                            .setAllocatedQuantity(allocatedQuantity)
                            .setRemainingQuantity(remainingQuantity)
                            .setQuantityConflict(overageQuantity.compareTo(BigDecimal.ZERO) > 0)
                            .setOverageQuantity(overageQuantity);
                })
                .toList();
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
            ProcessIdentity identity = new ProcessIdentity(snapshot.getRouteProcessId(), snapshot.getProcessId());
            BigDecimal plannedQuantity = snapshot.getPlannedQuantitySnapshot();
            if (plannedQuantity == null || plannedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
            targets.put(identity, MesProductionQuantityRange.of(snapshot).lower());
        }
        return targets;
    }

    private static BigDecimal calculateProductionProgressPercent(
            MesProcessPoolActiveOrderDO activeOrder,
            List<ProcessIdentity> processes,
            Map<ProcessIdentity, BigDecimal> targetQuantityByProcess,
            Map<ActiveOrderProcessIdentity, BigDecimal> progressQuantityByProcess) {
        if (processes.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        List<BigDecimal> processRatios = new ArrayList<>();
        for (ProcessIdentity process : processes) {
            BigDecimal targetQuantity = targetQuantityByProcess.get(process);
            if (targetQuantity == null) {
                targetQuantity = activeOrder.getErpFixedQuantitySnapshot();
            }
            if (targetQuantity == null || targetQuantity.signum() <= 0) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
            BigDecimal quantity = progressQuantityByProcess.getOrDefault(new ActiveOrderProcessIdentity(
                    activeOrder.getId(), process.routeProcessId(), process.processId()), BigDecimal.ZERO);
            processRatios.add(MesOutputMaterialProgressCalculator.processCompletionRatio(quantity, targetQuantity));
        }
        return MesOutputMaterialProgressCalculator.productionProgressPercent(processRatios);
    }

    private static List<ProcessIdentity> resolveFormalProgressProcessIdentities(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProRouteVersionDO routeVersion,
            List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        var snapshotProcessIdentities = requireProgressProcessIdentities(activeOrder, snapshots);
        List<ProcessIdentity> routeProcessIdentities = parseRouteSnapshotProcessIdentities(activeOrder,
                routeVersion);
        if (routeProcessIdentities.isEmpty()) {
            return snapshotProcessIdentities;
        }
        Map<ProcessIdentity, ProcessIdentity> executionIds = new LinkedHashMap<>();
        for (var row : snapshots) {
            var published = new ProcessIdentity(row.publishedNodeId(), row.getProcessId());
            if (executionIds.put(published, new ProcessIdentity(row.getRouteProcessId(), row.getProcessId())) != null) {
                throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
            }
        }
        boolean snapshotOutsideFormalRoute = !routeProcessIdentities.containsAll(executionIds.keySet());
        if (snapshotOutsideFormalRoute) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        return routeProcessIdentities.stream().map(id -> executionIds.getOrDefault(id, id)).toList();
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

    private static List<ProcessIdentity> requireProgressProcessIdentities(MesProcessPoolActiveOrderDO activeOrder,
                                                                          List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        if (activeOrder.getId() == null || snapshots.isEmpty()) {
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


    private MesTeamLeaderActiveOrderRow toActiveOrderRow(
            MesProcessPoolActiveOrderDO activeOrder,
            Map<Long, MesProRouteVersionDO> routeVersionsById,
            Map<Long, String> routeNamesByActiveOrderId,
            Map<Long, MesProWorkOrderDO> workOrdersById,
            Map<Long, MesMdItemDO> productsById,
            Map<Long, ActiveOrderProgress> progressByActiveOrderId,
            Map<Long, MesProcessPoolWorkOrderAbnormalDO> openAbnormalByWorkOrderId,
            Map<Long, MesProcessPoolActiveOrderReleaseApplicationDO> releaseApplicationByActiveOrderId,
            Map<Long, Stage1GeneratedDetailTarget> stage1GeneratedTargetBySourceActiveOrderId) {
        MesProRouteVersionDO routeVersion = routeVersionsById.get(activeOrder.getRouteVersionId());
        MesProWorkOrderDO workOrder = workOrdersById.get(activeOrder.getWorkOrderId());
        MesMdItemDO product = productsById.get(workOrder.getProductId());
        ActiveOrderProgress progress = progressByActiveOrderId.get(activeOrder.getId());
        if (progress == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        MesProcessPoolWorkOrderAbnormalDO abnormal = openAbnormalByWorkOrderId.get(activeOrder.getWorkOrderId());
        MesProcessPoolActiveOrderReleaseApplicationDO releaseApplication =
                releaseApplicationByActiveOrderId.get(activeOrder.getId());
        Stage1GeneratedDetailTarget stage1GeneratedTarget =
                stage1GeneratedTargetBySourceActiveOrderId.get(activeOrder.getId());
        return new MesTeamLeaderActiveOrderRow()
                .setId(activeOrder.getId())
                .setLeaderUserId(activeOrder.getLeaderUserId())
                .setWorkOrderId(activeOrder.getWorkOrderId())
                .setWorkOrderCode(workOrder.getCode())
                .setTemporaryFrozen(workOrder.getTemporaryFrozen())
                .setProductId(product.getId())
                .setProductName(product.getName())
                .setProductCode(product.getCode())
                .setBatchCode(workOrder.getBatchCode())
                .setQuantity(workOrder.getQuantity())
                .setRouteId(activeOrder.getRouteId())
                .setRouteName(routeNamesByActiveOrderId.get(activeOrder.getId()))
                .setRouteVersionId(activeOrder.getRouteVersionId())
                .setRouteVersionNo(routeVersion.getVersionNo())
                .setErpFixedQuantitySnapshot(activeOrder.getErpFixedQuantitySnapshot())
                .setProcessRemainingQuantities(progress.processRemainingQuantities())
                .setReportedProductionProgressPercent(progress.reportedProductionProgressPercent())
                .setProductionProgressPercent(progress.productionProgressPercent())
                .setInspectionProgressPercent(progress.inspectionProgressPercent())
                .setFormalProductionReviewComplete(progress.formalProductionReviewComplete())
                .setReleaseApplyBlockReason(StrUtil.isBlank(workOrder.getBatchCode())
                        ? "缺少正式生产批号，请由上游岗位维护后再申请完工"
                        : !progress.formalProductionReviewComplete()
                                && progress.productionProgressPercent().compareTo(BigDecimal.valueOf(100)) >= 0
                                && progress.inspectionProgressPercent().compareTo(BigDecimal.valueOf(100)) >= 0
                        ? "生产复核未完成，请先在报工管理中完成工序复核和数量确认" : null)
                .setActiveStatus(activeOrder.getActiveStatus())
                .setBusinessStatus(activeOrder.getBusinessStatus())
                .setJoinedAt(activeOrder.getJoinedAt())
                .setRemovedAt(activeOrder.getRemovedAt())
                .setVersion(activeOrder.getVersion())
                .setAbnormal(abnormal != null)
                .setAbnormalReason(abnormal == null ? null : abnormal.getAbnormalDescription())
                .setAbnormalReportedAt(abnormal == null ? null : abnormal.getReportedAt())
                .setReleaseApplicationId(releaseApplication == null ? null : releaseApplication.getId())
                .setPqcReleaseWorkTaskId(releaseApplication == null ? null : releaseApplication.getPqcReleaseWorkTaskId())
                .setReleaseApplicationStatus(releaseApplication == null ? null : releaseApplication.getApplicationStatus())
                .setReleaseSourceSnapshotHash(releaseApplication == null ? null : releaseApplication.getSourceSnapshotHash())
                .setReleaseApplicationVersion(releaseApplication == null ? null : releaseApplication.getVersion())
                .setReleaseCorrectionReceivable(releaseApplication != null
                        && cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseCorrectionService.isCorrectable(releaseApplication)
                        && (!"MARKET_RELEASE_REJECTED".equals(releaseApplication.getApplicationStatus())
                            || cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseCorrectionService.isConcessionFor(releaseApplication,
                                correctionReviewMapper.selectLatestBySource("ACTIVE_ORDER", activeOrder.getId())))
                        && (Objects.equals(activeOrder.getLeaderUserId(), releaseApplication.getAppliedBy())
                            || packagingAccess.canAccess(releaseApplication.getAppliedBy(), activeOrder)))
                .setQuantityConflict(progress.hasQuantityConflict())
                .setHasQuantityConflict(progress.hasQuantityConflict())
                .setHasParameterAbnormal(progress.hasParameterAbnormal())
                .setQuantityConflictProcessCount(progress.quantityConflictProcessCount())
                .setOverageQuantity(progress.overageQuantity())
                .setSimulated(activeOrder.getSimulated())
                .setSimulationStage(activeOrder.getSimulationStage())
                .setSimulationRunId(activeOrder.getSimulationRunId())
                .setStage1GeneratedActiveOrderId(
                        stage1GeneratedTarget == null ? null : stage1GeneratedTarget.activeOrderId())
                .setStage1GeneratedWorkOrderCode(
                        stage1GeneratedTarget == null ? null : stage1GeneratedTarget.workOrderCode());
    }

    @Override
    public void checkFixedTestOrderProductionSource(Long routeId, Long routeVersionId) {
        MesProWorkOrderDO workOrder = workOrderMapper.selectOne(
                new LambdaQueryWrapperX<MesProWorkOrderDO>().eq(MesProWorkOrderDO::getCode, FIXED_TEST_WORK_ORDER_CODE));
        if (workOrder == null) {
            throw exception(PRO_WORK_ORDER_NOT_EXISTS, FIXED_TEST_WORK_ORDER_CODE);
        }
        ActiveOrderRouteSource source = requireProductionRouteSourceForAdd(workOrder);
        if (!Objects.equals(source.routeId(), routeId) || !Objects.equals(source.routeVersionId(), routeVersionId)) {
            throw new IllegalStateException("当前查看的路线版本不是固定测试订单重置后使用的正式路线版本");
        }
        BigDecimal quantity = activeOrderQuantitySnapshot(workOrder);
        ActiveOrderQaSource qa = requireLatestQaSource(routeId, workOrder);
        // Plan only: no insert, audit, task creation, locks or reset operations.
        MesProcessPoolActiveOrderDO preview = MesProcessPoolActiveOrderDO.builder()
                .workOrderId(workOrder.getId()).routeId(routeId).routeVersionId(routeVersionId)
                .erpFixedQuantitySnapshot(quantity).build();
        buildProcessSnapshots(preview, quantity, source.routeProcesses(), workOrder.getMaterialSpecification(), Map.of());
        preparePqcTaskPlan(preview, qa);
    }

    private ActiveOrderRouteSource requireProductionRouteSourceForAdd(MesProWorkOrderDO workOrder) {
        CandidateEligibilityContext context = buildRouteSourceContext(List.of(workOrder));
        RouteSourceResolution resolution = resolveProductionRouteSource(workOrder, context);
        if (resolution.failureType() == RouteSourceFailureType.OUTPUT_FACTORS) {
            throw invalidParamException("{}", resolution.ineligibleReason());
        }
        if (resolution.source() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    resolution.ineligibleReason() + "，workOrderId=" + workOrder.getId());
        }
        return resolution.source();
    }

    private ActiveOrderRouteSource resolveVersionUpgradeRouteSource(MesProWorkOrderDO workOrder,
                                                                    Long targetRouteVersionId) {
        if (workOrder == null || workOrder.getProductId() == null || targetRouteVersionId == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    workOrder == null ? null : workOrder.getId());
        }
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(targetRouteVersionId);
        if (routeVersion == null || routeVersion.getRouteId() == null) {
            throw exception(PRO_ROUTE_VERSION_NOT_EXISTS);
        }
        MesProRouteDO route = routeMapper.selectById(routeVersion.getRouteId());
        if (route == null) {
            throw exception(PRO_ROUTE_NOT_EXISTS);
        }
        var pin = routeProductMapper.selectOrderPin(workOrder.getId());
        if (pin != null) {
            pin.requireVersion(workOrder.getProductId(), routeVersion);
        } else if (routeProductMapper.selectByRouteIdAndItemId(routeVersion.getRouteId(), workOrder.getProductId()) == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    "冻结目标工艺路线版本与生产工单产品不匹配，workOrderId=" + workOrder.getId()
                            + "，routeVersionId=" + targetRouteVersionId);
        }
        List<MesProScheduleOrderProcessDO> routeProcesses = toRouteProcessSources(workOrder, routeVersion);
        if (routeProcesses.isEmpty()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED,
                    "冻结目标工艺路线版本缺少正式工序，workOrderId=" + workOrder.getId()
                            + "，routeVersionId=" + targetRouteVersionId);
        }
        return new ActiveOrderRouteSource(routeVersion.getRouteId(), routeVersion.getId(), routeProcesses);
    }

    private List<MesProcessPoolActiveOrderProcessSnapshotDO> buildProcessSnapshots(
            MesProcessPoolActiveOrderDO activeOrder, BigDecimal erpFixedQuantity,
            List<MesProScheduleOrderProcessDO> enabledProcesses, String productSpecification, Map<String, Long> selections) {
        Map<String, Long> pending = selections == null ? new LinkedHashMap<>() : new LinkedHashMap<>(selections);
        List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots = enabledProcesses.stream()
                .map(process -> toProcessSnapshot(activeOrder, process, erpFixedQuantity, productSpecification, pending))
                .toList();
        if (!pending.isEmpty()) throw invalidParamException("物料选择与当前工艺版本不符，请重新选择订单和物料");
        InputReplacements.freezeConflicts(snapshots, itemMapper::selectListByIds);
        return snapshots;
    }

    private void insertProcessSnapshots(List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots) {
        MesWorkflowDiagnostics.stage("FREEZE_PROCESS_SNAPSHOTS");
        if (!Boolean.TRUE.equals(processSnapshotMapper.insertBatch(snapshots))) {
            throw new IllegalStateException("Failed to insert active order process snapshots");
        }
    }

    private ActiveOrderQaSource requireLatestQaSource(Long routeId, MesProWorkOrderDO workOrder) {
        Long contextId = workOrder == null ? null : workOrder.getId();
        MesRouteDccProjectBindingDO binding = routeDccProjectBindingMapper.selectCurrentByRouteId(routeId);
        if (binding == null || binding.getDccProjectCodeId() == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "工艺路线缺少 DCC 项目代码绑定，routeId=" + routeId + "，contextId=" + contextId);
        }
        DccProjectCodeDO project = dccProjectCodeMapper.selectById(binding.getDccProjectCodeId());
        if (project == null || !DccProjectCodeStatusConstants.ENABLE.equals(project.getStatus())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "DCC 项目代码不存在或已停用，dccProjectCodeId=" + binding.getDccProjectCodeId()
                            + "，contextId=" + contextId);
        }
        requireCurrentRouteProducts(routeId);
        List<MesQaInspectionRegulationDO> regulations = inspectionRegulationMapper
                .selectListByDccProjectCodeIds(List.of(project.getId())).stream()
                .filter(regulation -> Objects.equals(project.getId(), regulation.getDccProjectCodeId()))
                .filter(regulation -> MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA
                        .equals(regulation.getOwnerModule()))
                .toList();
        if (regulations.size() != 1) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "DCC 项目代码缺少唯一 QA 规程，dccProjectCodeId=" + project.getId()
                            + "，contextId=" + contextId);
        }
        MesQaInspectionRegulationDO regulation = regulations.get(0);
        MesQaInspectionRegulationVersionDO version = inspectionRegulationVersionMapper
                .selectLatestPublishedByRegulationId(regulation.getId());
        if (!isPublishedQaVersion(regulation, version)) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "QA 规程缺少最新正式发布版本，qaRegulationId=" + regulation.getId()
                            + "，contextId=" + contextId);
        }
        ActiveOrderQaVersionSource productSource = buildQaVersionSource(regulation, version, contextId,
                "已发布 QA 规程");
        List<ActiveOrderQaVersionSource> sources = new ArrayList<>();
        sources.add(productSource);
        sources.addAll(resolveCommonQaVersionSources(project, workOrder, contextId));
        return new ActiveOrderQaSource(project.getId(), regulation, version, List.copyOf(sources));
    }

    private ActiveOrderQaSource resolveVersionUpgradeQaSource(Long routeId, Long targetQaRegulationVersionId,
                                                              MesProWorkOrderDO workOrder) {
        Long contextId = workOrder == null ? null : workOrder.getId();
        MesRouteDccProjectBindingDO binding = routeDccProjectBindingMapper.selectCurrentByRouteId(routeId);
        if (binding == null || binding.getDccProjectCodeId() == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "工艺路线缺少 DCC 项目代码绑定，routeId=" + routeId + "，contextId=" + contextId);
        }
        DccProjectCodeDO project = dccProjectCodeMapper.selectById(binding.getDccProjectCodeId());
        if (project == null || !DccProjectCodeStatusConstants.ENABLE.equals(project.getStatus())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "DCC 项目代码不存在或已停用，dccProjectCodeId=" + binding.getDccProjectCodeId()
                            + "，contextId=" + contextId);
        }
        requireCurrentRouteProducts(routeId);
        MesQaInspectionRegulationVersionDO version = inspectionRegulationVersionMapper
                .selectById(targetQaRegulationVersionId);
        MesQaInspectionRegulationDO regulation = version == null || version.getRegulationId() == null
                ? null : inspectionRegulationMapper.selectById(version.getRegulationId());
        if (regulation == null || !Objects.equals(project.getId(), regulation.getDccProjectCodeId())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "冻结目标 QA 规程版本与工艺路线 DCC 项目代码不匹配，regulationVersionId="
                            + targetQaRegulationVersionId + "，contextId=" + contextId);
        }
        if (!isPublishedQaVersion(regulation, version)) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "冻结目标 QA 规程版本不是正式发布版本，regulationVersionId="
                            + targetQaRegulationVersionId + "，contextId=" + contextId);
        }
        ActiveOrderQaVersionSource productSource = buildQaVersionSource(regulation, version, contextId,
                "冻结目标 QA 规程版本");
        List<ActiveOrderQaVersionSource> sources = new ArrayList<>();
        sources.add(productSource);
        sources.addAll(resolveCommonQaVersionSources(project, workOrder, contextId));
        return new ActiveOrderQaSource(project.getId(), regulation, version, List.copyOf(sources));
    }

    private List<ActiveOrderQaVersionSource> resolveCommonQaVersionSources(DccProjectCodeDO project,
                                                                           MesProWorkOrderDO workOrder,
                                                                           Long contextId) {
        if (workOrder == null || workOrder.getProductId() == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "工单缺少产品身份，workOrderId=" + contextId);
        }
        MesQaCommonRegulationProductBindingDO binding =
                commonRegulationProductBindingMapper.selectEnabledByProjectId(project.getId());
        if (binding == null) {
            return List.of();
        }
        if (!Objects.equals(project.getId(), binding.getProductDccProjectCodeId())
                || !Objects.equals(MesQaCommonRegulationProductBindingDO.SCOPE_COMMON_PACKAGING,
                binding.getScopeCode())
                || !Objects.equals(MesQaCommonRegulationProductBindingDO.STATUS_ENABLED,
                binding.getBindingStatus())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "产品通用检验规程绑定无效，dccProjectCodeId=" + project.getId()
                            + "，mesProductId=" + workOrder.getProductId()
                            + "，contextId=" + contextId);
        }
        if (binding.getCommonRegulationSetVersionId() != null) {
            List<MesQaCommonRegulationSetVersionMemberDO> members =
                    commonRegulationSetVersionMemberMapper.selectListBySetVersionId(
                            binding.getCommonRegulationSetVersionId());
            if (members.isEmpty()) {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                        "产品通用检验规程套版本缺少成员，dccProjectCodeId=" + project.getId()
                                + "，setVersionId=" + binding.getCommonRegulationSetVersionId()
                                + "，contextId=" + contextId);
            }
            List<ActiveOrderQaVersionSource> sources = new ArrayList<>();
            for (MesQaCommonRegulationSetVersionMemberDO member : members) {
                sources.add(requireCommonQaVersionSource(project, workOrder, contextId,
                        member.getRegulationId(), member.getRegulationVersionId(), false, true));
            }
            validateCommonQaSetRuleCoverage(sources, binding.getCommonRegulationSetVersionId(), contextId);
            return sources;
        }
        return List.of(requireCommonQaVersionSource(project, workOrder, contextId,
                binding.getRegulationId(), binding.getRegulationVersionId(), true, false));
    }

    private void validateCommonQaSetRuleCoverage(List<ActiveOrderQaVersionSource> sources,
                                                 Long setVersionId, Long contextId) {
        Set<String> itemInspectionTypes = sources.stream()
                .flatMap(source -> source.items().stream())
                .map(MesQaInspectionRegulationItemDO::getInspectionType)
                .map(MesTeamLeaderActiveOrderServiceImpl::normalizeInspectionType)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        boolean missingRequiredType = sources.stream()
                .flatMap(source -> source.rules().stream())
                .filter(PqcInspectionRule::required)
                .map(PqcInspectionRule::inspectionType)
                .anyMatch(inspectionType -> !itemInspectionTypes.contains(inspectionType));
        if (missingRequiredType) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "通用检验规程套缺少必需检验类型对应项目，setVersionId=" + setVersionId
                            + "，contextId=" + contextId);
        }
    }

    private ActiveOrderQaVersionSource requireCommonQaVersionSource(DccProjectCodeDO project,
                                                                    MesProWorkOrderDO workOrder,
                                                                    Long contextId,
                                                                    Long regulationId,
                                                                    Long regulationVersionId,
                                                                    boolean requireEveryEnabledRuleCoverage,
                                                                    boolean allowRetiredSnapshot) {
        if (regulationId == null || regulationVersionId == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "产品通用检验规程绑定缺少规程版本，productId=" + workOrder.getProductId()
                            + "，contextId=" + contextId);
        }
        MesQaInspectionRegulationDO regulation = inspectionRegulationMapper.selectById(regulationId);
        MesQaInspectionRegulationVersionDO version =
                inspectionRegulationVersionMapper.selectById(regulationVersionId);
        if (regulation == null
                || !Objects.equals(regulationVersionId, version == null ? null : version.getId())
                || !Objects.equals(regulationId, version == null ? null : version.getRegulationId())
                || !isFormalCommonQaVersion(regulation, version, allowRetiredSnapshot)) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "产品通用检验规程绑定的版本不是正式通用规程版本，productId="
                            + workOrder.getProductId() + "，regulationVersionId="
                            + regulationVersionId + "，contextId=" + contextId);
        }
        return buildQaVersionSource(regulation, version, contextId, "通用包装 QA 规程",
                requireEveryEnabledRuleCoverage);
    }

    private static boolean isFormalCommonQaVersion(MesQaInspectionRegulationDO regulation,
                                                   MesQaInspectionRegulationVersionDO version,
                                                   boolean allowRetiredSnapshot) {
        if (regulation == null || version == null
                || !Objects.equals(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON,
                regulation.getOwnerModule())
                || !Objects.equals(regulation.getId(), version.getRegulationId())) {
            return false;
        }
        return Objects.equals("PUBLISHED", version.getLifecycleStatus())
                || allowRetiredSnapshot && Objects.equals("RETIRED", version.getLifecycleStatus());
    }

    private ActiveOrderQaVersionSource buildQaVersionSource(MesQaInspectionRegulationDO regulation,
                                                            MesQaInspectionRegulationVersionDO version,
                                                            Long contextId,
                                                            String sourceName) {
        return buildQaVersionSource(regulation, version, contextId, sourceName, true);
    }

    private ActiveOrderQaVersionSource buildQaVersionSource(MesQaInspectionRegulationDO regulation,
                                                            MesQaInspectionRegulationVersionDO version,
                                                            Long contextId,
                                                            String sourceName,
                                                            boolean requireEveryEnabledRuleCoverage) {
        List<MesQaInspectionRegulationProcessDO> processes = inspectionRegulationProcessMapper
                .selectListByVersionIds(List.of(version.getId())).stream()
                .filter(process -> Objects.equals(version.getId(), process.getRegulationVersionId()))
                .filter(process -> process.getId() != null)
                .toList();
        if (processes.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    sourceName + "缺少 QA 工序，regulationVersionId=" + version.getId()
                            + "，contextId=" + contextId);
        }
        Set<Long> processIds = processes.stream().map(MesQaInspectionRegulationProcessDO::getId)
                .collect(Collectors.toSet());
        List<MesQaInspectionRegulationItemDO> items = inspectionRegulationItemMapper
                .selectListByVersionId(version.getId());
        if (items == null || items.isEmpty()
                || items.stream().anyMatch(item -> !Objects.equals(version.getId(), item.getRegulationVersionId())
                || item.getQaProcessId() == null || !processIds.contains(item.getQaProcessId()))) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    sourceName + "的检验项目缺少有效 QA 工序身份，regulationVersionId=" + version.getId()
                            + "，contextId=" + contextId);
        }
        List<PqcInspectionRule> rules;
        try {
            rules = parseCanonicalInspectionRules(version);
        } catch (IllegalArgumentException ex) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    ex.getMessage() + "，contextId=" + contextId
                            + "，regulationVersionId=" + version.getId());
        }
        String truthTableReason = validateInspectionRuleTruthTable(
                rules, items, requireEveryEnabledRuleCoverage);
        if (truthTableReason != null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    truthTableReason + "，contextId=" + contextId
                            + "，regulationVersionId=" + version.getId());
        }
        return new ActiveOrderQaVersionSource(regulation, version, processes, items, rules);
    }

    private void requireCurrentRouteProducts(Long routeId) {
        List<MesProRouteProductDO> routeProducts = routeProductMapper.selectListByRouteId(routeId);
        List<Long> itemIds = routeProducts == null ? List.of() : routeProducts.stream()
                .map(MesProRouteProductDO::getItemId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesMdItemDO> itemsById = itemIds.isEmpty() ? Collections.emptyMap()
                : itemMapper.selectListByIds(itemIds).stream()
                .filter(item -> item.getId() != null)
                .collect(Collectors.toMap(MesMdItemDO::getId, Function.identity(),
                        (left, right) -> left, LinkedHashMap::new));
        MesRouteProjectProductInvariant.requireProducts(routeId, routeProducts, itemsById);
    }

    private List<PlannedPqcTask> preparePqcTaskPlan(MesProcessPoolActiveOrderDO activeOrder,
                                                     ActiveOrderQaSource qaSource) {
        Map<PlannedPqcTaskIdentity, PlannedPqcTask> plans = new LinkedHashMap<>();
        for (ActiveOrderQaVersionSource source : qaSource.sources()) {
            for (MesQaInspectionRegulationProcessDO qaProcess : source.processes()) {
                List<MesQaInspectionRegulationItemDO> processItems = source.items().stream()
                        .filter(item -> Objects.equals(qaProcess.getId(), item.getQaProcessId()))
                        .sorted(Comparator
                                .comparing(MesQaInspectionRegulationItemDO::getItemSort,
                                        Comparator.nullsLast(Integer::compareTo))
                                .thenComparing(item -> normalizeQaItemCode(item.getItemCode()),
                                        Comparator.nullsLast(String::compareTo))
                                .thenComparing(MesQaInspectionRegulationItemDO::getId,
                                        Comparator.nullsLast(Long::compareTo)))
                        .toList();
                if (processItems.isEmpty()) {
                    throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                            "QA工序缺少检验项目，workOrderId=" + activeOrder.getWorkOrderId()
                                    + "，qaProcessId=" + qaProcess.getId());
                }
                for (PqcInspectionRule rule : source.rules()) {
                    if (!rule.required() || processItems.stream()
                            .noneMatch(item -> Objects.equals(rule.inspectionType(),
                                    normalizeInspectionType(item.getInspectionType())))) {
                        continue;
                    }
                    Map<String, Integer> itemQuantities = new LinkedHashMap<>();
                    Map<String, MesQcSamplingPlan.Evidence> samplingEvidence = new LinkedHashMap<>();
                    for (MesQaInspectionRegulationItemDO item : processItems) {
                        if (!Objects.equals(rule.inspectionType(), normalizeInspectionType(item.getInspectionType()))) {
                            continue;
                        }
                        String itemCode = requireQaItemCode(activeOrder, qaProcess, item);
                        if (Objects.equals(INSPECTION_TYPE_PATROL, rule.inspectionType())) {
                            try {
                                samplingEvidence.put(itemCode, MesQcSamplingPlan.calculate(
                                        activeOrder.getErpFixedQuantitySnapshot(), item.getInspectionLevel(), item.getAql()));
                            } catch (IllegalArgumentException ex) {
                                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                                        "QA规程版本=" + source.version().getId() + "，工序=" + qaProcess.getProcessName()
                                                + "，项目=" + item.getItemName() + "（" + itemCode + "）："
                                                + ex.getMessage() + "；请按原始规程维护并发布后重试");
                            }
                        }
                        if (itemQuantities.putIfAbsent(itemCode,
                                resolveInspectionQuantity(activeOrder, List.of(item), rule.inspectionType())) != null) {
                            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                                    "同一QA工序存在重复检验项目编码：" + itemCode);
                        }
                    }
                    for (Map.Entry<String, Integer> itemPlan : itemQuantities.entrySet()) {
                        String itemCode = itemPlan.getKey();
                        Map<String, MesQcSamplingPlan.Evidence> itemSampling = samplingEvidence.containsKey(itemCode)
                                ? Map.of(itemCode, samplingEvidence.get(itemCode)) : Map.of();
                        addPlannedPqcTask(activeOrder, plans,
                                new PlannedPqcTask(source.regulation(), source.version(), qaProcess, itemCode, rule,
                                        itemPlan.getValue(), MesPqcInspectionItemPlan.encode(Map.of(itemCode, itemPlan.getValue())),
                                        itemSampling.isEmpty() ? null : JsonUtils.toJsonString(itemSampling)));
                    }
                }
            }
        }
        if (plans.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "已发布 QA 规程未生成任何检验任务，workOrderId=" + activeOrder.getWorkOrderId()
                            + "，regulationVersionId=" + qaSource.version().getId());
        }
        return new ArrayList<>(plans.values());
    }

    private static void addPlannedPqcTask(MesProcessPoolActiveOrderDO activeOrder,
                                          Map<PlannedPqcTaskIdentity, PlannedPqcTask> plans,
                                          PlannedPqcTask plan) {
        PlannedPqcTaskIdentity identity = PlannedPqcTaskIdentity.of(plan);
        PlannedPqcTask existing = plans.get(identity);
        if (existing == null) {
            plans.put(identity, plan);
            return;
        }
        if (!Objects.equals(existing.plannedQuantity(), plan.plannedQuantity())) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "同一PQC任务身份存在不同计划检验数量，activeOrderId=" + activeOrder.getId()
                            + "，regulationVersionId=" + plan.version().getId()
                            + "，qaProcessId=" + plan.qaProcess().getId()
                            + "，qaItemCode=" + plan.qaItemCode()
                            + "，inspectionRuleKey=" + plan.rule().ruleKey());
        }
    }

    private void insertInitialPqcInspectionTasks(MesProcessPoolActiveOrderDO activeOrder,
                                                List<PlannedPqcTask> taskPlan) {
        if (activeOrder.getJoinedAt() == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "活跃订单缺少实际加入时间，activeOrderId=" + activeOrder.getId());
        }
        LocalDate businessDate = activeOrder.getJoinedAt().toLocalDate();
        for (PlannedPqcTask plan : taskPlan) {
            var task = initialPqcTask(activeOrder, plan, businessDate);
            if (pqcInspectionTaskMapper.insert(task) != 1) {
                throw new IllegalStateException("加入活跃订单时创建PQC检验任务失败：activeOrderId="
                        + activeOrder.getId() + "，regulationVersionId=" + plan.version().getId()
                        + "，qaProcessId=" + plan.qaProcess().getId() + "，qaItemCode=" + plan.qaItemCode()
                        + "，inspectionRuleKey=" + plan.rule().ruleKey());
            }
        }
    }

    private MesPqcInspectionTaskDO initialPqcTask(MesProcessPoolActiveOrderDO activeOrder,
                                                PlannedPqcTask plan, LocalDate businessDate) {
        return MesPqcInspectionTaskDO.builder()
                .activeOrderId(activeOrder.getId())
                .inspectionGroupNo(1)
                .workOrderId(activeOrder.getWorkOrderId())
                .routeId(activeOrder.getRouteId())
                .routeVersionId(activeOrder.getRouteVersionId())
                .dccProjectCodeId(plan.regulation().getDccProjectCodeId())
                .qaRegulationId(plan.regulation().getId())
                .qaProcessId(plan.qaProcess().getId())
                .qaItemCode(plan.qaItemCode())
                .regulationVersionId(plan.version().getId())
                .qaRegulationVersionNo(plan.version().getVersionNo())
                .inspectionType(plan.rule().inspectionType())
                .inspectionRuleKey(plan.rule().ruleKey())
                .businessDate(businessDate)
                .shiftCode(plan.rule().shiftCode())
                .roundNo(DEFAULT_ROUND_NO)
                .plannedInspectionQuantity(plan.plannedQuantity())
                .inspectionItemPlanJson(plan.inspectionItemPlanJson())
                .inspectionSamplingPlanJson(plan.inspectionSamplingPlanJson())
                .actualInspectionQuantity(0)
                .taskStatus(PQC_STATUS_PENDING)
                .build();
    }

    private void freezePqcQaSourceSnapshot(MesProcessPoolActiveOrderDO activeOrder,
                                           ActiveOrderQaSource qaSource) {
        String sourceVersionIds = JSON.toJSONString(qaSource.sources().stream()
                .map(source -> source.version().getId()).toList());
        activeOrder.setPqcQaSourceVersionIdsJson(sourceVersionIds);
        int frozen = activeOrderMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MesProcessPoolActiveOrderDO>()
                .set(MesProcessPoolActiveOrderDO::getPqcQaSourceVersionIdsJson, sourceVersionIds)
                .eq(MesProcessPoolActiveOrderDO::getId, activeOrder.getId()));
        if (frozen != 1) throw new IllegalStateException("活跃订单PQC规程来源冻结失败");
    }

    private Integer resolveInspectionQuantity(MesProcessPoolActiveOrderDO activeOrder,
                                              List<MesQaInspectionRegulationItemDO> items,
                                              String inspectionType) {
        if (Objects.equals(INSPECTION_TYPE_PATROL, inspectionType)) {
            return resolvePatrolInspectionQuantity(activeOrder.getErpFixedQuantitySnapshot(), items,
                    activeOrder.getId());
        }
        if (Objects.equals(INSPECTION_TYPE_FIRST, inspectionType) || Objects.equals("FINAL", inspectionType)) {
            Integer configuredQuantity = resolveFixedInspectionQuantity(items, inspectionType, activeOrder.getId());
            return Objects.equals(INSPECTION_TYPE_FIRST, inspectionType)
                    ? capFirstInspectionQuantity(configuredQuantity, activeOrder.getErpFixedQuantitySnapshot(),
                    activeOrder.getId())
                    : configuredQuantity;
        }
        throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                "QA检验类型无效，activeOrderId=" + activeOrder.getId() + "，inspectionType=" + inspectionType);
    }

    private Integer capFirstInspectionQuantity(Integer configuredQuantity,
                                               BigDecimal orderQuantity,
                                               Long activeOrderId) {
        if (orderQuantity == null || orderQuantity.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "订单数量无效，activeOrderId=" + activeOrderId);
        }
        if (orderQuantity.compareTo(BigDecimal.valueOf(configuredQuantity)) >= 0) {
            return configuredQuantity;
        }
        try {
            return orderQuantity.intValueExact();
        } catch (ArithmeticException ex) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "首检数量需要使用整数订单数量，activeOrderId=" + activeOrderId);
        }
    }

    private Integer resolveFixedInspectionQuantity(List<MesQaInspectionRegulationItemDO> items,
                                                   String inspectionType,
                                                   Long activeOrderId) {
        Integer quantity = null;
        for (MesQaInspectionRegulationItemDO item : items) {
            if (!Objects.equals(inspectionType, normalizeInspectionType(item.getInspectionType()))) {
                continue;
            }
            Integer itemQuantity = item.getFirstInspectionQuantity();
            if (itemQuantity == null || itemQuantity <= 0) {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                        "固定检验数量无效，activeOrderId=" + activeOrderId
                                + "，inspectionType=" + inspectionType);
            }
            if (quantity != null && !Objects.equals(quantity, itemQuantity)) {
                throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                        "同一检验类型存在不同固定数量，activeOrderId=" + activeOrderId
                                + "，inspectionType=" + inspectionType);
            }
            quantity = itemQuantity;
        }
        if (quantity == null) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "缺少检验类型规则，activeOrderId=" + activeOrderId
                            + "，inspectionType=" + inspectionType);
        }
        return quantity;
    }

    private Integer resolvePatrolInspectionQuantity(BigDecimal plannedQuantity,
                                                    List<MesQaInspectionRegulationItemDO> items,
                                                    Long activeOrderId) {
        if (items.size() != 1) throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                "巡检必须按项目独立计算，activeOrderId=" + activeOrderId);
        try {
            return MesQcSamplingPlan.calculate(plannedQuantity, items.get(0).getInspectionLevel(),
                    items.get(0).getAql()).inspectionQuantity();
        } catch (IllegalArgumentException ex) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED, ex.getMessage());
        }
    }

    private static boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    static String normalizeInspectionType(String inspectionType) {
        if (inspectionType == null) {
            return null;
        }
        String trimmed = inspectionType.trim();
        return trimmed.startsWith(INSPECTION_TYPE_PATROL) ? INSPECTION_TYPE_PATROL : trimmed;
    }

    private static String normalizeRuleKey(String ruleKey) {
        if (ruleKey == null) {
            return null;
        }
        String trimmed = ruleKey.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isItemScopedInspectionType(String inspectionType) {
        return Objects.equals(INSPECTION_TYPE_FIRST, inspectionType)
                || Objects.equals(INSPECTION_TYPE_PATROL, inspectionType)
                || Objects.equals(INSPECTION_TYPE_FINAL, inspectionType);
    }

    private static String normalizeQaItemCode(String qaItemCode) {
        if (qaItemCode == null) {
            return null;
        }
        String trimmed = qaItemCode.trim();
        return trimmed.isEmpty() ? "" : trimmed;
    }

    private static String requireQaItemCode(MesProcessPoolActiveOrderDO activeOrder,
                                            MesQaInspectionRegulationProcessDO qaProcess,
                                            MesQaInspectionRegulationItemDO item) {
        String qaItemCode = normalizeQaItemCode(item == null ? null : item.getItemCode());
        if (qaItemCode == null || qaItemCode.isEmpty()) {
            throw exception(PRO_PQC_INSPECTION_TASK_GENERATION_BLOCKED,
                    "QA检验项目缺少项目编码，activeOrderId=" + activeOrder.getId()
                            + "，qaProcessId=" + qaProcess.getId());
        }
        return qaItemCode;
    }

    private static String expectedInspectionType(String ruleKey) {
        if (Objects.equals(RULE_KEY_FIRST, ruleKey)) {
            return INSPECTION_TYPE_FIRST;
        }
        if (Objects.equals(RULE_KEY_PATROL, ruleKey)) {
            return INSPECTION_TYPE_PATROL;
        }
        if (Objects.equals(RULE_KEY_FINAL, ruleKey)) {
            return INSPECTION_TYPE_FINAL;
        }
        return null;
    }

    private static String shiftCodeForRuleKey(String ruleKey) {
        if (Objects.equals(RULE_KEY_FIRST, ruleKey)) {
            return SHIFT_FIRST;
        }
        if (Objects.equals(RULE_KEY_PATROL, ruleKey)) {
            return SHIFT_PATROL;
        }
        if (Objects.equals(RULE_KEY_FINAL, ruleKey)) {
            return SHIFT_FINAL;
        }
        return null;
    }

    private static int inspectionRuleOrder(String ruleKey) {
        if (Objects.equals(RULE_KEY_FIRST, ruleKey)) {
            return 1;
        }
        if (Objects.equals(RULE_KEY_PATROL, ruleKey)) {
            return 2;
        }
        if (Objects.equals(RULE_KEY_FINAL, ruleKey)) {
            return 4;
        }
        return 99;
    }

    private static int inspectionTypeOrder(String inspectionType) {
        if (Objects.equals(INSPECTION_TYPE_FIRST, inspectionType)) {
            return 1;
        }
        if (Objects.equals(INSPECTION_TYPE_PATROL, inspectionType)) {
            return 2;
        }
        if (Objects.equals("FINAL", inspectionType)) {
            return 3;
        }
        return 99;
    }

    private static String identityText(MesPqcInspectionTaskDO task) {
        return "activeOrderId=" + task.getActiveOrderId()
                + "，regulationVersionId=" + task.getRegulationVersionId()
                + "，qaProcessId=" + task.getQaProcessId()
                + "，qaItemCode=" + task.getQaItemCode()
                + "，inspectionRuleKey=" + task.getInspectionRuleKey()
                + "，inspectionType=" + task.getInspectionType()
                + "，businessDate=" + task.getBusinessDate()
                + "，shiftCode=" + task.getShiftCode()
                + "，roundNo=" + task.getRoundNo();
    }

    private MesProcessPoolActiveOrderProcessSnapshotDO toProcessSnapshot(MesProcessPoolActiveOrderDO activeOrder,
                                                                         MesProScheduleOrderProcessDO process,
                                                                         BigDecimal erpFixedQuantity,
                                                                         String productSpecification,
                                                                         Map<String, Long> pending) {
        if (process == null || process.getRouteProcessId() == null || process.getProcessId() == null) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        BigDecimal factor = requirePositive(productionQuantityFactorOrDefault(
                        process.getProductionQuantityFactor()), activeOrder.getId())
                .setScale(6, RoundingMode.HALF_UP);
        BigDecimal plannedQuantity = process.getPlannedQuantity() == null
                ? erpFixedQuantity.multiply(factor).setScale(6, RoundingMode.HALF_UP)
                : requireNonNegative(process.getPlannedQuantity(), activeOrder.getId())
                .setScale(6, RoundingMode.HALF_UP);
        BigDecimal expectedPlannedQuantity = erpFixedQuantity.multiply(factor).setScale(6, RoundingMode.HALF_UP);
        if (plannedQuantity.compareTo(expectedPlannedQuantity) != 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrder.getId());
        }
        String processCode = requireSnapshotText(process.getProcessCode(), activeOrder.getId());
        String processName = requireSnapshotText(process.getProcessName(), activeOrder.getId());
        ProductionProcessConfigSnapshot productionConfigSnapshot = resolveProductionProcessConfigSnapshot(
                activeOrder, process, productSpecification, pending);
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .activeOrderId(activeOrder.getId())
                .workOrderId(activeOrder.getWorkOrderId())
                .routeId(activeOrder.getRouteId())
                .routeVersionId(activeOrder.getRouteVersionId())
                .routeProcessId(process.getRouteProcessId())
                .processId(process.getProcessId())
                .processCodeSnapshot(processCode)
                .processNameSnapshot(processName)
                .erpFixedQuantitySnapshot(erpFixedQuantity.setScale(6, RoundingMode.HALF_UP))
                .productionQuantityFactorSnapshot(factor)
                .plannedQuantitySnapshot(plannedQuantity)
                .parameterSnapshotJson(productionConfigSnapshot.parameterSnapshotJson())
                .deviceSelectionSnapshotJson(productionConfigSnapshot.deviceSelectionSnapshotJson())
                .deviceSelectionSnapshotSha256(MesDeviceSelectionSnapshotCodec.sha256(
                        productionConfigSnapshot.deviceSelectionSnapshotJson()))
                .parameterSnapshotSha256(MesDeviceParameterSnapshotCodec.sha256(
                        productionConfigSnapshot.parameterSnapshotJson()))
                .parameterSnapshotState(MesDeviceParameterSnapshotCodec.STATE_FROZEN)
                .lossReasonSnapshotJson(productionConfigSnapshot.lossReasonSnapshotJson())
                .lossReasonSnapshotSha256(DigestUtil.sha256Hex(productionConfigSnapshot.lossReasonSnapshotJson()))
                .overagePercentSnapshot(productionConfigSnapshot.overagePercentSnapshot())
                .productionConfigSnapshotJson(productionConfigSnapshot.productionConfigSnapshotJson())
                .productionConfigSnapshotSha256(DigestUtil.sha256Hex(productionConfigSnapshot.productionConfigSnapshotJson()))
                .productionConfigMigrationSource(productionConfigSnapshot.migrationSource())
                .productionConfigMigratedAt(LocalDateTime.now())
                .simulated(activeOrder.getSimulated())
                .simulationStage(activeOrder.getSimulationStage())
                .simulationRunId(activeOrder.getSimulationRunId())
                .build();
    }

    private void selectOrderOutput(MesProcessPoolActiveOrderDO order, JSONObject config, Long ruleVersionId,
                                   String processName) {
        List<Long> candidates = config.getJSONArray("outputMaterialIds").toJavaList(Long.class);
        MesOutputCompletionRule.freezeSelection(config, ruleVersionId, order.getWorkOrderId(), processName,
                itemMapper.selectListByIds(candidates),
                simulationMaterialListMapper.selectListByWorkOrderId(order.getWorkOrderId()));
    }

    private ProductionProcessConfigSnapshot resolveProductionProcessConfigSnapshot(
            MesProcessPoolActiveOrderDO activeOrder,
            MesProScheduleOrderProcessDO process, String productSpecification, Map<String, Long> pending) {
        MesProRouteVersionDO routeVersion = routeVersionMapper.selectById(activeOrder.getRouteVersionId());
        JSONObject routeProductionConfig = requireRouteProductionProcessConfig(routeVersion, activeOrder, process);
        JSONObject routeMaterials = requireRouteMaterialConfig(routeVersion, activeOrder, process);
        String inputMaterialIdsJson = requireMaterialIds(activeOrder, routeMaterials.getJSONArray("inputMaterialIds"));
        String lossReasonsJson = canonicalProductionArray(routeProductionConfig.getJSONArray("lossReasons"));
        String parameterJson = MesDeviceParameterSnapshotCodec.freezeForOrder(
                routeProductionConfig.getJSONArray("parameterRules").toJSONString(),
                process.getRouteProcessId(), process.getProcessId(), productSpecification);
        String deviceJson = canonicalProductionArray(routeProductionConfig.getJSONArray("deviceSelectionGroups"));
        String outputMaterialIdsJson = requireMaterialIds(activeOrder, routeMaterials.getJSONArray("outputMaterialIds"));
        JSONObject snapshot = new JSONObject(true);
        snapshot.put("routeProcessId", process.getRouteProcessId());
        snapshot.put("routeVersionId", routeVersion.getId());
        snapshot.put("processId", process.getProcessId());
        var configs = JSON.parseObject(routeVersion.getRouteSnapshotJson()).getJSONObject("configSnapshots");
        snapshot.put("lossCoefficient", cn.iocoder.yudao.module.mes.service.pro.route.MesRouteLossCoefficient.read(configs));
        snapshot.put("overagePercent", routeProductionConfig.getBigDecimal("overagePercent"));
        // 按订单锁定工艺版本。租户开关只控制报工时是否使用映射，不改变工艺事实。
        if (routeProductionConfig.containsKey("internalProcessMapping")) {
            snapshot.put("internalProcessMapping", routeProductionConfig.getJSONObject("internalProcessMapping"));
        }
        snapshot.put("inputMaterialIds", JSON.parseArray(inputMaterialIdsJson));
        snapshot.put("outputMaterialIds", JSON.parseArray(outputMaterialIdsJson));
        snapshot.put("outputMaterialQuantityFactors",
                MesRouteOutputFactors.requireForFreeze(routeMaterials, process.getProcessName()));
        var replacements = InputReplacements.activeRows(configs, routeMaterials);
        if (!replacements.isEmpty()
                && !OrderPickSelection.manual(OrderPickSelection.read(activeOrder.getPickSelectionJson()))) {
            var work = workOrderMapper.selectById(activeOrder.getWorkOrderId());
            var product = work == null ? null : itemMapper.selectById(work.getProductId());
            if (product == null || product.getCode() == null) throw invalidParamException("工单缺少产品编码，无法核对物料替换关系");
            InputReplacements.freeze(replacements, snapshot, product.getCode());
        }
        boolean mapped = snapshot.containsKey(InputReplacements.KEY);
        var plannedRows = mapped ? simulationMaterialListMapper.selectListByWorkOrderId(activeOrder.getWorkOrderId()) : null;
        if (mapped) {
            if (plannedRows == null) throw invalidParamException("无法读取本工单生产用料清单");
            InputReplacements.freezePlan(snapshot, plannedRows, activeOrder.getWorkOrderId());
        }
        if (MesRouteMaterialGroups.configured(routeMaterials)) {
            MesRouteMaterialGroups.freeze(routeMaterials, snapshot, routeVersion.getId(), activeOrder.getWorkOrderId(),
                    process.getProcessName(), pending, productSpecification, itemMapper::selectListByIds,
                    () -> mapped ? plannedRows : simulationMaterialListMapper.selectListByWorkOrderId(activeOrder.getWorkOrderId()));
        }
        var inputIds = snapshot.getJSONArray("inputMaterialIds").toJavaList(Long.class);
        snapshot.put("inputBalanceClasses", cn.iocoder.yudao.module.mes.service.pro.route.InputBalanceClasses
                .read(routeMaterials, inputIds));
        if (!inputIds.isEmpty()) {
            Map<String, String> units = new LinkedHashMap<>();
            for (var item : itemMapper.selectListByIds(inputIds)) {
                if (mapped) {
                    var originals = (JSONObject) snapshot.computeIfAbsent(FrozenReplacementLots.ORIGINAL_CODES,
                            ignored -> new JSONObject(true));
                    originals.put(item.getId().toString(), item.getCode());
                }
                var unit = item.getUnitMeasureId() == null ? null : balanceUnits.selectById(item.getUnitMeasureId());
                if (unit != null && unit.getName() != null) units.put(item.getId().toString(), unit.getName());
            }
            snapshot.put("inputUnits", units);
            var work = workOrderMapper.selectById(activeOrder.getWorkOrderId());
            Map<String, BigDecimal> perProduct = new LinkedHashMap<>();
            if (work != null && work.getQuantity() != null && work.getQuantity().signum() > 0) {
                var rows = workOrderBomMapper.selectListByWorkOrderId(work.getId());
                for (Long id : inputIds) {
                    var matches = rows.stream().filter(row -> id.equals(row.getItemId())).toList();
                    if (matches.size() != 1) continue;
                    var quantity = matches.get(0).getQuantity();
                    if (quantity != null && quantity.signum() > 0) {
                        perProduct.put(id.toString(), quantity.divide(work.getQuantity(), 12,
                                java.math.RoundingMode.HALF_UP).stripTrailingZeros());
                    }
                }
            }
            snapshot.put("inputBomQuantities", perProduct);
        }
        String outputMode = MesOutputCompletionRule.mode(routeMaterials);
        if (MesOutputCompletionRule.ANY.equals(outputMode)) {
            selectOrderOutput(activeOrder, snapshot, routeVersion.getId(), process.getProcessName());
        } else if (MesOutputCompletionRule.REPORT_ANY.equals(outputMode)) {
            snapshot.put(MesOutputCompletionRule.MODE, outputMode);
            snapshot.put("outputRuleSourceVersionId", routeVersion.getId());
        }
        snapshot.put("lossReasons", JSON.parseArray(lossReasonsJson));
        snapshot.put("deviceSelectionGroups", JSON.parseArray(deviceJson));
        snapshot.put("parameterRules", JSON.parseArray(parameterJson));
        return new ProductionProcessConfigSnapshot(lossReasonsJson,
                routeProductionConfig.getBigDecimal("overagePercent"),
                parameterJson,
                deviceJson,
                JSON.toJSONString(snapshot),
                PRODUCTION_CONFIG_MIGRATION_SOURCE_ROUTE_VERSION);
    }

    private JSONObject requireRouteProductionProcessConfig(MesProRouteVersionDO routeVersion,
                                                           MesProcessPoolActiveOrderDO activeOrder,
                                                           MesProScheduleOrderProcessDO process) {
        if (routeVersion == null || routeVersion.getRouteSnapshotJson() == null || process == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
        }
        JSONObject snapshot = JSON.parseObject(routeVersion.getRouteSnapshotJson());
        JSONObject configSnapshots = snapshot == null ? null : snapshot.getJSONObject("configSnapshots");
        if (configSnapshots != null) {
            MesProRouteCandidateConfigServiceImpl.validateProductionProcessConfigs(
                    routeVersion.getId(), configSnapshots);
        }
        JSONArray productionConfigs = configSnapshots == null
                ? null : configSnapshots.getJSONArray(PRODUCTION_PROCESS_CONFIGS_KEY);
        if (productionConfigs == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
        }
        for (int index = 0; index < productionConfigs.size(); index++) {
            JSONObject config = productionConfigs.getJSONObject(index);
            if (config != null
                    && Objects.equals(config.getLong("routeProcessId"), process.getRouteProcessId())
                    && Objects.equals(config.getLong("processId"), process.getProcessId())) {
                if (config.getBigDecimal("overagePercent") == null
                        || config.getJSONArray("lossReasons") == null
                        || config.getJSONArray("deviceSelectionGroups") == null
                        || config.getJSONArray("parameterRules") == null) {
                    throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
                }
                return config;
            }
        }
        throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
    }

    private JSONObject requireRouteMaterialConfig(MesProRouteVersionDO version,
                                                   MesProcessPoolActiveOrderDO activeOrder,
                                                   MesProScheduleOrderProcessDO process) {
        JSONObject snapshot = JSON.parseObject(version.getRouteSnapshotJson());
        JSONObject configs = snapshot == null ? null : snapshot.getJSONObject("configSnapshots");
        JSONArray materialConfigs = configs == null ? null : configs.getJSONArray("batchUseConfigs");
        if (materialConfigs == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
        }
        JSONObject matched = null;
        for (Object raw : materialConfigs) {
            if (!(raw instanceof JSONObject config)) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
            }
            if (!Objects.equals(process.getRouteProcessId(), config.getLong("routeProcessId"))) continue;
            if (matched != null || config.getJSONArray("inputMaterialIds") == null
                    || config.getJSONArray("outputMaterialIds") == null) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
            }
            matched = config;
        }
        if (matched == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
        }
        return matched;
    }

    private String canonicalProductionArray(JSONArray array) {
        return JSON.toJSONString(array == null ? new JSONArray() : array);
    }

    private String requireMaterialIds(MesProcessPoolActiveOrderDO activeOrder, JSONArray materialIdArray) {
        if (materialIdArray == null) {
            throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
        }
        Set<Long> normalizedMaterialIds = new LinkedHashSet<>();
        for (Object rawMaterialId : materialIdArray) {
            Long materialId;
            try {
                materialId = rawMaterialId == null ? null : Long.valueOf(String.valueOf(rawMaterialId));
            } catch (NumberFormatException ex) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
            }
            if (materialId == null || materialId <= 0 || !normalizedMaterialIds.add(materialId)) {
                throw exception(PRO_ROUTE_VERSION_SNAPSHOT_INCOMPLETE, activeOrder.getRouteVersionId());
            }
        }
        return JSON.toJSONString(normalizedMaterialIds);
    }

    private record ProductionProcessConfigSnapshot(String lossReasonSnapshotJson,
                                                   BigDecimal overagePercentSnapshot,
                                                   String parameterSnapshotJson,
                                                   String deviceSelectionSnapshotJson,
                                                   String productionConfigSnapshotJson,
                                                   String migrationSource) {
    }

    private static BigDecimal productionQuantityFactorOrDefault(BigDecimal value) {
        return value == null ? DEFAULT_PRODUCTION_QUANTITY_FACTOR : value;
    }

    private static BigDecimal requirePositive(BigDecimal value, Long activeOrderId) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return value;
    }

    private static BigDecimal requireNonNegative(BigDecimal value, Long activeOrderId) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return value;
    }

    private static String requireSnapshotText(String value, Long activeOrderId) {
        if (value == null || value.isBlank()) {
            throw exception(PRO_PROCESS_POOL_ORDER_PROCESS_TARGET_REQUIRED, activeOrderId);
        }
        return value.trim();
    }

    private static BigDecimal activeOrderQuantitySnapshot(MesProWorkOrderDO workOrder) {
        return workOrder.getQuantity() == null ? BigDecimal.ZERO : workOrder.getQuantity();
    }

    static boolean hasFormalProductionReview(MesProcessPoolActiveOrderDO activeOrder,
                                             List<MesProcessPoolActiveOrderProcessSnapshotDO> snapshots,
                                             List<MesProcessPoolOrderProcessCompletionDO> completions) {
        if (activeOrder.getWorkOrderId() == null || snapshots == null || snapshots.isEmpty()
                || completions == null || completions.isEmpty()) return false;
        for (MesProcessPoolActiveOrderProcessSnapshotDO snapshot : snapshots) {
            if (snapshot == null || snapshot.getRouteProcessId() == null || snapshot.getProcessId() == null) return false;
            List<MesProcessPoolOrderProcessCompletionDO> matches = completions.stream()
                    .filter(completion -> completion != null
                            && Objects.equals(completion.getWorkOrderId(), activeOrder.getWorkOrderId())
                            && Objects.equals(completion.getRouteProcessId(), snapshot.getRouteProcessId())
                            && Objects.equals(completion.getProcessId(), snapshot.getProcessId()))
                    .toList();
            if (matches.size() != 1) return false;
            MesProcessPoolOrderProcessCompletionDO completion = matches.get(0);
            if (completion.getId() == null
                    || !(MesProcessPoolOrderProcessCompletionDO.STATUS_COMPLETED.equals(completion.getCompletionStatus())
                        || MesProcessPoolOrderProcessCompletionDO.STATUS_IN_PROGRESS.equals(completion.getCompletionStatus()))
                    || completion.getTargetQuantity() == null || completion.getConfirmedQuantity() == null
                    || completion.getConfirmedQuantity().signum() <= 0
                    || completion.getLastEventId() == null || completion.getLastReviewId() == null
                    || StrUtil.isBlank(completion.getSourceEventIdsJson())
                    || StrUtil.isBlank(completion.getSourceAllocationIdsJson())
                    || StrUtil.isBlank(completion.getAggregateHash())) return false;
        }
        return true;
    }

    private record ProductionProgress(BigDecimal reportedPercent, BigDecimal approvedPercent,
                                      Map<ActiveOrderProcessIdentity, BigDecimal> reportedQuantities,
                                      List<MesProProcessPoolEventDO> events) {
    }

    private record ActiveOrderProgressPercentages(BigDecimal reportedProductionProgressPercent,
                                                  BigDecimal productionProgressPercent,
                                                  BigDecimal inspectionProgressPercent) {
    }

    private record ActiveOrderProgress(BigDecimal reportedProductionProgressPercent, BigDecimal productionProgressPercent,
                                       BigDecimal inspectionProgressPercent,
                                       boolean formalProductionReviewComplete,
                                       List<MesTeamLeaderActiveOrderRow.ProcessRemainingQuantity>
                                               processRemainingQuantities,
                                       boolean hasQuantityConflict,
                                       int quantityConflictProcessCount,
                                       BigDecimal overageQuantity,
                                       boolean hasParameterAbnormal) {
    }

    private record Stage1GeneratedDetailTarget(Long activeOrderId, String workOrderCode,
                                               LocalDateTime joinedAt) {
    }

    private record ProcessIdentity(Long routeProcessId, Long processId) {
    }

    private record ActiveOrderProcessIdentity(Long activeOrderId, Long routeProcessId, Long processId) {

        private boolean complete() {
            return activeOrderId != null && routeProcessId != null && processId != null;
        }
    }

    private record WorkOrderRouteIdentity(Long workOrderId, Long routeId) {
    }

    private record CandidateEligibility(boolean eligible, String candidateState, String ineligibleReason) {
    }

    private record PqcInspectionRule(String ruleKey, String inspectionType, String shiftCode, boolean required) {
    }

    private record FrozenPqcTaskIdentity(Long qaProcessId, String qaItemCode, String inspectionRuleKey) {
    }

    private record ActiveOrderQaSource(Long dccProjectCodeId,
                                       MesQaInspectionRegulationDO regulation,
                                       MesQaInspectionRegulationVersionDO version,
                                       List<ActiveOrderQaVersionSource> sources) {
    }

    private record ActiveOrderQaVersionSource(MesQaInspectionRegulationDO regulation,
                                              MesQaInspectionRegulationVersionDO version,
                                              List<MesQaInspectionRegulationProcessDO> processes,
                                              List<MesQaInspectionRegulationItemDO> items,
                                              List<PqcInspectionRule> rules) {
    }

    private record PlannedPqcTask(MesQaInspectionRegulationDO regulation,
                                  MesQaInspectionRegulationVersionDO version,
                                  MesQaInspectionRegulationProcessDO qaProcess,
                                  String qaItemCode,
                                  PqcInspectionRule rule,
                                  Integer plannedQuantity, String inspectionItemPlanJson, String inspectionSamplingPlanJson) {
    }

    private record PlannedPqcTaskIdentity(Long regulationVersionId,
                                          Long qaProcessId,
                                          String qaItemCode,
                                          String inspectionRuleKey,
                                          String inspectionType,
                                          String shiftCode) {

        private static PlannedPqcTaskIdentity of(PlannedPqcTask task) {
            return new PlannedPqcTaskIdentity(task.version().getId(), task.qaProcess().getId(), task.qaItemCode(),
                    task.rule().ruleKey(), task.rule().inspectionType(), task.rule().shiftCode());
        }
    }

    private record ActiveOrderRouteSource(Long routeId, Long routeVersionId,
                                          List<MesProScheduleOrderProcessDO> routeProcesses) {
    }

    private record ActiveOrderRebuildCleanupSummary(int deletedProductionReportCount,
                                                    int deletedProductionProgressCount,
                                                    int deletedPqcInspectionResultCount,
                                                    int deletedProcessSnapshotCount,
                                                    int deletedPqcTaskCount) {
    }

    private record ActiveOrderRebuildSnapshotSource(BigDecimal erpFixedQuantity,
                                                    ActiveOrderRouteSource routeSource,
                                                    ActiveOrderQaSource qaSource,
                                                    String productSpecification) {
    }

    private record RouteSourceResolution(ActiveOrderRouteSource source, String ineligibleReason,
                                         RouteSourceFailureType failureType) {
    }

    private enum RouteSourceFailureType {
        WORK_ORDER,
        ROUTE,
        OUTPUT_FACTORS,
        DCC_PROJECT,
        QA
    }

    private record CandidateEligibilityContext(
            Map<Long, MesWorkOrderRoutePin> pins,
            Map<Long, MesProRouteVersionDO> frozen,
            Map<Long, List<MesProRouteProductDO>> routeBindingsByProductId,
            Map<Long, List<MesProRouteVersionDO>> activeRouteVersionsByRouteId,
            Set<Long> existingRouteIds,
            Map<Long, CandidateEligibility> qaEligibilityByRouteId) {
        List<Long> routeIds(MesProWorkOrderDO order) {
            var pin = pins.get(order.getId());
            return pin != null ? List.of(pin.getRouteId()) : routeBindingsByProductId
                    .getOrDefault(order.getProductId(), List.of()).stream()
                    .map(MesProRouteProductDO::getRouteId).distinct().toList();
        }

        List<MesProRouteVersionDO> versions(MesProWorkOrderDO order, Long routeId) {
            var pin = pins.get(order.getId());
            if (pin == null) return activeRouteVersionsByRouteId.getOrDefault(routeId, List.of());
            return List.of(pin.requireVersion(order.getProductId(), frozen.get(pin.getRouteVersionId())));
        }
    }
}
