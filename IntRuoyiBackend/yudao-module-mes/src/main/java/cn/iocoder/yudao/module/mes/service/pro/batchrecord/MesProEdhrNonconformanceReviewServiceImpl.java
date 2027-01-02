package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowDiagnostics;
import cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowOperation;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewSummaryRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesActiveOrderHandoffTaskMapper;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.service.SignatureBusinessTime;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditCommand;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditEvidence;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditRelation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditStateEnvelope;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.infra.service.file.FileUploadSecurityPolicy;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrBatchExecutionRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewDisposeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewActiveOrderRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewMaterialUploadRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrDeviationNcrCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewCounterDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrNonconformanceReviewDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrReleaseTransactionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrNonconformanceReviewCounterMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrDeviationMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrDeviationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrWorkTaskStatus;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrWorkTaskService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrWorkTaskDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionOriginDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.MesPqcInspectionTaskDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetail;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesTeamLeaderActiveOrderDetailService;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.HashSet;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DISPOSITION_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_SELECTION_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_NOT_CRITICAL;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_BATCH_MISMATCH;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_NOT_OPEN;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionErrorCodeConstants.PRO_EDHR_NONCONFORMANCE_REVIEW_WORK_ORDER_STATE_REQUIRED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.DISPOSITION_CONCESSION_RELEASE;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.DISPOSITION_REWORK;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.DISPOSITION_VOID;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_RELEASE;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.SOURCE_TYPE_PQC_SUBMISSION;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.SOURCE_TYPE_ACTIVE_ORDER;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.SOURCE_TYPE_DEVIATION;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.STATUS_CLOSED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService.STATUS_PENDING_REVIEW;

@Service
@Validated
public class MesProEdhrNonconformanceReviewServiceImpl implements MesProEdhrNonconformanceReviewService {
    @jakarta.annotation.Resource private MesMarketReleaseAccess marketReleaseAccess;
    @jakarta.annotation.Resource private ElectronicSignatureVerifiedFactService verifiedSignatureFacts;
    private cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesSignatureContentProtocol.VerifiedMesSignatureContent verifiedContent(Long id) {
        ElectronicSignatureVerifiedFactService.VerifiedSignatureFact fact;
        try {
            fact = verifiedSignatureFacts.requireVerifiedFact(id);
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException rejectedSignature) {
            if (!java.util.Objects.equals(rejectedSignature.getCode(),
                    cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.ESIGN_COMMAND_INVALID.getCode()))
                throw rejectedSignature;
            var rejectedSource = exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            rejectedSource.initCause(rejectedSignature);
            throw rejectedSource;
        }
        try {
            return cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesSignatureContentProtocol.parseVerifiedContent(
                    fact, TenantContextHolder.getRequiredTenantId());
        } catch (IllegalArgumentException malformedContent) {
            var rejectedSource = exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            rejectedSource.initCause(malformedContent);
            throw rejectedSource;
        }
    }


    private static final Set<String> SUPPORTED_SOURCE_TYPES = Set.of(SOURCE_TYPE_PQC_SUBMISSION, SOURCE_TYPE_PQC_RELEASE);
    private static final Set<String> SUPPORTED_DISPOSITIONS =
            Set.of(DISPOSITION_CONCESSION_RELEASE, DISPOSITION_REWORK, DISPOSITION_VOID);
    private static final DateTimeFormatter REVIEW_CODE_MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyyMM");
    private static final long REVIEW_CODE_MAX_SERIAL = 99_999_999L;
    private static final String REVIEW_MATERIAL_DIRECTORY_PREFIX = "mes/edhr-ncr/reviews/";
    @Resource
    private MesProEdhrNonconformanceReviewMapper reviewMapper;
    @Resource
    private MesProEdhrReleaseTransactionMapper releaseTransactionMapper;
    @Resource
    private MesProEdhrWorkTaskService workTaskService;
    @Resource
    private MesProEdhrDeviationReviewTaskService deviationReviewTaskService;
    @Resource
    private MesProEdhrNonconformanceReviewCounterMapper reviewCounterMapper;
    @Resource
    private MesProEdhrDeviationMapper deviationMapper;
    @Resource
    private MesProEdhrBatchExecutionMapper batchExecutionMapper;
    @Resource
    private MesProcessPoolActiveOrderReleaseApplicationMapper releaseApplicationMapper;
    @Resource
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.handoff.MesActiveOrderHandoffService handoffService;

