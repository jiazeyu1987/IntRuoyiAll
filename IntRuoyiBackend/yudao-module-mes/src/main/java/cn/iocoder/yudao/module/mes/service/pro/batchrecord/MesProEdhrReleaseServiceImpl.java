package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import cn.iocoder.yudao.module.mes.approval.content.EdhrReleaseContentVersions;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalIdentity;
import cn.iocoder.yudao.module.bpm.dal.dataobject.formcenter.FormActionInstanceDO;
import cn.iocoder.yudao.module.bpm.dal.mysql.formcenter.FormActionInstanceMapper;
import cn.iocoder.yudao.module.bpm.formcenter.model.FormInstanceStatus;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseApproveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseCheckItemPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseCheckItemRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseEventPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseEventRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleasePageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleasePrecheckReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseSubmitReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseWithdrawReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionAttachmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProBatchRecordExecutionSignatureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseCheckItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseDecisionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionAttachmentMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProBatchRecordExecutionSignatureMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseCheckItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseDecisionMapper;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskAssignmentRuleMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionReportManagementSummaryService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalResult;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseManagerApprovalService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamClosureCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseUpstreamStatePort;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseFormalFactSnapshots;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationCommand;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationAction;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationValidator;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseAuthoritativeContextPort;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFinalizationEvidence;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseOrderExceptionReader;
import cn.iocoder.yudao.module.mes.productionrelease.core.CompletionBackfillReceipt;
import cn.iocoder.yudao.module.mes.productionrelease.core.IndependentBatchPrerequisiteReceipt;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlocker;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerType;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowFailureRespVO;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowIdempotency;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStage;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseMaterialGateReceipt;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseOrigin;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_IDEMPOTENCY_KEY_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_OWNER_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_PRECHECK_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_REASON_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_SIGNATURE_PASSWORD_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_SIGNOFF_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_RELEASE_MATERIAL_MANIFEST_STALE;

@Service
public class MesProEdhrReleaseServiceImpl implements MesProEdhrReleaseService {
    @jakarta.annotation.Resource private MesMarketReleaseAccess marketReleaseAccess;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;
    @Resource private MesEdhrReleaseSubmissionMaterialAssociationStore submissionMaterials;
    @Resource private cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseMaterialGateReceiptPort materialReceipts;
    @Resource private MesEdhrSourceCreationVerificationService sourceCreation;
    @Resource private cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService centerSignatureFacts;
    @Resource private MesEdhrReleaseMaterialSelectionRegistry materialSelection;
    @Resource private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper approvalActiveOrders;
    @Resource private cn.iocoder.yudao.module.system.service.gxpaudit.GxpCreationAuditVerificationService approvalCreationEvents;

    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrBatchLifecycleGuard lifecycleGuard;

    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseAffectedStateCollector affectedStates;

    public static final String STATUS_PRECHECK_REQUIRED = "PRECHECK_REQUIRED";
    public static final String STATUS_PRECHECK_FAILED = "PRECHECK_FAILED";
    public static final String STATUS_PRECHECK_PASSED = "PRECHECK_PASSED";
    public static final String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    public static final String STATUS_RELEASED = "RELEASED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_WITHDRAWN = "WITHDRAWN";

    public static final String EVENT_TYPE_SUBMIT = "SUBMIT";
    public static final String EVENT_TYPE_APPROVE = "APPROVE";
    public static final String EVENT_TYPE_REJECT = "REJECT";
    public static final String EVENT_TYPE_WITHDRAW = "WITHDRAW";
    public static final String EVENT_TYPE_PRECHECK = "PRECHECK";

    public static final String ITEM_STATUS_OPEN = "OPEN";
    public static final String ITEM_STATUS_SUPERSEDED = "SUPERSEDED";

    public static final String CHECK_RESULT_PASS = "PASS";
    public static final String CHECK_RESULT_WARNING = "WARNING";
    public static final String CHECK_RESULT_FAIL = "FAIL";
    public static final String CHECK_RESULT_BLOCKER = "BLOCKER";
    public static final String CHECK_RESULT_NOT_APPLICABLE = "NOT_APPLICABLE";

    public static final String CHECK_DHR_COMPLETENESS = "DHR_COMPLETENESS";
    public static final String CHECK_INSPECTION_RESULT = "INSPECTION_RESULT";
    public static final String CHECK_DEVIATION_CLOSED = "DEVIATION_CLOSED";
    public static final String CHECK_REWORK_CLOSED = "REWORK_CLOSED";
    public static final String CHECK_SCRAP_RECORDED = "SCRAP_RECORDED";
    public static final String CHECK_INVENTORY_CONSISTENCY = "INVENTORY_CONSISTENCY";
    public static final String CHECK_DOSSIER_INCOMING_INSPECTION_REPORT = "DOSSIER_INCOMING_INSPECTION_REPORT";
    public static final String CHECK_DOSSIER_STERILIZATION_REPORT = "DOSSIER_STERILIZATION_REPORT";
    public static final String CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT =
            "DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT";
    public static final String CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD =
            "DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD";

    private static final String SEVERITY_INFO = "INFO";
    private static final String SEVERITY_BLOCKER = "BLOCKER";
    private static final String MODULE_EDHR = "EDHR";
    private static final String MODULE_QMS = "QMS";
    private static final String MODULE_MES = "MES";
    private static final String MODULE_WMS = "WMS";
    private static final String CATEGORY_DOSSIER = "DOSSIER";
    private static final String SOURCE_OBJECT_TYPE_SPECIAL_NODE_ATTACHMENT = "SPECIAL_NODE_ATTACHMENT";
    private static final Long SPECIAL_NODE_ATTACHMENT_EXECUTION_ID = 0L;
    private static final String SPECIAL_NODE_ATTACHMENT_ACTION_ADD = "ADD";
    private static final String RULE_SCOPE_TYPE_ROUTE = "ROUTE";
    private static final String APPROVAL_SOURCE_TASK_TYPE_EDHR_WORK_TASK = "EDHR_WORK_TASK";
    private static final String APPROVAL_REVIEW_RESULT_APPROVE = "APPROVE";

    @Resource
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Resource
    private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Resource
    private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Resource
    private MesProEdhrBatchExecutionTaskMapper batchExecutionTaskMapper;
    @Resource
    private MesProBatchRecordExecutionMapper executionMapper;
    @Resource
    private MesProBatchRecordExecutionAttachmentMapper attachmentMapper;
    @Resource
    private MesProBatchRecordExecutionSignatureMapper executionSignatureMapper;
    @Resource
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Resource
    private MesProEdhrReleaseCheckItemMapper releaseCheckItemMapper;
    @Resource
    private MesProEdhrReleaseTransactionEventMapper releaseTransactionEventMapper;
    @Resource
    private MesProEdhrReleaseDecisionMapper releaseDecisionMapper;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.mes.approval.content.EdhrSignedDossierReader signedDossierReader;
    @Resource
    private MesProEdhrWorkTaskAssignmentRuleMapper workTaskAssignmentRuleMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper workTaskMapper;
    @Resource
    private MesProEdhrBatchTraceabilityService batchTraceabilityService;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private MesProEdhrWorkTaskService workTaskService;
    @Resource
    private MesProEdhrOperationAuditService operationAuditService;
    @Resource
    private FormActionInstanceMapper formActionInstanceMapper;
    @Resource
    private MesProEdhrCandidateResolver candidateResolver;
    @Resource
    private MesOrderReleaseCompletenessService releaseCompletenessService;
    @Resource private MesReleaseOrderExceptionReader orderExceptionReader;
    @Resource
    private MesProductionReportManagementSummaryService reportManagementSummaryService;
    @Resource
    private MesProductionReleaseManagerApprovalService managerApprovalService;
    @Resource
    private MesReleaseUpstreamStatePort upstreamStatePort;
    @Resource
    private MesReleaseAuthoritativeContextPort authoritativeContextPort;
    @Resource
    private MesProEdhrFourMaterialGateService fourMaterialGateService;
    @Resource
    private MesProEdhrNonconformanceReviewService nonconformanceReviewService;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private MesProEdhrDeviationService deviationService;
    @Resource
    private MesProBatchRecordExecutionSignatureService executionSignatureService;

    @Override
    public PageResult<MesProEdhrReleaseRespVO> getPage(MesProEdhrReleasePageReqVO reqVO) {
        boolean history = hasReleaseTransactionFilter(reqVO);
        var query = releaseTransactionMapper.buildReleaseListQuery(reqVO, history);
        var access = new LambdaQueryWrapperX<MesProEdhrBatchExecutionDO>();
        access.setParamAlias("access");
        cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesMarketReleaseHandoverMapper.readable(access, "b.id");
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        long total = releaseTransactionMapper.countReleaseList(tenantId, history, query, access);
        if (total == 0) return new PageResult<>(List.of(), 0L);
        long offset = (long) (reqVO.getPageNo() - 1) * reqVO.getPageSize();
        var rows = releaseTransactionMapper.selectReleaseList(tenantId, history, query, access,
                offset, reqVO.getPageSize());
        if (rows.isEmpty()) return new PageResult<>(List.of(), total);
        var batchById = batchExecutionMapper.selectBatchIds(rows.stream()
                .map(MesProEdhrReleaseTransactionMapper.ReleaseListRow::getBatchExecutionId).distinct().toList()).stream()
                .collect(Collectors.toMap(MesProEdhrBatchExecutionDO::getId, Function.identity()));
        var transactionIds = rows.stream().map(MesProEdhrReleaseTransactionMapper.ReleaseListRow::getReleaseTransactionId)
                .filter(Objects::nonNull).distinct().toList();
        var transactionById = releaseTransactionMapper.selectListByIds(transactionIds).stream()
                .collect(Collectors.toMap(MesProEdhrReleaseTransactionDO::getId, Function.identity()));
        List<MesProEdhrReleaseRespVO> list = rows.stream().map(row -> {
            var batch = batchById.get(row.getBatchExecutionId());
            var transaction = transactionById.get(row.getReleaseTransactionId());
            if (batch == null || (row.getReleaseTransactionId() != null && transaction == null)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
            }
            return toResp(batch, transaction);
        }).toList();
        return new PageResult<>(list, total);
    }

    private boolean hasReleaseTransactionFilter(MesProEdhrReleasePageReqVO reqVO) {
        return StrUtil.isNotBlank(reqVO.getDhrStatus())
                || StrUtil.isNotBlank(reqVO.getInspectionStatus())
                || (StrUtil.isNotBlank(reqVO.getReleaseStatus())
                && !STATUS_PRECHECK_REQUIRED.equals(reqVO.getReleaseStatus()));
    }