    @Resource private MesActiveOrderHandoffTaskMapper summaryHandoffTaskMapper;
    @Resource private AdminUserService summaryUserService;
    @Resource private MesMarketReleaseAccess summaryMarketReleaseAccess;
    @Resource
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesActiveOrderReworkCycleService reworkCycleService;
    @Resource
    private MesProProcessPoolEventMapper processPoolEventMapper;
    @Resource
    private MesProEdhrWorkTaskMapper workTaskMapper;
    @Resource
    private MesProWorkOrderMapper workOrderMapper;
    @Resource
    private MesProBatchRecordExecutionSignatureService signatureService;
    @Resource
    private MesProEdhrBatchExecutionOriginMapper batchExecutionOriginMapper;
    @Resource
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Resource
    private MesProEdhrOperationAuditService operationAuditService;
    @Resource
    private MesTeamLeaderActiveOrderDetailService activeOrderDetailService;
    @Resource
    private MesNcrPickTraceReader pickTraceReader;
    @Resource
    private FileMapper fileMapper;
    @Resource
    private GxpAuditService unifiedAudit;
    @Resource
    private cn.iocoder.yudao.module.mes.service.pro.diagnostics.MesWorkflowSignatureLockService workflowSignatureLocks;
    @Resource
    private cn.iocoder.yudao.module.system.dal.mysql.gxpaudit.GxpAuditEventMapper auditReceiptMapper;
    @Resource
    private ElectronicSignatureRecordMapper signatureRecordMapper;
    @Resource
    private cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService signatureQueryService;
    @Resource
    private FileService fileService;
    @Resource
    private FileUploadSecurityPolicy fileUploadSecurityPolicy;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("NCR_ASSIGN")
    public MesProEdhrNonconformanceReviewRespVO assignReviewer(Long id, Long qaReviewerUserId) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("qaReviewerUserId", qaReviewerUserId);
        MesWorkflowDiagnostics.reference("reviewId", id);

        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        unifiedAudit.acquireLedgerLock();
        MesProEdhrNonconformanceReviewDO review = reviewMapper.selectByIdForUpdate(id);
        if (review == null) throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        if (!STATUS_PENDING_REVIEW.equals(review.getReviewStatus()))
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        if (review.getQaReviewerUserId() != null && !Objects.equals(review.getQaReviewerUserId(), qaReviewerUserId))
            throw new IllegalArgumentException("QA评审责任已经冻结，不能通过首次指派更换责任人");
        GxpAuditStateEnvelope before = auditEnvelope("PRESENT", new TreeMap<>(Map.of(
                "reviewId", auditId(review.getId()), "reviewStatus", review.getReviewStatus(),
                "qaReviewerUserId", review.getQaReviewerUserId() == null ? "UNASSIGNED" : auditId(review.getQaReviewerUserId()))));
        handoffService.qaReviewCreated(review, qaReviewerUserId, SecurityFrameworkUtils.getLoginUserId());
        if (review.getQaReviewerUserId() == null) {
            if (reviewMapper.updateById(new MesProEdhrNonconformanceReviewDO().setId(id)
                    .setQaReviewerUserId(qaReviewerUserId)) != 1)
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
            review.setQaReviewerUserId(qaReviewerUserId);
            GxpAuditStateEnvelope after = auditEnvelope("PRESENT", new TreeMap<>(Map.of(
                    "reviewId", auditId(review.getId()), "reviewStatus", review.getReviewStatus(),
                    "qaReviewerUserId", auditId(qaReviewerUserId))));
            unifiedAudit.append(GxpAuditCommand.builder().operationId("mes.active-order-handoff.qa-reviewer-assigned")
                    .subjectId("NONCONFORMANCE_REVIEW:" + id).subjectVersion(after.getObjectVersion())
                    .beforeState(before).afterState(after).reason("发起人明确选择QA评审责任人").reasonSource("USER")
                    .resultStatus("SUCCESS").idempotencyKey("MES_NCR_QA_ASSIGN:" + TenantContextHolder.getRequiredTenantId() + ":" + id)
                    .sourceType("SERVICE_METHOD").sourceLocator(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#assignReviewer")
                    .links(List.of(new GxpAuditRelation("SUBJECT", "NONCONFORMANCE_REVIEW", auditId(id), null, null))).build());
        }
        return toResp(review);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("NCR_CREATE")
    public MesProEdhrNonconformanceReviewRespVO create(MesProEdhrNonconformanceReviewCreateReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("activeOrderId", reqVO == null ? null : reqVO.getActiveOrderId());
        MesWorkflowDiagnostics.reference("sourceId", reqVO == null ? null : reqVO.getSourceId());
        MesWorkflowDiagnostics.reference("batchExecutionId", reqVO == null ? null : reqVO.getBatchExecutionId());

        String reason = requireText(reqVO.getNonconformanceReason());
        String signaturePassword = requireSignatureCredential(reqVO.getSignaturePassword());
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        var signer = signatureService.authenticateNonconformance(actorId, signaturePassword,
                JsonUtils.toJsonString(java.util.Arrays.asList("NCR_CREATE", TenantContextHolder.getRequiredTenantId(),
                        actorId, reqVO.getActiveOrderId(), reqVO.getBatchExecutionId(), reqVO.getSourceType(),
                        reqVO.getSourceId(), reqVO.getQaReviewerUserId(), reason, StrUtil.trim(reqVO.getRemark()))));
        MesWorkflowDiagnostics.stage("SIGNATURE_LOCKS");
        workflowSignatureLocks.acquire(actorId);
        if (reqVO.getActiveOrderId() != null) {
            return createFromActiveOrder(reqVO, reason, null, signer);
        }
        String sourceType = requireSourceType(reqVO.getSourceType());
        MesProEdhrBatchExecutionDO batch = null;
        MesProcessPoolActiveOrderReleaseApplicationDO application = null;
        MesProProcessPoolEventDO pqcSubmissionEvent = null;
        if (SOURCE_TYPE_PQC_RELEASE.equals(sourceType) && reqVO.getSourceId() != null) {
            application = requirePqcReleaseApplicationForUpdate(reqVO.getSourceId());
            validatePqcReleaseReviewBatchExecutionId(application, reqVO.getBatchExecutionId());
            if (reviewMapper.selectLatestBySource(sourceType, application.getId()) != null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS);
            }
        } else if (SOURCE_TYPE_PQC_SUBMISSION.equals(sourceType) && reqVO.getSourceId() != null) {
            pqcSubmissionEvent = requirePqcSubmissionEventForUpdate(reqVO.getSourceId());
            if (reviewMapper.selectLatestBySource(sourceType, pqcSubmissionEvent.getId()) != null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS);
            }
        } else {
            batch = requireBatchExecution(reqVO.getBatchExecutionId());
            if (reviewMapper.selectPendingByBatchExecutionId(batch.getId()) != null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS);
            }
            if (Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED)
                    || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED)
                    || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED)
                    || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED)
                    || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN)) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
        }
        Long workOrderId = batch != null ? batch.getWorkOrderId()
                : application != null ? application.getWorkOrderId() : pqcSubmissionEvent.getWorkOrderId();
        MesProWorkOrderDO workOrder = lockWorkOrder(workOrderId);
        Long activeOrderId = requireActiveOrderId(resolveActiveOrderId(batch, application, pqcSubmissionEvent));
        LocalDateTime now = now();
        Boolean previousWorkOrderTemporaryFrozen = captureWorkOrderExternalFreezeAtReviewStart(workOrder, now);
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .reviewCode(buildReviewCode(now))
                .sourceType(sourceType)
                .sourceId(reqVO.getSourceId())
                .activeOrderId(activeOrderId)
                .batchExecutionId(batch == null ? null : batch.getId())
                .batchExecutionCode(batch == null ? null : batch.getBatchExecutionCode())
                .workOrderId(workOrderId)
                .workOrderCode(batch != null ? batch.getWorkOrderCode()
                        : application != null ? application.getWorkOrderCode() : workOrder.getCode())
                .batchCode(batch != null ? batch.getBatchCode()
                        : application != null ? application.getBatchCode() : workOrder.getBatchCode())
                .previousBatchStatus(batch == null ? null : batch.getStatus())
                .previousWorkOrderTemporaryFrozen(previousWorkOrderTemporaryFrozen)
                .reviewStatus(STATUS_PENDING_REVIEW)
                .nonconformanceReason(reason)
                .qaReviewerUserId(reqVO.getQaReviewerUserId())
                .frozenAt(now)
                .remark(StrUtil.trim(reqVO.getRemark()))
                .build();
        review.setTenantId(TenantContextHolder.getRequiredTenantId());
        reviewMapper.insert(review);
        handoffService.qaReviewCreated(review, review.getQaReviewerUserId(), SecurityFrameworkUtils.getLoginUserId());
        handoffService.ncrFrozen(review, SecurityFrameworkUtils.getLoginUserId());
        String createAggregateHash = buildCreateAggregateHash(review, activeOrderId, actorId);
        Long signatureId = signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                actorId, review.getId(), signer, reason, createAggregateHash);
        if (batch != null) {
            batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                    .setId(batch.getId())
                    .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN));
        }
        if (workOrder != null) {
            requireWorkOrderUpdate(workOrder.getId(), true);
        }
        recordReviewOperation("NONCONFORMANCE_REVIEW_CREATE", "创建不合格评审", review, activeOrderId,
                null, now, signatureId, null, null, null, null, "电子签名#" + signatureId, null);
        appendCreationAudit(review, signatureId, false, createAggregateHash);
        return toResp(review);
    }

    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY,
            rollbackFor = Exception.class)
    public MesProEdhrNonconformanceReviewRespVO createFromMarketReleaseRejection(
            MesProEdhrNonconformanceReviewCreateReqVO reqVO, Long releaseTransactionId, Long signatureId) {
        unifiedAudit.acquireLedgerLock();
        String reason = requireText(reqVO.getNonconformanceReason());
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        var transaction = releaseTransactionId == null ? null
                : releaseTransactionMapper.selectByIdForUpdate(releaseTransactionId);
        var application = transaction == null ? null
                : releaseApplicationMapper.selectByReleaseTransactionIdForUpdate(releaseTransactionId);
        if (transaction == null || application == null || actor == null
                || !Objects.equals(transaction.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(application.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !"REJECTED".equals(transaction.getReleaseStatus())
                || !"MARKET_RELEASE_REJECTED".equals(application.getApplicationStatus())
                || transaction.getReleaseDecisionId() == null || StrUtil.isBlank(transaction.getFinalizationPayloadHash())
                || !Objects.equals(transaction.getRejectedBy(), actor)
                || !Objects.equals(transaction.getRejectReason(), reason)
                || !Objects.equals(application.getActiveOrderId(), reqVO.getActiveOrderId())
                || !Objects.equals(application.getBatchExecutionId(), reqVO.getBatchExecutionId())
                || !Objects.equals(transaction.getBatchExecutionId(), reqVO.getBatchExecutionId())
                || !Objects.equals(transaction.getWorkOrderId(), application.getWorkOrderId())
                || reqVO.getQaReviewerUserId() == null || reqVO.getQaReviewerUserId() <= 0
                || reqVO.getSourceType() != null || reqVO.getSourceId() != null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        String action = "MARKET_RELEASE_REJECT";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
                transaction.getBatchExecutionId(), action, null, null, null, null, null, null, null,
                "EDHR_BATCH", transaction.getBatchExecutionId(), "不予上市放行", action,
                null, null, transaction.getFinalizationPayloadHash(), null);
        var signature = signatureId == null ? null : signatureRecordMapper.selectById(signatureId);
        if (signature == null || !Objects.equals(signature.getId(), signatureId)
                || !Objects.equals(signature.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(signature.getActorId(), actor) || !"MES".equals(signature.getModuleCode())
                || !action.equals(signature.getActionCode()) || !"MES_BATCH_RECORD".equals(signature.getSubjectType())
                || !subject.equals(signature.getSubjectId())
                || !Objects.equals(signature.getSubjectVersion(), MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                || !Objects.equals(signature.getReason(), reason)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        var content = verifiedContent(signatureId);
        var expected = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(new SignatureSubjectCommand(
                actor, "MES", action, "MES_BATCH_RECORD", subject, signature.getSubjectVersion(), reason));
        if (!Objects.equals(JsonUtils.parseTree(content.businessContentJson()),
                JsonUtils.parseTree(expected.canonicalContentJson()))
                || !SignatureBusinessTime.matchesStored(content.signatureFact().businessOccurredAt())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return createFromActiveOrder(reqVO, reason, signature, null);
    }

    private MesProEdhrNonconformanceReviewRespVO createFromActiveOrder(
            MesProEdhrNonconformanceReviewCreateReqVO reqVO, String reason,
            ElectronicSignatureRecordDO marketRejectionSignature,
            cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner signer) {
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(reqVO.getActiveOrderId());
        if (activeOrder == null || !"ACTIVE".equals(activeOrder.getActiveStatus())
                || activeOrder.getWorkOrderId() == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        MesProProcessPoolEventDO sourceEvent = null;
        if (reqVO.getSourceType() != null || reqVO.getSourceId() != null) {
            if (!SOURCE_TYPE_PQC_SUBMISSION.equals(reqVO.getSourceType()) || reqVO.getSourceId() == null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
            sourceEvent = requirePqcSubmissionEventForUpdate(reqVO.getSourceId());
            Long eventActiveOrderId = resolveActiveOrderId(null, null, sourceEvent);
            if (!Objects.equals(activeOrder.getId(), eventActiveOrderId)
                    || !Objects.equals(activeOrder.getWorkOrderId(), sourceEvent.getWorkOrderId())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
        }
        MesProEdhrNonconformanceReviewDO blockingReview = reviewMapper
                .selectFirstBlockingByWorkOrderId(activeOrder.getWorkOrderId());
        if (blockingReview != null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS);
        }
        MesProEdhrBatchExecutionDO batch = resolveUniqueActiveOrderBatchExecution(activeOrder);
        if (marketRejectionSignature != null && (batch == null
                || !Objects.equals(batch.getId(), reqVO.getBatchExecutionId()))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        if (batch != null) {
            validateBatchCanStartReview(batch, marketRejectionSignature != null);
        }
        MesProWorkOrderDO workOrder = lockWorkOrder(activeOrder.getWorkOrderId());
        Map<String, Object> beforeData = new TreeMap<>();
        beforeData.put("affectedState", captureAffectedState(null, activeOrder, batch, workOrder,
                null, new DispositionAuditTargets(null, null, null, null), null));
        GxpAuditStateEnvelope before = auditEnvelope("ABSENT", beforeData);
        LocalDateTime now = now();
        Boolean previousWorkOrderTemporaryFrozen = captureWorkOrderExternalFreezeAtReviewStart(workOrder, now);
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .reviewCode(buildReviewCode(now))
                .sourceType(sourceEvent == null ? SOURCE_TYPE_ACTIVE_ORDER : SOURCE_TYPE_PQC_SUBMISSION)
                .sourceId(sourceEvent == null ? activeOrder.getId() : sourceEvent.getId())
                .activeOrderId(activeOrder.getId())
                .batchExecutionId(batch == null ? null : batch.getId())
                .batchExecutionCode(batch == null ? null : batch.getBatchExecutionCode())
                .workOrderId(workOrder.getId())
                .workOrderCode(batch == null ? workOrder.getCode() : batch.getWorkOrderCode())
                .batchCode(batch == null ? workOrder.getBatchCode() : batch.getBatchCode())
                .previousBatchStatus(batch == null ? null : batch.getStatus())
                .previousWorkOrderTemporaryFrozen(previousWorkOrderTemporaryFrozen)
                .reviewStatus(STATUS_PENDING_REVIEW)
                .nonconformanceReason(reason)
                .qaReviewerUserId(reqVO.getQaReviewerUserId())
                .frozenAt(now)
                .remark(StrUtil.trim(reqVO.getRemark()))
                .build();
        review.setTenantId(TenantContextHolder.getRequiredTenantId());
        reviewMapper.insert(review);
        handoffService.qaReviewCreated(review, review.getQaReviewerUserId(), SecurityFrameworkUtils.getLoginUserId());
        handoffService.ncrFrozen(review, SecurityFrameworkUtils.getLoginUserId());
        if (batch != null) {
            batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                    .setId(batch.getId())
                    .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN));
        }
        requireWorkOrderUpdate(workOrder.getId(), true);
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        String aggregateHash = buildCreateAggregateHash(review, activeOrder.getId(), actorId);
        ElectronicSignatureRecordDO signature = marketRejectionSignature;
        if (signature == null) {
            Long createdSignatureId = signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                    actorId, review.getId(), signer, reason, aggregateHash);
            signature = requireCreationSignature(review, createdSignatureId, false, aggregateHash);
        }
        Long signatureId = signature.getId();
        recordReviewOperation("NONCONFORMANCE_REVIEW_CREATE", "创建不合格评审", review, activeOrder.getId(),
                null, now, signatureId, null, null, null, null, "电子签名#" + signatureId, null);
        MesProEdhrNonconformanceReviewDO persisted = requireAuditRow(reviewMapper.selectByIdForUpdate(review.getId()));
        MesProEdhrBatchExecutionDO afterBatch = batch == null ? null
                : requireAuditRow(batchExecutionMapper.selectByIdForUpdate(batch.getId()));
        MesProWorkOrderDO afterWorkOrder = requireAuditRow(workOrderMapper.selectByIdForUpdate(workOrder.getId()));
        GxpAuditStateEnvelope after = withAffectedState(dispositionAuditState(persisted,
                afterBatch == null ? null : afterBatch.getStatus(), afterWorkOrder.getTemporaryFrozen(), null, null, signature),
                captureAffectedState(persisted, requireAuditRow(activeOrderMapper.selectByIdForUpdate(activeOrder.getId())), afterBatch, afterWorkOrder,
                        null, new DispositionAuditTargets(null, null, null, null), null));
        appendActiveOrderCreationAudit(before, after, persisted, signature);
        return toResp(review);
    }

    private MesProEdhrBatchExecutionDO resolveUniqueActiveOrderBatchExecution(
            MesProcessPoolActiveOrderDO activeOrder) {
        // 追溯保留每次完工的来源，但已撤销申请的空批次不能作为新评审的对象。
        var withdrawnBatches = releaseApplicationMapper.selectListByActiveOrderIds(List.of(activeOrder.getId())).stream()
                .filter(app -> MesReleaseFlowStatus.PQC_RELEASE_WITHDRAWN.equals(app.getApplicationStatus()))
                .map(MesProcessPoolActiveOrderReleaseApplicationDO::getBatchExecutionId)
                .collect(java.util.stream.Collectors.toSet());
        List<Long> batchExecutionIds = batchExecutionOriginMapper
                .selectListByTraceFilter(activeOrder.getId(), activeOrder.getWorkOrderId(), null, null)
                .stream()
                .filter(origin -> MesProEdhrBatchTraceFormalSourceResolver
                        .isActiveOrderEntryType(origin.getEntryType()))
                .map(MesProEdhrBatchExecutionOriginDO::getBatchExecutionId)
                .filter(Objects::nonNull)
                .filter(id -> !withdrawnBatches.contains(id))
                .distinct()
                .toList();
        if (batchExecutionIds.isEmpty() && "ACTIVE".equals(activeOrder.getBusinessStatus())) {
            return null;
        }
        if (batchExecutionIds.size() != 1) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectByIdForUpdate(batchExecutionIds.get(0));
        if (batch == null || !Objects.equals(batch.getWorkOrderId(), activeOrder.getWorkOrderId())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return batch;
    }

    @Override
    public List<MesProEdhrNonconformanceReviewActiveOrderRespVO> listActiveOrderCandidates() {
        List<MesProcessPoolActiveOrderDO> activeOrders = activeOrderMapper.selectActiveList();
        if (activeOrders.isEmpty()) {
            return List.of();
        }
        List<Long> workOrderIds = activeOrders.stream()
                .map(MesProcessPoolActiveOrderDO::getWorkOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, MesProWorkOrderDO> workOrders = workOrderMapper.selectBatchIds(workOrderIds).stream()
                .collect(java.util.stream.Collectors.toMap(MesProWorkOrderDO::getId,
                        java.util.function.Function.identity(), (left, right) -> left));
        java.util.Set<Long> blockedWorkOrderIds = reviewMapper.selectBlockingByWorkOrderIds(workOrderIds).stream()
                .map(MesProEdhrNonconformanceReviewDO::getWorkOrderId)
                .collect(java.util.stream.Collectors.toSet());
        return activeOrders.stream()
                .filter(activeOrder -> activeOrder.getWorkOrderId() != null
                        && !blockedWorkOrderIds.contains(activeOrder.getWorkOrderId()))
                .map(activeOrder -> {
            MesProWorkOrderDO workOrder = workOrders.get(activeOrder.getWorkOrderId());
            return new MesProEdhrNonconformanceReviewActiveOrderRespVO()
                    .setId(activeOrder.getId())
                    .setWorkOrderId(activeOrder.getWorkOrderId())
                    .setWorkOrderCode(workOrder == null ? null : workOrder.getCode())
                    .setBatchCode(workOrder == null ? null : workOrder.getBatchCode())
                    .setActiveStatus(activeOrder.getActiveStatus())
                    .setBusinessStatus(activeOrder.getBusinessStatus());
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("NCR_FROM_DEVIATION")
    public MesProEdhrNonconformanceReviewRespVO createCriticalDeviationReview(
            Long actorUserId, MesProEdhrDeviationNcrCreateReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("actorUserId", actorUserId);
        MesWorkflowDiagnostics.reference("activeOrderId", reqVO == null ? null : reqVO.getActiveOrderId());
        MesWorkflowDiagnostics.reference("batchExecutionId", reqVO == null ? null : reqVO.getBatchExecutionId());

        if (actorUserId == null || actorUserId <= 0) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        String reason = requireText(reqVO.getNonconformanceReason());
        String signaturePassword = requireSignatureCredential(reqVO.getSignaturePassword());
        String idempotencyKey = requireText(reqVO.getIdempotencyKey());
        List<Long> deviationIds = normalizeDeviationIds(reqVO.getDeviationIds());
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        // Discovery takes no row lock. Completed requests retain their original signed-receipt replay contract.
        boolean existingRequest = reviewMapper.selectByTenantAndIdempotencyKey(tenantId, idempotencyKey) != null;
        var signer = existingRequest ? null : signatureService.authenticateNonconformance(actorUserId, signaturePassword,
                JsonUtils.toJsonString(java.util.Arrays.asList("NCR_FROM_DEVIATION", TenantContextHolder.getRequiredTenantId(),
                        actorUserId, idempotencyKey, reqVO.getActiveOrderId(), reqVO.getBatchExecutionId(),
                        deviationIds, reqVO.getQaReviewerUserId(), reason, StrUtil.trim(reqVO.getRemark()))));
        MesWorkflowDiagnostics.stage("SIGNATURE_LOCKS");
        workflowSignatureLocks.acquire(actorUserId);
        MesProcessPoolActiveOrderDO order = null;
        MesProEdhrBatchExecutionDO batch;
        if (reqVO.getActiveOrderId() != null) {
            order = activeOrderMapper.selectByIdForUpdate(reqVO.getActiveOrderId());
            if (order == null || !Objects.equals(order.getTenantId(), tenantId)
                    || reqVO.getBatchExecutionId() != null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
            batch = null;
        } else {
            batch = requireBatchExecutionForUpdate(reqVO.getBatchExecutionId());
        }
        String payloadHash = buildDeviationTransferPayloadHash(reqVO.getBatchExecutionId(), reqVO.getActiveOrderId(),
                deviationIds, reason, reqVO.getRemark(), reqVO.getQaReviewerUserId());
        MesProEdhrNonconformanceReviewDO replay = reviewMapper
                .selectByTenantAndIdempotencyKeyForUpdate(tenantId, idempotencyKey);
        if (replay != null) {
            if (!Objects.equals(replay.getPayloadHash(), payloadHash)
                    || replay.getQaCreateSignatureId() == null || replay.getQaCreateSignatureId() <= 0) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT);
            }
            var content = verifiedContent(replay.getQaCreateSignatureId());
            var fact = content.signatureFact();
            String aggregateHash = buildDeviationTransferSignatureHash(replay, deviationIds, payloadHash);
            String action = "NONCONFORMANCE_REVIEW_CREATE";
            String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                    null, null, null, null, null, null, null, "EDHR_NONCONFORMANCE_REVIEW", replay.getId(),
                    "eDHR不合格评审创建", action, null, null, aggregateHash, null);
            if (!Objects.equals(fact.actorId(), actorUserId) || !Objects.equals(fact.actionCode(), action)
                    || !Objects.equals(fact.subjectId(), subject)
                    || !Objects.equals(fact.reason(), reason)
                    || !SignatureBusinessTime.matchesStored(fact.businessOccurredAt())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT);
            }
            return toResp(replay);
        }
        if (signer == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_IDEMPOTENCY_CONFLICT);
        }
        if (order != null) {
            if (!"ACTIVE".equals(order.getActiveStatus())) throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            batch = resolveUniqueActiveOrderBatchExecution(order);
        }
        if (batch != null) validateBatchCanStartReview(batch);
        lockAndValidateCriticalDeviations(tenantId, reqVO.getBatchExecutionId(), reqVO.getActiveOrderId(), deviationIds);
        Long workOrderId = order == null ? batch.getWorkOrderId() : order.getWorkOrderId();
        if (reviewMapper.selectFirstBlockingByWorkOrderId(workOrderId) != null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        MesProWorkOrderDO workOrder = lockWorkOrder(workOrderId);
        if (workOrder == null) throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        LocalDateTime now = now();
        Boolean previousWorkOrderTemporaryFrozen = captureWorkOrderExternalFreezeAtReviewStart(workOrder, now);
        Long activeOrderId = order == null ? requireActiveOrderId(resolveActiveOrderId(batch, null, null)) : order.getId();
        String deviationIdsJson = JSON.toJSONString(deviationIds);
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .reviewCode(buildReviewCode(now))
                .sourceType(SOURCE_TYPE_DEVIATION)
                .sourceId(batch == null ? activeOrderId : batch.getId())
                .activeOrderId(activeOrderId)
                .batchExecutionId(batch == null ? null : batch.getId())
                .batchExecutionCode(batch == null ? null : batch.getBatchExecutionCode())
                .workOrderId(workOrder.getId())
                .workOrderCode(workOrder.getCode())
                .batchCode(workOrder.getBatchCode())
                .previousBatchStatus(batch == null ? null : batch.getStatus())
                .previousWorkOrderTemporaryFrozen(previousWorkOrderTemporaryFrozen)
                .reviewStatus(STATUS_PENDING_REVIEW)
                .nonconformanceReason(reason)
                .qaReviewerUserId(reqVO.getQaReviewerUserId())
                .deviationIdsJson(deviationIdsJson)
                .idempotencyKey(idempotencyKey)
                .payloadHash(payloadHash)
                .frozenAt(now)
                .remark(StrUtil.trim(reqVO.getRemark()))
                .build();
        review.setTenantId(TenantContextHolder.getRequiredTenantId());
        reviewMapper.insert(review);
        handoffService.qaReviewCreated(review, review.getQaReviewerUserId(), SecurityFrameworkUtils.getLoginUserId());
        handoffService.ncrFrozen(review, SecurityFrameworkUtils.getLoginUserId());
        if (review.getId() == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        }
        String signatureAggregateHash = buildDeviationTransferSignatureHash(review, deviationIds, payloadHash);
        Long signatureId = signatureService.recordAuthenticatedNonconformanceReviewCreateSignature(
                actorUserId, review.getId(), signer, reason, signatureAggregateHash);
        if (signatureId == null || reviewMapper.attachCreateSignature(tenantId, review.getId(), signatureId,
                "QA电子签名#" + signatureId, actorUserId) != 1) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        if (batch != null && batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId()).setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN)) != 1) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (workOrder != null) {
            requireWorkOrderUpdate(workOrder.getId(), true);
        }
        if (deviationMapper.closeToNonconformance(tenantId, reqVO.getBatchExecutionId(), reqVO.getActiveOrderId(), deviationIds,
                review.getId(), now) != deviationIds.size()) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        for (Long deviationId : deviationIds) {
            deviationReviewTaskService.cancelAll(deviationId, "偏差已转不合格评审关闭");
            workTaskService.completeDeviationTask(deviationId, MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_RECEIVE,
                    "偏差已转不合格评审#" + review.getId());
            workTaskService.completeDeviationTask(deviationId, MesProEdhrWorkTaskService.TASK_TYPE_DEVIATION_CORRECT,
                    "偏差已转不合格评审#" + review.getId());
        }
        recordReviewOperation("NONCONFORMANCE_REVIEW_DEVIATION_TRANSFER",
                "关键偏差转不合格评审", review, activeOrderId, null, now, signatureId,
                null, null, null, reason, "QA电子签名#" + signatureId, actorUserId);
        review.setQaCreateSignatureId(signatureId).setQaSignature("QA电子签名#" + signatureId)
                .setQaUserId(actorUserId);
        return toResp(review);
    }

    private List<Long> normalizeDeviationIds(List<Long> rawDeviationIds) {
        if (rawDeviationIds == null || rawDeviationIds.isEmpty()
                || rawDeviationIds.stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(rawDeviationIds).size() != rawDeviationIds.size()) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_SELECTION_REQUIRED);
        }
        return rawDeviationIds.stream().sorted().toList();
    }

    private List<MesProEdhrDeviationDO> lockAndValidateCriticalDeviations(
            Long tenantId, Long batchExecutionId, Long activeOrderId, List<Long> deviationIds) {
        List<MesProEdhrDeviationDO> deviations = new ArrayList<>();
        for (Long deviationId : deviationIds) {
            MesProEdhrDeviationDO deviation = deviationMapper.selectByTenantAndIdForUpdate(tenantId, deviationId);
            if (deviation == null || !Objects.equals(deviation.getBatchExecutionId(), batchExecutionId)
                    || (activeOrderId != null && !Objects.equals(deviation.getActiveOrderId(), activeOrderId))) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_BATCH_MISMATCH);
            }
            if (!"CRITICAL".equals(deviation.getLevel())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_NOT_CRITICAL);
            }
            if (!"OPEN".equals(deviation.getStatus()) || deviation.getNonconformanceReviewId() != null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DEVIATION_NOT_OPEN);
            }
            deviations.add(deviation);
        }
        return deviations;
    }

    private String buildDeviationTransferPayloadHash(Long batchExecutionId, Long activeOrderId, List<Long> deviationIds,
                                                     String reason, String remark, Long qaReviewerUserId) {
        JSONObject payload = new JSONObject(true);
        payload.put("sourceType", SOURCE_TYPE_DEVIATION);
        payload.put("qaReviewerUserId", qaReviewerUserId);
        payload.put("batchExecutionId", batchExecutionId);
        if (activeOrderId != null) payload.put("activeOrderId", activeOrderId);
        payload.put("deviationIds", deviationIds);
        payload.put("nonconformanceReason", reason);
        payload.put("remark", StrUtil.trim(remark));
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }

    private String buildDeviationTransferSignatureHash(MesProEdhrNonconformanceReviewDO review,
                                                        List<Long> deviationIds, String payloadHash) {
        JSONObject payload = new JSONObject(true);
        payload.put("reviewId", review.getId());
        if (review.getActiveOrderId() != null) payload.put("activeOrderId", review.getActiveOrderId());
        payload.put("reviewCode", review.getReviewCode());
        payload.put("batchExecutionId", review.getBatchExecutionId());
        payload.put("deviationIds", deviationIds);
        payload.put("payloadHash", payloadHash);
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("NCR_REJECT_BATCH")
    public MesProEdhrNonconformanceReviewRespVO rejectBatch(MesProEdhrBatchExecutionRejectReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("batchExecutionId", reqVO == null ? null : reqVO.getBatchExecutionId());

        String reason = requireText(reqVO.getNonconformanceReason());
        String signaturePassword = requireSignatureCredential(reqVO.getSignaturePassword());
        MesWorkflowDiagnostics.stage("AUDIT_LEDGER_LOCK");
        unifiedAudit.acquireLedgerLock();
        MesProEdhrBatchExecutionDO batch = requireBatchExecutionForUpdate(reqVO.getBatchExecutionId());
        validateBatchCanStartReview(batch);
        Long releaseOwnerUserId = SecurityFrameworkUtils.getLoginUserId();
        String aggregateHash = buildReleaseOwnerRejectAggregateHash(batch, reason, releaseOwnerUserId, reqVO.getQaReviewerUserId());
        Long signatureId = signatureService.recordBatchActionSignature(
                releaseOwnerUserId, batch.getId(), signaturePassword, reason,
                MesProBatchRecordExecutionSignatureService.ACTION_NONCONFORMANCE_REJECT,
                "eDHR不合格评审发起", aggregateHash);
        MesProEdhrNonconformanceReviewDO review = createBatchReview(
                batch, SOURCE_TYPE_PQC_RELEASE, null, reason, "上市放行负责人电子签名#" + signatureId,
                signatureId, reqVO.getQaReviewerUserId());
        appendCreationAudit(review, signatureId, true, aggregateHash);
        return toResp(review);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @MesWorkflowOperation("NCR_DISPOSE")
    public MesProEdhrNonconformanceReviewRespVO dispose(MesProEdhrNonconformanceReviewDisposeReqVO reqVO) {
        MesWorkflowDiagnostics.transaction();
        MesWorkflowDiagnostics.reference("reviewId", reqVO == null ? null : reqVO.getId());

        String disposition = requireDisposition(reqVO.getDisposition());
        String reviewOpinion = requireText(reqVO.getReviewOpinion());
        String signaturePassword = requireSignatureCredential(reqVO.getSignaturePassword());
        Long qaUserId = SecurityFrameworkUtils.getLoginUserId();
        var signer = signatureService.authenticateNonconformance(qaUserId, signaturePassword,
                "NCR_DISPOSE:" + reqVO.getId());
        workflowSignatureLocks.acquire(qaUserId);
        // Discover ownership without holding the review lock. All decisions use the locked row below.
        MesProEdhrNonconformanceReviewDO discoveredReview = reviewMapper.selectById(reqVO.getId());
        if (discoveredReview == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        }
        MesWorkflowDiagnostics.stage("VERIFY_DISPOSITION_MATERIALS");
        ResolvedReviewMaterials reviewMaterials = resolveReviewMaterials(discoveredReview.getId(), reqVO.getReviewMaterials(),
                reqVO.getReviewMaterialEvents());
        String reviewMaterialUrl = reviewMaterials.summaryUrl();
        Long reviewMaterialFileId = reviewMaterials.primaryFileId();
        MesProEdhrBatchExecutionDO sourceBatch = discoveredReview.getActiveOrderId() == null
                && discoveredReview.getBatchExecutionId() != null
                ? requireAuditRow(batchExecutionMapper.selectById(discoveredReview.getBatchExecutionId())) : null;
        MesProcessPoolActiveOrderReleaseApplicationDO sourceApplication = discoveredReview.getActiveOrderId() == null
                && SOURCE_TYPE_PQC_RELEASE.equals(discoveredReview.getSourceType()) && discoveredReview.getSourceId() != null
                ? releaseApplicationMapper.selectById(discoveredReview.getSourceId()) : null;
        Long activeOrderId = requireActiveOrderId(discoveredReview.getActiveOrderId() != null
                ? discoveredReview.getActiveOrderId() : resolveActiveOrderId(discoveredReview, sourceBatch, sourceApplication));
        MesWorkflowDiagnostics.stage("LOCK_ACTIVE_ORDER");
        MesProcessPoolActiveOrderDO activeOrder = activeOrderMapper.selectByIdForUpdate(activeOrderId);
        if (activeOrder == null || (DISPOSITION_REWORK.equals(disposition)
                && !Objects.equals(activeOrder.getWorkOrderId(), discoveredReview.getWorkOrderId()))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        MesProWorkOrderDO workOrder = lockWorkOrder(discoveredReview.getWorkOrderId());
        MesProEdhrBatchExecutionDO batch = discoveredReview.getBatchExecutionId() == null
                ? null : requireAuditRow(batchExecutionMapper.selectByIdForUpdate(discoveredReview.getBatchExecutionId()));
        MesWorkflowDiagnostics.stage("LOCK_REVIEW");
        MesProEdhrNonconformanceReviewDO review = reviewMapper.selectByIdForUpdate(reqVO.getId());
        if (review == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        }
        if (!Objects.equals(review.getActiveOrderId(), discoveredReview.getActiveOrderId())
                || !Objects.equals(review.getWorkOrderId(), discoveredReview.getWorkOrderId())
                || !Objects.equals(review.getBatchExecutionId(), discoveredReview.getBatchExecutionId())
                || !Objects.equals(review.getSourceType(), discoveredReview.getSourceType())
                || !Objects.equals(review.getSourceId(), discoveredReview.getSourceId())
                || (review.getActiveOrderId() == null && !Objects.equals(activeOrderId,
                resolveActiveOrderId(review, batch, sourceApplication)))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        MesWorkflowDiagnostics.reference("activeOrderId", review.getActiveOrderId());
        MesWorkflowDiagnostics.reference("workOrderId", review.getWorkOrderId());
        MesWorkflowDiagnostics.reference("batchExecutionId", review.getBatchExecutionId());
        MesWorkflowDiagnostics.state("beforeReviewStatus", review.getReviewStatus());
        MesWorkflowDiagnostics.state("disposition", disposition);
        if (STATUS_CLOSED.equals(review.getReviewStatus()) && DISPOSITION_REWORK.equals(disposition)) {
            verifyReworkReplay(review, disposition, reviewMaterials, reviewOpinion);
            return toResp(review);
        }
        if (!STATUS_PENDING_REVIEW.equals(review.getReviewStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        validateBatchCanDisposeReview(batch, review);
        MesProcessPoolActiveOrderReleaseApplicationDO application = resolvePqcReleaseApplicationForReview(review);
        if (application != null && !Objects.equals(activeOrderId, application.getActiveOrderId())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        if (review.getPreviousWorkOrderTemporaryFrozen() == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_WORK_ORDER_STATE_REQUIRED);
        }
        Integer nextBatchStatus = batch == null ? null : DISPOSITION_VOID.equals(disposition)
                ? MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED
                : DISPOSITION_REWORK.equals(disposition)
                ? MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED : review.getPreviousBatchStatus();
        handoffService.assertQaCanDispose(review.getId(), activeOrderId, qaUserId);
        DispositionAuditTargets auditTargets = resolveDispositionAuditTargets(application, review.getId(), disposition);
        GxpAuditStateEnvelope auditBefore = withAffectedState(dispositionAuditState(review,
                batch == null ? null : batch.getStatus(), workOrder == null ? null : workOrder.getTemporaryFrozen(),
                application, auditTargets.existingReworkId(), null), captureAffectedState(review, activeOrder,
                batch, workOrder, application, auditTargets, auditTargets.existingReworkId()));
        String qaDispositionAggregateHash = buildQaDispositionAggregateHash(review, disposition, reviewMaterialUrl,
                reviewMaterialFileId, reviewMaterials.materialsJson(), reviewOpinion, qaUserId);
        MesWorkflowDiagnostics.stage("SIGN_QA_DISPOSITION");
        Long qaDispositionSignatureId = signatureService.recordAuthenticatedQaDispositionSignature(qaUserId, review.getId(),
                signer, reviewOpinion, qaDispositionAggregateHash);
        ElectronicSignatureRecordDO auditSignature = requireDispositionAuditSignature(
                qaDispositionSignatureId, qaUserId, review.getId(), reviewOpinion, qaDispositionAggregateHash);
        LocalDateTime now = now();
        String qaSignature = "电子签名#" + qaDispositionSignatureId;
        String qaSignatureSnapshotJson = buildQaSignatureSnapshotJson(review, qaUserId, qaDispositionSignatureId,
                disposition, auditSignature.getSignedAt(), qaDispositionAggregateHash);
        MesProEdhrNonconformanceReviewDO update = new MesProEdhrNonconformanceReviewDO()
                .setId(review.getId())
                .setActiveOrderId(activeOrderId)
                .setReviewStatus(STATUS_CLOSED)
                .setDisposition(disposition)
                .setReviewMaterialUrl(reviewMaterialUrl)
                .setReviewMaterialFileId(reviewMaterialFileId)
                .setReviewMaterialsJson(reviewMaterials.materialsJson())
                .setReviewOpinion(reviewOpinion)
                .setQaSignature(qaSignature)
                .setQaUserId(qaUserId)
                .setClosedAt(now)
                .setUnfrozenAt(DISPOSITION_VOID.equals(disposition) ? null : now)
                .setVoidedAt(DISPOSITION_VOID.equals(disposition) ? now : null);
        update.setTraceSnapshotJson(buildTraceSnapshotJson(review, update, nextBatchStatus, qaSignatureSnapshotJson));
        MesWorkflowDiagnostics.stage("PERSIST_DISPOSITION");
        if (reviewMapper.updateById(update) != 1) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (batch != null) {
            if (batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                    .setId(batch.getId())
                    .setStatus(nextBatchStatus)) != 1) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
        }
        MesWorkflowDiagnostics.stage("RECOMPUTE_ORDER_FREEZE");
        Boolean resultingFreeze = workOrder == null ? null
                : recomputeWorkOrderTemporaryFreeze(workOrder, review, disposition, now);
        if (workOrder != null) {
            requireWorkOrderUpdate(workOrder.getId(), resultingFreeze);
        }
        if (application != null && (DISPOSITION_REWORK.equals(disposition) || DISPOSITION_VOID.equals(disposition))) {
            MesProEdhrWorkTaskDO task = requirePqcTaskForUpdate(application);
            String decision = "NONCONFORMANCE_" + disposition.toUpperCase();
            int applicationUpdated = releaseApplicationMapper.closeLifecycleFromNonconformance(
                    application.getId(), application.getVersion(), decision, review.getId());
            if (applicationUpdated != 1) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
            if (!MesProEdhrWorkTaskStatus.DONE.equals(task.getStatus())
                    && workTaskMapper.completePqcQaClosureTask(task.getId(), application.getId(),
                    review.getId(), now, decision) != 1) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
            closeManagerReleaseForNonconformance(application, decision, qaUserId, now);
        }
        Long reworkActiveOrderId = null;
        if (batch != null && DISPOSITION_VOID.equals(disposition)) {
            workTaskService.cancelActiveFillTasksByBatch(batch.getId(), "不合格评审作废#" + review.getId());
        }
        if (DISPOSITION_REWORK.equals(disposition)) {
            MesWorkflowDiagnostics.stage("CREATE_REWORK_CYCLE");
            reworkActiveOrderId = reworkCycleService.start(activeOrderId, review.getWorkOrderId(), review.getId(), now);
        }
        recordReviewOperation("NONCONFORMANCE_REVIEW_DISPOSE", disposeActionName(disposition), review, activeOrderId,
                disposition, now, qaDispositionSignatureId, reviewMaterialUrl, reviewMaterialFileId,
                reviewMaterials.materialsJson(), reviewOpinion, qaSignature, qaUserId);
        // Current reads observe the actual rows written by the whole caller transaction.
        MesProEdhrNonconformanceReviewDO auditAfterReview = requireAuditRow(reviewMapper.selectByIdForUpdate(review.getId()));
        MesProEdhrBatchExecutionDO afterBatch = batch == null ? null
                : requireAuditRow(batchExecutionMapper.selectByIdForUpdate(batch.getId()));
        MesProWorkOrderDO afterWorkOrder = workOrder == null ? null
                : requireAuditRow(workOrderMapper.selectByIdForUpdate(workOrder.getId()));
        MesProcessPoolActiveOrderReleaseApplicationDO afterApplication = application == null ? null
                : requireAuditRow(releaseApplicationMapper.selectByIdForUpdate(application.getId()));
        GxpAuditStateEnvelope auditAfter = withAffectedState(dispositionAuditState(auditAfterReview,
                afterBatch == null ? null : afterBatch.getStatus(),
                afterWorkOrder == null ? null : afterWorkOrder.getTemporaryFrozen(),
                afterApplication, reworkActiveOrderId, auditSignature), captureAffectedState(auditAfterReview,
                requireAuditRow(activeOrderMapper.selectByIdForUpdate(activeOrderId)), afterBatch, afterWorkOrder,
                afterApplication, auditTargets, reworkActiveOrderId));
        MesWorkflowDiagnostics.stage("APPEND_DISPOSITION_AUDIT");
        appendDispositionAudit(auditBefore, auditAfter, auditAfterReview, afterApplication,
                reworkActiveOrderId, auditSignature);
        handoffService.qaDisposed(auditAfterReview, activeOrderId, reworkActiveOrderId, qaUserId);
        return toResp(reviewMapper.selectById(review.getId()));
    }

    private ElectronicSignatureRecordDO requireDispositionAuditSignature(
            Long signatureId, Long actorId, Long reviewId, String reason, String aggregateHash) {
        String action = MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION;
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(0L, action,
                null, null, null, null, null, null, null, "EDHR_NONCONFORMANCE_REVIEW", reviewId,
                "eDHR不合格评审处置", action, null, null, aggregateHash, null);
        ElectronicSignatureRecordDO record = signatureId == null ? null : signatureRecordMapper.selectById(signatureId);
        var expected = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(new SignatureSubjectCommand(
                actorId, "MES", action, "MES_BATCH_RECORD", subject,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject), reason));
        if (actorId == null || record == null || !Objects.equals(signatureId, record.getId())
                || !Objects.equals(TenantContextHolder.getRequiredTenantId(), record.getTenantId())
                || !Objects.equals(actorId, record.getActorId()) || !"MES".equals(record.getModuleCode())
                || !action.equals(record.getActionCode()) || !"MES_BATCH_RECORD".equals(record.getSubjectType())
                || !subject.equals(record.getSubjectId()) || !Objects.equals(expected.subjectVersion(), record.getSubjectVersion())
                || !Objects.equals(reason, record.getReason()) || !"VALID".equals(record.getVerificationStatus())
                || StrUtil.isBlank(record.getCanonicalContentJson()) || StrUtil.isBlank(record.getContentHash())
                || !JsonUtils.parseTree(expected.canonicalContentJson()).equals(JsonUtils.parseTree(verifiedContent(record.getId()).businessContentJson()))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        // Native JSON storage may change formatting; use the signature kernel's canonical verification protocol.
        var verification = verifiedContent(signatureId).signatureFact().verification();
        if (verification == null || !Objects.equals(signatureId, verification.signatureId())
                || !"VALID".equals(verification.verificationStatus())
                || !Objects.equals(record.getContentHash(), verification.storedContentHash())
                || !Objects.equals(record.getContentHash(), verification.calculatedContentHash())
                || StrUtil.isBlank(record.getEvidenceHash())
                || !Objects.equals(record.getEvidenceHash(), verification.storedEvidenceHash())
                || !Objects.equals(record.getEvidenceHash(), verification.calculatedEvidenceHash())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return record;
    }

    private GxpAuditStateEnvelope dispositionAuditState(MesProEdhrNonconformanceReviewDO review,
            Integer batchStatus, Boolean temporaryFrozen,
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long reworkActiveOrderId,
            ElectronicSignatureRecordDO signature) {
        Map<String, Object> data = new TreeMap<>();
        data.put("reviewId", auditId(review.getId()));
        data.put("sourceType", review.getSourceType());
        data.put("sourceId", auditId(review.getSourceId()));
        data.put("activeOrderId", auditId(review.getActiveOrderId()));
        data.put("batchExecutionId", auditId(review.getBatchExecutionId()));
        data.put("batchStatus", batchStatus == null ? null : batchStatus.toString());
        data.put("workOrderId", auditId(review.getWorkOrderId()));
        data.put("previousWorkOrderTemporaryFrozen", review.getPreviousWorkOrderTemporaryFrozen());
        data.put("temporaryFrozen", temporaryFrozen);
        data.put("reviewStatus", review.getReviewStatus());
        data.put("disposition", review.getDisposition());
        data.put("nonconformanceReason", review.getNonconformanceReason());
        data.put("reviewOpinion", review.getReviewOpinion());
        data.put("qaReviewerUserId", auditId(review.getQaReviewerUserId()));
        List<Map<String, Object>> materials = new ArrayList<>();
        if (StrUtil.isNotBlank(review.getReviewMaterialsJson())) {
            var source = JSON.parseObject(review.getReviewMaterialsJson()).getJSONArray("activeMaterials");
            if (source == null) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
            for (int i = 0; i < source.size(); i++) {
                JSONObject material = source.getJSONObject(i);
                Map<String, Object> item = new TreeMap<>();
                item.put("fileId", material.getString("fileId"));
                item.put("configId", material.getString("configId"));
                item.put("fileName", material.getString("fileName"));
                item.put("path", material.getString("path"));
                // infra_file has no persisted content digest. Do not label metadata hashes as file hashes.
                item.put("sha256", null);
                item.put("hashAvailability", "NOT_RECORDED_BY_FILE_SOURCE");
                materials.add(item);
            }
        }
        data.put("materials", materials);
        data.put("signatureRecordId", signature == null ? null : auditId(signature.getId()));
        data.put("signatureContentHash", signature == null ? null : signature.getContentHash());
        data.put("applicationId", application == null ? null : auditId(application.getId()));
        data.put("reworkActiveOrderId", auditId(reworkActiveOrderId));
        // Tree nodes preserve explicit nulls despite the application's NON_NULL mapper configuration.
        String canonical = JsonUtils.toJsonString(JsonUtils.parseTree(JSON.toJSONString(data,
                com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue)));
        return GxpAuditStateEnvelope.builder().state("PRESENT")
                .objectVersion("sha256:" + DigestUtil.sha256Hex(canonical)).canonicalJson(canonical).build();
    }

    private record DispositionAuditTargets(Long pqcTaskId, Long managerTaskId,
                                           Long transactionId, Long existingReworkId) { }

    private DispositionAuditTargets resolveDispositionAuditTargets(
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long reviewId, String disposition) {
        Long pqcTaskId = null;
        Long managerTaskId = null;
        Long transactionId = null;
        if (application != null && !DISPOSITION_CONCESSION_RELEASE.equals(disposition)) {
            pqcTaskId = application.getPqcReleaseWorkTaskId();
            transactionId = application.getReleaseTransactionId();
            if (transactionId == null) {
                managerTaskId = application.getReleaseApprovalWorkTaskId();
            } else {
                var transaction = requireAuditRow(releaseTransactionMapper.selectByIdForUpdate(transactionId));
                MesProEdhrWorkTaskDO task;
                if (MesProEdhrReleaseServiceImpl.STATUS_REJECTED.equals(transaction.getReleaseStatus())
                        || MesProEdhrReleaseServiceImpl.STATUS_WITHDRAWN.equals(transaction.getReleaseStatus())) {
                    task = application.getReleaseApprovalWorkTaskId() == null ? null
                            : workTaskMapper.selectByIdForUpdate(application.getReleaseApprovalWorkTaskId());
                    if (task == null || !"RELEASE_APPROVE".equals(task.getTaskType())
                            || !"RELEASE_TRANSACTION".equals(task.getBusinessScopeType())
                            || !Objects.equals(transactionId, task.getBusinessScopeId())) {
                        throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
                    }
                } else {
                    task = workTaskMapper.selectOne(new QueryWrapper<MesProEdhrWorkTaskDO>()
                        .eq("business_scope_type", "RELEASE_TRANSACTION").eq("business_scope_id", transactionId)
                        .eq("task_type", "RELEASE_APPROVE")
                        .in("status", MesProEdhrWorkTaskStatus.TODO, MesProEdhrWorkTaskStatus.DOING,
                                MesProEdhrWorkTaskStatus.OVERDUE)
                        .orderByDesc("id").last("FOR UPDATE"));
                }
                managerTaskId = task == null ? null : task.getId();
            }
        }
        MesProcessPoolActiveOrderDO existing = DISPOSITION_REWORK.equals(disposition)
                ? activeOrderMapper.selectOne(new QueryWrapper<MesProcessPoolActiveOrderDO>()
                        .eq("rework_review_id", reviewId).last("FOR UPDATE")) : null;
        return new DispositionAuditTargets(pqcTaskId, managerTaskId, transactionId,
                existing == null ? null : existing.getId());
    }

    private Map<String, Object> captureAffectedState(MesProEdhrNonconformanceReviewDO review,
            MesProcessPoolActiveOrderDO activeOrder, MesProEdhrBatchExecutionDO batch, MesProWorkOrderDO workOrder,
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            DispositionAuditTargets targets, Long reworkActiveOrderId) {
        Map<String, Object> data = new TreeMap<>();
        data.put("nonconformanceReview", review);
        data.put("workOrder", workOrder);
        data.put("batchExecution", batch);
        data.put("sourceActiveOrder", activeOrder);
        data.put("releaseApplication", application);
        data.put("pqcReleaseTask", targets.pqcTaskId() == null ? null
                : requireAuditRow(workTaskMapper.selectByIdForUpdate(targets.pqcTaskId())));
        data.put("managerReleaseTask", targets.managerTaskId() == null ? null
                : requireAuditRow(workTaskMapper.selectByIdForUpdate(targets.managerTaskId())));
        data.put("managerReleaseTransaction", targets.transactionId() == null ? null
                : requireAuditRow(releaseTransactionMapper.selectByIdForUpdate(targets.transactionId())));
        data.put("reworkActiveOrder", null);
        data.put("reworkProcessSnapshots", List.of());
        data.put("reworkPqcTasks", List.of());
        if (reworkActiveOrderId != null) {
            MesProcessPoolActiveOrderDO cycle = requireAuditRow(activeOrderMapper.selectByIdForUpdate(reworkActiveOrderId));
            if (!Objects.equals(cycle.getReworkSourceActiveOrderId(), activeOrder.getId())
                    || review == null || !Objects.equals(cycle.getReworkReviewId(), review.getId())
                    || !Objects.equals(cycle.getWorkOrderId(), review.getWorkOrderId())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
            var snapshots = processSnapshotMapper.selectListByActiveOrderIdForUpdate(reworkActiveOrderId);
            var tasks = pqcInspectionTaskMapper.selectListByActiveOrderIdForUpdate(reworkActiveOrderId);
            if (snapshots == null || snapshots.isEmpty() || tasks == null || tasks.isEmpty()
                    || snapshots.stream().anyMatch(row -> row.getId() == null
                        || !Objects.equals(row.getActiveOrderId(), reworkActiveOrderId)
                        || !Objects.equals(row.getWorkOrderId(), review.getWorkOrderId()))
                    || tasks.stream().anyMatch(row -> row.getId() == null
                        || !Objects.equals(row.getActiveOrderId(), reworkActiveOrderId)
                        || !Objects.equals(row.getWorkOrderId(), review.getWorkOrderId()))) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
            }
            data.put("reworkActiveOrder", cycle);
            data.put("reworkProcessSnapshots", snapshots.stream()
                    .sorted(java.util.Comparator.comparing(row -> row.getId())).toList());
            data.put("reworkPqcTasks", tasks.stream()
                    .sorted(java.util.Comparator.comparing(row -> row.getId())).toList());
        }
        return data;
    }

    private <T> T requireAuditRow(T row) {
        if (row == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return row;
    }

    private GxpAuditStateEnvelope withAffectedState(GxpAuditStateEnvelope state, Map<String, Object> affected) {
        Map<String, Object> data = new TreeMap<>(JSON.parseObject(state.getCanonicalJson()));
        data.put("affectedState", affected);
        return auditEnvelope(state.getState(), data);
    }

    private GxpAuditStateEnvelope auditEnvelope(String state, Map<String, Object> data) {
        // Serialize immediately: later mapper updates must not mutate the before-state.
        String canonical = JsonUtils.toJsonString(JsonUtils.parseTree(JSON.toJSONString(data,
                com.alibaba.fastjson.serializer.SerializerFeature.WriteMapNullValue)));
        return GxpAuditStateEnvelope.builder().state(state)
                .objectVersion("sha256:" + DigestUtil.sha256Hex(canonical)).canonicalJson(canonical).build();
    }

    private void appendActiveOrderCreationAudit(GxpAuditStateEnvelope before, GxpAuditStateEnvelope after,
            MesProEdhrNonconformanceReviewDO review, ElectronicSignatureRecordDO signature) {
        String operation = "mes.nonconformance.create";
        Map<String, Object> identity = new TreeMap<>();
        identity.put("tenantId", TenantContextHolder.getRequiredTenantId().toString());
        identity.put("operationId", operation);
        identity.put("identity", List.of(auditId(review.getId())));
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "NONCONFORMANCE_REVIEW", auditId(review.getId()), null, null));
        addDispositionRelation(links, "ACTIVE_ORDER", review.getActiveOrderId());
        addDispositionRelation(links, "WORK_ORDER", review.getWorkOrderId());
        addDispositionRelation(links, "BATCH_EXECUTION", review.getBatchExecutionId());
        links.add(new GxpAuditRelation("SIGNATURE", "ELECTRONIC_SIGNATURE", auditId(signature.getId()),
                signature.getSubjectVersion(), signature.getContentHash()));
        unifiedAudit.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId(operation)
                .subjectId(auditId(review.getId())).subjectVersion(after.getObjectVersion())
                .reason(review.getNonconformanceReason()).reasonSource("USER").resultStatus("SUCCESS")
                .beforeState(before).afterState(after)
                .idempotencyKey("GXP2:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(identity)))
                .sourceType("SERVICE_METHOD")
                .sourceLocator(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#create")
                .signatureRecordId(auditId(signature.getId())).signatureContentHash(signature.getContentHash())
                .links(links).evidences(List.of(new GxpAuditEvidence("SIGNATURE", auditId(signature.getId()),
                        signature.getSubjectVersion(), signature.getContentHash(), signature.getActionCode()))).build());
    }

    private void appendDispositionAudit(GxpAuditStateEnvelope before, GxpAuditStateEnvelope after,
            MesProEdhrNonconformanceReviewDO review, MesProcessPoolActiveOrderReleaseApplicationDO application,
            Long reworkActiveOrderId, ElectronicSignatureRecordDO signature) {
        String operation = "mes.nonconformance." + (DISPOSITION_CONCESSION_RELEASE.equals(review.getDisposition())
                ? "concession" : review.getDisposition());
        Map<String, Object> identity = new TreeMap<>();
        identity.put("tenantId", TenantContextHolder.getRequiredTenantId().toString());
        identity.put("operationId", operation);
        identity.put("identity", List.of(auditId(review.getId()), review.getDisposition()));
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "NONCONFORMANCE_REVIEW", auditId(review.getId()), null, null));
        links.add(new GxpAuditRelation("AFFECTED", "ACTIVE_ORDER", auditId(review.getActiveOrderId()), null, null));
        links.add(new GxpAuditRelation("AFFECTED", "WORK_ORDER", auditId(review.getWorkOrderId()), null, null));
        if (review.getBatchExecutionId() != null) {
            links.add(new GxpAuditRelation("AFFECTED", "BATCH_EXECUTION", auditId(review.getBatchExecutionId()), null, null));
        }
        if (application != null) {
            links.add(new GxpAuditRelation("AFFECTED", "RELEASE_APPLICATION", auditId(application.getId()), null, null));
            if (!DISPOSITION_CONCESSION_RELEASE.equals(review.getDisposition())) {
                addDispositionRelation(links, "WORK_TASK", application.getPqcReleaseWorkTaskId());
                addDispositionRelation(links, "WORK_TASK", application.getReleaseApprovalWorkTaskId());
                addDispositionRelation(links, "RELEASE_TRANSACTION", application.getReleaseTransactionId());
            }
        }
        if (reworkActiveOrderId != null) {
            links.add(new GxpAuditRelation("REWORK_CYCLE", "ACTIVE_ORDER", auditId(reworkActiveOrderId), null, null));
        }
        links.add(new GxpAuditRelation("SIGNATURE", "ELECTRONIC_SIGNATURE", auditId(signature.getId()),
                signature.getSubjectVersion(), signature.getContentHash()));
        unifiedAudit.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId(operation)
                .subjectId(auditId(review.getId())).subjectVersion(after.getObjectVersion())
                .reason(review.getReviewOpinion()).reasonSource("USER").resultStatus("SUCCESS")
                .beforeState(before).afterState(after)
                .idempotencyKey("GXP2:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(identity)))
                .sourceType("SERVICE_METHOD").sourceLocator(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#dispose")
                .signatureRecordId(auditId(signature.getId())).signatureContentHash(signature.getContentHash())
                .links(links).evidences(List.of(new GxpAuditEvidence("SIGNATURE", auditId(signature.getId()),
                        signature.getSubjectVersion(), signature.getContentHash(), "QA_DISPOSITION"))).build());
    }

    private ElectronicSignatureRecordDO requireCreationSignature(MesProEdhrNonconformanceReviewDO review,
            Long signatureId, boolean batchRejection, String aggregateHash) {
        String action = batchRejection ? "NONCONFORMANCE_REJECT" : "NONCONFORMANCE_REVIEW_CREATE";
        String subject = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(
                batchRejection ? review.getBatchExecutionId() : 0L, action,
                null, null, null, null, null, null, null,
                batchRejection ? "EDHR_BATCH" : "EDHR_NONCONFORMANCE_REVIEW",
                batchRejection ? review.getBatchExecutionId() : review.getId(),
                batchRejection ? "eDHR不合格评审发起" : "eDHR不合格评审创建", action,
                null, null, aggregateHash, null);
        ElectronicSignatureRecordDO signature = signatureId == null ? null : signatureRecordMapper.selectById(signatureId);
        if (signature == null || !Objects.equals(signature.getId(), signatureId)
                || !Objects.equals(signature.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(signature.getActorId(), SecurityFrameworkUtils.getLoginUserId())
                || !Objects.equals(signature.getModuleCode(), "MES")
                || !Objects.equals(signature.getActionCode(), action)
                || !Objects.equals(signature.getSubjectType(), "MES_BATCH_RECORD")
                || !Objects.equals(signature.getSubjectId(), subject)
                || !Objects.equals(signature.getSubjectVersion(), MesBatchRecordSignatureSubjectAdapter.subjectVersion(subject))
                || !Objects.equals(signature.getReason(), review.getNonconformanceReason())
                || !Objects.equals(signature.getVerificationStatus(), "VALID")
                || StrUtil.isBlank(signature.getContentHash())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        var expected = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(
                new cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand(
                        signature.getActorId(), "MES", action, "MES_BATCH_RECORD", subject,
                        signature.getSubjectVersion(), review.getNonconformanceReason()));
        if (!Objects.equals(JsonUtils.parseTree(verifiedContent(signature.getId()).businessContentJson()),
                JsonUtils.parseTree(expected.canonicalContentJson()))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        var verification = verifiedContent(signatureId).signatureFact().verification();
        if (verification == null || !Objects.equals(verification.signatureId(), signatureId)
                || !"VALID".equals(verification.verificationStatus())
                || !Objects.equals(signature.getContentHash(), verification.storedContentHash())
                || !Objects.equals(signature.getContentHash(), verification.calculatedContentHash())
                || !Objects.equals(verification.storedEvidenceHash(), verification.calculatedEvidenceHash())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return signature;
    }

    private void appendCreationAudit(MesProEdhrNonconformanceReviewDO review, Long signatureId,
                                     boolean batchRejection, String aggregateHash) {
        String action = batchRejection ? "NONCONFORMANCE_REJECT" : "NONCONFORMANCE_REVIEW_CREATE";
        ElectronicSignatureRecordDO signature = requireCreationSignature(review, signatureId, batchRejection, aggregateHash);
        GxpAuditStateEnvelope after = dispositionAuditState(review,
                review.getBatchExecutionId() == null ? null : MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN,
                true, null, null, signature);
        Map<String, Object> identity = new TreeMap<>();
        identity.put("tenantId", TenantContextHolder.getRequiredTenantId().toString());
        identity.put("operationId", "mes.nonconformance.create");
        identity.put("identity", List.of(auditId(review.getId())));
        List<GxpAuditRelation> links = new ArrayList<>();
        links.add(new GxpAuditRelation("SUBJECT", "NONCONFORMANCE_REVIEW", auditId(review.getId()), null, null));
        addDispositionRelation(links, "ACTIVE_ORDER", review.getActiveOrderId());
        addDispositionRelation(links, "WORK_ORDER", review.getWorkOrderId());
        addDispositionRelation(links, "BATCH_EXECUTION", review.getBatchExecutionId());
        if (SOURCE_TYPE_PQC_RELEASE.equals(review.getSourceType())) {
            addDispositionRelation(links, "RELEASE_APPLICATION", review.getSourceId());
        }
        links.add(new GxpAuditRelation("SIGNATURE", "ELECTRONIC_SIGNATURE", auditId(signatureId),
                signature.getSubjectVersion(), signature.getContentHash()));
        unifiedAudit.append(GxpAuditCommand.builder().eventSchemaVersion(2).operationId("mes.nonconformance.create")
                .subjectId(auditId(review.getId())).subjectVersion(after.getObjectVersion())
                .reason(review.getNonconformanceReason()).reasonSource("USER").resultStatus("SUCCESS")
                .beforeState(GxpAuditStateEnvelope.builder().state("ABSENT").canonicalJson("{}").build()).afterState(after)
                .idempotencyKey("GXP2:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(identity)))
                .sourceType("SERVICE_METHOD").sourceLocator(MesProEdhrNonconformanceReviewServiceImpl.class.getName() + "#"
                        + (batchRejection ? "rejectBatch" : "create"))
                .signatureRecordId(auditId(signatureId)).signatureContentHash(signature.getContentHash())
                .links(links).evidences(List.of(new GxpAuditEvidence("SIGNATURE", auditId(signatureId),
                        signature.getSubjectVersion(), signature.getContentHash(), action))).build());
    }

    private static void addDispositionRelation(List<GxpAuditRelation> links, String type, Long id) {
        if (id != null) {
            links.add(new GxpAuditRelation("AFFECTED", type, auditId(id), null, null));
        }
    }

    private static String auditId(Long id) {
        return id == null ? null : id.toString();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MesProEdhrNonconformanceReviewMaterialUploadRespVO uploadMaterial(Long reviewId, String fileName,
                                                                               String contentType, byte[] content) {
        if (reviewId == null || reviewId <= 0 || content == null || content.length == 0) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        if (StrUtil.isBlank(StrUtil.trim(fileName))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        MesProEdhrNonconformanceReviewDO review = reviewMapper.selectById(reviewId);
        if (review == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        }
        if (!STATUS_PENDING_REVIEW.equals(review.getReviewStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        handoffService.assertQaCanDispose(review.getId(), review.getActiveOrderId(),
                SecurityFrameworkUtils.getLoginUserId());
        fileUploadSecurityPolicy.validate(fileName, content);
        String directory = reviewMaterialDirectory(reviewId) + "/" + java.util.UUID.randomUUID();
        Long fileId = fileService.createFileAndReturnId(content, fileName, directory,
                StrUtil.isBlank(contentType) ? null : StrUtil.trim(contentType));
        if (fileId == null || fileId <= 0) {
            throw new IllegalStateException("文件服务未返回有效文件编号，不能确认评审材料上传成功。");
        }
        FileDO file = fileService.getFile(fileId);
        validateUploadedReviewMaterial(directory, fileName, content.length, fileId, file);
        MesProEdhrNonconformanceReviewMaterialUploadRespVO response =
                new MesProEdhrNonconformanceReviewMaterialUploadRespVO();
        response.setFileId(file.getId());
        response.setUrl(file.getUrl());
        response.setFileName(file.getName());
        response.setConfigId(file.getConfigId());
        response.setPath(file.getPath());
        response.setType(file.getType());
        response.setSize(file.getSize());
        return response;
    }

    private void closeManagerReleaseForNonconformance(
            MesProcessPoolActiveOrderReleaseApplicationDO application,
            String decision, Long qaUserId, LocalDateTime closedAt) {
        if (application == null || application.getReleaseTransactionId() == null) {
            if (application != null && application.getReleaseApprovalWorkTaskId() != null) {
                workTaskService.cancelReleaseApprovalTaskById(
                        application.getReleaseApprovalWorkTaskId(), decision);
            }
            return;
        }
        MesProEdhrReleaseTransactionDO transaction = releaseTransactionMapper
                .selectByIdForUpdate(application.getReleaseTransactionId());
        if (transaction == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        if (MesProEdhrReleaseServiceImpl.STATUS_PENDING_APPROVAL.equals(transaction.getReleaseStatus())) {
            Integer version = transaction.getVersion();
            if (version == null || version <= 0) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
            int updated = releaseTransactionMapper.updateById(new MesProEdhrReleaseTransactionDO()
                    .setId(transaction.getId())
                    .setReleaseStatus(MesProEdhrReleaseServiceImpl.STATUS_REJECTED)
                    .setRejectedBy(qaUserId)
                    .setRejectedAt(closedAt)
                    .setRejectReason(decision)
                    .setVersion(version == null ? null : version + 1));
            if (updated != 1) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
            workTaskService.cancelReleaseApprovalTask(transaction.getId(), decision);
            return;
        }
        if (MesProEdhrReleaseServiceImpl.STATUS_REJECTED.equals(transaction.getReleaseStatus())
                || MesProEdhrReleaseServiceImpl.STATUS_WITHDRAWN.equals(transaction.getReleaseStatus())) {
            // The negative market decision has already completed its task; resolve its formal ID,
            // rather than searching only active tasks and treating the completed task as missing.
            if (application.getReleaseApprovalWorkTaskId() == null) {
                throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
            }
            workTaskService.cancelReleaseApprovalTaskById(application.getReleaseApprovalWorkTaskId(), decision);
            return;
        }
        throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
    }

    @Override
    public MesProEdhrNonconformanceReviewRespVO get(Long id) {
        MesProEdhrNonconformanceReviewDO review = reviewMapper.selectById(id);
        if (review == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        }
        return toResp(review);
    }

    static ElectronicSignatureVerifiedFactService.VerifiedSignatureFact
            dispositionSignature(MesProEdhrNonconformanceReviewDO review,
                    ElectronicSignatureVerifiedFactService signatures) {
        var trace = JSON.parseObject(review.getTraceSnapshotJson());
        var snapshot = trace == null ? null : trace.getJSONObject("qaSignatureSnapshotJson");
        if (snapshot == null) return null;
        Long id = snapshot.getLong("signatureId");
        if (id == null || !Objects.equals(review.getId(), snapshot.getLong("reviewId"))
                || !Objects.equals(review.getQaUserId(), snapshot.getLong("qaUserId"))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        var fact = signatures.requireVerifiedFact(id);
        var subject = MesSignatureContentProtocol.parseVerifiedContent(fact, TenantContextHolder.getRequiredTenantId()).subject();
        if (!id.equals(fact.id()) || !Objects.equals(fact.actorId(), review.getQaUserId())
                || !MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION.equals(fact.actionCode())
                || !"EDHR_NONCONFORMANCE_REVIEW".equals(subject.reviewSourceType())
                || !review.getId().toString().equals(subject.reviewSourceId())
                || !Objects.equals(snapshot.getString("aggregateHash"), subject.cellValuesHash())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return fact;
    }

    @Override
    public MesProEdhrNonconformanceReviewSummaryRespVO getSummary(Long id) {
        Long activeOrderId = requireReviewActiveOrder(id);
        summaryMarketReleaseAccess.requireActiveOrderReadable(activeOrderId);
        var review = reviewMapper.selectById(id);
        var result = new MesProEdhrNonconformanceReviewSummaryRespVO().setReview(toResp(review))
                .setQaReviewerName(summaryUserName(review.getQaReviewerUserId()))
                .setQaUserName(summaryUserName(review.getQaUserId()));
        var task = summaryHandoffTaskMapper.byIdentity(activeOrderId, "QA_REVIEW", "NONCONFORMANCE_REVIEW", id, id);
        if (task == null) {
            if (review.getQaReviewerUserId() != null) throw new IllegalStateException("评审缺少原周期正式QA交接任务");
            return result;
        }
        if (!Objects.equals(task.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(task.getActiveOrderId(), activeOrderId)
                || !Objects.equals(task.getWorkOrderId(), review.getWorkOrderId())
                || !Objects.equals(task.getSourceId(), id) || !Objects.equals(task.getRoundId(), id)
                || !"QA_REVIEW".equals(task.getTaskType()) || !"NONCONFORMANCE_REVIEW".equals(task.getSourceType())
                || task.getId() == null || Boolean.TRUE.equals(task.getNotificationOnly())
                || !java.util.Set.of("TODO", "DONE", "CANCELED").contains(task.getStatus() == null ? "" : task.getStatus())) {
            throw new IllegalStateException("评审QA交接任务身份或状态不一致");
        }
        return result.setQaTaskId(task.getId()).setQaTaskStatus(task.getStatus());
    }

    private String summaryUserName(Long userId) {
        if (userId == null) return null;
        var user = summaryUserService.getUser(userId);
        if (user == null || !Objects.equals(user.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || StrUtil.isBlank(user.getNickname())) throw new IllegalStateException("评审关联QA人员资料缺失");
        return user.getNickname();
    }

    @Override
    @Transactional(readOnly = true)
    public MesTeamLeaderActiveOrderDetail getActiveOrderDetail(Long id) {
        var context = requireReviewOrder(id);
        Long activeOrderId = context.order().getId();
        summaryMarketReleaseAccess.requireActiveOrderReadable(activeOrderId);
        var detail = activeOrderDetailService.getArchivedFormalDetail(activeOrderId);
        return detail.setReviewPickTrace(pickTraceReader.read(context.order(), context.workOrderCode(), detail));
    }

    @Override
    public MesTeamLeaderActiveOrderDetail getActiveOrderSignatureDetail(Long id, Long signatureId) {
        return activeOrderDetailService.getArchivedSignatureDetail(requireReviewActiveOrder(id), signatureId);
    }

    /** The review's persisted cycle is authoritative, including after rework replaces the active order. */
    @Override
    public Long requireReviewActiveOrder(Long id) {
        return requireReviewOrder(id).order().getId();
    }

    private record ReviewOrder(MesProcessPoolActiveOrderDO order, String workOrderCode) {}

    private ReviewOrder requireReviewOrder(Long id) {
        if (id == null || id <= 0) throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        MesProEdhrNonconformanceReviewDO review = reviewMapper.selectById(id);
        if (review == null) throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_NOT_EXISTS);
        Long activeOrderId = requireActiveOrderId(review.getActiveOrderId());
        MesProcessPoolActiveOrderDO order = activeOrderMapper.selectByIdIgnoreDeleted(activeOrderId);
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId();
        if (order == null || !Objects.equals(review.getId(), id)
                || !Objects.equals(review.getTenantId(), tenantId) || !Objects.equals(order.getTenantId(), tenantId)
                || !Objects.equals(order.getId(), activeOrderId) || review.getWorkOrderId() == null
                || !Objects.equals(order.getWorkOrderId(), review.getWorkOrderId())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return new ReviewOrder(order, review.getWorkOrderCode());
    }

    @Override
    public PageResult<MesProEdhrNonconformanceReviewRespVO> getPage(
            MesProEdhrNonconformanceReviewPageReqVO reqVO) {
        PageResult<MesProEdhrNonconformanceReviewDO> page = reviewMapper.selectPage(reqVO);
        return new PageResult<>(toResponses(page.getList()), page.getTotal());
    }

    @Override
    public PageResult<MesProEdhrNonconformanceReviewRespVO> getPendingPage(
            MesProEdhrNonconformanceReviewPageReqVO reqVO) {
        PageResult<MesProEdhrNonconformanceReviewDO> page = reviewMapper.selectPendingPage(reqVO);
        return new PageResult<>(toResponses(page.getList()), page.getTotal());
    }

    @Override
    public List<MesProEdhrNonconformanceReviewRespVO> listByBatchExecutionId(Long batchExecutionId) {
        return toResponses(reviewMapper.selectListByBatchExecutionId(batchExecutionId));
    }

    @Override
    public boolean isBatchFrozen(Long batchExecutionId) {
        if (batchExecutionId == null) {
            return false;
        }
        if (reviewMapper.selectPendingByBatchExecutionId(batchExecutionId) != null) {
            return true;
        }
        List<Long> activeOrderIds = batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        for (Long activeOrderId : activeOrderIds) {
            if (reviewMapper.selectFirstBlockingPqcSubmissionByActiveOrderId(activeOrderId) != null) {
                return true;
            }
        }
        MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(batchExecutionId);
        return batch != null && batch.getWorkOrderId() != null
                && reviewMapper.selectFirstBlockingByWorkOrderId(batch.getWorkOrderId()) != null;
    }

    @Override
    public void ensureBatchNotFrozen(Long batchExecutionId, String actionName) {
        MesProEdhrNonconformanceReviewDO pendingReview = batchExecutionId == null
                ? null : reviewMapper.selectPendingByBatchExecutionId(batchExecutionId);
        if (pendingReview == null && batchExecutionId != null) {
            List<Long> activeOrderIds = batchExecutionOriginMapper.selectListByBatchExecutionId(batchExecutionId).stream()
                    .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            for (Long activeOrderId : activeOrderIds) {
                pendingReview = reviewMapper.selectFirstBlockingPqcSubmissionByActiveOrderId(activeOrderId);
                if (pendingReview != null) {
                    break;
                }
            }
            if (pendingReview == null) {
                MesProEdhrBatchExecutionDO batch = batchExecutionMapper.selectById(batchExecutionId);
                if (batch != null && batch.getWorkOrderId() != null) {
                    pendingReview = reviewMapper.selectFirstBlockingByWorkOrderId(batch.getWorkOrderId());
                }
            }
        }
        if (pendingReview != null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED,
                    actionName, buildPendingReviewFreezeDetail(actionName, pendingReview));
        }
    }

    @Override
    public void ensureWorkOrderNotFrozen(Long workOrderId, String actionName) {
        MesProEdhrNonconformanceReviewDO blockingReview = workOrderId == null
                ? null : reviewMapper.selectFirstBlockingByWorkOrderId(workOrderId);
        if (blockingReview != null) {
            String branch = STATUS_PENDING_REVIEW.equals(blockingReview.getReviewStatus())
                    ? "待处置不合格评审" : "作废处置不合格评审";
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED,
                    actionName, buildReviewFreezeDetail(actionName, branch, blockingReview));
        }
        if (workOrderId != null) {
            MesProWorkOrderDO workOrder = lockWorkOrder(workOrderId);
            if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
                throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                                .PRO_WORK_ORDER_TEMPORARY_FROZEN_OPERATION_FORBIDDEN,
                        actionName, buildWorkOrderFreezeDetail(actionName, workOrderId, "工单临时冻结"));
            }
        }
    }

    @Override
    public void ensurePqcSubmissionNotFrozen(Long activeOrderId, Long workOrderId, String actionName) {
        Long requiredActiveOrderId = requireActiveOrderId(activeOrderId);
        MesProEdhrNonconformanceReviewDO blockingReview =
                reviewMapper.selectFirstBlockingPqcSubmissionByActiveOrderId(requiredActiveOrderId);
        if (blockingReview != null) {
            String branch = STATUS_PENDING_REVIEW.equals(blockingReview.getReviewStatus())
                    ? "待处置不合格评审" : "作废处置不合格评审";
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_FROZEN_ACTION_LOCKED,
                    actionName, buildReviewFreezeDetail(actionName, branch, blockingReview));
        }
        if (workOrderId != null) {
            MesProWorkOrderDO workOrder = lockWorkOrder(workOrderId);
            if (Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
                throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                                .PRO_WORK_ORDER_TEMPORARY_FROZEN_OPERATION_FORBIDDEN,
                        actionName, buildWorkOrderFreezeDetail(actionName, workOrderId, "工单临时冻结"));
            }
        }
    }

    private String buildPendingReviewFreezeDetail(String actionName, MesProEdhrNonconformanceReviewDO review) {
        return buildReviewFreezeDetail(actionName, "待处置不合格评审", review);
    }

    private String buildReviewFreezeDetail(String actionName, String branch, MesProEdhrNonconformanceReviewDO review) {
        return "冻结分支=" + branch
                + ", action=" + actionName
                + ", batchExecutionId=" + review.getBatchExecutionId()
                + ", workOrderId=" + review.getWorkOrderId()
                + ", reviewId=" + review.getId()
                + ", reviewCode=" + review.getReviewCode()
                + ", sourceType=" + review.getSourceType()
                + ", sourceId=" + review.getSourceId();
    }

    private String buildWorkOrderFreezeDetail(String actionName, Long workOrderId, String branch) {
        return "冻结分支=" + branch
                + ", action=" + actionName
                + ", workOrderId=" + workOrderId;
    }

    private void verifyReworkReplay(MesProEdhrNonconformanceReviewDO review, String disposition,
                                     ResolvedReviewMaterials materials, String opinion) {
        JSONObject trace = JSON.parseObject(review.getTraceSnapshotJson());
        JSONObject signature = trace == null ? null : trace.getJSONObject("qaSignatureSnapshotJson");
        Long actor = SecurityFrameworkUtils.getLoginUserId();
        String hash = buildQaDispositionAggregateHash(review, disposition, materials.summaryUrl(),
                materials.primaryFileId(), materials.materialsJson(), opinion, actor);
        if (!DISPOSITION_REWORK.equals(review.getDisposition())
                || !Objects.equals(review.getQaUserId(), actor) || signature == null
                || signature.getLong("signatureId") == null || signature.getLong("signatureId") <= 0
                || !Objects.equals(signature.getLong("reviewId"), review.getId())
                || !Objects.equals(signature.getString("aggregateHash"), hash)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        ElectronicSignatureRecordDO storedSignature = requireDispositionAuditSignature(
                signature.getLong("signatureId"), actor, review.getId(), opinion, hash);
        if (!SignatureBusinessTime.matchesStored(storedSignature.getBusinessOccurredAt())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        var cycle = activeOrderMapper.selectByReworkReviewId(review.getId());
        if (cycle == null || !Objects.equals(cycle.getWorkOrderId(), review.getWorkOrderId())
                || !Objects.equals(cycle.getReworkSourceActiveOrderId(), review.getActiveOrderId())) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        Map<String, Object> identity = new TreeMap<>();
        identity.put("tenantId", TenantContextHolder.getRequiredTenantId().toString());
        identity.put("operationId", "mes.nonconformance.rework");
        identity.put("identity", List.of(auditId(review.getId()), DISPOSITION_REWORK));
        String key = "GXP2:" + DigestUtil.sha256Hex(JsonUtils.toJsonString(identity));
        if (cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode.disabled()) return;
        var receipt = auditReceiptMapper.selectByIdempotencyKeyForUpdate(TenantContextHolder.getRequiredTenantId(), key);
        if (receipt == null) {
            throw exception(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.GXP_AUDIT_RECEIPT_MISSING, key);
        }
        if (!Objects.equals(receipt.getTenantId(), TenantContextHolder.getRequiredTenantId())
                || !Objects.equals(receipt.getOperationId(), "mes.nonconformance.rework")
                || !Objects.equals(receipt.getSubjectType(), "NONCONFORMANCE_REVIEW")
                || !Objects.equals(receipt.getSubjectId(), auditId(review.getId()))
                || !Objects.equals(receipt.getIdempotencyKey(), key)
                || !Objects.equals(receipt.getActorId(), actor)
                || !Objects.equals(receipt.getSignatureRecordId(), auditId(signature.getLong("signatureId")))
                || !Objects.equals(receipt.getResultStatus(), "SUCCESS")) {
            throw exception(cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.GXP_AUDIT_IDEMPOTENCY_CONFLICT, key);
        }
    }

    private MesProEdhrBatchExecutionDO requireBatchExecution(Long batchExecutionId) {
        marketReleaseAccess.requireReadable(batchExecutionId);
        MesProEdhrBatchExecutionDO batch = batchExecutionId == null ? null : batchExecutionMapper.selectById(batchExecutionId);
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return batch;
    }

    private MesProEdhrBatchExecutionDO requireBatchExecutionForUpdate(Long batchExecutionId) {
        marketReleaseAccess.requireWritable(batchExecutionId);
        MesProEdhrBatchExecutionDO batch = batchExecutionId == null
                ? null : batchExecutionMapper.selectByIdForUpdate(batchExecutionId);
        if (batch == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_NOT_EXISTS);
        }
        return batch;
    }

    private void validateBatchCanStartReview(MesProEdhrBatchExecutionDO batch) {
        validateBatchCanStartReview(batch, false);
    }

    private void validateBatchCanStartReview(MesProEdhrBatchExecutionDO batch, boolean marketRejectionHandoff) {
        marketReleaseAccess.requireWritable(batch.getId());
        if (reviewMapper.selectPendingByBatchExecutionId(batch.getId()) != null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_PENDING_EXISTS);
        }
        if (Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED)
                || (!marketRejectionHandoff
                    && Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED))
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
    }

    private MesProEdhrNonconformanceReviewDO createBatchReview(MesProEdhrBatchExecutionDO batch,
                                                               String sourceType,
                                                               Long sourceId,
                                                               String reason,
                                                               String remark,
                                                               Long signatureId, Long qaReviewerUserId) {
        MesProWorkOrderDO workOrder = lockWorkOrder(batch.getWorkOrderId());
        LocalDateTime now = now();
        Boolean previousWorkOrderTemporaryFrozen = captureWorkOrderExternalFreezeAtReviewStart(workOrder, now);
        Long activeOrderId = requireActiveOrderId(resolveActiveOrderId(batch, null, null));
        MesProEdhrNonconformanceReviewDO review = MesProEdhrNonconformanceReviewDO.builder()
                .reviewCode(buildReviewCode(now))
                .sourceType(sourceType)
                .sourceId(sourceId)
                .activeOrderId(activeOrderId)
                .batchExecutionId(batch.getId())
                .batchExecutionCode(batch.getBatchExecutionCode())
                .workOrderId(batch.getWorkOrderId())
                .workOrderCode(batch.getWorkOrderCode())
                .batchCode(batch.getBatchCode())
                .previousBatchStatus(batch.getStatus())
                .previousWorkOrderTemporaryFrozen(previousWorkOrderTemporaryFrozen)
                .reviewStatus(STATUS_PENDING_REVIEW)
                .nonconformanceReason(reason)
                .qaReviewerUserId(qaReviewerUserId)
                .frozenAt(now)
                .remark(StrUtil.trim(remark))
                .build();
        review.setTenantId(TenantContextHolder.getRequiredTenantId());
        reviewMapper.insert(review);
        handoffService.qaReviewCreated(review, review.getQaReviewerUserId(), SecurityFrameworkUtils.getLoginUserId());
        handoffService.ncrFrozen(review, SecurityFrameworkUtils.getLoginUserId());
        batchExecutionMapper.updateById(new MesProEdhrBatchExecutionDO()
                .setId(batch.getId())
                .setStatus(MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_FROZEN));
        if (workOrder != null) {
            requireWorkOrderUpdate(workOrder.getId(), true);
        }
        recordReviewOperation("NONCONFORMANCE_REVIEW_CREATE", "创建不合格评审", review, activeOrderId,
                null, now, signatureId, null, null, null, null, "电子签名#" + signatureId, null);
        return review;
    }

    private void validateBatchCanDisposeReview(MesProEdhrBatchExecutionDO batch,
                                               MesProEdhrNonconformanceReviewDO review) {
        if (batch == null) {
            return;
        }
        if (review.getPreviousBatchStatus() == null
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_CLOSED)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_ARCHIVED)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_REJECTED)
                || Objects.equals(batch.getStatus(), MesProEdhrBatchExecutionServiceImpl.BATCH_STATUS_VOIDED)) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
    }

    private String buildCreateAggregateHash(MesProEdhrNonconformanceReviewDO review, Long activeOrderId,
                                            Long actorId) {
        JSONObject payload = new JSONObject(true);
        payload.put("reviewId", review.getId());
        payload.put("reviewCode", review.getReviewCode());
        payload.put("activeOrderId", activeOrderId);
        payload.put("sourceType", review.getSourceType());
        payload.put("sourceId", review.getSourceId());
        payload.put("batchExecutionId", review.getBatchExecutionId());
        payload.put("workOrderId", review.getWorkOrderId());
        payload.put("nonconformanceReason", review.getNonconformanceReason());
        payload.put("actorId", actorId);
        payload.put("qaReviewerUserId", review.getQaReviewerUserId());
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO requirePqcReleaseApplicationForUpdate(Long applicationId) {
        MesProcessPoolActiveOrderReleaseApplicationDO application = releaseApplicationMapper
                .selectByIdForUpdate(applicationId);
        if (application == null
                || !MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(application.getApplicationStatus())
                || application.getWorkOrderId() == null || application.getVersion() == null
                || application.getVersion() <= 0) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return application;
    }

    private MesProProcessPoolEventDO requirePqcSubmissionEventForUpdate(Long eventId) {
        MesProProcessPoolEventDO event = processPoolEventMapper.selectByIdForUpdate(eventId);
        if (event == null || !MesProProcessPoolEventDO.EVENT_TYPE_PQC_INSPECTION.equals(event.getEventType())
                || event.getWorkOrderId() == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return event;
    }

    private MesProWorkOrderDO lockWorkOrder(Long workOrderId) {
        if (workOrderId == null) {
            return null;
        }
        MesProWorkOrderDO workOrder = workOrderMapper.selectByIdForUpdate(workOrderId);
        if (workOrder == null) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_EXISTS);
        }
        return workOrder;
    }

    private Boolean captureWorkOrderExternalFreezeAtReviewStart(MesProWorkOrderDO workOrder, LocalDateTime frozenAt) {
        if (workOrder == null) {
            return null;
        }
        if (!Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
            return Boolean.FALSE;
        }
        List<MesProEdhrNonconformanceReviewDO> lifecycleReviews =
                reviewMapper.selectFreezeLifecycleByWorkOrderId(workOrder.getId());
        boolean alreadyFrozenByReview = lifecycleReviews.stream().anyMatch(this::isReviewFreezeBlocking);
        if (!alreadyFrozenByReview) {
            return Boolean.TRUE;
        }
        return hasExternalFreezeInLifecycle(lifecycleReviews, new FreezeWindow(null, frozenAt,
                LocalDateTime.MAX, false), true);
    }

    private boolean recomputeWorkOrderTemporaryFreeze(MesProWorkOrderDO workOrder,
                                                     MesProEdhrNonconformanceReviewDO closingReview,
                                                     String disposition,
                                                     LocalDateTime closedAt) {
        if (DISPOSITION_VOID.equals(disposition)) {
            return true;
        }
        List<MesProEdhrNonconformanceReviewDO> lifecycleReviews =
                reviewMapper.selectFreezeLifecycleByWorkOrderId(closingReview.getWorkOrderId());
        if (lifecycleReviews.stream()
                .anyMatch(review -> !Objects.equals(review.getId(), closingReview.getId())
                        && isReviewFreezeBlocking(review))) {
            return true;
        }
        if (!Boolean.TRUE.equals(workOrder.getTemporaryFrozen())) {
            return false;
        }
        return hasExternalFreezeInLifecycle(lifecycleReviews,
                toFreezeWindow(closingReview, closingReview.getId(), disposition, closedAt, false), false);
    }

    private boolean hasExternalFreezeInLifecycle(List<MesProEdhrNonconformanceReviewDO> reviews,
                                                 FreezeWindow anchor,
                                                 boolean extendBlockingWindows) {
        List<FreezeWindow> windows = new ArrayList<>();
        boolean anchorIncluded = false;
        for (MesProEdhrNonconformanceReviewDO review : reviews) {
            if (Objects.equals(review.getId(), anchor.id)) {
                windows.add(anchor);
                anchorIncluded = true;
                continue;
            }
            FreezeWindow window = toFreezeWindow(review, anchor.id, null, null, extendBlockingWindows);
            windows.add(window);
        }
        if (!anchorIncluded) {
            windows.add(anchor);
        }
        LocalDateTime cycleStart = anchor.start;
        LocalDateTime cycleEnd = anchor.end;
        boolean changed;
        do {
            changed = false;
            for (FreezeWindow window : windows) {
                if (!overlaps(window, cycleStart, cycleEnd)) {
                    continue;
                }
                if (window.start.isBefore(cycleStart)) {
                    cycleStart = window.start;
                    changed = true;
                }
                if (window.end.isAfter(cycleEnd)) {
                    cycleEnd = window.end;
                    changed = true;
                }
            }
        } while (changed);
        for (FreezeWindow window : windows) {
            if (window.start.equals(cycleStart) && overlaps(window, cycleStart, cycleEnd)
                    && window.previousExternalFreeze) {
                return true;
            }
        }
        return false;
    }

    private FreezeWindow toFreezeWindow(MesProEdhrNonconformanceReviewDO review,
                                        Long closingReviewId,
                                        String closingDisposition,
                                        LocalDateTime closingAt,
                                        boolean extendBlockingWindows) {
        LocalDateTime start = requireFreezeWindowStart(review);
        LocalDateTime end;
        if (Objects.equals(review.getId(), closingReviewId) && closingAt != null) {
            end = DISPOSITION_VOID.equals(closingDisposition) ? LocalDateTime.MAX : closingAt;
        } else if (extendBlockingWindows && isReviewFreezeBlocking(review)) {
            end = LocalDateTime.MAX;
        } else if (review.getClosedAt() != null) {
            end = review.getClosedAt();
        } else if (isReviewFreezeBlocking(review)) {
            end = LocalDateTime.MAX;
        } else {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_WORK_ORDER_STATE_REQUIRED);
        }
        return new FreezeWindow(review.getId(), start, end,
                Boolean.TRUE.equals(review.getPreviousWorkOrderTemporaryFrozen()));
    }

    private LocalDateTime requireFreezeWindowStart(MesProEdhrNonconformanceReviewDO review) {
        if (review.getFrozenAt() == null) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_WORK_ORDER_STATE_REQUIRED);
        }
        return review.getFrozenAt();
    }

    private boolean overlaps(FreezeWindow window, LocalDateTime start, LocalDateTime end) {
        return !window.start.isAfter(end) && !window.end.isBefore(start);
    }

    private boolean isReviewFreezeBlocking(MesProEdhrNonconformanceReviewDO review) {
        return STATUS_PENDING_REVIEW.equals(review.getReviewStatus())
                || DISPOSITION_VOID.equals(review.getDisposition());
    }

    private void requireWorkOrderUpdate(Long workOrderId, Boolean temporaryFrozen) {
        if (workOrderMapper.updateTemporaryFrozenByIds(List.of(workOrderId), temporaryFrozen) != 1) {
            throw exception(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_WORK_ORDER_NOT_EXISTS);
        }
    }

    private MesProEdhrWorkTaskDO requirePqcTaskForUpdate(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (application.getPqcReleaseWorkTaskId() == null) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        MesProEdhrWorkTaskDO lockedTask = workTaskMapper.selectByIdForUpdate(application.getPqcReleaseWorkTaskId());
        if (lockedTask == null || !"PQC_PRODUCTION_RELEASE".equals(lockedTask.getTaskType())
                || !"RELEASE_APPLICATION".equals(lockedTask.getBusinessScopeType())
                || !Objects.equals(application.getId(), lockedTask.getBusinessScopeId())
                || !List.of(MesProEdhrWorkTaskStatus.TODO, MesProEdhrWorkTaskStatus.DOING,
                MesProEdhrWorkTaskStatus.OVERDUE, MesProEdhrWorkTaskStatus.DONE).contains(lockedTask.getStatus())) {
            throw exception(PRO_EDHR_BATCH_EXECUTION_STATUS_INVALID);
        }
        return lockedTask;
    }

    private MesProcessPoolActiveOrderReleaseApplicationDO resolvePqcReleaseApplicationForReview(
            MesProEdhrNonconformanceReviewDO review) {
        if (SOURCE_TYPE_PQC_RELEASE.equals(review.getSourceType()) && review.getSourceId() != null) {
            return requirePqcReleaseApplicationForUpdate(review.getSourceId());
        }
        if (review.getActiveOrderId() == null) {
            return null;
        }
        LocalDateTime reviewAt = review.getFrozenAt() != null ? review.getFrozenAt()
                : review.getClosedAt() != null ? review.getClosedAt() : review.getCreateTime();
        return releaseApplicationMapper.selectListByActiveOrderIdsForUpdate(List.of(review.getActiveOrderId())).stream()
                .filter(this::isPqcReleaseApplicationOpenForNonconformance)
                .filter(application -> review.getWorkOrderId() == null
                        || Objects.equals(review.getWorkOrderId(), application.getWorkOrderId()))
                .filter(application -> reviewAt == null || application.getAppliedAt() == null
                        || !application.getAppliedAt().isAfter(reviewAt))
                .max(java.util.Comparator
                        .comparing(MesProcessPoolActiveOrderReleaseApplicationDO::getAppliedAt,
                                java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()))
                        .thenComparing(MesProcessPoolActiveOrderReleaseApplicationDO::getId))
                .orElse(null);
    }

    private boolean isPqcReleaseApplicationOpenForNonconformance(
            MesProcessPoolActiveOrderReleaseApplicationDO application) {
        return application != null && List.of(
                MesReleaseFlowStatus.PQC_RELEASE_PENDING,
                MesReleaseFlowStatus.REPORT_UPLOAD_PENDING,
                MesReleaseFlowStatus.MANAGER_RELEASE_PENDING,
                MesReleaseFlowStatus.MARKET_RELEASE_REJECTED,
                MesReleaseFlowStatus.RELEASED).contains(application.getApplicationStatus());
    }

    private void validatePqcReleaseReviewBatchExecutionId(
            MesProcessPoolActiveOrderReleaseApplicationDO application, Long requestBatchExecutionId) {
        if (requestBatchExecutionId == null) {
            return;
        }
        if (application == null || application.getBatchExecutionId() == null
                || !Objects.equals(application.getBatchExecutionId(), requestBatchExecutionId)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
    }

    private Long resolveActiveOrderId(MesProEdhrBatchExecutionDO batch,
                                      MesProcessPoolActiveOrderReleaseApplicationDO application,
                                      MesProProcessPoolEventDO pqcSubmissionEvent) {
        if (application != null) {
            return application.getActiveOrderId();
        }
        if (batch != null) {
            List<Long> activeOrderIds = batchExecutionOriginMapper.selectListByBatchExecutionId(batch.getId()).stream()
                    .map(MesProEdhrBatchExecutionOriginDO::getActiveOrderId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (activeOrderIds.size() > 1) {
                throw new IllegalStateException("不合格评审批次来源未唯一绑定活跃订单：" + batch.getId());
            }
            return activeOrderIds.isEmpty() ? null : activeOrderIds.get(0);
        }
        if (pqcSubmissionEvent != null) {
            MesPqcInspectionTaskDO task = pqcInspectionTaskMapper
                    .selectBySubmittedEventId(pqcSubmissionEvent.getId());
            if (task == null) {
                return null;
            }
            if (task.getActiveOrderId() == null
                    || !Objects.equals(task.getWorkOrderId(), pqcSubmissionEvent.getWorkOrderId())) {
                throw new IllegalStateException("不合格评审PQC提交来源未绑定活跃订单：" + pqcSubmissionEvent.getId());
            }
            return task.getActiveOrderId();
        }
        return null;
    }

    private Long resolveActiveOrderId(MesProEdhrNonconformanceReviewDO review,
                                      MesProEdhrBatchExecutionDO batch,
                                      MesProcessPoolActiveOrderReleaseApplicationDO application) {
        if (SOURCE_TYPE_PQC_SUBMISSION.equals(review.getSourceType())) {
            MesPqcInspectionTaskDO task = pqcInspectionTaskMapper.selectBySubmittedEventId(review.getSourceId());
            if (task == null) {
                return null;
            }
            if (task.getActiveOrderId() == null
                    || !Objects.equals(task.getWorkOrderId(), review.getWorkOrderId())) {
                throw new IllegalStateException("不合格评审PQC提交来源未绑定活跃订单：" + review.getSourceId());
            }
            return task.getActiveOrderId();
        }
        return resolveActiveOrderId(batch, application, null);
    }

    private Long requireActiveOrderId(Long activeOrderId) {
        if (activeOrderId == null || activeOrderId <= 0) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return activeOrderId;
    }

    private void recordReviewOperation(String operationType, String actionName,
                                       MesProEdhrNonconformanceReviewDO review, Long activeOrderId,
                                       String disposition, LocalDateTime occurredAt,
                                       Long signatureId, String reviewMaterialUrl, Long reviewMaterialFileId,
                                       String reviewMaterialsJson, String reviewOpinion, String qaSignature,
                                       Long qaUserId) {
        Map<String, Object> metadata = new java.util.LinkedHashMap<>();
        metadata.put("activeOrderId", activeOrderId);
        metadata.put("reviewId", review.getId());
        metadata.put("reviewCode", review.getReviewCode());
        metadata.put("sourceType", review.getSourceType());
        metadata.put("sourceId", review.getSourceId());
        metadata.put("batchExecutionId", review.getBatchExecutionId());
        metadata.put("workOrderId", review.getWorkOrderId());
        metadata.put("nonconformanceReason", review.getNonconformanceReason());
        metadata.put("reviewMaterialUrl", reviewMaterialUrl);
        metadata.put("reviewMaterialFileId", reviewMaterialFileId);
        metadata.put("reviewMaterialsJson", reviewMaterialsJson);
        if (review.getDeviationIdsJson() != null && !review.getDeviationIdsJson().isBlank()) {
            metadata.put("sourceDeviationIds", JSON.parseArray(review.getDeviationIdsJson()));
        }
        metadata.put("reviewOpinion", reviewOpinion);
        metadata.put("disposition", disposition);
        metadata.put("qaSignature", qaSignature);
        metadata.put("qaUserId", qaUserId);
        metadata.put("signatureId", signatureId);
        String afterSummaryHash = DigestUtil.sha256Hex(JSON.toJSONString(metadata));
        operationAuditService.recordInCallerTransaction(new MesProEdhrOperationAuditCommand()
                .setRequestId("NONCONFORMANCE-REVIEW-" + operationType + "-" + review.getId())
                .setObjectType("NONCONFORMANCE_REVIEW")
                .setObjectId(String.valueOf(review.getId()))
                .setBatchExecutionId(review.getBatchExecutionId())
                .setOperationType(operationType)
                .setActionName(actionName)
                .setActorUserId(SecurityFrameworkUtils.getLoginUserId())
                .setActorUsername(SecurityFrameworkUtils.getLoginUserNickname())
                .setPermissionCode("mes:pro-edhr:nonconformance-review:update")
                .setPermissionDecision("ALLOW")
                .setResultStatus("SUCCESS")
                .setAfterSummaryHash(afterSummaryHash)
                .setMetadataJson(JSON.toJSONString(metadata))
                .setOccurredAt(occurredAt));
    }

    private String disposeActionName(String disposition) {
        if (DISPOSITION_CONCESSION_RELEASE.equals(disposition)) {
            return "让步放行";
        }
        if (DISPOSITION_REWORK.equals(disposition)) {
            return "返工处理";
        }
        if (DISPOSITION_VOID.equals(disposition)) {
            return "作废处理";
        }
        throw new IllegalStateException("不支持的不合格评审处置动作：" + disposition);
    }

    private String requireSourceType(String rawSourceType) {
        String sourceType = StrUtil.trim(rawSourceType);
        if (!SUPPORTED_SOURCE_TYPES.contains(sourceType)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_SOURCE_INVALID);
        }
        return sourceType;
    }

    private String requireDisposition(String rawDisposition) {
        String disposition = StrUtil.trim(rawDisposition);
        if (!SUPPORTED_DISPOSITIONS.contains(disposition)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_DISPOSITION_INVALID);
        }
        return disposition;
    }

    private String requireSignatureCredential(String value) {
        if (StrUtil.isBlank(value)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        return value;
    }

    private String requireText(String value) {
        String text = StrUtil.trim(value);
        if (StrUtil.isBlank(text)) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        return text;
    }

    private ResolvedReviewMaterials resolveReviewMaterials(Long reviewId,
            List<MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO> reviewMaterials,
            List<MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO> reviewMaterialEvents) {
        // Attachments are optional; retain and validate upload/delete evidence even when none remain.
        if (reviewMaterials == null) reviewMaterials = List.of();
        List<MaterialDraft> drafts = new ArrayList<>();
        for (int index = 0; index < reviewMaterials.size(); index++) {
            MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialReqVO material = reviewMaterials.get(index);
            if (material == null || material.getFileId() == null || material.getFileId() <= 0) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            String url = material.getUrl();
            if (url != null && !url.equals(url.trim())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            drafts.add(new MaterialDraft(material.getFileId(), url,
                    material.getSortNo() == null ? index + 1 : material.getSortNo()));
        }
        Set<Long> usedFileIds = new java.util.HashSet<>();
        Map<Long, FileDO> authoritativeFilesById = new LinkedHashMap<>();
        List<Map<String, Object>> activeMaterials = new ArrayList<>();
        List<String> summaryUrls = new ArrayList<>();
        for (MaterialDraft draft : drafts) {
            if (!usedFileIds.add(draft.fileId())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            FileDO file = resolveReviewMaterialFile(reviewId, draft.fileId(), draft.url());
            authoritativeFilesById.put(draft.fileId(), file);
            Map<String, Object> active = new LinkedHashMap<>();
            active.put("url", file.getUrl());
            active.put("fileId", file.getId());
            active.put("fileName", file.getName());
            active.put("sortNo", draft.sortNo());
            active.put("configId", file.getConfigId());
            active.put("path", file.getPath());
            activeMaterials.add(active);
            summaryUrls.add(file.getUrl());
        }
        List<Map<String, Object>> events = normalizeReviewMaterialEvents(reviewMaterialEvents,
                reviewId, authoritativeFilesById);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("activeMaterials", activeMaterials);
        payload.put("reviewMaterialEvents", events);
        return new ResolvedReviewMaterials(String.join(",", summaryUrls),
                activeMaterials.isEmpty() ? null : (Long) activeMaterials.get(0).get("fileId"), JSON.toJSONString(payload));
    }

    private FileDO resolveReviewMaterialFile(Long reviewId, Long fileId, String submittedUrl) {
        FileDO file = fileMapper.selectById(fileId);
        if (file == null || file.getId() == null || !Objects.equals(fileId, file.getId())
                || file.getConfigId() == null || file.getConfigId() <= 0
                || StrUtil.isBlank(file.getPath()) || StrUtil.isBlank(file.getName())
                || StrUtil.isBlank(file.getUrl())
                || !file.getPath().startsWith(reviewMaterialDirectory(reviewId) + "/")
                || (submittedUrl != null && !Objects.equals(submittedUrl, file.getUrl()))) {
            throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
        }
        return file;
    }

    private List<Map<String, Object>> normalizeReviewMaterialEvents(
            List<MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO> reviewMaterialEvents,
            Long reviewId, Map<Long, FileDO> authoritativeFilesById) {
        if (reviewMaterialEvents == null || reviewMaterialEvents.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> events = new ArrayList<>();
        for (int index = 0; index < reviewMaterialEvents.size(); index++) {
            MesProEdhrNonconformanceReviewDisposeReqVO.ReviewMaterialEventReqVO event = reviewMaterialEvents.get(index);
            if (event == null || StrUtil.isBlank(event.getAction()) || event.getFileId() == null
                    || event.getFileId() <= 0) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            String action = StrUtil.trim(event.getAction()).toUpperCase();
            if (!"UPLOAD".equals(action) && !"DELETE".equals(action)) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            String url = event.getUrl();
            if (url != null && !url.equals(url.trim())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            FileDO file = authoritativeFilesById.get(event.getFileId());
            if (file == null) {
                file = resolveReviewMaterialFile(reviewId, event.getFileId(), url);
            } else if (url != null && !Objects.equals(url, file.getUrl())) {
                throw exception(PRO_EDHR_NONCONFORMANCE_REVIEW_REQUIRED);
            }
            Map<String, Object> normalized = new LinkedHashMap<>();
            normalized.put("action", action);
            normalized.put("fileId", file.getId());
            normalized.put("url", file.getUrl());
            normalized.put("fileName", file.getName());
            normalized.put("sequence", event.getSequence() == null ? index + 1 : event.getSequence());
            events.add(normalized);
        }
        return events;
    }

    private String reviewMaterialDirectory(Long reviewId) {
        return "tenants/" + TenantContextHolder.getRequiredTenantId() + "/"
                + REVIEW_MATERIAL_DIRECTORY_PREFIX + reviewId;
    }

    private void validateUploadedReviewMaterial(String directory, String originalName, long contentLength,
                                               Long fileId, FileDO file) {
        if (file == null || !Objects.equals(fileId, file.getId()) || file.getConfigId() == null
                || file.getConfigId() <= 0 || StrUtil.isBlank(file.getName()) || StrUtil.isBlank(file.getPath())
                || StrUtil.isBlank(file.getUrl())
                || !file.getPath().startsWith(directory + "/")
                || !Objects.equals(originalName, file.getName())
                || !Objects.equals(contentLength, file.getSize())) {
            throw new IllegalStateException("文件服务返回的评审材料身份或目录不符合当前评审。");
        }
    }

    private String buildQaDispositionAggregateHash(MesProEdhrNonconformanceReviewDO review,
                                                   String disposition,
                                                   String reviewMaterialUrl,
                                                   Long reviewMaterialFileId,
                                                   String reviewMaterialsJson,
                                                   String reviewOpinion,
                                                   Long qaUserId) {
        return MesEdhrQaDispositionAggregateHash.build(review, disposition, reviewMaterialUrl,
                reviewMaterialFileId, reviewMaterialsJson, reviewOpinion, qaUserId);
    }

    private String buildReleaseOwnerRejectAggregateHash(MesProEdhrBatchExecutionDO batch,
                                                        String reason,
                                                        Long releaseOwnerUserId, Long qaReviewerUserId) {
        JSONObject payload = new JSONObject(true);
        payload.put("batchExecutionId", batch.getId());
        payload.put("batchExecutionCode", batch.getBatchExecutionCode());
        payload.put("workOrderId", batch.getWorkOrderId());
        payload.put("workOrderCode", batch.getWorkOrderCode());
        payload.put("batchCode", batch.getBatchCode());
        payload.put("previousBatchStatus", batch.getStatus());
        payload.put("sourceType", SOURCE_TYPE_PQC_RELEASE);
        payload.put("nonconformanceReason", reason);
        payload.put("releaseOwnerUserId", releaseOwnerUserId);
        payload.put("qaReviewerUserId", qaReviewerUserId);
        return DigestUtil.sha256Hex(JSON.toJSONString(payload));
    }

    private String buildQaSignatureSnapshotJson(MesProEdhrNonconformanceReviewDO review,
                                                Long qaUserId,
                                                Long qaDispositionSignatureId,
                                                String disposition,
                                                LocalDateTime signedAt,
                                                String qaDispositionAggregateHash) {
        JSONObject qaSignatureSnapshot = new JSONObject(true);
        qaSignatureSnapshot.put("reviewId", review.getId());
        qaSignatureSnapshot.put("qaUserId", qaUserId);
        qaSignatureSnapshot.put("signatureId", qaDispositionSignatureId);
        qaSignatureSnapshot.put("actionType", MesProBatchRecordExecutionSignatureService.ACTION_QA_DISPOSITION);
        qaSignatureSnapshot.put("disposition", disposition);
        qaSignatureSnapshot.put("signedAt", signedAt);
        qaSignatureSnapshot.put("aggregateHash", qaDispositionAggregateHash);
        return JSON.toJSONString(qaSignatureSnapshot);
    }

    private String buildReviewCode(LocalDateTime occurredAt) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        reviewCounterMapper.insertOrIncrement(tenantId);
        MesProEdhrNonconformanceReviewCounterDO counter = reviewCounterMapper
                .selectByTenantIdForUpdate(tenantId);
        if (counter == null || counter.getCurrentSerial() == null || counter.getCurrentSerial() < 0) {
            throw new IllegalStateException("不合格评审编号计数器缺失：tenantId=" + tenantId);
        }
        long serial = counter.getCurrentSerial();
        if (serial > REVIEW_CODE_MAX_SERIAL) {
            throw new IllegalStateException("不合格评审编号流水已超过八位上限：tenantId=" + tenantId);
        }
        return "BHGSP-" + REVIEW_CODE_MONTH_FORMATTER.format(occurredAt) + "-"
                + String.format(Locale.ROOT, "%08d", serial);
    }

    private String buildTraceSnapshotJson(MesProEdhrNonconformanceReviewDO review,
                                           MesProEdhrNonconformanceReviewDO update,
                                           Integer nextBatchStatus,
                                           String qaSignatureSnapshotJson) {
        JSONObject snapshot = new JSONObject(true);
        snapshot.put("reviewId", review.getId());
        snapshot.put("reviewCode", review.getReviewCode());
        snapshot.put("sourceType", review.getSourceType());
        snapshot.put("sourceId", review.getSourceId());
        snapshot.put("batchExecutionId", review.getBatchExecutionId());
        snapshot.put("batchExecutionCode", review.getBatchExecutionCode());
        snapshot.put("workOrderCode", review.getWorkOrderCode());
        snapshot.put("batchCode", review.getBatchCode());
        snapshot.put("nonconformanceReason", review.getNonconformanceReason());
        snapshot.put("reviewMaterialUrl", update.getReviewMaterialUrl());
        snapshot.put("reviewMaterialFileId", update.getReviewMaterialFileId());
        snapshot.put("reviewMaterialsJson", update.getReviewMaterialsJson());
        snapshot.put("reviewOpinion", update.getReviewOpinion());
        snapshot.put("qaSignature", update.getQaSignature());
        snapshot.put("qaSignatureSnapshotJson", JSON.parseObject(qaSignatureSnapshotJson));
        snapshot.put("qaUserId", update.getQaUserId());
        snapshot.put("disposition", update.getDisposition());
        snapshot.put("previousBatchStatus", review.getPreviousBatchStatus());
        snapshot.put("previousWorkOrderTemporaryFrozen", review.getPreviousWorkOrderTemporaryFrozen());
        snapshot.put("nextBatchStatus", nextBatchStatus);
        snapshot.put("frozenAt", review.getFrozenAt());
        snapshot.put("unfrozenAt", update.getUnfrozenAt());
        snapshot.put("voidedAt", update.getVoidedAt());
        snapshot.put("closedAt", update.getClosedAt());
        return JSON.toJSONString(snapshot);
    }

    private MesProEdhrNonconformanceReviewRespVO toResp(MesProEdhrNonconformanceReviewDO review) {
        return toResponses(java.util.List.of(review)).get(0);
    }

    private java.util.List<MesProEdhrNonconformanceReviewRespVO> toResponses(java.util.List<MesProEdhrNonconformanceReviewDO> reviews) {
        var ids = reviews.stream().filter(review -> SOURCE_TYPE_DEVIATION.equals(review.getSourceType()) && review.getDeviationIdsJson() != null)
                .flatMap(review -> JSON.parseArray(review.getDeviationIdsJson(), Long.class).stream()).distinct().toList();
        var codes = ids.isEmpty() ? java.util.Map.<Long, MesProEdhrDeviationDO>of() : deviationMapper.selectBatchIds(ids).stream()
                .filter(deviation -> Objects.equals(deviation.getTenantId(), TenantContextHolder.getRequiredTenantId()))
                .collect(java.util.stream.Collectors.toMap(MesProEdhrDeviationDO::getId, deviation -> deviation));
        return reviews.stream().map(review -> {
            var response = BeanUtils.toBean(review, MesProEdhrNonconformanceReviewRespVO.class);
            var signature = dispositionSignature(review, verifiedSignatureFacts);
            if (signature != null) {
                response.setQaDispositionSignatureId(signature.id());
                response.setQaSignedAt(signature.signedAt());
                response.setQaCompletedAt(signature.completedAt());
            }
            if (SOURCE_TYPE_DEVIATION.equals(review.getSourceType()) && review.getDeviationIdsJson() != null) {
                response.setDeviationCodes(JSON.parseArray(review.getDeviationIdsJson(), Long.class).stream()
                        .map(id -> codes.containsKey(id) ? codes.get(id).getDeviationCode() : "关联偏差记录缺失").toList());
            }
            return response;
        }).toList();
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private static final class FreezeWindow {

        private final Long id;
        private final LocalDateTime start;
        private final LocalDateTime end;
        private final boolean previousExternalFreeze;

        private FreezeWindow(Long id, LocalDateTime start, LocalDateTime end, boolean previousExternalFreeze) {
            this.id = id;
            this.start = start;
            this.end = end;
            this.previousExternalFreeze = previousExternalFreeze;
        }
    }

    private record MaterialDraft(Long fileId, String url, Integer sortNo) {
    }

    private record ResolvedReviewMaterials(String summaryUrl, Long primaryFileId, String materialsJson) {
    }
}