    @Override
    public MesProEdhrReleaseRespVO get(Long id) {
        MesProEdhrReleaseTransactionDO transaction = releaseTransactionMapper.selectById(id);
        if (transaction == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        var result = toResp(batch, transaction);
        result.setOrderExceptions(result.getActiveOrderId() == null ? List.of()
                : orderExceptionReader.read(batch.getId(), result.getActiveOrderId(), batch.getWorkOrderId()));
        if (transaction.getReleaseDecisionId() != null) {
            var decision = releaseDecisionMapper.selectById(transaction.getReleaseDecisionId());
            result.setSignedDossierManifestJson(signedDossierReader.read(decision, transaction.getId(), batch.getId(),
                    cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId()));
        }
        return result;
    }

    @Resource private cn.iocoder.yudao.module.system.api.permission.PermissionApi negativeDecisionPermissions;
    @Resource private cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcReleaseCorrectionService marketCorrectionService;

    private void requireNegativePermission(MesReleaseFinalizationCommand command, String permission) {
        if (!negativeDecisionPermissions.hasAnyPermissions(command.getActorUserId(), permission)) throw new cn.iocoder.yudao.framework.common.exception.ServiceException(403, "无上市放行负向决定权限");
    }

    private MesProductionReleaseManagerApprovalResult prepareManagedNegative(MesReleaseFinalizationCommand command) {
        if (!managerApprovalService.isManagedReleaseTransaction(command.getReleaseTransactionId())) return null;
        var prepared = managerApprovalService.prepareNegativeDecision(command);
        var app = prepared.getApplication();
        command.setReleaseApplicationId(app.getId()).setActiveOrderId(app.getActiveOrderId());
        return prepared;
    }

    private void completeManagedNegative(MesReleaseFinalizationCommand command,
            MesProductionReleaseManagerApprovalResult prepared, MesProEdhrReleaseTransactionDO transaction) {
        if (prepared == null) return;
        boolean rejected = command.getAction() == MesReleaseFinalizationAction.REJECT;
        managerApprovalService.completeNegativeDecision(prepared,
                rejected ? "MARKET_RELEASE_REJECTED" : "MARKET_RELEASE_WITHDRAWN");
        if (rejected) {
            var request = new cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewCreateReqVO();
            request.setActiveOrderId(prepared.getApplication().getActiveOrderId());
            request.setBatchExecutionId(transaction.getBatchExecutionId());
            request.setQaReviewerUserId(command.getQaReviewerUserId());
            request.setNonconformanceReason(command.getDecisionReason());
            request.setRemark("上市放行不予批准；原放行事务:" + transaction.getId());
            var review = nonconformanceReviewService.createFromMarketReleaseRejection(
                    request, transaction.getId(), command.getSignatureId());
            if (review == null || review.getId() == null || review.getId() <= 0
                    || !Objects.equals(review.getActiveOrderId(), request.getActiveOrderId())
                    || !Objects.equals(review.getBatchExecutionId(), transaction.getBatchExecutionId())
                    || !Objects.equals(review.getWorkOrderId(), prepared.getApplication().getWorkOrderId())
                    || !Objects.equals(review.getQaReviewerUserId(), command.getQaReviewerUserId())
                    || !"ACTIVE_ORDER".equals(review.getSourceType())
                    || !Objects.equals(review.getSourceId(), request.getActiveOrderId())
                    || !MesProEdhrNonconformanceReviewService.STATUS_PENDING_REVIEW.equals(review.getReviewStatus()))
                throw new IllegalStateException("上市拒绝未取得同一正式订单及批次的QA处置交接回执");
        } else {
            Long correctionTask = marketCorrectionService.create(prepared.getApplication(), command.getActorUserId(), command.getDecisionReason());
            if (correctionTask == null || correctionTask <= 0)
                throw new IllegalStateException("上市撤回未取得原申请人的正式补正任务回执");
        }
    }

    private MesProEdhrReleaseRespVO finalizeReject(MesReleaseFinalizationCommand command) {
        requireTransactionForUpdate(command.getReleaseTransactionId());
        requireNegativePermission(command, "mes:pro-edhr-release:reject");
        String idempotencyKey = requireIdempotencyKey(command.getIdempotencyKey());
        String reason = requireReason(command.getDecisionReason());
        Long actorUserId = requireFinalizationActor(command);
        String finalizationPayloadHash = finalizationPayloadHash(command);
        MesProEdhrReleaseTransactionEventDO existingEvent =
                releaseTransactionEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKeyForUpdate(
                        command.getReleaseTransactionId(), EVENT_TYPE_REJECT, idempotencyKey);
        if (existingEvent != null) {
            requireSameFinalizationPayload(existingEvent, finalizationPayloadHash);
            MesProEdhrReleaseTransactionDO replay = requireTransactionForUpdate(command.getReleaseTransactionId());
            return toResp(requireBatchExecution(replay.getBatchExecutionId()), replay);
        }

        MesProductionReleaseManagerApprovalResult negative = prepareManagedNegative(command);
        reportManagementSummaryService.lockProductionEventsByReleaseTransactionId(
                command.getReleaseTransactionId());
        MesProEdhrReleaseTransactionDO transaction = requireTransactionForUpdate(
                command.getReleaseTransactionId());
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        String fromStatus = transaction.getReleaseStatus();
        LocalDateTime occurredAt = now();
        MesProEdhrWorkTaskDO approvalTask = null;
        if (STATUS_PRECHECK_PASSED.equals(fromStatus)) {
            requirePrecheckPassed(transaction);
            requireReleaseOwner(batch, actorUserId);
        } else if (STATUS_PENDING_APPROVAL.equals(fromStatus)) {
            approvalTask = negative == null ? workTaskService.validateReleaseApprovalTask(null, transaction.getId())
                    : negative.getWorkTask();
            if (approvalTask == null || approvalTask.getId() == null) {
                throw exception(PRO_EDHR_RELEASE_SIGNOFF_REQUIRED);
            }
        } else {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }

        if (negative != null) {
            Long signature = executionSignatureService.recordBatchActionSignature(actorUserId, batch.getId(),
                    requireReleaseSignaturePassword(command.getNegativeDecisionPassword()), reason,
                    "MARKET_RELEASE_REJECT", "不予上市放行", finalizationPayloadHash);
            if (signature == null || signature <= 0) throw new IllegalStateException("不予放行电子签名未取得正式回执");
            command.setSignatureId(signature).setSignoffEvidenceHash(finalizationPayloadHash);
        }
        GxpAuditStateEnvelope auditBefore = releaseTerminalState(transaction);
        persistNegativeTransaction(transaction, new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId()).setReleaseStatus(STATUS_REJECTED)
                .setRejectedBy(actorUserId).setRejectedAt(occurredAt).setRejectReason(reason), negative);
        transaction = releaseTransactionMapper.selectById(transaction.getId());
        MesProEdhrReleaseDecisionDO decision = recordFinalizationDecision(command, transaction,
                STATUS_REJECTED, finalizationPayloadHash, command.getSignoffEvidenceHash(), reason, occurredAt);
        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash));
        transaction.setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash);
        if (approvalTask != null) {
            workTaskService.completeReleaseApprovalTask(approvalTask.getId(), transaction.getId(), "REJECT", reason);
        }
        completeManagedNegative(command, negative, transaction);
        recordTransactionEvent(transaction, EVENT_TYPE_REJECT, fromStatus, STATUS_REJECTED,
                actorUserId, reason, null, idempotencyKey, command.getSignoffEvidenceHash(), occurredAt, finalizationPayloadHash);
        recordTerminalOperationAudit(batch, transaction, EVENT_TYPE_REJECT, fromStatus, STATUS_REJECTED,
                actorUserId, reason, null, idempotencyKey, null, occurredAt);
        appendReleaseTerminalAudit(batch, transaction, decision, auditBefore,
                "mes.market-release.reject", "finalizeReject", reason);
        return toResp(requireBatchExecution(batch.getId()), transaction);
    }

    private MesProEdhrReleaseRespVO finalizeWithdraw(MesReleaseFinalizationCommand command) {
        MesProEdhrReleaseTransactionDO observed = requireWithdrawalTransaction(command);
        requireNegativePermission(command, "mes:pro-edhr-release:withdraw");
        String idempotencyKey = requireIdempotencyKey(command.getIdempotencyKey());
        String reason = requireReason(command.getDecisionReason());
        Long actorUserId = requireFinalizationActor(command);
        String finalizationPayloadHash = finalizationPayloadHash(command);
        MesProEdhrReleaseTransactionEventDO existingEvent =
                releaseTransactionEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKeyForUpdate(
                        command.getReleaseTransactionId(), EVENT_TYPE_WITHDRAW, idempotencyKey);
        if (existingEvent != null) {
            requireSameFinalizationPayload(existingEvent, finalizationPayloadHash);
            MesProEdhrReleaseTransactionDO replay = requireWithdrawalTransaction(command);
            return toResp(requireBatchExecution(replay.getBatchExecutionId()), replay);
        }

        // Preserve same-key replay above, but reject a stale page before preparing a new decision.
        requirePendingApproval(observed);
        MesProductionReleaseManagerApprovalResult negative = prepareManagedNegative(command);
        reportManagementSummaryService.lockProductionEventsByReleaseTransactionId(
                command.getReleaseTransactionId());
        MesProEdhrReleaseTransactionDO transaction = requireWithdrawalTransaction(command);
        requirePendingApproval(transaction);
        String fromStatus = transaction.getReleaseStatus();
        LocalDateTime occurredAt = now();

        GxpAuditStateEnvelope auditBefore = releaseTerminalState(transaction);
        persistNegativeTransaction(transaction, new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId()).setReleaseStatus(STATUS_WITHDRAWN)
                .setWithdrawnBy(actorUserId).setWithdrawnAt(occurredAt).setWithdrawReason(reason), negative);
        transaction = releaseTransactionMapper.selectById(transaction.getId());
        MesProEdhrReleaseDecisionDO decision = recordFinalizationDecision(command, transaction,
                STATUS_WITHDRAWN, finalizationPayloadHash, null, reason, occurredAt);
        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash));
        transaction.setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash);
        workTaskService.cancelReleaseApprovalTask(transaction.getId(), reason);
        completeManagedNegative(command, negative, transaction);
        recordTransactionEvent(transaction, EVENT_TYPE_WITHDRAW, fromStatus, STATUS_WITHDRAWN,
                actorUserId, reason, null, idempotencyKey, null, occurredAt, finalizationPayloadHash);
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        recordTerminalOperationAudit(batch, transaction, EVENT_TYPE_WITHDRAW, fromStatus, STATUS_WITHDRAWN,
                actorUserId, reason, null, idempotencyKey, null, occurredAt);
        appendReleaseTerminalAudit(batch, transaction, decision, auditBefore,
                "mes.market-release.withdraw", "finalizeWithdraw", reason);
        return toResp(batch, transaction);
    }

    /** PQC 撤销使尚未决定的上市审批失效，不生成原申请人的上市补正任务。 */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public void withdrawPendingMarketForPqc(MesProcessPoolActiveOrderReleaseApplicationDO app,
                                            MesProEdhrBatchExecutionDO batch, Long actor, String reason) {
        requirePqcMarketWithdrawalContext(app, actor, SecurityFrameworkUtils.getLoginUserId());
        reportManagementSummaryService.lockProductionEventsByReleaseTransactionId(app.getReleaseTransactionId());
        var tx = requireTransactionForUpdate(app.getReleaseTransactionId());
        requirePendingApproval(tx);
        var task = workTaskMapper.selectByIdAndTenantForUpdate(app.getReleaseApprovalWorkTaskId(), app.getTenantId());
        cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseSignoffService
                .requireBinding(task, app, tx, batch);
        if (tx.getVersion() == null || tx.getReleaseDecisionId() != null || tx.getApprovedAt() != null
                || tx.getApprovalSignatureId() != null || Boolean.TRUE.equals(task.getDeleted())
                || !java.util.List.of("TODO", "DOING", "OVERDUE").contains(task.getStatus())) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        var key = "PQC_REVOKE:" + app.getId();
        var command = new MesReleaseFinalizationCommand().setAction(MesReleaseFinalizationAction.WITHDRAW)
                .setOrigin(MesReleaseOrigin.ACTIVE_ORDER).setActiveOrderId(app.getActiveOrderId())
                .setReleaseApplicationId(app.getId()).setReleaseTransactionId(tx.getId()).setBatchExecutionId(batch.getId())
                .setWorkTaskId(task.getId()).setExpectedVersion(tx.getVersion()).setActorUserId(actor)
                .setIdempotencyKey(key).setDecisionReason(reason);
        var hash = finalizationPayloadHash(command);
        var at = now();
        persistNegativeTransaction(tx, new MesProEdhrReleaseTransactionDO().setId(tx.getId())
                        .setReleaseStatus(STATUS_WITHDRAWN).setWithdrawnBy(actor).setWithdrawnAt(at).setWithdrawReason(reason),
                new MesProductionReleaseManagerApprovalResult().setApplication(app).setReleaseTransaction(tx)
                        .setBatchExecution(batch).setWorkTask(task));
        var withdrawn = releaseTransactionMapper.selectById(tx.getId());
        var decision = recordFinalizationDecision(command, withdrawn, STATUS_WITHDRAWN, hash, null, reason, at);
        if (decision.getId() == null || releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(tx.getId()).setReleaseDecisionId(decision.getId()).setFinalizationPayloadHash(hash)) != 1) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        workTaskService.cancelReleaseApprovalTaskById(task.getId(), reason);
        if (!"CANCELED".equals(workTaskMapper.selectById(task.getId()).getStatus())) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        recordTransactionEvent(withdrawn, EVENT_TYPE_WITHDRAW, STATUS_PENDING_APPROVAL, STATUS_WITHDRAWN,
                actor, reason, null, key, null, at, hash);
    }

    static void requirePqcMarketWithdrawalContext(MesProcessPoolActiveOrderReleaseApplicationDO app,
            Long actor, Long sessionActor) {
        if (app == null || !"MANAGER_RELEASE_PENDING".equals(app.getApplicationStatus())
                || !"APPROVE".equals(app.getPqcDecision()) || app.getPqcDecidedBy() == null
                || app.getPqcDecidedAt() == null || actor == null || !actor.equals(sessionActor)
                || app.getReleaseTransactionId() == null || app.getReleaseApprovalWorkTaskId() == null) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
    }

    private void persistNegativeTransaction(MesProEdhrReleaseTransactionDO current,
            MesProEdhrReleaseTransactionDO patch, MesProductionReleaseManagerApprovalResult managed) {
        int updated;
        if (managed == null) updated = releaseTransactionMapper.updateById(patch);
        else updated = releaseTransactionMapper.update(patch.setVersion(Math.addExact(current.getVersion(), 1)),
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MesProEdhrReleaseTransactionDO>()
                        .eq(MesProEdhrReleaseTransactionDO::getId, current.getId())
                        .eq(MesProEdhrReleaseTransactionDO::getVersion, current.getVersion())
                        .eq(MesProEdhrReleaseTransactionDO::getReleaseStatus, STATUS_PENDING_APPROVAL));
        if (updated != 1) throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
    }

    private MesProEdhrReleaseTransactionDO requireWithdrawalTransaction(MesReleaseFinalizationCommand command) {
        var observed = releaseTransactionMapper.selectById(command.getReleaseTransactionId());
        if (observed == null) throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        var application = resolveReleaseApplication(observed);
        if (application == null) return requireTransactionForUpdate(command.getReleaseTransactionId());
        if (!Objects.equals(application.getAppliedBy(), command.getActorUserId()))
            throw new IllegalArgumentException("仅原申请人可撤回上市放行申请");
        var batch = batchExecutionMapper.selectByTenantIdAndIdForUpdate(TenantContextHolder.getRequiredTenantId(), observed.getBatchExecutionId());
        if (batch == null) throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        var locked = releaseTransactionMapper.selectByIdForUpdate(observed.getId());
        if (locked == null || !Objects.equals(locked.getBatchExecutionId(), batch.getId()))
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        return locked;
    }

    private Long requireFinalizationActor(MesReleaseFinalizationCommand command) {
        if (command.getActorUserId() == null) {
            throw exception(UNAUTHORIZED);
        }
        return command.getActorUserId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO precheck(MesProEdhrReleasePrecheckReqVO reqVO) {
        gxpAuditService.acquireLedgerLock();
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        MesProEdhrReleaseTransactionDO existingTransaction = null;
        if (reqVO.getReleaseTransactionId() != null) {
            existingTransaction = requireTransaction(reqVO.getReleaseTransactionId());
            if (existingTransaction == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
            }
        }
        Long batchExecutionId = existingTransaction == null ? reqVO.getBatchExecutionId() : existingTransaction.getBatchExecutionId();
        MesProEdhrBatchExecutionDO batch = lockBatchForContentMutation(batchExecutionId);
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "PQC放行");
        MesProEdhrReleaseTransactionDO transaction = existingTransaction == null
                || STATUS_REJECTED.equals(existingTransaction.getReleaseStatus())
                ? releaseTransactionMapper.selectCurrentByBatchExecutionId(batch.getId()) : existingTransaction;
        if (transaction != null) {
            if (transaction != null) {
                transaction = releaseTransactionMapper.selectByIdForUpdate(transaction.getId());
                if (transaction == null) {
                    throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
                }
            }
            requirePrecheckEditable(transaction);
        }
        GxpAuditStateEnvelope auditBefore = releasePreparationState(transaction);
        boolean firstPrecheck = transaction == null;
        if (transaction == null) {
            transaction = buildInitialTransaction(batch);
            releaseTransactionMapper.insert(transaction);
        }
        String fromStatus = transaction.getReleaseStatus();

        releaseCheckItemMapper.closeOpenByReleaseTransactionId(transaction.getId());
        LocalDateTime checkedAt = now();
        MesProEdhrFourMaterialGateResult fourMaterialGate = fourMaterialGateService.evaluate(batch.getId());
        List<MesProEdhrReleaseCheckItemDO> checkItems = persistFormalPrecheckItems(transaction.getId(), batch, checkedAt, fourMaterialGate);

        int failedCount = (int) checkItems.stream()
                .filter(this::isFailedCheck)
                .count();
        int blockingCount = (int) checkItems.stream()
                .filter(item -> CHECK_RESULT_BLOCKER.equals(item.getCheckResult())
                        || SEVERITY_BLOCKER.equals(item.getSeverity()))
                .count();
        String releaseStatus = failedCount == 0 ? STATUS_PRECHECK_PASSED : STATUS_PRECHECK_FAILED;
        Map<String, Object> snapshot =
                buildSnapshot(batch, checkItems, releaseStatus, checkedAt, fourMaterialGate.manifestHash());
        String precheckSnapshotJson = JSON.toJSONString(snapshot);

        transaction = new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setDhrStatus(resultOf(checkItems, CHECK_DHR_COMPLETENESS))
                .setInspectionStatus(resultOf(checkItems, CHECK_INSPECTION_RESULT))
                .setDeviationStatus(resultOf(checkItems, CHECK_DEVIATION_CLOSED))
                .setReworkStatus(resultOf(checkItems, CHECK_REWORK_CLOSED))
                .setScrapStatus(resultOf(checkItems, CHECK_SCRAP_RECORDED))
                .setInventoryStatus(resultOf(checkItems, CHECK_INVENTORY_CONSISTENCY))
                .setReleaseStatus(releaseStatus)
                .setRequiredCheckCount(checkItems.size())
                .setFailedCheckCount(failedCount)
                .setBlockingCheckCount(blockingCount)
                .setLastPrecheckAt(checkedAt)
                .setPrecheckSnapshotJson(precheckSnapshotJson);
        releaseTransactionMapper.updateById(transaction);
        MesProEdhrReleaseTransactionDO updatedTransaction = releaseTransactionMapper.selectById(transaction.getId());
        Long actorUserId = currentAuditActorUserId();
        String idempotencyKey = buildPrecheckIdempotencyKey(updatedTransaction, checkedAt);
        String precheckSnapshotHash = hashReleaseAuditPayload(precheckSnapshotJson);
        recordPrecheckTransactionEvent(updatedTransaction, fromStatus, releaseStatus, actorUserId, idempotencyKey,
                precheckSnapshotHash, checkItems, checkedAt);
        recordPrecheckOperationAudit(batch, updatedTransaction, fromStatus, releaseStatus, actorUserId,
                idempotencyKey, precheckSnapshotHash, checkItems, precheckSnapshotJson, checkedAt);
        appendReleasePreparationAudit(batch, updatedTransaction, auditBefore,
                firstPrecheck ? "mes.market-release.precheck-create" : "mes.market-release.precheck",
                "precheck", idempotencyKey, "放行预检");
        return toResp(batch, updatedTransaction);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO submit(MesProEdhrReleaseSubmitReqVO reqVO) {
        gxpAuditService.acquireLedgerLock();
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        String idempotencyKey = requireIdempotencyKey(reqVO.getIdempotencyKey());
        MesProEdhrReleaseTransactionEventDO existingEvent =
                releaseTransactionEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                        reqVO.getReleaseTransactionId(), EVENT_TYPE_SUBMIT, idempotencyKey);
        if (existingEvent != null) {
            var selected = SignatureBusinessTime.fromRequest(existingEvent.getOccurredAt());
            var snapshot = JSON.parseObject(existingEvent.getEventSnapshotJson());
            if (!Objects.equals(snapshot.getString("businessOccurredAt"), selected == null ? null : selected.toString())) {
                throw exception(cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_DUPLICATE_IDEMPOTENCY_KEY);
            }
            submissionMaterials.requireReplay(TenantContextHolder.getRequiredTenantId(), reqVO.getReleaseTransactionId(), idempotencyKey, "submit", SecurityFrameworkUtils.getLoginUserId(), existingEvent, StrUtil.blankToDefault(StrUtil.trim(reqVO.getSubmitReason()), "负责人电子签名放行"));
            return get(reqVO.getReleaseTransactionId());
        }

        MesProEdhrReleaseTransactionDO transaction = requireTransactionForUpdate(reqVO.getReleaseTransactionId());
        requirePrecheckPassed(transaction);
        requirePrecheckMaterialManifestCurrent(transaction);
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "PQC放行");
        String fromStatus = transaction.getReleaseStatus();
        Long actorUserId = SecurityFrameworkUtils.getLoginUserId();
        requireReleaseOwner(batch, actorUserId);
        GxpAuditStateEnvelope auditBefore = releaseSubmissionState(transaction);
        String password = requireReleaseSignaturePassword(reqVO.getPassword());
        String reason = StrUtil.blankToDefault(StrUtil.trim(reqVO.getSubmitReason()), "负责人电子签名放行");
        var signature = executionSignatureService.recordReleaseSubmission(actorUserId, batch.getId(),
                transaction.getId(), password, reason, idempotencyKey);
        if (signature == null || signature.signatureId() == null || signature.signatureId() <= 0
                || signature.signedAt() == null || StrUtil.isBlank(signature.evidenceHash())) {
            throw exception(PRO_EDHR_RELEASE_SIGNOFF_REQUIRED);
        }
        LocalDateTime occurredAt = signature.signedAt();
        MesProEdhrWorkTaskDO approvalTask = workTaskService.createReleaseApprovalTaskAfterSubmit(transaction, batch);
        if (approvalTask == null || approvalTask.getId() == null) {
            throw exception(PRO_EDHR_RELEASE_SIGNOFF_REQUIRED);
        }

        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setReleaseStatus(STATUS_PENDING_APPROVAL)
                .setSubmitIdempotencyKey(idempotencyKey)
                .setSubmittedBy(actorUserId)
                .setSubmittedAt(occurredAt));
        transaction = releaseTransactionMapper.selectById(transaction.getId());
        MesProEdhrReleaseTransactionEventDO submission = recordTransactionEvent(transaction, EVENT_TYPE_SUBMIT, fromStatus, STATUS_PENDING_APPROVAL,
                actorUserId, reason, null, idempotencyKey, signature.evidenceHash(), occurredAt, null, signature);
        recordTerminalOperationAudit(batch, transaction, EVENT_TYPE_SUBMIT, fromStatus, STATUS_PENDING_APPROVAL,
                actorUserId, reason, null, idempotencyKey, signature.evidenceHash(), occurredAt);
        appendSubmissionMaterialAudit(batch, transaction, auditBefore, submission, approvalTask.getId(), "submit", idempotencyKey, reason);
        return toResp(batch, transaction).setReleaseApprovalWorkTaskId(approvalTask.getId());
    }

    @Override
    public void preflightApprovalCenterReview(Long actorUserId, Long workTaskId) {
        readApprovalReviewGraph(actorUserId, workTaskId);
    }

    @Override
    public ApprovalIdentity resolveApprovalContentIdentity(Long actorUserId, Long workTaskId) {
        ApprovalReviewGraph graph = readApprovalReviewGraph(actorUserId, workTaskId);
        // Only this new return contract requires a positive tenant; legacy preflight is unchanged.
        if (graph.tenantId() <= 0) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return new ApprovalIdentity(graph.tenantId(), ApprovalModuleCode.EDHR.name(), "EDHR_WORK_TASK",
                String.valueOf(graph.task().getId()), null, graph.task().getBusinessScopeType(),
                String.valueOf(graph.transaction().getId()));
    }

    /** One checked graph per call, never reused as a later submission authorization. */
    private ApprovalReviewGraph readApprovalReviewGraph(Long actorUserId, Long workTaskId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (TenantContextHolder.isIgnore()) {
            throw new IllegalStateException("APPROVAL_REVIEW_TENANT_REQUIRED: EDHR");
        }
        if (actorUserId == null || !Objects.equals(actorUserId, SecurityFrameworkUtils.getLoginUserId())) {
            throw exception(UNAUTHORIZED);
        }
        if (workTaskId == null || workTaskId <= 0) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        // These mapper reads remain subject to the required tenant interceptor.
        MesProEdhrWorkTaskDO task = workTaskService.validateReleaseApprovalTask(workTaskId, null);
        if (task == null || task.getId() == null || task.getId() <= 0
                || !Objects.equals(task.getId(), workTaskId)
                || task.getBusinessScopeId() == null || task.getBusinessScopeId() <= 0
                || task.getBatchExecutionId() == null || task.getBatchExecutionId() <= 0
                || task.getWorkOrderId() == null || task.getWorkOrderId() <= 0) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        MesProEdhrReleaseTransactionDO transaction = requireTransaction(task.getBusinessScopeId());
        if (transaction.getId() == null || transaction.getId() <= 0
                || !Objects.equals(transaction.getId(), task.getBusinessScopeId())
                || transaction.getBatchExecutionId() == null || transaction.getBatchExecutionId() <= 0
                || !Objects.equals(transaction.getBatchExecutionId(), task.getBatchExecutionId())
                || transaction.getWorkOrderId() == null || transaction.getWorkOrderId() <= 0
                || !Objects.equals(transaction.getWorkOrderId(), task.getWorkOrderId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        if (batch.getId() == null || batch.getId() <= 0
                || !Objects.equals(batch.getTenantId(), tenantId)
                || !Objects.equals(batch.getId(), transaction.getBatchExecutionId())
                || !Objects.equals(batch.getId(), task.getBatchExecutionId())
                || batch.getWorkOrderId() == null || batch.getWorkOrderId() <= 0
                || !Objects.equals(task.getWorkOrderId(), batch.getWorkOrderId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        requirePendingApproval(transaction);
        lifecycleGuard.requireReleaseAllowed(batch.getId());
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "上市放行");
        if (MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE.equals(task.getResponsibilitySourceKey())
                || managerApprovalService.isManagedReleaseTransaction(transaction.getId())) {
            managerApprovalService.preflightApprovalCenterReview(actorUserId, task, transaction, batch);
        }
        return new ApprovalReviewGraph(tenantId, task, transaction, batch);
    }

    private record ApprovalReviewGraph(Long tenantId, MesProEdhrWorkTaskDO task,
            MesProEdhrReleaseTransactionDO transaction, MesProEdhrBatchExecutionDO batch) {}

    // 完工回填会先锁报工，再写完成记录并触发活跃订单汇总。上市也须在写申请、关单前锁定来源。
    private List<MesProProcessPoolEventDO> lockReportSources(Long releaseTransactionId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var applications = releaseApplicationMapper.selectListByReleaseTransactionId(releaseTransactionId);
        if (applications.size() != 1 || applications.get(0).getActiveOrderId() == null) {
            throw new IllegalStateException("MANAGED_APPLICATION_REQUIRED");
        }
        Long orderId = applications.get(0).getActiveOrderId();
        var order = approvalActiveOrders.selectByIdForUpdate(orderId);
        if (order == null || !Objects.equals(order.getId(), orderId) || !Objects.equals(order.getTenantId(), tenantId)) {
            throw new IllegalStateException("APPROVAL_ACTIVE_ORDER_REQUIRED");
        }
        return reportManagementSummaryService.lockReleaseReports(List.of(orderId));
    }

    @Override
    public cn.iocoder.yudao.module.mes.approval.content.MesEdhrApprovalFinalizationGraph readForApproval(Long workTaskId, Long actorId, boolean locked) {
        ApprovalReviewDiagnostics.checkpoint("TASK_AND_RELEASE_AUTHORITY");
        ApprovalReviewGraph observed = readApprovalReviewGraph(actorId, workTaskId);
        if (locked) {
            ApprovalReviewDiagnostics.checkpoint("LOCK_AND_RECHECK_TASK");
            gxpAuditService.acquireLedgerLock();
            approvalAuthority.lockTenantApprovalAuthority(observed.tenantId());
            if (managerApprovalService.isManagedReleaseTransaction(observed.transaction().getId())) {
                ApprovalReviewDiagnostics.checkpoint("LOCK_REPORT_SOURCES");
                lockReportSources(observed.transaction().getId());
            }
            batchExecutionMapper.selectByTenantIdAndIdForUpdate(observed.tenantId(), observed.batch().getId());
            requireTransactionForUpdate(observed.transaction().getId());
            workTaskMapper.selectByIdAndTenantForUpdate(workTaskId, observed.tenantId());
            observed = readApprovalReviewGraph(actorId, workTaskId);
        }
        ApprovalReviewDiagnostics.checkpoint("RESOLVE_RELEASE_ORIGIN");
        boolean managed = managerApprovalService.isManagedReleaseTransaction(observed.transaction().getId());
        var origins = batchExecutionOriginMapper.selectListByBatchExecutionId(observed.batch().getId());
        if (origins == null || origins.size() != 1) throw new IllegalStateException("APPROVAL_SOURCE_ORIGIN_NOT_UNIQUE");
        var origin = origins.get(0);
        ApprovalReviewDiagnostics.checkpoint("TRACE_SOURCE_PRECHECK");
        var source = batchTraceabilityService.resolveSourcePrecheck(new MesProEdhrBatchTraceSourcePrecheckCommand().setBatchExecutionId(observed.batch().getId()));
        if (!Objects.equals(origin.getTenantId(), observed.tenantId()) || !Objects.equals(origin.getSourceSnapshotHash(), source.getSourceSnapshotHash()))
            throw new IllegalStateException("APPROVAL_SOURCE_ORIGIN_MISMATCH");
        if (!"ACTIVE_ORDER_COMPLETION".equals(origin.getEntryType())) {
            throw new IllegalStateException("独立凭证功能已删除，请使用活跃订单完工来源");
        }
        ApprovalReviewDiagnostics.checkpoint("VERIFY_COMPLETION_CREATION");
        MesEdhrSourceCreationEvidence provenance = sourceCreation.requireCompletionCreation(
                observed.tenantId(), origin.getCompletionBackfillReceiptId());
        ApprovalReviewDiagnostics.checkpoint("VERIFY_PQC_AND_ASSIGNMENT");
        var selection = materialSelection.requireCurrentVerified(observed.tenantId(), observed.transaction(), observed.task(), managed);
        ApprovalReviewDiagnostics.checkpoint("VERIFY_APPLICATION_AND_ORDER");
        var applications = releaseApplicationMapper.selectListByReleaseTransactionId(observed.transaction().getId());
        if (managed && (applications == null || applications.size() != 1)) throw new IllegalStateException("MANAGED_APPLICATION_REQUIRED");
        Long applicationId = managed ? applications.get(0).getId() : null;
        var active = origin.getActiveOrderId() == null ? null : approvalActiveOrders.selectById(origin.getActiveOrderId());
        if (origin.getActiveOrderId() != null && (active == null || active.getVersion() == null || !Objects.equals(active.getTenantId(), observed.tenantId())))
            throw new IllegalStateException("APPROVAL_ACTIVE_ORDER_REQUIRED");
        return new cn.iocoder.yudao.module.mes.approval.content.MesEdhrApprovalFinalizationGraph(observed.tenantId(), observed.task(),
                observed.transaction(), observed.batch(), managed, origin, source, selection.materialFact(), provenance,
                applicationId, active == null ? null : active.getVersion().longValue(), selection.activeOrderFact());
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY, rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO approveFromCenter(cn.iocoder.yudao.module.mes.approval.content.EdhrCenterReviewCommand c) {
        return ApprovalReviewDiagnostics.observe("MARKET_RELEASE_CENTER", c == null ? null : c.getActorId(), c == null ? null : c.getIdempotencyKey(), c == null ? null : c.getPrepareId(), c == null ? null : String.valueOf(c.getWorkTaskId()), diagnostic -> {
        if (c == null || c.getSignatureId() == null || c.getSignatureId() <= 0 || c.getCenterReceiptId() == null || c.getCenterReceiptId() <= 0
                || c.getSignatureCreationEventId() == null || c.getPrepareId() == null || c.getPrepareId().isBlank()
                || c.getCanonicalHash() == null || !c.getCanonicalHash().matches("[0-9a-f]{64}")
                || c.getReason() == null) throw new IllegalStateException("CENTER_TRUSTED_SIGNATURE_REQUIRED");
        diagnostic.stage("LOCK_RELEASE_GRAPH");
        var graph = readForApproval(c.getWorkTaskId(), c.getActorId(), true);
        diagnostic.references(graph.batch().getId(), graph.transaction().getId(), c.getSignatureId(), c.getCenterReceiptId());
        diagnostic.stage("VERIFY_CENTER_SIGNATURE_AND_CONTENT");
        if (!Objects.equals(graph.transaction().getVersion(), c.getExpectedVersion())) throw new IllegalStateException("CENTER_RELEASE_VERSION_CHANGED");
        if (!cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()) {
        var signatureEvent = approvalCreationEvents.requireVerifiedEvent(graph.tenantId(), c.getSignatureCreationEventId());
        if (!Objects.equals(signatureEvent.eventHash(), c.getSignatureCreationEventHash())
                || !"signature.record.create".equals(signatureEvent.columns().operationId())
                || !Objects.equals(signatureEvent.columns().actorId(), c.getActorId())) throw new IllegalStateException("CENTER_SIGNATURE_CREATION_MISMATCH");
        }
        var signature = centerSignatureFacts.requireVerifiedFact(c.getSignatureId());
        if (!Objects.equals(signature.auditEventId(), c.getSignatureCreationEventId())
                || !Objects.equals(signature.tenantId(), graph.tenantId()) || !Objects.equals(signature.actorId(), c.getActorId())
                || !Objects.equals(signature.subjectId(), "EDHR_RELEASE:" + graph.transaction().getId())
                || !Objects.equals(signature.subjectId(), c.getSubjectId()) || !Objects.equals(signature.subjectVersion(), c.getSubjectVersion())
                || !Objects.equals(signature.taskId(), c.getWorkTaskId().toString()) || !Objects.equals(signature.evidenceHash(), c.getEvidenceHash())
                || !"BPM".equals(signature.moduleCode()) || !"APPROVE".equals(signature.actionCode())
                || !"BPM_APPROVAL_TASK".equals(signature.subjectType()) || !"V2".equals(signature.verification().evidenceFormatVersion())
                || !Objects.equals(signature.reason(), c.getReason())) throw new IllegalStateException("CENTER_TYPED_SIGNATURE_MISMATCH");
        var signedContent = MesEdhrSourceOwnerIntegrity.strict(signature.canonicalContentJson());
        if (!signedContent.has("approvalContent") || !"APPROVE".equals(signedContent.path("action").asText())
                || !Objects.equals(signedContent.path("reason").asText(), c.getReason())) throw new IllegalStateException("CENTER_SIGNED_CONTENT_MISMATCH");
        String actualPreviewHash = cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson.hash(
                cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson.canonical(signedContent.get("approvalContent")));
        if (!Objects.equals(actualPreviewHash, c.getCanonicalHash())) throw new IllegalStateException("CENTER_PREPARE_CONTENT_MISMATCH");
        var origin = graph.origin();
        var approvalContent = signedContent.get("approvalContent");
        var command = new MesReleaseFinalizationCommand().setAction(MesReleaseFinalizationAction.APPROVE)
                .setReleaseTransactionId(graph.transaction().getId()).setBatchExecutionId(graph.batch().getId())
                .setWorkOrderId(graph.batch().getWorkOrderId()).setReleaseApplicationId(graph.applicationId())
                .setActorUserId(c.getActorId()).setWorkTaskId(c.getWorkTaskId()).setExpectedVersion(c.getExpectedVersion())
                .setIdempotencyKey(c.getIdempotencyKey()).setSignatureId(c.getSignatureId()).setSignoffEvidenceHash(c.getEvidenceHash())
                .setSignoffSubjectId(c.getSubjectId()).setApprovalOpinion(c.getReason()).setPasswordReauthenticated(true)
                .setMaterialGateRequired(graph.activeOrderFact()==null)
                .setSourceSnapshotHash(origin.getSourceSnapshotHash()).setEntryType(origin.getEntryType());
        command.setApprovalContentPolicyVersion(approvalContent.path("contentPolicyVersion").asText());
        if (EdhrReleaseContentVersions.hasSignedDossier(command.getApprovalContentPolicyVersion())) {
            command.setSignedDossierManifestJson(cn.iocoder.yudao.module.bpm.approval.content.ApprovalContentJson.canonical(
                    approvalContent.at("/finalization/materialManifest")));
        }
        if(graph.materialFact()!=null) command.setMaterialGateReceipt(graph.materialFact().ownerReceipt())
                .setMaterialGateReceiptId(graph.materialFact().ownerReceipt().getReceiptId())
                .setMaterialGateManifestHash(graph.materialFact().ownerReceipt().getManifestHash())
                .setMaterialGateSourceSnapshotHash(graph.materialFact().ownerReceipt().getSourceSnapshotHash());
        if ("ACTIVE_ORDER_COMPLETION".equals(origin.getEntryType())) command.setOrigin(MesReleaseOrigin.ACTIVE_ORDER)
                .setActiveOrderId(origin.getActiveOrderId()).setActiveOrderExpectedVersion(graph.activeOrderVersion().intValue())
                .setCompletionBackfillReceiptId(origin.getCompletionBackfillReceiptId().toString());
        else command.setOrigin(MesReleaseOrigin.valueOf(origin.getEntryType())).setIndependentPrerequisiteReceiptId(origin.getSourceCredentialId());
        diagnostic.stage("FINALIZE_RELEASE");
        return finalizeRelease(command);
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO approve(MesProEdhrReleaseApproveReqVO reqVO) {
        gxpAuditService.acquireLedgerLock();
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        String password = requireReleaseSignaturePassword(reqVO.getPassword());
        Long actorUserId = SecurityFrameworkUtils.getLoginUserId();
        if (actorUserId == null) {
            throw exception(UNAUTHORIZED);
        }
        MesProEdhrReleaseTransactionDO transaction = requireTransaction(reqVO.getReleaseTransactionId());
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        lifecycleGuard.requireReleaseAllowed(batch.getId());
        nonconformanceReviewService.ensureBatchNotFrozen(batch.getId(), "上市放行");
        String idempotencyKey = requireIdempotencyKey(reqVO.getIdempotencyKey());
        String signoffEvidenceHash = StrUtil.blankToDefault(
                StrUtil.trim(reqVO.getSignoffEvidenceHash()),
                DigestUtil.sha256Hex(String.join("|",
                        "MES_MARKET_RELEASE_SIGNATURE",
                        String.valueOf(reqVO.getReleaseTransactionId()),
                        String.valueOf(actorUserId),
                        idempotencyKey)));
        Long signatureId = null;
        if (isInlineMarketReleaseSignature(actorUserId, reqVO, signoffEvidenceHash)) {
            signatureId = executionSignatureService.recordMarketReleaseSignature(
                    actorUserId, transaction.getBatchExecutionId(), transaction.getId(),
                    password, reqVO.getApprovalOpinion());
        } else {
            adminUserApi.reauthenticateForSignature(actorUserId, password);
        }
        return finalizeRelease(new MesReleaseFinalizationCommand()
                .setReleaseTransactionId(reqVO.getReleaseTransactionId())
                .setAction(MesReleaseFinalizationAction.APPROVE)
                .setReleaseApplicationId(reqVO.getReleaseApplicationId())
                .setBatchExecutionId(reqVO.getBatchExecutionId())
                .setWorkOrderId(reqVO.getWorkOrderId())
                .setOrigin(reqVO.getOrigin())
                .setEntryType(reqVO.getEntryType())
                .setActiveOrderId(reqVO.getActiveOrderId())
                .setActiveOrderExpectedVersion(reqVO.getActiveOrderExpectedVersion())
                .setPickListBindingId(reqVO.getPickListBindingId())
                .setPickListId(reqVO.getPickListId())
                .setCompletionEventId(reqVO.getCompletionEventId())
                .setCompletionBackfillReceiptId(reqVO.getCompletionBackfillReceiptId())
                .setIndependentPrerequisiteReceiptId(reqVO.getIndependentPrerequisiteReceiptId())
                .setMaterialGateReceiptId(reqVO.getMaterialGateReceiptId())
                .setMaterialGateManifestHash(reqVO.getMaterialGateManifestHash())
                .setMaterialGateSourceSnapshotHash(reqVO.getMaterialGateSourceSnapshotHash())
                .setDualProgressCompleted(reqVO.getDualProgressCompleted())
                .setThreeBackfillsSucceeded(reqVO.getThreeBackfillsSucceeded())
                .setSourceRelation(reqVO.getSourceRelation())
                .setSourceSnapshotHash(reqVO.getSourceSnapshotHash())
                .setIdempotencyKey(idempotencyKey)
                .setWorkTaskId(reqVO.getWorkTaskId())
                .setExpectedVersion(reqVO.getExpectedVersion())
                .setSignoffEvidenceHash(signoffEvidenceHash)
                .setSignoffSubjectId(reqVO.getSignoffSubjectId())
                .setSignatureId(signatureId)
                .setApprovalOpinion(reqVO.getApprovalOpinion())
                .setPasswordReauthenticated(true)
                .setIndependentPrerequisiteReceipt(reqVO.getIndependentPrerequisiteReceipt())
                .setMaterialGateReceipt(reqVO.getMaterialGateReceipt())
                .setMaterialGateRequired(false));
    }

    private boolean isInlineMarketReleaseSignature(
            Long actorUserId, MesProEdhrReleaseApproveReqVO reqVO, String signoffEvidenceHash) {
        if (actorUserId == null || reqVO == null || reqVO.getReleaseTransactionId() == null
                || StrUtil.isNotBlank(reqVO.getSignoffSubjectId())
                || StrUtil.isBlank(signoffEvidenceHash)
                || StrUtil.isBlank(reqVO.getIdempotencyKey())) {
            return false;
        }
        String expectedHash = DigestUtil.sha256Hex(String.join("|",
                "MES_MARKET_RELEASE_SIGNATURE",
                String.valueOf(reqVO.getReleaseTransactionId()),
                String.valueOf(actorUserId),
                reqVO.getIdempotencyKey()));
        return Objects.equals(expectedHash, signoffEvidenceHash);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO finalizeRelease(MesReleaseFinalizationCommand command) {
        return ApprovalReviewDiagnostics.observe("MARKET_RELEASE_FINALIZE", SecurityFrameworkUtils.getLoginUserId(), command == null ? null : command.getIdempotencyKey(), null, command == null ? null : String.valueOf(command.getWorkTaskId()), diagnostic -> {
        if (command == null) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        if (command.getAction() == null) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        Long authenticatedActorUserId = SecurityFrameworkUtils.getLoginUserId();
        if (authenticatedActorUserId == null) {
            throw exception(UNAUTHORIZED);
        }
        diagnostic.observeTransaction();
        diagnostic.references(command.getBatchExecutionId(), command.getReleaseTransactionId(), command.getSignatureId(), null);
        diagnostic.stage("AUDIT_LEDGER_LOCK");
        gxpAuditService.acquireLedgerLock();
        diagnostic.stage("TENANT_AUTHORITY_LOCK");
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        command.setActorUserId(authenticatedActorUserId);
        if (command.getAction() == MesReleaseFinalizationAction.APPROVE) {
            diagnostic.stage("READ_RELEASE_AND_FREEZE_GATE");
            hydrateBatchExecutionIdFromReleaseTransaction(command);
            // This read only identifies an already-completed manager replay. Mutating approval is locked in
            // finalizeApproval after it locks the batch row, preserving the batch -> release lock order shared
            // with deviation creation.
            MesProEdhrReleaseTransactionDO current = requireTransaction(command.getReleaseTransactionId());
            nonconformanceReviewService.ensureBatchNotFrozen(command.getBatchExecutionId(), "上市放行");
            if (STATUS_RELEASED.equals(current.getReleaseStatus())
                    && managerApprovalService.isManagedReleaseTransaction(current.getId())) {
                var replay = managerApprovalService.prepareForFinalization(authenticatedActorUserId,
                        toManagerApprovalCommand(command));
                if (!replay.isReplayed()) {
                    throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
                }
                return toResp(replay.getBatchExecution(), replay.getReleaseTransaction());
            }
            diagnostic.stage("LIFECYCLE_GATE");
            lifecycleGuard.requireReleaseAllowed(command.getBatchExecutionId());
            diagnostic.stage("MATERIAL_GATE");
            MesProEdhrFourMaterialGateResult currentGate = command.isMaterialGateRequired()
                    ? fourMaterialGateService.requireMaterialsReady(command.getBatchExecutionId()) : null;
            diagnostic.stage("AUTHORITATIVE_EVIDENCE");
            diagnostic.businessReference("activeOrderId", command.getActiveOrderId());
            diagnostic.businessReference("applicationId", command.getReleaseApplicationId());
            MesReleaseFinalizationEvidence evidence = command.isMaterialGateRequired()
                    ? authoritativeContextPort.require(command)
                    : authoritativeContextPort.require(command);
            ApprovalReviewDiagnostics.checkpoint("APPLY_AUTHORITATIVE_EVIDENCE");
            hydrateFromAuthoritativeEvidence(command, evidence);
            if (currentGate != null
                    && !Objects.equals(currentGate.manifestHash(), command.getMaterialGateManifestHash())) {
                throw exception(PRO_EDHR_RELEASE_MATERIAL_MANIFEST_STALE);
            }
            diagnostic.stage("VALIDATE_FINALIZATION");
            var completionEvidence = evidence == null ? null : evidence.getCompletionBackfillReceipt();
            if (completionEvidence != null) {
                diagnostic.businessReference("verifiedMissingPick", completionEvidence.isVerifiedMissingPickList() ? 1 : 0);
            }
            MesReleaseFinalizationValidator.validate(command, evidence, java.time.Clock.systemUTC(),
                    command.isMaterialGateRequired());
            diagnostic.stage("WRITE_APPROVAL");
            return finalizeApproval(command, evidence);
        }
        diagnostic.stage("NEGATIVE_RELEASE_ACTION");
        return switch (command.getAction()) {
            case REJECT -> finalizeReject(command);
            case WITHDRAW -> finalizeWithdraw(command);
            case APPROVE -> throw new IllegalStateException("approve action must use approval finalizer");
        };
        });
    }

    private void hydrateBatchExecutionIdFromReleaseTransaction(MesReleaseFinalizationCommand command) {
        MesProEdhrReleaseTransactionDO transaction = requireTransaction(command.getReleaseTransactionId());
        if (command.getBatchExecutionId() == null) {
            command.setBatchExecutionId(transaction.getBatchExecutionId());
            return;
        }
        if (!Objects.equals(command.getBatchExecutionId(), transaction.getBatchExecutionId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
    }

    private MesProEdhrReleaseApproveReqVO toManagerApprovalCommand(MesReleaseFinalizationCommand command) {
        return new MesProEdhrReleaseApproveReqVO()
                .setReleaseTransactionId(command.getReleaseTransactionId())
                .setReleaseApplicationId(command.getReleaseApplicationId())
                .setBatchExecutionId(command.getBatchExecutionId())
                .setWorkOrderId(command.getWorkOrderId())
                .setOrigin(command.getOrigin())
                .setEntryType(command.getEntryType())
                .setActiveOrderId(command.getActiveOrderId())
                .setActiveOrderExpectedVersion(command.getActiveOrderExpectedVersion())
                .setPickListBindingId(command.getPickListBindingId())
                .setPickListId(command.getPickListId())
                .setCompletionEventId(command.getCompletionEventId())
                .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .setIndependentPrerequisiteReceiptId(command.getIndependentPrerequisiteReceiptId())
                .setMaterialGateReceiptId(command.getMaterialGateReceiptId())
                .setMaterialGateManifestHash(command.getMaterialGateManifestHash())
                .setMaterialGateSourceSnapshotHash(command.getMaterialGateSourceSnapshotHash())
                .setDualProgressCompleted(command.getDualProgressCompleted())
                .setThreeBackfillsSucceeded(command.getThreeBackfillsSucceeded())
                .setSourceRelation(command.getSourceRelation())
                .setSourceSnapshotHash(command.getSourceSnapshotHash())
                .setWorkTaskId(command.getWorkTaskId())
                .setExpectedVersion(command.getExpectedVersion())
                .setIdempotencyKey(command.getIdempotencyKey())
                .setSignoffEvidenceHash(command.getSignoffEvidenceHash())
                .setSignoffSubjectId(command.getSignoffSubjectId())
                .setSignatureId(command.getSignatureId())
                .setApprovalOpinion(command.getApprovalOpinion())
                .setPasswordReauthenticated(command.isPasswordReauthenticated())
                .setIndependentPrerequisiteReceipt(command.getIndependentPrerequisiteReceipt())
                .setMaterialGateReceipt(command.getMaterialGateReceipt());
    }

    private void hydrateFromAuthoritativeEvidence(MesReleaseFinalizationCommand command,
                                                   MesReleaseFinalizationEvidence evidence) {
        if (evidence == null || evidence.getMaterialGateReceipt() == null) {
            return;
        }
        MesReleaseMaterialGateReceipt gate = evidence.getMaterialGateReceipt();
        if (command.getBatchExecutionId() == null) {
            command.setBatchExecutionId(gate.getBatchExecutionId());
        }
        if (command.getMaterialGateReceiptId() == null) {
            command.setMaterialGateReceiptId(gate.getReceiptId());
        }
        if (command.getMaterialGateManifestHash() == null) {
            command.setMaterialGateManifestHash(gate.getManifestHash());
        }
        if (command.getMaterialGateSourceSnapshotHash() == null) {
            command.setMaterialGateSourceSnapshotHash(gate.getSourceSnapshotHash());
        }
    }

    private MesProEdhrReleaseRespVO finalizeApproval(
            MesReleaseFinalizationCommand command,
            MesReleaseFinalizationEvidence evidence) {
        return ApprovalReviewDiagnostics.observe("MARKET_RELEASE_WRITE", command.getActorUserId(), command.getIdempotencyKey(), null, String.valueOf(command.getWorkTaskId()), diagnostic -> {
        diagnostic.references(command.getBatchExecutionId(), command.getReleaseTransactionId(), command.getSignatureId(), null);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        MesProEdhrReleaseTransactionDO observed = requireTransaction(command.getReleaseTransactionId());
        Long batchExecutionId = observed.getBatchExecutionId();
        diagnostic.stage("LOCK_REPORT_SOURCES");
        boolean managed = managerApprovalService.isManagedReleaseTransaction(observed.getId());
        var reports = managed ? lockReportSources(observed.getId()) : List.<MesProProcessPoolEventDO>of();
        diagnostic.stage("BATCH_ROW_LOCK");
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectByTenantIdAndIdForUpdate(
                tenantId, batchExecutionId);
        if (batch == null || !Objects.equals(batch.getTenantId(), tenantId)
                || !Objects.equals(batch.getId(), batchExecutionId)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        diagnostic.stage("RELEASE_ROW_LOCK");
        MesProEdhrReleaseTransactionDO transaction = requireTransactionForUpdate(command.getReleaseTransactionId());
        if (!Objects.equals(transaction.getBatchExecutionId(), batchExecutionId)
                || !Objects.equals(transaction.getBatchExecutionId(), command.getBatchExecutionId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        diagnostic.stage("LOCKED_LIFECYCLE_AND_DEVIATION_GATE");
        lifecycleGuard.requireReleaseAllowed(batchExecutionId);
        // Both deviation creation and final market release lock the batch first, then the release transaction.
        deviationService.ensureNoOpenDeviationForMarketRelease(tenantId, batchExecutionId);
        if (managed != managerApprovalService.isManagedReleaseTransaction(command.getReleaseTransactionId())) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        if (managed) {
            MesProEdhrReleaseApproveReqVO approve = new MesProEdhrReleaseApproveReqVO()
                    .setReleaseTransactionId(command.getReleaseTransactionId())
                    .setReleaseApplicationId(command.getReleaseApplicationId())
                    .setBatchExecutionId(command.getBatchExecutionId())
                    .setWorkOrderId(command.getWorkOrderId())
                    .setOrigin(command.getOrigin())
                    .setEntryType(command.getEntryType())
                    .setActiveOrderId(command.getActiveOrderId())
                    .setPickListId(command.getPickListId())
                    .setPickListBindingId(command.getPickListBindingId())
                    .setCompletionEventId(command.getCompletionEventId())
                    .setCompletionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                    .setIndependentPrerequisiteReceiptId(command.getIndependentPrerequisiteReceiptId())
                    .setMaterialGateReceiptId(command.getMaterialGateReceiptId())
                    .setMaterialGateManifestHash(command.getMaterialGateManifestHash())
                    .setMaterialGateSourceSnapshotHash(command.getMaterialGateSourceSnapshotHash())
                    .setWorkTaskId(command.getWorkTaskId())
                    .setExpectedVersion(command.getExpectedVersion())
                    .setIdempotencyKey(command.getIdempotencyKey())
                    .setSignoffEvidenceHash(command.getSignoffEvidenceHash())
                    .setSignoffSubjectId(command.getSignoffSubjectId())
                    .setSignatureId(command.getSignatureId())
                    .setApprovalOpinion(command.getApprovalOpinion())
                    .setPasswordReauthenticated(command.isPasswordReauthenticated());
            diagnostic.stage("MANAGER_PREPARE");
            MesProductionReleaseManagerApprovalResult prepared = managerApprovalService.prepareForFinalization(
                    command.getActorUserId(), approve);
            // The authoritative verifier resolves BPM's record ID into the approval command.
            // All finalization writes and downstream audit links consume this same verified ID.
            command.setSignatureId(approve.getSignatureId());
            if (prepared.isReplayed()) {
                return toResp(prepared.getBatchExecution(), prepared.getReleaseTransaction());
            }
            if (command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER
                    && (!EdhrReleaseContentVersions.hasSignedDossier(command.getApprovalContentPolicyVersion())
                    || StrUtil.isBlank(command.getSignedDossierManifestJson()))) {
                throw new IllegalStateException("请在审批中心或上市放行待办中预览资料后签署放行");
            }
            Map<String, Object> auditBefore = marketReleaseBefore(command, transaction);
            String managerPayloadHash = finalizationPayloadHash(command, evidence);
            LocalDateTime occurredAt = now();
            diagnostic.stage("UPDATE_RELEASE_STATUS");
            if (releaseTransactionMapper.approveProductionRelease(
                    transaction.getId(), command.getExpectedVersion(), command.getActorUserId(),
                    command.getIdempotencyKey(), command.getSignoffEvidenceHash(),
                    command.getSignatureId(),
                    StrUtil.trim(command.getApprovalOpinion()), occurredAt) != 1) {
                throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
            }
            MesProEdhrReleaseTransactionDO released = releaseTransactionMapper.selectById(transaction.getId());
            if (released == null || !Objects.equals(released.getReleaseStatus(), STATUS_RELEASED)) {
                throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
            }
            diagnostic.stage("RECORD_RELEASE_DECISION");
            MesProEdhrReleaseDecisionDO decision = recordFinalizationDecision(command, released,
                    evidence, STATUS_RELEASED, managerPayloadHash, command.getSignoffEvidenceHash(), command.getApprovalOpinion(), occurredAt);
            released.setReleaseDecisionId(decision.getId())
                    .setFinalizationPayloadHash(managerPayloadHash);
            releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                    .setId(released.getId())
                    .setReleaseDecisionId(decision.getId())
                    .setFinalizationPayloadHash(managerPayloadHash));
            diagnostic.stage("MANAGER_COMPLETE");
            MesProductionReleaseManagerApprovalResult result = managerApprovalService.completeAfterFinalization(
                    command.getActorUserId(), approve, prepared, released);
            diagnostic.stage("CLOSE_BATCH");
            closeBatchAfterFinalRelease(batch, released, command, occurredAt);
            diagnostic.stage("APPEND_RELEASE_DECISION");
            appendReleaseDecision(command, decision);
            diagnostic.stage("CLOSE_UPSTREAM");
            closeUpstreamAfterRelease(command, released, decision);
            diagnostic.stage("REFRESH_REPORT_SUMMARY");
            reports.forEach(reportManagementSummaryService::refreshProductionEvent);
            diagnostic.stage("APPEND_MARKET_RELEASE_AUDIT");
            appendMarketReleaseGxpAudit(command, released, decision, auditBefore);
            return toResp(result.getBatchExecution(), released);
        }
        diagnostic.stage("LEGACY_RELEASE_WRITE");
        String finalizationPayloadHash = finalizationPayloadHash(command, evidence);
        MesProEdhrReleaseTransactionEventDO existingEvent =
                releaseTransactionEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                        command.getReleaseTransactionId(), EVENT_TYPE_APPROVE, command.getIdempotencyKey());
        if (existingEvent != null) {
            requireSameFinalizationPayload(existingEvent, finalizationPayloadHash);
            return get(command.getReleaseTransactionId());
        }
        if (command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER
                && (!EdhrReleaseContentVersions.ACTIVE_V2.equals(command.getApprovalContentPolicyVersion())
                || StrUtil.isBlank(command.getSignedDossierManifestJson()))) {
            throw new IllegalStateException("请在审批中心或上市放行待办中预览资料后签署放行");
        }
        requirePendingApproval(transaction);
        nonconformanceReviewService.ensureBatchNotFrozen(transaction.getBatchExecutionId(), "PQC放行");
        MesProEdhrWorkTaskDO approvalTask = null;
        if (command.getWorkTaskId() != null) {
            approvalTask = workTaskService.validateReleaseApprovalTask(
                    command.getWorkTaskId(), transaction.getId());
            if (approvalTask != null && approvalTask.getId() != null) {
                command.setWorkTaskId(approvalTask.getId());
            }
        }
        Map<String, Object> auditBefore = marketReleaseBefore(command, transaction);
        LocalDateTime occurredAt = now();
        String opinion = StrUtil.trim(command.getApprovalOpinion());
        if (releaseTransactionMapper.approveProductionRelease(
                transaction.getId(), command.getExpectedVersion(), command.getActorUserId(),
                command.getIdempotencyKey(), command.getSignoffEvidenceHash(),
                command.getSignatureId(), opinion, occurredAt) != 1) {
            throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
        }
        transaction = releaseTransactionMapper.selectById(transaction.getId());
        MesProEdhrReleaseDecisionDO decision = recordFinalizationDecision(command, transaction,
                evidence, STATUS_RELEASED, finalizationPayloadHash, null, opinion, occurredAt);
        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash));
        transaction.setReleaseDecisionId(decision.getId())
                .setFinalizationPayloadHash(finalizationPayloadHash);
        diagnostic.stage("LEGACY_CLOSE_BATCH");
        closeBatchAfterFinalRelease(batch, transaction, command, occurredAt);
        diagnostic.stage("LEGACY_CLOSE_UPSTREAM");
        closeUpstreamAfterRelease(command, transaction, decision);
        if (approvalTask != null && approvalTask.getId() != null) {
            workTaskService.completeReleaseApprovalTask(approvalTask.getId(), transaction.getId(),
                    EVENT_TYPE_APPROVE, opinion);
        }
        recordTransactionEvent(transaction, EVENT_TYPE_APPROVE, STATUS_PENDING_APPROVAL, STATUS_RELEASED,
                command.getActorUserId(), null, opinion, command.getIdempotencyKey(),
                command.getSignoffEvidenceHash(), occurredAt, finalizationPayloadHash);
        recordTerminalOperationAudit(batch, transaction, EVENT_TYPE_APPROVE, STATUS_PENDING_APPROVAL, STATUS_RELEASED,
                command.getActorUserId(), null, opinion, command.getIdempotencyKey(),
                command.getSignoffEvidenceHash(), occurredAt);
        diagnostic.stage("LEGACY_APPEND_MARKET_RELEASE_AUDIT");
        appendMarketReleaseGxpAudit(command, transaction, decision, auditBefore);
        return toResp(batch, transaction);
        });
    }

    private void closeBatchAfterFinalRelease(MesProEdhrBatchExecutionDO batch,
                                             MesProEdhrReleaseTransactionDO transaction,
                                             MesReleaseFinalizationCommand command,
                                             LocalDateTime occurredAt) {
        if (Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED)) {
            return;
        }
        boolean managedActiveOrderFinalRelease = isManagedActiveOrderFinalRelease(transaction, command);
        if (!Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_READY_TO_CLOSE)
                && !isManagedActiveOrderOpenBatchFinalRelease(batch, transaction, command)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        String aggregateHash = DigestUtil.sha256Hex(String.join(":",
                String.valueOf(batch.getAggregateHash()),
                String.valueOf(transaction.getId()),
                String.valueOf(command.getSignoffEvidenceHash())));
        batch.setStatus(managedActiveOrderFinalRelease
                        ? MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED
                        : MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED)
                .setClosedBy(command.getActorUserId())
                .setClosedAt(occurredAt)
                .setAggregateHash(aggregateHash);
        batchExecutionMapper.updateById(batch);
        if (!managedActiveOrderFinalRelease) {
            workTaskService.createArchiveTaskAfterBatchClose(batch);
        }
    }

    private boolean isManagedActiveOrderOpenBatchFinalRelease(MesProEdhrBatchExecutionDO batch,
                                                               MesProEdhrReleaseTransactionDO transaction,
                                                               MesReleaseFinalizationCommand command) {
        if (batch == null || !isManagedActiveOrderFinalRelease(transaction, command)) {
            return false;
        }
        if (Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CREATED)) {
            return true;
        }
        // Quantity materialization starts the evidence tasks; production release remains governed by formal facts.
        if (!Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_IN_PROGRESS)) {
            return false;
        }
        MesProcessPoolActiveOrderReleaseApplicationDO application = resolveReleaseApplication(transaction);
        return application != null
                && MesProductionReleaseFormalFactSnapshots.isActiveOrderFactsSnapshot(application.getReportSnapshotHash());
    }

    private boolean isManagedActiveOrderFinalRelease(MesProEdhrReleaseTransactionDO transaction,
                                                     MesReleaseFinalizationCommand command) {
        return transaction != null
                && command != null
                && managerApprovalService.isManagedReleaseTransaction(transaction.getId())
                && command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER
                && MesProEdhrBatchTraceFormalSourceResolver.isActiveOrderEntryType(command.getEntryType())
                && command.getActiveOrderId() != null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO reject(MesProEdhrReleaseRejectReqVO reqVO) {
        return finalizeRelease(new MesReleaseFinalizationCommand()
                .setAction(MesReleaseFinalizationAction.REJECT)
                .setReleaseTransactionId(reqVO.getReleaseTransactionId())
                .setIdempotencyKey(reqVO.getIdempotencyKey())
                .setWorkTaskId(reqVO.getWorkTaskId()).setExpectedVersion(reqVO.getExpectedVersion())
                .setQaReviewerUserId(reqVO.getQaReviewerUserId()).setNegativeDecisionPassword(reqVO.getPassword())
                .setPasswordReauthenticated(true)
                .setDecisionReason(reqVO.getRejectReason())
                .setActorUserId(SecurityFrameworkUtils.getLoginUserId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO withdraw(MesProEdhrReleaseWithdrawReqVO reqVO) {
        return finalizeRelease(new MesReleaseFinalizationCommand()
                .setAction(MesReleaseFinalizationAction.WITHDRAW)
                .setReleaseTransactionId(reqVO.getReleaseTransactionId())
                .setIdempotencyKey(reqVO.getIdempotencyKey())
                .setWorkTaskId(reqVO.getWorkTaskId()).setExpectedVersion(reqVO.getExpectedVersion())
                .setDecisionReason(reqVO.getWithdrawReason())
                .setActorUserId(SecurityFrameworkUtils.getLoginUserId()));
    }

    @Override
    public PageResult<MesProEdhrReleaseCheckItemRespVO> getCheckItemPage(MesProEdhrReleaseCheckItemPageReqVO reqVO) {
        requireTransaction(reqVO.getReleaseTransactionId());
        return BeanUtils.toBean(releaseCheckItemMapper.selectPage(reqVO), MesProEdhrReleaseCheckItemRespVO.class);
    }

    @Override
    public PageResult<MesProEdhrReleaseEventRespVO> getEventPage(MesProEdhrReleaseEventPageReqVO reqVO) {
        requireTransaction(reqVO.getReleaseTransactionId());
        return BeanUtils.toBean(releaseTransactionEventMapper.selectPage(reqVO), MesProEdhrReleaseEventRespVO.class);
    }

    private MesProEdhrBatchExecutionDO requireBatchExecution(Long batchExecutionId) {
        marketReleaseAccess.requireReadable(batchExecutionId);
        MesProEdhrBatchExecutionDO batch = batchExecutionId == null ? null : batchExecutionMapper.selectById(batchExecutionId);
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return batch;
    }

    private MesProEdhrReleaseTransactionDO requireTransaction(Long releaseTransactionId) {
        MesProEdhrReleaseTransactionDO transaction = releaseTransactionId == null
                ? null : releaseTransactionMapper.selectById(releaseTransactionId);
        if (transaction == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        marketReleaseAccess.requireReadable(transaction.getBatchExecutionId());
        return transaction;
    }

    private MesProEdhrBatchExecutionDO lockBatchForContentMutation(Long batchId) {
        marketReleaseAccess.requireWritable(batchId);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectByTenantIdAndIdForUpdate(tenantId, batchId);
        if (batch == null || !Objects.equals(batch.getTenantId(), tenantId) || !Objects.equals(batch.getId(), batchId)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return batch;
    }
    private MesProEdhrReleaseTransactionDO requireTransactionForUpdate(Long releaseTransactionId) {
        MesProEdhrReleaseTransactionDO observed = requireTransaction(releaseTransactionId);
        lockBatchForContentMutation(observed.getBatchExecutionId());
        MesProEdhrReleaseTransactionDO transaction = releaseTransactionMapper.selectByIdForUpdate(releaseTransactionId);
        if (transaction == null || !Objects.equals(transaction.getBatchExecutionId(), observed.getBatchExecutionId())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return transaction;
    }

    private void requirePrecheckEditable(MesProEdhrReleaseTransactionDO transaction) {
        if (STATUS_PRECHECK_REQUIRED.equals(transaction.getReleaseStatus())
                || STATUS_PRECHECK_FAILED.equals(transaction.getReleaseStatus())
                || STATUS_PRECHECK_PASSED.equals(transaction.getReleaseStatus())
                || STATUS_REJECTED.equals(transaction.getReleaseStatus())
                || STATUS_WITHDRAWN.equals(transaction.getReleaseStatus())) {
            return;
        }
        throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
    }

    private void requirePrecheckPassed(MesProEdhrReleaseTransactionDO transaction) {
        Integer failedCheckCount = transaction.getFailedCheckCount();
        Integer blockingCheckCount = transaction.getBlockingCheckCount();
        if (STATUS_PRECHECK_PASSED.equals(transaction.getReleaseStatus())
                && zero(failedCheckCount)
                && zero(blockingCheckCount)) {
            return;
        }
        throw exception(PRO_EDHR_RELEASE_PRECHECK_REQUIRED);
    }

    private void requirePendingApproval(MesProEdhrReleaseTransactionDO transaction) {
        if (STATUS_PENDING_APPROVAL.equals(transaction.getReleaseStatus())) {
            return;
        }
        throw exception(PRO_EDHR_RELEASE_STATUS_INVALID);
    }

    private String requireReason(String rawReason) {
        String reason = StrUtil.trim(rawReason);
        if (StrUtil.isBlank(reason)) {
            throw exception(PRO_EDHR_RELEASE_REASON_REQUIRED);
        }
        return reason;
    }

    private String requireSignoffEvidence(String rawSignoffEvidenceHash) {
        String signoffEvidenceHash = StrUtil.trim(rawSignoffEvidenceHash);
        if (StrUtil.isBlank(signoffEvidenceHash)) {
            throw exception(PRO_EDHR_RELEASE_SIGNOFF_REQUIRED);
        }
        return signoffEvidenceHash;
    }

    private String requireReleaseSignaturePassword(String rawPassword) {
        if (StrUtil.isBlank(rawPassword)) {
            throw exception(PRO_EDHR_RELEASE_SIGNATURE_PASSWORD_REQUIRED);
        }
        return rawPassword;
    }

    private String requireIdempotencyKey(String rawIdempotencyKey) {
        String idempotencyKey = StrUtil.trim(rawIdempotencyKey);
        if (StrUtil.isBlank(idempotencyKey)) {
            throw exception(PRO_EDHR_RELEASE_IDEMPOTENCY_KEY_REQUIRED);
        }
        return idempotencyKey;
    }

    private boolean zero(Integer value) {
        return value == null || value == 0;
    }

    private boolean isFailedCheck(MesProEdhrReleaseCheckItemDO item) {
        return CHECK_RESULT_FAIL.equals(item.getCheckResult())
                || CHECK_RESULT_BLOCKER.equals(item.getCheckResult())
                || SEVERITY_BLOCKER.equals(item.getSeverity());
    }

    private MesProEdhrReleaseTransactionDO buildInitialTransaction(MesProEdhrBatchExecutionDO batch) {
        return new MesProEdhrReleaseTransactionDO()
                .setReleaseCode("EDHR-REL-" + batch.getId())
                .setBatchExecutionId(batch.getId())
                .setBatchExecutionCode(batch.getBatchExecutionCode())
                .setWorkOrderId(batch.getWorkOrderId())
                .setWorkOrderCode(batch.getWorkOrderCode())
                .setBatchCode(batch.getBatchCode())
                .setProductId(batch.getProductId())
                .setProductCode(batch.getProductCode())
                .setProductName(batch.getProductName())
                .setRouteId(batch.getRouteId())
                .setRouteCode(batch.getRouteCode())
                .setRouteName(batch.getRouteName())
                .setDhrStatus(STATUS_PRECHECK_REQUIRED)
                .setInspectionStatus(STATUS_PRECHECK_REQUIRED)
                .setDeviationStatus(STATUS_PRECHECK_REQUIRED)
                .setReworkStatus(STATUS_PRECHECK_REQUIRED)
                .setScrapStatus(STATUS_PRECHECK_REQUIRED)
                .setInventoryStatus(STATUS_PRECHECK_REQUIRED)
                .setReleaseStatus(STATUS_PRECHECK_REQUIRED)
                .setRequiredCheckCount(0)
                .setFailedCheckCount(0)
                .setBlockingCheckCount(0)
                .setVersion(1);
    }

    private List<MesProEdhrReleaseCheckItemDO> buildCheckItems(Long releaseTransactionId,
                                                              MesProEdhrBatchExecutionDO batch,
                                                              LocalDateTime checkedAt,
                                                              MesProEdhrFourMaterialGateResult fourMaterialGate) {
        return List.of(
                buildDhrCompletenessItem(releaseTransactionId, batch, checkedAt),
                buildDossierRequirementItem(releaseTransactionId, batch, checkedAt, fourMaterialGate,
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_INCOMING_INSPECTION_REPORT,
                        CHECK_DOSSIER_INCOMING_INSPECTION_REPORT, "来料检报告",
                        "来料检报告资料限制"),
                buildDossierRequirementItem(releaseTransactionId, batch, checkedAt, fourMaterialGate,
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_STERILIZATION_REPORT,
                        CHECK_DOSSIER_STERILIZATION_REPORT, "灭菌报告",
                        "灭菌报告资料限制"),
                buildDossierRequirementItem(releaseTransactionId, batch, checkedAt, fourMaterialGate,
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_REPORT,
                        CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_REPORT, "成品检报告",
                        "成品检报告资料限制"),
                buildDossierRequirementItem(releaseTransactionId, batch, checkedAt, fourMaterialGate,
                        MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_FINISHED_PRODUCT_INSPECTION_RECORD,
                        CHECK_DOSSIER_FINISHED_PRODUCT_INSPECTION_RECORD, "成品检记录",
                        "成品检记录限制"),
                buildCompletenessSourceItem(releaseTransactionId, batch, checkedAt,
                        releaseCompletenessService.evaluateInspectionResult(batch)),
                buildCompletenessSourceItem(releaseTransactionId, batch, checkedAt,
                        releaseCompletenessService.evaluateDeviationClosed(batch)),
                buildCompletenessSourceItem(releaseTransactionId, batch, checkedAt,
                        releaseCompletenessService.evaluateReworkClosed(batch)),
                buildCompletenessSourceItem(releaseTransactionId, batch, checkedAt,
                        releaseCompletenessService.evaluateScrapRecorded(batch)),
                buildCompletenessSourceItem(releaseTransactionId, batch, checkedAt,
                        releaseCompletenessService.evaluateInventoryConsistency(batch)));
    }

    private MesProEdhrReleaseCheckItemDO buildCompletenessSourceItem(Long releaseTransactionId,
                                                                     MesProEdhrBatchExecutionDO batch,
                                                                     LocalDateTime checkedAt,
                                                                     MesOrderReleaseCompletenessCheck sourceCheck) {
        return buildItem(releaseTransactionId, batch, checkedAt, sourceCheck.checkCode(),
                sourceCheck.checkCategory(), sourceCheck.checkName(), sourceCheck.checkResult(),
                sourceCheck.severity(), sourceCheck.responsibilityModule(), sourceCheck.sourceObjectType(),
                sourceCheck.sourceObjectId(), sourceCheck.sourceObjectCode(), sourceCheck.failureReason(),
                sourceCheck.remediationSuggestion());
    }

    private MesProEdhrReleaseCheckItemDO buildDossierRequirementItem(Long releaseTransactionId,
                                                                     MesProEdhrBatchExecutionDO batch,
                                                                     LocalDateTime checkedAt,
                                                                     MesProEdhrFourMaterialGateResult fourMaterialGate,
                                                                     String nodeType,
                                                                     String checkCode,
                                                                     String nodeLabel,
                                                                     String checkName) {
        MesProBatchRecordExecutionAttachmentDO evidence = fourMaterialGate.materials().stream()
                .filter(item -> Objects.equals(nodeType, item.getFieldKey())
                        || Objects.equals(nodeType, item.getAttachmentGroupKey()))
                .findFirst().orElse(null);
        if (evidence != null) {
            return buildItem(releaseTransactionId, batch, checkedAt, checkCode, CATEGORY_DOSSIER, checkName,
                    CHECK_RESULT_PASS, SEVERITY_INFO, MODULE_EDHR,
                    SOURCE_OBJECT_TYPE_SPECIAL_NODE_ATTACHMENT, String.valueOf(evidence.getBatchTaskId()),
                    nodeLabel,
                    nodeLabel + "当前版本已完成并通过文件元数据与摘要校验",
                    "无需处理");
        }
        return buildItem(releaseTransactionId, batch, checkedAt, checkCode, CATEGORY_DOSSIER, checkName,
                CHECK_RESULT_BLOCKER, SEVERITY_BLOCKER, MODULE_EDHR,
                SOURCE_OBJECT_TYPE_SPECIAL_NODE_ATTACHMENT, String.valueOf(batch.getId()),
                nodeLabel, nodeLabel + "缺失或当前版本无效：" + fourMaterialGate.status(),
                "完成" + nodeLabel + "当前版本上传后重新预检");
    }

    private DossierRequirementEvidence resolveDossierRequirementEvidence(Long batchExecutionId,
                                                                         String nodeType,
                                                                         String nodeLabel) {
        List<MesProEdhrBatchExecutionTaskDO> tasks =
                batchExecutionTaskMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                        .filter(task -> Objects.equals(nodeType, task.getNodeType()))
                        .toList();
        if (tasks.isEmpty()) {
            return DossierRequirementEvidence.fail(batchExecutionId, nodeLabel,
                    nodeLabel + "特殊节点缺失，无法确认放行资料已上传");
        }
        if (tasks.size() > 1) {
            MesProEdhrBatchExecutionTaskDO duplicateTask = tasks.get(0);
            return DossierRequirementEvidence.fail(duplicateTask.getId(), nodeLabel,
                    nodeLabel + "特殊节点存在重复任务，无法确认放行资料已上传");
        }
        MesProEdhrBatchExecutionTaskDO approvedTaskWithAttachment = tasks.stream()
                .filter(task -> Objects.equals(task.getStatus(), MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED))
                .filter(this::hasSavedSpecialNodeAddAttachment)
                .findFirst()
                .orElse(null);
        if (approvedTaskWithAttachment != null) {
            return DossierRequirementEvidence.pass(approvedTaskWithAttachment.getId(),
                    StrUtil.blankToDefault(approvedTaskWithAttachment.getProcessName(), nodeLabel));
        }

        MesProEdhrBatchExecutionTaskDO approvedTask = tasks.stream()
                .filter(task -> Objects.equals(task.getStatus(), MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED))
                .findFirst()
                .orElse(null);
        if (approvedTask != null) {
            return DossierRequirementEvidence.fail(approvedTask.getId(),
                    StrUtil.blankToDefault(approvedTask.getProcessName(), nodeLabel),
                    nodeLabel + "节点已完成但缺少已保存 ADD 附件");
        }
        MesProEdhrBatchExecutionTaskDO representativeTask = tasks.get(0);
        String reason = Objects.equals(representativeTask.getStatus(), MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_SKIPPED)
                ? nodeLabel + "节点已跳过，缺少已完成资料证据"
                : nodeLabel + "节点未完成，当前状态=" + representativeTask.getStatus();
        return DossierRequirementEvidence.fail(representativeTask.getId(),
                StrUtil.blankToDefault(representativeTask.getProcessName(), nodeLabel), reason);
    }

    private boolean hasSavedSpecialNodeAddAttachment(MesProEdhrBatchExecutionTaskDO task) {
        if (task == null || task.getId() == null) {
            return false;
        }
        return attachmentMapper.selectListByBatchTaskId(task.getId()).stream()
                .anyMatch(this::isSavedSpecialNodeAddAttachment);
    }

    private boolean isSavedSpecialNodeAddAttachment(MesProBatchRecordExecutionAttachmentDO attachment) {
        return attachment != null
                && Objects.equals(attachment.getExecutionId(), SPECIAL_NODE_ATTACHMENT_EXECUTION_ID)
                && Objects.equals(attachment.getAttachmentAction(), SPECIAL_NODE_ATTACHMENT_ACTION_ADD)
                && attachment.getFileId() != null
                && StrUtil.isNotBlank(attachment.getFileUrl())
                && StrUtil.isNotBlank(attachment.getStoragePath())
                && StrUtil.isNotBlank(attachment.getFileName())
                && StrUtil.isNotBlank(attachment.getSha256())
                && StrUtil.isNotBlank(attachment.getAttachmentHash());
    }

    private MesProEdhrReleaseCheckItemDO buildDhrCompletenessItem(Long releaseTransactionId,
                                                                  MesProEdhrBatchExecutionDO batch,
                                                                  LocalDateTime checkedAt) {
        boolean pass = ordinaryProcessFillEvidenceComplete(batch.getId());
        String failureReason = pass ? "普通工序已填写完成并提交电子签名证据"
                : "普通工序未填写完成或缺少提交电子签名证据";
        String suggestion = pass ? "无需处理"
                : "完成普通工序填写并提交电子签名后重新预检";
        return buildItem(releaseTransactionId, batch, checkedAt, CHECK_DHR_COMPLETENESS,
                "DHR", "DHR 完整性检查", pass ? CHECK_RESULT_PASS : CHECK_RESULT_FAIL,
                pass ? SEVERITY_INFO : SEVERITY_BLOCKER, MODULE_EDHR,
                "EDHR_BATCH_EXECUTION", String.valueOf(batch.getId()), batch.getBatchExecutionCode(),
                failureReason, suggestion);
    }

    private boolean ordinaryProcessFillEvidenceComplete(Long batchExecutionId) {
        List<MesProEdhrBatchExecutionTaskDO> tasks =
                batchExecutionTaskMapper.selectListByBatchExecutionId(batchExecutionId);
        List<MesProEdhrBatchExecutionTaskDO> ordinaryTasks = tasks.stream()
                .filter(task -> Objects.equals(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_ROUTE_FORM, task.getNodeType()))
                .filter(task -> Boolean.TRUE.equals(task.getRequiredFlag()))
                .filter(task -> !"SKIPPABLE_CONTROLLED".equals(task.getRequiredPolicy()))
                .toList();
        if (ordinaryTasks.isEmpty()) {
            return false;
        }
        return ordinaryTasks.stream().allMatch(this::ordinaryTaskFillEvidenceComplete);
    }

    private boolean ordinaryTaskFillEvidenceComplete(MesProEdhrBatchExecutionTaskDO task) {
        if (!Objects.equals(task.getStatus(), MesProEdhrBatchExecutionServiceImpl.TASK_STATUS_APPROVED)) {
            return false;
        }
        if (hasFormCenterRouteEvidenceContext(task)) {
            return formCenterRouteTaskFillEvidenceComplete(task);
        }
        if (task.getExecutionId() == null) {
            return false;
        }
        MesProBatchRecordExecutionDO execution = executionMapper.selectById(task.getExecutionId());
        if (execution == null || !Objects.equals(execution.getStatus(), MesProEdhrApprovalStatusMapping.EXECUTION_STATUS_FILL_COMPLETED)
                || execution.getSubmittedAt() == null
                || execution.getClosedAt() == null
                || StrUtil.isBlank(execution.getCellValuesHash())
                || execution.getFieldAuditRevision() == null
                || StrUtil.isBlank(execution.getFieldAuditHeadHash())) {
            return false;
        }
        return executionSignatureMapper.selectCount(new LambdaQueryWrapperX<MesProBatchRecordExecutionSignatureDO>()
                .eq(MesProBatchRecordExecutionSignatureDO::getExecutionId, execution.getId())
                .eq(MesProBatchRecordExecutionSignatureDO::getActionType,
                        MesProBatchRecordExecutionSignatureService.ACTION_SUBMIT)
                .eq(MesProBatchRecordExecutionSignatureDO::getPasswordVerified, Boolean.TRUE)
                .eq(MesProBatchRecordExecutionSignatureDO::getFieldAuditRevision, execution.getFieldAuditRevision())
                .eq(MesProBatchRecordExecutionSignatureDO::getFieldAuditHeadHash, execution.getFieldAuditHeadHash())
                .eq(MesProBatchRecordExecutionSignatureDO::getCellValuesHash, execution.getCellValuesHash())) > 0;
    }

    private boolean hasFormCenterRouteEvidenceContext(MesProEdhrBatchExecutionTaskDO task) {
        return task != null && (task.getFormCenterInstanceId() != null
                || task.getFormTemplateId() != null
                || task.getFormTemplateVersionId() != null
                || StrUtil.isNotBlank(task.getFormBindingKey()));
    }

    private boolean formCenterRouteTaskFillEvidenceComplete(MesProEdhrBatchExecutionTaskDO task) {
        if (!hasCompleteFormCenterRouteEvidenceContext(task)) {
            return false;
        }
        FormActionInstanceDO instance = formActionInstanceMapper.selectById(task.getFormCenterInstanceId());
        if (instance == null
                || !Objects.equals(FormInstanceStatus.EFFECTIVE.name(), instance.getStatus())
                || !Objects.equals("MES", instance.getSystemCode())
                || !Objects.equals("EDHR_ROUTE_FORM", instance.getObjectType())
                || !Objects.equals("ACTIVE", instance.getObjectState())) {
            return false;
        }
        return formCenterInstanceBelongsToRouteTask(task, instance);
    }

    private boolean hasCompleteFormCenterRouteEvidenceContext(MesProEdhrBatchExecutionTaskDO task) {
        return task != null
                && task.getFormCenterInstanceId() != null
                && task.getFormTemplateId() != null
                && task.getFormTemplateVersionId() != null
                && StrUtil.isNotBlank(task.getFormBindingKey());
    }

    private boolean formCenterInstanceBelongsToRouteTask(MesProEdhrBatchExecutionTaskDO task,
                                                         FormActionInstanceDO instance) {
        Long instanceObjectTaskId = parsePositiveLongOrNull(instance.getObjectId());
        if (instanceObjectTaskId == null) {
            return false;
        }
        if (Objects.equals(task.getId(), instanceObjectTaskId)) {
            return true;
        }
        if (!Objects.equals("BATCH_SHARED", task.getInstanceScope())) {
            return false;
        }
        MesProEdhrBatchExecutionTaskDO representativeTask = batchExecutionTaskMapper.selectById(instanceObjectTaskId);
        return representativeTask != null
                && Objects.equals(task.getBatchExecutionId(), representativeTask.getBatchExecutionId())
                && Objects.equals(MesProEdhrBatchExecutionServiceImpl.NODE_TYPE_ROUTE_FORM,
                representativeTask.getNodeType())
                && Objects.equals(task.getFormCenterInstanceId(), representativeTask.getFormCenterInstanceId())
                && Objects.equals(task.getFormTemplateId(), representativeTask.getFormTemplateId())
                && Objects.equals(task.getFormTemplateVersionId(), representativeTask.getFormTemplateVersionId())
                && Objects.equals(task.getSharedFormKey(), representativeTask.getSharedFormKey());
    }

    private Long parsePositiveLongOrNull(String value) {
        if (StrUtil.isBlank(value) || value.chars().anyMatch(ch -> !Character.isDigit(ch))) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void requireReleaseOwner(MesProEdhrBatchExecutionDO batch, Long actorUserId) {
        MesProEdhrWorkTaskAssignmentRuleDO releaseRule = batch.getRouteId() == null ? null
                : workTaskAssignmentRuleMapper.selectEnabledByScopeAndType(RULE_SCOPE_TYPE_ROUTE,
                batch.getRouteId(), MesProEdhrWorkTaskService.TASK_TYPE_RELEASE_APPROVE);
        if (releaseRule == null) {
            throw exception(PRO_EDHR_RELEASE_OWNER_INVALID, "放行责任人未配置");
        }
        MesProEdhrCandidateResolver.MesProEdhrCandidateContract candidate =
                candidateResolver.resolveAssignmentRule(releaseRule);
        if (isCurrentUserReleaseOwner(candidate, actorUserId)) {
            return;
        }
        throw exception(PRO_EDHR_RELEASE_OWNER_INVALID, actorUserId);
    }

    private boolean isCurrentUserReleaseOwner(MesProEdhrCandidateResolver.MesProEdhrCandidateContract candidate,
                                             Long actorUserId) {
        if (candidate == null || actorUserId == null || StrUtil.isBlank(candidate.userSnapshot())) {
            return false;
        }
        for (String item : candidate.userSnapshot().split(",")) {
            if (StrUtil.isBlank(item)) {
                continue;
            }
            if (Objects.equals(Long.valueOf(item.trim()), actorUserId)) {
                return true;
            }
        }
        return false;
    }

    private record DossierRequirementEvidence(boolean pass,
                                              Long sourceTaskId,
                                              String sourceTaskCode,
                                              String failureReason) {

        private static DossierRequirementEvidence pass(Long sourceTaskId, String sourceTaskCode) {
            return new DossierRequirementEvidence(true, sourceTaskId, sourceTaskCode, null);
        }

        private static DossierRequirementEvidence fail(Long sourceTaskId, String sourceTaskCode, String failureReason) {
            return new DossierRequirementEvidence(false, sourceTaskId, sourceTaskCode, failureReason);
        }
    }

    private MesProEdhrReleaseCheckItemDO buildItem(Long releaseTransactionId,
                                                   MesProEdhrBatchExecutionDO batch,
                                                   LocalDateTime checkedAt,
                                                   String checkCode,
                                                   String checkCategory,
                                                   String checkName,
                                                   String checkResult,
                                                   String severity,
                                                   String responsibilityModule,
                                                   String sourceObjectType,
                                                   String sourceObjectId,
                                                   String sourceObjectCode,
                                                   String failureReason,
                                                   String remediationSuggestion) {
        String impactScopeJson = JSON.toJSONString(Map.of(
                "batchExecutionId", batch.getId(),
                "workOrderCode", StrUtil.nullToEmpty(batch.getWorkOrderCode()),
                "batchCode", StrUtil.nullToEmpty(batch.getBatchCode()),
                "productCode", StrUtil.nullToEmpty(batch.getProductCode()),
                "routeCode", StrUtil.nullToEmpty(batch.getRouteCode())));
        String evidenceHash = DigestUtil.sha256Hex(String.join("|",
                checkCode,
                String.valueOf(batch.getId()),
                checkResult,
                severity,
                failureReason,
                impactScopeJson));
        return MesProEdhrReleaseCheckItemDO.builder()
                .releaseTransactionId(releaseTransactionId)
                .checkCode(checkCode)
                .checkCategory(checkCategory)
                .checkName(checkName)
                .checkResult(checkResult)
                .itemStatus(ITEM_STATUS_OPEN)
                .severity(severity)
                .responsibilityModule(responsibilityModule)
                .sourceObjectType(sourceObjectType)
                .sourceObjectId(sourceObjectId)
                .sourceObjectCode(sourceObjectCode)
                .sourceRecordUrl("/mes/pro/feedback/edhr-tracking?batchExecutionId=" + batch.getId())
                .failureReason(failureReason)
                .remediationSuggestion(remediationSuggestion)
                .impactScopeJson(impactScopeJson)
                .evidenceHash(evidenceHash)
                .checkedAt(checkedAt)
                .build();
    }

    private Map<String, Object> buildSnapshot(MesProEdhrBatchExecutionDO batch,
                                              List<MesProEdhrReleaseCheckItemDO> checkItems,
                                              String releaseStatus,
                                              LocalDateTime checkedAt,
                                              String materialGateManifestHash) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("batchExecutionId", batch.getId());
        snapshot.put("batchExecutionCode", batch.getBatchExecutionCode());
        snapshot.put("workOrderCode", batch.getWorkOrderCode());
        snapshot.put("batchCode", batch.getBatchCode());
        snapshot.put("productCode", batch.getProductCode());
        snapshot.put("releaseStatus", releaseStatus);
        snapshot.put("checkedAt", checkedAt);
        snapshot.put("materialGateManifestHash", materialGateManifestHash);
        snapshot.put("items", checkItems.stream()
                .map(item -> Map.of(
                        "checkCode", item.getCheckCode(),
                        "checkResult", item.getCheckResult(),
                        "severity", item.getSeverity(),
                        "responsibilityModule", item.getResponsibilityModule(),
                        "sourceObjectCode", item.getSourceObjectCode()))
                .toList());
        return snapshot;
    }

    private String extractMaterialGateManifestHash(MesProEdhrReleaseTransactionDO transaction) {
        String snapshotJson = transaction == null ? null : transaction.getPrecheckSnapshotJson();
        if (StrUtil.isBlank(snapshotJson)) {
            return null;
        }
        try {
            JSONObject snapshot = JSON.parseObject(snapshotJson);
            return snapshot == null ? null : snapshot.getString("materialGateManifestHash");
        } catch (RuntimeException ex) {
            throw exception(PRO_EDHR_RELEASE_MATERIAL_MANIFEST_STALE);
        }
    }

    private MesProEdhrFourMaterialGateResult requirePrecheckMaterialManifestCurrent(
            MesProEdhrReleaseTransactionDO transaction) {
        MesProEdhrFourMaterialGateResult current =
                fourMaterialGateService.requireMaterialsReady(transaction.getBatchExecutionId());
        String precheckManifestHash = extractMaterialGateManifestHash(transaction);
        if (StrUtil.isBlank(precheckManifestHash)
                || !Objects.equals(precheckManifestHash, current.manifestHash())) {
            throw exception(PRO_EDHR_RELEASE_MATERIAL_MANIFEST_STALE);
        }
        return current;
    }

    private String buildPrecheckIdempotencyKey(MesProEdhrReleaseTransactionDO transaction, LocalDateTime checkedAt) {
        return "EDHR-PRECHECK-" + transaction.getId() + "-" + java.util.UUID.randomUUID();
    }

    private void recordPrecheckTransactionEvent(MesProEdhrReleaseTransactionDO transaction,
                                                String fromStatus,
                                                String toStatus,
                                                Long actorUserId,
                                                String idempotencyKey,
                                                String precheckSnapshotHash,
                                                List<MesProEdhrReleaseCheckItemDO> checkItems,
                                                LocalDateTime occurredAt) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("releaseTransactionId", transaction.getId());
        snapshot.put("releaseCode", transaction.getReleaseCode());
        snapshot.put("batchExecutionId", transaction.getBatchExecutionId());
        snapshot.put("batchExecutionCode", transaction.getBatchExecutionCode());
        snapshot.put("eventType", EVENT_TYPE_PRECHECK);
        snapshot.put("fromStatus", fromStatus);
        snapshot.put("toStatus", toStatus);
        snapshot.put("actorUserId", actorUserId);
        snapshot.put("reason", "放行预检");
        snapshot.put("idempotencyKey", idempotencyKey);
        snapshot.put("requestSource", "RELEASE_PRECHECK");
        snapshot.put("associatedSignatureId", "NOT_APPLICABLE");
        snapshot.put("permissionDecision", "ALLOW");
        snapshot.put("resultStatus", "SUCCESS");
        snapshot.put("precheckSnapshotHash", precheckSnapshotHash);
        snapshot.put("requiredCheckCount", transaction.getRequiredCheckCount());
        snapshot.put("failedCheckCount", transaction.getFailedCheckCount());
        snapshot.put("blockingCheckCount", transaction.getBlockingCheckCount());
        snapshot.put("checkItems", checkItems.stream().map(this::toPrecheckAuditItemPayload).toList());
        snapshot.put("occurredAt", occurredAt);
        String eventSnapshotJson = JSON.toJSONString(snapshot);
        String evidenceHash = DigestUtil.sha256Hex(String.join("|",
                String.valueOf(transaction.getId()),
                EVENT_TYPE_PRECHECK,
                StrUtil.nullToEmpty(fromStatus),
                StrUtil.nullToEmpty(toStatus),
                String.valueOf(actorUserId),
                idempotencyKey,
                precheckSnapshotHash,
                eventSnapshotJson));
        MesProEdhrReleaseTransactionEventDO event = MesProEdhrReleaseTransactionEventDO.builder()
                .releaseTransactionId(transaction.getId())
                .eventType(EVENT_TYPE_PRECHECK)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .actorUserId(actorUserId)
                .reason("放行预检")
                .idempotencyKey(idempotencyKey)
                .eventSnapshotJson(eventSnapshotJson)
                .evidenceHash(evidenceHash)
                .occurredAt(occurredAt)
                .build();
        if (releaseTransactionEventMapper.insert(event) != 1 || event.getId() == null || event.getId() <= 0)
            throw new IllegalStateException("RELEASE_TRANSACTION_EVENT_INSERT_FAILED");
    }

    private void recordPrecheckOperationAudit(MesProEdhrBatchExecutionDO batch,
                                              MesProEdhrReleaseTransactionDO transaction,
                                              String fromStatus,
                                              String toStatus,
                                              Long actorUserId,
                                              String idempotencyKey,
                                              String precheckSnapshotHash,
                                              List<MesProEdhrReleaseCheckItemDO> checkItems,
                                              String precheckSnapshotJson,
                                              LocalDateTime occurredAt) {
        Map<String, Object> beforePayload = new LinkedHashMap<>();
        beforePayload.put("releaseTransactionId", transaction.getId());
        beforePayload.put("releaseStatus", fromStatus);
        Map<String, Object> afterPayload = new LinkedHashMap<>();
        afterPayload.put("releaseTransactionId", transaction.getId());
        afterPayload.put("releaseStatus", toStatus);
        afterPayload.put("dhrStatus", transaction.getDhrStatus());
        afterPayload.put("inspectionStatus", transaction.getInspectionStatus());
        afterPayload.put("deviationStatus", transaction.getDeviationStatus());
        afterPayload.put("reworkStatus", transaction.getReworkStatus());
        afterPayload.put("scrapStatus", transaction.getScrapStatus());
        afterPayload.put("inventoryStatus", transaction.getInventoryStatus());
        afterPayload.put("requiredCheckCount", transaction.getRequiredCheckCount());
        afterPayload.put("failedCheckCount", transaction.getFailedCheckCount());
        afterPayload.put("blockingCheckCount", transaction.getBlockingCheckCount());
        afterPayload.put("precheckSnapshotHash", precheckSnapshotHash);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("requestSource", "RELEASE_PRECHECK");
        metadata.put("reason", "放行预检");
        metadata.put("idempotencyKey", idempotencyKey);
        metadata.put("associatedSignatureId", "NOT_APPLICABLE");
        metadata.put("permissionDecision", "ALLOW");
        metadata.put("resultStatus", "SUCCESS");
        metadata.put("batchExecutionId", batch.getId());
        metadata.put("activeOrderId", resolveSingleActiveOrderId(batch.getId()));
        metadata.put("releaseTransactionId", transaction.getId());
        metadata.put("fromStatus", fromStatus);
        metadata.put("toStatus", toStatus);
        metadata.put("checkItemCount", checkItems.size());
        metadata.put("failedCheckItems", checkItems.stream()
                .filter(this::isFailedCheck)
                .map(this::toPrecheckAuditItemPayload)
                .toList());
        metadata.put("blockingCheckItems", checkItems.stream()
                .filter(item -> CHECK_RESULT_BLOCKER.equals(item.getCheckResult())
                        || SEVERITY_BLOCKER.equals(item.getSeverity()))
                .map(this::toPrecheckAuditItemPayload)
                .toList());
        metadata.put("checkItems", checkItems.stream().map(this::toPrecheckAuditItemPayload).toList());
        metadata.put("precheckSnapshotHash", precheckSnapshotHash);
        metadata.put("precheckSnapshotJson", precheckSnapshotJson);
        operationAuditService.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId(idempotencyKey)
                .setObjectType("RELEASE_TRANSACTION")
                .setObjectId(String.valueOf(transaction.getId()))
                .setBatchExecutionId(batch.getId())
                .setRouteId(batch.getRouteId())
                .setOperationType(EVENT_TYPE_PRECHECK)
                .setActionName("执行 eDHR 放行预检")
                .setActorUserId(actorUserId)
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode("mes:pro-edhr-release:update")
                .setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS")
                .setBeforeSummaryHash(hashReleaseAuditPayload(beforePayload))
                .setAfterSummaryHash(hashReleaseAuditPayload(afterPayload))
                .setMetadataJson(JSON.toJSONString(metadata))
                .setOccurredAt(occurredAt));
    }

    private void recordTerminalOperationAudit(MesProEdhrBatchExecutionDO batch,
                                              MesProEdhrReleaseTransactionDO transaction,
                                              String eventType,
                                              String fromStatus,
                                              String toStatus,
                                              Long actorUserId,
                                              String reason,
                                              String opinion,
                                              String idempotencyKey,
                                              String signoffEvidenceHash,
                                              LocalDateTime occurredAt) {
        Map<String, Object> beforePayload = new LinkedHashMap<>();
        beforePayload.put("releaseTransactionId", transaction.getId());
        beforePayload.put("releaseStatus", fromStatus);
        Map<String, Object> afterPayload = new LinkedHashMap<>();
        afterPayload.put("releaseTransactionId", transaction.getId());
        afterPayload.put("releaseStatus", toStatus);
        afterPayload.put("submittedBy", transaction.getSubmittedBy());
        afterPayload.put("approvedBy", transaction.getApprovedBy());
        afterPayload.put("rejectedBy", transaction.getRejectedBy());
        afterPayload.put("withdrawnBy", transaction.getWithdrawnBy());
        afterPayload.put("signoffEvidenceHash", signoffEvidenceHash);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("requestSource", "RELEASE_TERMINAL");
        metadata.put("eventType", eventType);
        metadata.put("reason", reason);
        metadata.put("opinion", opinion);
        metadata.put("idempotencyKey", idempotencyKey);
        metadata.put("signoffEvidenceHash", signoffEvidenceHash);
        metadata.put("permissionDecision", "ALLOW");
        metadata.put("resultStatus", "SUCCESS");
        metadata.put("batchExecutionId", batch.getId());
        metadata.put("activeOrderId", resolveSingleActiveOrderId(batch.getId()));
        metadata.put("releaseTransactionId", transaction.getId());
        metadata.put("fromStatus", fromStatus);
        metadata.put("toStatus", toStatus);

        MesProEdhrOperationAuditCommand auditCommand = new MesProEdhrOperationAuditCommand()
                .setRequestId(idempotencyKey)
                .setObjectType("RELEASE_TRANSACTION")
                .setObjectId(String.valueOf(transaction.getId()))
                .setBatchExecutionId(batch.getId())
                .setRouteId(batch.getRouteId())
                .setOperationType(eventType)
                .setActionName(resolveTerminalAuditActionName(eventType))
                .setActorUserId(actorUserId)
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode(resolveTerminalAuditPermissionCode(eventType))
                .setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS")
                .setBeforeSummaryHash(hashReleaseAuditPayload(beforePayload))
                .setAfterSummaryHash(hashReleaseAuditPayload(afterPayload))
                .setMetadataJson(JSON.toJSONString(metadata))
                .setOccurredAt(occurredAt);
        if (EVENT_TYPE_SUBMIT.equals(eventType) || EVENT_TYPE_REJECT.equals(eventType)
                || EVENT_TYPE_WITHDRAW.equals(eventType)) {
            operationAuditService.recordInCallerTransaction(auditCommand);
        } else {
            operationAuditService.record(auditCommand);
        }
    }

    private Long resolveSingleActiveOrderId(Long batchExecutionId) {
        if (batchExecutionId == null) {
            return null;
        }
        List<Long> activeOrderIds = batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (activeOrderIds.size() > 1) {
            throw new IllegalStateException("release transaction has multiple active order origins: "
                    + batchExecutionId);
        }
        return activeOrderIds.isEmpty() ? null : activeOrderIds.get(0);
    }

    private String resolveTerminalAuditActionName(String eventType) {
        return switch (eventType) {
            case EVENT_TYPE_SUBMIT -> "放行负责人电子签名放行";
            case EVENT_TYPE_APPROVE -> "审批中心批准放行";
            case EVENT_TYPE_REJECT -> "放行退回";
            case EVENT_TYPE_WITHDRAW -> "撤回放行审批";
            default -> "eDHR 放行终态操作";
        };
    }

    private String resolveTerminalAuditPermissionCode(String eventType) {
        return switch (eventType) {
            case EVENT_TYPE_SUBMIT -> "mes:pro-edhr-release:submit";
            case EVENT_TYPE_APPROVE -> "mes:pro-edhr-release:approve";
            case EVENT_TYPE_REJECT -> "mes:pro-edhr-release:reject";
            case EVENT_TYPE_WITHDRAW -> "mes:pro-edhr-release:withdraw";
            default -> "mes:pro-edhr-release:update";
        };
    }

    private Map<String, Object> toPrecheckAuditItemPayload(MesProEdhrReleaseCheckItemDO item) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", item.getId());
        payload.put("checkCode", item.getCheckCode());
        payload.put("checkCategory", item.getCheckCategory());
        payload.put("checkName", item.getCheckName());
        payload.put("checkResult", item.getCheckResult());
        payload.put("itemStatus", item.getItemStatus());
        payload.put("severity", item.getSeverity());
        payload.put("responsibilityModule", item.getResponsibilityModule());
        payload.put("sourceObjectType", item.getSourceObjectType());
        payload.put("sourceObjectId", item.getSourceObjectId());
        payload.put("sourceObjectCode", item.getSourceObjectCode());
        payload.put("failureReason", item.getFailureReason());
        payload.put("evidenceHash", item.getEvidenceHash());
        return payload;
    }

    private Long currentAuditActorUserId() {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (loginUserId == null) {
            throw exception(UNAUTHORIZED);
        }
        return loginUserId;
    }

    private String hashReleaseAuditPayload(Object payload) {
        return MesProBatchRecordExecutionFieldAuditHasher.sha256(JSON.toJSONString(payload));
    }

    private String finalizationPayloadHash(MesReleaseFinalizationCommand command) {
        String[] parts = {
                String.valueOf(command.getReleaseTransactionId()),
                String.valueOf(command.getAction()),
                String.valueOf(command.getBatchExecutionId()),
                String.valueOf(command.getOrigin()),
                command.getEntryType(),
                String.valueOf(command.getActiveOrderId()),
                JSON.toJSONString(command.getPickListSources()),
                command.getPickListBindingId(),
                command.getCompletionEventId(),
                command.getCompletionBackfillReceiptId(),
                String.valueOf(command.getDualProgressCompleted()),
                String.valueOf(command.getThreeBackfillsSucceeded()),
                command.getSourceRelation(),
                command.getSourceSnapshotHash(),
                String.valueOf(command.getReleaseApplicationId()),
                String.valueOf(command.getActorUserId()),
                String.valueOf(command.getWorkTaskId()),
                String.valueOf(command.getExpectedVersion()),
                command.getSignoffEvidenceHash(),
                command.getApprovalOpinion(),
                command.getDecisionReason(),
                String.valueOf(command.getQaReviewerUserId()),
                JSON.toJSONString(command.getIndependentPrerequisiteReceipt()),
                JSON.toJSONString(command.getMaterialGateReceipt())};
        return command.getAction() == MesReleaseFinalizationAction.REJECT
                ? MesReleaseFlowIdempotency.signedPayloadHash(parts) : MesReleaseFlowIdempotency.payloadHash(parts);
    }

    private String finalizationPayloadHash(
            MesReleaseFinalizationCommand command, MesReleaseFinalizationEvidence evidence) {
        MesReleaseMaterialGateReceipt gate = evidence == null ? null : evidence.getMaterialGateReceipt();
        IndependentBatchPrerequisiteReceipt independent = evidence == null
                ? null : evidence.getIndependentPrerequisiteReceipt();
        CompletionBackfillReceipt completion = evidence == null
                ? null : evidence.getCompletionBackfillReceipt();
        return MesReleaseFlowIdempotency.payloadHash(
                String.valueOf(command.getReleaseTransactionId()),
                String.valueOf(command.getAction()),
                String.valueOf(command.getBatchExecutionId()),
                String.valueOf(command.getOrigin()),
                command.getEntryType(),
                String.valueOf(command.getActiveOrderId()),
                JSON.toJSONString(command.getPickListSources()),
                String.valueOf(command.getPickListId()),
                command.getPickListBindingId(),
                command.getCompletionEventId(),
                command.getCompletionBackfillReceiptId(),
                String.valueOf(command.getIndependentPrerequisiteReceiptId()),
                String.valueOf(command.getMaterialGateReceiptId()),
                gate == null ? null : gate.getManifestHash(),
                gate == null ? null : gate.getSourceSnapshotHash(),
                gate == null ? null : gate.getMaterialVersionSetHash(),
                gate == null ? null : gate.getReceiptHash(),
                independent == null ? null : independent.getReceiptId(),
                independent == null ? null : independent.getPayloadHash(),
                completion == null ? null : completion.getReceiptHash(),
                completion == null ? null : completion.getCompletionEventId(),
                command.getSourceRelation(),
                command.getSourceSnapshotHash(),
                String.valueOf(command.getReleaseApplicationId()),
                String.valueOf(command.getActorUserId()),
                String.valueOf(command.getWorkTaskId()),
                String.valueOf(command.getExpectedVersion()),
                command.getSignoffEvidenceHash(),
                command.getApprovalOpinion(),
                command.getDecisionReason());
    }

    private MesProEdhrReleaseDecisionDO recordFinalizationDecision(
            MesReleaseFinalizationCommand command,
            MesProEdhrReleaseTransactionDO transaction,
            String decisionStatus,
            String payloadHash,
            String signoffEvidenceHash,
            String opinionOrReason,
            LocalDateTime decidedAt) {
        return recordFinalizationDecision(command, transaction, null, decisionStatus, payloadHash,
                signoffEvidenceHash, opinionOrReason, decidedAt);
    }

    private MesProEdhrReleaseDecisionDO recordFinalizationDecision(
            MesReleaseFinalizationCommand command,
            MesProEdhrReleaseTransactionDO transaction,
            MesReleaseFinalizationEvidence evidence,
            String decisionStatus,
            String payloadHash,
            String signoffEvidenceHash,
            String opinionOrReason,
            LocalDateTime decidedAt) {
        MesProEdhrReleaseDecisionDO existing = releaseDecisionMapper
                .selectByTransactionIdAndStatusAndIdempotencyKey(
                        transaction.getId(), decisionStatus, command.getIdempotencyKey());
        if (existing != null) {
            if (!Objects.equals(existing.getPayloadHash(), payloadHash)) {
                throw new MesReleaseFlowBlockerException("finalization decision payload conflict",
                        new MesReleaseFlowFailureRespVO()
                                .setBlockers(List.of(new MesReleaseFlowBlocker()
                                        .setBlockerType(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT)
                                        .setObjectType("RELEASE_DECISION")
                                        .setReason("the idempotency key was already used with another finalization payload")
                                        .setSuggestion("reuse the original finalization payload or create a new key"))));
            }
            return existing;
        }
        MesProEdhrReleaseDecisionDO existingTerminal = releaseDecisionMapper
                .selectByTransactionIdForUpdate(transaction.getId());
        if (existingTerminal != null) {
            throw new MesReleaseFlowBlockerException("release transaction already has a terminal decision",
                    new MesReleaseFlowFailureRespVO()
                            .setStage(MesReleaseFlowStage.SP_4)
                            .setBlockers(List.of(new MesReleaseFlowBlocker()
                                    .setBlockerType(MesReleaseFlowBlockerType.RELEASE_DECISION_ALREADY_FINALIZED)
                                    .setObjectType("RELEASE_TRANSACTION")
                                    .setObjectId(String.valueOf(transaction.getId()))
                                    .setReason("the release transaction already has terminal decision "
                                            + existingTerminal.getDecisionStatus())
                                    .setSuggestion("open a new release transaction for a new release attempt"))));
        }
        MesReleaseMaterialGateReceipt gate = evidence == null
                ? command.getMaterialGateReceipt() : evidence.getMaterialGateReceipt();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("releaseTransactionId", transaction.getId());
        snapshot.put("releaseApplicationId", command.getReleaseApplicationId());
        snapshot.put("batchExecutionId", transaction.getBatchExecutionId());
        snapshot.put("workOrderId", transaction.getWorkOrderId());
        snapshot.put("activeOrderId", command.getActiveOrderId());
        snapshot.put("pickListBindingId", command.getPickListBindingId());
        snapshot.put("pickListSources", command.getPickListSources());
        snapshot.put("completionEventId", command.getCompletionEventId());
        snapshot.put("completionBackfillReceiptId", command.getCompletionBackfillReceiptId());
        snapshot.put("origin", command.getOrigin());
        snapshot.put("entryType", command.getEntryType());
        snapshot.put("sourceRelation", command.getSourceRelation());
        snapshot.put("sourceSnapshotHash", command.getSourceSnapshotHash());
        snapshot.put("signoffSubjectId", command.getSignoffSubjectId());
        snapshot.put("signatureId", command.getSignatureId());
        snapshot.put("qaReviewerUserId", command.getQaReviewerUserId());
        snapshot.put("approvalContentPolicyVersion", command.getApprovalContentPolicyVersion());
        snapshot.put("signedDossierManifestJson", command.getSignedDossierManifestJson());
        snapshot.put("signoffEvidenceHash", command.getSignoffEvidenceHash());
        snapshot.put("materialGateReceiptId", gate == null ? null : gate.getReceiptId());
        snapshot.put("materialGateManifestHash", gate == null ? null : gate.getManifestHash());
        snapshot.put("materialGateSourceSnapshotHash", gate == null ? null : gate.getSourceSnapshotHash());
        snapshot.put("materialGateVersionSetHash", gate == null ? null : gate.getMaterialVersionSetHash());
        snapshot.put("materialGateReceiptHash", gate == null ? null : gate.getReceiptHash());
        snapshot.put("materialGateVersion", gate == null ? null : gate.getVersion());
        snapshot.put("decisionStatus", decisionStatus);
        snapshot.put("idempotencyKey", command.getIdempotencyKey());
        snapshot.put("payloadHash", payloadHash);
        snapshot.put("actorUserId", command.getActorUserId());
        snapshot.put("expectedVersion", command.getExpectedVersion());
        snapshot.put("dualProgressCompleted", command.getDualProgressCompleted());
        snapshot.put("threeBackfillsSucceeded", command.getThreeBackfillsSucceeded());
        snapshot.put("decidedAt", decidedAt);
        MesProEdhrReleaseDecisionDO decision = MesProEdhrReleaseDecisionDO.builder()
                .releaseTransactionId(transaction.getId())
                .releaseApplicationId(command.getReleaseApplicationId())
                .batchExecutionId(transaction.getBatchExecutionId())
                .workOrderId(transaction.getWorkOrderId())
                .activeOrderId(command.getActiveOrderId())
                .pickListBindingId(command.getPickListBindingId())
                .completionEventId(command.getCompletionEventId())
                .completionBackfillReceiptId(command.getCompletionBackfillReceiptId())
                .origin(command.getOrigin() == null ? null : command.getOrigin().name())
                .entryType(command.getEntryType())
                .sourceRelation(command.getSourceRelation())
                .sourceSnapshotHash(command.getSourceSnapshotHash())
                .materialGateReceiptId(gate == null ? null : gate.getReceiptId())
                .materialGateSnapshotHash(gate == null ? null : gate.getManifestHash())
                .materialGateVersion(gate == null ? null : gate.getVersion())
                .decisionStatus(decisionStatus)
                .idempotencyKey(command.getIdempotencyKey())
                .payloadHash(payloadHash)
                .actorUserId(command.getActorUserId())
                .signoffEvidenceHash(signoffEvidenceHash)
                .approvalOpinion(STATUS_RELEASED.equals(decisionStatus) ? opinionOrReason : null)
                .decisionReason(STATUS_RELEASED.equals(decisionStatus) ? null : opinionOrReason)
                .auditSnapshotJson(JSON.toJSONString(snapshot))
                .decidedAt(decidedAt)
                .version(1)
                .build();
        releaseDecisionMapper.insert(decision);
        return decision;
    }

    private void closeUpstreamAfterRelease(MesReleaseFinalizationCommand command,
                                           MesProEdhrReleaseTransactionDO transaction,
                                           MesProEdhrReleaseDecisionDO decision) {
        if (command.getOrigin() != MesReleaseOrigin.ACTIVE_ORDER) {
            return;
        }
        upstreamStatePort.closeAfterRelease(new MesReleaseUpstreamClosureCommand()
                .setReleaseDecisionId(decision.getId())
                .setActiveOrderId(command.getActiveOrderId())
                .setActiveOrderExpectedVersion(command.getActiveOrderExpectedVersion())
                .setWorkOrderId(transaction.getWorkOrderId())
                .setActorUserId(command.getActorUserId())
                .setParentSignatureRecordId(command.getSignatureId() == null
                        ? null : String.valueOf(command.getSignatureId())));
    }

    private GxpAuditStateEnvelope releaseTerminalState(MesProEdhrReleaseTransactionDO transaction) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("releaseTransactionId", transaction.getId());
        data.put("batchExecutionId", transaction.getBatchExecutionId());
        data.put("releaseStatus", transaction.getReleaseStatus());
        data.put("version", transaction.getVersion());
        data.put("releaseDecisionId", transaction.getReleaseDecisionId());
        data.put("submittedBy", transaction.getSubmittedBy());
        data.put("submittedAt", transaction.getSubmittedAt());
        data.put("approvedBy", transaction.getApprovedBy());
        data.put("approvedAt", transaction.getApprovedAt());
        data.put("rejectedBy", transaction.getRejectedBy());
        data.put("rejectedAt", transaction.getRejectedAt());
        data.put("rejectReason", transaction.getRejectReason());
        data.put("withdrawnBy", transaction.getWithdrawnBy());
        data.put("withdrawnAt", transaction.getWithdrawnAt());
        data.put("withdrawReason", transaction.getWithdrawReason());
        data.put("finalizationPayloadHash", transaction.getFinalizationPayloadHash());
        data.put("affectedState", affectedStates.capture(transaction.getBatchExecutionId(), null,
                transaction.getId(), null, false));
        return GxpAuditStateEnvelope.builder()
                .state("PRESENT")
                .objectVersion(String.valueOf(transaction.getVersion()))
                .canonicalJson(JsonUtils.toJsonString(data))
                .build();
    }

    private void appendReleaseTerminalAudit(MesProEdhrBatchExecutionDO batch,
            MesProEdhrReleaseTransactionDO transaction, MesProEdhrReleaseDecisionDO decision,
            GxpAuditStateEnvelope before, String operationId, String sourceMethod, String reason) {
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "RELEASE_TRANSACTION", String.valueOf(transaction.getId()),
                String.valueOf(transaction.getVersion()), null));
        links.add(new GxpAuditRelation("SOURCE", "BATCH_EXECUTION", String.valueOf(batch.getId()), null, null));
        Long activeOrderId = resolveSingleActiveOrderId(batch.getId());
        if (activeOrderId != null) {
            links.add(new GxpAuditRelation("SOURCE", "ACTIVE_ORDER", String.valueOf(activeOrderId), null, null));
        }
        if (decision.getReleaseApplicationId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION",
                    String.valueOf(decision.getReleaseApplicationId()), null, decision.getSourceSnapshotHash()));
        }
        links.add(new GxpAuditRelation("DECISION", "RELEASE_DECISION", String.valueOf(decision.getId()),
                String.valueOf(decision.getVersion()), decision.getPayloadHash()));
        gxpAuditService.append(GxpAuditCommand.builder().eventSchemaVersion(2)
                .operationId(operationId).subjectId("RELEASE_TRANSACTION:" + transaction.getId())
                .subjectVersion(String.valueOf(transaction.getVersion()))
                .beforeState(before).afterState(releaseTerminalState(transaction))
                .reason(reason).reasonSource("USER")
                .idempotencyKey("RELEASE_TERMINAL:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(
                        List.of(operationId, transaction.getId(), decision.getId()))))
                .requestId(decision.getIdempotencyKey()).resultStatus("SUCCESS").sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl#" + sourceMethod)
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_MARKET_RELEASE_DECISION",
                        String.valueOf(decision.getId()), String.valueOf(decision.getVersion()),
                        decision.getPayloadHash(), "MARKET_RELEASE")))
                .build());
    }

    private Map<String, Object> marketReleaseBefore(MesReleaseFinalizationCommand command,
                                                     MesProEdhrReleaseTransactionDO transaction) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("releaseTransactionId", transaction.getId());
        before.put("releaseStatus", transaction.getReleaseStatus());
        before.put("version", transaction.getVersion());
        before.put("affectedState", marketReleaseAffected(command, transaction));
        return before;
    }

    private Map<String, Object> marketReleaseAffected(MesReleaseFinalizationCommand command,
                                                       MesProEdhrReleaseTransactionDO transaction) {
        return affectedStates.capture(transaction.getBatchExecutionId(), command.getReleaseApplicationId(),
                transaction.getId(), command.getOrigin() == MesReleaseOrigin.ACTIVE_ORDER
                        ? transaction.getWorkOrderId() : null, false);
    }

    private void appendMarketReleaseGxpAudit(MesReleaseFinalizationCommand command,
                                             MesProEdhrReleaseTransactionDO transaction,
                                             MesProEdhrReleaseDecisionDO decision, Map<String, Object> before) {
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("releaseTransactionId", transaction.getId());
        after.put("releaseDecisionId", decision.getId());
        after.put("batchExecutionId", transaction.getBatchExecutionId());
        after.put("activeOrderId", command.getActiveOrderId());
        after.put("releaseStatus", STATUS_RELEASED);
        after.put("decisionStatus", decision.getDecisionStatus());
        after.put("approvalOpinion", decision.getApprovalOpinion());
        after.put("actorUserId", command.getActorUserId());
        after.put("signoffEvidenceHash", decision.getSignoffEvidenceHash());
        after.put("auditSnapshotJson", decision.getAuditSnapshotJson());
        after.put("affectedState", marketReleaseAffected(command, transaction));
        String signatureRecordId = command.getSignatureId() == null
                ? null : String.valueOf(command.getSignatureId());
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        if (command.getActiveOrderId() != null) {
            links.add(new GxpAuditRelation("SUBJECT", "ACTIVE_ORDER",
                    String.valueOf(command.getActiveOrderId()), null, null));
        }
        links.add(new GxpAuditRelation("SUBJECT", "RELEASE_TRANSACTION",
                String.valueOf(transaction.getId()), String.valueOf(transaction.getVersion()), null));
        if (decision.getReleaseApplicationId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "RELEASE_APPLICATION",
                    String.valueOf(decision.getReleaseApplicationId()), null, decision.getSourceSnapshotHash()));
        }
        if (transaction.getBatchExecutionId() != null) {
            links.add(new GxpAuditRelation("SOURCE", "BATCH_EXECUTION",
                    String.valueOf(transaction.getBatchExecutionId()), null, null));
        }
        if (decision.getId() != null) {
            links.add(new GxpAuditRelation("DECISION", "RELEASE_DECISION",
                    String.valueOf(decision.getId()), String.valueOf(decision.getVersion()), decision.getPayloadHash()));
        }
        if (StrUtil.isNotBlank(signatureRecordId)) {
            links.add(new GxpAuditRelation("SIGNATURE", "SIGNATURE", signatureRecordId, null, null));
        }
        gxpAuditService.append(GxpAuditCommand.builder()
                .eventSchemaVersion(2)
                .operationId("mes.market-release.approve")
                .subjectId("RELEASE_TRANSACTION:" + transaction.getId())
                .subjectVersion(String.valueOf(decision.getVersion()))
                .reason("上市放行已完成正式审批")
                .reasonCode("MES_MARKET_RELEASE_APPROVE")
                .reasonSource("SYSTEM")
                .beforeState(GxpAuditStateEnvelope.builder()
                        .state(String.valueOf(before.get("releaseStatus")))
                        .objectVersion(String.valueOf(before.get("version")))
                        .canonicalJson(JsonUtils.toJsonString(before))
                        .build())
                .afterState(GxpAuditStateEnvelope.builder()
                        .state(STATUS_RELEASED)
                        .objectVersion(String.valueOf(decision.getVersion()))
                        .canonicalJson(JsonUtils.toJsonString(after))
                        .build())
                .idempotencyKey("MARKET_RELEASE:" + transaction.getId() + ":" + decision.getId())
                .requestId("MES-MARKET-RELEASE:" + transaction.getId() + ":" + decision.getId())
                .resultStatus("SUCCESS")
                .sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.batchrecord."
                        + "MesProEdhrReleaseServiceImpl#finalizeRelease")
                .signatureRecordId(signatureRecordId)
                .links(links)
                .evidences(List.of(new GxpAuditEvidence("FORMAL_MARKET_RELEASE_DECISION",
                        String.valueOf(decision.getId()), String.valueOf(decision.getVersion()),
                        decision.getPayloadHash(), "MARKET_RELEASE")))
                .build());
    }

    private void appendReleaseDecision(MesReleaseFinalizationCommand command, MesProEdhrReleaseDecisionDO decision) {
        var trace = batchTraceabilityService.getTraceability(decision.getBatchExecutionId());
        var origins = trace.getOrigins().stream()
                .filter(origin -> Objects.equals(origin.getActiveOrderId(), command.getActiveOrderId()))
                .filter(origin -> Objects.equals(origin.getWorkOrderId(), decision.getWorkOrderId()))
                .filter(origin -> Objects.equals(origin.getSourceSnapshotHash(), command.getSourceSnapshotHash()))
                .toList();
        if (origins.size() != 1 || decision.getId() == null || decision.getReleaseApplicationId() == null) {
            throw exception(MesProEdhrBatchTraceabilityErrorCodeConstants.RELEASE_DECISION_SOURCE_REQUIRED);
        }
        String snapshot = decision.getAuditSnapshotJson();
        batchTraceabilityService.appendReleaseDecision(new MesProEdhrBatchTraceReleaseDecisionCommand()
                .setBatchExecutionId(decision.getBatchExecutionId()).setOriginId(origins.get(0).getId())
                .setReleaseApplicationId(decision.getReleaseApplicationId()).setReleaseDecisionId(decision.getId())
                .setSourceSnapshotJson(snapshot)
                .setSourceSnapshotHash(MesProEdhrBatchTraceSourceHash.calculate(MesProEdhrBatchTraceLinkType.RELEASE_DECISION, snapshot))
                .setIdempotencyKey("RELEASE_DECISION:" + decision.getId()).setCapturedBy(command.getActorUserId()));
    }

    private void requireSameFinalizationPayload(MesProEdhrReleaseTransactionEventDO existingEvent,
                                                  String incomingPayloadHash) {
        JSONObject snapshot = JSON.parseObject(existingEvent.getEventSnapshotJson());
        String storedPayloadHash = snapshot == null ? null : snapshot.getString("finalizationPayloadHash");
        if (!Objects.equals(storedPayloadHash, incomingPayloadHash)) {
            throw new MesReleaseFlowBlockerException(
                    "release approval idempotency key was used with a different payload",
                    new MesReleaseFlowFailureRespVO()
                            .setStage(MesReleaseFlowStage.SP_4)
                            .setBlockers(List.of(new MesReleaseFlowBlocker()
                                    .setBlockerType(MesReleaseFlowBlockerType.IDEMPOTENCY_PAYLOAD_CONFLICT)
                                    .setObjectType("RELEASE_APPROVAL")
                                    .setObjectId(String.valueOf(existingEvent.getReleaseTransactionId()))
                                    .setReason("the stored approval event payload does not match the replay payload")
                                    .setSuggestion("reuse the original source, task, version and signoff payload"))));
        }
    }

    private MesProEdhrReleaseTransactionEventDO recordTransactionEvent(MesProEdhrReleaseTransactionDO transaction,
                                        String eventType,
                                        String fromStatus,
                                        String toStatus,
                                        Long actorUserId,
                                        String reason,
                                        String opinion,
                                        String idempotencyKey,
                                        String signoffEvidenceHash,
                                        LocalDateTime occurredAt) {
        return recordTransactionEvent(transaction, eventType, fromStatus, toStatus, actorUserId, reason, opinion,
                idempotencyKey, signoffEvidenceHash, occurredAt, null);
    }

    private MesProEdhrReleaseTransactionEventDO recordTransactionEvent(MesProEdhrReleaseTransactionDO transaction,
                                        String eventType,
                                        String fromStatus,
                                        String toStatus,
                                        Long actorUserId,
                                        String reason,
                                        String opinion,
                                        String idempotencyKey,
                                        String signoffEvidenceHash,
                                        LocalDateTime occurredAt,
                                        String finalizationPayloadHash) {
        return recordTransactionEvent(transaction, eventType, fromStatus, toStatus, actorUserId, reason, opinion,
                idempotencyKey, signoffEvidenceHash, occurredAt, finalizationPayloadHash, null);
    }

    private MesProEdhrReleaseTransactionEventDO recordTransactionEvent(MesProEdhrReleaseTransactionDO transaction,
            String eventType, String fromStatus, String toStatus, Long actorUserId, String reason, String opinion,
            String idempotencyKey, String signoffEvidenceHash, LocalDateTime occurredAt,
            String finalizationPayloadHash, ElectronicSignatureResult submissionSignature) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        if (submissionSignature != null) {
            snapshot.put("signatureId", submissionSignature.signatureId());
            var completed = submissionSignature.businessOccurredAt();
            if (completed != null) snapshot.put("businessOccurredAt", completed.toString());
        }
        snapshot.put("releaseTransactionId", transaction.getId());
        snapshot.put("releaseCode", transaction.getReleaseCode());
        snapshot.put("batchExecutionId", transaction.getBatchExecutionId());
        snapshot.put("batchExecutionCode", transaction.getBatchExecutionCode());
        snapshot.put("eventType", eventType);
        snapshot.put("fromStatus", fromStatus);
        snapshot.put("toStatus", toStatus);
        snapshot.put("actorUserId", actorUserId);
        snapshot.put("reason", reason);
        snapshot.put("opinion", opinion);
        if (EVENT_TYPE_WITHDRAW.equals(eventType) && idempotencyKey != null && idempotencyKey.startsWith("PQC_REVOKE:")) {
            snapshot.put("reasonSource", "SYSTEM");
            snapshot.put("triggerOperation", "mes.pqc.production-release.revoke");
            snapshot.put("triggerApplicationId", idempotencyKey.substring("PQC_REVOKE:".length()));
        }
        snapshot.put("idempotencyKey", idempotencyKey);
        snapshot.put("signoffEvidenceHash", signoffEvidenceHash);
        if (finalizationPayloadHash != null) {
            snapshot.put("finalizationPayloadHash", finalizationPayloadHash);
        }
        snapshot.put("failedCheckCount", transaction.getFailedCheckCount());
        snapshot.put("blockingCheckCount", transaction.getBlockingCheckCount());
        snapshot.put("occurredAt", occurredAt);
        String eventSnapshotJson = JSON.toJSONString(snapshot);
        String evidenceHash = DigestUtil.sha256Hex(String.join("|",
                String.valueOf(transaction.getId()),
                eventType,
                fromStatus,
                toStatus,
                String.valueOf(actorUserId),
                idempotencyKey,
                StrUtil.nullToEmpty(signoffEvidenceHash),
                eventSnapshotJson));
        MesProEdhrReleaseTransactionEventDO event = MesProEdhrReleaseTransactionEventDO.builder()
                .releaseTransactionId(transaction.getId())
                .eventType(eventType)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .actorUserId(actorUserId)
                .reason(reason)
                .opinion(opinion)
                .idempotencyKey(idempotencyKey)
                .signoffEvidenceHash(signoffEvidenceHash)
                .eventSnapshotJson(eventSnapshotJson)
                .evidenceHash(evidenceHash)
                .occurredAt(occurredAt)
                .build();
        if (releaseTransactionEventMapper.insert(event) != 1 || event.getId() == null || event.getId() <= 0)
            throw new IllegalStateException("RELEASE_TRANSACTION_EVENT_INSERT_FAILED");
        return event;
    }

    private String resultOf(List<MesProEdhrReleaseCheckItemDO> checkItems, String checkCode) {
        return checkItems.stream()
                .filter(item -> Objects.equals(item.getCheckCode(), checkCode))
                .map(MesProEdhrReleaseCheckItemDO::getCheckResult)
                .findFirst()
                .orElse(STATUS_PRECHECK_REQUIRED);
    }

    private MesProEdhrReleaseRespVO toResp(MesProEdhrBatchExecutionDO batch,
                                           MesProEdhrReleaseTransactionDO transaction) {
        String releaseStatus = transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getReleaseStatus();
        MesProcessPoolActiveOrderReleaseApplicationDO releaseApplication = resolveReleaseApplication(transaction);
        return new MesProEdhrReleaseRespVO()
                .setReleaseTransactionId(transaction == null ? null : transaction.getId())
                .setReleaseCode(transaction == null ? null : transaction.getReleaseCode())
                .setBatchExecutionId(batch.getId())
                .setActiveOrderId(releaseApplication == null
                        ? resolveSingleActiveOrderId(batch.getId()) : releaseApplication.getActiveOrderId())
                .setBatchExecutionCode(batch.getBatchExecutionCode())
                .setWorkOrderId(batch.getWorkOrderId())
                .setWorkOrderCode(batch.getWorkOrderCode())
                .setBatchCode(batch.getBatchCode())
                .setProductId(batch.getProductId())
                .setProductCode(batch.getProductCode())
                .setProductName(batch.getProductName())
                .setRouteId(batch.getRouteId())
                .setRouteCode(batch.getRouteCode())
                .setRouteName(batch.getRouteName())
                .setBatchExecutionStatus(batch.getStatus())
                .setDhrStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getDhrStatus())
                .setInspectionStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getInspectionStatus())
                .setDeviationStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getDeviationStatus())
                .setReworkStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getReworkStatus())
                .setScrapStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getScrapStatus())
                .setInventoryStatus(transaction == null ? STATUS_PRECHECK_REQUIRED : transaction.getInventoryStatus())
                .setReleaseStatus(releaseStatus)
                .setReleaseDecisionId(transaction == null ? null : transaction.getReleaseDecisionId())
                .setRequiredCheckCount(transaction == null ? 0 : transaction.getRequiredCheckCount())
                .setFailedCheckCount(transaction == null ? 0 : transaction.getFailedCheckCount())
                .setBlockingCheckCount(transaction == null ? 0 : transaction.getBlockingCheckCount())
                .setLastPrecheckAt(transaction == null ? null : transaction.getLastPrecheckAt())
                .setPrecheckSummary(resolvePrecheckSummary(releaseStatus, transaction))
                .setPrecheckSnapshotJson(transaction == null ? null : transaction.getPrecheckSnapshotJson())
                .setSubmitIdempotencyKey(transaction == null ? null : transaction.getSubmitIdempotencyKey())
                .setSubmittedBy(transaction == null ? null : transaction.getSubmittedBy())
                .setSubmittedAt(transaction == null ? null : transaction.getSubmittedAt())
                .setApprovalIdempotencyKey(transaction == null ? null : transaction.getApprovalIdempotencyKey())
                .setApprovedBy(transaction == null ? null : transaction.getApprovedBy())
                .setApprovedAt(transaction == null ? null : transaction.getApprovedAt())
                .setApprovalSignoffEvidenceHash(transaction == null ? null : transaction.getApprovalSignoffEvidenceHash())
                .setApprovalOpinion(transaction == null ? null : transaction.getApprovalOpinion())
                .setReleaseApprovalWorkTaskId(releaseApplication == null
                        ? null : releaseApplication.getReleaseApprovalWorkTaskId())
                .setReportSnapshotHash(releaseApplication == null ? null : releaseApplication.getReportSnapshotHash())
                .setRejectedBy(transaction == null ? null : transaction.getRejectedBy())
                .setRejectedAt(transaction == null ? null : transaction.getRejectedAt())
                .setRejectReason(transaction == null ? null : transaction.getRejectReason())
                .setWithdrawnBy(transaction == null ? null : transaction.getWithdrawnBy())
                .setWithdrawnAt(transaction == null ? null : transaction.getWithdrawnAt())
                .setWithdrawReason(transaction == null ? null : transaction.getWithdrawReason())
                .setVersion(transaction == null ? null : transaction.getVersion());
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO resolveReleaseApplication(
            MesProEdhrReleaseTransactionDO transaction) {
        if (transaction == null || transaction.getId() == null) {
            return null;
        }
        List<MesProcessPoolActiveOrderReleaseApplicationDO> applications =
                releaseApplicationMapper.selectListByReleaseTransactionId(transaction.getId());
        if (applications.size() > 1) {
            throw new MesReleaseFlowBlockerException("release transaction is linked to multiple applications",
                    new MesReleaseFlowFailureRespVO()
                            .setStage(MesReleaseFlowStage.SP_4)
                            .setBlockers(List.of(new MesReleaseFlowBlocker()
                                    .setBlockerType(MesReleaseFlowBlockerType.RELEASE_TRANSACTION_NOT_PROCESSABLE)
                                    .setObjectType("RELEASE_TRANSACTION")
                                    .setObjectId(String.valueOf(transaction.getId()))
                                    .setReason("release transaction has multiple authoritative applications")
                                    .setSuggestion("repair the release application relationship before reading the receipt"))));
        }
        return applications.isEmpty() ? null : applications.get(0);
    }

    private String resolvePrecheckSummary(String releaseStatus, MesProEdhrReleaseTransactionDO transaction) {
        if (STATUS_PRECHECK_REQUIRED.equals(releaseStatus) || transaction == null) {
            return "尚未执行放行前检查";
        }
        if (STATUS_PRECHECK_PASSED.equals(releaseStatus)) {
            return "放行前检查通过";
        }
        if (STATUS_PENDING_APPROVAL.equals(releaseStatus)) {
            return "放行审批待处理";
        }
        if (STATUS_RELEASED.equals(releaseStatus)) {
            return "放行已批准";
        }
        if (STATUS_REJECTED.equals(releaseStatus)) {
            return "放行已驳回：" + StrUtil.nullToDefault(transaction.getRejectReason(), "未记录原因");
        }
        if (STATUS_WITHDRAWN.equals(releaseStatus)) {
            return "放行已撤回：" + StrUtil.nullToDefault(transaction.getWithdrawReason(), "未记录原因");
        }
        return "放行前检查失败：" + transaction.getBlockingCheckCount() + " 个阻塞项，"
                + transaction.getFailedCheckCount() + " 个失败项";
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrReleaseRespVO submitForApproval(MesProEdhrReleaseSubmitForApprovalCommand command) {
        gxpAuditService.acquireLedgerLock();
        approvalAuthority.lockTenantApprovalAuthority(cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId());
        String idempotencyKey = requireIdempotencyKey(command.getIdempotencyKey());
        MesProEdhrReleaseTransactionEventDO existingEvent =
                releaseTransactionEventMapper.selectByReleaseTransactionIdAndEventTypeAndIdempotencyKey(
                        command.getReleaseTransactionId(), EVENT_TYPE_SUBMIT, idempotencyKey);
        if (existingEvent != null) {
            submissionMaterials.requireReplay(TenantContextHolder.getRequiredTenantId(), command.getReleaseTransactionId(), idempotencyKey, "submitForApproval", SecurityFrameworkUtils.getLoginUserId(), existingEvent, StrUtil.blankToDefault(StrUtil.trim(command.getSubmitReason()), "生产组长申请生成放行资料，提交负责人审批"));
            return get(command.getReleaseTransactionId());
        }

        MesProEdhrReleaseTransactionDO transaction = requireTransactionForUpdate(command.getReleaseTransactionId());
        requirePrecheckPassed(transaction);
        requirePrecheckMaterialManifestCurrent(transaction);
        MesProEdhrBatchExecutionDO batch = requireBatchExecution(transaction.getBatchExecutionId());
        GxpAuditStateEnvelope auditBefore = releaseSubmissionState(transaction);
        String fromStatus = transaction.getReleaseStatus();
        LocalDateTime occurredAt = now();
        Long actorUserId = SecurityFrameworkUtils.getLoginUserId();
        String reason = StrUtil.blankToDefault(StrUtil.trim(command.getSubmitReason()),
                "生产组长申请生成放行资料，提交负责人审批");
        MesProEdhrWorkTaskDO approvalTask = workTaskService.createReleaseApprovalTaskAfterSubmit(transaction, batch);
        if (approvalTask == null || approvalTask.getId() == null) {
            throw exception(PRO_EDHR_RELEASE_SIGNOFF_REQUIRED);
        }

        releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                .setId(transaction.getId())
                .setReleaseStatus(STATUS_PENDING_APPROVAL)
                .setSubmitIdempotencyKey(idempotencyKey)
                .setSubmittedBy(actorUserId)
                .setSubmittedAt(occurredAt));
        transaction = releaseTransactionMapper.selectById(transaction.getId());
        MesProEdhrReleaseTransactionEventDO submission = recordTransactionEvent(transaction, EVENT_TYPE_SUBMIT, fromStatus, STATUS_PENDING_APPROVAL,
                actorUserId, reason, null, idempotencyKey, null, occurredAt);
        recordTerminalOperationAudit(batch, transaction, EVENT_TYPE_SUBMIT, fromStatus, STATUS_PENDING_APPROVAL,
                actorUserId, reason, null, idempotencyKey, null, occurredAt);
        appendSubmissionMaterialAudit(batch, transaction, auditBefore, submission, approvalTask.getId(), "submitForApproval", idempotencyKey, reason);
        return toResp(batch, transaction).setReleaseApprovalWorkTaskId(approvalTask.getId());
    }

    private GxpAuditStateEnvelope releaseSubmissionState(MesProEdhrReleaseTransactionDO transaction) {
        return affectedStates.withAffected(releasePreparationState(transaction),
                affectedStates.capture(transaction.getBatchExecutionId(), null, transaction.getId(), null, false));
    }

    private GxpAuditStateEnvelope releasePreparationState(MesProEdhrReleaseTransactionDO transaction) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("transaction", transaction);
        snapshot.put("checkItems", transaction == null ? List.of() : releaseCheckItemMapper.selectList(
                new LambdaQueryWrapperX<MesProEdhrReleaseCheckItemDO>()
                        .eq(MesProEdhrReleaseCheckItemDO::getReleaseTransactionId, transaction.getId())
                        .orderByAsc(MesProEdhrReleaseCheckItemDO::getId)));
        return GxpAuditStateEnvelope.builder()
                .state(transaction == null ? "ABSENT" : transaction.getReleaseStatus())
                .objectVersion(transaction == null ? null : String.valueOf(transaction.getVersion()))
                .canonicalJson(JsonUtils.toJsonString(snapshot)).build();
    }

    private cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditAppendResult appendReleasePreparationAudit(MesProEdhrBatchExecutionDO batch,
            MesProEdhrReleaseTransactionDO transaction, GxpAuditStateEnvelope before,
            String operationId, String sourceMethod, String idempotencyKey, String reason) {
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SOURCE", "BATCH_EXECUTION", String.valueOf(batch.getId()), null, null));
        Long activeOrderId = resolveSingleActiveOrderId(batch.getId());
        if (activeOrderId != null) {
            links.add(new GxpAuditRelation("SOURCE", "ACTIVE_ORDER", String.valueOf(activeOrderId), null, null));
        }
        return gxpAuditService.append(GxpAuditCommand.builder().eventSchemaVersion(2)
                .operationId(operationId).subjectId("RELEASE_TRANSACTION:" + transaction.getId())
                .subjectVersion(String.valueOf(transaction.getVersion()))
                .beforeState(before).afterState("mes.market-release.submit".equals(operationId)
                        ? releaseSubmissionState(transaction) : releasePreparationState(transaction))
                .reason(reason).reasonCode("MES_RELEASE_PREPARATION").reasonSource("SYSTEM")
                .idempotencyKey("RELEASE_PREP:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(
                        List.of(operationId, transaction.getId(), idempotencyKey))))
                .requestId(idempotencyKey).resultStatus("SUCCESS").sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl#" + sourceMethod)
                .links(links).build());
    }

    private MesEdhrVerifiedMaterialGateFact requireReadyMaterialFact(MesProEdhrBatchExecutionDO batch) {
        var source = batchTraceabilityService.resolveSourcePrecheck(new MesProEdhrBatchTraceSourcePrecheckCommand().setBatchExecutionId(batch.getId()));
        var receipt = materialReceipts.getLatestVerified(TenantContextHolder.getRequiredTenantId(), batch.getId(), source.getSourceSnapshotHash());
        if (receipt == null) throw new IllegalStateException("MATERIAL_GATE_RECEIPT_REQUIRED");
        return materialReceipts.getCreationVerifiedByReceiptId(TenantContextHolder.getRequiredTenantId(), batch.getId(),
                receipt.getReceiptId(), source.getSourceSnapshotHash());
    }

    private List<MesProEdhrReleaseCheckItemDO> persistFormalPrecheckItems(Long releaseId, MesProEdhrBatchExecutionDO batch,
            LocalDateTime checkedAt, MesProEdhrFourMaterialGateResult gate) {
        List<MesProEdhrReleaseCheckItemDO> items = buildCheckItems(releaseId, batch, checkedAt, gate);
        if (items.size() != 10 || items.stream().map(MesProEdhrReleaseCheckItemDO::getCheckCode).distinct().count() != 10)
            throw new IllegalStateException("FORMAL_PRECHECK_TEN_FACTS_REQUIRED");
        for (var item : items) if (releaseCheckItemMapper.insert(item) != 1 || item.getId() == null || item.getId() <= 0)
            throw new IllegalStateException("FORMAL_PRECHECK_ITEM_INSERT_FAILED");
        return items;
    }
    /** Shared real owner kernel used by normal precheck and the formal manager handoff. */
    public MesProEdhrReleaseTransactionDO produceManagerPrecheck(MesProEdhrReleaseTransactionDO transaction,
            MesProEdhrBatchExecutionDO batch) {
        releaseCheckItemMapper.closeOpenByReleaseTransactionId(transaction.getId());
        LocalDateTime checkedAt = now();
        MesProEdhrFourMaterialGateResult gate = fourMaterialGateService.requireMaterialsReady(batch.getId());
        List<MesProEdhrReleaseCheckItemDO> items = persistFormalPrecheckItems(transaction.getId(), batch, checkedAt, gate);
        int failed = (int) items.stream().filter(this::isFailedCheck).count();
        int blocking = (int) items.stream().filter(item -> CHECK_RESULT_BLOCKER.equals(item.getCheckResult()) || SEVERITY_BLOCKER.equals(item.getSeverity())).count();
        if (failed != 0 || blocking != 0) throw exception(PRO_EDHR_RELEASE_PRECHECK_REQUIRED);
        transaction.setDhrStatus(resultOf(items, CHECK_DHR_COMPLETENESS)).setInspectionStatus(resultOf(items, CHECK_INSPECTION_RESULT))
                .setDeviationStatus(resultOf(items, CHECK_DEVIATION_CLOSED)).setReworkStatus(resultOf(items, CHECK_REWORK_CLOSED))
                .setScrapStatus(resultOf(items, CHECK_SCRAP_RECORDED)).setInventoryStatus(resultOf(items, CHECK_INVENTORY_CONSISTENCY))
                .setRequiredCheckCount(10).setFailedCheckCount(0).setBlockingCheckCount(0).setLastPrecheckAt(checkedAt)
                .setPrecheckSnapshotJson(JSON.toJSONString(buildSnapshot(batch, items, STATUS_PRECHECK_PASSED, checkedAt, gate.manifestHash())))
                .setReleaseStatus(STATUS_PRECHECK_PASSED);
        if (releaseTransactionMapper.updateById(transaction) != 1) throw new IllegalStateException("MANAGER_PRECHECK_UPDATE_FAILED");
        return transaction;
    }

    /** Active-order readiness is backed by its frozen completion and PQC facts; reports are a later user action. */
    public MesProEdhrReleaseTransactionDO produceActiveOrderManagerPrecheck(MesProEdhrReleaseTransactionDO transaction,
            MesProEdhrBatchExecutionDO batch,
            cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesProductionReleaseBusinessReadiness readiness,
            cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager.MesEdhrVerifiedActiveOrderReleaseFact fact) {
        if (readiness.hasBlockingChecks() || readiness.checks().size()!=6 || !Objects.equals(fact.batchExecutionId(),batch.getId())
                || !CHECK_RESULT_PASS.equals(readiness.inspectionStatus())
                || readiness.checks().stream().noneMatch(check -> CHECK_INSPECTION_RESULT.equals(check.checkCode())
                        && CHECK_RESULT_PASS.equals(check.checkResult()) && !SEVERITY_BLOCKER.equals(check.severity())))
            throw exception(PRO_EDHR_RELEASE_PRECHECK_REQUIRED);
        releaseCheckItemMapper.closeOpenByReleaseTransactionId(transaction.getId());
        LocalDateTime checkedAt=now();
        var items=readiness.checks().stream().map(check -> buildCompletenessSourceItem(transaction.getId(),batch,checkedAt,check)
                .setSourceObjectType("ACTIVE_ORDER_RELEASE_APPLICATION")
                .setSourceObjectId(fact.applicationId().toString()).setSourceObjectCode(fact.formalFactsHash())
                .setEvidenceHash(DigestUtil.sha256Hex(check.checkCode()+"|"+fact.formalFactsHash()+"|"+fact.pqcEvidenceHash()))).toList();
        if(items.stream().map(MesProEdhrReleaseCheckItemDO::getCheckCode).distinct().count()!=6)
            throw new IllegalStateException("ACTIVE_ORDER_PRECHECK_SIX_FACTS_REQUIRED");
        for(var item:items) if(releaseCheckItemMapper.insert(item)!=1 || item.getId()==null || item.getId()<=0)
            throw new IllegalStateException("ACTIVE_ORDER_PRECHECK_ITEM_INSERT_FAILED");
        var snapshot=buildSnapshot(batch,items,STATUS_PRECHECK_PASSED,checkedAt,null);
        snapshot.put("evidencePolicy","ACTIVE_ORDER_FORMAL_FACTS_V1");
        snapshot.put("formalFactsHash",fact.formalFactsHash());
        transaction.setRequiredCheckCount(6).setFailedCheckCount(0).setBlockingCheckCount(0).setLastPrecheckAt(checkedAt)
                .setPrecheckSnapshotJson(JSON.toJSONString(snapshot)).setReleaseStatus(STATUS_PRECHECK_PASSED);
        if(releaseTransactionMapper.updateById(transaction)!=1) throw new IllegalStateException("ACTIVE_ORDER_MANAGER_PRECHECK_UPDATE_FAILED");
        return transaction;
    }

    public MesEdhrVerifiedMaterialGateFact requireManagerReadyMaterialFact(MesProEdhrBatchExecutionDO batch) {
        return requireReadyMaterialFact(batch);
    }

    public String captureManagerPriorPrecheck(MesProEdhrReleaseTransactionDO transaction) {
        return JsonUtils.toJsonString(Map.of("transaction", transaction, "checkItems", releaseCheckItemMapper.selectList(
                new LambdaQueryWrapperX<MesProEdhrReleaseCheckItemDO>().eq(MesProEdhrReleaseCheckItemDO::getReleaseTransactionId, transaction.getId())
                        .eq(MesProEdhrReleaseCheckItemDO::getItemStatus, ITEM_STATUS_OPEN).orderByAsc(MesProEdhrReleaseCheckItemDO::getId))));
    }

    private void appendSubmissionMaterialAudit(MesProEdhrBatchExecutionDO batch, MesProEdhrReleaseTransactionDO transaction,
            GxpAuditStateEnvelope before, MesProEdhrReleaseTransactionEventDO submission, Long taskId,
            String sourceMethod, String idempotencyKey, String reason) {
        var material = requireReadyMaterialFact(batch);
        var association = submissionMaterials.build(TenantContextHolder.getRequiredTenantId(), transaction, submission, taskId, sourceMethod, material);
        var proof = material.provenance();
        List<GxpAuditRelation> links = new java.util.ArrayList<>();
        links.add(new GxpAuditRelation("SOURCE", "BATCH_EXECUTION", batch.getId().toString(), null, null));
        Long activeOrderId = resolveSingleActiveOrderId(batch.getId());
        if (activeOrderId != null) links.add(new GxpAuditRelation("SOURCE", "ACTIVE_ORDER", activeOrderId.toString(), null, null));
        links.add(new GxpAuditRelation("SOURCE", "RELEASE_SUBMISSION_EVENT", submission.getId().toString(), null, submission.getEvidenceHash()));
        links.add(MesEdhrReleaseSubmissionMaterialAssociationStore.associationRelation(association));
        links.add(new GxpAuditRelation("SOURCE", "EDHR_MATERIAL_GATE_RECEIPT", proof.sourceRowId().toString(), proof.sourceVersion(), proof.sourceHash()));
        links.add(new GxpAuditRelation("SOURCE", "GXP_AUDIT_EVENT", proof.creationEventId().toString(), null, proof.creationEventHash()));
        var result = gxpAuditService.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId("mes.market-release.submit")
                .subjectId("RELEASE_TRANSACTION:" + transaction.getId()).subjectVersion(transaction.getVersion().toString())
                .beforeState(before).afterState(releaseSubmissionState(transaction)).reason(reason).reasonCode("MES_RELEASE_PREPARATION")
                .reasonSource("SYSTEM").idempotencyKey("RELEASE_PREP:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(
                        List.of("mes.market-release.submit", transaction.getId(), idempotencyKey))))
                .requestId(idempotencyKey).resultStatus("SUCCESS").sourceType("SERVICE_METHOD")
                .sourceLocator("cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReleaseServiceImpl#" + sourceMethod)
                .links(links).evidences(List.of(new GxpAuditEvidence("RELEASE_SUBMISSION_MATERIAL_ASSOCIATION",
                        association.getAssociationId(), "1", association.getAssociationHash(), "SUBMISSION_MATERIAL"))).build());
        submissionMaterials.insert(association, result);
    }
}
